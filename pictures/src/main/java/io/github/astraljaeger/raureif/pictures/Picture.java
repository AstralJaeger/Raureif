package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntBinaryOperator;

/**
 * What the game has drawn, and what can be wrong with it. Knows nothing about the game.
 *
 * @param colours one number for each pixel, line by line from the top, with red in the third byte and blue in the last
 */
record Picture(int width, int height, int[] colours) {
    /** From 0 to 255. Even a night is brighter than this. */
    private static final double BLACK = 20;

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

    static double brightness(int colour) {
        return 0.3 * red(colour) + 0.59 * green(colour) + 0.11 * blue(colour);
    }

    /** Below 0 for red and blue. */
    static double greenness(int colour) {
        return green(colour) - (red(colour) + blue(colour)) / 2.0;
    }

    /** From 0 to 255. 0 for every kind of grey. */
    static double saturation(int colour) {
        return Math.max(red(colour), Math.max(green(colour), blue(colour))) - whiteness(colour);
    }

    /** From 0 to 255. Low for black, but also for every strong colour, such as that of leaves. */
    static int whiteness(int colour) {
        return Math.min(red(colour), Math.min(green(colour), blue(colour)));
    }

    /** Half as wide and high. Each pixel is the average of four. */
    Picture half() {
        int[] result = new int[width / 2 * (height / 2)];
        for (int i = 0; i < result.length; i++) {
            int x = i % (width / 2) * 2;
            int y = i / (width / 2) * 2;
            for (int shift = 16; shift >= 0; shift -= 8) {
                int sum = (at(x, y) >> shift & 255)
                        + (at(x + 1, y) >> shift & 255)
                        + (at(x, y + 1) >> shift & 255)
                        + (at(x + 1, y + 1) >> shift & 255);
                result[i] |= (sum + 2) / 4 << shift;
            }
        }
        return new Picture(width / 2, height / 2, result);
    }

    /** @param reach pixels from the middle of a square to its sides, over which this is the average */
    double whitenessAround(int x, int y, int reach) {
        int sum = 0;
        int count = 0;
        for (int row = Math.max(0, y - reach); row < Math.min(height, y + reach); row++) {
            for (int column = Math.max(0, x - reach); column < Math.min(width, x + reach); column++) {
                sum += whiteness(at(column, row));
                count++;
            }
        }
        return (double) sum / count;
    }

    /**
     * Compares a part of it with the same part of another picture of the same size.
     *
     * @param value of the two colours of a pixel
     * @return the sum of these values
     */
    int sum(Picture after, Part part, IntBinaryOperator value) {
        int sum = 0;
        for (int y = part.top; y < part.bottom; y++) {
            for (int x = part.left; x < part.right; x++) {
                sum += value.applyAsInt(at(x, y), after.at(x, y));
            }
        }
        return sum;
    }

    /** In pixels. The right and the lower end do not belong to it. */
    record Part(int left, int top, int right, int bottom) {
        int size() {
            return (right - left) * (bottom - top);
        }
    }

    int at(int x, int y) {
        return colours[y * width + x];
    }

    /**
     * @param oneColour how much of the picture may have almost the same colour, from 0 to 1
     * @return texts for a log. Empty if it looks like a picture of a world.
     */
    List<String> problems(double oneColour) {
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
        if (most > oneColour * colours.length) {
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
