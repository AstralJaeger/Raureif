package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.domain.Comfort;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lets advancements ask how cold or hot a player is. It fires for each stage that a player reaches, upwards and downwards,
 * but not if death, Creative or a setting ends everything at once.
 */
final class ExposureTrigger extends SimpleCriterionTrigger<ExposureTrigger.Conditions> {
    static final ExposureTrigger INSTANCE = new ExposureTrigger(ClimateApi.get());

    private static final ExposureStage[] STAGES = ExposureStage.values();

    private final ClimateApi climate;

    private ExposureTrigger(ClimateApi climate) {
        this.climate = climate;
    }

    enum Kind {
        HEAT,
        COLD
    }

    /** Also for the stages in between. If a server lets players cool down very fast, a second can pass several. */
    void trigger(ServerPlayer player, ExposureStage before, ExposureStage now, boolean hot) {
        int step = Integer.signum(now.ordinal() - before.ordinal());
        Kind kind = hot ? Kind.HEAT : Kind.COLD;
        for (int i = before.ordinal(); i != now.ordinal(); i += step) {
            ExposureStage from = STAGES[i];
            ExposureStage stage = STAGES[i + step];
            trigger(player, conditions -> conditions.matches(climate, player, from, stage, kind));
        }
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    /**
     * What is left out does not matter.
     *
     * @param from the stage right before, so it tells the direction
     * @param condition of Kern, such as a blizzard, that is active in the dimension
     */
    record Conditions(
            Optional<ContextAwarePredicate> player,
            Optional<ExposureStage> stage,
            Optional<ExposureStage> from,
            Optional<Kind> kind,
            Optional<ResourceLocation> condition,
            Optional<Boolean> sheltered,
            Optional<Boolean> nearHeatSource)
            implements SimpleInstance {
        private static final Codec<Conditions> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC
                                        .optionalFieldOf("player")
                                        .forGetter(Conditions::player),
                                StrictCodec.oneOf(ExposureStage.class)
                                        .optionalFieldOf("stage")
                                        .forGetter(Conditions::stage),
                                StrictCodec.oneOf(ExposureStage.class)
                                        .optionalFieldOf("from")
                                        .forGetter(Conditions::from),
                                StrictCodec.oneOf(Kind.class)
                                        .optionalFieldOf("kind")
                                        .forGetter(Conditions::kind),
                                ResourceLocation.CODEC
                                        .optionalFieldOf("condition")
                                        .forGetter(Conditions::condition),
                                Codec.BOOL.optionalFieldOf("sheltered").forGetter(Conditions::sheltered),
                                Codec.BOOL.optionalFieldOf("near_heat_source").forGetter(Conditions::nearHeatSource))
                        .apply(instance, Conditions::new)),
                List.of("player", "stage", "from", "kind", "condition", "sheltered", "near_heat_source"));

        /** The search for a heat source is by far the slowest, so it comes last. */
        private boolean matches(
                ClimateApi climate, ServerPlayer player, ExposureStage before, ExposureStage now, Kind current) {
            ServerLevel level = player.serverLevel();
            BlockPos pos = player.blockPosition();
            return (stage.isEmpty() || stage.get() == now)
                    && (from.isEmpty() || from.get() == before)
                    && (kind.isEmpty() || kind.get() == current)
                    && (condition.isEmpty() || climate.conditions(level).contains(condition.get()))
                    && (sheltered.isEmpty() || sheltered.get() == climate.isSheltered(level, pos))
                    && (nearHeatSource.isEmpty()
                            || nearHeatSource.get() == climate.hasHeatSourceNearby(level, pos, Comfort.HEAT_RADIUS));
        }
    }
}
