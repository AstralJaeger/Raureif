package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import com.momosoftworks.coldsweat.api.temperature.modifier.BiomeTempModifier;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;

/** Temperatures that somebody has set in Cold Sweat on purpose. They win against Kern. */
final class PackSettings {
    /** Rows of its settings file that Cold Sweat writes itself. */
    private static final Set<List<?>> DEFAULTS = Set.copyOf(WorldSettingsConfig.BIOME_TEMPERATURES.getDefault());

    private PackSettings() {}

    /** Whether the structure, the dimension or the biome has a temperature of its own. */
    static boolean decide(ServerLevel level, BlockPos pos) {
        RegistryAccess registries = level.registryAccess();
        BiomeTempData biome = ConfigSettings.BIOME_TEMPS.get(registries).get(level.getBiome(pos));
        return ConfigSettings.DIMENSION_TEMPS.get(registries).containsKey(level.dimensionTypeRegistration())
                || biome != null && isOwn(biome, registries)
                || BiomeTempModifier.getStructureTemp(level, pos).getFirst() != null;
    }

    /** Cold Sweat has no files for biomes itself, so each one is on purpose. In its settings, only rows that differ are. */
    private static boolean isOwn(BiomeTempData biome, RegistryAccess registries) {
        if (biome.configType() != ConfigData.Type.TOML) {
            return true;
        }
        for (List<?> row : WorldSettingsConfig.BIOME_TEMPERATURES.get()) {
            if (!DEFAULTS.contains(row) && biome.equals(BiomeTempData.fromToml(row, false, registries))) {
                return true;
            }
        }
        return false;
    }
}
