package mcheli.aircraft;

/** Render-time control calculations, independent of Minecraft client classes. */
public final class MCH_AircraftControlMath {
    private MCH_AircraftControlMath() {
    }

    // Stick and mouse inputs are aircraft-relative. Only the world heading changes.
    static float borderHeading(boolean pilot, float localYaw, float serverYaw, float delta) {
        return pilot ? localYaw + delta : serverYaw;
    }

    static boolean matchesBorderHeading(float current, float incoming) {
        float difference = Math.abs((incoming - current) % 360.0F);
        return difference < 90.0F || difference > 270.0F;
    }

    public static float tickDelta(float delta) {
        return Float.isNaN(delta) || Float.isInfinite(delta) ? 0.0F : Math.max(0.0F, Math.min(delta, 1.0F));
    }

    public static float rotationStep(float input, double limit, float factor, float delta) {
        if (Float.isNaN(input) || Float.isInfinite(input)) {
            return 0.0F;
        }
        return (float) (Math.max(-limit, Math.min(input, limit)) * factor * 0.06D * tickDelta(delta));
    }

    public static float retention(float perTick, float delta) {
        return (float) Math.pow(perTick, tickDelta(delta));
    }

    public static float planeRollInput(float mouseX, float keyRoll, float mobility,
            boolean flightSim, boolean vtol) {
        float mouseFactor = flightSim ? 2.0F : (vtol ? 1.0F : 0.5F);
        // Restore the pre-jitter-fix key rate: 0.5 degrees * 3 reference frames
        // per tick. setAngles still integrates it using actual elapsed time once.
        float key = flightSim ? 0.0F : keyRoll * (1.5F / 0.048F);
        return (mouseX * mouseFactor + key) * mobility;
    }

    // Rotate the existing velocity in the pitch plane. Positive flight angle points up.
    public static double planePitchStep(double forward, double vertical, double noseAngle, double blend) {
        double error = noseAngle - Math.atan2(vertical, forward);
        double wrapped = Math.atan2(Math.sin(error), Math.cos(error));
        return Math.max(-0.08D, Math.min(0.08D, wrapped * 0.15D)) * blend;
    }

    public static double planePitchBlend(double noseAngle) {
        double fraction = Math.max(0.0D, Math.min(1.0D, (Math.abs(noseAngle) - Math.toRadians(10)) / Math.toRadians(45)));
        return fraction * fraction * (3.0D - 2.0D * fraction);
    }

    public static float planeFlightSpeedFactor(double forwardSpeed, float maxSpeed) {
        double effectiveSpeed = Math.max(0.01D, Math.min(0.6D, maxSpeed * 0.45D));
        return (float) Math.max(0.0D, Math.min(1.0D, forwardSpeed / effectiveSpeed));
    }

    public static float planeBankYawRate(float roll, float pitch, float speedFactor, float yawMobility) {
        double bank = Math.sin(Math.toRadians(roll));
        double horizontal = Math.max(0.0D, Math.cos(Math.toRadians(pitch)));
        return (float) (bank * horizontal * speedFactor * Math.min(0.6F, 0.4F * yawMobility));
    }

    // Pitch input already turns a banked plane. Only supply the remaining
    // passive turn, preserving stronger steering and allowing counter-steering.
    public static float remainingBankYaw(float bankStep, float steeringStep) {
        if (bankStep * steeringStep <= 0.0F) return bankStep;
        return Math.copySign(Math.max(0.0F, Math.abs(bankStep) - Math.abs(steeringStep)), bankStep);
    }

    public static double planeLiftAdjustment(float speedFactor, float roll, double throttle) {
        double uprightLift = Math.max(0.0D, Math.cos(Math.toRadians(roll)));
        // Keep the trim at full forward speed in level flight, and allow some lift when gliding.
        return 0.006D * (speedFactor * speedFactor - 1.0D)
                + speedFactor * (0.012D * (uprightLift - 1.0D) + 0.012D * (1.0D - throttle));
    }

    public static double planeRollLimit(float mobility, boolean flightSim) {
        // Normal-mode keyboard demand reaches about 62.5 at full input. The old
        // 40-unit cap would clip the restored rate; mouse and keys share this cap.
        return (flightSim ? 40.0D : 80.0D) * mobility;
    }
}
