package io.github.astraljaeger.raureif.pictures;

import java.util.List;

/** Small numbers on a picture of a menu, for the list below it in the guide. Knows nothing about the game. */
final class Numbers {
    /** Three columns and five lines for each digit, line by line. */
    private static final String[] DIGITS = {
        "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001010010010", "111101111101111", "111101111001111"
    };

    private static final int COLUMNS = 3;
    private static final int ROWS = 5;
    private static final int TEXT = 0xFFFFFF;
    private static final int LABEL = 0x14406E;

    private Numbers() {}

    /** A part of a menu, in pixels of the picture. */
    record Part(int x, int y, int height) {}

    /**
     * Puts 1, 2, 3 and so on at the upper left corner of each part, so that one still sees the part itself. What is hardly higher than
     * a number has it on its left, because the corner would be most of its picture.
     *
     * @param pixel how large a pixel of the game is in the picture
     */
    static Picture on(Picture picture, List<Part> parts, int pixel) {
        int[] colours = picture.colours().clone();
        for (int i = 0; i < parts.size(); i++) {
            String number = String.valueOf(i + 1);
            int width = number.length() * (COLUMNS + 1) + 3;
            int height = ROWS + 4;
            Part part = parts.get(i);
            boolean isSmall = part.height() <= (height + 1) * pixel;
            int left = Math.max(0, part.x() - (isSmall ? width : width - 2) * pixel);
            int top = Math.max(0, isSmall ? part.y() + (part.height() / pixel - height) / 2 * pixel : part.y() - (height - 3) * pixel);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    boolean isCorner = (x == 0 || x == width - 1) && (y == 0 || y == height - 1);
                    boolean isEdge = x == 0 || x == width - 1 || y == 0 || y == height - 1;
                    if (!isCorner) {
                        int colour = isEdge || isText(number, x - 2, y - 2) ? TEXT : LABEL;
                        fill(colours, picture.width(), left + x * pixel, top + y * pixel, pixel, colour);
                    }
                }
            }
        }
        return new Picture(picture.width(), picture.height(), colours);
    }

    private static boolean isText(String number, int x, int y) {
        int digit = Math.floorDiv(x, COLUMNS + 1);
        int column = Math.floorMod(x, COLUMNS + 1);
        return digit >= 0
                && digit < number.length()
                && column < COLUMNS
                && y >= 0
                && y < ROWS
                && DIGITS[number.charAt(digit) - '0'].charAt(y * COLUMNS + column) == '1';
    }

    private static void fill(int[] colours, int width, int left, int top, int size, int colour) {
        for (int y = top; y < top + size; y++) {
            for (int x = left; x < left + size; x++) {
                colours[y * width + x] = colour;
            }
        }
    }
}
