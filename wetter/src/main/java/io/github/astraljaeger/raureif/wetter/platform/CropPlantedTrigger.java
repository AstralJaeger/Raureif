package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Lets advancements ask where a player has planted a crop. Villagers do not count, and NeoForge gives machines that act as a
 * player no advancements.
 */
final class CropPlantedTrigger extends SimpleCriterionTrigger<CropPlantedTrigger.Conditions> {
    static final CropPlantedTrigger INSTANCE = new CropPlantedTrigger(ClimateApi.get());

    private final ClimateApi climate;

    private CropPlantedTrigger(ClimateApi climate) {
        this.climate = climate;
    }

    /** Must be the last to listen, because others can still prevent it. */
    void onPlace(BlockEvent.EntityPlaceEvent event) {
        BlockState crop = event.getPlacedBlock();
        if (event.getEntity() instanceof ServerPlayer player
                && BoneMealListener.isCrop(crop)
                // Bone meal also places the crop, only older.
                && !event.getBlockSnapshot().getState().is(crop.getBlock())
                && climate.isActive()) {
            BlockPos pos = event.getPos();
            trigger(player, conditions -> conditions.matches(climate, player.serverLevel(), pos, crop));
        }
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    /**
     * What is left out does not matter.
     *
     * @param tooColdOutdoors whether the crop would not grow here under the open sky because of the cold
     */
    record Conditions(
            Optional<ContextAwarePredicate> player,
            Optional<Boolean> sheltered,
            Optional<Boolean> nearHeatSource,
            Optional<Boolean> tooColdOutdoors)
            implements SimpleInstance {
        private static final Codec<Conditions> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC
                                        .optionalFieldOf("player")
                                        .forGetter(Conditions::player),
                                Codec.BOOL.optionalFieldOf("sheltered").forGetter(Conditions::sheltered),
                                Codec.BOOL.optionalFieldOf("near_heat_source").forGetter(Conditions::nearHeatSource),
                                Codec.BOOL.optionalFieldOf("too_cold_outdoors").forGetter(Conditions::tooColdOutdoors))
                        .apply(instance, Conditions::new)),
                List.of("player", "sheltered", "near_heat_source", "too_cold_outdoors"));

        /** The search for a heat source is by far the slowest, so it comes last. */
        private boolean matches(ClimateApi climate, ServerLevel level, BlockPos pos, BlockState crop) {
            return (sheltered.isEmpty() || sheltered.get() == climate.isSheltered(level, pos))
                    && (tooColdOutdoors.isEmpty() || tooColdOutdoors.get() == isTooCold(climate, level, pos, crop))
                    && (nearHeatSource.isEmpty()
                            || nearHeatSource.get()
                                    == climate.hasHeatSourceNearby(level, pos, CropGrowth.HEAT_RADIUS));
        }

        private static boolean isTooCold(ClimateApi climate, ServerLevel level, BlockPos pos, BlockState crop) {
            PlantClimate plant = PlantEntry.climate(crop);
            if (plant == null || !WetterConfig.GROWTH.getAsBoolean() || !climate.hasSeasons(level)) {
                return false; // it grows as in the normal game
            }
            Remedy remedy =
                    OutdoorGrowth.place(climate, level, pos, crop, plant).remedy();
            return remedy == Remedy.ROOF || remedy == Remedy.HEATED_ROOF;
        }
    }
}
