package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wasser.api.WaterReserve;
import io.github.astraljaeger.raureif.wasser.domain.Reserve;
import io.github.astraljaeger.raureif.wasser.domain.Supply;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Decides whether another source may form next to one. It only ever says no, so nothing renews that would not do so in the
 * normal game. Asking changes nothing: {@link SourceCount} notices what really happens. Never loads a chunk.
 */
final class WaterRules {
    static final WaterRules INSTANCE = new WaterRules(ClimateApi.get());

    /** Fluids whose sources are limited. Everything else is as in the normal game, such as lava. */
    static final TagKey<Fluid> LIMITED =
            TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "limited"));

    /** Water of this mod runs and levels out, so there is nothing left to decide here. */
    private static final String FLOWING_FLUIDS = "flowing_fluids";

    /** Below this height, nobody notices a drought. The same as for the temperature in Hitze. */
    static final int DEEP = 40;

    /**
     * Ticks in which players were near a chunk. Before that, water still runs that the world generator has left there, and
     * none of it should cost anything.
     */
    static final long SETTLED = 1_200;

    enum Answer {
        /** It may form, and costs nothing. */
        FREE,
        /** It may form, and costs the chunk of the source that was asked. */
        PAID,
        /** This is small water, and its chunk has none left. */
        EMPTY,
        /** Nobody knows yet how large it is. Ask again in a later tick. */
        UNKNOWN
    }

    final Protections protections = new Protections();

    private final ClimateApi climate;

    /** While somebody asks what would happen if this source were taken. */
    @Nullable
    private BlockPos taken;

    /** While another mod asks, which needs an answer now. */
    private boolean isPatient;

    // The mod list does not change after the start.
    private static volatile boolean flowingFluids = ModList.get().isLoaded(FLOWING_FLUIDS);

    private static volatile boolean countsForTests = true;

    private WaterRules(ClimateApi climate) {
        this.climate = climate;
    }

    /** Only for tests, which cannot install other mods. */
    static void setFlowingFluids(boolean installed) {
        flowingFluids = installed;
    }

    /** Only for tests, as if the mixin had not found its place. */
    static void setCounting(boolean counting) {
        countsForTests = counting;
    }

    static boolean isCounting() {
        return SourceMixinPlugin.isInPlace() && countsForTests;
    }

    static boolean hasFlowingFluids() {
        return flowingFluids;
    }

    /** Whether water is limited at all. Otherwise everything is as in the normal game. */
    boolean isOn() {
        return WasserConfig.LIMITED.getAsBoolean() && isCounting() && !flowingFluids && climate.isActive();
    }

    void onCreateSource(CreateFluidSourceEvent event) {
        if (!event.canConvert()
                || !(event.getLevel() instanceof ServerLevel level)
                || !event.getFluidState().is(LIMITED)
                || !isOn()
                || isUntouched(level, event.getPos())) {
            return;
        }
        Answer answer = ask(level, event.getPos());
        if (answer == Answer.EMPTY || answer == Answer.UNKNOWN) {
            SourceCount.onDenied();
            event.setCanConvert(false);
        }
    }

    /** Whether nobody has used any water of this chunk, as in most of the world. Then there is nothing to calculate. */
    private static boolean isUntouched(ServerLevel level, BlockPos source) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(source.getX() >> 4, source.getZ() >> 4);
        return chunk == null
                || !chunk.hasData(ChunkWater.TYPE) && !WasserConfig.DROUGHT_STOPS_SOURCES.getAsBoolean();
    }

    /**
     * Whether another source may form next to this one. The cheap questions come first, because most water is in a chunk that
     * has enough left.
     *
     * @param source must be a source in the tag
     */
    Answer ask(ServerLevel level, BlockPos source) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(source.getX() >> 4, source.getZ() >> 4);
        if (chunk == null || chunk.getInhabitedTime() < SETTLED || BiomeWater.isEndless(chunk, source)) {
            return Answer.FREE;
        }
        LakeSizes sizes = level.getData(LakeSizes.TYPE);
        if (Boolean.TRUE.equals(sizes.remembered(level, source)) || protections.isProtected(level, source)) {
            return Answer.FREE;
        }
        if (!isStopped(level, source) && left(level, chunk) >= 1) {
            return Answer.PAID;
        }
        if (isSmallestPool(level, source, taken)) {
            return Answer.FREE;
        }
        Boolean large = sizes.isLarge(level, source, taken != null && isSource(level, taken), isPatient);
        if (large == null) {
            return Answer.UNKNOWN;
        }
        return large ? Answer.FREE : Answer.EMPTY;
    }

    /** Whether a source would form at a position, or come back if somebody took the one that is there. */
    boolean canForm(ServerLevel level, BlockPos pos, BlockState state, FlowingFluid fluid) {
        BlockPos before = taken;
        boolean patientBefore = isPatient;
        taken = pos;
        isPatient = true;
        try {
            return fluid.getNewLiquid(level, pos, state).isSource();
        } finally {
            taken = before;
            isPatient = patientBefore;
        }
    }

    /** The answer from before the source at another position was there. */
    Answer askWithout(ServerLevel level, BlockPos source, BlockPos formed) {
        BlockPos before = taken;
        taken = formed;
        try {
            return ask(level, source);
        } finally {
            taken = before;
        }
    }

    /**
     * Whether this source is certainly a part of large water. Asked before a chunk pays, so that a lake does not use up the
     * water of the ponds beside it.
     *
     * @param pos the new source beside it, or a hole
     * @return null if nobody has had the time to measure it
     */
    @Nullable
    static Boolean isLarge(ServerLevel level, BlockPos source, BlockPos pos) {
        return level.getData(LakeSizes.TYPE).isLarge(level, source, isSource(level, pos), false);
    }

    static boolean isSource(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.isSource() && fluid.is(LIMITED);
    }

    /**
     * Whether this source is a part of a pool that is so small that it always renews.
     *
     * @param without a source that does not count, or null
     */
    static boolean isSmallestPool(ServerLevel level, BlockPos source, @Nullable BlockPos without) {
        int smallestPool = WasserConfig.SMALLEST_POOL.getAsInt();
        return smallestPool > 0 && LakeSizes.isSmallerThan(level, source, smallestPool, without);
    }

    /** Whether a drought stops new sources here, whatever the chunk has left. */
    boolean isStopped(ServerLevel level, BlockPos pos) {
        return WasserConfig.DROUGHT_STOPS_SOURCES.getAsBoolean() && pos.getY() >= DEEP && isDrought(level);
    }

    boolean isDrought(ServerLevel level) {
        return clock(level).isDrought();
    }

    static WaterClock clock(ServerLevel level) {
        return WaterClockData.of(level.getDataStorage()).clock();
    }

    /** Sources that can still form in a chunk. */
    static double left(ServerLevel level, LevelChunk chunk) {
        Supply supply = BiomeWater.supply(chunk);
        return refreshed(level, chunk, supply).left(supply);
    }

    private static Reserve refreshed(ServerLevel level, LevelChunk chunk, Supply supply) {
        ChunkWater water = chunk.getExistingDataOrNull(ChunkWater.TYPE);
        Reserve reserve = water == null ? new Reserve() : water.reserve;
        reserve.refresh(clock(level), supply);
        return reserve;
    }

    /** One source has formed at the cost of this chunk. */
    static void pay(ServerLevel level, LevelChunk chunk) {
        ChunkWater water = chunk.getData(ChunkWater.TYPE);
        water.reserve.refresh(clock(level), BiomeWater.supply(chunk));
        water.reserve.take();
        ChunkWater.changed(chunk, water);
    }

    @Nullable
    WaterReserve reserve(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !isOn()) {
            return null;
        }
        return new WaterReserve((float) left(level, chunk), BiomeWater.supply(chunk).most());
    }
}
