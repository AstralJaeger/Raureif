package io.github.astraljaeger.raureif.pictures;

import org.jetbrains.annotations.Nullable;

/**
 * Which direction a point of a picture shows, and the other way round. Knows nothing about the game, but its angles are the same:
 * with a yaw of 0 it looks to where z gets larger, and with a positive pitch down.
 *
 * <p>Points are from 0 to 1 in both directions, from the upper left corner.
 */
final class Lens {
    private final double[] forward;
    private final double[] up;
    private final double[] right;
    private final double tangentX;
    private final double tangentY;

    /**
     * @param fieldOfView in degrees, from the lower to the upper edge, as in the settings of the game
     * @param aspect width of the picture for a height of 1
     */
    Lens(double yaw, double pitch, double fieldOfView, double aspect) {
        forward = direction(yaw, pitch);
        up = direction(yaw, pitch - 90);
        right = new double[] {
            forward[1] * up[2] - forward[2] * up[1],
            forward[2] * up[0] - forward[0] * up[2],
            forward[0] * up[1] - forward[1] * up[0]
        };
        tangentY = Math.tan(Math.toRadians(fieldOfView / 2));
        tangentX = tangentY * aspect;
    }

    static double[] direction(double yaw, double pitch) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        return new double[] {-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
    }

    /** With a length of 1. */
    double[] at(double x, double y) {
        double[] result = new double[3];
        double length = 0;
        for (int i = 0; i < 3; i++) {
            result[i] = forward[i] + right[i] * (2 * x - 1) * tangentX + up[i] * (1 - 2 * y) * tangentY;
            length += result[i] * result[i];
        }
        for (int i = 0; i < 3; i++) {
            result[i] /= Math.sqrt(length);
        }
        return result;
    }

    /**
     * Where something is in the picture.
     *
     * @param offset from the camera
     * @return null if it is behind the camera. Less than 0 or more than 1 is outside of the picture.
     */
    double @Nullable [] find(double[] offset) {
        double depth = dot(offset, forward);
        return depth <= 0
                ? null
                : new double[] {
                    0.5 + dot(offset, right) / (2 * depth * tangentX), 0.5 - dot(offset, up) / (2 * depth * tangentY)
                };
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
