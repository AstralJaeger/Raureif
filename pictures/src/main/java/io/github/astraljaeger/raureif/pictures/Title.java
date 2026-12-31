package io.github.astraljaeger.raureif.pictures;

import java.util.List;

/**
 * Several pictures of the same view, each as one diagonal slice of a single one. The land goes on from slice to slice. Knows
 * nothing about the game.
 */
final class Title {
    /** Twice as wide as high, as GitHub shows a picture for a link to a repository. */
    static final int WIDTH = 1_280;

    static final int HEIGHT = 640;

    /** How much farther to the right a line begins than it ends, in pixels. */
    private static final double LEAN = 170;

    /** Of the white lines between two slices. */
    private static final double LINE = 6;

    private Title() {}

    /** @param slices from left to right, all as wide as the result. If they are higher, as much is cut off above and below. */
    static Picture of(List<Picture> slices) {
        int[] colours = new int[WIDTH * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            double shift = LEAN * (0.5 - (y + 0.5) / HEIGHT);
            for (int x = 0; x < WIDTH; x++) {
                double place = (x + 0.5 - shift) * slices.size() / WIDTH;
                Picture slice = slices.get(Math.clamp((int) Math.floor(place), 0, slices.size() - 1));
                long next = Math.clamp(Math.round(place), 1, slices.size() - 1);
                double distance = Math.abs(place - next) * WIDTH / slices.size();
                double white = Math.clamp((LINE + 1) / 2 - distance, 0, 1);
                colours[y * WIDTH + x] = whiter(slice.at(x, y + (slice.height() - HEIGHT) / 2), white);
            }
        }
        return new Picture(WIDTH, HEIGHT, colours);
    }

    /** @param amount from 0 for the colour itself to 1 for white */
    private static int whiter(int colour, double amount) {
        int result = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int part = colour >> shift & 255;
            result |= (int) Math.round(part + (255 - part) * amount) << shift;
        }
        return result;
    }
}
