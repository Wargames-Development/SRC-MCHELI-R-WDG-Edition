package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.integration.dh.DhLaserTerrainBridge;
import mcheli.integration.wgmap.client.WGMapLaserClientBridge;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Client camera stabilization on terrain or a laser-tracked vehicle. */
final class MCH_GunnerBlockLock {
    private static final int TRACE_RANGE = 800;
    private static final long DH_RETRY_NANOS = 50_000_000L;
    private static final long DH_WAIT_NANOS = 1_500_000_000L;
    private static final double VEHICLE_FOLLOW_RESPONSE = 20.0D;

    private MCH_EntityAircraft aircraft;
    private EntityPlayer player;
    private Entity mount;
    private Vec3 point;
    private MovingObjectPosition liveBlock;
    private AimRay pendingAim;
    private long pendingSince;
    private long nextDhQuery;
    private AimRay lastSteeredAim;
    private boolean awaitingAim = true;
    private boolean followingVehicle;
    private long lastVehicleFrame;
    private float yaw;
    private float pitch;

    void reset() {
        aircraft = null;
        player = null;
        mount = null;
        clearTarget();
        lastSteeredAim = null;
        awaitingAim = true;
        followingVehicle = false;
    }

    void resumeManualAim(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer) {
        if (matches(currentAircraft, currentPlayer) && (point != null || followingVehicle)) {
            currentPlayer.rotationYaw = currentPlayer.prevRotationYaw = yaw;
            currentPlayer.rotationPitch = currentPlayer.prevRotationPitch = pitch;
        }
        clearTarget();
        followingVehicle = false;
    }

    void update(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer, MCH_ViewEntityDummy view,
                boolean mouseMoving, float partialTicks, Vec3 vehicleTarget) {
        if (!matches(currentAircraft, currentPlayer)) {
            reset();
            aircraft = currentAircraft;
            player = currentPlayer;
            mount = currentPlayer.ridingEntity;
        }

        Vec3 eye = view.getPosition(partialTicks).addVector(0, 1.62F - view.yOffset, 0);
        if (!mouseMoving && vehicleTarget != null) {
            followVehicle(view, eye, vehicleTarget);
            return;
        }
        followingVehicle = false;
        World world = currentPlayer.worldObj;
        if (point == null) {
            AimRay aim = aimToTrace(eye, view.getLook(partialTicks), mouseMoving);
            if (aim != null) acquire(world, aim);
            if (pendingAim != null) updateDhAim(world, System.nanoTime());
        }
        if (point == null) return;
        if (eye.squareDistanceTo(point) > TRACE_RANGE * TRACE_RANGE || lostLiveBlock(world)) {
            clearTarget();
            return;
        }
        double dx = point.xCoord - eye.xCoord;
        double dy = point.yCoord - eye.yCoord;
        double dz = point.zCoord - eye.zCoord;
        yaw = yawTo(dx, dz, view.rotationYaw);
        pitch = pitchTo(dx, dy, dz);
        // The camera position already uses the aircraft's interpolated render position.
        view.rotationYaw = view.prevRotationYaw = yaw;
        view.rotationPitch = view.prevRotationPitch = pitch;
    }

    private void followVehicle(MCH_ViewEntityDummy view, Vec3 eye, Vec3 target) {
        long now = System.nanoTime();
        if (!followingVehicle) {
            clearTarget();
            lastSteeredAim = null;
            awaitingAim = false;
            yaw = view.rotationYaw;
            pitch = view.rotationPitch;
            lastVehicleFrame = now;
            followingVehicle = true;
        }
        double dt = Math.min((now - lastVehicleFrame) * 1.0e-9D, 0.05D);
        lastVehicleFrame = now;
        double dx = target.xCoord - eye.xCoord;
        double dy = target.yCoord - eye.yCoord;
        double dz = target.zCoord - eye.zCoord;
        yaw = smoothAngle(yaw, yawTo(dx, dz, yaw), dt);
        pitch = smoothAngle(pitch, pitchTo(dx, dy, dz), dt);
        view.rotationYaw = view.prevRotationYaw = yaw;
        view.rotationPitch = view.prevRotationPitch = pitch;
    }

    void applyVehicleAim(EntityPlayer rider) {
        // Send the stabilized aim through the normal rider rotation after the render snapshot restores it.
        if (followingVehicle && rider == player && rider.ridingEntity == mount) {
            rider.rotationYaw = rider.prevRotationYaw = yaw;
            rider.rotationPitch = rider.prevRotationPitch = pitch;
        }
    }

    static float smoothAngle(float current, float target, double seconds) {
        return current + MathHelper.wrapAngleTo180_float(target - current)
            * (float) -Math.expm1(-VEHICLE_FOLLOW_RESPONSE * seconds);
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

        Vec3 end() {
            return eye.addVector(direction.xCoord * TRACE_RANGE, direction.yCoord * TRACE_RANGE,
                direction.zCoord * TRACE_RANGE);
        }
    }

    private boolean matches(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer) {
        return aircraft == currentAircraft && player == currentPlayer && mount == currentPlayer.ridingEntity;
    }

    private void clearTarget() {
        point = null;
        liveBlock = null;
        pendingAim = null;
    }

    private boolean lostLiveBlock(World world) {
        if (liveBlock == null) return false;
        int x = liveBlock.blockX;
        int z = liveBlock.blockZ;
        if (!WGMapLaserClientBridge.nativeChunkPresent(world.getChunkProvider(), x >> 4, z >> 4)) {
            return !DhLaserTerrainBridge.isPresent();
        }
        return world.isAirBlock(x, liveBlock.blockY, z);
    }

    private void acquire(World world, AimRay aim) {
        MovingObjectPosition hit = MCH_RayTracer.rayTrace(world, aim.eye, aim.end());
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && hit.hitVec != null) {
            liveBlock = hit;
            point = hit.hitVec;
        } else if (DhLaserTerrainBridge.isPresent()) {
            pendingAim = aim;
            pendingSince = nextDhQuery = System.nanoTime();
        }
    }

    private void updateDhAim(World world, long now) {
        if (now - pendingSince >= DH_WAIT_NANOS) {
            pendingAim = null;
            return;
        }
        if (now - nextDhQuery < 0L) return;
        nextDhQuery = now + DH_RETRY_NANOS;

        // Retry the same ray while DH reads its cache. A confirmed DH position can
        // stay locked even when its chunk is outside the live server view distance.
        WGMapLaserClientBridge.Trace trace =
            WGMapLaserClientBridge.traceDetailed(world, pendingAim.eye, pendingAim.end(), null);
        if (trace.dhPending) return;
        pendingAim = null;
        if (trace.known && trace.hit != null) point = trace.hit.hitVec;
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
