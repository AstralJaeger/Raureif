package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Other mods that bring their own seasons. Next to one of them, all Raureif mods are switched off: everything stays
 * registered, so no world loses data, but nothing has an effect.
 */
final class OtherSeasonMods {
    /** The same text twice: the game uses {@code %1$s} for the names, and NeoForge's warning screen {@code {0}}. */
    static final String MESSAGE_KEY = "message.raureif_kern.switched_off";

    static final String LOAD_WARNING_KEY = "loadwarning.raureif_kern.switched_off";

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final List<String> IDS = List.of("sereneseasons", "homeostaticseasons", "eclipticseasons");

    // The mod list is complete before the first mod is constructed, and does not change afterwards.
    private static volatile List<String> installed = find(ModList.get()::isLoaded);

    private OtherSeasonMods() {}

    static List<String> find(Predicate<String> isLoaded) {
        return IDS.stream().filter(isLoaded).toList();
    }

    /** Whether Raureif has to be switched off. Cheap enough for every tick. */
    static boolean isAnyInstalled() {
        return !installed.isEmpty();
    }

    /** Only for tests, which cannot install other mods. */
    static void setInstalled(List<String> ids) {
        installed = ids;
    }

    /** The names of the other mods, as shown to players. Joined with a plus, because all of them have to go. */
    static String names() {
        return installed.stream()
                .map(id -> ModList.get()
                        .getModContainerById(id)
                        .map(mod -> mod.getModInfo().getDisplayName())
                        .orElse(id))
                .collect(Collectors.joining(" + "));
    }

    /** Says why Raureif is switched off, and what to do about it. */
    static Component message() {
        return Component.translatable(MESSAGE_KEY, names());
    }

    static void warnInLog() {
        LOGGER.warn(message().getString());
    }

    /** Tells a player who joins, but only one who can do something about it. */
    static void warn(ServerPlayer player) {
        if (player.hasPermissions(Commands.LEVEL_GAMEMASTERS)
                || player.server.isSingleplayerOwner(player.getGameProfile())) {
            player.sendSystemMessage(message().copy().withStyle(ChatFormatting.YELLOW));
        }
    }
}
