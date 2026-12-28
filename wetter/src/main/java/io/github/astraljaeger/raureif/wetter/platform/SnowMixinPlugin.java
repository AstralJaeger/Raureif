package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Finds out whether all mixins for snow are in place. If one is missing, none has an effect, so that rain and snow are
 * the same for the rules of the game and for what players see.
 *
 * <p>This also covers the world of a player and those who join it. But a server cannot know what is missing on a client
 * that joins it.
 */
public final class SnowMixinPlugin extends OptionalMixinPlugin {
    /** A method of the game, and the method of the mixin that changes its answer for rain or snow. */
    enum Place {
        RAIN("Level.isRainingAt", "isRainingAt", "raureif_wetter$rainOrSnow"),
        CAULDRON("ServerLevel.tickPrecipitation", "tickPrecipitation", "raureif_wetter$fillWithRainOrSnow"),
        /** Only on clients. */
        SCREEN("Biome.getPrecipitationAt", "getPrecipitationAt", "raureif_wetter$showRainOrSnow");

        private final String name;
        private final String targetMethod;
        private final String mixinMethod;

        Place(String name, String targetMethod, String mixinMethod) {
            this.name = name;
            this.targetMethod = targetMethod;
            this.mixinMethod = mixinMethod;
        }

        /**
         * Two of the mixins only take their place after this check. They then look for the question to the biome and change
         * the answer. So they will work if both the question and the method of the mixin are there.
         */
        private boolean isIn(ClassNode target) {
            return this == SCREEN
                    ? calls(target, targetMethod, mixinMethod)
                    : calls(target, targetMethod, "getPrecipitationAt")
                            && target.methods.stream().anyMatch(method -> method.name.endsWith(mixinMethod));
        }
    }

    private static final Set<Place> APPLIED = EnumSet.noneOf(Place.class);
    private static volatile boolean complete;

    /** Whether the server may use the rule. Known once a world is loaded, because all three classes are then. */
    static boolean isInPlace() {
        return complete;
    }

    static void warnIfMissing() {
        List<String> missing = missing(APPLIED, FMLEnvironment.dist);
        if (!missing.isEmpty()) {
            LogUtils.getLogger()
                    .warn(
                            "It will rain and snow as in the normal game, because another mod has changed {}.",
                            String.join(" and ", missing));
        }
    }

    /** What is missing for the rule on this side. A dedicated server shows nothing on a screen. */
    static List<String> missing(Set<Place> applied, Dist side) {
        List<String> missing = new ArrayList<>();
        for (Place place : Place.values()) {
            if (!applied.contains(place) && (place != Place.SCREEN || side == Dist.CLIENT)) {
                missing.add(place.name);
            }
        }
        return missing;
    }

    @Override
    public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo mixin) {
        synchronized (APPLIED) {
            for (Place place : Place.values()) {
                if (place.isIn(target)) {
                    APPLIED.add(place);
                }
            }
            complete = missing(APPLIED, FMLEnvironment.dist).isEmpty();
        }
    }
}
