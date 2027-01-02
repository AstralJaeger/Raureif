package io.github.astraljaeger.raureif.pictures;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntBinaryOperator;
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

    /** In brightness, from 0 to 255. */
    private static final double FLICKER = 12;

    /** Of the numbers in the value boxes of Create. */
    private static final int LABEL = 0xEDEDED;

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

    /** The reservoirs, a pipe to the field and through the glass, and straw around the small one. */
    static Findings rainwater(Shot shot, Predicate<Place> isSmall) {
        Predicate<Place> reservoir = is("rain_reservoir");
        // Wood has more blue than that, in any light.
        Predicate<Place> isStraw = place -> Picture.red(shot.colour(place)) > 3 * Picture.blue(shot.colour(place));
        return new Findings()
                .atLeast("places of the large reservoir", shot.count(reservoir.and(isSmall.negate())), 100)
                .atLeast("places of the small one", shot.count(reservoir.and(isSmall)), 20)
                .atLeast("part of it in straw", shot.share(isStraw, reservoir.and(isSmall)), 0.2)
                .atLeast("places of pipes", shot.count(is("bamboo_pipe")), 20)
                .atLeast("places of a pipe in the glass", shot.count(is("bamboo_pipe_in_greenhouse_glass")), 1)
                .atLeast("places of the sprinklers", shot.count(is("sprinkler")), 1)
                .atLeast("crops", shot.count(place -> place.block().matches("minecraft:(wheat|carrots|potatoes|beetroots)")), ENOUGH / 2);
    }

    private static Predicate<Place> is(String block) {
        return place -> place.block().equals("raureif_glut:" + block);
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

    /**
     * Something in this block moves, such as a shaft. The light of a lantern flickers a little, and that is not enough.
     *
     * @param shots of the same view, one soon after the other
     */
    static Findings turning(List<Shot> shots, String block) {
        Shot first = shots.getFirst();
        Predicate<Place> isThere = place -> place.block().equals(block);
        double most = shots.stream()
                .skip(1)
                .mapToDouble(later -> first.share(
                        place -> Math.abs(Picture.brightness(first.colour(place)) - Picture.brightness(later.colour(place))) >= FLICKER,
                        isThere))
                .max()
                .orElse(0);
        return new Findings().atLeast("places of " + block, first.count(isThere), 40).atLeast("part of it that moves", most, 0.02);
    }

    /** It is on now, and there is frost on it, which makes it whiter. */
    static Findings cold(Shot off, Shot on, String block) {
        Predicate<Place> isLit = place -> place.block().equals(block) && place.detail() == 1;
        Shot[] same = off.both(on, (before, after) -> before.block().equals(block) && after.block().equals(block));
        return new Findings()
                .atMost("places of " + block + " that was on before", off.count(isLit), 0)
                .atLeast("places of it that is on", on.count(isLit), 60)
                .atLeast(
                        "how much whiter it is",
                        same[1].average(place -> true, Picture::whiteness) - same[0].average(place -> true, Picture::whiteness),
                        5);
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
                .atLeast("share of the window", (double) window / picture.colours().length, 0.05)
                .atLeast("dark text on it", (double) text / Math.max(1, window), 0.01);
    }

    /** There is text in exactly this colour, and not only a word of it. */
    static Findings text(Picture picture, int colour) {
        return new Findings().atLeast("pixels of text", Arrays.stream(picture.colours()).filter(other -> isLike(other, colour)).count(), 600);
    }

    /** @param point where it should be, from 0 to 1, or null if that is behind the camera */
    static Findings label(Picture picture, double[] point) {
        int text = 0;
        if (point != null) {
            int reach = picture.height() / 16;
            int middleX = (int) (point[0] * picture.width());
            int middleY = (int) (point[1] * picture.height());
            for (int y = Math.max(0, middleY - reach); y < Math.min(picture.height(), middleY + reach); y++) {
                for (int x = Math.max(0, middleX - reach); x < Math.min(picture.width(), middleX + reach); x++) {
                    text += isLike(picture.at(x, y), LABEL) ? 1 : 0;
                }
            }
        }
        return new Findings().atLeast("light pixels on the label", text, 40);
    }

    private static boolean isLike(int colour, int other) {
        return Math.abs(Picture.red(colour) - Picture.red(other)) <= 6
                && Math.abs(Picture.green(colour) - Picture.green(other)) <= 6
                && Math.abs(Picture.blue(colour) - Picture.blue(other)) <= 6;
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

    /**
     * Both cats look the same as two cats of the game with the right coat, apart from a white spot and an eye.
     *
     * @param before with these coats
     * @param after with other coats, but with the right names
     */
    static Findings realCats(Picture before, Picture after, Picture.Part findus, Picture.Part aristoteles) {
        IntBinaryOperator brighter = (was, is) -> (int) (Picture.brightness(is) - Picture.brightness(was));
        IntBinaryOperator isSpot = (was, is) -> brighter.applyAsInt(was, is) >= 50 && Picture.saturation(is) < 60 ? 1 : 0;
        IntBinaryOperator isLost = (was, is) -> isYellow(was) && brighter.applyAsInt(was, is) <= -30 ? 1 : 0;
        IntBinaryOperator isLeft = (was, is) -> isYellow(was) && isYellow(is) ? 1 : 0;
        IntBinaryOperator hasChanged = (was, is) -> Math.abs(brighter.applyAsInt(was, is)) >= 30 ? 1 : 0;
        return new Findings()
                .atLeast("pixels of the white spot", before.sum(after, findus, isSpot), 40)
                .atLeast("pixels of the lost eye", before.sum(after, aristoteles, isLost), 80)
                .atLeast("pixels of the eye that is left", before.sum(after, aristoteles, isLeft), 80)
                .atMost("part of Findus that has changed", (double) before.sum(after, findus, hasChanged) / findus.size(), 0.1)
                .atMost("part of Aristoteles that has changed", (double) before.sum(after, aristoteles, hasChanged) / aristoteles.size(), 0.1);
    }

    private static boolean isYellow(int colour) {
        return Picture.green(colour) >= 90 && Picture.green(colour) - Picture.blue(colour) >= 60;
    }
}
