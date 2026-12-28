package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import net.minecraft.server.network.PlayerChunkSender;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Finds out whether chunks can wait until their snow and ice are up to date. */
public final class SendingMixinPlugin extends OptionalMixinPlugin {
    private static final String TARGET_METHOD = "collectChunksToSend";

    private static volatile boolean applied;

    static boolean isApplied() {
        return applied;
    }

    /** Makes sure that the class is loaded, and says so in the log if players will see the changes. */
    static void warnIfMissing() {
        // Loading is enough to apply the mixin.
        String sender = PlayerChunkSender.class.getSimpleName();
        if (!applied) {
            LogUtils.getLogger()
                    .warn(
                            "Players will see snow and ice change in chunks that they have just loaded, because another mod"
                                    + " has changed {}.{}.",
                            sender,
                            TARGET_METHOD);
        }
    }

    static boolean isIn(ClassNode target) {
        return calls(target, TARGET_METHOD, "raureif_wetter$waitForGround");
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        if (isIn(target)) {
            applied = true;
        }
    }
}
