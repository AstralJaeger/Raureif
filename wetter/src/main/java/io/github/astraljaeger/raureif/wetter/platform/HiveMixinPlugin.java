package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds out whether the mixin for hives is in place. It is optional, because the game must also start if another mod
 * has changed the same method. A mixin that insists on its place would even break the changes of other mods.
 */
public final class HiveMixinPlugin implements IMixinConfigPlugin {
    private static final String TARGET_METHOD = "releaseOccupant";

    /** Part of the name that the method of the mixin gets in the changed class. */
    private static final String MIXIN_METHOD = "raureif_wetter$keepBeeIn";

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
        for (MethodNode method : target.methods) {
            if (method.name.equals(TARGET_METHOD)) {
                for (AbstractInsnNode instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && call.name.endsWith(MIXIN_METHOD)) {
                        applied = true;
                        return;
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
