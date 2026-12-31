package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TitleTest {
    private static final int RAW_HEIGHT = 720;
    private static final int WHITE = 0xFFFFFF;

    /** Each picture has its number as red, and its lines as blue. */
    private static final List<Picture> SLICES = IntStream.rangeClosed(1, 4)
            .mapToObj(number -> {
                int[] colours = new int[Title.WIDTH * RAW_HEIGHT];
                Arrays.setAll(colours, i -> number << 16 | i / Title.WIDTH % 256);
                return new Picture(Title.WIDTH, RAW_HEIGHT, colours);
            })
            .toList();

    @Test
    void slicesAreInOrderAndLeanToTheRight() {
        Picture title = Title.of(SLICES);
        assertEquals(1_280, title.width());
        assertEquals(640, title.height());
        for (int slice = 0; slice < 4; slice++) {
            int middle = 160 + 320 * slice;
            assertEquals(slice + 1, Picture.red(title.at(middle, 320)), "in the middle");
            if (slice < 3) {
                assertEquals(WHITE, title.at(320 * (slice + 1), 320), "the line after it");
            }
        }
        // The first line goes from 405 at the top to 235 at the bottom.
        assertEquals(1, Picture.red(title.at(390, 0)));
        assertEquals(WHITE, title.at(404, 0));
        assertEquals(2, Picture.red(title.at(420, 0)));
        assertEquals(1, Picture.red(title.at(220, 639)));
        assertEquals(WHITE, title.at(235, 639));
        assertEquals(2, Picture.red(title.at(250, 639)));
    }

    /** As on a screen with twice as many pixels. */
    @Test
    void aLargerOneLooksTheSame() {
        List<Picture> large = SLICES.stream().map(TitleTest::twice).toList();
        Picture title = Title.of(large);
        assertEquals(2_560, title.width());
        assertEquals(1_280, title.height());
        assertEquals(WHITE, title.at(640, 640));
        assertEquals(WHITE, title.at(808, 0));
        assertEquals(1, Picture.red(title.at(780, 0)));
        assertEquals(2, Picture.red(title.at(840, 0)));
        assertEquals(40, Picture.blue(title.at(0, 0)));
        Picture half = title.half();
        assertEquals(1_280, half.width());
        assertEquals(640, half.height());
        assertEquals(title.at(300, 300), half.at(150, 150));
    }

    private static Picture twice(Picture picture) {
        int width = 2 * picture.width();
        int[] colours = new int[width * 2 * picture.height()];
        Arrays.setAll(colours, i -> picture.at(i % width / 2, i / width / 2));
        return new Picture(width, 2 * picture.height(), colours);
    }

    @Test
    void asMuchIsCutOffAboveAsBelow() {
        Picture title = Title.of(SLICES);
        assertEquals(40, Picture.blue(title.at(0, 0)));
        assertEquals(679 % 256, Picture.blue(title.at(0, 639)));
    }
}
