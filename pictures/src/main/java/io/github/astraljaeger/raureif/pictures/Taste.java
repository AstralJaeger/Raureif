package io.github.astraljaeger.raureif.pictures;

import java.util.function.ToDoubleFunction;

/**
 * What makes a view good. Knows nothing about the game.
 *
 * @param nearest nothing may be closer to the camera, in blocks
 * @param sky the best share of sky, from 0 to 1
 * @param foreground how much of the picture should be close, from 0 to 1
 * @param distance how much should be far away, without the sky
 * @param extra more points for what this picture is about. 1 is a lot.
 */
record Taste(double nearest, double sky, double foreground, double distance, ToDoubleFunction<Sample> extra) {
    enum Kind {
        SKY,
        /** Of oaks, and of all trees that have no kind of their own here. */
        LEAVES,
        BIRCH,
        DARK_OAK,
        SPRUCE,
        LOG,
        WATER,
        LAVA,
        BUILDING,
        LAND
    }

    static final double CLOSE = 26;
    static final double FAR = 60;

    /**
     * A small picture of a view.
     *
     * @param distances in the same order as the kinds, line by line
     */
    record Sample(int columns, Kind[] kinds, double[] distances) {
        double share(Kind kind) {
            return share(kind, 0, Double.MAX_VALUE);
        }

        double share(Kind kind, double from, double to) {
            int count = 0;
            for (int i = 0; i < kinds.length; i++) {
                count += kinds[i] == kind && distances[i] >= from && distances[i] < to ? 1 : 0;
            }
            return count / (double) kinds.length;
        }

        /** Of all trees except spruces. */
        double leaves(double from, double to) {
            return share(Kind.LEAVES, from, to) + share(Kind.BIRCH, from, to) + share(Kind.DARK_OAK, from, to);
        }

        /** Only some columns, counted from the left, such as one slice of a title picture. */
        Sample part(int index, int parts) {
            int first = columns * index / parts;
            int width = columns * (index + 1) / parts - first;
            int rows = kinds.length / columns;
            Kind[] partOfKinds = new Kind[width * rows];
            double[] partOfDistances = new double[width * rows];
            for (int row = 0; row < rows; row++) {
                System.arraycopy(kinds, row * columns + first, partOfKinds, row * width, width);
                System.arraycopy(distances, row * columns + first, partOfDistances, row * width, width);
            }
            return new Sample(width, partOfKinds, partOfDistances);
        }

        private double between(double from, double to) {
            int count = 0;
            for (int i = 0; i < kinds.length; i++) {
                count += kinds[i] != Kind.SKY && distances[i] >= from && distances[i] < to ? 1 : 0;
            }
            return count / (double) kinds.length;
        }

        /** How much of the middle is a trunk close to the camera. */
        private double trunk() {
            int count = 0;
            for (int i = 0; i < kinds.length; i++) {
                int column = i % columns;
                boolean isMiddle = column >= columns / 4 && column < columns - columns / 4;
                count += isMiddle && kinds[i] == Kind.LOG && distances[i] < CLOSE ? 1 : 0;
            }
            return count / (double) kinds.length;
        }

        /** How uneven the line between land and sky is, from 0 for a wall to 1. */
        double skyline() {
            int rows = kinds.length / columns;
            double sum = 0;
            double squares = 0;
            for (int column = 0; column < columns; column++) {
                int row = 0;
                while (row < rows && kinds[row * columns + column] == Kind.SKY) {
                    row++;
                }
                double height = row / (double) rows;
                sum += height;
                squares += height * height;
            }
            double mean = sum / columns;
            return Math.min(1, 5 * Math.sqrt(Math.max(0, squares / columns - mean * mean)));
        }

        private double closest() {
            double closest = Double.MAX_VALUE;
            for (double distance : distances) {
                closest = Math.min(closest, distance);
            }
            return closest;
        }
    }

    /** The higher the better. Lava is never beautiful. */
    double score(Sample sample) {
        if (sample.closest() < nearest || sample.share(Kind.LAVA) > 0) {
            return Double.NEGATIVE_INFINITY;
        }
        return extra.applyAsDouble(sample)
                - 2 * Math.abs(sample.share(Kind.SKY) - sky)
                - 1.5 * Math.max(0, foreground - sample.between(0, CLOSE))
                - 1.5 * Math.max(0, distance - sample.between(FAR, Double.MAX_VALUE))
                - 6 * sample.trunk();
    }
}
