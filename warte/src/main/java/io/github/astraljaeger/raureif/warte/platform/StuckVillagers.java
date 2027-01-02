package io.github.astraljaeger.raureif.warte.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;

/**
 * In the game, a villager who hears a bell and knows no bed hides for ever: it does not work, does not sleep, and does not even run from
 * zombies. Only somebody at a hiding place forgets the bell. That is so with every bell, but this one rings by itself.
 */
final class StuckVillagers {
    /** A bell beside the station is heard 32 blocks far, and villagers walk on. */
    private static final int NEAR = 48;

    /** As long as the game itself lets them hide. */
    private static final int LONGEST_HIDING = 300;

    private StuckVillagers() {}

    /** Ends their hiding as the game does it for all others. */
    static void free(ServerLevel level, BlockPos pos) {
        long now = level.getGameTime();
        for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(NEAR))) {
            Brain<Villager> brain = villager.getBrain();
            if (brain.getMemory(MemoryModuleType.HEARD_BELL_TIME).filter(heard -> heard + LONGEST_HIDING <= now).isPresent()) {
                brain.eraseMemory(MemoryModuleType.HEARD_BELL_TIME);
                brain.updateActivityFromSchedule(level.getDayTime(), now);
            }
        }
    }
}
