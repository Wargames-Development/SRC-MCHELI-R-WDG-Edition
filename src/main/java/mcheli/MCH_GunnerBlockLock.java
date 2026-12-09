package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Client camera stabilization against a fixed point on a loaded block. */
final class MCH_GunnerBlockLock {
    private static final int TRACE_RANGE = 800;

    private MCH_EntityAircraft aircraft;
    private EntityPlayer player;
    private Entity mount;
    private MovingObjectPosition point;
    private AimRay lastSteeredAim;
    private boolean awaitingAim = true;
    private float yaw;
    private float pitch;

    void reset() {
        aircraft = null;
        player = null;
        mount = null;
        point = null;
        lastSteeredAim = null;
        awaitingAim = true;
    }

    void resumeManualAim(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer) {
        if (matches(currentAircraft, currentPlayer) && point != null) {
            currentPlayer.rotationYaw = currentPlayer.prevRotationYaw = yaw;
            currentPlayer.rotationPitch = currentPlayer.prevRotationPitch = pitch;
        }
        point = null;
    }

    void update(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer, MCH_ViewEntityDummy view,
                boolean mouseMoving, float partialTicks) {
        if (!matches(currentAircraft, currentPlayer)) {
            reset();
            aircraft = currentAircraft;
            player = currentPlayer;
            mount = currentPlayer.ridingEntity;
        }

        Vec3 eye = view.getPosition(partialTicks).addVector(0, 1.62F - view.yOffset, 0);
        World world = currentPlayer.worldObj;
        if (point == null) {
            AimRay aim = aimToTrace(eye, view.getLook(partialTicks), mouseMoving);
            if (aim != null) point = traceBlock(world, aim.eye, aim.direction);
        }
        if (point == null) return;
        if (!world.blockExists(point.blockX, point.blockY, point.blockZ)
            || world.isAirBlock(point.blockX, point.blockY, point.blockZ)
            || eye.distanceTo(point.hitVec) > TRACE_RANGE) {
            point = null;
            return;
        }
        Vec3 target = point.hitVec;
        double dx = target.xCoord - eye.xCoord;
        double dy = target.yCoord - eye.yCoord;
        double dz = target.zCoord - eye.zCoord;
        yaw = yawTo(dx, dz, view.rotationYaw);
        pitch = pitchTo(dx, dy, dz);
        // The camera position already uses the aircraft's interpolated render position.
        view.rotationYaw = view.prevRotationYaw = yaw;
        view.rotationPitch = view.prevRotationPitch = pitch;
    }

    AimRay aimToTrace(Vec3 eye, Vec3 direction, boolean mouseMoving) {
        if (mouseMoving) {
            // Cache the pose drawn on the last frame with mouse input. The aircraft keeps
            // moving before the next frame can tell us the mouse has stopped.
            lastSteeredAim = new AimRay(eye, direction);
            awaitingAim = true;
            return null;
        }
        if (!awaitingAim) return null;
        awaitingAim = false;
        AimRay aim = lastSteeredAim;
        lastSteeredAim = null;
        return aim != null ? aim : new AimRay(eye, direction);
    }

    static final class AimRay {
        final Vec3 eye;
        final Vec3 direction;

        AimRay(Vec3 eye, Vec3 direction) {
            this.eye = eye;
            this.direction = direction;
        }
    }

    private boolean matches(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer) {
        return aircraft == currentAircraft && player == currentPlayer && mount == currentPlayer.ridingEntity;
    }

    private static MovingObjectPosition traceBlock(World world, Vec3 eye, Vec3 direction) {
        Vec3 end = eye.addVector(direction.xCoord * TRACE_RANGE, direction.yCoord * TRACE_RANGE,
            direction.zCoord * TRACE_RANGE);
        MovingObjectPosition hit = MCH_RayTracer.rayTrace(world, eye, end);
        return hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK ? hit : null;
    }

    static float yawTo(double dx, double dz, float reference) {
        if (Math.hypot(dx, dz) < 1.0E-6D) return reference;
        float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz));
        return reference + MathHelper.wrapAngleTo180_float(bearing - reference);
    }

    static float pitchTo(double dx, double dy, double dz) {
        return (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
    }
}
