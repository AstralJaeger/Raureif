package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.api.AirQualityChangedEvent;
import io.github.astraljaeger.raureif.dunst.domain.Air;
import io.github.astraljaeger.raureif.dunst.domain.Clearing;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/** The air of loaded chunks: how much smoke there is, where it comes from, where it goes, and how it clears. */
final class AirRules {
    static final AirRules INSTANCE = new AirRules(ClimateApi.get());

    /** For players who are there when the air is clear again after heavy smog. */
    static final PlayerTrigger AIR_CLEARED = new PlayerTrigger();

    /** Pollution of the Realms, which has its own rules for all of this. */
    private static final String OTHER_MOD = "adpother";

    /** Degrees Celsius by day. The same as on a day in plains at the end of fall. */
    private static final float COLD = 5f;

    /** Columns of a chunk that are searched for trees each time. */
    static final int SAMPLES = 16;

    private static boolean otherMod = ModList.get().isLoaded(OTHER_MOD);

    /** Only tests replace it. */
    Filters filters = new Filters();

    private final ClimateApi climate;

    /** Not the one of the world, so that nothing else in it changes. */
    private final RandomSource random = RandomSource.create();

    private AirRules(ClimateApi climate) {
        this.climate = climate;
    }

    boolean isOn() {
        return climate.isActive() && !otherMod && DunstConfig.SMOKE.getAsBoolean();
    }

    static boolean hasOtherMod() {
        return otherMod;
    }

    /** Only for tests, which cannot install it. */
    static void setOtherMod(boolean installed) {
        otherMod = installed;
    }

    /** Smoke needs a sky, or it could neither clear nor be seen. */
    static boolean hasAir(ServerLevel level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
    }

    static Stages stages() {
        return new Stages(
                DunstConfig.HAZE_FROM.getAsInt(), DunstConfig.SMOG_FROM.getAsInt(), DunstConfig.HEAVY_FROM.getAsInt());
    }

    /** Never loads a chunk. */
    @Nullable
    static LevelChunk chunk(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x, z);
    }

    /** What is in the air of a chunk right now, or null if it is clean, or while there is no smoke on this server. */
    @Nullable
    ChunkAir air(ServerLevel level, LevelChunk chunk) {
        ChunkAir air = chunk.getExistingDataOrNull(ChunkAir.TYPE);
        if (air == null || !isOn()) {
            return null;
        }
        settle(level, chunk, air);
        return air;
    }

    double smoke(ServerLevel level, LevelChunk chunk) {
        ChunkAir air = air(level, chunk);
        return air == null ? 0 : air.air.smoke();
    }

    int stage(ServerLevel level, LevelChunk chunk) {
        ChunkAir air = air(level, chunk);
        return air == null ? Stages.CLEAR : air.stage;
    }

    private void settle(ServerLevel level, LevelChunk chunk, ChunkAir air) {
        if (air.clearing == null) {
            // Nobody knows whether it was cold or snowed while the chunk was not loaded. In doubt, the air is cleaner.
            boolean canRain = biome(level, surface(chunk)).hasPrecipitation();
            air.clearing = new Clearing(
                    DunstConfig.DRY.getAsDouble() / 100,
                    (canRain ? DunstConfig.RAIN : DunstConfig.DRY).getAsDouble() / 100);
        }
        air.air.settle(AirClockData.clock(level), air.clearing);
        if (air.stage == ChunkAir.UNKNOWN) {
            air.stage = stages().of(air.air.smoke(), Stages.CLEAR);
        }
    }

    // One minute of a chunk

    /** @param burns whether machines run in this chunk */
    void turn(ServerLevel level, LevelChunk chunk, boolean burns) {
        double burnt = burns ? Burning.smoke(level, chunk, filters) * DunstConfig.AMOUNT.getAsDouble() : 0;
        ChunkAir air = chunk.getExistingDataOrNull(ChunkAir.TYPE);
        if (air == null) {
            // What would be nothing again right after spreading, such as from a single campfire.
            if (burnt * (1 - 4 * DunstConfig.SPREAD.getAsDouble() / 100) < Air.TRACE) {
                return;
            }
            air = create(level, chunk);
        }
        settle(level, chunk, air);
        air.clearing = measure(level, chunk);
        air.air.add(burnt);
        spread(level, chunk, air);
        forgetTraces(air);
        changed(level, chunk, air);
        // Only here, because the smoke goes up and down with each turn of a neighbour.
        air.markForSaving(chunk);
        AcidRain.INSTANCE.falls(level, chunk, surface(chunk)); // so that other mods hear of it, also without a crop
    }

    private static ChunkAir create(ServerLevel level, LevelChunk chunk) {
        ChunkAir air = new ChunkAir(new Air(AirClockData.clock(level)));
        air.stage = Stages.CLEAR;
        chunk.setData(ChunkAir.TYPE, air);
        return air;
    }

    /**
     * Two chunks with smoke each move half of what is due, because both have a turn in each minute. A chunk with clean air has
     * none, so its neighbour moves everything.
     */
    private void spread(ServerLevel level, LevelChunk chunk, ChunkAir air) {
        double share = DunstConfig.SPREAD.getAsDouble() / 100;
        if (share == 0) {
            return;
        }
        ChunkPos pos = chunk.getPos();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            LevelChunk next = chunk(level, pos.x + side.getStepX(), pos.z + side.getStepZ());
            if (next == null) {
                continue; // like a wall
            }
            ChunkAir other = next.getExistingDataOrNull(ChunkAir.TYPE);
            if (other != null) {
                settle(level, next, other);
                air.air.mixWith(other.air, share / 2);
                changed(level, next, other);
            } else {
                double moved = air.air.smoke() * share;
                air.air.add(-moved);
                if (moved >= Air.TRACE) {
                    other = create(level, next);
                    other.air.add(moved);
                    changed(level, next, other);
                }
            }
        }
    }

    /** How fast the air clears now, by the weather and the trees. */
    Clearing measure(ServerLevel level, LevelChunk chunk) {
        BlockPos surface = surface(chunk);
        double dry = climate.dayTemperature(level, surface) <= COLD
                ? DunstConfig.COLD.getAsDouble()
                : DunstConfig.DRY.getAsDouble();
        double rain = dry; // where nothing falls, rain elsewhere makes no difference
        if (biome(level, surface).hasPrecipitation()) {
            rain = level.isRaining() && !level.isRainingAt(surface)
                    ? DunstConfig.SNOW.getAsDouble()
                    : DunstConfig.RAIN.getAsDouble();
        }
        double trees = 1 + (DunstConfig.FOREST.getAsDouble() - 1) * trees(chunk) / SAMPLES;
        return new Clearing(dry / 100, rain / 100).times(trees);
    }

    /** Columns below leaves, out of {@link #SAMPLES} random ones. */
    private int trees(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        BlockPos.MutableBlockPos top = new BlockPos.MutableBlockPos();
        int found = 0;
        for (int i = 0; i < SAMPLES; i++) {
            int x = pos.getMinBlockX() + random.nextInt(16);
            int z = pos.getMinBlockZ() + random.nextInt(16);
            top.set(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            found += chunk.getBlockState(top).is(BlockTags.LEAVES) ? 1 : 0;
        }
        return found;
    }

    /** Right above the highest block in the middle of a chunk. */
    static BlockPos surface(LevelChunk chunk) {
        int x = chunk.getPos().getMiddleBlockX();
        int z = chunk.getPos().getMiddleBlockZ();
        return new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1, z);
    }

    private static Biome biome(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).value();
    }

    /**
     * Only at the turn of the chunk itself: a machine may add small amounts, which count together until then.
     */
    private static void forgetTraces(ChunkAir air) {
        if (air.air.isTrace()) {
            air.air.add(-air.air.smoke());
        }
    }

    /** From a machine of another mod, or a command. */
    void add(ServerLevel level, LevelChunk chunk, double smoke) {
        ChunkAir air = chunk.getExistingDataOrNull(ChunkAir.TYPE);
        if (air == null) {
            air = create(level, chunk);
        }
        settle(level, chunk, air);
        air.air.add(smoke);
        changed(level, chunk, air);
    }

    /** After every change: tells others about a new stage, and forgets clean air. */
    private static void changed(ServerLevel level, LevelChunk chunk, ChunkAir air) {
        int before = air.stage;
        int now = stages().of(air.air.smoke(), before);
        air.stage = now;
        boolean isOver = now == Stages.CLEAR && air.wasHeavy;
        air.wasHeavy = now == Stages.HEAVY || air.wasHeavy && !isOver;
        if (air.air.smoke() == 0) {
            chunk.removeData(ChunkAir.TYPE);
        }
        if (isOver) {
            reward(level, chunk.getPos());
        }
        if (before != now) {
            NeoForge.EVENT_BUS.post(new AirQualityChangedEvent(level, chunk.getPos(), quality(before), quality(now)));
        }
    }

    static AirQuality quality(int stage) {
        return AirQuality.values()[stage];
    }

    private static void reward(ServerLevel level, ChunkPos chunk) {
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive() && !player.isSpectator() && player.chunkPosition().equals(chunk)) {
                AIR_CLEARED.trigger(player);
            }
        }
    }
}
