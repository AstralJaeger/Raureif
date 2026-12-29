package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;

/** Lets advancements ask whether animals were comfortable when they had a baby. It counts for the player who fed them. */
final class AnimalBredTrigger extends SimpleCriterionTrigger<AnimalBredTrigger.Conditions> {
    static final AnimalBredTrigger INSTANCE = new AnimalBredTrigger(ClimateApi.get(), Animals.INSTANCE);

    private final ClimateApi climate;
    private final Animals animals;

    private AnimalBredTrigger(ClimateApi climate, Animals animals) {
        this.climate = climate;
        this.animals = animals;
    }

    /** Must be the last to listen, because others can still prevent it. */
    void onBaby(BabyEntitySpawnEvent event) {
        if (event.getChild() != null
                && event.getCausedByPlayer() instanceof ServerPlayer player
                && climate.isActive()) {
            trigger(player, conditions -> conditions.matches(this, event));
        }
    }

    private boolean isComfortable(Mob parent) {
        return parent instanceof Animal animal
                && animal.level() instanceof ServerLevel level
                && animals.isComfortable(level, animal);
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    /**
     * What is left out does not matter.
     *
     * @param comfortable whether both parents are
     */
    record Conditions(Optional<ContextAwarePredicate> player, Optional<Boolean> comfortable) implements SimpleInstance {
        private static final Codec<Conditions> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC
                                        .optionalFieldOf("player")
                                        .forGetter(Conditions::player),
                                Codec.BOOL.optionalFieldOf("comfortable").forGetter(Conditions::comfortable))
                        .apply(instance, Conditions::new)),
                List.of("player", "comfortable"));

        private boolean matches(AnimalBredTrigger trigger, BabyEntitySpawnEvent event) {
            return comfortable.isEmpty()
                    || comfortable.get()
                            == (trigger.isComfortable(event.getParentA()) && trigger.isComfortable(event.getParentB()));
        }
    }
}
