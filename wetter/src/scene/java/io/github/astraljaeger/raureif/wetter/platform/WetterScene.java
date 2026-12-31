package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.HoarFrost;
import java.util.Map;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** What only this mod knows when somebody wants to take a picture. For the project "pictures". */
public final class WetterScene {
    private WetterScene() {}

    /**
     * Chunks whose snow and ice still have to be brought up to date. Only on the server thread.
     *
     * @return -1 if nobody has looked at this dimension yet
     */
    public static int chunksWaiting(ServerLevel level) {
        PerLevel<?> dimensions = ObfuscationReflectionHelper.getPrivateValue(CatchUp.class, CatchUp.INSTANCE, "dimensions");
        Object dimension = dimensions == null ? null : dimensions.known(level);
        return dimension == null ? -1 : waiting(dimension.getClass(), dimension).size();
    }

    private static <T> Map<?, ?> waiting(Class<T> type, Object dimension) {
        return ObfuscationReflectionHelper.getPrivateValue(type, type.cast(dimension), "waiting");
    }

    /** As the setting of a player, but only until the game ends. */
    public static void showHoarfrost(boolean show) {
        WetterClientConfig.HOARFROST.set(show);
    }

    /** Hoarfrost comes and goes slowly. After this, it is as for a player who joins now. */
    public static void skipFrost() {
        HoarFrost frost = ObfuscationReflectionHelper.getPrivateValue(HoarFrostOnScreen.class, null, "FROST");
        Objects.requireNonNull(frost).forget();
    }
}
