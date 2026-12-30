package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;

/**
 * Rain through smog. It only makes crops below the open sky slower, by rejecting some attempts to grow. Crops never lose
 * anything, and nothing else is harmed.
 */
final class AcidRain {
    static final AcidRain INSTANCE = new AcidRain();

    /** Plants that do not mind it. */
    static final TagKey<Block> RESISTANT =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "acid_resistant"));

    /** For players who stand in it. */
    static final PlayerTrigger IN_ACID_RAIN = new PlayerTrigger();

    /** Ticks of ordinary rain before it, in which players are warned. */
    static final int WARNING = 1_200;

    /** For mods that ask Kern and do not know Dunst, such as Zeit. */
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "acid_rain");

    private AcidRain() {}

    /** Whether acid rain falls on a position. Never loads a chunk. */
    boolean falls(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && falls(level, chunk, pos);
    }

    /** Whether acid rain falls on a position in a loaded chunk. */
    boolean falls(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        return level.isRaining() && isPossible(level, chunk) && level.isRainingAt(pos) && isAllowed(level, chunk);
    }

    private static boolean isPossible(ServerLevel level, LevelChunk chunk) {
        return isComing(level, chunk) && AirClockData.clock(level).rainingFor() >= WARNING;
    }

    /** Whether rain in this chunk is acid, or will be in less than a minute. */
    static boolean isComing(ServerLevel level, LevelChunk chunk) {
        return DunstConfig.ACID_RAIN.getAsBoolean() && AirRules.INSTANCE.stage(level, chunk) >= Stages.SMOG;
    }

    /**
     * Asks the other mods the first time in each rain. This can be up to a minute before it is acid, so that nobody is warned of
     * something that will not come.
     */
    static boolean isAllowed(ServerLevel level, LevelChunk chunk) {
        ChunkAir air = chunk.getExistingDataOrNull(ChunkAir.TYPE);
        AirClock clock = AirClockData.clock(level);
        if (air.askedForRain != clock.rain()) {
            air.askedForRain = clock.rain();
            air.isAcid = !NeoForge.EVENT_BUS
                    .post(new AcidRainStartingEvent(level, chunk.getPos()))
                    .isCanceled();
        }
        return air.isAcid;
    }

    /** Times the usual growth. */
    static double growth(int stage) {
        return stage == Stages.HEAVY
                ? Math.min(DunstConfig.GROWTH_IN_HEAVY.getAsDouble(), DunstConfig.GROWTH_IN_SMOG.getAsDouble())
                : DunstConfig.GROWTH_IN_SMOG.getAsDouble();
    }

    /** Only ever rejects an attempt, as Wetter does. So both count, in any order. */
    void onCropGrow(CropGrowEvent.Pre event) {
        // If another mod has already decided, that stays.
        if (event.getResult() != CropGrowEvent.Pre.Result.DEFAULT
                || !(event.getLevel() instanceof ServerLevel level)
                || !level.isRaining()) {
            return;
        }
        BlockPos pos = event.getPos();
        LevelChunk chunk = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        // Above the crop, because bamboo itself keeps the rain off its own block.
        if (chunk != null
                && chunk.hasData(ChunkAir.TYPE)
                && !event.getState().is(RESISTANT)
                && falls(level, chunk, pos.above())
                && level.getRandom().nextFloat() >= growth(AirRules.INSTANCE.stage(level, chunk))) {
            event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
        }
    }
}
