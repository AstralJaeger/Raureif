package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import net.minecraft.world.level.block.FarmBlock;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Finds out whether farmland can dry faster in a heatwave. */
public final class FarmlandMixinPlugin extends OptionalMixinPlugin {
    private static final String TARGET_METHOD = "randomTick";

    private static volatile boolean applied;

    static boolean isApplied() {
        return applied;
    }

    /** Makes sure that the class is loaded, and says so in the log if farmland will dry as usual. */
    static void warnIfMissing() {
        // Loading is enough to apply the mixin.
        String farmland = FarmBlock.class.getSimpleName();
        if (!applied) {
            LogUtils.getLogger()
                    .warn(
                            "Farmland will not dry faster in a heatwave, because another mod has changed {}.{}.",
                            farmland,
                            TARGET_METHOD);
        }
    }

    /**
     * The library puts the mixin in place later, so this looks for what it needs. That can also be the redirect of another
     * mod, which it wraps as well.
     */
    static boolean isIn(ClassNode target) {
        return calls(target, TARGET_METHOD, name -> name.endsWith("setBlock") || name.startsWith("redirect$"))
                && has(target, "raureif_wetter$dryFaster");
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        if (isIn(target)) {
            applied = true;
        }
    }
}
