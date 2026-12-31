package mcheli.weapon;

import net.minecraft.util.Vec3;

/** One launch origin and monotonic flight progress, even when the radar contact moves. */
final class MCH_BallisticArc {
    private final double launchPosX, launchPosY, launchPosZ, ballisticLaunchSlope;
    private double ballisticProgress;
    private final Vec3 aim = Vec3.createVectorHelper(0, 0, 0);

    MCH_BallisticArc(double x, double y, double z, double slope) {
        launchPosX = x;
        launchPosY = y;
        launchPosZ = z;
        ballisticLaunchSlope = slope;
    }

    // The returned vector is scratch space owned by this projectile.
    Vec3 aimPoint(MCH_EntityBaseBullet missile, double targetX, double targetY, double targetZ) {
        MCH_WeaponInfo info = missile.getInfo();
        double posX = missile.posX, posY = missile.posY, posZ = missile.posZ;
        double totalX = targetX - launchPosX;
        double totalY = targetY - launchPosY;
        double totalZ = targetZ - launchPosZ;
        double totalDistSq = totalX * totalX + totalY * totalY + totalZ * totalZ;
        if (totalDistSq < 1.0E-6D) {
            return setAim(targetX, targetY, targetZ);
        }
        double horizontalTotal = Math.sqrt(totalX * totalX + totalZ * totalZ);
        if (horizontalTotal < info.ballisticMinDistance) {
            return setAim(targetX, targetY, targetZ);
        }
        double horizontalTotalSq = totalX * totalX + totalZ * totalZ;
        if (horizontalTotalSq < 1.0E-6D) {
            return setAim(targetX, targetY, targetZ);
        }
        // Use ground-track progress and keep it monotonic, so launch attitude does not shift final aim point.
        double relX = posX - launchPosX;
        double relZ = posZ - launchPosZ;
        double uRaw = (relX * totalX + relZ * totalZ) / horizontalTotalSq;
        double u = clamp(uRaw, 0.0D, 1.0D);
        if (u < ballisticProgress) {
            u = ballisticProgress;
        } else {
            ballisticProgress = u;
        }
        double toTargetXNow = targetX - posX;
        double toTargetYNow = targetY - posY;
        double toTargetZNow = targetZ - posZ;
        double distanceToTarget = Math.sqrt(toTargetXNow * toTargetXNow + toTargetYNow * toTargetYNow + toTargetZNow * toTargetZNow);
        double horizontalToTarget = Math.sqrt(toTargetXNow * toTargetXNow + toTargetZNow * toTargetZNow);
        double arcHeight = Math.max(info.ballisticArcMinHeight, horizontalTotal * info.ballisticArcFactor);
        arcHeight = Math.min(arcHeight, info.ballisticArcMaxHeight);
        double launchHeightFactor = clamp(0.5D + 0.5D * Math.max(0.0D, ballisticLaunchSlope), 0.5D, 1.5D);
        arcHeight = clamp(arcHeight * launchHeightFactor, info.ballisticArcMinHeight, info.ballisticArcMaxHeight);
        // Follow a point ahead on the arc. Aiming at the final X/Z from launch makes the
        // missile level out immediately because the arc is zero at the launch point.
        double lookahead = clamp(horizontalTotal * 0.04D, 24.0D, 80.0D);
        double aimProgress = clamp(u + lookahead / horizontalTotal, 0.0D, 1.0D);
        // Match the initial arc tangent to the launch pitch, then fade that influence
        // over the climb so the missile crests smoothly instead of snapping level.
        double launchDecay = clamp(horizontalTotal * 0.08D, 40.0D, 120.0D) / horizontalTotal;
        double launchCorrection = (ballisticLaunchSlope * horizontalTotal - totalY - 4.0D * arcHeight)
            * aimProgress * Math.exp(-aimProgress / launchDecay);
        double aimX = launchPosX + totalX * aimProgress;
        double aimY = launchPosY + totalY * aimProgress
            + 4.0D * aimProgress * (1.0D - aimProgress) * arcHeight + launchCorrection;
        double aimZ = launchPosZ + totalZ * aimProgress;
        boolean weaveEnabled = info.ballisticLateralSine
            && info.ballisticLateralAmplitude > 0.0D
            && info.ballisticLateralWaves > 0.0D
            && info.ballisticLateralEndRatio > info.ballisticLateralStartRatio;
        boolean terminalGuidance = distanceToTarget <= info.ballisticTerminalNoWeaveDist
            || horizontalToTarget <= info.ballisticTerminalCylinderRadius;
        // Keep following the descending arc until close to the target. Switching
        // to a straight descent at the crest can intersect terrain well short.
        if (terminalGuidance) {
            aimX = targetX;
            aimY = targetY;
            aimZ = targetZ;
        }

        if (weaveEnabled) {
            if (!terminalGuidance && u >= info.ballisticLateralStartRatio && u <= info.ballisticLateralEndRatio && horizontalTotal > 1.0E-6D) {
                double t = clamp((u - info.ballisticLateralStartRatio) / (info.ballisticLateralEndRatio - info.ballisticLateralStartRatio), 0.0D, 1.0D);
                double envelope = Math.sin(Math.PI * t);
                double nx = -totalZ / horizontalTotal;
                double nz = totalX / horizontalTotal;
                double phase = Math.toRadians(info.ballisticLateralPhaseDeg);
                double wave = Math.sin(2.0D * Math.PI * info.ballisticLateralWaves * u + phase);
                double offset = info.ballisticLateralAmplitude * wave * envelope;
                aimX += nx * offset;
                aimZ += nz * offset;
            }
        }
        return setAim(aimX, aimY, aimZ);
    }

    private Vec3 setAim(double x, double y, double z) {
        aim.xCoord = x;
        aim.yCoord = y;
        aim.zCoord = z;
        return aim;
    }

    static double launchSlope(MCH_EntityBaseBullet missile) {
        double horizontalSpeed = Math.sqrt(missile.motionX * missile.motionX + missile.motionZ * missile.motionZ);
        return clamp(missile.motionY / Math.max(horizontalSpeed, 0.1D), -4.0D, 4.0D);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
