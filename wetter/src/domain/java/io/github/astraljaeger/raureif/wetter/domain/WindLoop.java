package io.github.astraljaeger.raureif.wetter.domain;

/**
 * The sound of the wind in a blizzard: how loud it is, and when it has to be started and stopped. There is never more than
 * one. The sound engine of the game can lose a sound, or another mod can refuse or replace it.
 */
public final class WindLoop {
    public static final float IN_THE_OPEN = 0.3f;
    public static final float BELOW_A_ROOF = 0.1f;

    /** Three seconds from silence to full volume. */
    private static final float STEP = IN_THE_OPEN / 60;

    /** What to do with the sound. */
    public enum Action {
        NOTHING,
        START,
        STOP
    }

    private float volume;
    private boolean started;

    /** Whether the sound engine has played it since the start. */
    private boolean played;

    /**
     * Must be called once per tick.
     *
     * @param wanted volume to move to, 0 for no wind
     * @param audible whether the volume settings of the player leave anything to hear
     * @param playing whether the sound engine is playing the sound that was started last
     */
    public Action tick(float wanted, boolean audible, boolean playing) {
        volume = wanted > volume ? Math.min(wanted, volume + STEP) : Math.max(wanted, volume - STEP);
        if (!started) {
            if (wanted <= 0 || !audible) {
                return Action.NOTHING;
            }
            started = true;
            played = false;
            return Action.START;
        }
        // If it has never played, someone else has decided so. Trying again could pile up their sounds.
        boolean lost = played && !playing;
        played |= playing;
        if (lost || volume <= 0) {
            started = false;
            return Action.STOP;
        }
        return Action.NOTHING;
    }

    /** Now. Never 0 right after a start, because the game leaves out silent sounds. */
    public float volume() {
        return volume;
    }

    /** For another world or dimension. The sound itself has to be stopped too. */
    public void reset() {
        volume = 0;
        started = false;
    }
}
