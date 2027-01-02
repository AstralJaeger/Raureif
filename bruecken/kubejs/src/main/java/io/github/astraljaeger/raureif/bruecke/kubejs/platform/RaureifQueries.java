package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.script.ConsoleJS;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.rhino.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * What {@code Raureif} is in a script. A dimension, a place and so on come as {@link Object}, so that {@link Arguments} can say
 * what is wrong with them. Rhino gives the context by itself.
 */
public final class RaureifQueries {
    static final RaureifQueries INSTANCE = new RaureifQueries();

    private static final int LARGEST_RADIUS = 16;

    private RaureifQueries() {}

    private static Arguments need(Context cx, String mod, String name, String query) {
        if (!BrueckeKubeJsMod.isInstalled(mod)) {
            throw new Arguments(cx).error("Raureif." + query + " needs Raureif: " + name + ", which is not installed");
        }
        return new Arguments(cx);
    }

    // Kern

    @Info("The date, or null while Raureif is switched off: season, day, length, dayOfYear and year.")
    @Nullable
    public Answers.Season season(Context cx, Object level) {
        Arguments args = new Arguments(cx);
        return KernEvents.season(args.level(level));
    }

    @Info("Degrees Celsius at a place right now.")
    public float temperature(Context cx, Object level, Object place) {
        Arguments args = new Arguments(cx);
        ServerLevel where = args.level(level);
        return KernEvents.temperature(where, args.pos(where, place));
    }

    @Info("Whether there is a roof above a place.")
    public boolean isSheltered(Context cx, Object level, Object place) {
        Arguments args = new Arguments(cx);
        ServerLevel where = args.level(level);
        return KernEvents.isSheltered(where, args.pos(where, place));
    }

    @Info("Whether a hot block within 8 blocks or a device that heats keeps a place warm.")
    public boolean hasHeatSource(Context cx, Object level, Object place) {
        Arguments args = new Arguments(cx);
        ServerLevel where = args.level(level);
        return KernEvents.isWarmed(where, args.pos(where, place));
    }

    @Info("Whether a hot block is near a place. The radius is from 0 to 16 blocks. Devices do not count, because they have their own.")
    public boolean hasHeatSource(Context cx, Object level, Object place, Object radius) {
        Arguments args = new Arguments(cx);
        ServerLevel where = args.level(level);
        BlockPos pos = args.pos(where, place);
        return KernEvents.hasHeatSource(where, pos, (int) args.number(radius, 0, LARGEST_RADIUS));
    }

    @Info("Whether a device that cools keeps the heat away from a place.")
    public boolean isCooled(Context cx, Object level, Object place) {
        Arguments args = new Arguments(cx);
        ServerLevel where = args.level(level);
        return KernEvents.isCooled(where, args.pos(where, place));
    }

    // Wetter

    @Info("The weather event that is announced or running, or null: type, running, startsIn and endsIn.")
    @Nullable
    public Answers.Weather weather(Context cx, Object level) {
        Arguments args = need(cx, "wetter", "Wetter", "weather");
        return WetterEvents.current(args.level(level));
    }

    @Info("The next weather event of this season, or null. Players of Raureif have to earn a forecast, so do not give it away.")
    @Nullable
    public Answers.Weather nextWeather(Context cx, Object level) {
        Arguments args = need(cx, "wetter", "Wetter", "nextWeather");
        return WetterEvents.next(args.level(level));
    }

    @Info("Starts a weather event at once, by the rules of /raureif event start. False if it is refused. The log says why.")
    public boolean startWeather(Context cx, Object level, Object type) {
        return startWeather(cx, level, type, false);
    }

    @Info("The same, but with true at the end, players are warned first.")
    public boolean startWeather(Context cx, Object level, Object type, Object warn) {
        Arguments args = need(cx, "wetter", "Wetter", "startWeather");
        ServerLevel where = args.level(level);
        String name = args.name("weather event", RaureifEvents.WEATHER, type);
        String refusal = WetterEvents.start(where, name, args.yesOrNo(warn));
        if (refusal != null) {
            ConsoleJS.getCurrent(cx).info("Raureif.startWeather: no " + name + ", because of " + refusal);
        }
        return refusal == null;
    }

    @Info("Ends the weather event that is running, or calls off the one that is announced. False if there is none.")
    public boolean stopWeather(Context cx, Object level) {
        Arguments args = need(cx, "wetter", "Wetter", "stopWeather");
        return WetterEvents.stop(args.level(level));
    }

    // Hitze

    @Info("How much a player feels: from -100 for cold to 100 for heat.")
    public float exposure(Context cx, Object player) {
        Arguments args = need(cx, "hitze", "Hitze", "exposure");
        return HitzeEvents.exposure(args.player(player));
    }

    @Info("Which temperatures a player can stand with all that protects them: coldest and hottest.")
    public Answers.Comfort comfortRange(Context cx, Object player) {
        Arguments args = need(cx, "hitze", "Hitze", "comfortRange");
        return HitzeEvents.comfortRange(args.player(player));
    }

    // Wasser

    @Info("Whether there is a drought.")
    public boolean isDrought(Context cx, Object level) {
        Arguments args = need(cx, "wasser", "Wasser", "isDrought");
        return WasserEvents.isDrought(args.level(level));
    }

    @Info("How much water the chunk of a place can still renew, or null if water has no limits: left and most.")
    @Nullable
    public Answers.Reserve waterReserve(Context cx, Object level, Object place) {
        Arguments args = need(cx, "wasser", "Wasser", "waterReserve");
        ServerLevel where = args.level(level);
        return WasserEvents.reserve(where, args.pos(where, place));
    }

    // Dunst

    @Info("How the air is in the chunk of a place: clear, haze, smog or heavy_smog.")
    @Nullable
    public String airQuality(Context cx, Object level, Object place) {
        Arguments args = need(cx, "dunst", "Dunst", "airQuality");
        ServerLevel where = args.level(level);
        return DunstEvents.quality(where, args.pos(where, place));
    }

    // Zeit

    @Info("What the block at a place turns into some day, or null if it stays as it is.")
    @Nullable
    public BlockState nextAging(Context cx, Object level, Object place) {
        Arguments args = need(cx, "zeit", "Zeit", "nextAging");
        ServerLevel where = args.level(level);
        return ZeitEvents.next(where, args.pos(where, place));
    }

    @Override
    public String toString() {
        return "Raureif";
    }
}
