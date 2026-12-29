package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.WaterReport;
import io.github.astraljaeger.raureif.wetter.domain.IceCover;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * What {@code /raureif water} of Kern says about ice: whether water freezes where the player stands, and what would help. For
 * every player, like {@link GrowthCommand}, so that nobody has to guess why a pump has stopped in winter.
 */
final class IceReport implements WaterReport {
    private static final String PREFIX = "commands.raureif_wetter.water.";

    @Override
    public List<Component> describe(ServerLevel level, BlockPos pos) {
        ClimateApi climate = ClimateApi.get();
        if (!WetterConfig.SNOW.getAsBoolean()) {
            return List.of(text("switched_off"));
        }
        if (!climate.hasSeasons(level)) {
            return List.of(text("no_seasons"));
        }
        if (!WaterIce.INSTANCE.isOn(level)) {
            return List.of(text("other_mod"));
        }
        if (level.getBiome(pos).is(WaterIce.WATER_STAYS_LIQUID)) {
            return List.of(text("biome"));
        }
        float temperature = WaterIce.INSTANCE.dayTemperature(level, pos);
        boolean still = IceCover.freezesStill(temperature);
        boolean flowing = WaterIce.INSTANCE.hasLongFrost(level, pos);
        String advice;
        if (!still && !flowing) {
            advice = "warm";
        } else if (WaterIce.INSTANCE.isHeated(level, pos)) {
            advice = "heated";
        } else {
            advice = climate.isSheltered(level, pos) ? "sheltered" : "heat";
        }
        return List.of(
                text("here", Math.round(temperature)),
                text("options", state(still), state(flowing)),
                text("advice." + advice));
    }

    private static Component state(boolean freezes) {
        return text(freezes ? "freezes" : "liquid");
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }
}
