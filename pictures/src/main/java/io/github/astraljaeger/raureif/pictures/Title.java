package io.github.astraljaeger.raureif.pictures;

import java.util.List;

/**
 * Several pictures of the same view, each as one diagonal slice of a single one. The land goes on from slice to slice. Knows
 * nothing about the game.
 *
 * <p>It is twice as wide as high, as GitHub shows a picture for a link to a repository.
 */
final class Title {
    /** In the README. All other lengths are for this size, and grow with it. */
    static final int WIDTH = 1_280;

    /** How much farther to the right a line begins than it ends, in pixels. */
    private static final double LEAN = 170;

    /** Of the white lines between two slices. */
    private static final double LINE = 6;

    private Title() {}

    /** @param slices from left to right, all of the same size. What is too high is cut off, as much above as below. */
    static Picture of(List<Picture> slices) {
        int width = slices.getFirst().width();
        int height = width / 2;
        int above = (slices.getFirst().height() - height) / 2;
        double scale = (double) width / WIDTH;
        int[] colours = new int[width * height];
        for (int y = 0; y < height; y++) {
            double shift = LEAN * scale * (0.5 - (y + 0.5) / height);
            for (int x = 0; x < width; x++) {
                double place = (x + 0.5 - shift) * slices.size() / width;
                Picture slice = slices.get(Math.clamp((int) Math.floor(place), 0, slices.size() - 1));
                long next = Math.clamp(Math.round(place), 1, slices.size() - 1);
                double distance = Math.abs(place - next) * width / slices.size();
                double white = Math.clamp((LINE * scale + 1) / 2 - distance, 0, 1);
                colours[y * width + x] = whiter(slice.at(x, y + above), white);
            }
        }
        return new Picture(width, height, colours);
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
