package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Lets rain fall as snow where it is cold, on the server, and tells clients whether they should show it. */
public final class Snowfall {
    static final Snowfall INSTANCE = new Snowfall(ClimateApi.get());

    private final ClimateApi climate;

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, SnowPayload> sent = new WeakHashMap<>();

    /** Whether the temperature is being asked for. */
    private boolean asking;

    private final PerLevel<Answers> answers = new PerLevel<>(level -> new Answers());

    Snowfall(ClimateApi climate) {
        this.climate = climate;
    }

    /** Rain or snow at the places that were asked for last. */
    static final class Answers {
        /** Ticks that an answer counts. So a change that nothing tells of, such as another biome, takes a second. */
        private static final int LIFETIME = 20;

        /** Enough for about 4,000 creatures. More only make it slower. */
        private static final int SIZE = 1 << 13;

        /** Slots next to each other that a place can have. With one, every fifth of 2,000 places would lose its answer. */
        static final int WAYS = 8;

        /**
         * Places above each other share their slots, 8 blocks high. The game asks for the feet and the head of a creature,
         * and most of the time is spent waiting for the memory of the first one.
         */
        private static final long SAME_SLOTS = ~7L;

        /**
         * Two numbers for each slot: the place, and then the game time of the answer, doubled, plus 1 for snow. Next to each
         * other for the same reason.
         */
        private final long[] slots = new long[2 * SIZE];

        /** Game time of the last answer that was snow. Where it only rains, none has to be looked for. */
        private long lastSnow = Long.MIN_VALUE;

        private Set<ResourceLocation> conditions = Set.of();
        private boolean night;
        private long calendarTime;

        Answers() {
            forget();
        }

        void forget() {
            Arrays.fill(slots, Long.MIN_VALUE);
            lastSnow = Long.MIN_VALUE;
        }

        /** Whether any answer can still be snow. The game time can also be set back, and then all of them count again. */
        boolean mayHaveSnow(long time) {
            return lastSnow != Long.MIN_VALUE && time - lastSnow < LIFETIME;
        }

        private long place(int slot) {
            return slots[2 * slot];
        }

        private long entry(int slot) {
            return slots[2 * slot + 1];
        }

        /** The first slot that a place can have. */
        static int slot(long place) {
            return (int) ((place & SAME_SLOTS) * 0x9E3779B97F4A7C15L >>> 64 - 13) & -WAYS;
        }

        /** The game time can also be set back. */
        private boolean counts(int slot, long time) {
            long age = time - (entry(slot) >> 1);
            return entry(slot) != Long.MIN_VALUE && age >= 0 && age < LIFETIME;
        }

        /** The slot with the answer for a place, or -1 if it is not known or too old. */
        int find(long place, long time) {
            int first = slot(place);
            for (int slot = first; slot < first + WAYS; slot++) {
                if (place(slot) == place && counts(slot, time)) {
                    return slot;
                }
            }
            return -1;
        }

        boolean isSnow(int slot) {
            return (entry(slot) & 1) != 0;
        }

        /** Replaces the last answer for the same place, or else one that does not count any more, or else the oldest. */
        void remember(long place, long time, boolean snow) {
            int first = slot(place);
            int chosen = first;
            for (int slot = first; slot < first + WAYS; slot++) {
                if (place(slot) == place) {
                    chosen = slot;
                    break;
                }
                if (counts(chosen, time) && (!counts(slot, time) || entry(slot) < entry(chosen))) {
                    chosen = slot;
                }
            }
            if (snow) {
                lastSnow = Math.max(lastSnow, time);
            }
            slots[2 * chosen] = place;
            slots[2 * chosen + 1] = time << 1 | (snow ? 1 : 0);
        }
    }

    /**
     * Called by the mixins when the game has asked a biome for rain or snow.
     *
     * @param vanilla the answer of the game. On a client, SnowOnScreen may have changed it already.
     */
    public static Precipitation rainOrSnow(Level level, BlockPos pos, Precipitation vanilla) {
        return level instanceof ServerLevel serverLevel
                // Mods that move creatures on other threads get the answer the slow way.
                ? serverLevel.getServer().isSameThread()
                        ? INSTANCE.remembered(serverLevel, pos, vanilla)
                        : INSTANCE.change(serverLevel, pos, vanilla)
                : ClientSnow.inRules(ClimateApi.get(), level, pos, vanilla);
    }

    /**
     * Called by the mixin before the game finds out whether rain reaches a place. Where it has just been snow, no rain can
     * fall, whatever is above. This is much faster, and the game asks twice for each creature then.
     */
    public static boolean isKnownToSnow(Level level, BlockPos pos) {
        return level instanceof ServerLevel serverLevel
                && serverLevel.getServer().isSameThread()
                && INSTANCE.remembersSnow(serverLevel, pos);
    }

    boolean remembersSnow(ServerLevel level, BlockPos pos) {
        Answers known = answers.known(level);
        if (known == null || !isByTemperature(level)) {
            return false;
        }
        long time = level.getGameTime();
        if (!known.mayHaveSnow(time)) {
            return false;
        }
        int slot = known.find(pos.asLong(), time);
        return slot >= 0 && known.isSnow(slot);
    }

    /**
     * The same as {@link #change}, but it remembers its answers for a short time. The game asks twice per tick for each
     * creature under the open sky while something falls, and most of them stand still.
     */
    Precipitation remembered(ServerLevel level, BlockPos pos, Precipitation vanilla) {
        if (vanilla == Precipitation.NONE || asking || !isByTemperature(level)) {
            return vanilla;
        }
        Answers known = answers.of(level);
        long place = pos.asLong();
        long time = level.getGameTime();
        int slot = known.find(place, time);
        if (slot >= 0) {
            return known.isSnow(slot) ? Precipitation.SNOW : Precipitation.RAIN;
        }
        Precipitation answer = change(level, pos, vanilla);
        known.remember(place, time, answer == Precipitation.SNOW);
        return answer;
    }

    Precipitation change(ServerLevel level, BlockPos pos, Precipitation vanilla) {
        // A modifier of another mod can depend on rain, and would then ask itself for ever.
        if (vanilla == Precipitation.NONE || asking || !isByTemperature(level)) {
            return vanilla;
        }
        asking = true;
        try {
            return SnowRule.isSnow(climate.temperature(level, pos)) ? Precipitation.SNOW : Precipitation.RAIN;
        } finally {
            asking = false;
        }
    }

    /** For tests, which change the climate many times within one tick. */
    void forget() {
        answers.clear();
    }

    /** Nightfall, a new date and weather events count at once. */
    private void forgetOld(ServerLevel level, Answers known) {
        Set<ResourceLocation> conditions = climate.conditions(level);
        boolean night = climate.isNight(level);
        long time = climate.calendarTime(level);
        if (night != known.night || Math.abs(time - known.calendarTime) > 1 || !conditions.equals(known.conditions)) {
            known.forget();
        }
        known.conditions = conditions;
        known.night = night;
        known.calendarTime = time;
    }

    /** Whether it would be rain that falls here, if there is any. Without looking for a roof. */
    boolean isRainy(ServerLevel level, BlockPos pos) {
        return falling(level, pos) == Precipitation.RAIN;
    }

    /** What falls here when it rains in the dimension. Without looking for a roof. */
    Precipitation falling(ServerLevel level, BlockPos pos) {
        return change(level, pos, level.getBiome(pos).value().getPrecipitationAt(pos));
    }

    boolean isByTemperature(ServerLevel level) {
        return climate.isActive()
                && WetterConfig.SNOW.getAsBoolean()
                && SnowMixinPlugin.isInPlace()
                && climate.hasSeasons(level);
    }

    void onServerTick(ServerTickEvent.Post event) {
        if (climate.isActive()) {
            answers.forEach(this::forgetOld);
            tick(event.getServer().getPlayerList().getPlayers());
        }
    }

    /** Sends only a difference. A client that knows nothing about its dimension shows vanilla. */
    private void tick(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            ServerLevel level = player.serverLevel();
            SnowPayload last = sent.get(player.connection);
            boolean known = last != null && last.dimension() == level.dimension() && last.byTemperature();
            boolean now = isByTemperature(level);
            // Every real client has the channel. Players that other mods or their tests create may not.
            if (now != known && player.connection.hasChannel(SnowPayload.TYPE)) {
                SnowPayload payload = new SnowPayload(level.dimension(), now);
                sent.put(player.connection, payload);
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }
}
