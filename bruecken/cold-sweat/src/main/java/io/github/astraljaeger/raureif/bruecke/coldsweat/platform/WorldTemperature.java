package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.temperature.modifier.BiomeTempModifier;
import com.momosoftworks.coldsweat.api.temperature.modifier.compat.SereneSeasonsTempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.util.math.CSMath;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Cold Sweat adds up the temperature of a place from parts. This replaces the part for the biome, which also has the time of
 * day, by the temperature of Kern. All others stay: height above ground and depth, shade, blocks, water and so on. Together
 * with {@link PackSettings}, the only class that names classes of Cold Sweat. Must only be touched inside of the guard.
 */
final class WorldTemperature {
    private WorldTemperature() {}

    static void register() {
        // Before Cold Sweat itself, which then takes away what the clothes of a player protect from.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (TempModifierEvent.Calculate.Post event) ->
                BrueckeColdSweatMod.GUARD.run(() -> onCalculated(event)));
    }

    /** Comes after the calculation, so its own result stays if anything here fails. */
    private static void onCalculated(TempModifierEvent.Calculate.Post event) {
        boolean biome = event.getModifier() instanceof BiomeTempModifier;
        boolean season = event.getModifier() instanceof SereneSeasonsTempModifier;
        if (!biome && !season
                || event.getTrait() != Temperature.Trait.WORLD
                || !(event.getEntity().level() instanceof ServerLevel level)
                || !ClimateApi.get().hasSeasons(level)) {
            return;
        }
        BlockPos pos = WorldHelper.sublevelToWorld(level, event.getEntity().blockPosition());
        if (PackSettings.decide(level, pos)) {
            return;
        }
        if (season) {
            event.setFunction(before -> before); // Kern already has the season in it
            return;
        }
        double celsius = ClimateApi.get().temperature(level, pos);
        double degrees = Temperature.convert(celsius, Temperature.Units.C, Temperature.Units.MC, true) + offsets(level, pos);
        event.setFunction(before -> before + degrees);
    }

    /** What a pack adds to a structure, a biome or the whole dimension. By default, there is nothing. */
    private static double offsets(ServerLevel level, BlockPos pos) {
        RegistryAccess registries = level.registryAccess();
        double noon = WorldHelper.getTimeMultiplier(level);
        double sum = BiomeTempModifier.getStructureTemp(level, pos).getSecond();
        Holder<Biome> biome = level.getBiome(pos);
        var forBiome = ConfigSettings.BIOME_OFFSETS.get(registries).get(biome);
        if (forBiome != null && !forBiome.isDisabled()) {
            sum += CSMath.blend(forBiome.getMinTemp(), forBiome.getMaxTemp(), noon, -1, 1);
        }
        Holder<DimensionType> dimension = level.dimensionTypeRegistration();
        var forDimension = ConfigSettings.DIMENSION_OFFSETS.get(registries).get(dimension);
        if (forDimension != null) {
            sum += CSMath.blend(forDimension.getMinTemp(), forDimension.getMaxTemp(), noon, -1, 1);
        }
        return sum;
    }
}
