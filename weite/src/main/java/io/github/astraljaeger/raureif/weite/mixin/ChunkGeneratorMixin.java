package io.github.astraljaeger.raureif.weite.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Pair;
import io.github.astraljaeger.raureif.weite.platform.SearchLimit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ends a search for a structure that takes too long: from then on, no place has one. */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    @Nullable
    @WrapMethod(method = "findNearestMapStructure")
    private Pair<BlockPos, Holder<Structure>> raureif_weite$search(
            ServerLevel level,
            HolderSet<Structure> structures,
            BlockPos from,
            int radius,
            boolean skipKnown,
            Operation<Pair<BlockPos, Holder<Structure>>> original) {
        return SearchLimit.search(level, from, () -> original.call(level, structures, from, radius, skipKnown));
    }

    @Inject(method = "getStructureGeneratingAt", at = @At("HEAD"), cancellable = true)
    private static void raureif_weite$skip(CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> result) {
        if (SearchLimit.isOver()) {
            result.setReturnValue(null);
        }
    }
}
