package io.github.astraljaeger.raureif.wetter.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SkyTintTest {
    /** Sky and fog of plains by day. */
    private static final float[] SKY = {0.47f, 0.65f, 1f};

    private static final float[] FOG = {0.75f, 0.85f, 1f};

    @Test
    void nothingChangesWithoutAnEvent() {
        SkyTint tint = new SkyTint();
        for (int i = 0; i < 300; i++) {
            tint.tick(null);
            assertFalse(tint.isVisible());
        }
        assertArrayEquals(SKY, apply(tint, SKY));
    }

    @ParameterizedTest
    @EnumSource(WeatherEvent.class)
    void eachEventIsVisibleByDayAndCalm(WeatherEvent event) {
        SkyTint tint = full(event);
        for (float[] colour : new float[][] {SKY, FOG}) {
            float difference = distance(colour, apply(tint, colour));
            assertTrue(difference > 0.08f, event + " cannot be seen: " + difference);
            assertTrue(difference < 0.6f, event + " is too strong: " + difference);
        }
    }

    /** A night must not get brighter, and nothing may leave the range of colours. */
    @ParameterizedTest
    @EnumSource(WeatherEvent.class)
    void tintIsAsDarkAsTheSky(WeatherEvent event) {
        SkyTint tint = full(event);
        assertArrayEquals(new float[] {0, 0, 0}, apply(tint, new float[] {0, 0, 0}));
        for (float light = 0; light <= 1; light += 0.05f) {
            for (float[] colour : new float[][] {
                {light, light, light}, {light, 0, 0}, {0, light, 0}, {0, 0, light}, {SKY[0] * light, SKY[1] * light, light}
            }) {
                float[] result = apply(tint, colour);
                for (float channel : result) {
                    assertTrue(channel >= 0 && channel <= 1, "channel: " + channel);
                }
                float before = brightness(colour);
                float after = brightness(result);
                assertTrue(after <= before * 1.3f + 1e-4f, "much brighter than " + before + ": " + after);
                assertTrue(after >= before * 0.4f, "much darker than " + before + ": " + after);
            }
        }
    }

    @Test
    void fadesInAndOutWithoutJumps() {
        SkyTint tint = new SkyTint();
        float[] last = SKY.clone();
        float farthest = 0;
        for (int tick = 0; tick < 400; tick++) {
            tint.tick(tick < 200 ? WeatherEvent.THUNDERSTORM : null);
            for (float partial : new float[] {0, 0.5f, 1}) {
                float[] now = tint.apply(SKY[0], SKY[1], SKY[2], partial);
                assertTrue(distance(last, now) < 0.01f, "jump in tick " + tick);
                last = now;
            }
            farthest = Math.max(farthest, distance(SKY, last));
            if (tick == 99 || tick == 199) {
                assertEquals(farthest, distance(SKY, last), 1e-5f, "complete after 5 seconds");
            }
            if (tick == 50 || tick == 250) {
                float part = distance(SKY, last) / distance(SKY, apply(full(WeatherEvent.THUNDERSTORM), SKY));
                assertEquals(0.5f, part, 0.02f, "half way");
            }
        }
        assertFalse(tint.isVisible());
        assertArrayEquals(SKY, last);
    }

    /** A preview can be followed by a real event at once. */
    @Test
    void anotherEventComesAfterTheOldColourIsGone() {
        SkyTint tint = full(WeatherEvent.HEATWAVE);
        float[] last = apply(tint, SKY);
        for (int tick = 0; tick < 201; tick++) {
            tint.tick(WeatherEvent.THUNDERSTORM);
            float[] now = apply(tint, SKY);
            assertTrue(distance(last, now) < 0.02f, "jump in tick " + tick);
            last = now;
        }
        assertArrayEquals(apply(full(WeatherEvent.THUNDERSTORM), SKY), last, 1e-5f);
    }

    @Test
    void resetRemovesTheColourAtOnce() {
        SkyTint tint = full(WeatherEvent.HAIL);
        tint.reset();
        assertFalse(tint.isVisible());
        assertArrayEquals(SKY, apply(tint, SKY));
    }

    private static SkyTint full(WeatherEvent event) {
        SkyTint tint = new SkyTint();
        for (int i = 0; i < SkyTint.FADE_TICKS + 1; i++) {
            tint.tick(event);
        }
        return tint;
    }

    private static float[] apply(SkyTint tint, float[] colour) {
        return tint.apply(colour[0], colour[1], colour[2], 1);
    }

    private static float brightness(float[] colour) {
        return SkyTint.brightness(colour[0], colour[1], colour[2]);
    }

    private static float distance(float[] a, float[] b) {
        return (float) Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }
}
