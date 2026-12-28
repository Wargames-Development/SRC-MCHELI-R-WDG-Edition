package mcheli;

import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_SeatInfo;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.integration.dh.DhLaserTerrainBridge;
import mcheli.integration.wgmap.client.WGMapLaserClientBridge;
import mcheli.plane.MCP_EntityPlane;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Client camera stabilization on terrain or a laser-tracked vehicle. */
final class MCH_GunnerBlockLock {
    private static final long HELI_IDLE_NANOS = 120_000_000L;
    private static final int TRACE_RANGE = 800;
    private static final long DH_RETRY_NANOS = 50_000_000L;
    private static final long DH_WAIT_NANOS = 1_500_000_000L;
    private static final double VEHICLE_FOLLOW_RESPONSE = 20.0D;
    private static final double TERRAIN_YAW_RATE = 360.0D;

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
    private boolean waitingForIdle;
    private long lastMouseInput;
    private boolean followingVehicle;
    private boolean hasAim;
    private long lastAimFrame;
    private float yaw;
    private float pitch;

    void reset() {
        waitingForIdle = false;
        aircraft = null;
        player = null;
        mount = null;
        clearTarget();
        lastSteeredAim = null;
        awaitingAim = true;
        followingVehicle = false;
    }

    void resumeManualAim(MCH_EntityAircraft currentAircraft, EntityPlayer currentPlayer) {
        if (matches(currentAircraft, currentPlayer) && hasAim) {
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
        World world = currentPlayer.worldObj;
        boolean helicopter = currentAircraft instanceof MCH_EntityHeli;
        MCH_AircraftInfo.Weapon gun = currentAircraft.getGunnerAimGunMount(currentPlayer);
        if (gun != null) {
            view.rotationPitch = limitGunPitch(currentAircraft, currentPlayer, gun, view.rotationPitch);
            view.prevRotationPitch = limitGunPitch(currentAircraft, currentPlayer, gun, view.prevRotationPitch);
        }
        if (helicopter) mouseMoving = manualHelicopterLook(mouseMoving, System.nanoTime());
        boolean follow = !mouseMoving && vehicleTarget != null;
        if (follow) {
            if (!followingVehicle) {
                // Start the easing from the stabilized terrain view, if one was already drawn.
                boolean hadAim = hasAim;
                clearTarget();
                hasAim = hadAim;
                lastSteeredAim = null;
                awaitingAim = false;
            }
            point = vehicleTarget;
        } else if (followingVehicle && currentAircraft instanceof MCP_EntityPlane) {
            clearTarget();
            awaitingAim = true;
        }
        if (point == null) {
            // Manual helicopter aim is already sampled per render frame. Trace from the
            // current optic when the mouse stops so aircraft motion can't shift the lock.
            Vec3 direction = helicopter ? MCH_Math.aimDirection(view.rotationYaw, view.rotationPitch)
                : MCH_Math.aimDirection(MCH_Lib.smooth(view.rotationYaw, view.prevRotationYaw, partialTicks),
                    MCH_Lib.smooth(view.rotationPitch, view.prevRotationPitch, partialTicks));
            AimRay aim = helicopter && mouseMoving ? null : aimToTrace(eye, direction, mouseMoving);

            if (aim != null) acquire(world, aim);
            if (pendingAim != null) updateDhAim(world, System.nanoTime());
        }
        followingVehicle = follow;
        if (point == null) {
            if (helicopter) {
                view.prevRotationYaw = view.rotationYaw;
                view.prevRotationPitch = view.rotationPitch;
                yaw = view.rotationYaw;
                pitch = view.rotationPitch;
                hasAim = !mouseMoving;
                lastAimFrame = System.nanoTime();
            }
            return;
        }
        if (!follow && (eye.squareDistanceTo(point) > TRACE_RANGE * TRACE_RANGE || lostLiveBlock(world))) {
            clearTarget();
            return;
        }

        long now = System.nanoTime();
        double dt = Math.min((now - lastAimFrame) * 1.0e-9D, 0.05D);
        lastAimFrame = now;
        float previousYaw = hasAim ? yaw : view.rotationYaw;
        float previousPitch = hasAim ? pitch : view.rotationPitch;
        double dx = point.xCoord - eye.xCoord;
        double dy = point.yCoord - eye.yCoord;
        double dz = point.zCoord - eye.zCoord;
        yaw = follow || hasAim && helicopter
            ? stabilizedYaw(dx, dy, dz, previousYaw, hasAim ? dt : 0.0D, follow)
            : yawTo(dx, dz, previousYaw);
        float targetPitch = pitchTo(dx, dy, dz);
        pitch = follow || (hasAim && helicopter) ? smoothAngle(previousPitch, targetPitch, hasAim ? dt : 0.0D) : targetPitch;
        if (gun != null) pitch = limitGunPitch(currentAircraft, currentPlayer, gun, pitch);
        hasAim = true;
        // The camera position already uses the aircraft's interpolated render position.
        view.rotationYaw = view.prevRotationYaw = yaw;
        view.rotationPitch = view.prevRotationPitch = pitch;
    }

    private static float limitGunPitch(MCH_EntityAircraft aircraft, EntityPlayer player,
                                       MCH_AircraftInfo.Weapon gun, float pitch) {
        MCH_SeatInfo seat = aircraft.getSeatInfo(player);
        return limitPitch(pitch, aircraft.getRotPitch(), gun.minPitch, gun.maxPitch,
            seat == null ? -90.0F : seat.minPitch, seat == null ? 90.0F : seat.maxPitch);
    }

    static float limitPitch(float pitch, float hullPitch, float gunMin, float gunMax, float seatMin, float seatMax) {
        float min = Math.max(seatMin, hullPitch + gunMin);
        float max = Math.min(seatMax, hullPitch + gunMax);
        return min <= max ? MathHelper.clamp_float(pitch, min, max)
            : MathHelper.clamp_float(pitch, seatMin, seatMax);
    }

    void applyRiderAim(EntityPlayer rider) {
        // The normal rider look update carries the stabilized angles to the server.
        if (hasAim && (followingVehicle || aircraft instanceof MCH_EntityHeli) && rider == player && rider.ridingEntity == mount) {
            rider.rotationYaw = rider.prevRotationYaw = yaw;
            rider.rotationPitch = rider.prevRotationPitch = pitch;
        }
    }

    static float stabilizedYaw(double dx, double dy, double dz, float reference, double seconds, boolean movingTarget) {
        // Yaw is ambiguous nearly straight down. Keep the heading through small drifts across that point.
        if (Math.hypot(dx, dz) <= Math.abs(dy) * 0.035D) return reference;
        float desired = yawTo(dx, dz, reference);
        if (movingTarget) return smoothAngle(reference, desired, seconds);
        float step = (float) (TERRAIN_YAW_RATE * seconds);
        return reference + MathHelper.clamp_float(desired - reference, -step, step);
    }

    static float smoothAngle(float current, float target, double seconds) {
        return current + MathHelper.wrapAngleTo180_float(target - current)
            * (float) -Math.expm1(-VEHICLE_FOLLOW_RESPONSE * seconds);
    }

    // Slow mouse movement can leave several render frames between input samples.
    boolean manualHelicopterLook(boolean moved, long now) {
        if (moved) {
            lastMouseInput = now;
            waitingForIdle = true;
            awaitingAim = true;
        } else if (waitingForIdle && now - lastMouseInput >= HELI_IDLE_NANOS) {
            waitingForIdle = false;
        }
        return waitingForIdle;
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
        hasAim = false;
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
