package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the game has drawn, and what can be wrong with it. Knows nothing about the game.
 *
 * @param colours one number for each pixel, line by line from the top, with red in the third byte and blue in the last
 */
record Picture(int width, int height, int[] colours) {
    /** From 0 to 255. Even a night is brighter than this. */
    private static final double BLACK = 20;

    /** Of all pixels. Also counts similar ones as the same. */
    private static final double ONE_COLOUR = 0.7;

    /** Of all pixels. A single block without a texture is larger, unless it is far away. */
    private static final double PINK = 0.0005;

    static int red(int colour) {
        return colour >> 16 & 255;
    }

    static int green(int colour) {
        return colour >> 8 & 255;
    }

    static int blue(int colour) {
        return colour & 255;
    }

    /** From 0 to 255. Low for black, but also for every strong colour, such as that of leaves. */
    static int whiteness(int colour) {
        return Math.min(red(colour), Math.min(green(colour), blue(colour)));
    }

    int at(int x, int y) {
        return colours[y * width + x];
    }

    /** @return texts for a log. Empty if it looks like a picture of a world. */
    List<String> problems() {
        int[] similar = new int[1 << 12];
        double brightness = 0;
        int pink = 0;
        for (int colour : colours) {
            brightness += (red(colour) + green(colour) + blue(colour)) / 3.0;
            similar[red(colour) >> 4 << 8 | green(colour) >> 4 << 4 | blue(colour) >> 4]++;
            pink += isPink(colour) ? 1 : 0;
        }
        int most = 0;
        for (int count : similar) {
            most = Math.max(most, count);
        }
        List<String> problems = new ArrayList<>();
        if (brightness / colours.length < BLACK) {
            problems.add(String.format(Locale.ROOT, "It is black, with a brightness of %.1f", brightness / colours.length));
        }
        if (most > ONE_COLOUR * colours.length) {
            problems.add(String.format(Locale.ROOT, "%.0f%% of it has the same colour", 100.0 * most / colours.length));
        }
        if (pink > PINK * colours.length) {
            problems.add(pink + " pixels have the pink of a missing texture");
        }
        return problems;
    }

    /** In any light: a side in the shade is darker, but still has no green at all. */
    private static boolean isPink(int colour) {
        return green(colour) == 0 && red(colour) >= 96 && Math.abs(red(colour) - blue(colour)) <= 2;
    }
}
