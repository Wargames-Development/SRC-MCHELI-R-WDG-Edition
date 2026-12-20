package mcheli.ship;

import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_PacketStatusRequest;
import mcheli.vehicle.MCH_PacketVehiclePlayerControl;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public class MCH_EntityShip extends MCH_EntityAircraft {
    private static final int ENGINE_RUNNING = 16;
    private static final int REVERSE = 17;
    private volatile HelmInput helm;
    private boolean helmActive;
    private boolean neutralHold;
    private float rudder;
    private double enginePower;
    private double speedKnots;

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataWatcher().addObject(17, 0.0F);
    }

    public int getSpeedKnots() {
        return (int) Math.round(speedKnots);
    }

    static final class HelmInput {
        final int pilotId, tick;
        final boolean forward, reverse, left, right, brake;

        HelmInput(int pilotId, int tick, MCH_PacketVehiclePlayerControl input) {
            this.pilotId = pilotId;
            this.tick = tick;
            brake = input.useBrake;
            forward = !brake && input.throttleUp;
            reverse = !brake && input.throttleDown;
            left = input.moveLeft;
            right = input.moveRight;
        }

        boolean active(int currentPilot, int now) {
            return pilotId == currentPilot && now - tick >= 0 && now - tick <= 20;
        }
    }

    public MCH_EntityShip(World world) {
        super(world);
        preventEntitySpawning = true;
        weapons = createWeapon(0);
    }

    @Override
    public String getKindName() {
        return "ships";
    }

    @Override
    public String getEntityType() {
        return "Ship";
    }

    public MCH_ShipInfo getShipInfo() {
        return (MCH_ShipInfo) getAcInfo();
    }

    @Override
    public Item getItem() {
        return getShipInfo() == null ? null : getShipInfo().item;
    }

    @Override
    public void changeType(String type) {
        MCH_ShipInfo info = MCH_ShipInfoManager.get(type);
        if (info == null) {
            if (shouldDiscardForMissingAircraftInfo(type)) setDead();
            return;
        }
        markAircraftInfoResolved();
        setAcInfo(info);
        onAcInfoReloaded();
        newSeats(info.getNumSeatAndRack());
        weapons = createWeapon(1 + getSeatNum());
        initPartRotation(rotationYaw, rotationPitch);
    }

    @Override
    public void onAcInfoReloaded() {
        super.onAcInfoReloaded();
        yOffset = height / 2.0F;
        setPosition(posX, posY, posZ);
    }

    @Override
    public boolean canMountWithNearEmptyMinecart() {
        return false;
    }

    @Override
    public boolean canSwitchFreeLook() {
        return false;
    }

    @Override
    public String getDefaultSoundName() {
        return "";
    }

    @Override
    public float getSoundVolume() {
        return MCH_ShipMotion.engineVolume(getCommonStatus(ENGINE_RUNNING), getCurrentThrottle());
    }

    public boolean isReversing() {
        return getCommonStatus(REVERSE);
    }

    @Override
    public float getSoundPitch() {
        return 0.8F + 0.4F * (float) getCurrentThrottle();
    }

    @Override
    public void onUpdateAngles(float partialTicks) {
        // The helm controls the hull. Mouse movement only changes the view.
    }

    @Override
    public boolean hasBrake() {
        return true;
    }

    public void receiveHelmInput(EntityPlayer pilot, MCH_PacketVehiclePlayerControl input) {
        if (!worldObj.isRemote && input.valid && riddenByEntity == pilot && pilot.ridingEntity == this) {
            // Netty publishes a single immutable sample. Only the server tick applies it.
            helm = new HelmInput(pilot.getEntityId(), ticksExisted, input);
        }
    }

    @Override
    public void updateControl() {
        if (!worldObj.isRemote) {
            HelmInput input = helm;
            Entity pilot = riddenByEntity;
            helmActive = input != null && pilot != null && !pilot.isDead && pilot.ridingEntity == this
                && input.active(pilot.getEntityId(), ticksExisted);
            throttleUp = helmActive && input.forward;
            throttleDown = helmActive && input.reverse;
            moveLeft = helmActive && input.left;
            moveRight = helmActive && input.right;
            setBrake(helmActive && input.brake && !isDestroyed());
        }
        super.updateControl();
    }

    @Override
    public void unmountEntity() {
        helm = null;
        helmActive = false;
        setBrake(false);
        enginePower = 0;
        neutralHold = false;
        super.unmountEntity();
    }

    @Override
    public void onUpdate() {
        if (!worldObj.isRemote && getAcInfo() == null) {
            changeType(getTypeName());
            if (getAcInfo() == null) return;
        }
        super.onUpdate();
    }

    @Override
    public void onUpdateAircraft() {
        if (worldObj.isRemote && !isRequestedSyncStatus) {
            isRequestedSyncStatus = true;
            MCH_PacketStatusRequest.requestStatus(this);
        }
        if (lastRiddenByEntity == null && getRiddenByEntity() != null) initCurrentWeapon(getRiddenByEntity());
        updateWeapons();
        onUpdate_Seats();
        updateCameraViewers();
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        if (worldObj.isRemote) {
            setCurrentThrottle(getThrottle());
            // Tracker yaw is quantized and may arrive separately from position updates.
            float heading = rotationYaw;
            if (aircraftPosRotInc > 0) applyServerPositionAndRotation();
            float delta = MathHelper.wrapAngleTo180_float(getDataWatcher().getWatchableObjectFloat(17) - heading);
            rotationYaw = (heading + (Math.abs(delta) < 0.02F ? delta : delta / 3.0F)) % 360.0F;
            double knots = Math.hypot(posX - prevPosX, posZ - prevPosZ) * 20.0D * 3600.0D / 1852.0D;
            speedKnots += (knots - speedKnots) * 0.25D;
            updateCamera(posX, posY, posZ);
            if (!isDestroyed() && !getAcInfo().particleSplashs.isEmpty()) MCH_MOD.proxy.spawnShipWake(this);
        } else {
            updateHull(getShipInfo());
        }
    }

    // Clear the swept hull before collision resolution can stop the boat. Include pads
    // supporting an already grounded hull, even when it has lost all forward motion.
    void clearLilyPads(AxisAlignedBB hull) {
        int minY = MathHelper.floor_double(hull.minY - 0.125D);
        int maxY = MathHelper.floor_double(hull.maxY);
        for (int x = MathHelper.floor_double(hull.minX); x < hull.maxX; x++) {
            for (int z = MathHelper.floor_double(hull.minZ); z < hull.maxZ; z++) {
                if (!worldObj.blockExists(x, 64, z)) continue;
                for (int y = minY; y <= maxY; y++) {
                    if (worldObj.getBlock(x, y, z) == Blocks.waterlily) clearCollisionBlock(x, y, z);
                }
            }
        }
    }

    private void updateHull(MCH_ShipInfo info) {
        double depth = canFloatWater() ? getWaterDepth() : 0.0D;
        boolean powered = helmActive && !isDestroyed() && MCH_ShipMotion.afloat(depth, onGround)
            && ridingEntity == null && riddenByEntity != null
            && canUseFuel() && getHP() * 100.0D / getMaxHP() >= info.engineShutdownThreshold;
        if (lastRiddenByEntity != riddenByEntity) {
            enginePower = 0;
            neutralHold = false;
        }
        // Require a fresh press to cross neutral so the pilot can stop without selecting reverse.
        if (!powered || (!throttleUp && !throttleDown)) neutralHold = false;
        double previous = enginePower;
        boolean braking = getBrake();
        enginePower = MCH_ShipMotion.throttle(previous, powered && !neutralHold && !braking, throttleUp, throttleDown, info);
        if (powered && !braking && previous != 0 && enginePower == 0) neutralHold = true;
        setCommonStatus(ENGINE_RUNNING, powered);
        setCommonStatus(REVERSE, enginePower < 0);
        setCurrentThrottle(Math.abs(enginePower));
        setThrottle(getCurrentThrottle());
        int steer = moveLeft == moveRight ? 0 : moveRight ? 1 : -1;
        rudder = powered ? MCH_ShipMotion.rudder(rudder, steer) : 0.0F;
        motionY = MCH_ShipMotion.vertical(motionY, depth, isInWater() ? info.gravityInWater : info.gravity);
        if (depth > 0.0D && !onGround) {
            double yaw = Math.toRadians(rotationYaw);
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            double forward = MCH_ShipMotion.forwardSpeed(motionZ * cos - motionX * sin, enginePower, info);
            if (braking) forward = MCH_ShipMotion.brake(forward);
            double sideways = (motionX * cos + motionZ * sin) * 0.72D;
            rotationYaw = (rotationYaw + MCH_ShipMotion.turn(forward, rudder, info)) % 360.0F;
            yaw = Math.toRadians(rotationYaw);
            sin = Math.sin(yaw);
            cos = Math.cos(yaw);
            motionX = sideways * cos - forward * sin;
            motionZ = sideways * sin + forward * cos;
            double speed = Math.sqrt(motionX * motionX + motionZ * motionZ);
            if (speed > info.speed) {
                motionX *= info.speed / speed;
                motionZ *= info.speed / speed;
            }
        } else if (onGround || isInWater()) {
            motionX *= 0.5D;
            motionZ *= 0.5D;
        }
        getDataWatcher().updateObject(17, rotationYaw);
        if (info.breakLilyPads && MCH_Config.Collision_DestroyBlock.prmBool
            && (onGround || motionX != 0.0D || motionZ != 0.0D || motionY < 0.0D)) {
            clearLilyPads(boundingBox.addCoord(motionX, motionY, motionZ));
        }
        moveEntity(motionX, motionY, motionZ);
        onUpdate_updateBlock();
        if (riddenByEntity != null && riddenByEntity.isDead) unmountEntity();
    }
}
