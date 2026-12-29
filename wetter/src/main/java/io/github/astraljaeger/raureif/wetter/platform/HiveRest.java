package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.BeeRest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Whether the bees of a hive rest. Hives and bees outside ask the same question about the same position, so a bee is
 * never sent home to a hive that lets it out again. Public only because the mixin runs inside a class of the game.
 */
public final class HiveRest {
    /** Hives whose bees rest. Hives from other mods can only be added if they release bees like the vanilla ones. */
    static final TagKey<Block> HIVES =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "resting_hives"));

    /**
     * Ticks between two checks for a bee that waits in its hive. It asks to leave in every tick. After a night, after
     * rain or from a blocked hive, bees therefore leave up to two seconds later than in vanilla.
     */
    static final int CHECK_INTERVAL = 40;

    /**
     * The same for the search for a heat source, which is by far the slowest check. A multiple of the other one. Bees of
     * a heated hive leave up to 20 seconds later in the cold season, for the same reasons.
     */
    static final int HEAT_CHECK_INTERVAL = 400;

    static final HiveRest INSTANCE = new HiveRest(ClimateApi.get());

    private final ClimateApi climate;

    HiveRest(ClimateApi climate) {
        this.climate = climate;
    }

    /** Called by the mixin whenever a bee is about to leave a hive. */
    public static boolean keepsIn(
            Level level,
            BlockPos pos,
            BlockState hive,
            BeehiveBlockEntity.Occupant bee,
            @Nullable List<Entity> released,
            BeehiveBlockEntity.BeeReleaseStatus reason) {
        return INSTANCE.keepsBeeIn(level, pos, hive, bee, released, reason);
    }

    /** @param released null if the bee wants to leave by itself, and not because someone empties the hive */
    boolean keepsBeeIn(
            Level level,
            BlockPos pos,
            BlockState hive,
            BeehiveBlockEntity.Occupant bee,
            @Nullable List<Entity> released,
            BeehiveBlockEntity.BeeReleaseStatus reason) {
        // In an emergency all bees leave. Night and rain are no exception here, although the game itself keeps bees in
        // then: another mod may have changed that, and in frost the bees would be sent home at once.
        if (reason == BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY
                || !(level instanceof ServerLevel server)
                || !isOn()
                || !hive.is(HIVES)) {
            return false;
        }
        // The game counts up before it asks, so this is 0 when the bee asks for the first time.
        int waiting = bee.ticksInHive() - bee.minTicksInHive() - 2;
        if (released == null && Math.floorMod(waiting, CHECK_INTERVAL) != 0) {
            return true;
        }
        boolean searchHeat = released != null || Math.floorMod(waiting, HEAT_CHECK_INTERVAL) == 0;
        return isTooCold(server, pos, true) && !(searchHeat && isHeated(server, pos));
    }

    boolean isRaureifActive() {
        return climate.isActive();
    }

    boolean isOn() {
        return climate.isActive() && WetterConfig.BEES_REST.getAsBoolean();
    }

    /**
     * Whether bees rest here: it is too cold, and there is no roof with a heat source.
     *
     * @param resting whether they rest already
     */
    boolean isResting(ServerLevel level, BlockPos pos, boolean resting) {
        return isTooCold(level, pos, resting) && !isHeated(level, pos);
    }

    /**
     * Whether it is too cold outdoors. Never while the rest is switched off. A heatwave does not count, or it could wake bees
     * up for a few hours.
     */
    boolean isTooCold(ServerLevel level, BlockPos pos, boolean resting) {
        return isOn()
                && climate.hasSeasons(level)
                && BeeRest.isTooCold(
                        climate.temperature(level, pos) - Heatwave.heat(climate, level), level.isNight(), resting);
    }

    private boolean isHeated(ServerLevel level, BlockPos pos) {
        return climate.isSheltered(level, pos) && climate.hasHeatSourceNearby(level, pos, BeeRest.HEAT_RADIUS);
    }
}
