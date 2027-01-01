package io.github.astraljaeger.raureif.dunst.platform;


import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.dunst.domain.Air;
import io.github.astraljaeger.raureif.dunst.domain.Clearing;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * {@code /raureif air}: how the air is in the chunk of the player, where the smoke comes from, and what would help. For every
 * player. Operators can also change it with {@code set}, and list machines without an entry in the data map with {@code sources}.
 */
final class AirCommand {
    private static final String PREFIX = "commands.raureif_dunst.air.";

    /** Blocks in which a player can hear a furnace. Further away, the command would help to find hidden bases. */
    private static final double AUDIBLE = 16;

    private AirCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("raureif")
                .then(Commands.literal("air")
                        .executes(context -> show(context.getSource()))
                        .then(Commands.literal("set")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("smoke", DoubleArgumentType.doubleArg(0, Air.MOST))
                                        .executes(context -> set(
                                                context.getSource(), DoubleArgumentType.getDouble(context, "smoke")))))
                        .then(Commands.literal("sources")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(context -> showUnknown(context.getSource())))));
    }

    /** @return false if there is no smoke here at all, after saying why */
    private static boolean hasSmoke(CommandSourceStack source) {
        String reason = AirRules.hasOtherMod()
                ? "other_mod"
                : !AirRules.INSTANCE.isOn() ? "switched_off" : !AirRules.hasAir(source.getLevel()) ? "no_sky" : null;
        if (reason != null) {
            send(source, reason);
        }
        return reason == null;
    }

    private static LevelChunk chunk(CommandSourceStack source) throws CommandSyntaxException {
        BlockPos pos = pos(source);
        LevelChunk chunk = AirRules.chunk(source.getLevel(), pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            throw BlockPosArgument.ERROR_NOT_LOADED.create(); // only possible with /execute
        }
        return chunk;
    }

    /** A little higher, for players who stand on something such as farmland. */
    private static BlockPos pos(CommandSourceStack source) {
        return BlockPos.containing(source.getPosition().add(0, 0.2, 0));
    }

    /** @return the smoke, rounded */
    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        if (!hasSmoke(source)) {
            return 0;
        }
        ServerLevel level = source.getLevel();
        LevelChunk chunk = chunk(source);
        int stage = AirRules.INSTANCE.stage(level, chunk);
        int smoke = (int) Math.round(AirRules.INSTANCE.smoke(level, chunk));
        if (stage == Stages.HEAVY) {
            send(source, "here.most", stageName(stage), smoke);
        } else {
            send(source, "here", stageName(stage), smoke, stageName(stage + 1), (int) AirRules.stages().from(stage + 1));
        }
        BlockPos pos = pos(source);
        List<Burning.Source> burning = Burning.sources(chunk);
        burning.removeIf(each -> !each.pos().closerThan(pos, AUDIBLE));
        if (!burning.isEmpty()) {
            double perMinute =
                    burning.stream().mapToDouble(Burning.Source::smoke).sum() * DunstConfig.AMOUNT.getAsDouble();
            // Filters must only be asked for smoke that is really there, so nobody knows here what they hold back.
            String key = AirRules.INSTANCE.filters.isEmpty() ? "burning" : "burning.unfiltered";
            send(source, key, burning.size(), number(perMinute));
        }
        if (smoke > 0) {
            Clearing clearing = AirRules.INSTANCE.measure(level, chunk);
            send(source, "clearing", number(100 * (level.isRaining() ? clearing.rain() : clearing.dry())));
        }
        BlockPos surface = AirRules.surface(chunk);
        if (AcidRain.isComing(level, chunk) && level.getBiome(surface).value().hasPrecipitation()) {
            int growth = (int) Math.round(100 * AcidRain.growth(stage));
            if (AirClockData.clock(level).rainingFor() == 0 || !level.isRainingAt(surface)) {
                send(source, "acid_rain", growth);
            } else if (AcidRain.isAllowed(level, chunk)) { // or another mod has prevented it
                boolean isFalling = AcidRain.INSTANCE.falls(level, chunk, surface);
                send(source, isFalling ? "acid_rain.falling" : "acid_rain.coming", growth);
            }
        }
        float warmth = FrostWarmth.INSTANCE.offset(level, pos);
        if (warmth > 0) {
            send(source, "frost", number(warmth));
        }
        if (stage >= Stages.HAZE) {
            send(source, "advice");
        }
        return smoke;
    }

    private static int set(CommandSourceStack source, double smoke) throws CommandSyntaxException {
        if (!hasSmoke(source)) {
            return 0;
        }
        ServerLevel level = source.getLevel();
        LevelChunk chunk = chunk(source);
        AirRules.INSTANCE.add(level, chunk, smoke - AirRules.INSTANCE.smoke(level, chunk));
        int stage = AirRules.INSTANCE.stage(level, chunk);
        int now = (int) Math.round(AirRules.INSTANCE.smoke(level, chunk));
        source.sendSuccess(() -> Component.translatable(PREFIX + "set", now, stageName(stage)), true);
        return now;
    }

    /** @return the number of machines */
    private static int showUnknown(CommandSourceStack source) throws CommandSyntaxException {
        Map<String, Integer> unknown = Burning.unknown(chunk(source));
        if (unknown.isEmpty()) {
            send(source, "sources.none");
            return 0;
        }
        send(source, "sources");
        unknown.forEach((block, count) -> send(source, "sources.entry", count, block));
        return unknown.values().stream().mapToInt(Integer::intValue).sum();
    }

    static Component stageName(int stage) {
        return Component.translatable("air.raureif_dunst."
                + AirRules.quality(stage).name().toLowerCase(Locale.ROOT));
    }

    /** One decimal place at most, and none if it is zero. */
    private static Component number(double value) {
        return LocalNumbers.atMost(value, 1);
    }

    private static void send(CommandSourceStack source, String key, Object... arguments) {
        source.sendSuccess(() -> Component.translatable(PREFIX + key, arguments), false);
    }
}
