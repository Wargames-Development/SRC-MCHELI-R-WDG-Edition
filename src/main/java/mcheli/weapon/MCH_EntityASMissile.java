package mcheli.weapon;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_EntityASMissile extends MCH_EntityBaseBullet implements MCH_IEntityLockChecker, MCH_IMissile {

    public double targetPosX;
    public double targetPosY;
    public double targetPosZ;
    public double originTargetPosX;
    public double originTargetPosY;
    public double originTargetPosZ;
    public boolean targeting;
    public boolean cruiseMode;
    public boolean gpsGuidanceReleased;
    public double launchPosX;
    public double launchPosY;
    public double launchPosZ;
    public boolean launchPosInitialized;
    private MCH_BallisticArc ballisticArc;
    private double ballisticLaunchSlope;
    private boolean ballisticApexTerminalFlight;

    public MCH_EntityASMissile(World par1World) {
        super(par1World);
        this.targetPosX = 0.0D;
        this.targetPosY = 0.0D;
        this.targetPosZ = 0.0D;
        this.gpsGuidanceReleased = false;
        this.launchPosInitialized = false;
    }

    public MCH_EntityASMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
        super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
        this.launchPosX = posX;
        this.launchPosY = posY;
        this.launchPosZ = posZ;
        this.launchPosInitialized = true;
        this.ballisticLaunchSlope = MCH_BallisticArc.launchSlope(this);
    }

    public float getGravity() {
        return this.getBomblet() == 1 ? -0.03F : super.getGravity();
    }

    public float getGravityInWater() {
        return this.getBomblet() == 1 ? -0.03F : super.getGravityInWater();
    }

    public void onUpdate() {
        super.onUpdate();
        if (isDead) return;
        if (!this.launchPosInitialized) {
            this.launchPosX = this.posX;
            this.launchPosY = this.posY;
            this.launchPosZ = this.posZ;
            this.launchPosInitialized = true;
            this.ballisticLaunchSlope = MCH_BallisticArc.launchSlope(this);
        }
        this.onUpdateBomblet();
        spawnMissileTrail(0, 2.5F);

        if (super.shootingEntity != null) {
            double x = super.posX - super.shootingEntity.posX;
            double y = super.posY - super.shootingEntity.posY;
            double z = super.posZ - super.shootingEntity.posZ;
            if (x * x + y * y + z * z > 2000 * 2000.0D) {
                this.setDead();
            }

            if (!super.worldObj.isRemote && !super.isDead && targeting && this.getCountOnUpdate() > this.getInfo().rigidityTime) {
                if (getInfo().isGPSMissile && getInfo().ballisticMissile
                    && getInfo().ballisticApexGpsGuidance && !getInfo().lockEntity) {
                    guideApexGpsMissile();
                    return;
                }
                boolean gpsLaser = getInfo().usesGpsLaserGuidance();
                if (gpsLaser && guideToAircraftLaser()) return;
                // With a dual-mode store, LockEntity applies to the pod, never to an autonomous search.
                boolean seekEntity = getInfo().lockEntity && !gpsLaser;
                if (!gpsGuidanceReleased && getInfo().isGPSMissile && !seekEntity) {
                    double dx = originTargetPosX - this.posX;
                    double dy = originTargetPosY - this.posY;
                    double dz = originTargetPosZ - this.posZ;
                    if (dx * dx + dy * dy + dz * dz <= 25.0D) {
                        gpsGuidanceReleased = true;
                        targeting = false;
                    }
                }
                if (gpsGuidanceReleased) {
                    return;
                }
                if (seekEntity) {
                    int range = getInfo().maxLockOnRange;
                    for (Object obj : super.worldObj.getEntitiesWithinAABBExcludingEntity(this, super.boundingBox.expand(100, 100, 100))) {
                        if (!(obj instanceof Entity)) {
                            continue;
                        }
                        Entity entity = (Entity)obj;
                        if(entity instanceof MCH_EntityAircraft && !W_Entity.isEqual(entity, shootingAircraft)){
                            double d0 = entity.posX - originTargetPosX;
                            double d1 = entity.posY - originTargetPosY;
                            double d2 = entity.posZ - originTargetPosZ;
                            if (d0 * d0 + d1 * d1 + d2 * d2 <= range * range) {
                                targetPosX = entity.posX;
                                targetPosY = entity.posY;
                                targetPosZ = entity.posZ;
                            }
                        }
                    }
                    Vec3 aim = computeBallisticAimPoint(targetPosX, targetPosY, targetPosZ);
                    if (this.cruiseMode) {
                        guidanceToPosWithCruise(aim.xCoord, aim.yCoord, aim.zCoord);
                    } else {
                        guidanceToPos(aim.xCoord, aim.yCoord, aim.zCoord);
                    }
                } else {
                    Vec3 aim = computeBallisticAimPoint(originTargetPosX, originTargetPosY, originTargetPosZ);
                    if (this.cruiseMode) {
                        guidanceToPosWithCruise(aim.xCoord, aim.yCoord, aim.zCoord);
                    } else {
                        guidanceToPos(aim.xCoord, aim.yCoord, aim.zCoord);
                    }
                }
            }
        } else if (!super.worldObj.isRemote) {
            this.setDead();
        }

    }

    public void sprinkleBomblet() {
        if (!super.worldObj.isRemote) {
            MCH_EntityASMissile e = new MCH_EntityASMissile(super.worldObj, super.posX, super.posY, super.posZ, super.motionX, super.motionY, super.motionZ, (float) super.rand.nextInt(360), 0.0F, super.acceleration);
            e.setParameterFromWeapon(this, super.shootingAircraft, super.shootingEntity);
            e.setInfoByName(this.getName());
            float MOTION = 0.5F;
            float RANDOM = this.getInfo().bombletDiff;
            e.motionX = super.motionX * 0.5D + (double) ((super.rand.nextFloat() - 0.5F) * RANDOM);
            e.motionY = super.motionY * 0.5D / 2.0D + (double) ((super.rand.nextFloat() - 0.5F) * RANDOM / 2.0F);
            e.motionZ = super.motionZ * 0.5D + (double) ((super.rand.nextFloat() - 0.5F) * RANDOM);
            e.setBomblet();
            e.spawnProjectile();
        }

    }

    public MCH_BulletModel getDefaultBulletModel() {
        return MCH_DefaultBulletModels.ASMissile;
    }

    @Override
    public boolean canLockEntity(Entity var1) {
        return false;
    }

    private boolean guideToAircraftLaser() {
        MCH_LaserStateStore.LaserState spot = MCH_LaserTargeting.terminalSpot(
            getInfo(), getCountOnUpdate(), shootingEntity.getEntityId(), worldObj.getTotalWorldTime(), worldObj);
        if (spot == null || shootingAircraft == null || shootingAircraft.isDead || shootingEntity.isDead
                || shootingEntity.worldObj != worldObj
                || MCH_EntityAircraft.getAircraft_RiddenOrControl(shootingEntity) != shootingAircraft
                || MCH_LaserTargeting.isLaserPointJammed(worldObj, spot.x, spot.y, spot.z)) {
            return false;
        }
        // Leave the original coordinates intact for loss of illumination.
        guidanceToPos(spot.x, spot.y, spot.z);
        return true;
    }

    private void guideApexGpsMissile() {
        if (!MCH_GPSPosition.isFinite(originTargetPosY)
            || !MCH_GPSPosition.isSafeApexTarget(launchPosX, launchPosZ,
                originTargetPosX, originTargetPosZ)) {
            // Never let a malformed/stale target turn an armed rocket back into its launcher.
            this.setDead();
            return;
        }
        if (!ballisticApexTerminalFlight) {
            // Shape only the ascent. The weapon's actual Gravity remains zero, so
            // the straight GPS leg cannot fall short due to continuing gravity.
            this.motionY = Math.max(0.0D, this.motionY - getInfo().ballisticApexPitchDownPerTick);
            double targetX = originTargetPosX - launchPosX;
            double targetZ = originTargetPosZ - launchPosZ;
            double targetHorizontalSq = targetX * targetX + targetZ * targetZ;
            double traveledTowardTarget = (posX - launchPosX) * targetX + (posZ - launchPosZ) * targetZ;
            // Very close targets must not be overflown while waiting for the natural apex.
            if (this.motionY > 0.0D && traveledTowardTarget < targetHorizontalSq * 0.8D) {
                return;
            }
            ballisticApexTerminalFlight = true;
        }

        double dx = originTargetPosX - posX;
        double dy = originTargetPosY - posY;
        double dz = originTargetPosZ - posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 1.0E-6D) {
            // The waypoint may be in air. Finish at its exact position instead of
            // releasing guidance and letting the rocket coast to a distant block.
            this.onImpact(new MovingObjectPosition((int)Math.floor(originTargetPosX),
                (int)Math.floor(originTargetPosY), (int)Math.floor(originTargetPosZ), 1,
                Vec3.createVectorHelper(originTargetPosX, originTargetPosY, originTargetPosZ)), 1.0F);
            return;
        }

        double speed = Math.max(0.1D, this.acceleration);
        double step = Math.min(speed * this.accelerationFactor, distance);
        this.motionX = dx * step / distance / this.accelerationFactor;
        this.motionY = dy * step / distance / this.accelerationFactor;
        this.motionZ = dz * step / distance / this.accelerationFactor;
        double yaw = Math.atan2(this.motionZ, this.motionX);
        this.rotationYaw = (float) (yaw * 180.0D / Math.PI) - 90.0F;
        this.rotationPitch = -((float) (Math.atan2(this.motionY,
            Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ)) * 180.0D / Math.PI));

        // Keep guidance active through the final segment; the next tick handles
        // terrain collision first, then detonates at a clear waypoint.
    }

    private Vec3 computeBallisticAimPoint(double targetX, double targetY, double targetZ) {
        MCH_WeaponInfo info = getInfo();
        if (info == null || !info.isGPSMissile || !info.ballisticMissile || !launchPosInitialized) {
            return Vec3.createVectorHelper(targetX, targetY, targetZ);
        }
        if (ballisticArc == null) {
            ballisticArc = new MCH_BallisticArc(launchPosX, launchPosY, launchPosZ, ballisticLaunchSlope);
        }
        return ballisticArc.aimPoint(this, targetX, targetY, targetZ);
    }
}
