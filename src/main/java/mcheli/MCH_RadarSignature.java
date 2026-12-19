package mcheli;

import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.plane.MCP_PlaneInfo;

/** Shared range rule for live aircraft and distant radar snapshots. */
public final class MCH_RadarSignature {
    private MCH_RadarSignature() {}

    public static boolean hasReducedAspect(MCH_AircraftInfo target) {
        return (target instanceof MCP_PlaneInfo || target instanceof MCH_HeliInfo)
            && (target.radarRcsFrontFactor < 1.0F || target.radarRcsSideFactor < 1.0F
                || target.radarRcsRearFactor < 1.0F);
    }

    // Offsets point from the target to the radar. Use the same origin on both sides.
    public static boolean inRange(MCH_AircraftInfo radar, MCH_AircraftInfo target,
                                  double dx, double dy, double dz, float targetYaw) {
        if (radar == null || target == null) return false;
        double range = radar.radarMaxTargetRange > 0.0F ? Math.min(4096.0D, radar.radarMaxTargetRange) : 4096.0D;
        if (hasReducedAspect(target)) {
            double aspect = aspectDegrees(dx, dz, targetYaw);
            // Halve final distances through broadside, then blend back to the original rear range.
            if (aspect <= 90.0D) {
                double factor = target.radarRcsFrontFactor
                    + (target.radarRcsSideFactor - target.radarRcsFrontFactor) * (aspect / 90.0D);
                range *= 0.5D * rangeScale(factor);
            } else {
                double side = 0.5D * rangeScale(target.radarRcsSideFactor);
                double rear = rangeScale(target.radarRcsRearFactor);
                range *= side + (rear - side) * ((aspect - 90.0D) / 90.0D);
            }
        }
        range *= target.radarDetectionRangeFactor;
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    private static double rangeScale(double factor) {
        return Math.cbrt(Math.max(0.01D, Math.min(1.0D, factor)));
    }

    private static double aspectDegrees(double toRadarX, double toRadarZ, float targetYawDeg) {
        double toRadarLen = Math.sqrt(toRadarX * toRadarX + toRadarZ * toRadarZ);
        if (toRadarLen <= 1.0E-6D) {
            return 90.0D;
        }
        double nx = toRadarX / toRadarLen;
        double nz = toRadarZ / toRadarLen;
        double yawRad = Math.toRadians(targetYawDeg);
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double dot = Math.max(-1.0D, Math.min(1.0D, fx * nx + fz * nz));
        return Math.toDegrees(Math.acos(dot));
    }

    public static float computeAspectRcsFactor(double toRadarX, double toRadarZ, float targetYawDeg,
                                                float front, float side, float rear) {
        front = Math.max(0.01F, Math.min(10.0F, front));
        side = Math.max(0.01F, Math.min(10.0F, side));
        rear = Math.max(0.01F, Math.min(10.0F, rear));
        double aspect = aspectDegrees(toRadarX, toRadarZ, targetYawDeg);
        float rcs;
        if (aspect <= 90.0D) {
            float t = (float)(aspect / 90.0D);
            rcs = front + (side - front) * t;
        } else {
            float t = (float)((aspect - 90.0D) / 90.0D);
            rcs = side + (rear - side) * t;
        }
        return Math.max(0.01F, Math.min(10.0F, rcs));
    }
}
