package io.github.astraljaeger.raureif.wege.domain;

/**
 * Which blocks of a bridge are still there. Places are counted along it: 0 is the first above the water, -1 is on the near bank,
 * and {@code width} is on the far one. Whatever is there hangs on a pillar or on a bank.
 *
 * @param width of the water in blocks
 */
public record BridgeShape(long seed, int width) {
    /** To both sides of the middle: three blocks to walk on, and a wall on each side. */
    public static final int HALF = 2;

    public static final int NARROWEST = 4;

    /** Some mods have rivers that wide. Most of such a bridge has fallen, so that it does not become a good way across. */
    public static final int WIDEST = 64;

    /** At most this far from one pillar to the next. So a chunk only has to look at its neighbours. */
    static final int LONGEST_SPAN = 8;

    private static final float BROKEN = 0.75f;

    /** From this many spans on, the ones in the middle fall one by one. */
    private static final int MANY = 4;

    private static final float BROKEN_OF_MANY = 0.65f;
    private static final float HOLES = 0.1f;
    private static final float WALLS = 0.45f;

    /** A chunk that is not finished has the width in its file. With a huge one, it would take minutes. */
    public BridgeShape {
        if (width < NARROWEST || width > WIDEST) {
            throw new IllegalArgumentException("No bridge is that wide: " + width);
        }
    }

    /** From a bank or pillar to the next one, without both. */
    public int spans() {
        return Math.max(1, (width + LONGEST_SPAN - 1) / LONGEST_SPAN);
    }

    /** Where the span begins: the place of the bank or the pillar before it. */
    public int support(int span) {
        return span == 0 ? -1 : span == spans() ? width : Math.round((width + 1) * span / (float) spans()) - 1;
    }

    /** Which span a place above the water belongs to. A pillar belongs to the one behind it. */
    public int spanOf(int along) {
        int span = 0;
        while (support(span + 1) <= along) {
            span++;
        }
        return span;
    }

    public boolean isPillar(int along) {
        return along >= 0 && along < width && support(spanOf(along)) == along;
    }

    /** Whether it has fallen into the water. Of a short bridge, that is one at most. */
    boolean isBroken(int span) {
        int one = (int) (Chance.at(seed, 1, 3) * spans());
        if (spans() < MANY) {
            return span == one && Chance.at(seed, 0, 3) < BROKEN;
        }
        return span == Math.clamp(one, 1, spans() - 2)
                || span > 0 && span < spans() - 1 && Chance.at(seed, span, 9) < BROKEN_OF_MANY;
    }

    /** @param across from -{@link #HALF} to {@link #HALF} */
    public boolean hasDeck(int along, int across) {
        if (isPillar(along)) {
            return true;
        }
        int span = spanOf(along);
        if (isBroken(span)) {
            // A jagged rest on both sides, up to two blocks long.
            int fromStart = along - support(span);
            int fromEnd = support(span + 1) - along;
            return fromStart <= (int) (Chance.at(seed, across, 4) * 3) || fromEnd <= (int) (Chance.at(seed, across, 5) * 3);
        }
        // The middle stays, and holds the blocks beside it.
        if (across == 0) {
            return true;
        }
        return hasInner(along, across)
                && (Math.abs(across) < HALF || Chance.at(seed, along * 8 + across, 8) >= HOLES);
    }

    private boolean hasInner(int along, int across) {
        return Chance.at(seed, along * 8 + Integer.signum(across), 6) >= HOLES;
    }

    /** Whether a piece of wall stands on the deck, which must be there. */
    public boolean hasWall(int along, int across) {
        return Math.abs(across) == HALF && Chance.at(seed, along * 8 + across, 7) < WALLS;
    }
}
