package mcheli.ship;

final class MCH_ShipMotion {
    private MCH_ShipMotion() {}

    static double vertical(double velocity, double depth, float gravity) {
        if (depth <= 0.0D) return (velocity + gravity) * 0.98D;
        // The common depth sampler measures five slices. Rest at three submerged slices.
        return velocity * 0.72D + (depth - 0.6D) * 0.09D;
    }

    static boolean afloat(double depth, boolean grounded) {
        // A single wet slice can be the edge of the hull overhanging a dock.
        return !grounded && depth >= 0.4D;
    }

    static float rudder(float current, int target) {
        float next = current + (target - current) * (target == 0 ? 0.4F : 0.24F);
        return Math.abs(target - next) < 0.01F ? target : next;
    }

    static double throttle(double current, boolean powered, boolean up, boolean down, MCH_ShipInfo info) {
        if (!powered || (up && down)) return 0.0D;
        if (!up && !down) return current;
        double next = current + (up ? 0.02D : -0.02D) * info.throttleUpDown;
        if (current * next < 0 || Math.abs(next) < 0.000001D) return 0.0D;
        return Math.max(info.enableBack ? -1.0D : 0.0D, Math.min(1.0D, next));
    }

    static float soundLoad(double throttle, double knots, float maxSpeed) {
        // Ease down with the wake when the helm returns to neutral.
        double headway = maxSpeed > 0 ? knots * 1852.0D / (72000.0D * maxSpeed) : 0;
        return (float) Math.min(1, Math.max(Math.abs(throttle), 0.65D * headway));
    }

    static float engineVolume(boolean running, float load) {
        return running ? 0.12F + 0.88F * load : 0.0F;
    }

    static double forwardSpeed(double speed, double drive, MCH_ShipInfo info) {
        if (drive == 0) return speed * info.motionFactor;
        double target = drive * info.speed * (drive > 0 ? 1.0D : 0.4D);
        double step = 0.018D * info.throttleUpDown;
        return speed + Math.max(-step, Math.min(step, target - speed));
    }

    static double brake(double speed) {
        // Normal coasting drag has already been applied by forwardSpeed.
        return Math.abs(speed) < 0.01D ? 0.0D : speed * 0.94D;
    }

    static float turn(double speed, float steer, MCH_ShipInfo info) {
        if (info.speed <= 0.0F) return 0.0F;
        // Rudder authority builds with headway and reverses when backing up.
        double response = Math.max(-1.0D, Math.min(1.0D, speed * 3.0D / info.speed));
        return (float) (steer * info.mobilityYaw * response);
    }
}
