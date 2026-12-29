package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.Sky;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * Brings the planned sky of one dimension into the weather of the game: two flags for rain and thunder, and the timers
 * until they change. The game does the rest, such as fading, lightning and telling the players.
 *
 * <p>{@code /weather} and other mods write to the same places. So this remembers what it has written. In one tick, the
 * game itself only counts the timers down by one, and anything else came from outside. Such weather stays for its own
 * time, and then the plan goes on. If somebody just ends the rain, as the game does after sleeping, the planned rain is
 * over too. A command for a single tick looks the same and does that as well.
 *
 * <p>The game changes a flag when its timer reaches 0. This always acts one tick earlier, so the flags never change
 * twice.
 */
final class VanillaSky {
    /** The game never waits longer for rain or thunder. So nothing unusual is left behind if Wetter is removed. */
    private static final int LONGEST_TIMER = 180_000;

    /** As long as the game takes to fade. A change that would be undone earlier is left out, so nothing flickers. */
    private static final int SHORTEST_CHANGE = 100;

    /** False until the first tick after loading or switching on. Then there is nothing to compare with. */
    private boolean started;

    /** Whether the weather comes from outside and still has time left. */
    private boolean foreign;

    // How the game was left in the last tick.
    private boolean raining;
    private boolean thundering;
    private int rainTime;

    /** Leaves the game alone from now on. Its weather goes on from the current state. */
    void release() {
        started = false;
        foreign = false;
    }

    /**
     * Whether weather from outside, such as from a command, keeps a planned thunderstorm or blizzard away, because it is
     * something else and lasts too long.
     *
     * @param ticks time until the storm can begin at the latest
     */
    boolean keepsAway(WeatherEvent storm, ServerLevelData game, long ticks) {
        boolean there = storm == WeatherEvent.THUNDERSTORM ? game.isThundering() : game.isRaining();
        int left = Math.max(game.getClearWeatherTime(), game.isRaining() ? game.getRainTime() : 0);
        return foreign && !there && left > ticks;
    }

    /**
     * To be called instead of {@link #follow} while the game rule keeps the weather as it is. In a world that is loaded
     * like this, nobody knows any more where the weather came from. Then it counts as planned, so the plan applies as soon
     * as the rule is on again.
     */
    void pause(ServerLevelData game) {
        if (!started) {
            remember(game.isRaining(), game.isThundering(), game.getRainTime());
            started = true;
        }
    }

    /**
     * Must be called at the end of each tick, but not while the game rule keeps the weather as it is.
     *
     * @return whether the plan has changed, because its rain was ended from outside
     */
    boolean follow(ServerLevelData game, SeasonSchedule plan, long time) {
        int clearTime = game.getClearWeatherTime();
        boolean endedFromOutside = started && raining && !game.isRaining() && clearTime == 0;
        boolean planChanged = endedFromOutside && plan.clearSky(time);

        Sky sky = plan.sky(time);
        long rainLeft = plan.nextChange(time, Sky::isRaining) - time;
        long thunderLeft = plan.nextChange(time, Sky::isThundering) - time;
        boolean rain = rainLeft < SHORTEST_CHANGE ? game.isRaining() : sky.isRaining();
        boolean thunder = thunderLeft < SHORTEST_CHANGE ? game.isThundering() : sky.isThundering();
        if (!started) {
            // After loading, the game should be as the plan left it. If not, the weather is from outside.
            remember(rain, thunder, timer(rainLeft));
            started = true;
        }

        if (foreign || !isAsLeft(game)) {
            foreign = clearTime > 1 || game.isRaining() && game.getRainTime() != 1;
            if (foreign) {
                remember(game.isRaining(), game.isThundering(), game.getRainTime());
                return planChanged;
            }
            // If another mod ends the rain in every tick, this never starts any. Not if it only touches the thunder.
            rain &= game.isRaining() || isRainAsLeft(game);
        }
        remember(rain, thunder && rain, timer(rainLeft));
        game.setClearWeatherTime(0);
        game.setRaining(raining);
        game.setThundering(thundering);
        game.setRainTime(rainTime);
        game.setThunderTime(timer(thunderLeft));
        return planChanged;
    }

    /**
     * Without the timer for thunder, because a mod that only keeps thunder away must not hold on to the rain. A command
     * that changes nothing else happens to match the plan to the tick, and counts as planned from then on.
     */
    private boolean isAsLeft(ServerLevelData game) {
        return isRainAsLeft(game) && game.isThundering() == thundering;
    }

    private boolean isRainAsLeft(ServerLevelData game) {
        // The timer stands still while the game is frozen.
        return game.getClearWeatherTime() == 0
                && game.isRaining() == raining
                && (game.getRainTime() == rainTime || game.getRainTime() == rainTime - 1);
    }

    private void remember(boolean raining, boolean thundering, int rainTime) {
        this.raining = raining;
        this.thundering = thundering;
        this.rainTime = rainTime;
    }

    /** One more than what is left, so that this comes before the game. */
    private static int timer(long ticksLeft) {
        return (int) Math.min(ticksLeft + 1, LONGEST_TIMER);
    }
}
