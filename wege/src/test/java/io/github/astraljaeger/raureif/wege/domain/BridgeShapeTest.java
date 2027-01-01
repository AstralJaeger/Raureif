package io.github.astraljaeger.raureif.wege.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BridgeShapeTest {
    private static final int SEEDS = 200;

    /** Two neighbouring chunks can only agree if both see all of a span. */
    @Test
    void noSpanIsLongerThanAChunkCanSee() {
        for (int width = BridgeShape.NARROWEST; width <= BridgeShape.WIDEST; width++) {
            BridgeShape bridge = new BridgeShape(1, width);
            assertEquals(-1, bridge.support(0));
            assertEquals(width, bridge.support(bridge.spans()));
            for (int span = 0; span < bridge.spans(); span++) {
                int length = bridge.support(span + 1) - bridge.support(span);
                assertTrue(length >= 2 && length <= BridgeShape.LONGEST_SPAN + 1, "width " + width + ": " + length);
            }
        }
    }

    @Test
    void noFileCanMakeAnEndlessBridge() {
        for (int width : new int[] {2_000_000_000, BridgeShape.WIDEST + 1, BridgeShape.NARROWEST - 1, 0, -5}) {
            assertThrows(IllegalArgumentException.class, () -> new BridgeShape(0, width));
        }
    }

    @Test
    void everythingHangsOnAPillarOrABank() {
        for (int width = BridgeShape.NARROWEST; width <= BridgeShape.WIDEST; width++) {
            for (long seed = 0; seed < SEEDS; seed++) {
                BridgeShape bridge = new BridgeShape(seed, width);
                Set<Rest> all = new HashSet<>();
                Deque<Rest> held = new ArrayDeque<>();
                for (int along = 0; along < width; along++) {
                    for (int across = -BridgeShape.HALF; across <= BridgeShape.HALF; across++) {
                        if (bridge.hasDeck(along, across)) {
                            all.add(new Rest(along, across));
                            if (bridge.isPillar(along) || along == 0 || along == width - 1) {
                                held.add(new Rest(along, across));
                            }
                        }
                    }
                }
                Set<Rest> safe = new HashSet<>(held);
                while (!held.isEmpty()) {
                    Rest rest = held.remove();
                    for (Rest next : new Rest[] {
                        new Rest(rest.along + 1, rest.across),
                        new Rest(rest.along - 1, rest.across),
                        new Rest(rest.along, rest.across + 1),
                        new Rest(rest.along, rest.across - 1)
                    }) {
                        if (all.contains(next) && safe.add(next)) {
                            held.add(next);
                        }
                    }
                }
                assertEquals(all, safe, "width " + width + ", seed " + seed);
            }
        }
    }

    @Test
    void mostAreBrokenButSomethingIsLeft() {
        int broken = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            BridgeShape bridge = new BridgeShape(seed, 16);
            int missing = 0;
            int left = 0;
            for (int along = 0; along < 16; along++) {
                if (bridge.hasDeck(along, 0)) {
                    left++;
                } else {
                    missing++;
                }
            }
            broken += missing > 0 ? 1 : 0;
            assertTrue(left >= 6, "only " + left + " with seed " + seed);
        }
        assertTrue(broken > SEEDS / 2 && broken < SEEDS, "broken: " + broken);
    }

    /** Nobody walks across a wide river, but both ends are there to be found. */
    @Test
    void longOnesAreNeverWhole() {
        for (long seed = 0; seed < SEEDS; seed++) {
            for (int width = 25; width <= BridgeShape.WIDEST; width++) {
                BridgeShape bridge = new BridgeShape(seed, width);
                int missing = 0;
                for (int along = 0; along < width; along++) {
                    missing += bridge.hasDeck(along, 0) ? 0 : 1;
                }
                assertTrue(missing > 0, "whole with seed " + seed + " and width " + width);
                assertTrue(bridge.hasDeck(0, 0) && bridge.hasDeck(width - 1, 0), "an end is missing");
            }
        }
    }

    private record Rest(int along, int across) {}
}
