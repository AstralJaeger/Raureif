package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.wasser.api.DroughtEndedEvent;
import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock.Change;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Lets time pass for the water: what comes back, what a drought holds back, and which water waits no longer. */
final class Droughts {
    static final Droughts INSTANCE = new Droughts(ClimateApi.get());

    /** Kern shows it with {@code /raureif climate}, and tells other mods. */
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "drought");

    /** For players who stand in the rain that ends a drought. */
    static final PlayerTrigger RAIN_AFTER_DROUGHT = new PlayerTrigger();

    /** Ticks between two looks. Nothing here has to be faster. */
    static final int INTERVAL = 20;

    private static final int TICKS_PER_DAY = 24_000;

    /** Ticks to go outside after the rain has begun. */
    private static final int FIRST_RAIN = 1_200;

    private final ClimateApi climate;

    /** When rain has ended a drought, in game time. */
    private final Map<ServerLevel, Long> ended = new WeakHashMap<>();

    private int ticks;

    private Droughts(ClimateApi climate) {
        this.climate = climate;
    }

    /** Whether there is one, and it matters. */
    boolean isDrought(ServerLevel level) {
        return WaterRules.INSTANCE.isOn() && WaterRules.INSTANCE.isDrought(level);
    }

    void onServerTick(ServerTickEvent.Post event) {
        if (!climate.isActive() || ++ticks < INTERVAL) {
            return;
        }
        ticks = 0;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            pass(level);
            WaitingWater.of(level).wake(level);
        }
        DroughtSync.INSTANCE.tick(event.getServer().getPlayerList().getPlayers());
    }

    private void pass(ServerLevel level) {
        Set<ResourceLocation> conditions = climate.conditions(level);
        boolean isRaining = conditions.contains(ClimateApi.RAIN);
        // Also while water is not limited, so that a drought ends for everybody who has heard of it.
        boolean hasDroughts =
                WaterRules.INSTANCE.isOn() && WasserConfig.DROUGHT.getAsBoolean() && climate.hasSeasons(level);
        WaterClock.Weather weather = new WaterClock.Weather(
                isRaining,
                hasDroughts && isHot(conditions),
                hasDroughts && climate.season(level).season() == Season.SUMMER,
                canRain(level),
                (long) WasserConfig.DRY_DAYS.getAsInt() * TICKS_PER_DAY,
                hasDroughts);
        WaterClockData data = WaterClockData.of(level.getDataStorage());
        Change change = data.clock()
                .advance(climate.calendarTime(level), 2 * INTERVAL, weather, () -> !NeoForge.EVENT_BUS
                        .post(new DroughtStartingEvent(level))
                        .isCanceled());
        data.setDirty();
        if (change == Change.DROUGHT_ENDED || change == Change.DROUGHT_ENDED_BY_RAIN) {
            boolean byRain = change == Change.DROUGHT_ENDED_BY_RAIN;
            if (byRain) {
                ended.put(level, level.getGameTime());
            }
            NeoForge.EVENT_BUS.post(new DroughtEndedEvent(level, byRain));
        }
        if (isRaining) {
            rewardFirstRain(level);
        }
    }

    /** Whether it makes sense to wait for rain. */
    static boolean canRain(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)
                && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling();
    }

    private static boolean isHot(Set<ResourceLocation> conditions) {
        for (String id : WasserConfig.HEAT.get()) {
            if (conditions.contains(ResourceLocation.tryParse(id))) {
                return true;
            }
        }
        return false;
    }

    /** Only for tests, which run many droughts within one tick. */
    void forgetRain() {
        ended.clear();
    }

    private void rewardFirstRain(ServerLevel level) {
        Long since = ended.get(level);
        if (since == null) {
            return;
        }
        if (level.getGameTime() - since > FIRST_RAIN) {
            ended.remove(level);
            return;
        }
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive() && !player.isSpectator() && level.isRainingAt(player.blockPosition().above())) {
                RAIN_AFTER_DROUGHT.trigger(player);
            }
        }
    }
}
