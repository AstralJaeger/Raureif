package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.domain.AnimalAge;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Lets animals grow up and breed again sooner where they are comfortable. That is all: heat and cold never harm an animal,
 * and without comfort everything is as in the normal game. Nothing is saved except the age, which the game saves anyway.
 */
final class Animals {
    static final Animals INSTANCE = new Animals(ClimateApi.get(), Exposures.INSTANCE.surroundings());

    /** The game sends particles to players within this distance only. */
    private static final double PARTICLE_RANGE = 32;

    private static final int PARTICLES = 3;

    private final ClimateApi climate;
    private final Surroundings surroundings;

    Animals(ClimateApi climate, Surroundings surroundings) {
        this.climate = climate;
        this.surroundings = surroundings;
    }

    /** Does not depend on whether players feel heat and cold. */
    boolean isOn() {
        return climate.isActive() && HitzeConfig.ANIMALS.getAsBoolean() && HitzeConfig.ANIMAL_SPEED.getAsDouble() > 1;
    }

    /** Called for every entity in every tick, so the cheapest and most selective questions come first. */
    void onTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        int time = entity.tickCount + entity.getId();
        if (time % AnimalAge.INTERVAL != 0
                || !(entity instanceof Animal animal)
                || !(animal.level() instanceof ServerLevel level)) {
            return;
        }
        int age = animal.getAge();
        if (age == 0 || !animal.isAlive() || !isComfortable(level, animal)) {
            return;
        }
        int ticks = AnimalAge.extraTicks(time / AnimalAge.INTERVAL, HitzeConfig.ANIMAL_SPEED.getAsDouble());
        if (ticks > 0) {
            // As in every other tick of the game, so everything that belongs to growing up happens too.
            animal.setAge(AnimalAge.closerToZero(age, ticks));
            showParticles(level, animal);
        }
    }

    /** Whether an animal grows up or can breed again sooner where it is. */
    boolean isComfortable(ServerLevel level, Animal animal) {
        // Bees have rules of their own in Wetter, and most of their time passes in a hive.
        if (animal instanceof Bee || !isOn()) {
            return false;
        }
        ComfortRange range = AnimalClimate.range(animal.getType());
        return range != null && surroundings.isComfortable(level, animal.blockPosition(), range);
    }

    /** The same as after feeding a baby. The game would build the packet even if nobody is near. */
    private static void showParticles(ServerLevel level, Animal animal) {
        double y = animal.getY(0.5);
        if (level.hasNearbyAlivePlayer(animal.getX(), y, animal.getZ(), PARTICLE_RANGE)) {
            double width = animal.getBbWidth() / 2;
            level.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    animal.getX(),
                    y,
                    animal.getZ(),
                    PARTICLES,
                    width,
                    animal.getBbHeight() / 4,
                    width,
                    0);
        }
    }
}
