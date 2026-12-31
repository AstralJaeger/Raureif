package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.brigadier.CommandDispatcher;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** {@code /raureif biomes}: how large everything is in this world, and why. For operators. */
final class WeiteCommand {
    private static final String PREFIX = "commands.raureif_weite.biomes.";

    private WeiteCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("raureif")
                .then(Commands.literal("biomes")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> show(context.getSource()))));
    }

    /** @return the number of dimensions that are larger */
    private static int show(CommandSourceStack source) {
        WorldFactors world = WorldFactors.current();
        if (world == null) {
            return 0; // cannot happen while commands run
        }
        Map<ResourceKey<Level>, WorldFactors.Size> sizes = new TreeMap<>(world.sizes());
        int larger = 0;
        for (Map.Entry<ResourceKey<Level>, WorldFactors.Size> entry : sizes.entrySet()) {
            Component dimension = Component.literal(entry.getKey().location().toString());
            WorldFactors.Size size = entry.getValue();
            if (size.factors().isUsual()) {
                send(source, "usual", dimension);
            } else {
                larger++;
                Factors factors = size.factors();
                send(
                        source,
                        "larger",
                        dimension,
                        number(factors.climate()),
                        number(factors.mountains()),
                        number(factors.continents()));
            }
            switch (size.note()) {
                case FAILED -> warn(source, "failed", number(size.asked().climate()), number(size.asked().mountains()), number(size.asked().continents()));
                case NO_NOISES -> send(source, "no_noises");
                case LARGE_BIOMES -> send(source, "large_biomes");
                case OTHER_LAND -> send(source, "other_land");
                case PLANNED -> send(source, "planned");
                case LARGER -> {}
            }
            Collection<Part> broken = world.broken(entry.getKey());
            if (!broken.isEmpty()) {
                warn(
                        source,
                        "broken",
                        ComponentUtils.formatList(broken, part -> Texts.of("part.raureif_weite." + part.id())));
            }
        }
        if (sizes.isEmpty()) {
            send(source, world.isOlder() ? "older" : "all_usual");
        }
        send(source, "settings");
        return larger;
    }

    /** Once when an operator or the owner of the world joins, because nobody reads logs. */
    static void warn(ServerPlayer player) {
        WorldFactors world = WorldFactors.current();
        if (world != null
                && world.hasProblem()
                && (player.hasPermissions(Commands.LEVEL_GAMEMASTERS)
                        || player.server.isSingleplayerOwner(player.getGameProfile()))) {
            player.sendSystemMessage(
                    Texts.of("message.raureif_weite.problem").withStyle(ChatFormatting.YELLOW));
        }
    }

    /** Without decimal places if there are none. The decimal sign is a text, because it depends on the language of the player. */
    private static Component number(double value) {
        String[] parts = Double.toString(value).split("\\.");
        return value == Math.rint(value)
                ? Component.literal(Integer.toString((int) value))
                : Texts.of("number.raureif_weite.decimal", parts[0], parts[1]);
    }

    private static void send(CommandSourceStack source, String key, Object... arguments) {
        source.sendSuccess(() -> Texts.of(PREFIX + key, arguments), false);
    }

    private static void warn(CommandSourceStack source, String key, Object... arguments) {
        source.sendSuccess(() -> Texts.of(PREFIX + key, arguments).withStyle(ChatFormatting.YELLOW), false);
    }
}
