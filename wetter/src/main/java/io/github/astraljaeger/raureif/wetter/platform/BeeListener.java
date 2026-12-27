package io.github.astraljaeger.raureif.wetter.platform;

import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Sends resting bees home, and keeps them from pollinating and from growing crops. It only sets counters that the bee
 * has anyway, so the bee still decides itself. A bee that is already at a flower finishes its visit. A bee without a
 * free hive idles outside, unharmed.
 */
final class BeeListener {
    private static final int CHECK_INTERVAL = 20;

    /**
     * How often a bee that already rests looks for a heat source again, which is by far the slowest check. A multiple of
     * the other interval.
     */
    private static final int HEAT_CHECK_INTERVAL = 200;

    /** More than the time after which a bee gives up looking for nectar and flies home. */
    private static final int TIRED = 3601;

    /**
     * Marks a resting bee, in its count of grown crops. From 10 on, the game lets a bee grow no more crops, and it never
     * counts this far itself. The count starts at 0 again when the bee wakes up, or when it leaves a hive.
     */
    static final int RESTING = 1000;

    /** Until the next check, with some reserve. */
    private static final int NO_FLOWERS = 2 * CHECK_INTERVAL;

    private final HiveRest rest;
    private final BooleanSupplier hivesKeepBees;

    /** @param hivesKeepBees false if the mixin is missing. Hives would then let the bees out again at once. */
    BeeListener(HiveRest rest, BooleanSupplier hivesKeepBees) {
        this.rest = rest;
        this.hivesKeepBees = hivesKeepBees;
    }

    void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Bee bee)
                || bee.tickCount % CHECK_INTERVAL != 0
                || bee.isRemoved()
                || !(bee.level() instanceof ServerLevel level)
                || !rest.isRaureifActive()) {
            return;
        }
        // Otherwise the bee wakes up, also when the rest has just been switched off.
        if (hivesKeepBees.getAsBoolean() && rest.isOn() && isResting(level, bee)) {
            bee.ticksWithoutNectarSinceExitingHive = Math.max(bee.ticksWithoutNectarSinceExitingHive, TIRED);
            bee.remainingCooldownBeforeLocatingNewFlower =
                    Math.max(bee.remainingCooldownBeforeLocatingNewFlower, NO_FLOWERS);
            bee.numCropsGrownSincePollination = RESTING;
        } else if (bee.numCropsGrownSincePollination == RESTING) {
            bee.numCropsGrownSincePollination = 0;
        }
    }

    private boolean isResting(ServerLevel level, Bee bee) {
        BlockPos hive = bee.getHivePos();
        if (hive == null) {
            // Bees from other mods may have hives of their own that they have not found yet.
            return bee.getType() == EntityType.BEE && isResting(level, bee, bee.blockPosition());
        }
        return level.isLoaded(hive) && level.getBlockState(hive).is(HiveRest.HIVES) && isResting(level, bee, hive);
    }

    private boolean isResting(ServerLevel level, Bee bee, BlockPos pos) {
        boolean restedBefore = bee.numCropsGrownSincePollination == RESTING;
        return restedBefore && bee.tickCount % HEAT_CHECK_INTERVAL != 0
                ? rest.isTooCold(level, pos, true)
                : rest.isResting(level, pos, restedBefore);
    }
}
