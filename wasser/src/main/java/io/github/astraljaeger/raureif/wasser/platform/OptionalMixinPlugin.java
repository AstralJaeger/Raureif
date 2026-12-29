package io.github.astraljaeger.raureif.wasser.platform;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds out which mixins are in place. They are optional, because the game must also start if another mod has changed the
 * same method. A mixin that insists on its place would even break the changes of other mods.
 */
abstract class OptionalMixinPlugin implements IMixinConfigPlugin {
    /** Called for each mixin after it was applied to a class, also if it has found nothing to change there. */
    @Override
    public abstract void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin);

    /**
     * Whether a method of the game now calls the method of a mixin.
     *
     * @param mixinMethod the name in the mixin. In the changed class, it gets something in front of it.
     */
    static boolean calls(ClassNode target, String targetMethod, String mixinMethod) {
        return calls(target, targetMethod, (String name) -> name.endsWith(mixinMethod));
    }

    static boolean calls(ClassNode target, String targetMethod, Predicate<String> name) {
        for (MethodNode method : target.methods) {
            if (method.name.equals(targetMethod)) {
                for (AbstractInsnNode instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && name.test(call.name)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether a class has got the method of a mixin. That alone does not mean that anything calls it. */
    static boolean has(ClassNode target, String mixinMethod) {
        return target.methods.stream().anyMatch(method -> method.name.endsWith(mixinMethod));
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
