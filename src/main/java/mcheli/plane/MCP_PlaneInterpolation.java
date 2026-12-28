package mcheli.plane;

/** Client pilot displacement only. Never overwrites server velocity or the tracker target. */
final class MCP_PlaneInterpolation {
    double x, y, z;
    private int missingTicks;
    private boolean tracking;

    boolean step(double dx, double dy, double dz, int remaining, double speedLimit) {
        if (remaining <= 0) {
            if (!tracking) return false;
            // The three vanilla interpolation steps have already run. Bridge at most
            // two more ticks, then hold until a new position arrives.
            if (missingTicks < 2) {
                ++missingTicks;
            } else {
                x = y = z = 0.0D;
            }
            return true;
        }

        dx /= remaining;
        dy /= remaining;
        dz /= remaining;
        double speedSq = dx * dx + dy * dy + dz * dz;
        // Leave taxi speeds, teleports and large corrections to normal interpolation.
        if (!(speedSq >= 0.25D && speedSq <= 4.0D * speedLimit * speedLimit)) {
            tracking = false;
            return false;
        }
        // Uneven delivery changes the distance left to cover in three steps.
        // Dampen changes along the flight path without delaying a reversal.
        double keep = tracking && remaining > 1 && x * dx + y * dy + z * dz > 0.0D ? 0.6D : 0.0D;
        x = dx + keep * (x - dx);
        y = dy + keep * (y - dy);
        z = dz + keep * (z - dz);
        tracking = true;
        missingTicks = 0;
        return true;
    }
}
