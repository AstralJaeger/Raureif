package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.CommandNode;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * {@code /raureif season}, {@code /raureif season set <season> [day]} and {@code /raureif climate [pos]}, and also
 * {@link WaterCommand} if a mod has something to say there. {@code /raureif} alone lists all branches that a player can use.
 *
 * <p>Other Raureif mods register the same {@code raureif} literal, and the game merges their branches. Some of
 * those are for every player. So each branch has to ask for its own permission.
 */
final class KernCommands {
    private static final Dynamic2CommandExceptionType DAY_TOO_HIGH = new Dynamic2CommandExceptionType(
            (day, max) -> Component.translatable("commands.raureif_kern.season.day_too_high", day, max));

    private KernCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
        for (Season season : Season.values()) {
            set.then(Commands.literal(key(season))
                    .executes(context -> setSeason(context.getSource(), season, 1))
                    .then(Commands.argument("day", IntegerArgumentType.integer(1))
                            .executes(context -> setSeason(
                                    context.getSource(), season, IntegerArgumentType.getInteger(context, "day")))));
        }
        if (!KernMod.WATER.isEmpty()) {
            dispatcher.register(Commands.literal("raureif").then(KernMod.WATER.create()));
        }
        dispatcher.register(Commands.literal("raureif")
                .requires(source -> canUseAny(dispatcher, source))
                .executes(context -> showHelp(dispatcher, context.getSource()))
                .then(Commands.literal("season")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> showSeason(context.getSource()))
                        .then(set))
                .then(Commands.literal("climate")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> showClimate(
                                context.getSource(), BlockPos.containing(context.getSource().getPosition())))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> showClimate(
                                        context.getSource(), BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
    }

    /** Hides the command from players who could do nothing with it, as is the case with Kern alone. */
    private static boolean canUseAny(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source) {
        return dispatcher.getRoot().getChild("raureif").getChildren().stream()
                .anyMatch(branch -> branch.canUse(source));
    }

    /**
     * One line for each command that can be used. The mod that has it brings the text, with the key
     * {@code commands.raureif.help.<name>}.
     *
     * @return the number of commands
     */
    private static int showHelp(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source) {
        List<String> names = dispatcher.getRoot().getChild("raureif").getChildren().stream()
                .filter(branch -> branch.canUse(source))
                .map(CommandNode::getName)
                .sorted()
                .toList();
        source.sendSuccess(() -> Component.translatable("commands.raureif_kern.help"), false);
        for (String name : names) {
            String command = "/raureif " + name;
            Component clickable = Component.literal(command)
                    .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)));
            source.sendSuccess(
                    () -> Component.translatableWithFallback("commands.raureif.help." + name, "%s", clickable), false);
        }
        return names.size();
    }

    /** Replaces all commands while Raureif is switched off. Every player may ask why. */
    static void registerSwitchedOff(CommandDispatcher<CommandSourceStack> dispatcher) {
        Command<CommandSourceStack> explain = context -> {
            throw new SimpleCommandExceptionType(OtherSeasonMods.message()).create();
        };
        dispatcher.register(Commands.literal("raureif")
                .executes(explain)
                .then(Commands.argument("command", StringArgumentType.greedyString())
                        .executes(explain)));
    }

    private static int showSeason(CommandSourceStack source) {
        SeasonInfo info = ClimateApi.get().season(source.getLevel());
        source.sendSuccess(() -> describe("commands.raureif_kern.season.show", info), false);
        return info.dayOfYear();
    }

    private static int setSeason(CommandSourceStack source, Season season, int day) throws CommandSyntaxException {
        int length = KernConfig.SEASON_LENGTH.getAsInt();
        if (day > length) {
            throw DAY_TOO_HIGH.create(day, length);
        }
        CalendarData data = CalendarData.of(source.getServer());
        SeasonInfo info = KernMod.CALENDAR.moveTo(source.getServer(), data.calendar(), season, day);
        data.setDirty();
        source.sendSuccess(() -> describe("commands.raureif_kern.season.set", info), true);
        return info.dayOfYear();
    }

    private static int showClimate(CommandSourceStack source, BlockPos pos) {
        ServerLevel level = source.getLevel();
        float temperature = ClimateApi.get().temperature(level, pos);
        float biome = BiomeClimate.yearlyAverage(level.getBiome(pos));
        String key = ClimateApi.get().hasSeasons(level)
                ? "commands.raureif_kern.climate.show"
                : "commands.raureif_kern.climate.show_without_seasons";
        source.sendSuccess(
                () -> Component.translatable(
                        key, pos.getX(), pos.getY(), pos.getZ(), formatDegrees(temperature), formatDegrees(biome)),
                false);
        Set<ResourceLocation> conditions = ClimateApi.get().conditions(level);
        if (!conditions.isEmpty()) {
            source.sendSuccess(
                    () -> Component.translatable(
                            "commands.raureif_kern.climate.conditions",
                            ComponentUtils.formatList(conditions, KernCommands::conditionName)),
                    false);
        }
        if (ClimateApi.get() instanceof ClimateApiImpl climate) {
            Map<ResourceLocation, Float> modifiers = climate.modifiersAt(level, pos);
            if (!modifiers.isEmpty()) {
                source.sendSuccess(
                        () -> Component.translatable(
                                "commands.raureif_kern.climate.modifiers",
                                ComponentUtils.formatList(modifiers.entrySet(), KernCommands::describeModifier)),
                        false);
            }
        }
        return Math.round(temperature);
    }

    private static Component describeModifier(Map.Entry<ResourceLocation, Float> modifier) {
        ResourceLocation id = modifier.getKey();
        Component degrees = formatDegrees(modifier.getValue());
        return Component.translatable(
                "commands.raureif_kern.climate.modifier",
                Component.translatableWithFallback(id.toLanguageKey("modifier"), id.toString()),
                degrees.getString().startsWith("-") ? degrees : Component.literal("+").append(degrees));
    }

    private static Component formatDegrees(float degrees) {
        return LocalNumbers.exactly(degrees, 1);
    }

    private static Component describe(String translationKey, SeasonInfo info) {
        return Component.translatable(
                translationKey,
                seasonName(info.season()),
                info.dayOfSeason(),
                info.seasonLength(),
                info.year());
    }

    /** With the ID, because some settings ask for it. Other mods can translate their conditions, but do not have to. */
    private static Component conditionName(ResourceLocation condition) {
        String id = condition.toString();
        return Component.translatable(
                "commands.raureif_kern.climate.condition",
                Component.translatableWithFallback(condition.toLanguageKey("condition"), id),
                id);
    }

    static Component seasonName(Season season) {
        return Component.translatable("season.raureif_kern." + key(season));
    }

    private static String key(Season season) {
        return season.name().toLowerCase(Locale.ROOT);
    }
}
