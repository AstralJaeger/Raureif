package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds out whether the mixin for hunger is in place. It is optional, because the game must also start if another mod has
 * changed the same method.
 */
public final class HungerMixinPlugin implements IMixinConfigPlugin {
    private static final String TARGET_METHOD = "causeFoodExhaustion";
    private static final String MIXIN_METHOD = "raureif_hitze$hungerInTheHeat";

    private static volatile boolean applied;

    static void warnIfMissing() {
        // Loading is enough to apply the mixin.
        String player = Player.class.getSimpleName();
        if (!applied) {
            LogUtils.getLogger()
                    .warn("Heat will not make players hungry, because another mod has changed {}.{}.", player, TARGET_METHOD);
        }
    }

    static boolean isApplied() {
        return applied;
    }

    /** Also called if the mixin has found nothing to change. */
    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        for (MethodNode method : target.methods) {
            if (method.name.equals(TARGET_METHOD)) {
                for (AbstractInsnNode instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && call.name.endsWith(MIXIN_METHOD)) {
                        applied = true;
                    }
                }
            }
        }
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetName, String mixinName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {}
}
