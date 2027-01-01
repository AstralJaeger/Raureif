package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Other mods that give players a body temperature of their own. Next to one of them, players do not feel the heat and cold
 * of Hitze, so that they never suffer twice for the same reason. Everything else in Raureif goes on.
 *
 * <p>Only what is installed on the server counts. Which mods belong here is explained in wiki/dev/how-it-is-built.md.
 */
final class OtherTemperatureMods {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final List<String> IDS = List.of(
            "cold_sweat",
            "toughasnails",
            "homeostatic",
            "legendarysurvivaloverhaul",
            "survive",
            "frostiful",
            "scorchful",
            "frozify",
            "tfcambiental",
            "thermia");

    // The mod list is complete before the first mod is constructed, and does not change afterwards.
    private static volatile List<String> installed = find(ModList.get()::isLoaded);

    private OtherTemperatureMods() {}

    static List<String> find(Predicate<String> isLoaded) {
        return IDS.stream().filter(isLoaded).toList();
    }

    /** Cheap enough for every tick. */
    static boolean isAnyInstalled() {
        return !installed.isEmpty();
    }

    /** Only for tests, which cannot install other mods. */
    static void setInstalled(List<String> ids) {
        installed = ids;
    }

    /** All of them, as the list of mods in the game shows them. */
    private static String names() {
        return installed.stream()
                .map(id -> ModList.get()
                        .getModContainerById(id)
                        .map(mod -> mod.getModInfo().getDisplayName())
                        .orElse(id))
                .collect(Collectors.joining(" + "));
    }

    /** Says why players feel nothing. */
    static Component message() {
        return Component.translatable("commands.raureif_hitze.warmth.other_mods", names());
    }

    /** Once at the start of a server, for its owner. */
    static void report() {
        if (!isAnyInstalled()) {
            return;
        }
        switch (HitzeConfig.MODE.get()) {
            case AUTO -> LOGGER.info(
                    "{} To change this, set exposure.mode to ON in {}-server.toml.", message().getString(), HitzeMod.ID);
            case ON -> LOGGER.warn(
                    "Players feel the heat and cold of Raureif, because exposure.mode is ON. {} can harm them for the same"
                            + " reason, unless its body temperature is turned off.",
                    names());
            case OFF -> {}
        }
    }
}
