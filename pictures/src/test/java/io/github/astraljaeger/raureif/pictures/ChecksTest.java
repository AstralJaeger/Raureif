package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Each check accepts what it is for, and notices when the effect is missing. The colours are like those in the game. */
class ChecksTest {
    private static final int WIDTH = 100;
    private static final int PLACES = 60 * WIDTH;
    private static final int SKY = 0xB5CFFF;
    private static final int LEAF = 0x2F4A2F;
    private static final int DARK_LEAF = 0x1C301C;
    private static final int FROST = 0xC8D2DC;
    private static final int GRASS = 0x5E8A3C;
    private static final int SNOW = 0xE4ECF4;

    private record Cell(String block, int detail, double distance, int colour) {
        Cell(String block, int colour) {
            this("minecraft:" + block, 0, 20, colour);
        }

        Cell painted(int other) {
            return new Cell(block, detail, distance, other);
        }
    }

    private static final Cell AIR = new Cell("", 0, 200, SKY);

    private static Shot shot(IntFunction<Cell> cells) {
        int[] colours = new int[PLACES];
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < PLACES; i++) {
            Cell cell = cells.apply(i);
            colours[i] = cell.colour;
            int x = i % WIDTH;
            int y = i / WIDTH;
            places.add(new Place(x, y, cell.block, cell.detail, x, 0, y, cell.distance, 30 - y));
        }
        return new Shot("test", new Picture(WIDTH, PLACES / WIDTH, colours), places);
    }

    private static void assertFine(Findings findings) {
        assertEquals(List.of(), findings.problems());
    }

    private static void assertBad(Findings findings, String why) {
        assertFalse(findings.problems().isEmpty(), why);
    }

    // The seasons

    /** A third each: sky, leaves, ground. */
    private static Shot forest(IntPredicate isWhite, Cell ground, IntUnaryOperator light) {
        return shot(i -> {
            Cell cell = i < PLACES / 3
                    ? AIR
                    : i < 2 * PLACES / 3
                            ? new Cell("oak_leaves", isWhite.test(i) ? FROST : i % 2 == 0 ? LEAF : DARK_LEAF)
                            : ground;
            return cell.painted(light.applyAsInt(cell.colour));
        });
    }

    private static final Cell MEADOW = new Cell("grass_block", GRASS);
    private static final Cell DEEP_SNOW = new Cell("minecraft:snow", 4, 20, SNOW);
    private static final IntPredicate NONE = i -> false;
    private static final IntPredicate SOME = i -> i % 5 < 2;
    private static final IntUnaryOperator DAY = colour -> colour;
    private static final IntUnaryOperator BRIGHTER = colour -> Math.min(255, Picture.red(colour) + 40) << 16
            | Math.min(255, Picture.green(colour) + 40) << 8
            | Math.min(255, Picture.blue(colour) + 40);

    @Test
    void summerIsGreen() {
        assertFine(Checks.summer(forest(NONE, MEADOW, DAY)));
        assertBad(Checks.summer(forest(i -> true, MEADOW, DAY)), "white leaves");
        assertBad(Checks.summer(forest(NONE, DEEP_SNOW, DAY)), "snow");
    }

    @Test
    void frostIsOnlyOnLeaves() {
        Shot before = forest(NONE, MEADOW, DAY);
        assertFine(Checks.frost(before, forest(SOME, MEADOW, DAY)));
        assertBad(Checks.frost(before, before), "no change");
        assertBad(Checks.frost(forest(SOME, MEADOW, DAY), before), "frost that goes");
        assertBad(Checks.frost(before, forest(NONE, MEADOW, BRIGHTER)), "a brighter day");
        Shot meadow = shot(i -> MEADOW);
        assertBad(Checks.frost(meadow, meadow), "no leaves");
    }

    /** As with Sodium: most trees are white, but a few far away are still green. The average does not notice. */
    @Test
    void aTreeWithoutFrostIsFound() {
        Shot before = forest(NONE, MEADOW, DAY);
        // 24 places wide and 12 high, in the middle of the leaves
        IntPredicate isGreenTree = i -> i % WIDTH >= 40 && i % WIDTH < 64 && i / WIDTH >= 24 && i / WIDTH < 36;
        Findings findings = Checks.frost(before, forest(SOME.and(isGreenTree.negate()), MEADOW, DAY));
        assertEquals(1, findings.problems().size(), findings.problems().toString());
        assertTrue(findings.problems().getFirst().startsWith("largest area without any frost"));
    }

    /** A white cloud above close leaves has moved on in the second picture. The leaves below it have as much frost as all others. */
    @Test
    void aCloudThatMovesIsNoMissingFrost() {
        Shot before = closeTree(0xFFFFFF, NONE);
        assertFine(Checks.frost(before, closeTree(SKY, SOME)));
        assertBad(Checks.frost(before, closeTree(SKY, SOME.and(i -> i % WIDTH < 60))), "a part without frost");
    }

    private static Shot closeTree(int sky, IntPredicate isWhite) {
        return shot(i -> i < PLACES / 3
                ? AIR.painted(sky)
                : new Cell("minecraft:oak_leaves", 0, 2, isWhite.test(i) ? FROST : i % 2 == 0 ? LEAF : DARK_LEAF));
    }

    @Test
    void onlyPlacesSideBySideAreOneArea() {
        Shot shot = shot(i -> MEADOW);
        boolean[] what = new boolean[PLACES];
        // The end of one line and the beginning of the next one are not neighbours. Neither are corners.
        what[WIDTH - 1] = true;
        what[WIDTH] = true;
        what[2 * WIDTH + 1] = true;
        assertEquals(1, shot.largestArea(what));
        what[2 * WIDTH] = true;
        assertEquals(3, shot.largestArea(what));
    }

    @Test
    void snowIsDeepAndWhite() {
        assertFine(Checks.snow(forest(SOME, DEEP_SNOW, DAY), 0.3, 2.5));
        assertBad(Checks.snow(forest(SOME, MEADOW, DAY), 0.3, 2.5), "no snow");
        assertBad(Checks.snow(forest(SOME, new Cell("minecraft:snow", 1, 20, SNOW), DAY), 0.3, 2.5), "only one layer");
        assertBad(Checks.snow(forest(SOME, DEEP_SNOW.painted(0x303030), DAY), 0.3, 2.5), "at night");
    }

    // The air

    private static Shot hills(double left, int horizon) {
        return shot(i -> {
            if (i < PLACES / 2) {
                return AIR.painted(horizon);
            }
            int light = (int) (150 + (i % 2 == 0 ? 30 : -30) * left);
            return new Cell("minecraft:oak_leaves", 0, 90, light << 16 | light << 8 | light);
        });
    }

    @Test
    void fogHidesWhatIsFarAway() {
        assertFine(Checks.shortSight(hills(1, SKY), hills(0.2, SKY), 64, 0.6));
        assertBad(Checks.shortSight(hills(1, SKY), hills(1, SKY), 64, 0.6), "no fog");
        assertBad(Checks.shortSight(hills(0, SKY), hills(0, SKY), 64, 0.6), "nothing to see on a clear day");
        assertBad(Checks.shortSight(hills(1, SKY), hills(0.2, SKY), 100, 0.6), "nothing is far away");
    }

    @Test
    void smogIsGrey() {
        assertFine(Checks.greyHorizon(hills(1, SKY), hills(1, 0xA8A8A0)));
        assertBad(Checks.greyHorizon(hills(1, SKY), hills(1, SKY)), "clean air");
        assertBad(Checks.greyHorizon(hills(1, 0xA8A8A0), hills(1, 0xA8A8A0)), "grey from the beginning");
    }

    // What is built

    private static final Cell BRICKS = new Cell("stone_bricks", 0x7A797A);
    private static final Cell MOSSY = new Cell("mossy_stone_bricks", 0x737969);

    @Test
    void anAgedWallIsMossy() {
        Shot fresh = shot(i -> BRICKS);
        assertFine(Checks.aged(fresh, shot(i -> i % 5 == 0 ? MOSSY : BRICKS)));
        assertBad(Checks.aged(fresh, fresh), "nothing has aged");
        assertBad(Checks.aged(fresh, shot(i -> i % 5 == 0 ? MOSSY.painted(BRICKS.colour) : BRICKS)), "not to be seen");
    }

    private static Shot fields(int ripeInside, int ripeOutside, Cell ground) {
        return shot(i -> {
            boolean isInside = i % WIDTH < 50;
            if (i % 4 == 0) {
                return new Cell("minecraft:wheat", isInside ? ripeInside : ripeOutside, 12, isInside ? 0x9AA84A : 0x6A7A5A);
            }
            return isInside ? new Cell("farmland", 0x5A4030) : ground;
        });
    }

    @Test
    void cropsOnlyGrowBelowTheGlass() {
        Predicate<Place> isInside = place -> place.blockX() < 50;
        assertFine(Checks.greenhouse(fields(100, 0, DEEP_SNOW), isInside));
        assertBad(Checks.greenhouse(fields(0, 0, DEEP_SNOW), isInside), "nothing grows");
        assertBad(Checks.greenhouse(fields(100, 100, DEEP_SNOW), isInside), "everything grows");
        assertBad(Checks.greenhouse(fields(100, 0, MEADOW), isInside), "no winter");
    }

    // The garden with rainwater

    private static final int STRAW = 0xA68826;
    private static final int TUB = 0x735431;

    /** From top to bottom: the large reservoir, the small one, pipes, the pipe in the glass, a sprinkler, and crops. */
    private static Shot garden(int small, String inGlass) {
        return shot(i -> switch (i / WIDTH / 10) {
            case 0 -> new Cell("raureif_glut:rain_reservoir", 0, 12, TUB);
            case 1 -> new Cell("raureif_glut:rain_reservoir", 0, 9, i % 2 == 0 ? small : TUB);
            case 2 -> new Cell("raureif_glut:bamboo_pipe", 0, 12, 0x8A9A3C);
            case 3 -> new Cell(inGlass, 0, 16, 0x8A9A3C);
            case 4 -> new Cell("raureif_glut:sprinkler", 0, 12, 0xC06A4A);
            default -> new Cell("wheat", 0xB8A24A);
        });
    }

    @Test
    void rainwaterRunsThroughGlass() {
        String inGlass = "raureif_glut:bamboo_pipe_in_greenhouse_glass";
        Predicate<Place> isSmall = place -> place.y() >= 10;
        assertFine(Checks.rainwater(garden(STRAW, inGlass), isSmall));
        assertBad(Checks.rainwater(garden(TUB, inGlass), isSmall), "no straw");
        assertBad(Checks.rainwater(garden(STRAW, "raureif_glut:bamboo_pipe"), isSmall), "a hole in the glass");
        assertBad(Checks.rainwater(shot(i -> MEADOW), isSmall), "nothing is there");
    }

    // The electric heater and its screen

    private static final String HEATER = "raureif_strom:electric_heater";

    private static Shot livingRoom(int lit, int coils) {
        return shot(i -> i % WIDTH < 20
                ? new Cell(HEATER, lit, 5, i % WIDTH % 4 == 0 ? coils : 0x7C8388)
                : new Cell("spruce_planks", 0x735431));
    }

    @Test
    void aHeaterBurnsAndGlows() {
        assertFine(Checks.burning(livingRoom(1, 0xF2691B), HEATER, 100, 0.01));
        assertBad(Checks.burning(livingRoom(0, 0xF2691B), HEATER, 100, 0.01), "it is off");
        assertBad(Checks.burning(livingRoom(1, 0x6B3322), HEATER, 100, 0.01), "nobody sees it burn");
        assertBad(Checks.burning(shot(i -> MEADOW), HEATER, 100, 0.01), "it is not there");
    }

    /** As with a cat in front of it: 9 of 1,800 places. */
    @Test
    void aSmallFireIsEnoughIfTheSceneSaysSo() {
        IntFunction<Shot> withFire = colour -> shot(i -> i % WIDTH < 20
                ? new Cell(HEATER, 1, 5, i % (10 * WIDTH) == 0 ? colour : 0x7C8388)
                : new Cell("spruce_planks", 0x735431));
        assertFine(Checks.burning(withFire.apply(0xF2691B), HEATER, 100, 0.004));
        assertBad(Checks.burning(withFire.apply(0xF2691B), HEATER, 100, 0.01), "too small for other scenes");
        assertBad(Checks.burning(withFire.apply(0x6B3322), HEATER, 100, 0.004), "a cold one");
    }

    @Test
    void aStationWarns() {
        Cell dark = new Cell("minecraft:redstone_lamp", 0, 5, 0x5A3A22);
        Cell light = new Cell("minecraft:redstone_lamp", 1, 5, 0xD9A066);
        Shot calm = shot(i -> i % WIDTH < 10 ? dark : AIR);
        Shot danger = shot(i -> i % WIDTH < 10 ? light : i % WIDTH < 12 ? AIR.painted(0xE0342B) : AIR);
        assertFine(Checks.danger(calm, danger));
        assertBad(Checks.danger(calm, calm), "nothing comes");
        assertBad(Checks.danger(danger, danger), "it was so before");
        assertBad(Checks.danger(calm, shot(i -> i % WIDTH < 10 ? light : AIR)), "no cone");
        assertBad(Checks.danger(calm, shot(i -> i % WIDTH < 12 ? AIR.painted(0xE0342B) : AIR)), "no redstone");
    }

    @Test
    void aRoomIsWarm() {
        Predicate<Place> isInside = place -> !place.isSky();
        IntFunction<Cell> night = i -> new Cell("", 0, 200, 0x101018);
        assertFine(Checks.warmLight(shot(i -> i % WIDTH < 20 ? night.apply(i) : new Cell("bricks", 0xA06040)), isInside));
        assertBad(Checks.warmLight(shot(i -> i % WIDTH < 20 ? night.apply(i) : new Cell("bricks", 0x201810)), isInside), "dark");
        assertBad(Checks.warmLight(shot(i -> i % WIDTH < 20 ? night.apply(i) : new Cell("stone", 0x909090)), isInside), "cold");
        assertBad(Checks.warmLight(shot(i -> new Cell("bricks", 0xA06040)), isInside), "no window");
    }

    @Test
    void aShaftTurns() {
        // The heater is on the left. Its shaft is 5 of 20 columns wide.
        IntFunction<Shot> turned = light -> shot(i -> i % WIDTH < 20
                ? new Cell(HEATER, 1, 5, i % WIDTH < 5 ? light * 0x010101 : 0x7C8388)
                : new Cell("spruce_planks", 0x735431));
        assertFine(Checks.turning(List.of(turned.apply(120), turned.apply(120), turned.apply(160)), HEATER));
        assertBad(Checks.turning(List.of(turned.apply(120), turned.apply(120), turned.apply(120)), HEATER), "it stands still");
        assertBad(Checks.turning(List.of(turned.apply(120), turned.apply(125)), HEATER), "only the light flickers");
        assertBad(Checks.turning(List.of(shot(i -> MEADOW), shot(i -> BRICKS)), HEATER), "it is not there");
    }

    @Test
    void aCoolerIsWhiteWithFrost() {
        IntFunction<Shot> cooler = lit -> shot(i -> i % WIDTH < 20 ? new Cell(HEATER, lit, 5, lit == 1 ? 0xA8B4BA : 0x7C8388) : BRICKS);
        assertFine(Checks.cold(cooler.apply(0), cooler.apply(1), HEATER));
        assertBad(Checks.cold(cooler.apply(1), cooler.apply(1), HEATER), "it was on before");
        assertBad(Checks.cold(cooler.apply(0), cooler.apply(0), HEATER), "it is off");
        assertBad(Checks.cold(cooler.apply(0), shot(i -> i % WIDTH < 20 ? new Cell(HEATER, 1, 5, 0x7C8388) : BRICKS), HEATER), "no frost");
    }

    @Test
    void textHasItsColour() {
        IntFunction<Picture> withText = pixels -> shot(i -> BRICKS.painted(i < pixels ? 0x55FFFF : BRICKS.colour)).picture();
        assertFine(Checks.text(withText.apply(700), 0x55FFFF));
        assertBad(Checks.text(withText.apply(100), 0x55FFFF), "only a word");
        assertBad(Checks.text(withText.apply(700), 0xAAAAAA), "another colour");
    }

    @Test
    void aLabelIsWhereItBelongs() {
        int size = 400;
        Picture picture = new Picture(size, size, IntStream.range(0, size * size)
                .map(i -> Math.abs(i % size - 200) < 8 && Math.abs(i / size - 200) < 8 ? 0xEDEDED : BRICKS.colour)
                .toArray());
        assertFine(Checks.label(picture, new double[] {0.5, 0.5}));
        assertBad(Checks.label(picture, new double[] {0.2, 0.5}), "somewhere else");
        assertBad(Checks.label(picture, null), "behind the camera");
        assertBad(Checks.label(shot(i -> BRICKS).picture(), new double[] {0.5, 0.5}), "no label");
    }

    @Test
    void aWindowHasText() {
        IntUnaryOperator window = i -> i % WIDTH < 40 ? (i % 20 == 0 ? 0x404040 : 0xC6C6C6) : 0x305030;
        assertFine(Checks.window(shot(i -> new Cell("stone", window.applyAsInt(i))).picture()));
        assertBad(Checks.window(shot(i -> new Cell("stone", i % WIDTH < 40 ? 0xC6C6C6 : 0x305030)).picture()), "it is empty");
        assertBad(Checks.window(shot(i -> MEADOW).picture()), "no window");
    }

    // The sign

    private static final int WOOD = 0xB08850;

    /** A board of 1 to 0.5 blocks, seen from 2 blocks away. */
    private static final double[][] BOARD = {{0.5, 0.25, 2}, {-0.5, 0.25, 2}, {0.5, -0.25, 2}};

    private static Findings sign(boolean hasText, double[][] board) {
        Lens lens = new Lens(0, 0, 60, (double) WIDTH * WIDTH / PLACES);
        Shot shot = shot(i -> {
            double[] at = lens.at((i % WIDTH + 0.5) / WIDTH, (i / WIDTH + 0.5) * WIDTH / PLACES);
            double x = 2 * at[0] / at[2];
            double y = 2 * at[1] / at[2];
            boolean isText = hasText && Math.abs(x) < 0.4 && Math.abs(y) < 0.15 && i % 4 == 0;
            return Math.abs(x) <= 0.5 && Math.abs(y) <= 0.25 ? new Cell("oak_sign", isText ? 0x181410 : WOOD) : AIR;
        });
        return Checks.sign(shot, lens, board);
    }

    @Test
    void aSignHasText() {
        assertFine(sign(true, BOARD));
        assertBad(sign(false, BOARD), "nothing on it");
        assertBad(sign(true, new double[][] {{2.5, 0.25, 2}, {1.5, 0.25, 2}, {2.5, -0.25, 2}}), "beside the picture");
        assertBad(sign(true, new double[][] {{0.5, 0.25, -2}, {-0.5, 0.25, -2}, {0.5, -0.25, -2}}), "behind the camera");
    }

    /** A cat with two eyes beside a black one. */
    private static Picture cats(boolean isReal, int coat) {
        int[] colours = new int[80 * 40];
        for (int i = 0; i < colours.length; i++) {
            int x = i % 80;
            int y = i / 80;
            boolean isSpot = x >= 20 && x < 30 && y >= 20 && y < 30;
            boolean isRightEye = x >= 45 && x < 55 && y >= 10 && y < 20;
            boolean isLeftEye = x >= 65 && x < 75 && y >= 10 && y < 20;
            colours[i] = isSpot && isReal
                    ? 0xD8D6D2
                    : isRightEye || isLeftEye && !isReal ? 0xC0B030 : isLeftEye ? 0x38261A : x < 40 ? 0x101018 : coat;
        }
        return new Picture(80, 40, colours);
    }

    @Test
    void realCatsDifferInASpotAndAnEye() {
        Picture.Part findus = new Picture.Part(0, 0, 40, 40);
        Picture.Part aristoteles = new Picture.Part(40, 0, 80, 40);
        Picture before = cats(false, 0x805E45);
        assertEquals(List.of(), Checks.realCats(before, cats(true, 0x805E45), findus, aristoteles).problems());
        assertEquals(2, Checks.realCats(before, before, findus, aristoteles).problems().size(), "no spot, and no lost eye");
        assertEquals(1, Checks.realCats(before, cats(true, 0xE0E0E0), findus, aristoteles).problems().size(), "the white coat is still there");
    }
}
