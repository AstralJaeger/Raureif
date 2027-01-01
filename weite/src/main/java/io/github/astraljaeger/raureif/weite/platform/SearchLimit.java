package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.weite.domain.SearchTime;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

/**
 * Gives up a search for a structure or biome that takes too long. The server stands still during a search, and larger climate
 * zones make some of them much longer.
 */
public final class SearchLimit {
    /** Players this close to the middle of a search are told, in blocks: at a villager, a chest or a command. */
    private static final int NEARBY = 16;

    private static SearchTime time = new SearchTime();
    private static LongSupplier clock = System::nanoTime;

    /** Only while a search with a limit runs. */
    private static final ThreadLocal<SearchLimit> CURRENT = new ThreadLocal<>();

    private final long end;
    private boolean isOver;

    @Nullable
    private Holder<Biome> last;

    private SearchLimit(long end) {
        this.end = end;
    }

    // Called by the mixins

    /** Around a search of the game. It returns null if nothing was found. */
    @Nullable
    public static <T> T search(ServerLevel level, BlockPos from, Supplier<T> search) {
        if (CURRENT.get() != null || !isLimited(level)) {
            return search.get();
        }
        long begin = clock.getAsLong();
        long left = time.left(
                level.getServer().getTickCount(), TimeUnit.SECONDS.toNanos(WeiteConfig.MAX_SECONDS.getAsInt()));
        SearchLimit limit = new SearchLimit(begin + left);
        CURRENT.set(limit);
        T found;
        try {
            found = search.get();
        } finally {
            CURRENT.remove();
            time.use(clock.getAsLong() - begin);
        }
        if (found == null && limit.isOver) {
            tell(level, from);
        }
        return found;
    }

    /** Whether to skip a place, because there is no time left to look at it. */
    public static boolean isOver() {
        SearchLimit limit = CURRENT.get();
        return limit != null && limit.checkTime();
    }

    /** The next biome of a search, or the last one again if there is no time left. That one was not the right one. */
    public static Holder<Biome> next(Supplier<Holder<Biome>> biome) {
        SearchLimit limit = CURRENT.get();
        if (limit == null) {
            return biome.get();
        }
        if (limit.last == null || !limit.checkTime()) {
            limit.last = biome.get();
        }
        return limit.last;
    }

    /** Begins again, for another world. Tests also bring a clock that does not depend on the computer. */
    static void forget(LongSupplier nanos) {
        time = new SearchTime();
        clock = nanos;
    }

    private boolean checkTime() {
        isOver = isOver || clock.getAsLong() - end >= 0;
        return isOver;
    }

    private static boolean isLimited(ServerLevel level) {
        return switch (WeiteConfig.LIMIT.get()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case LARGER_WORLDS -> {
                WorldFactors world = WorldFactors.current();
                yield world != null && world.isLarger(level.dimension());
            }
        };
    }

    private static void tell(ServerLevel level, BlockPos from) {
        int seconds = WeiteConfig.MAX_SECONDS.getAsInt();
        LogUtils.getLogger()
                .info(
                        "A search for a structure or biome from {} in {} was given up. Searches soon after each other share {} seconds.",
                        from.toShortString(),
                        level.dimension().location(),
                        seconds);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(from, NEARBY)) {
                player.sendSystemMessage(Texts.of("message.raureif_weite.search_given_up"));
            }
        }
    }
}
