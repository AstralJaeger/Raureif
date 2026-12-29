package io.github.astraljaeger.raureif.wetter.domain;

/**
 * How likely each depth of snow is after some time, for every depth at its start. It is built from the chances of
 * {@link SnowCover} for a single turn, so many columns look the same as after real turns.
 */
public final class SnowOdds {
    /** More turns are taken in several parts, so that the sum below stays exact to 0.002%. */
    private static final double MOST_TURNS = 0.5;

    /** Only reached if random ticks are hundreds of times as fast as usual. Then the result does not change any more. */
    private static final int MOST_PARTS = 64;

    private static final int MOST_TURNS_AT_ONCE = 5;

    private static final double SAME = 1e-6;

    private final int limit;

    /** By the layers at the start, and then by the layers now. */
    private final double[][] chances;

    private final double[] steps;
    private final double[] turned;
    private final double[] sum;

    /** Whether the start makes no difference any more. Then only the first row counts. */
    private boolean startForgotten;

    /** @param limit most layers that snow builds up to */
    public SnowOdds(int limit) {
        this.limit = limit;
        chances = new double[limit + 1][limit + 1];
        steps = new double[limit + 1];
        turned = new double[limit + 1];
        sum = new double[limit + 1];
        for (int layers = 0; layers <= limit; layers++) {
            chances[layers][layers] = 1;
        }
    }

    /**
     * Lets time go on, with the same weather all the time.
     *
     * @param turns that a column gets in this time on average
     * @param falling what falls there
     */
    public void pass(double turns, float temperature, Falling falling) {
        boolean cold = SnowRule.isSnow(temperature);
        if (turns <= 0 || cold && falling == Falling.NOTHING || !cold && isBare()) {
            return;
        }
        for (int layers = 0; layers <= limit; layers++) {
            steps[layers] = Math.abs(SnowCover.chance(layers, limit, temperature, falling));
        }
        int parts = (int) Math.min(MOST_PARTS, Math.ceil(turns / MOST_TURNS));
        double turnsPerPart = Math.min(MOST_TURNS, turns / parts);
        double none = Math.exp(-turnsPerPart);
        for (int part = 0; part < parts; part++) {
            for (int start = 0; start < rows(); start++) {
                pass(chances[start], turnsPerPart, none, cold);
            }
        }
        if (!startForgotten) {
            startForgotten = areAllTheSame();
        }
    }

    /** Sums up the results of 0, 1, 2 and more turns, each as likely as it is with random turns. */
    private void pass(double[] row, double turns, double none, boolean cold) {
        System.arraycopy(row, 0, turned, 0, row.length);
        double weight = none;
        double left = 1 - none;
        for (int i = 0; i < row.length; i++) {
            sum[i] = weight * turned[i];
        }
        for (int turn = 1; turn <= MOST_TURNS_AT_ONCE; turn++) {
            if (cold) {
                for (int i = limit - 1; i >= 0; i--) {
                    double moved = turned[i] * steps[i];
                    turned[i] -= moved;
                    turned[i + 1] += moved;
                }
            } else {
                for (int i = 1; i <= limit; i++) {
                    double moved = turned[i] * steps[i];
                    turned[i] -= moved;
                    turned[i - 1] += moved;
                }
            }
            weight = turn == MOST_TURNS_AT_ONCE ? left : weight * turns / turn;
            left -= weight;
            for (int i = 0; i < row.length; i++) {
                sum[i] += weight * turned[i];
            }
        }
        System.arraycopy(sum, 0, row, 0, row.length);
    }

    private int rows() {
        return startForgotten ? 1 : limit + 1;
    }

    private boolean isBare() {
        for (int start = 0; start < rows(); start++) {
            if (chances[start][0] < 1 - SAME) {
                return false;
            }
        }
        return true;
    }

    private boolean areAllTheSame() {
        for (int layers = 0; layers <= limit; layers++) {
            // The first and the last row are the furthest apart.
            if (Math.abs(chances[0][layers] - chances[limit][layers]) > SAME) {
                return false;
            }
        }
        return true;
    }

    /** @param before layers at the start, not more than the limit */
    public double chance(int before, int after) {
        return chances[startForgotten ? 0 : before][after];
    }

    /**
     * Picks a number of layers.
     *
     * @param before layers at the start. More than the limit can only come from a player, and never change.
     * @param random from 0 to 1, without 1
     */
    public int draw(int before, float random) {
        if (before > limit) {
            return before;
        }
        double left = random;
        for (int layers = 0; layers < limit; layers++) {
            left -= chance(before, layers);
            if (left < 0) {
                return layers;
            }
        }
        return limit;
    }
}
