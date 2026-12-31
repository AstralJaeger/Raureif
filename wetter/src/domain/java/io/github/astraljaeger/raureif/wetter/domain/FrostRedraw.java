package io.github.astraljaeger.raureif.wetter.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.LongConsumer;

/**
 * Which parts of the land have to be drawn again when hoarfrost comes or goes: only those with leaves whose look really changes,
 * the nearest first, a few at a time, and none while the game is busy with its own.
 */
public final class FrostRedraw {
    /** Farther away, nobody sees the difference. In chunks. */
    static final int FARTHEST = 24;

    static final int PER_TICK = 4;

    /** While the game is always busy, for example on a fast journey, one at a time gets its turn anyway. */
    static final int LONGEST_WAIT = 100;

    /**
     * Whoever has begun to draw a section with the old frost is done after this many ticks. Until then, some renderers, such as
     * that of Sodium, forget the wish to draw it again if they have never finished it before. It would stay as it is.
     */
    static final int LONGEST_DRAWING = 40;

    /** To look at a chunk takes about 0.03 ms, and there are thousands. */
    static final int COLUMNS_PER_TICK = 32;

    /** After this many chunks, there can be old frost in sight that was too far away before. */
    static final int NEW_PLACE = 4;

    /** What this needs to know about the land. A section is 16 blocks wide, high and long. */
    public interface Land {
        /** All sections of a chunk that have leaves. None if it is not loaded. */
        void leaves(int chunkX, int chunkZ, LongConsumer sections);

        /** The same number for the same look. 0 if the section is not loaded any more. */
        int look(long section, float shift);

        /** Whether the game has ever finished drawing it. */
        boolean isDrawn(long section);
    }

    /** All chunks around the middle, from near to far. */
    private final List<int[]> spiral = new ArrayList<>();

    private int spiralRadius = -1;

    private final Queue<Long> queue = new ArrayDeque<>();

    /** Those that were not drawn yet when it was their turn. */
    private final Queue<Long> postponed = new ArrayDeque<>();

    private final Set<Long> queued = new HashSet<>();

    /** How each section was drawn last. New ones are not in it. */
    private Map<Long, Integer> drawn = new HashMap<>();

    private Map<Long, Integer> next = new HashMap<>();
    private float before = Float.NaN;
    private float now = Float.NaN;
    private int place = -1;
    private int radius;
    private int centerX;
    private int centerZ;
    private int waited;

    /** Ticks since the frost has changed. */
    private int age;

    /**
     * Must be called once per tick.
     *
     * @param viewDistance in chunks
     * @param shift of {@link HoarFrost}
     * @param isBusy whether the game has sections of its own to draw
     * @param redraw gets each section
     */
    public void tick(int chunkX, int chunkZ, int viewDistance, float shift, Land land, boolean isBusy, LongConsumer redraw) {
        if (place < 0 && (Float.compare(shift, now) != 0 || hasMoved(chunkX, chunkZ))) {
            age = Float.compare(shift, now) != 0 ? 0 : age;
            before = now;
            now = shift;
            place = 0;
            centerX = chunkX;
            centerZ = chunkZ;
            radius = viewDistance;
            next = new HashMap<>();
        }
        if (place >= 0) {
            look(land);
        }
        age++;
        waited = isBusy ? waited + 1 : 0;
        int budget = !isBusy ? PER_TICK : waited > LONGEST_WAIT ? 1 : 0;
        while (budget > 0 && waiting() > 0) {
            boolean isSure = age > LONGEST_DRAWING;
            Queue<Long> first = isSure && !postponed.isEmpty() ? postponed : queue;
            if (first.isEmpty()) {
                return;
            }
            long section = first.remove();
            if (!isSure && !land.isDrawn(section)) {
                postponed.add(section);
                continue;
            }
            queued.remove(section);
            if (land.look(section, now) != 0) {
                redraw.accept(section);
                budget--;
            }
        }
    }

    /** After leaving a world. */
    public void clear() {
        queue.clear();
        postponed.clear();
        queued.clear();
        drawn = new HashMap<>();
        before = Float.NaN;
        now = Float.NaN;
        place = -1;
    }

    /** What everybody who draws a section must use now. It follows with a short delay, or some would be drawn with another one. */
    public float shown() {
        return now;
    }

    /** Sections that still have to be drawn again. */
    public int waiting() {
        return queue.size() + postponed.size();
    }

    /** Whether the game knows of all that has to be drawn again. */
    public boolean isDone() {
        return place < 0 && waiting() == 0;
    }

    private boolean hasMoved(int chunkX, int chunkZ) {
        // Nothing can be old if all that is in sight is also close enough.
        return radius > FARTHEST && Math.max(Math.abs(chunkX - centerX), Math.abs(chunkZ - centerZ)) >= NEW_PLACE;
    }

    private void look(Land land) {
        makeSpiral();
        int end = Math.min(spiral.size(), place + COLUMNS_PER_TICK);
        for (; place < end; place++) {
            int[] offset = spiral.get(place);
            boolean isNear = Math.max(Math.abs(offset[0]), Math.abs(offset[1])) <= FARTHEST;
            land.leaves(centerX + offset[0], centerZ + offset[1], section -> {
                int look = land.look(section, now);
                Integer known = drawn.get(section);
                // One that is new here was drawn by the game since the last time, with one of these two.
                int old = known != null ? known : land.look(section, before);
                if (old != look && isNear && queued.add(section)) {
                    queue.add(section);
                }
                next.put(section, isNear ? look : old);
            });
        }
        if (place == spiral.size()) {
            drawn = next;
            place = -1;
        }
    }

    private void makeSpiral() {
        if (spiralRadius != radius) {
            spiral.clear();
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    spiral.add(new int[] {x, z});
                }
            }
            spiral.sort(Comparator.comparingInt(offset -> offset[0] * offset[0] + offset[1] * offset[1]));
            spiralRadius = radius;
        }
    }
}
