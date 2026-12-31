package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/**
 * Where the camera is and where it looks.
 *
 * @param fieldOfView in degrees, as in the settings of the game
 */
record View(Vec3 eye, float yaw, float pitch, int fieldOfView) {
    static final int USUAL_FIELD = 70;

    /** Of the window. */
    static final double ASPECT = 16.0 / 9;

    /** @param target what is in the middle of the picture */
    static View at(Vec3 eye, Vec3 target, int fieldOfView) {
        Vec3 way = target.subtract(eye);
        return new View(
                eye,
                (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
                (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())),
                fieldOfView);
    }

    Lens lens() {
        return new Lens(yaw, pitch, fieldOfView, ASPECT);
    }

    static Vec3 vector(double[] values) {
        return new Vec3(values[0], values[1], values[2]);
    }

    double[] offset(Vec3 place) {
        return new double[] {place.x - eye.x, place.y - eye.y, place.z - eye.z};
    }

    /** @param grid pixels from one place to the next */
    List<Place> places(BlockGetter level, int width, int height, int grid) {
        Lens lens = lens();
        List<Place> places = new ArrayList<>();
        for (int y = grid / 2; y < height; y += grid) {
            for (int x = grid / 2; x < width; x += grid) {
                Vec3 direction = vector(lens.at((x + 0.5) / width, (y + 0.5) / height));
                Rays.Hit hit = Rays.look(level, eye, direction);
                double elevation = Math.toDegrees(Math.asin(direction.y));
                places.add(
                        hit == null
                                ? new Place(x, y, "", 0, 0, 0, 0, Rays.FARTHEST, elevation)
                                : new Place(
                                        x,
                                        y,
                                        hit.block(),
                                        hit.detail(),
                                        hit.pos().getX(),
                                        hit.pos().getY(),
                                        hit.pos().getZ(),
                                        hit.distance(),
                                        elevation));
            }
        }
        return places;
    }
}
