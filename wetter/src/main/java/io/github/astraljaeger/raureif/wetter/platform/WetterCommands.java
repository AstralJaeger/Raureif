package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainSpell;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /raureif event}, {@code /raureif event start <event>}, {@code /raureif event stop} and
 * {@code /raureif event preview <event>}, all for operators only. {@link GrowthCommand} and
 * {@link WaterCommand} are for every player.
 */
final class WetterCommands {
    private static final String PREFIX = "commands.raureif_wetter.event.";

    /** More would fill the chat, because a long season can have dozens of events. */
    private static final int LISTED_EVENTS = 5;

    private static final SimpleCommandExceptionType NO_WEATHER =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "no_weather"));
    private static final SimpleCommandExceptionType NOTHING_TO_STOP =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "nothing_to_stop"));
    private static final SimpleCommandExceptionType NOT_A_PLAYER =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "preview.not_a_player"));
    private static final SimpleCommandExceptionType REAL_EVENT =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "preview.real_event"));
    private static final DynamicCommandExceptionType SWITCHED_OFF = new DynamicCommandExceptionType(
            event -> Component.translatable(PREFIX + "switched_off", event));
    private static final DynamicCommandExceptionType CANCELLED =
            new DynamicCommandExceptionType(event -> Component.translatable(PREFIX + "cancelled", event));
    private static final DynamicCommandExceptionType SKY_HELD =
            new DynamicCommandExceptionType(event -> Component.translatable(PREFIX + "sky_held", event));
    private static final DynamicCommandExceptionType NO_OWN_SKY =
            new DynamicCommandExceptionType(event -> Component.translatable(PREFIX + "no_own_sky", event));

    private WetterCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> start = Commands.literal("start");
        LiteralArgumentBuilder<CommandSourceStack> preview = Commands.literal("preview");
        for (WeatherEvent type : WeatherEvent.values()) {
            start.then(Commands.literal(type.id()).executes(context -> start(context.getSource(), type)));
            preview.then(Commands.literal(type.id()).executes(context -> preview(context.getSource(), type)));
        }
        // The game merges this with Kern's commands. Each branch has its own permission.
        dispatcher.register(Commands.literal("raureif")
                .then(GrowthCommand.create())
                .then(WaterCommand.create())
                .then(Commands.literal("event")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> list(context.getSource()))
                        .then(start)
                        .then(preview)
                        .then(Commands.literal("stop").executes(context -> stop(context.getSource())))));
    }

    /** Shows the running or announced event, the next few that are planned, and the next rain. */
    private static int list(CommandSourceStack source) throws CommandSyntaxException {
        SeasonSchedule schedule = schedule(source);
        long time = ClimateApi.get().calendarTime(source.getLevel());
        Optional<PlannedEvent> current = schedule.current(time);
        List<PlannedEvent> planned = schedule.events().stream()
                .filter(event -> event.phase(time) == PlannedEvent.Phase.PLANNED)
                .toList();
        source.sendSuccess(
                () -> Component.translatable(
                        PREFIX + (current.isEmpty() && planned.isEmpty() ? "none" : "list"),
                        schedule.dayOfSeason(time),
                        schedule.seasonLength()),
                false);
        current.ifPresent(event -> source.sendSuccess(() -> describe(schedule, event, time), false));
        planned.stream()
                .limit(LISTED_EVENTS)
                .forEach(event -> source.sendSuccess(() -> describe(schedule, event, time), false));
        if (planned.size() > LISTED_EVENTS) {
            source.sendSuccess(() -> Component.translatable(PREFIX + "more", planned.size() - LISTED_EVENTS), false);
        }
        if (WetterConfig.RAIN.getAsBoolean() && !schedule.rain().isEmpty()) {
            source.sendSuccess(() -> describeRain(schedule, time), false);
        }
        return planned.size() + (current.isPresent() ? 1 : 0);
    }

    private static int start(CommandSourceStack source, WeatherEvent type) throws CommandSyntaxException {
        SeasonSchedule schedule = schedule(source);
        if (WetterConfig.maximum(type) == 0) {
            throw SWITCHED_OFF.create(EventTexts.name(type));
        }
        ServerLevel level = source.getLevel();
        if (type.needsSky() && !WeatherSchedules.hasOwnSky(level)) {
            throw NO_OWN_SKY.create(EventTexts.name(type));
        }
        if (type == WeatherEvent.BLIZZARD && WeatherSchedules.isSkyHeld(level)) {
            // It would be called off at once, but the events that it replaces would be gone.
            throw SKY_HELD.create(EventTexts.name(type));
        }
        int removed = WeatherSchedules.INSTANCE
                .start(level, schedule, type)
                .orElseThrow(() -> CANCELLED.create(EventTexts.name(type)));
        long time = ClimateApi.get().calendarTime(level);
        long end = schedule.current(time).orElseThrow().end();
        source.sendSuccess(() -> Component.translatable(PREFIX + "started", EventTexts.name(type), duration(end - time)), true);
        if (removed > 0) {
            source.sendSuccess(() -> Component.translatable(PREFIX + "removed", removed), true);
        }
        return 1;
    }

    private static int stop(CommandSourceStack source) throws CommandSyntaxException {
        SeasonSchedule schedule = schedule(source);
        PlannedEvent stopped = WeatherSchedules.INSTANCE
                .stop(source.getLevel(), schedule)
                .orElseThrow(NOTHING_TO_STOP::create);
        source.sendSuccess(() -> Component.translatable(PREFIX + "stopped", EventTexts.name(stopped.type())), true);
        return 1;
    }

    /** Shows the warning and the event to the player who asks. In any dimension, and without changing the plan. */
    private static int preview(CommandSourceStack source, WeatherEvent type) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            throw NOT_A_PLAYER.create();
        }
        if (WeatherSchedules.INSTANCE.notice(player.serverLevel()) != null) {
            throw REAL_EVENT.create();
        }
        EventSync.INSTANCE.preview(player, type);
        source.sendSuccess(
                () -> Component.translatable(
                        PREFIX + "preview", EventTexts.name(type), EventSync.PREVIEW_TICKS / 20),
                false);
        return 1;
    }

    private static SeasonSchedule schedule(CommandSourceStack source) throws CommandSyntaxException {
        return WeatherSchedules.INSTANCE.current(source.getLevel()).orElseThrow(NO_WEATHER::create);
    }

    private static Component describe(SeasonSchedule schedule, PlannedEvent event, long time) {
        PlannedEvent.Phase phase = event.phase(time);
        long remaining = (phase == PlannedEvent.Phase.ACTIVE ? event.end() : event.start()) - time;
        return Component.translatable(
                PREFIX + "phase." + phase.name().toLowerCase(Locale.ROOT),
                EventTexts.name(event.type()),
                schedule.dayOfSeason(event.start()),
                duration(remaining));
    }

    /** One line for the whole season, because there can be many spells. */
    private static Component describeRain(SeasonSchedule schedule, long time) {
        List<RainSpell> left = schedule.rainFrom(time);
        if (left.isEmpty()) {
            return Component.translatable(PREFIX + "rain.over");
        }
        RainSpell next = left.get(0);
        if (next.start() > time) {
            return Component.translatable(
                    PREFIX + "rain.planned",
                    left.size(),
                    schedule.dayOfSeason(next.start()),
                    duration(next.start() - time));
        }
        return Component.translatable(PREFIX + "rain.active", duration(next.end() - time), left.size() - 1);
    }

    /** Playing time, rounded up to minutes. */
    static Component duration(long ticks) {
        long minutes = (ticks + 1199) / 1200;
        return minutes < 60
                ? Component.translatable(PREFIX + "minutes", minutes)
                : Component.translatable(PREFIX + "hours", minutes / 60, minutes % 60);
    }
}
