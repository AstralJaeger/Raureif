package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Finds out whether the mixin for hives is in place. */
public final class HiveMixinPlugin extends OptionalMixinPlugin {
    private static final String TARGET_METHOD = "releaseOccupant";

    private static volatile boolean applied;

    /** Whether hives keep resting bees in. Known as soon as the game has loaded the class of the hive. */
    static boolean isApplied() {
        return applied;
    }

    /** Makes sure that the class is loaded, and says so in the log if bees will not rest. */
    static void warnIfMissing() {
        // Loading is enough to apply the mixin.
        String hive = BeehiveBlockEntity.class.getSimpleName();
        if (!applied) {
            LogUtils.getLogger()
                    .warn("Bees will not rest in winter, because another mod has changed {}.{}.", hive, TARGET_METHOD);
        }
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        if (calls(target, TARGET_METHOD, "raureif_wetter$keepBeeIn")) {
            applied = true;
        }
    }
}
