package io.github.astraljaeger.raureif.pictures;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Whether a picture really shows what it is for. All limits lie well between what is measured with the effect and without it, so a
 * small change of the land does not matter, but a missing effect does. Knows nothing about the game.
 */
final class Checks {
    /** Farther away, a leaf is smaller than a pixel, and fog changes its colour. */
    private static final double NEAR = 64;

    /** From 0 to 255. Leaves are darker than this, also in the sun. */
    private static final int WHITE = 110;

    /** Farther away, fog changes the colour of leaves more than frost does. */
    private static final double VISIBLE = 150;

    /** A place that has turned whiter by less than this, from 0 to 255, has no frost. */
    private static final double BARE = 6;

    /** Of the height of a picture, for a block that is one block away. This is for the usual field of view. */
    private static final double HALF_BLOCK = 0.36;

    /** In places. A single tree 100 blocks away has more. */
    private static final int LARGEST_BARE = 6;

    /** Fewer places say nothing. */
    private static final int ENOUGH = 300;

    private Checks() {}

    private static Predicate<Place> land() {
        return place -> !place.isSky();
    }

    /** Green leaves, and nothing of the winter. */
    static Findings summer(Shot shot) {
        Predicate<Place> leaves = place -> place.isLeaves() && place.distance() <= NEAR;
        return new Findings()
                .atLeast("leaves", shot.count(leaves), ENOUGH)
                .atLeast("green of the leaves", shot.average(leaves, Picture::greenness), 12)
                .atMost("share of snow", shot.share(Place::isSnow, land()), 0.01);
    }

    /** The same leaves are whiter, but nothing else is. */
    static Findings frost(Shot without, Shot with) {
        Shot[] leaves = without.both(
                with, (before, after) -> before.isLeaves() && after.isLeaves() && before.distance() <= NEAR);
        Shot[] others = without.both(
                with,
                (before, after) -> !before.isSky()
                        && !before.isLeaves()
                        && before.block().equals(after.block())
                        && before.distance() <= NEAR);
        Predicate<Place> all = place -> true;
        Predicate<Place> first = place -> Picture.whiteness(leaves[0].colour(place)) >= WHITE;
        Predicate<Place> second = place -> Picture.whiteness(leaves[1].colour(place)) >= WHITE;
        double whiter = leaves[1].average(all, Picture::whiteness) - leaves[0].average(all, Picture::whiteness);
        double other = others[1].average(all, Picture::whiteness) - others[0].average(all, Picture::whiteness);
        return new Findings()
                .atLeast("leaves in both", leaves[0].places().size(), ENOUGH)
                .atLeast("how much whiter they are", whiter, 15)
                .atLeast("more white places on them", leaves[1].share(second, all) - leaves[0].share(first, all), 0.1)
                .atMost("change of everything else", Math.abs(other), whiter / 2)
                .atMost("largest area without any frost", largestBareArea(without, with), LARGEST_BARE);
    }

    /** How many places side by side have leaves that have not turned whiter at all, also far away. */
    static int largestBareArea(Shot without, Shot with) {
        List<Place> places = without.places();
        int height = without.picture().height();
        int pixels = without.picture().width() / without.columns();
        double[] whiter = new double[places.size()];
        for (int i = 0; i < whiter.length; i++) {
            Place place = places.get(i);
            int reach = Math.max(4, height / 180);
            whiter[i] = place.isLeaves() && with.places().get(i).isLeaves()
                    ? with.picture().whitenessAround(place.x(), place.y(), reach)
                            - without.picture().whitenessAround(place.x(), place.y(), reach)
                    : Double.NaN;
        }
        boolean[] bare = new boolean[whiter.length];
        for (int i = 0; i < bare.length; i++) {
            double distance = places.get(i).distance();
            int reach = (int) (HALF_BLOCK * height / distance / pixels);
            bare[i] = !Double.isNaN(whiter[i])
                    && distance <= VISIBLE
                    && averageAround(whiter, without.columns(), i, reach) < BARE;
        }
        return without.largestArea(bare);
    }

    /**
     * Over an area as large as a block is there, because in a smaller one, there can be a gap in the frost. Only of leaves: clouds
     * beside them move on from one picture to the next.
     */
    private static double averageAround(double[] values, int columns, int index, int reach) {
        double sum = 0;
        int count = 0;
        int middle = index % columns;
        int line = index / columns;
        for (int y = Math.max(0, line - reach); y <= Math.min(values.length / columns - 1, line + reach); y++) {
            for (int x = Math.max(0, middle - reach); x <= Math.min(columns - 1, middle + reach); x++) {
                double value = values[y * columns + x];
                if (!Double.isNaN(value)) {
                    sum += value;
                    count++;
                }
            }
        }
        return sum / count;
    }

    /** @param depth layers on average */
    static Findings snow(Shot shot, double share, double depth) {
        Predicate<Place> snow = place -> place.isSnow() && place.distance() <= NEAR;
        return new Findings()
                .atLeast("share of snow", shot.share(Place::isSnow, land()), share)
                .atLeast("its layers", shot.averageDetail(place -> place.block().equals("minecraft:snow")), depth)
                .atLeast("how white it is", shot.average(snow, Picture::whiteness), 100);
    }

    /**
     * What is far away can hardly be seen any more.
     *
     * @param from blocks from the camera
     * @param most how much of its contrast may be left there. Without any fog, all of it is, which is 1.
     */
    static Findings shortSight(Shot clear, Shot thick, double from, double most) {
        Shot[] far = clear.both(thick, (before, after) -> !before.isSky() && !after.isSky() && before.distance() >= from);
        double before = far[0].contrast(place -> true);
        return new Findings()
                .atLeast("places farther away than " + (int) from + " blocks", far[0].places().size(), ENOUGH)
                .atLeast("contrast there on a clear day", before, 4)
                .atMost("what is left of it", far[1].contrast(place -> true) / Math.max(0.01, before), most);
    }

    /** How much of the contrast is left at each distance, only to be looked at. Snowflakes add a little of their own. */
    static Findings sight(Shot clear, Shot thick) {
        Findings findings = new Findings();
        int[] distances = {6, 12, 18, 24, 32, 48, 64, 96, 140};
        for (int i = 1; i < distances.length; i++) {
            int from = distances[i - 1];
            int to = distances[i];
            Shot[] band = clear.both(
                    thick,
                    (before, after) -> !before.isSky() && !after.isSky() && before.distance() >= from && before.distance() < to);
            double before = band[0].contrast(place -> true);
            if (band[0].places().size() >= ENOUGH / 3 && before > 1) {
                findings.note("left from " + from + " to " + to + " blocks", band[1].contrast(place -> true) / before);
            }
        }
        return findings;
    }

    /** The horizon has lost its colour. */
    static Findings greyHorizon(Shot clean, Shot smog) {
        Shot[] horizon = clean.both(smog, (before, after) -> before.isSky() && before.elevation() <= 8);
        double before = horizon[0].average(place -> true, Picture::saturation);
        return new Findings()
                .atLeast("places of sky close to the horizon", horizon[0].places().size(), ENOUGH / 3)
                .atLeast("their colour in clean air", before, 30)
                .atMost("what is left of it", horizon[1].average(place -> true, Picture::saturation) / Math.max(0.01, before), 0.6);
    }

    /** Some blocks of the wall have turned mossy, and those are greener. All others look as before. */
    static Findings aged(Shot fresh, Shot old) {
        Predicate<Place> wall = place -> place.block().matches("minecraft:(stone_bricks?|cobblestone)(_.*)?");
        Shot[] all = fresh.both(old, (before, after) -> wall.test(before));
        Shot[] mossy = fresh.both(old, (before, after) -> wall.test(before) && after.block().contains(":mossy_"));
        Shot[] same = fresh.both(old, (before, after) -> wall.test(before) && before.block().equals(after.block()));
        double greener = mossy[1].average(place -> true, Picture::greenness) - mossy[0].average(place -> true, Picture::greenness);
        double change = same[1].average(place -> true, Picture::greenness) - same[0].average(place -> true, Picture::greenness);
        return new Findings()
                .atLeast("places on the wall", all[0].places().size(), ENOUGH)
                .atLeast("share that has turned mossy", (double) mossy[0].places().size() / Math.max(1, all[0].places().size()), 0.05)
                .atLeast("how much greener it is", greener, 4)
                .atMost("change of the rest", Math.abs(change), 2);
    }

    /** Crops are ripe and green below the glass, and have not grown in the field outside, where there is snow. */
    static Findings greenhouse(Shot shot, Predicate<Place> isInside) {
        Predicate<Place> crop = place -> place.block().matches("minecraft:(wheat|carrots|potatoes|beetroots)");
        Predicate<Place> inside = crop.and(isInside);
        Predicate<Place> outside = crop.and(isInside.negate());
        return new Findings()
                .atLeast("crops below the glass", shot.count(inside), ENOUGH / 2)
                .atLeast("how ripe they are", shot.averageDetail(inside), 90)
                .atLeast("how green", shot.average(inside, Picture::greenness), 5)
                .atLeast("crops outside", shot.count(outside), 20)
                .atMost("how ripe those are", shot.averageDetail(outside), 10)
                .atLeast("share of snow outside", shot.share(Place::isSnow, land().and(isInside.negate())), 0.25);
    }

    /**
     * It is in the picture, it burns, and one sees that. What glows is a small part of it, behind bars.
     *
     * @param least places of it, of the 14,400 in a picture
     * @param glowing the part of it that glows at least. Without a fire, nothing does.
     */
    static Findings burning(Shot shot, String block, int least, double glowing) {
        Predicate<Place> heater = place -> place.block().equals(block);
        Predicate<Place> glows = place -> Picture.red(shot.colour(place)) >= 180
                && Picture.red(shot.colour(place)) - Picture.blue(shot.colour(place)) >= 100;
        return new Findings()
                .atLeast("places of " + block + " that burns", shot.count(heater.and(place -> place.detail() == 1)), least)
                .atLeast("part of it that glows", shot.share(glows, heater), glowing);
    }

    /** The red cone hangs at the mast, and the lamp beside the station is on. Both were different before. */
    static Findings danger(Shot calm, Shot danger) {
        Predicate<Place> lamp = place -> place.block().equals("minecraft:redstone_lamp") && place.detail() == 1;
        return new Findings()
                .atLeast("more red places than before", red(danger) - red(calm), 40)
                .atLeast("places of the lamp that is on", danger.count(lamp), 50)
                .atMost("places of it before", calm.count(lamp), 0);
    }

    private static long red(Shot shot) {
        return shot.count(place -> {
            int colour = shot.colour(place);
            return Picture.red(colour) >= 110 && Picture.red(colour) > 2.5 * Picture.green(colour) && Picture.red(colour) > 2.5 * Picture.blue(colour);
        });
    }

    /** Bright and warm, as far as the walls of a room. */
    static Findings warmLight(Shot shot, Predicate<Place> isInside) {
        return new Findings()
                .atLeast("brightness of the room", shot.average(isInside, Picture::brightness), 45)
                .atLeast("how much more red than blue", shot.average(isInside, colour -> Picture.red(colour) - Picture.blue(colour)), 20)
                .atLeast("places behind the windows", shot.count(isInside.negate()), ENOUGH / 3);
    }

    /** A window of the game is open: light grey, with dark text on it. */
    static Findings window(Picture picture) {
        int window = 0;
        int text = 0;
        for (int colour : picture.colours()) {
            boolean isGrey = Picture.saturation(colour) <= 4;
            window += isGrey && Math.abs(Picture.red(colour) - 0xC6) <= 6 ? 1 : 0;
            text += isGrey && Math.abs(Picture.red(colour) - 0x40) <= 6 ? 1 : 0;
        }
        return new Findings()
                .atLeast("share of the window", (double) window / picture.colours().length, 0.15)
                .atLeast("dark text on it", (double) text / Math.max(1, window), 0.01);
    }

    /**
     * A sign is in the picture, and there is something on it.
     *
     * @param lens of the picture
     * @param corners of its board, from the camera: upper left, upper right, lower left
     */
    static Findings sign(Shot shot, Lens lens, double[][] corners) {
        int columns = 240;
        int rows = 120;
        double[] brightness = new double[columns * rows];
        int inside = 0;
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                double[] offset = new double[3];
                for (int i = 0; i < 3; i++) {
                    offset[i] = corners[0][i]
                            + (corners[1][i] - corners[0][i]) * (column + 0.5) / columns
                            + (corners[2][i] - corners[0][i]) * (row + 0.5) / rows;
                }
                double[] point = lens.find(offset);
                if (point != null && point[0] >= 0 && point[0] < 1 && point[1] >= 0 && point[1] < 1) {
                    brightness[inside++] = Picture.brightness(shot.picture()
                            .at((int) (point[0] * shot.picture().width()), (int) (point[1] * shot.picture().height())));
                }
            }
        }
        double[] sorted = Arrays.copyOf(brightness, inside);
        Arrays.sort(sorted);
        double wood = inside == 0 ? 0 : sorted[inside * 3 / 4];
        double dark = Arrays.stream(sorted).filter(value -> value < 0.5 * wood).count() / (double) Math.max(1, inside);
        return new Findings()
                .atLeast("places on the sign", shot.count(place -> place.block().endsWith("_sign")), 120)
                .atLeast("part of its board in the picture", inside / (double) brightness.length, 0.999)
                .atLeast("dark part of it, which is the text", dark, 0.03)
                .atMost("dark part of it", dark, 0.45);
    }
}
