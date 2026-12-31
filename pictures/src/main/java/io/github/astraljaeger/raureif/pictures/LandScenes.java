package io.github.astraljaeger.raureif.pictures;

import io.github.astraljaeger.raureif.pictures.Taste.Kind;
import io.github.astraljaeger.raureif.wege.platform.WegeScene;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.Vec3;

/** Pictures of natural land, in a world as everybody gets it. */
final class LandScenes {
    /** The sun is just up, and it is nearly as bright as at noon. */
    private static final int MORNING = 500;

    /** The same before the evening. */
    private static final int LATE = 11_600;

    /** How many views to keep. All but the first one are only for -Pscout. */
    private static final int VIEWS = 5;

    private LandScenes() {}

    /** The same view in summer, after the first frost, in deep snow and in a blizzard. */
    static void landscape(Stage stage) {
        Shot[] shots = new Shot[4];
        stage.world(World.LAND);
        stage.showHoarfrost(true);
        stage.date("summer", 18, MORNING);
        stage.place("a landscape", Places::landscape);
        // Not too much far away, because a blizzard hides it.
        Taste taste = new Taste(6, 0.3, 0.4, 0.12, sample -> 1.2 * Math.min(0.4, sample.share(Kind.LEAVES))
                + 4 * Math.min(0.08, sample.share(Kind.WATER))
                + 0.5 * sample.skyline()
                - 2 * sample.share(Kind.LEAVES, 0, 10));
        stage.camera("landscape", level -> Search.best(
                level,
                Search.around(level, stage.playerPos(), 64, 16, new int[] {3, 8, 14}, new float[] {4, 12}),
                taste,
                VIEWS));
        stage.take("landscape-summer", shot -> shots[0] = shot);
        stage.check("summer", () -> Checks.summer(shots[0]));

        stage.date("fall", 26, MORNING);
        stage.event("early_frost");
        stage.drawn();
        stage.take("landscape-frost", shot -> shots[1] = shot);
        stage.check("the first frost", () -> Checks.frost(shots[0], shots[1]));

        stage.date("winter", 18, MORNING);
        stage.drawn();
        stage.take("landscape-snow", shot -> shots[2] = shot);
        stage.check("snow", () -> Checks.snow(shots[2], 0.3, 2.5));

        stage.event("blizzard");
        stage.drawn();
        stage.take("landscape-blizzard", shot -> shots[3] = shot);
        stage.check("the blizzard", () -> Checks.shortSight(shots[2], shots[3], 40));
    }

    /** Close to the leaves of spruces and of other trees. */
    static void hoarfrost(Stage stage) {
        Shot[] shots = new Shot[2];
        stage.world(World.LAND);
        stage.showHoarfrost(true);
        stage.date("winter", 18, MORNING);
        stage.place("a mixed forest", Places::mixedForest);
        Taste taste = new Taste(4, 0.2, 0.7, 0, sample -> 4 * Math.min(0.2, sample.share(Kind.SPRUCE, 0, 24))
                + 4 * Math.min(0.2, sample.share(Kind.LEAVES, 0, 24))
                + 0.3 * sample.skyline());
        stage.camera("hoarfrost", level -> Search.best(
                level, Search.around(level, stage.playerPos(), 64, 8, new int[] {4, 8}, new float[] {0, 10}), taste, VIEWS));
        stage.showHoarfrost(false);
        stage.drawn();
        stage.takeToCompare("hoarfrost-without", shot -> shots[0] = shot);
        stage.showHoarfrost(true);
        stage.drawn();
        stage.take("hoarfrost", shot -> shots[1] = shot);
        stage.check("hoarfrost", () -> Checks.frost(shots[0], shots[1]));
    }

    static void village(Stage stage) {
        Shot[] shots = new Shot[2];
        BlockPos[] village = new BlockPos[1];
        stage.world(World.LAND);
        stage.showHoarfrost(true);
        stage.date("winter", 18, LATE);
        stage.place("a village", level -> village[0] = Places.structure(level, BuiltinStructures.VILLAGE_TAIGA));
        // Close enough that something of it is left in a blizzard.
        Taste taste = new Taste(6, 0.25, 0.5, 0.05, sample -> 3 * Math.min(0.35, sample.share(Kind.BUILDING))
                + 0.4 * sample.skyline()
                - sample.share(Kind.SPRUCE, 0, 12));
        stage.camera("village", level -> Search.best(
                level, Search.towards(level, village[0], new int[] {10, 16, 22, 28, 34}, new int[] {3, 6, 10}), taste, VIEWS));
        stage.take("village-snow", shot -> shots[0] = shot);
        stage.check("deep snow", () -> Checks.snow(shots[0], 0.3, 2.5));

        stage.event("blizzard");
        stage.drawn();
        stage.take("village-blizzard", shot -> shots[1] = shot);
        stage.check("the blizzard", () -> Checks.shortSight(shots[0], shots[1], 32));
    }

    /** With a sign that one can read. */
    static void bridge(Stage stage) {
        Shot[] shots = new Shot[1];
        BlockPos[] sign = new BlockPos[1];
        stage.world(World.LAND);
        stage.date("summer", 4, MORNING);
        stage.place("a ruined bridge", level -> {
            sign[0] = WegeScene.bridgeWithSign(level, 9, 30, 0);
            if (sign[0] == null) {
                throw new IllegalStateException("There is no bridge");
            }
            return sign[0];
        });
        Taste taste = new Taste(1.3, 0.3, 0, 0, sample -> 5 * Math.min(0.2, sample.share(Kind.BUILDING, 4, 60))
                + 2 * Math.min(0.15, sample.share(Kind.WATER))
                - 2 * sample.share(Kind.LEAVES, 0, 8));
        stage.camera("bridge", level -> Search.best(level, signViews(level, sign[0]), taste, VIEWS));
        stage.take("bridge", shot -> shots[0] = shot);
        stage.check("the bridge", () -> {
            ClientLevel level = stage.level();
            stage.say("    The sign says: " + text(level, sign[0]));
            return Checks.sign(shots[0], stage.view().lens(), board(level, sign[0], stage.view()))
                    .atLeast("share of the bridge", shots[0].share(LandScenes::isBridge, place -> true), 0.03)
                    .atLeast("words in English on the sign", text(level, sign[0]).contains("blocks") ? 1 : 0, 1);
        });
    }

    private static boolean isBridge(Place place) {
        return place.block().contains("stone_brick") || place.block().contains("mossy_cobblestone");
    }

    // Signs

    private static String text(ClientLevel level, BlockPos pos) {
        SignBlockEntity sign = (SignBlockEntity) level.getBlockEntity(pos);
        return Stream.of(sign.getFrontText().getMessages(false)).map(Component::getString).collect(Collectors.joining(" / "));
    }

    /** The direction in which the front looks, and its middle. */
    private static Vec3 front(ClientLevel level, BlockPos pos) {
        return View.vector(Lens.direction(level.getBlockState(pos).getValue(StandingSignBlock.ROTATION) * 22.5, 0));
    }

    private static Vec3 middleOfBoard(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.833, pos.getZ() + 0.5);
    }

    /** Close to one of the two sides, so that it is on the left or on the right, and the bridge beside it. */
    private static List<View> signViews(ClientLevel level, BlockPos pos) {
        List<View> views = new ArrayList<>();
        Vec3 middle = middleOfBoard(pos);
        for (int side = 0; side < 2; side++) {
            Vec3 normal = front(level, pos).scale(side == 0 ? 1 : -1);
            for (int angle = -50; angle <= 50; angle += 10) {
                Vec3 direction = normal.yRot((float) Math.toRadians(angle));
                for (double distance : new double[] {2, 2.4, 2.8}) {
                    for (double height : new double[] {0, 0.4, 0.8}) {
                        Vec3 eye = middle.add(direction.scale(distance)).add(0, height, 0);
                        View straight = View.at(eye, middle, 60);
                        for (int turn : new int[] {-28, -20, 20, 28}) {
                            View view = new View(eye, straight.yaw() + turn, 6, 60);
                            if (isWhole(level, pos, view)) {
                                views.add(view);
                            }
                        }
                    }
                }
            }
        }
        return views;
    }

    /** Whether nothing is in front of the sign, and all of it is in the picture. */
    private static boolean isWhole(ClientLevel level, BlockPos pos, View view) {
        double[][] corners = board(level, pos, view);
        for (int i = 0; i < 9; i++) {
            double[] offset = new double[3];
            for (int axis = 0; axis < 3; axis++) {
                offset[axis] = corners[0][axis]
                        + (corners[1][axis] - corners[0][axis]) * (i % 3) / 2
                        + (corners[2][axis] - corners[0][axis]) * (i / 3) / 2;
            }
            double[] point = view.lens().find(offset);
            if (point == null || point[0] < 0.03 || point[0] > 0.97 || point[1] < 0.03 || point[1] > 0.97) {
                return false;
            }
            Vec3 way = View.vector(offset);
            Rays.Hit hit = Rays.look(level, view.eye(), way.normalize());
            if (hit != null && !hit.pos().equals(pos) && hit.distance() < way.length() - 0.1) {
                return false;
            }
        }
        return true;
    }

    /** The upper left, upper right and lower left corner of the side that the camera sees, from the camera. */
    private static double[][] board(ClientLevel level, BlockPos pos, View view) {
        Vec3 middle = middleOfBoard(pos);
        Vec3 normal = front(level, pos);
        if (normal.dot(view.eye().subtract(middle)) < 0) {
            normal = normal.scale(-1);
        }
        middle = middle.add(normal.scale(0.05));
        // Whoever looks at it has its right side on the right.
        Vec3 right = new Vec3(normal.z, 0, -normal.x).scale(0.49);
        Vec3 up = new Vec3(0, 0.24, 0);
        return new double[][] {
            view.offset(middle.subtract(right).add(up)),
            view.offset(middle.add(right).add(up)),
            view.offset(middle.subtract(right).subtract(up))
        };
    }
}
