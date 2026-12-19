package mcheli.weapon;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.mob.MCH_EntityGunner;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.List;

public class MCH_EntityTvMissile extends MCH_EntityBaseBullet implements MCH_IEntityLockChecker, MCH_IMissile {

    private static final double MAX_TV_MISSILE_RANGE = 2000.0D;
    private static final double SACLOS_AIM_DISTANCE = MAX_TV_MISSILE_RANGE * 2.0D;

    public boolean isSpawnParticle = true;
    public boolean isTVMissile;
    public boolean targeting = true;
    private static final float MANUAL_YAW_ARC = 65.0F;
    private static final float MANUAL_TURN_PER_TICK = 1.5F;
    private static final int MANUAL_COMMAND_TIMEOUT = 5;
    private float launchYaw;
    private volatile ManualAim manualAim;

    public MCH_EntityTvMissile(World par1World) {
        super(par1World);
    }

    public MCH_EntityTvMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
        super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
        this.launchYaw = yaw;
    }

    public void setMotion(double targetX, double targetY, double targetZ) {
        double d6 = MathHelper.sqrt_double(targetX * targetX + targetY * targetY + targetZ * targetZ);
        super.motionX = targetX * this.acceleration / d6;
        super.motionY = targetY * this.acceleration / d6;
        super.motionZ = targetZ * this.acceleration / d6;
    }

    public void setTVMissile(boolean isTVMissile) {
        this.isTVMissile = isTVMissile;
    }

    public void setTVGuidanceAngles(float yaw, float pitch) {
        if (!super.worldObj.isRemote && this.isTVMissile && this.targeting) {
            this.manualAim = new ManualAim(yaw, pitch, this.ticksExisted);
        }
    }

    public boolean isPlayerControlledTv() {
        return this.isTVMissile && this.shootingEntity instanceof EntityPlayer
            && this.shootingAircraft instanceof MCH_EntityAircraft;
    }

    public static boolean matchesCameraSnapshot(MCH_EntityInfo info, boolean inLatest, int missileId,
                                                String weaponName, long now) {
        return inLatest && info != null && !info.destroyed && info.entityId == missileId
            && MCH_EntityTvMissile.class.getName().equals(info.entityClassName)
            && weaponName != null && weaponName.equals(info.entityName)
            && now - info.lastUpdateTime <= 500L
            && Double.isFinite(info.posX) && Double.isFinite(info.posY) && Double.isFinite(info.posZ)
            && Double.isFinite(info.lastTickPosX) && Double.isFinite(info.lastTickPosY) && Double.isFinite(info.lastTickPosZ)
            && Float.isFinite(info.rotationYaw) && Float.isFinite(info.rotationPitch);
    }

    public static double cameraSnapshotTicks(MCH_EntityInfo info, long now) {
        // Snapshots arrive every two ticks and contain the last tick's displacement.
        return Math.max(0.0D, Math.min(2.0D, (now - info.lastUpdateTime) / 50.0D));
    }

    static float manualYaw(float launch, float current, float requested) {
        float target = launch + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(requested - launch),
            -MANUAL_YAW_ARC, MANUAL_YAW_ARC);
        return current + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(target - current),
            -MANUAL_TURN_PER_TICK, MANUAL_TURN_PER_TICK);
    }

    static float manualPitch(float current, float requested) {
        float target = clampManualPitch(requested);
        return current + MathHelper.clamp_float(target - current, -MANUAL_TURN_PER_TICK, MANUAL_TURN_PER_TICK);
    }

    public static float clampManualPitch(float pitch) {
        return MathHelper.clamp_float(pitch, -5.0F, 80.0F);
    }

    private boolean isLocalMissileView() {
        return isPlayerControlledTv() && this.shootingEntity == MCH_MOD.proxy.getClientPlayer()
            && MCH_MOD.proxy.isFirstPerson()
            && ((MCH_EntityAircraft) this.shootingAircraft).isMissileCameraMode(this.shootingEntity);
    }

    static int manualDuration(int configuredTicks) {
        return configuredTicks > 0 ? Math.max(200, configuredTicks) : configuredTicks;
    }

    private void steerFromMissileView() {
        ManualAim aim = this.manualAim;
        if (aim == null || this.ticksExisted - aim.tick > MANUAL_COMMAND_TIMEOUT
            || (getInfo().tickEndHoming > 0 && this.ticksExisted > manualDuration(getInfo().tickEndHoming))) return;
        double horizontal = Math.hypot(this.motionX, this.motionZ);
        double speed = Math.hypot(horizontal, this.motionY);
        if (!(speed > 1.0E-6D)) return;
        float yaw = manualYaw(this.launchYaw, (float) Math.toDegrees(Math.atan2(-this.motionX, this.motionZ)), aim.yaw);
        float pitch = manualPitch((float) -Math.toDegrees(Math.atan2(this.motionY, horizontal)), aim.pitch);
        Vec3 direction = MCH_Lib._Rot2Vec3(yaw, pitch, 0.0F);
        this.motionX = direction.xCoord * speed;
        this.motionY = direction.yCoord * speed;
        this.motionZ = direction.zCoord * speed;
        this.setRotation(yaw, pitch);
    }

    private static final class ManualAim {
        final float yaw, pitch;
        final int tick;

        ManualAim(float yaw, float pitch, int tick) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.tick = tick;
        }
    }

    public void onUpdate() {
        super.onUpdate();
        this.onUpdateBomblet();
        if (this.worldObj.isRemote && this.isSpawnParticle && this.getInfo() != null && !this.getInfo().disableSmoke
            && this.isWithinTrajectoryParticleEndTick() && !isLocalMissileView()) {
            this.spawnExplosionParticle(this.getInfo().trajectoryParticleName, 3, 5.0F * this.getInfo().smokeSize * 0.5F);
        }

        if (super.shootingEntity != null) {
            double x = super.posX - super.shootingEntity.posX;
            double y = super.posY - super.shootingEntity.posY;
            double z = super.posZ - super.shootingEntity.posZ;
            if (x * x + y * y + z * z > MAX_TV_MISSILE_RANGE * MAX_TV_MISSILE_RANGE) {
                this.setDead();
            }

            // Laser guidance is immediate by default; an explicit RigidityTime still preserves content-pack intent.
            int rigidityTime = this.getInfo().laserGuidance && !this.getInfo().hasRigidityTimeSet
                ? 0
                : this.getInfo().rigidityTime;
            if (!super.worldObj.isRemote && !super.isDead && this.getCountOnUpdate() > rigidityTime) {
                this.onUpdateMotion();
            }
        } else if (!super.worldObj.isRemote) {
            this.setDead();
        }

    }

    public void onUpdateMotion() {
        Entity e = super.shootingEntity;

        if(!targeting) return;

        if (isPlayerControlledTv()) {
            MCH_EntityAircraft ac = MCH_EntityAircraft.getAircraft_RiddenOrControl(e);
            if (e.isEntityAlive() && ac == this.shootingAircraft && !ac.isDestroyed() && ac.getTVMissile() == this) {
                if (e instanceof EntityPlayerMP && worldObj instanceof WorldServer
                    && !((WorldServer) worldObj).getPlayerManager().isPlayerWatchingChunk((EntityPlayerMP) e,
                        MathHelper.floor_double(posX) >> 4, MathHelper.floor_double(posZ) >> 4)) {
                    ac.setTVMissile(null);
                    return;
                }
                steerFromMissileView();
            }
            return;
        }
        boolean treatAsTvGuidance = e instanceof MCH_EntityGunner || this.isTVMissile;
        if (treatAsTvGuidance) {
            if (e != null && !e.isDead) {
                MCH_EntityAircraft ac = MCH_EntityAircraft.getAircraft_RiddenOrControl(e);
                if (ac != null) {
                    if (!isTVMissile || ac.getTVMissile() == this) {
                        this.guidanceToLauncherLineOfSight(e, e.rotationYaw, e.rotationPitch);
                    }
                }

            }
        } else {
            // Command-line fallback:
            // mode=1 with laserGuidance=false keeps manual line command without TV camera follow.
            if (e != null && !e.isDead && this.getInfo() != null && !this.getInfo().laserGuidance) {
                float yaw = e.rotationYaw;
                float pitch = e.rotationPitch;
                double tX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                double tZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                double tY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
                this.setMotion(tX, tY, tZ);
                this.setRotation(yaw, pitch);
                return;
            }
            MCH_EntityAircraft ac = MCH_EntityAircraft.getAircraft_RiddenOrControl(e);
            if (e != null && e.worldObj == super.worldObj) {
                int sourceType = ac != null ? MCH_LaserStateStore.SOURCE_AIRCRAFT : MCH_LaserStateStore.SOURCE_HANDHELD;
                MCH_LaserStateStore.LaserState laser = MCH_LaserStateStore.getServerState(
                    e.getEntityId(), sourceType, super.worldObj.getTotalWorldTime(), super.worldObj);
                if (laser != null && laser.active) {
                    if (!this.isLaserPointJammed(laser.x, laser.y, laser.z)) {
                        onLaserGuide(laser.x, laser.y, laser.z);
                    }
                }
            }
        }

    }

    private void guidanceToLauncherLineOfSight(Entity launcher, float yaw, float pitch) {
        double sightX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
        double sightZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
        double sightY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
        double originX = launcher.posX;
        double originY = launcher.posY + launcher.getEyeHeight();
        double originZ = launcher.posZ;

        // Aim ahead on the operator's sight line instead of copying the sight direction directly.
        // The base guidance routine then applies the weapon's configured turning and seeker limits.
        this.guidanceToPos(
            originX + sightX * SACLOS_AIM_DISTANCE,
            originY + sightY * SACLOS_AIM_DISTANCE,
            originZ + sightZ * SACLOS_AIM_DISTANCE
        );
    }

    private boolean isLaserPointJammed(double x, double y, double z) {
        double r = 5.0D;
        AxisAlignedBB aabb = AxisAlignedBB.getBoundingBox(x - r, y - r, z - r, x + r, y + r, z + r);
        List list = super.worldObj.getEntitiesWithinAABB(MCH_EntityAircraft.class, aabb);
        for (Object o : list) {
            MCH_EntityAircraft veh = (MCH_EntityAircraft) o;
            if (veh != null && veh.getAcInfo() != null && (veh.getAcInfo().hasPhotoelectricJammer || veh.isUsingFlareType(10))) {
                return true;
            }
        }
        return false;
    }

    public void onLaserGuide(double x, double y, double z) {
        if (this.getInfo() != null && this.getInfo().armCruiseEnable) {
            guidanceToPosWithCruise(x, y, z);
        } else {
            guidanceToPos(x, y, z);
        }
    }


    public void sprinkleBomblet() {
        if (!super.worldObj.isRemote) {
            MCH_EntityRocket e = new MCH_EntityRocket(super.worldObj, super.posX, super.posY, super.posZ, super.motionX, super.motionY, super.motionZ, super.rotationYaw, super.rotationPitch, super.acceleration);
            e.setInfoByName(this.getName());
            e.setParameterFromWeapon(this, super.shootingAircraft, super.shootingEntity);
            float MOTION = this.getInfo().bombletDiff;
            float RANDOM = 1.2F;
            e.motionX += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.motionY += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.motionZ += ((double) super.rand.nextFloat() - 0.5D) * (double) MOTION;
            e.setBomblet();
            super.worldObj.spawnEntityInWorld(e);
        }

    }

    public MCH_BulletModel getDefaultBulletModel() {
        return MCH_DefaultBulletModels.ATMissile;
    }


    @Override
    public boolean canLockEntity(Entity var1) {
        return false;
    }
}
