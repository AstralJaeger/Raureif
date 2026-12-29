package io.github.astraljaeger.raureif.wasser.platform;

import java.util.List;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds out whether Wasser notices the sources that form. If it does not, it must not stop any either, because nobody could
 * count them.
 */
public final class SourceMixinPlugin extends OptionalMixinPlugin {
    private static final List<String> PARTS = List.of("tick", "becomeSource", "spreadSource", "fillBlock");

    private static volatile boolean applied;

    /** The class is loaded long before anybody asks, which is enough to apply the mixin. */
    static boolean isInPlace() {
        return applied;
    }

    /**
     * The library puts the mixins in place later, so this looks for what they need. That can also be the redirect of another
     * mod, which they wrap as well.
     */
    static boolean isIn(ClassNode target) {
        return PARTS.stream().allMatch(part -> has(target, "raureif_wasser$" + part))
                && calls(target, "tick", name -> name.endsWith("setBlock") || name.startsWith("redirect$"))
                && calls(target, "spreadTo", name -> name.endsWith("setBlock") || name.startsWith("redirect$"))
                && calls(target, "spreadTo", name -> name.endsWith("placeLiquid") || name.startsWith("redirect$"));
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        if (isIn(target)) {
            applied = true;
        }
    }
}
