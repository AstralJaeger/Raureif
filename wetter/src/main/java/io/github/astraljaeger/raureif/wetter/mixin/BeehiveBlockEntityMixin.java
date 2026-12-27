package io.github.astraljaeger.raureif.wetter.mixin;

import io.github.astraljaeger.raureif.wetter.platform.HiveRest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps resting bees in their hive. There is no event for this, and cancelling the spawn of the bee would be too late:
 * the hive has gained honey by then, and an emptied hive would lose the bee.
 */
@Mixin(BeehiveBlockEntity.class)
abstract class BeehiveBlockEntityMixin {
    /** Refuses in the same way as the game does at night, before anything has happened. */
    @Inject(method = "releaseOccupant", at = @At("HEAD"), cancellable = true)
    private static void raureif_wetter$keepBeeIn(
            Level level,
            BlockPos pos,
            BlockState state,
            BeehiveBlockEntity.Occupant occupant,
            @Nullable List<Entity> released,
            BeehiveBlockEntity.BeeReleaseStatus reason,
            @Nullable BlockPos flower,
            CallbackInfoReturnable<Boolean> result) {
        if (HiveRest.keepsIn(level, pos, state, occupant, released, reason)) {
            result.setReturnValue(false);
        }
    }
}
