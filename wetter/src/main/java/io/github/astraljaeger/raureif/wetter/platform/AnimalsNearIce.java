package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;

/**
 * A lake that freezes can cut off a dolphin from the air, or an axolotl on land from its water. Neither knows how to find
 * the last gap in the ice. So near ice that Wetter has made, creatures neither drown nor dry out. Monsters do, because
 * players build farms that drown them.
 */
final class AnimalsNearIce {
    private AnimalsNearIce() {}

    /**
     * Before the game begins to handle the damage. A dolphin that is dry asks in every tick, and cancelling the damage
     * later would leave something behind each time. Mobs that water itself hurts are not meant, such as striders.
     */
    static void onDamage(EntityInvulnerabilityCheckEvent event) {
        if ((event.getSource().is(DamageTypes.DROWN) || event.getSource().is(DamageTypes.DRY_OUT))
                && event.getEntity() instanceof Mob mob
                && !(mob instanceof Enemy)
                && !mob.isSensitiveToWater()
                && mob.level() instanceof ServerLevel level
                && ClimateApi.get().isActive()
                && isIceNearby(level, mob)) {
            event.setInvulnerable(true);
        }
    }

    /** In the chunk of the creature or in one next to it. Never loads one. */
    private static boolean isIceNearby(ServerLevel level, Entity entity) {
        int x = SectionPos.blockToSectionCoord(entity.getBlockX());
        int z = SectionPos.blockToSectionCoord(entity.getBlockZ());
        for (int i = 0; i < 9; i++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x + i % 3 - 1, z + i / 3 - 1);
            if (chunk != null && FrozenWater.isAnyIn(chunk)) {
                return true;
            }
        }
        return false;
    }
}
