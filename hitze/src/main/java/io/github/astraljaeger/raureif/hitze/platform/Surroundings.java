package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.domain.Comfort;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

/** Works out how warm it is for a player. The only place that knows what makes a difference. */
final class Surroundings {
    private static final ComfortRange WITHOUT_GEAR = new ComfortRange(Comfort.COLDEST, Comfort.HOTTEST);

    private final ClimateApi climate;

    Surroundings(ClimateApi climate) {
        this.climate = climate;
    }

    /** The only place that decides which temperatures a player can stand. */
    static ComfortRange comfortRange(ServerPlayer player) {
        return WITHOUT_GEAR;
    }

    /**
     * Degrees outside of the comfort range, below 0 if it is too cold. The search for a heat source is by far the slowest
     * part, so it only takes place if it is too cold without one.
     */
    float discomfort(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        ComfortRange range = comfortRange(player);
        float felt = felt(level, pos, climate.temperature(level, pos));
        float discomfort = Comfort.discomfort(felt, range.coldest(), range.hottest());
        if (discomfort < 0 && isHeated(player, pos)) {
            return Comfort.discomfort(Comfort.nearHeat(felt), range.coldest(), range.hottest());
        }
        return discomfort > 0 && isCooled(player) ? 0f : discomfort;
    }

    /** Without heat sources and water. */
    float felt(ServerLevel level, BlockPos pos, float outside) {
        return Comfort.felt(outside, hasRoof(level, pos), pos.getY());
    }

    boolean hasRoof(ServerLevel level, BlockPos pos) {
        return roofsHelp(level) && climate.isSheltered(level, pos);
    }

    /** Everything counts as sheltered below a ceiling like that of the Nether, which has the same climate everywhere. */
    boolean roofsHelp(ServerLevel level) {
        return climate.hasSeasons(level) || !level.dimensionType().hasCeiling();
    }

    boolean isHeated(ServerPlayer player, BlockPos pos) {
        return player.isOnFire() || climate.hasHeatSourceNearby(player.serverLevel(), pos, Comfort.HEAT_RADIUS);
    }

    static boolean isCooled(ServerPlayer player) {
        return player.isInWater() || player.hasEffect(MobEffects.FIRE_RESISTANCE);
    }
}
