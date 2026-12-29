package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome.Precipitation;

/**
 * Lets advancements ask whether a player is there while a weather event is running. It looks every few seconds as long as
 * there is one, so players can also join, wake up or go outside in the middle of it.
 *
 * <p>Events that an operator has started do not count, and previews are only shown to a client.
 */
final class WeatherEventTrigger extends SimpleCriterionTrigger<WeatherEventTrigger.Conditions> {
    static final WeatherEventTrigger INSTANCE = new WeatherEventTrigger(ClimateApi.get());

    /** Ticks between two looks. The shortest event takes 2 minutes. */
    static final int INTERVAL = 100;

    private final ClimateApi climate;
    private int ticks;

    private WeatherEventTrigger(ClimateApi climate) {
        this.climate = climate;
    }

    /** Must be called once per tick, but not while Raureif is switched off. */
    void onServerTick(MinecraftServer server) {
        if (++ticks < INTERVAL) {
            return;
        }
        ticks = 0;
        for (ServerLevel level : server.getAllLevels()) {
            if (!level.players().isEmpty()) {
                look(level);
            }
        }
    }

    private void look(ServerLevel level) {
        PlannedEvent event = WeatherSchedules.INSTANCE.shownEvent(level);
        if (event == null
                || event.isManual()
                || event.phase(climate.calendarTime(level)) != PlannedEvent.Phase.ACTIVE) {
            return;
        }
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isAlive() && !player.isSpectator() && !player.isSleeping()) {
                trigger(player, conditions -> conditions.matches(climate, player, event.type()));
            }
        }
    }

    @Override
    public Codec<Conditions> codec() {
        return Conditions.CODEC;
    }

    /** What is left out does not matter. */
    record Conditions(
            Optional<ContextAwarePredicate> player, Optional<WeatherEventType> event, Optional<Boolean> sheltered)
            implements SimpleInstance {
        private static final Codec<Conditions> CODEC = StrictCodec.of(
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC
                                        .optionalFieldOf("player")
                                        .forGetter(Conditions::player),
                                StrictCodec.oneOf(WeatherEventType.class)
                                        .optionalFieldOf("event")
                                        .forGetter(Conditions::event),
                                Codec.BOOL.optionalFieldOf("sheltered").forGetter(Conditions::sheltered))
                        .apply(instance, Conditions::new)),
                List.of("player", "event", "sheltered"));

        /** The cheapest first, because most players miss only the events that are not running. */
        private boolean matches(ClimateApi climate, ServerPlayer player, WeatherEvent type) {
            ServerLevel level = player.serverLevel();
            return (event.isEmpty() || event.get().name().equals(type.name()))
                    && (sheltered.isEmpty() || sheltered.get() == climate.isSheltered(level, player.blockPosition()))
                    && reaches(type, level, player);
        }

        /** Rain, snow and hail do not fall everywhere. In a desert, there is nothing to see of them. */
        private static boolean reaches(WeatherEvent type, ServerLevel level, ServerPlayer player) {
            return switch (type) {
                case LATE_FROST, EARLY_FROST, HEATWAVE -> true;
                case HAIL -> falling(level, player) == Precipitation.RAIN;
                case BLIZZARD -> falling(level, player) == Precipitation.SNOW;
                case THUNDERSTORM -> falling(level, player) != Precipitation.NONE;
            };
        }

        private static Precipitation falling(ServerLevel level, ServerPlayer player) {
            return Snowfall.INSTANCE.falling(level, player.blockPosition());
        }
    }
}
