package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Access to Kern's settings and date for tests. Kern's settings are not part of its API, so this finds them by name. */
final class KernCalendar {
    private static final long TICKS_PER_DAY = 24_000;
    private static final int LONGEST_SEASON = 1000;
    private static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");

    private KernCalendar() {}

    static <T> ModConfigSpec.ConfigValue<T> setting(String path) {
        ModConfig config = ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                .filter(each -> each.getModId().equals("raureif_kern"))
                .findFirst()
                .orElseThrow();
        return ((ModConfigSpec) config.getSpec()).getValues().get(path);
    }

    /** Lets Kern believe that these season mods are installed, so that Raureif is off. Not a part of its API. */
    static void setSeasonMods(List<String> ids) {
        try {
            Method method = Class.forName("io.github.astraljaeger.raureif.kern.platform.OtherSeasonMods")
                    .getDeclaredMethod("setInstalled", List.class);
            method.setAccessible(true);
            method.invoke(null, ids);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Also decides whether it is dark. The game only does that in its next tick, so a test would otherwise get the day or
     * night in which it happens to run.
     */
    static void setDayTime(ServerLevel level, long time) {
        level.setDayTime(time);
        level.updateSkyBrightness();
    }

    /**
     * Remembers the current day of the calendar, and goes back to it later. The command for the date stays within the
     * current year, so a test with another season length could otherwise leave the world in another year. With the longest
     * season, a year has 4000 days.
     */
    static Runnable rememberDay(ServerLevel level) {
        long day = ClimateApi.get().calendarTime(level) / TICKS_PER_DAY;
        return () -> {
            ModConfigSpec.ConfigValue<Integer> length = setting("calendar.seasonLengthDays");
            int previous = length.get();
            length.set(LONGEST_SEASON);
            MinecraftServer server = level.getServer();
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + SEASONS.get((int) (day / LONGEST_SEASON % 4)) + " "
                                    + (day % LONGEST_SEASON + 1));
            length.set(previous);
        };
    }
}
