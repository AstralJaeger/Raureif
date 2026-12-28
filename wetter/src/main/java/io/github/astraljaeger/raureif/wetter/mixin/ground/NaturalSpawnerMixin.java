package io.github.astraljaeger.raureif.wetter.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.astraljaeger.raureif.wetter.platform.SnowLayers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mobs spawn on top of deep snow, and not inside of it, where they have no room. */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
    @WrapOperation(
            method = "isValidSpawnPostitionForType",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/EntityType;getSpawnAABB(DDD)Lnet/minecraft/world/phys/AABB;"))
    private static AABB raureif_wetter$findRoom(
            EntityType<?> type, double x, double y, double z, Operation<AABB> original, ServerLevel level) {
        return original.call(type, x, y + SnowLayers.spawnLift(level, x, y, z), z);
    }

    @WrapOperation(
            method =
                    "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;moveTo(DDDFF)V"))
    private static void raureif_wetter$standOnSnow(
            Mob mob, double x, double y, double z, float yRot, float xRot, Operation<Void> original) {
        original.call(mob, x, y + SnowLayers.spawnLift(mob.level(), x, y, z), z, yRot, xRot);
    }
}
