package mcheli.tank;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.wgc.Integrations;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_Math;
import mcheli.aircraft.*;
import mcheli.chain.MCH_EntityChain;
import mcheli.hud.VehicleHudProfile;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.throwable.MCH_EntityThrowable;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityCloudFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class MCH_EntityTank extends MCH_EntityAircraft {

    public final MCH_WheelManager WheelMng;
    private final int maxGear = 5;  // Number of gears
    public float soundVolume;
    public float soundVolumeTarget;
    public float rotationRotor;
    public float prevRotationRotor;
    public float addkeyRotValue;
    public float partialTicks;
    private MCH_TankInfo tankInfo = null;
    private float storedTurretYawOffset = 0.0F;
    private float wheeledSteering;
    private int wheeledPositionAge = -1;
    private boolean wasTransportedAsCargo;
    private Entity groundControlPilot;
    private int groundControlTick;
    private final AtomicReference<GroundInput> pendingGroundInput = new AtomicReference<GroundInput>();

    private static final class GroundInput {
        final Entity pilot;
        final int flags;
        final int tick;

        GroundInput(Entity pilot, MCH_TankPacketPlayerControl intent, int tick) {
            this.pilot = pilot;
            this.tick = tick;
            this.flags = (intent.throttleUp ? 1 : 0) | (intent.throttleDown ? 2 : 0)
                    | (intent.moveLeft ? 4 : 0) | (intent.moveRight ? 8 : 0) | (intent.useBrake ? 16 : 0);
        }
    }
    private int currentGear = 1;  // Starting gear
    private double[] gearSpeedLimits = {5.0D, 10.0D, 20.0D, 30.0D, 40.0D};  // Speed limits for each gear
    private double[] gearAccelerationMultipliers = {1.0D, 0.8D, 0.6D, 0.4D, 0.2D};  // Acceleration dampening for higher gears
    private static final double TANK_CAMERA_SAFETY_OFFSET = 0.18D;
    private static final double TANK_CAMERA_PUSH_OUT_MAX = 0.65D;
    private static final double TANK_CAMERA_SMOOTHING = 0.28D;
    private boolean tankCameraSafeInitialized = false;
    private double tankCameraSafeX = 0.0D;
    private double tankCameraSafeY = 0.0D;
    private double tankCameraSafeZ = 0.0D;


    public MCH_EntityTank(World world) {
        super(world);
        super.currentSpeed = 0.07D;
        super.preventEntitySpawning = true;
        this.setSize(2.0F, 0.7F);
        super.yOffset = super.height / 2.0F;
        super.motionX = 0.0D;
        super.motionY = 0.0D;
        super.motionZ = 0.0D;
        super.weapons = this.createWeapon(0);
        this.soundVolume = 0.0F;
        super.stepHeight = 0.6F;
        this.rotationRotor = 0.0F;
        this.prevRotationRotor = 0.0F;
        this.WheelMng = new MCH_WheelManager(this);
    }

    public String getKindName() {
        return "tanks";
    }

    public String getEntityType() {
        return "Vehicle";
    }

    public MCH_TankInfo getTankInfo() {
        return this.tankInfo;
    }

    public boolean isWheeledHandling() {
        return this.tankInfo != null && this.tankInfo.isWheeledHandling();
    }

    public void receiveGroundControl(Entity pilot, MCH_TankPacketPlayerControl intent) {
        if (!this.worldObj.isRemote && intent.valid && this.isPilot(pilot)) {
            // Forge 1.7.10 delivers this on Netty: publish intent, apply it on the simulation tick.
            this.pendingGroundInput.set(new GroundInput(pilot, intent, this.ticksExisted));
        }
    }

    public void changeType(String type) {
        if (!type.isEmpty()) {
            this.tankInfo = MCH_TankInfoManager.get(type);
        }

        if (this.tankInfo == null) {
            if (this.shouldDiscardForMissingAircraftInfo(type)) {
                MCH_Lib.Log(this, "##### MCH_EntityTank changeTankType() Tank info null %d, %s, %s", new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), type, this.getEntityName()});
                this.setDead();
            }
        } else {
            this.markAircraftInfoResolved();
            this.setAcInfo(this.tankInfo);
            this.newSeats(this.getAcInfo().getNumSeatAndRack());
            this.switchFreeLookModeClient(this.getAcInfo().defaultFreelook);
            super.weapons = this.createWeapon(1 + this.getSeatNum());
            this.initPartRotation(this.getRotYaw(), this.getRotPitch());
            this.WheelMng.createWheels(super.worldObj, this.getAcInfo().wheels, Vec3.createVectorHelper(0.0D, -0.35D, (double) this.getTankInfo().weightedCenterZ));
        }

    }

    public Item getItem() {
        return this.getTankInfo() != null ? this.getTankInfo().item : null;
    }

    public boolean canMountWithNearEmptyMinecart() {
        MCH_Config var10000 = MCH_MOD.config;
        return MCH_Config.MountMinecartTank.prmBool;
    }

    protected void entityInit() {
        super.entityInit();
        // Tank-only slots; base aircraft uses 19-29 and 31. Full precision avoids vanilla yaw quantization.
        this.getDataWatcher().addObject(17, 0.0F);
        this.getDataWatcher().addObject(18, 0.0F);
    }

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int ticks) {
        super.setPositionAndRotation2(x, y, z, yaw, pitch, ticks);
        this.wheeledPositionAge = 0;
    }

    private void updateWheeledClientPosition() {
        this.setPosition(
                MCH_WheeledControlMath.clientPosition(this.posX, this.aircraftX, this.motionX, this.wheeledPositionAge),
                MCH_WheeledControlMath.clientPosition(this.posY, this.aircraftY, this.motionY, this.wheeledPositionAge),
                MCH_WheeledControlMath.clientPosition(this.posZ, this.aircraftZ, this.motionZ, this.wheeledPositionAge));
        if (this.wheeledPositionAge >= 0 && this.wheeledPositionAge < 3) {
            ++this.wheeledPositionAge;
        }
    }

    @Override
    public void applyServerPositionAndRotation() {
        if (!this.isWheeledHandling()) {
            float yaw = this.getDataWatcher().getWatchableObjectFloat(17);
            float heading = this.getRotYaw() + MathHelper.wrapAngleTo180_float(yaw - this.getRotYaw())
                    / (float) Math.max(1, this.aircraftPosRotInc);
            super.applyServerPositionAndRotation();
            this.setRotYaw(heading);
            return;
        }
        double steps = Math.max(1, this.aircraftPosRotInc);
        float yaw = this.getDataWatcher().getWatchableObjectFloat(17);
        this.setRotYaw(this.getRotYaw() + MathHelper.wrapAngleTo180_float(yaw - this.getRotYaw()) / (float) steps);
        this.setRotPitch(this.getRotPitch() + (float) (this.aircraftPitch - this.getRotPitch()) / (float) steps);
        this.setRotRoll(this.getRotRoll() + MathHelper.wrapAngleTo180_float(this.getServerRoll() - this.getRotRoll()) / (float) steps);
        this.updateWheeledClientPosition();
        --this.aircraftPosRotInc;
    }

    @Override
    public void updatePartWheel() {
        if (!this.isWheeledHandling()) {
            super.updatePartWheel();
        } else if (this.worldObj.isRemote) {
            this.prevRotYawWheel = this.rotYawWheel;
            this.rotYawWheel = -this.getDataWatcher().getWatchableObjectFloat(18);
            this.prevRotWheel = this.rotWheel;
            double yaw = Math.toRadians(this.getRotYaw());
            double speed = -Math.sin(yaw) * this.motionX + Math.cos(yaw) * this.motionZ;
            this.rotWheel += (float) (speed * this.getAcInfo().partWheelRot);
            if (this.rotWheel >= 360.0F || this.rotWheel < 0.0F) {
                float wrap = (float) (Math.floor(this.rotWheel / 360.0F) * 360.0D);
                this.rotWheel -= wrap;
                this.prevRotWheel -= wrap;
            }
        }
    }

    public float getGiveDamageRot() {
        return 91.0F;
    }

    protected void writeEntityToNBT(NBTTagCompound par1NBTTagCompound) {
        super.writeEntityToNBT(par1NBTTagCompound);
    }

    protected void readEntityFromNBT(NBTTagCompound par1NBTTagCompound) {
        super.readEntityFromNBT(par1NBTTagCompound);
        if (this.tankInfo == null) {
            this.tankInfo = MCH_TankInfoManager.get(this.getTypeName());
            if (this.tankInfo == null) {
                MCH_Lib.Log(this, "##### MCH_EntityTank readEntityFromNBT() Tank info null %d, %s", W_Entity.getEntityId(this), this.getEntityName());
                this.setDead();
            } else {
                this.setAcInfo(this.tankInfo);
            }
        }

    }

    public void setDead() {
        super.setDead();
    }

    public void onInteractFirst(EntityPlayer player) {
        this.addkeyRotValue = 0.0F;
        player.rotationYawHead = player.prevRotationYawHead = this.getLastRiderYaw();
        player.prevRotationYaw = player.rotationYaw = this.getLastRiderYaw();
        player.rotationPitch = this.getLastRiderPitch();
    }

    public boolean canSwitchGunnerMode() {
        return false;
    }

    public void onUpdateAircraft() {

        //add partial ticks here???


        if (this.tankInfo == null) {
            this.changeType(this.getTypeName());
            super.prevPosX = super.posX;
            super.prevPosY = super.posY;
            super.prevPosZ = super.posZ;
        } else {
            if (!super.isRequestedSyncStatus) {
                super.isRequestedSyncStatus = true;
                if (super.worldObj.isRemote) {
                    MCH_PacketStatusRequest.requestStatus(this);
                }
            }

            if (super.lastRiddenByEntity == null && this.getRiddenByEntity() != null) {
                this.initCurrentWeapon(this.getRiddenByEntity());
            }

            this.updateWeapons();
            this.onUpdate_Seats();
            this.onUpdate_Control(partialTicks);
            boolean transported = this.isTransportedAsCargo();
            if (!transported && !this.worldObj.isRemote && !this.isWheeledHandling()) {
                this.updateTrackedSteering(1.0F);
            }
            this.prevRotationRotor = this.rotationRotor;
            this.rotationRotor = (float) ((double) this.rotationRotor + this.getCurrentThrottle() * (double) this.getAcInfo().rotorSpeed);
            if (this.rotationRotor > 360.0F) {
                this.rotationRotor -= 360.0F;
                this.prevRotationRotor -= 360.0F;
            }

            if (this.rotationRotor < 0.0F) {
                this.rotationRotor += 360.0F;
                this.prevRotationRotor += 360.0F;
            }

            super.prevPosX = super.posX;
            super.prevPosY = super.posY;
            super.prevPosZ = super.posZ;
            if (!transported && this.isDestroyed() && this.getCurrentThrottle() > 0.0D) {
                if (MCH_Lib.getBlockIdY(this, 3, -2) > 0) {
                    this.setCurrentThrottle(this.getCurrentThrottle() * 0.8D);
                }

                if (this.isExploded()) {
                    this.setCurrentThrottle(this.getCurrentThrottle() * 0.98D);
                }
            }

            this.updateCameraViewers();
            if (transported) {
                // The rack or cargo parachute already positions this tank. Running tank
                // physics here sweeps its wheels through terrain as the carrier moves.
                this.wasTransportedAsCargo = true;
                this.onGround = this.isCollided = this.isCollidedHorizontally = this.isCollidedVertically = false;
                if (this.worldObj.isRemote) {
                    this.aircraftPosRotInc = 0;
                    this.wheeledPositionAge = -1;
                    this.setVelocity(0.0D, 0.0D, 0.0D);
                    this.updateClientPresentation(false);
                } else {
                    this.getDataWatcher().updateObject(17, this.getRotYaw());
                }
            } else {
                if (this.worldObj.isRemote) {
                    this.onUpdate_Client();
                } else {
                    this.onUpdate_Server();
                }
            }

            if (!this.worldObj.isRemote && this.getRiddenByEntity() != null && this.getRiddenByEntity().isDead) {
                this.unmountEntity();
                super.riddenByEntity = null;
            }
        }
    }

    private boolean isTransportedAsCargo() {
        Entity mount = this.ridingEntity;
        return mount != null && !mount.isDead && (mount instanceof MCH_EntitySeat
                || mount instanceof MCH_EntityParachute && ((MCH_EntityParachute) mount).getType() == 3);
    }

    @SideOnly(Side.CLIENT)
    public boolean canRenderOnFire() {
        return this.isDestroyed() || super.canRenderOnFire();
    }

    public void updateExtraBoundingBox() {
        if (super.worldObj.isRemote) {
            super.updateExtraBoundingBox();
        } else if (this.getCountOnUpdate() <= 1) {
            super.updateExtraBoundingBox();
            super.updateExtraBoundingBox();
        }
        // 计算炮塔相对车体的偏航角差
        Entity rider = this.getRiddenByEntity();
        float turretYawOffset = storedTurretYawOffset;
        if (rider != null) {
            float aimYaw = hasGroundTurret() ? this.getLastRiderYaw() : rider.rotationYaw;
            turretYawOffset = aimYaw - this.getRotYaw();
            while (turretYawOffset > 180.0F) turretYawOffset -= 360.0F;
            while (turretYawOffset < -180.0F) turretYawOffset += 360.0F;
            storedTurretYawOffset = turretYawOffset;
        }

        // 更新额外的碰撞箱
        for (MCH_BoundingBox ebb : super.extraBoundingBox) {
            if (ebb.boundingBoxType == EnumBoundingBoxType.TURRET) {
                ebb.localRotYaw = turretYawOffset;
//            ebb.localRotPitch = -getRotPitch();
//            ebb.localRotRoll = -getRotRoll();
            } else {
                ebb.localRotYaw = 0.0F;
                ebb.localRotPitch = 0.0F;
                ebb.localRotRoll = 0.0F;
            }

            // 调用包围盒的更新方法
            ebb.updatePosition(super.posX, super.posY, super.posZ,
                this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
        }
    }

    public double calculateXOffset(List list, AxisAlignedBB bb, double parX) {
        for (int i = 0; i < list.size(); ++i) {
            parX = ((AxisAlignedBB) list.get(i)).calculateXOffset(bb, parX);
        }

        bb.offset(parX, 0.0D, 0.0D);
        return parX;
    }

    public double calculateYOffset(List list, AxisAlignedBB bb, double parY) {
        for (int i = 0; i < list.size(); ++i) {
            parY = ((AxisAlignedBB) list.get(i)).calculateYOffset(bb, parY);
        }

        bb.offset(0.0D, parY, 0.0D);
        return parY;
    }

    public double calculateZOffset(List list, AxisAlignedBB bb, double parZ) {
        for (int i = 0; i < list.size(); ++i) {
            parZ = ((AxisAlignedBB) list.get(i)).calculateZOffset(bb, parZ);
        }

        bb.offset(0.0D, 0.0D, parZ);
        return parZ;
    }

    public void moveEntity(double parX, double parY, double parZ) {
        super.worldObj.theProfiler.startSection("move");
        super.ySize *= 0.4F;
        double nowPosX = super.posX;
        double nowPosY = super.posY;
        double nowPosZ = super.posZ;
        double mx = parX;
        double my = parY;
        double mz = parZ;
        AxisAlignedBB backUpAxisalignedBB = super.boundingBox.copy();
        List list = getCollidingBoundingBoxes(this, super.boundingBox.addCoord(parX, parY, parZ));
        parY = this.calculateYOffset(list, super.boundingBox, parY);

        // NEW: 用部位碰撞箱收紧Y位移，并把主AABB补偿到位
//      double limitedY = limitByExtrasY(parY, parX, parZ);
//      if (limitedY != parY) {
//         super.boundingBox.offset(0.0D, limitedY - parY, 0.0D);
//         parY = limitedY;
//      }

        boolean flag1 = super.onGround || my != parY && my < 0.0D;
        MCH_BoundingBox[] prevPX = super.extraBoundingBox;
        int len$ = prevPX.length;

        for (int prevPZ = 0; prevPZ < len$; ++prevPZ) {
            MCH_BoundingBox ebb = prevPX[prevPZ];
            ebb.updatePosition(super.posX, super.posY, super.posZ, this.getRotYaw(), this.getRotPitch(), this.getRotRoll());
        }

        parX = this.calculateXOffset(list, super.boundingBox, parX);

        // NEW: 用部位碰撞箱收紧X位移，并把主AABB补偿到位（Z 仍用期望 mz）
//      double limitedX = limitByExtrasX(parX, parY, parZ);
//      if (limitedX != parX) {
//         super.boundingBox.offset(limitedX - parX, 0.0D, 0.0D);
//         parX = limitedX;
//      }

        parZ = this.calculateZOffset(list, super.boundingBox, parZ);

        // NEW: 用部位碰撞箱收紧Z位移，并把主AABB补偿到位（X 已是最终 parX）
//      double limitedZ = limitByExtrasZ(parZ, parX, parY);
//      if (limitedZ != parZ) {
//         super.boundingBox.offset(0.0D, 0.0D, limitedZ - parZ);
//         parZ = limitedZ;
//      }

        double minX;
        double var38;
        double var39;
        // A shallow ditch can briefly remove ground contact before the hull reaches its far lip.
        boolean fallingStep = this.isWheeledHandling() && my < 0.0D && my >= -super.stepHeight;
        if (super.stepHeight > 0.0F && (flag1 || fallingStep) && super.ySize < 0.05F && (mx != parX || mz != parZ)) {
            var38 = parX;
            var39 = parY;
            minX = parZ;
            parY = super.stepHeight;
            AxisAlignedBB minZ = super.boundingBox.copy();
            super.boundingBox.setBB(backUpAxisalignedBB);
            list = getCollidingBoundingBoxes(this, super.boundingBox.addCoord(mx, parY, mz));
            double lift = this.calculateYOffset(list, super.boundingBox, parY);
            parX = this.calculateXOffset(list, super.boundingBox, mx);
            parZ = this.calculateZOffset(list, super.boundingBox, mz);
            if (this.isWheeledHandling()) {
                // A low ceiling can clip the lift. Settling by the full step height can then sink the hull into the floor.
                parY = lift + this.calculateYOffset(list, super.boundingBox, -lift);
            } else {
                parY = this.calculateYOffset(list, super.boundingBox, -super.stepHeight);
            }

            // 让台阶候选位移也受部位限制（收紧到安全）
//         double sY = limitByExtrasY(parY, parX, parZ);
//         if (sY != parY) { super.boundingBox.offset(0.0D, sY - parY, 0.0D); parY = sY; }
//         double sX = limitByExtrasX(parX, parY, parZ);
//         if (sX != parX) { super.boundingBox.offset(sX - parX, 0.0D, 0.0D); parX = sX; }
//         double sZ = limitByExtrasZ(parZ, parX, parY);
//         if (sZ != parZ) { super.boundingBox.offset(0.0D, 0.0D, sZ - parZ); parZ = sZ; }

            // An airborne step must land on a reachable surface, rather than lift the hull through empty air.
            if ((!flag1 && parY <= 0.0D) || var38 * var38 + minX * minX >= parX * parX + parZ * parZ) {
                parX = var38;
                parY = var39;
                parZ = minX;
                super.boundingBox.setBB(minZ);
            }
        }

        super.worldObj.theProfiler.endSection();
        super.worldObj.theProfiler.startSection("rest");
        minX = super.boundingBox.minX;
        double var40 = super.boundingBox.minZ;
        double maxX = super.boundingBox.maxX;
        double maxZ = super.boundingBox.maxZ;
        super.posX = (minX + maxX) / 2.0D;
        super.posY = super.boundingBox.minY + (double) super.yOffset - (double) super.ySize;
        super.posZ = (var40 + maxZ) / 2.0D;
        super.isCollidedHorizontally = mx != parX || mz != parZ;
        super.isCollidedVertically = my != parY;
        super.onGround = my != parY && my < 0.0D;
        super.isCollided = super.isCollidedHorizontally || super.isCollidedVertically;
        this.updateFallState(parY, super.onGround);
        if (mx != parX) {
            super.motionX = 0.0D;
        }

        if (my != parY) {
            super.motionY = 0.0D;
        }

        if (mz != parZ) {
            super.motionZ = 0.0D;
        }

        try {
            this.doBlockCollisions();
        } catch (Throwable var37) {
            CrashReport crashreport = CrashReport.makeCrashReport(var37, "Checking entity tile collision");
            CrashReportCategory crashreportcategory = crashreport.makeCategory("Entity being checked for collision");
            this.addEntityCrashInfo(crashreportcategory);
        }

        super.worldObj.theProfiler.endSection();
    }


    private void rotationByKey(float partialTicks) {
        float rot = 0.2F;
        if (super.moveLeft && !super.moveRight) {
            this.addkeyRotValue -= rot * partialTicks;
        }

        if (super.moveRight && !super.moveLeft) {
            this.addkeyRotValue += rot * partialTicks;
        }

    }

    public void onUpdateAngles(float partialTicks) {
        if (this.isTransportedAsCargo()) {
            this.updateRecoil(partialTicks);
            return;
        }
        if (this.worldObj.isRemote || this.isWheeledHandling()) {
            // Render frames may follow terrain/recoil, but must not integrate driving a second time.
            this.updateRecoil(partialTicks);
            this.setRotPitch(this.getRotPitch() + (this.WheelMng.targetPitch - this.getRotPitch()) * partialTicks);
            this.setRotRoll(this.getRotRoll() + (this.WheelMng.targetRoll - this.getRotRoll()) * partialTicks);
            return;
        }
        this.updateTrackedSteering(partialTicks);
    }

    private void updateTrackedSteering(float partialTicks) {
        if (!this.isDestroyed() && this.canUseFuel()) {
            if (super.isGunnerMode) {
                this.setRotPitch(this.getRotPitch() * (float) Math.pow(0.95F, partialTicks));
                this.setRotYaw(this.getRotYaw() + this.getAcInfo().autoPilotRot * 0.2F * partialTicks);
                if (MathHelper.abs(this.getRotRoll()) > 20.0F) {
                    this.setRotRoll(this.getRotRoll() * (float) Math.pow(0.95F, partialTicks));
                }
            }

            boolean isFly = MCH_Lib.getBlockIdY(this, 3, -3) == 0;
            if (!isFly || this.getAcInfo().isFloat && this.getWaterDepth() > 0.0D) {
                float rotonground = 1.0F;
                if (!isFly) {
                    rotonground = this.getAcInfo().mobilityYawOnGround;
                    if (!this.getAcInfo().canRotOnGround) {
                        Block pivotTurnThrottle = MCH_Lib.getBlockY(this, 3, -2, false);
                        if (!W_Block.isEqual(pivotTurnThrottle, W_Block.getWater()) && !W_Block.isEqual(pivotTurnThrottle, Blocks.air)) {
                            rotonground = 0.0F;
                        }
                    }
                }

                float pivotTurnThrottle1 = this.getAcInfo().pivotTurnThrottle;
                double dx = super.posX - super.prevPosX;
                double dz = super.posZ - super.prevPosZ;
                double dist = dx * dx + dz * dz;

                if (pivotTurnThrottle1 <= 0.0F || this.getCurrentThrottle() >= (double) pivotTurnThrottle1 || super.throttleBack >= pivotTurnThrottle1 / 10.0F || dist > (double) super.throttleBack * 0.01D) {
                    float sf = (float) Math.sqrt(Math.min(dist, 1.0D));
                    if (pivotTurnThrottle1 <= 0.0F) {
                        sf = 1.0F;
                    }

                    float flag = !super.throttleUp && super.throttleDown && this.getCurrentThrottle() < (double) pivotTurnThrottle1 + 0.05D ? -1.0F : 1.0F;
                    if (super.moveLeft && !super.moveRight) {
                        this.setRotYaw(this.getRotYaw() - 0.6F * rotonground * partialTicks * flag * sf);
                    }

                    if (super.moveRight && !super.moveLeft) {
                        this.setRotYaw(this.getRotYaw() + 0.6F * rotonground * partialTicks * flag * sf);
                    }

                }
            }

            this.addkeyRotValue = (float) ((double) this.addkeyRotValue * (1.0D - (double) (0.1F * partialTicks)));
        }
    }

    private boolean applyGroundControl() {
        Entity pilot = this.getRiddenByEntity();
        boolean active = pilot != null && !pilot.isDead && this.isCanopyClose()
                && !this.isDestroyed() && !this.isGunnerMode;
        GroundInput input = this.pendingGroundInput.getAndSet(null);
        if (input != null && input.pilot == pilot && this.isPilot(input.pilot)
                && this.ticksExisted - input.tick <= 20) {
            this.groundControlPilot = pilot;
            this.groundControlTick = this.ticksExisted;
            this.throttleUp = (input.flags & 1) != 0;
            this.throttleDown = (input.flags & 2) != 0;
            this.moveLeft = (input.flags & 4) != 0;
            this.moveRight = (input.flags & 8) != 0;
            this.setBrake((input.flags & 16) != 0);
        }
        active &= pilot == this.groundControlPilot && this.ticksExisted - this.groundControlTick <= 20;
        if (!active) {
            this.throttleUp = this.throttleDown = this.moveLeft = this.moveRight = false;
            this.setBrake(false);
            this.groundControlPilot = null;
        }
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        if (!this.isWheeledHandling() && this.getBrake() && this.getCurrentThrottle() <= 0.03D
                && dx * dx + dz * dz < 0.01D) {
            this.moveLeft = this.moveRight = false;
        }
        return active;
    }

    protected void onUpdate_Control(float partialTicks) {
        boolean active = this.worldObj.isRemote || this.applyGroundControl();
        boolean hasFuel = this.canUseFuel();
        if (this.isWheeledHandling()) {
            if (!this.worldObj.isRemote) {
                if (!hasFuel || this.getHP() * 100.0D / this.getMaxHP() < this.getAcInfo().engineShutdownThreshold) {
                    this.throttleUp = this.throttleDown = false;
                }
                this.setCurrentThrottle(hasFuel ? MCH_WheeledControlMath.throttle(this.getCurrentThrottle(),
                        active && (this.throttleUp ^ this.throttleDown) && !this.getBrake()) : 0.0D);
                this.throttleBack = 0.0F;
                this.setThrottle(this.getCurrentThrottle());
            } else {
                this.setCurrentThrottle(this.getThrottle());
            }
            return;
        }

        if (!hasFuel) {
            if (super.isGunnerMode) {
                this.switchGunnerMode(false);
            }
            this.setCurrentThrottle(0.0D);
            super.throttleBack = 0.0F;
            if (!super.worldObj.isRemote) {
                this.setThrottle(0.0D);
            }
            return;
        }

        if (getHP() * 100 / getMaxHP() < getAcInfo().engineShutdownThreshold) {
            setCurrentThrottle(0);
            throttleUp = false;
            throttleBack = 0;
            return;
        }

        super.throttleBack = (float) ((double) super.throttleBack * 0.8D);
        if (this.getBrake()) {
            super.throttleBack = (float) ((double) super.throttleBack * 0.5D); //todo: add braking force variable here
            if (this.getCurrentThrottle() > 0.0D) {
                this.addCurrentThrottle(-0.02D * (double) this.getAcInfo().throttleUpDown);
            } else {
                this.setCurrentThrottle(0.0D);
            }
        }

        if (this.getRiddenByEntity() != null && !this.getRiddenByEntity().isDead && this.isCanopyClose() && !this.isDestroyed()) {
            this.onUpdate_ControlSub(partialTicks);
        } else if (this.isTargetDrone() && !this.isDestroyed()) {
            super.throttleUp = true;
            this.onUpdate_ControlSub(partialTicks);
        } else if (this.getCurrentThrottle() > 0.0D) {
            this.addCurrentThrottle(-0.0025D * (double) this.getAcInfo().throttleUpDown);
        } else {
            this.setCurrentThrottle(0.0D);
        }

        if (this.getCurrentThrottle() < 0.0D) {
            this.setCurrentThrottle(0.0D);
        }

        if (super.worldObj.isRemote) {
            if (!W_Lib.isClientPlayer(this.getRiddenByEntity()) || this.getCountOnUpdate() % 200 == 0) {
                double ct = this.getThrottle();
                if (this.getCurrentThrottle() > ct) {
                    this.addCurrentThrottle(-0.005D);
                }

                if (this.getCurrentThrottle() < ct) {
                    this.addCurrentThrottle(0.005D);
                }
            }
        } else {
            this.setThrottle(this.getCurrentThrottle());
        }

    }

    protected void onUpdate_ControlSub(float partialTicks) {

        if (!super.isGunnerMode) {
            float throttleUpDown = this.getAcInfo().throttleUpDown;
            if (super.throttleUp) {
                float f = throttleUpDown;
                if (this.getRidingEntity() != null) {
                    double mx = this.getRidingEntity().motionX;
                    double mz = this.getRidingEntity().motionZ;
                    f = throttleUpDown * MathHelper.sqrt_double(mx * mx + mz * mz) * this.getAcInfo().throttleUpDownOnEntity;
                }

                if (this.getAcInfo().enableBack && super.throttleBack > 0.0F) {
                    super.throttleBack = (float) ((double) super.throttleBack - 0.01D * (double) f);
                } else {
                    super.throttleBack = 0.0F;
                    if (this.getCurrentThrottle() < 1.0D) {
                        this.addCurrentThrottle(0.01D * (double) f);
                        //here as well?
                    } else {
                        this.setCurrentThrottle(1.0D);
                        //implement a new variable here to add throttle control for specific vehicles specifically 1.8D
                    }
                }


            } else if (super.throttleDown) {


                if (this.getCurrentThrottle() > 0.0D) {
                    this.addCurrentThrottle(-0.01D * (double) throttleUpDown);
                } else {
                    this.setCurrentThrottle(0.0D);
                    if (this.getAcInfo().enableBack) {
                        // super.throttleBack = (float)((double)super.throttleBack + 0.0025D * (double)throttleUpDown);
                        super.throttleBack = (float) ((double) super.throttleBack + 0.0025D * (double) throttleUpDown * getAcInfo().throttleDownFactor);
//                  if(super.throttleBack > 0.6F) { //todo: add a new variable here for reversespeed
//                     super.throttleBack = 0.6F;
//                  }
                    }
                }
            } else if (super.cs_tankAutoThrottleDown && this.getCurrentThrottle() > 0.0D) {
                this.addCurrentThrottle(-0.005D * (double) throttleUpDown);
                if (this.getCurrentThrottle() <= 0.0D) {
                    this.setCurrentThrottle(0.0D);
                }
            }
        }

    }

    protected void onUpdate_Particle2() {
        if (super.worldObj.isRemote) {
            if ((double) this.getHP() < (double) this.getMaxHP() * 0.5D) {
                if (this.getTankInfo() != null) {
                    int bbNum = this.getTankInfo().extraBoundingBox.size();

                    if (super.isFirstDamageSmoke || super.prevDamageSmokePos.length != bbNum + 1) {
                        super.prevDamageSmokePos = new Vec3[bbNum + 1];
                    }

                    float yaw = this.getRotYaw();
                    float pitch = this.getRotPitch();
                    float roll = this.getRotRoll();

                    int px;
                    double py;
                    double pz;
                    for (int b = 0; b < bbNum; ++b) {
                        if ((double) this.getHP() >= (double) this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                            px = (int) (((double) this.getHP() / (double) this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                            if (px > 0 && super.rand.nextInt(px) > 0) {
                                continue;
                            }
                        }

                        MCH_BoundingBox var15 = (MCH_BoundingBox) this.getTankInfo().extraBoundingBox.get(b);
                        Vec3 pos = this.getTransformedPosition(var15.offsetX, var15.offsetY, var15.offsetZ);
                        py = pos.xCoord;
                        pz = pos.yCoord;
                        double pos1 = pos.zCoord;
                        this.onUpdate_Particle2SpawnSmoke(b, py, pz, pos1, 1.0F);
                    }

                    boolean var14 = true;
                    if ((double) this.getHP() >= (double) this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                        px = (int) (((double) this.getHP() / (double) this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                        if (px > 0 && super.rand.nextInt(px) > 0) {
                            var14 = false;
                        }
                    }

                    if (var14) {
                        double var16 = super.posX;
                        py = super.posY;
                        pz = super.posZ;
                        if (this.getSeatInfo(0) != null && this.getSeatInfo(0).pos != null) {
                            Vec3 var17 = MCH_Lib.RotVec3(0.0D, this.getSeatInfo(0).pos.yCoord, -2.0D, -yaw, -pitch, -roll);
                            var16 += var17.xCoord;
                            py += var17.yCoord;
                            pz += var17.zCoord;
                        }

                        this.onUpdate_Particle2SpawnSmoke(bbNum, var16, py, pz, bbNum == 0 ? 2.0F : 1.0F);
                    }

                    super.isFirstDamageSmoke = false;
                }
            }


            if (ironCurtainRunningTick > 0) {
                if (this.getTankInfo() != null) {
                    int bbNum = this.getTankInfo().extraBoundingBox.size();
                    double py;
                    double pz;
                    for (int b = 0; b < bbNum; ++b) {
                        MCH_BoundingBox box = (MCH_BoundingBox) this.getTankInfo().extraBoundingBox.get(b);
                        Vec3 pos = this.getTransformedPosition(box.offsetX, box.offsetY, box.offsetZ);
                        py = pos.xCoord;
                        pz = pos.yCoord;
                        double pos1 = pos.zCoord;
                        this.onUpdate_IronCurtainParticle(b, py, pz, pos1, 1.0F);
                    }
                }
            }


        }
    }

    @SideOnly(Side.CLIENT)
    public void onUpdate_IronCurtainParticle(int ri, double x, double y, double z, float size) {
        // 仅在客户端且铁幕激活时生成粒子
        if (worldObj.isRemote && ironCurtainRunningTick > 0) {
            // 颜色波动参数（使用插值后的实际因子）
            float factor = 0.5f + 0.5f * (float) Math.sin(ironCurtainRunningTick * 0.15f);
            final float DARK_RED_R = 0.5f * factor;
            final float DARK_RED_G = 0.1f * factor;
            final float DARK_RED_B = 0.1f * factor;

            // 粒子基础参数
            int particleCount = 2 + rand.nextInt(3); // 每个碰撞箱生成2-4个粒子
            float baseSize = size * (0.8f + rand.nextFloat() * 0.4f); // 尺寸波动

            // 生成环绕粒子群
            for (int i = 0; i < particleCount; i++) {
                EntityCloudFX particle = new EntityCloudFX(worldObj,
                    x + (rand.nextGaussian() * 0.3),
                    y + (rand.nextGaussian() * 0.2),
                    z + (rand.nextGaussian() * 0.3),
                    0, 0, 0) {

                    // 重写渲染逻辑强制应用颜色
                    @Override
                    public void renderParticle(Tessellator tess, float partialTicks,
                                               float rotX, float rotZ, float rotYZ,
                                               float rotXY, float rotXZ) {
                        GL11.glColor4f(DARK_RED_R, DARK_RED_G, DARK_RED_B, this.particleAlpha);
                        super.renderParticle(tess, partialTicks, rotX, rotZ, rotYZ, rotXY, rotXZ);
                    }
                };

                // 粒子动态参数配置
                particle.setRBGColorF(DARK_RED_R, DARK_RED_G, DARK_RED_B);

                // 运动参数（带旋转扩散）
                float motionSpread = 0.015f * (ironCurtainRunningTick % 40 + 1);
                particle.motionX = (rand.nextFloat() - 0.5f) * motionSpread;
                particle.motionY = 0.01f + rand.nextFloat() * 0.02f;
                particle.motionZ = (rand.nextFloat() - 0.5f) * motionSpread;

                // 添加特效
                Minecraft.getMinecraft().effectRenderer.addEffect(particle);
            }

            // 10%概率生成核心高亮粒子
            if (rand.nextFloat() < 0.1f) {
                EntityCloudFX coreParticle = new EntityCloudFX(worldObj, x, y, z, 0, 0, 0) {
                    @Override
                    public void renderParticle(Tessellator tess, float partialTicks,
                                               float rotX, float rotZ, float rotYZ,
                                               float rotXY, float rotXZ) {
                        GL11.glColor4f(DARK_RED_R * 1.2f, DARK_RED_G * 0.8f, DARK_RED_B * 0.8f, this.particleAlpha);
                        super.renderParticle(tess, partialTicks, rotX, rotZ, rotYZ, rotXY, rotXZ);
                    }
                };

                coreParticle.motionY = 0.03f;
                Minecraft.getMinecraft().effectRenderer.addEffect(coreParticle);
            }
        }
    }

    public void onUpdate_Particle2SpawnSmoke(int ri, double x, double y, double z, float size) {
        if (super.isFirstDamageSmoke || super.prevDamageSmokePos[ri] == null) {
            super.prevDamageSmokePos[ri] = Vec3.createVectorHelper(x, y, z);
        }

        Vec3 prev = super.prevDamageSmokePos[ri];
        double var10000 = x - prev.xCoord;
        var10000 = y - prev.yCoord;
        var10000 = z - prev.zCoord;
        byte num = 1;

        for (int i = 0; i < num; ++i) {
            float c = 0.2F + super.rand.nextFloat() * 0.3F;
            MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z);
            prm.motionX = (double) size * (super.rand.nextDouble() - 0.5D) * 0.3D;
            prm.motionY = (double) size * super.rand.nextDouble() * 0.1D;
            prm.motionZ = (double) size * (super.rand.nextDouble() - 0.5D) * 0.3D;
            prm.size = size * ((float) super.rand.nextInt(5) + 5.0F) * 1.0F;
            prm.setColor(0.7F + super.rand.nextFloat() * 0.1F, c, c, c);
            MCH_ParticlesUtil.spawnParticle(prm);
        }

        super.prevDamageSmokePos[ri].xCoord = x;
        super.prevDamageSmokePos[ri].yCoord = y;
        super.prevDamageSmokePos[ri].zCoord = z;
    }

    public void onUpdate_Particle2SpawnSmode(int ri, double x, double y, double z, float size) {
        if (super.isFirstDamageSmoke) {
            super.prevDamageSmokePos[ri] = Vec3.createVectorHelper(x, y, z);
        }

        Vec3 prev = super.prevDamageSmokePos[ri];
        double dx = x - prev.xCoord;
        double dy = y - prev.yCoord;
        double dz = z - prev.zCoord;
        int num = (int) ((double) MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz) / 0.3D) + 1;

        for (int i = 0; i < num; ++i) {
            float c = 0.2F + super.rand.nextFloat() * 0.3F;
            MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z);
            prm.motionX = (double) size * (super.rand.nextDouble() - 0.5D) * 0.3D;
            prm.motionY = (double) size * super.rand.nextDouble() * 0.1D;
            prm.motionZ = (double) size * (super.rand.nextDouble() - 0.5D) * 0.3D;
            prm.size = size * ((float) super.rand.nextInt(5) + 5.0F) * 1.0F;
            prm.setColor(0.7F + super.rand.nextFloat() * 0.1F, c, c, c);
            MCH_ParticlesUtil.spawnParticle(prm);
        }

        super.prevDamageSmokePos[ri].xCoord = x;
        super.prevDamageSmokePos[ri].yCoord = y;
        super.prevDamageSmokePos[ri].zCoord = z;
    }

    public void onUpdate_ParticleLandingGear() {
        this.WheelMng.particleLandingGear();
    }

    private void onUpdate_ParticleSplash() {
        if (this.getAcInfo() != null) {
            if (super.worldObj.isRemote) {
                double mx = super.posX - super.prevPosX;
                double mz = super.posZ - super.prevPosZ;
                double dist = mx * mx + mz * mz;
                if (dist > 1.0D) {
                    dist = 1.0D;
                }

                Iterator i$ = this.getAcInfo().particleSplashs.iterator();

                while (i$.hasNext()) {
                    MCH_AircraftInfo.ParticleSplash p = (MCH_AircraftInfo.ParticleSplash) i$.next();

                    for (int i = 0; i < p.num; ++i) {
                        if (dist > 0.03D + (double) super.rand.nextFloat() * 0.1D) {
                            this.setParticleSplash(p.pos, -mx * (double) p.acceleration, (double) p.motionY, -mz * (double) p.acceleration, p.gravity, (double) p.size * (0.5D + dist * 0.5D), p.age);
                        }
                    }
                }

            }
        }
    }

    private void setParticleSplash(Vec3 pos, double mx, double my, double mz, float gravity, double size, int age) {
        Vec3 v = this.getTransformedPosition(pos);
        v = v.addVector(super.rand.nextDouble() - 0.5D, (super.rand.nextDouble() - 0.5D) * 0.5D, super.rand.nextDouble() - 0.5D);
        int x = (int) (v.xCoord + 0.5D);
        int y = (int) (v.yCoord + 0.0D);
        int z = (int) (v.zCoord + 0.5D);
        if (W_WorldFunc.isBlockWater(super.worldObj, x, y, z)) {
            float c = super.rand.nextFloat() * 0.3F + 0.7F;
            MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", v.xCoord, v.yCoord, v.zCoord);
            prm.motionX = mx + ((double) super.rand.nextFloat() - 0.5D) * 0.7D;
            prm.motionY = my;
            prm.motionZ = mz + ((double) super.rand.nextFloat() - 0.5D) * 0.7D;
            prm.size = (float) size * (super.rand.nextFloat() * 0.2F + 0.8F);
            prm.setColor(0.9F, c, c, c);
            prm.age = age + (int) ((double) super.rand.nextFloat() * 0.5D * (double) age);
            prm.gravity = gravity;
            MCH_ParticlesUtil.spawnParticle(prm);
        }

    }

    public void destroyAircraft(DamageSource source) {
        super.destroyAircraft(source);
        super.rotDestroyedPitch = 0.0F;
        super.rotDestroyedRoll = 0.0F;
        super.rotDestroyedYaw = 0.0F;
    }


    protected void onUpdate_Client() {
//      if(this.getRiddenByEntity() != null && W_Lib.isClientPlayer(this.getRiddenByEntity())) {
//         this.getRiddenByEntity().rotationPitch = this.getRiddenByEntity().prevRotationPitch;
//      }

        if (super.aircraftPosRotInc > 0) {
            this.applyServerPositionAndRotation();
        } else if (this.isWheeledHandling()) {
            this.updateWheeledClientPosition();
        } else {
            this.setPosition(super.posX + super.motionX, super.posY + super.motionY, super.posZ + super.motionZ);
            if (!this.isDestroyed() && (super.onGround || MCH_Lib.getBlockIdY(this, 1, -2) > 0)) {
                super.motionX *= 0.95D;
                super.motionZ *= 0.95D;
                this.applyOnGroundPitch(0.95F);
            }

            if (this.isInWater()) {
                super.motionX *= 0.99D;
                super.motionZ *= 0.99D;
            }
        }

        this.updateWheels();
        this.updateClientPresentation(true);
    }

    private void updateClientPresentation(boolean groundEffects) {
        this.onUpdate_Particle2();
        this.updateSound();
        if (groundEffects && this.worldObj.isRemote) {
            this.onUpdate_ParticleLandingGear();
            this.onUpdate_ParticleSplash();
            this.onUpdate_ParticleSandCloud(true);
        }

        this.updateCamera(super.posX, super.posY, super.posZ);
    }

    public void applyOnGroundPitch(float factor) {
    }

    @Override
    public void updateCamera(double x, double y, double z) {
        super.updateCamera(x, y, z);
        if (!super.worldObj.isRemote || this.camera == null) {
            return;
        }
        EntityPlayer player = (EntityPlayer) MCH_MOD.proxy.getClientPlayer();
        if (player == null || !isTankPilotBodyCameraActive(player)) {
            this.tankCameraSafeInitialized = false;
            return;
        }
        Vec3 desired = Vec3.createVectorHelper(this.camera.posX, this.camera.posY, this.camera.posZ);
        Vec3 safe = applyTankCameraAntiClip(desired);
        double sx = safe.xCoord;
        double sy = safe.yCoord;
        double sz = safe.zCoord;
        if (!this.tankCameraSafeInitialized) {
            this.tankCameraSafeX = sx;
            this.tankCameraSafeY = sy;
            this.tankCameraSafeZ = sz;
            this.tankCameraSafeInitialized = true;
        } else {
            double dx = sx - this.tankCameraSafeX;
            double dy = sy - this.tankCameraSafeY;
            double dz = sz - this.tankCameraSafeZ;
            double err = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double alpha = err > TANK_CAMERA_PUSH_OUT_MAX ? 0.62D : TANK_CAMERA_SMOOTHING;
            this.tankCameraSafeX += dx * alpha;
            this.tankCameraSafeY += dy * alpha;
            this.tankCameraSafeZ += dz * alpha;
        }
        this.camera.setPosition(this.tankCameraSafeX, this.tankCameraSafeY, this.tankCameraSafeZ);
    }

    private boolean isTankPilotBodyCameraActive(EntityPlayer player) {
        if (this.getIsGunnerMode(player)) {
            return false;
        }
        if (player.ridingEntity == this) {
            return true;
        }
        if (player.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat)player.ridingEntity;
            return seat.getParent() == this && (seat.seatID == 0 || this.getSeatIdByEntity(player) == 0);
        }
        return false;
    }

    private Vec3 applyTankCameraAntiClip(Vec3 desired) {
        Vec3 origin = this.WheelMng != null ? this.getTransformedPosition(this.WheelMng.weightedCenter) : Vec3.createVectorHelper(super.posX, super.posY + (double)super.yOffset, super.posZ);
        Vec3 safe = Vec3.createVectorHelper(desired.xCoord, desired.yCoord, desired.zCoord);
        List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
        boxes.add(super.boundingBox);
        for (int i = 0; i < this.extraBoundingBox.length; i++) {
            MCH_BoundingBox bb = this.extraBoundingBox[i];
            if (bb != null && bb.boundingBox != null) {
                boxes.add(bb.boundingBox);
            }
        }
        for (int i = 0; i < boxes.size(); i++) {
            AxisAlignedBB bb = boxes.get(i);
            if (bb == null) {
                continue;
            }
            MovingObjectPosition mop = bb.calculateIntercept(origin, safe);
            if (mop != null && mop.hitVec != null) {
                double vx = safe.xCoord - origin.xCoord;
                double vy = safe.yCoord - origin.yCoord;
                double vz = safe.zCoord - origin.zCoord;
                double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (len > 1.0E-4D) {
                    double nx = vx / len;
                    double ny = vy / len;
                    double nz = vz / len;
                    double hitDist = origin.distanceTo(mop.hitVec);
                    double safeDist = Math.max(0.0D, hitDist - TANK_CAMERA_SAFETY_OFFSET);
                    safe = Vec3.createVectorHelper(origin.xCoord + nx * safeDist, origin.yCoord + ny * safeDist, origin.zCoord + nz * safeDist);
                }
            }
            if (bb.isVecInside(safe)) {
                safe = pushOutFromAabb(safe, bb, TANK_CAMERA_SAFETY_OFFSET, TANK_CAMERA_PUSH_OUT_MAX);
            }
        }
        return safe;
    }

    private Vec3 pushOutFromAabb(Vec3 p, AxisAlignedBB bb, double safety, double maxPush) {
        double distMinX = p.xCoord - bb.minX;
        double distMaxX = bb.maxX - p.xCoord;
        double distMinY = p.yCoord - bb.minY;
        double distMaxY = bb.maxY - p.yCoord;
        double distMinZ = p.zCoord - bb.minZ;
        double distMaxZ = bb.maxZ - p.zCoord;
        double minDist = distMinX;
        int axis = 0;
        int dir = -1;
        if (distMaxX < minDist) {
            minDist = distMaxX;
            axis = 0;
            dir = 1;
        }
        if (distMinY < minDist) {
            minDist = distMinY;
            axis = 1;
            dir = -1;
        }
        if (distMaxY < minDist) {
            minDist = distMaxY;
            axis = 1;
            dir = 1;
        }
        if (distMinZ < minDist) {
            minDist = distMinZ;
            axis = 2;
            dir = -1;
        }
        if (distMaxZ < minDist) {
            minDist = distMaxZ;
            axis = 2;
            dir = 1;
        }
        double push = Math.min(maxPush, Math.max(safety, safety + (0.001D - minDist)));
        double x = p.xCoord;
        double y = p.yCoord;
        double z = p.zCoord;
        if (axis == 0) {
            x += push * (double)dir;
        } else if (axis == 1) {
            y += push * (double)dir;
        } else {
            z += push * (double)dir;
        }
        return Vec3.createVectorHelper(x, y, z);
    }

    private void onUpdate_Server() {

        //todo gear shifts here
        Entity rdnEnt = this.getRiddenByEntity();
        double prevMotion = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
        double dp = 0.0D;
        if (this.canFloatWater()) {
            dp = this.getWaterDepth();
        }

        boolean levelOff = super.isGunnerMode;
        if (dp == 0.0D) {
            if (this.isWheeledHandling()) {
                // Full throttle must not cancel gravity and lose the contact needed for tire forces.
                super.motionY += this.isInWater() ? this.getAcInfo().gravityInWater : this.getAcInfo().gravity;
            } else if (!levelOff) {
                super.motionY += 0.04D + (double) (!this.isInWater() ? this.getAcInfo().gravity : this.getAcInfo().gravityInWater);
                super.motionY += -0.047D * (1.0D - this.getCurrentThrottle());
            } else {
                super.motionY *= 0.8D;
            }
        } else {
            if (MathHelper.abs(this.getRotRoll()) < 40.0F) {
                ;
            }

            if (dp < 1.0D) {
                super.motionY -= 1.0E-4D;
                super.motionY += 0.007D * this.getCurrentThrottle();
            } else {
                if (super.motionY < 0.0D) {
                    super.motionY /= 2.0D;
                }

                super.motionY += 0.007D;
            }
        }

        float throttle = (float) (this.getCurrentThrottle() / 10.0D);

        Vec3 v = MCH_Lib.Rot2Vec3(this.getRotYaw(), this.getRotPitch() - 10.0F);
        if (!levelOff && !this.isWheeledHandling()) {
            super.motionY += v.yCoord * (double) throttle / 8.0D;
        }

        boolean canMove = true;
        if (!this.getAcInfo().canMoveOnGround) {
            Block motion = MCH_Lib.getBlockY(this, 3, -2, false);
            if (!W_Block.isEqual(motion, W_Block.getWater()) && !W_Block.isEqual(motion, Blocks.air)) {
                canMove = false;
            }
        }

        boolean wheeled = this.isWheeledHandling();
        if (wheeled) {
            this.updateWheeledMotion(canMove, super.onGround, dp > 0.0D);
        } else if (canMove) {
            if (this.getAcInfo().enableBack && super.throttleBack > 0.0F) {
                super.motionX -= v.xCoord * (double) super.throttleBack;
                super.motionZ -= v.zCoord * (double) super.throttleBack;
            } else {
                super.motionX += v.xCoord * (double) throttle;
                super.motionZ += v.zCoord * (double) throttle;
            }
        }

        double motion1 = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
        float speedLimit = this.getMaxSpeed();
        if (motion1 > (double) speedLimit) {
            super.motionX *= (double) speedLimit / motion1;
            super.motionZ *= (double) speedLimit / motion1;
            motion1 = (double) speedLimit;
        }

        if (motion1 > prevMotion && super.currentSpeed < (double) speedLimit) {
            super.currentSpeed += ((double) speedLimit - super.currentSpeed) / 35.0D;
            if (super.currentSpeed > (double) speedLimit) {
                super.currentSpeed = (double) speedLimit;
            }
        } else {
            super.currentSpeed -= (super.currentSpeed - 0.07D) / 35.0D;
            if (super.currentSpeed < 0.07D) {
                super.currentSpeed = 0.07D;
            }
        }

        if (super.onGround || MCH_Lib.getBlockIdY(this, 1, -2) > 0) {
            if (!wheeled) {
                super.motionX *= (double) this.getAcInfo().motionFactor;
                super.motionZ *= (double) this.getAcInfo().motionFactor;
            }
            if (MathHelper.abs(this.getRotPitch()) < 40.0F) {
                this.applyOnGroundPitch(0.8F);
            }
        }

        if (!wheeled) {
            this.updateWheels();
        }
        this.moveEntity(super.motionX, super.motionY, super.motionZ);
        if (wheeled) {
            this.updateWheels();
        }
        super.motionY *= 0.95D;
        if (!wheeled) {
            super.motionX *= (double) this.getAcInfo().motionFactor;
            super.motionZ *= (double) this.getAcInfo().motionFactor;
        } else {
            this.getDataWatcher().updateObject(18, this.wheeledSteering);
        }
        this.getDataWatcher().updateObject(17, this.getRotYaw());
        this.setRotation(this.getRotYaw(), this.getRotPitch());
        this.onUpdate_updateBlock();
        this.updateCollisionBox();

        //if(this.) todo gear check

    }

    private void collisionEntity(AxisAlignedBB bb) {
        if (bb != null) {
            // Calculate speed
            double speed = Math.sqrt(super.motionX * super.motionX + super.motionY * super.motionY + super.motionZ * super.motionZ);

            if (speed > 0.05D) {
                Entity rider = this.getRiddenByEntity();
                float damage = (float) (speed * 10.0D);

                // Get the aircraft entity the tank is riding on, if applicable
                final MCH_EntityAircraft rideAc = super.ridingEntity instanceof MCH_EntityAircraft
                        ? (MCH_EntityAircraft) super.ridingEntity
                        : (super.ridingEntity instanceof MCH_EntitySeat
                        ? ((MCH_EntitySeat) super.ridingEntity).getParent()
                        : null);

                // Get a list of entities within the bounding box
                List<Entity> list = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, bb.expand(0.3D, 0.3D, 0.3D), e -> {
                    // Exclude certain entity types from being affected by collision
                    if (e != rideAc && !(e instanceof EntityItem) && !(e instanceof EntityXPOrb)
                            && !(e instanceof MCH_EntityBaseBullet) && !(e instanceof MCH_EntityChain)
                            && !(e instanceof MCH_EntitySeat)) {

                        // Special handling for tanks
                        if (e instanceof MCH_EntityTank) {
                            MCH_EntityTank tank = (MCH_EntityTank) e;
                            if (tank.getTankInfo() != null && tank.getTankInfo().weightType == 2) {
                                return MCH_Config.Collision_EntityTankDamage.prmBool;
                            }
                            //todo: fix up how this works as in collision because this is not fair to xradar perms/block protection
                        }

                        // Default collision entity damage
                        return MCH_Config.Collision_EntityDamage.prmBool;
                    }
                    return false;
                });

                // Process each entity within the bounding box
                for (Entity e : list) {
                    if (this.shouldCollisionDamage(e)) {
                        double dx = e.posX - super.posX;
                        double dz = e.posZ - super.posZ;
                        double dist = Math.sqrt(dx * dx + dz * dz);

                        if (dist > 5.0D) {
                            dist = 5.0D;
                        }

                        // Adjust damage based on distance
                        damage += (float) (5.0D - dist);

                        // Determine the damage source
                        DamageSource ds = (rider instanceof EntityLivingBase)
                                ? DamageSource.causeMobDamage((EntityLivingBase) rider)
                                : DamageSource.generic;

                        boolean allowDamage = !(e instanceof EntityPlayer) || Integrations.canHarmPlayerWGC(rider, e, super.worldObj);

                        // Apply damage and collision effects
                        MCH_Lib.applyEntityHurtResistantTimeConfig(e);

                        if (allowDamage) {
                            if (!(e instanceof MCH_EntityTank && this.getTankInfo().weightType <= ((MCH_EntityTank) e).getTankInfo().weightType)) {
                                if (rand.nextInt(3) == 0) {
                                    e.attackEntityFrom(ds, damage);
                                }
                            }
                        }

                        if (e instanceof MCH_EntityAircraft) {
                            if (e instanceof MCH_EntityTank) {
                                resolveTankTankHardStop((MCH_EntityTank) e);
                            }
                        } else if (e instanceof EntityArrow) {
                            // Destroy arrows on impact
                            e.setDead();
                        } else if (e instanceof MCH_EntityThrowable) {

                        } else {
                            // Apply strong pushback for other entities
                            e.motionX += super.motionX * 1.5D;
                            e.motionZ += super.motionZ * 1.5D;
                        }

                        // Damage self based on collision with large entities
                        if (allowDamage && this.getTankInfo().weightType != 2 && (e.width >= 1.0F || e.height >= 1.5D)) {
                            ds = (e instanceof EntityLivingBase)
                                    ? DamageSource.causeMobDamage((EntityLivingBase) e)
                                    : DamageSource.generic;
                            if (rand.nextInt(3) == 0) {
                                this.attackEntityFrom(ds, damage / 3.0F);
                            }
                        }

                        // Log the collision
                        MCH_Lib.DbgLog(super.worldObj, "MCH_EntityTank.collisionEntity damage=%.1f %s", damage, e.toString());
                    }
                }
            }
        }
    }

    // MCH_EntityTank 内部新增
    private void resolveTankTankHardStop(MCH_EntityTank other) {
        // 只在服务端做权威修正
        if (worldObj.isRemote) return;

        AxisAlignedBB a = this.boundingBox;
        AxisAlignedBB b = other.boundingBox;
        if (a == null || b == null || !a.intersectsWith(b)) return;

        // 质量：缺省为1
        double m1 = (this.getTankInfo() != null && this.getTankInfo().weightType > 0)
            ? this.getTankInfo().weightType : 1.0;
        double m2 = (other.getTankInfo() != null && other.getTankInfo().weightType > 0)
            ? other.getTankInfo().weightType : 1.0;
        double total = m1 + m2;

        // 各方向的重叠量（取正值）
        double overlapXLeft = b.maxX - a.minX; // 需要把 this 往 -X 推
        double overlapXRight = a.maxX - b.minX; // 需要把 this 往 +X 推
        double overlapZBack = b.maxZ - a.minZ; // 需要把 this 往 -Z 推
        double overlapZFront = a.maxZ - b.minZ; // 需要把 this 往 +Z 推

        // 轴向最小重叠量
        double overlapX = Math.min(overlapXLeft, overlapXRight);
        double overlapZ = Math.min(overlapZBack, overlapZFront);

        double eps = 1.0e-6;

        if (overlapX < overlapZ) {
            // 沿 X 轴分离
            double dir = (overlapXLeft < overlapXRight) ? -1.0 : 1.0; // this 的方向
            double dThis = overlapX * (m2 / total) + eps;
            double dOther = overlapX * (m1 / total) + eps;

            this.posX += dir * dThis;
            other.posX -= dir * dOther;
        } else {
            // 沿 Z 轴分离
            double dir = (overlapZBack < overlapZFront) ? -1.0 : 1.0; // this 的方向
            double dThis = overlapZ * (m2 / total) + eps;
            double dOther = overlapZ * (m1 / total) + eps;

            this.posZ += dir * dThis;
            other.posZ -= dir * dOther;
        }

        // 停住：清零双方水平速度与油门
        this.motionX = this.motionZ = 0.0;
        other.motionX = other.motionZ = 0.0;
        this.setCurrentThrottle(0.0);
        this.throttleBack = 0.0F;
        other.setCurrentThrottle(0.0);
        other.throttleBack = 0.0F;

        // 让 AABB 与坐标同步
        this.setPosition(this.posX, this.posY, this.posZ);
        other.setPosition(other.posX, other.posY, other.posZ);
    }


    private boolean shouldCollisionDamage(Entity e) {
        if (this.getSeatIdByEntity(e) >= 0) {
            return false;
        } else if (super.noCollisionEntities.containsKey(e)) {
            return false;
        } else {
            if (e instanceof MCH_EntityHitBox && ((MCH_EntityHitBox) e).parent != null) {
                MCH_EntityAircraft ac = ((MCH_EntityHitBox) e).parent;
                if (super.noCollisionEntities.containsKey(ac)) {
                    return false;
                }
            }

            return (!(e.ridingEntity instanceof MCH_EntityAircraft) || !super.noCollisionEntities.containsKey(e.ridingEntity)) && (!(e.ridingEntity instanceof MCH_EntitySeat) || ((MCH_EntitySeat) e.ridingEntity).getParent() == null || !super.noCollisionEntities.containsKey(((MCH_EntitySeat) e.ridingEntity).getParent()));
        }
    }

    private Entity getWGCoreVehicleActingEntity() {
        return this.getRiddenByEntity();
    }

    private boolean canVehicleDamageBlockAt(int x, int y, int z) {
        return Integrations.canVehicleDamageBlockWGC(
                super.worldObj,
                getWGCoreVehicleActingEntity(),
                x,
                y,
                z,
                "mcheli:vehicle_collision"
        );
    }

    private static boolean isTankSoftFoliageMaterial(Material mat) {
        return mat == Material.leaves || mat == Material.vine || mat == Material.plants;
    }

    public static List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB) {
        ArrayList collidingBoundingBoxes = new ArrayList();
        collidingBoundingBoxes.clear();
        int i = MathHelper.floor_double(par2AxisAlignedBB.minX);
        int j = MathHelper.floor_double(par2AxisAlignedBB.maxX + 1.0D);
        int k = MathHelper.floor_double(par2AxisAlignedBB.minY);
        int l = MathHelper.floor_double(par2AxisAlignedBB.maxY + 1.0D);
        int i1 = MathHelper.floor_double(par2AxisAlignedBB.minZ);
        int j1 = MathHelper.floor_double(par2AxisAlignedBB.maxZ + 1.0D);

        MCH_EntityTank tank = par1Entity instanceof MCH_EntityTank ? (MCH_EntityTank) par1Entity : null;

        for (int d0 = i; d0 < j; ++d0) {
            for (int l1 = i1; l1 < j1; ++l1) {
                if (par1Entity.worldObj.blockExists(d0, 64, l1)) {
                    for (int list = k - 1; list < l; ++list) {
                        Block j2 = W_WorldFunc.getBlock(par1Entity.worldObj, d0, list, l1);
                        if (j2 != null) {
                            Material mat = j2.getMaterial();

                            if (tank != null && isTankSoftFoliageMaterial(mat) && !tank.canVehicleDamageBlockAt(d0, list, l1)) {
                                continue;
                            }

                            j2.addCollisionBoxesToList(par1Entity.worldObj, d0, list, l1, par2AxisAlignedBB, collidingBoundingBoxes, par1Entity);
                        }
                    }
                }
            }
        }

        double var15 = 0.25D;
        List var16 = par1Entity.worldObj.getEntitiesWithinAABBExcludingEntity(par1Entity, par2AxisAlignedBB.expand(var15, var15, var15));

        for (int var17 = 0; var17 < var16.size(); ++var17) {
            Entity entity = (Entity) var16.get(var17);
            if (!W_Lib.isEntityLivingBase(entity) && !(entity instanceof MCH_EntitySeat) && !(entity instanceof MCH_EntityHitBox)) {
                AxisAlignedBB axisalignedbb1 = entity.getBoundingBox();
                if (axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
                    collidingBoundingBoxes.add(axisalignedbb1);
                }

                axisalignedbb1 = par1Entity.getCollisionBox(entity);
                if (axisalignedbb1 != null && axisalignedbb1.intersectsWith(par2AxisAlignedBB)) {
                    collidingBoundingBoxes.add(axisalignedbb1);
                }
            }
        }

        return collidingBoundingBoxes;
    }

    public void updateCollisionBox() {
        if (this.getAcInfo() != null) {
            this.WheelMng.updateBlock();
            MCH_BoundingBox[] arr$ = super.extraBoundingBox;
            int len$ = arr$.length;

            MCH_Config var10000;
            for (int i$ = 0; i$ < len$; ++i$) {
                MCH_BoundingBox bb = arr$[i$];
                var10000 = MCH_MOD.config;
                if (MCH_Config.Collision_DestroyBlock.prmBool) {
                    Vec3 v = this.getTransformedPosition(bb.offsetX, bb.offsetY, bb.offsetZ);
                    this.destoryBlockRange(v, (double) bb.width, (double) bb.height);
                }
                this.collisionEntity(bb.boundingBox);
            }

            var10000 = MCH_MOD.config;
            if (MCH_Config.Collision_DestroyBlock.prmBool) {
                this.destoryBlockRange(this.getTransformedPosition(0.0D, 0.0D, 0.0D), (double) super.width * 1.5D, (double) (super.height * 2.0F));
            }

            this.collisionEntity(this.getBoundingBox());
        }
    }

    public void destoryBlockRange(Vec3 v, double w, double h) {
        if (this.getAcInfo() != null) {
            MCH_Config var10000 = MCH_MOD.config;
            List destroyBlocks = MCH_Config.getBreakableBlockListFromType(this.getTankInfo().weightType);
            var10000 = MCH_MOD.config;
            List noDestroyBlocks = MCH_Config.getNoBreakableBlockListFromType(this.getTankInfo().weightType);
            var10000 = MCH_MOD.config;
            List destroyMaterials = MCH_Config.getBreakableMaterialListFromType(this.getTankInfo().weightType);
            int ws = (int) (w + 2.0D) / 2;
            int hs = (int) (h + 2.0D) / 2;

            for (int x = -ws; x <= ws; ++x) {
                int z = -ws;

                while (z <= ws) {
                    int y = -hs;

                    while (true) {
                        if (y <= hs + 1) {
                            label102:
                            {
                                int bx = (int) (v.xCoord + (double) x - 0.5D);
                                int by = (int) (v.yCoord + (double) y - 1.0D);
                                int bz = (int) (v.zCoord + (double) z - 0.5D);
                                Block block = by >= 0 && by < 256 ? super.worldObj.getBlock(bx, by, bz) : Blocks.air;
                                Material mat = block.getMaterial();
                                if (!Block.isEqualTo(block, Blocks.air)) {
                                    if (!this.canVehicleDamageBlockAt(bx, by, bz)) {
                                        break label102;
                                    }

                                    Iterator i$ = noDestroyBlocks.iterator();

                                    Block m;
                                    while (i$.hasNext()) {
                                        m = (Block) i$.next();
                                        if (Block.isEqualTo(block, m)) {
                                            block = null;
                                            break;
                                        }
                                    }

                                    if (block == null) {
                                        break label102;
                                    }

                                    i$ = destroyBlocks.iterator();

                                    while (i$.hasNext()) {
                                        m = (Block) i$.next();
                                        if (Block.isEqualTo(block, m)) {
                                            this.destroyBlock(bx, by, bz);
                                            mat = null;
                                            break;
                                        }
                                    }

                                    if (mat == null) {
                                        break label102;
                                    }

                                    i$ = destroyMaterials.iterator();

                                    while (i$.hasNext()) {
                                        Material var21 = (Material) i$.next();
                                        if (block.getMaterial() == var21) {
                                            this.destroyBlock(bx, by, bz);
                                            break;
                                        }
                                    }
                                }

                                ++y;
                                continue;
                            }
                        }

                        ++z;
                        break;
                    }
                }
            }

        }
    }

    public void destroyBlock(int bx, int by, int bz) {
        if (super.rand.nextInt(8) == 0) {
            W_WorldFunc.destroyBlock(super.worldObj, bx, by, bz, true);
        } else {
            super.worldObj.setBlockToAir(bx, by, bz);
        }

    }

    private void updateWheeledMotion(boolean canMove, boolean grounded, boolean floating) {
        double yaw = Math.toRadians(this.getRotYaw());
        double forward = -Math.sin(yaw) * this.motionX + Math.cos(yaw) * this.motionZ;
        double rollingForward = forward;
        double lateral = Math.cos(yaw) * this.motionX + Math.sin(yaw) * this.motionZ;
        double wheelbase = this.tankInfo.getSteeringWheelbase();
        this.wheeledSteering = MCH_WheeledControlMath.effectiveSteering(rollingForward,
                MCH_WheeledControlMath.steering(this.wheeledSteering, this.moveLeft, this.moveRight), wheelbase);
        if (grounded || floating) {
            forward = MCH_WheeledControlMath.forwardSpeed(forward, this.getMaxSpeed(),
                    canMove && this.throttleUp, canMove && this.throttleDown, this.getBrake(), this.getAcInfo().enableBack,
                    this.tankInfo.getWheeledAcceleration(forward));
            if (!this.isDestroyed() && this.getAcInfo().canRotOnGround) {
                // Use actual incoming motion so pushing into a wall cannot produce a stationary pivot.
                this.setRotYaw(MathHelper.wrapAngleTo180_float(this.getRotYaw() + MCH_WheeledControlMath.yawStep(rollingForward,
                        this.wheeledSteering, wheelbase)));
            }
            lateral *= grounded ? 0.25D : 0.95D;
        }
        yaw = Math.toRadians(this.getRotYaw());
        this.motionX = -Math.sin(yaw) * forward + Math.cos(yaw) * lateral;
        this.motionZ = Math.cos(yaw) * forward + Math.sin(yaw) * lateral;
    }

    private void updateWheels() {
        if (this.wasTransportedAsCargo) {
            // The wheel probes still have coordinates from before transport.
            this.WheelMng.resetWheelPositions();
            this.wasTransportedAsCargo = false;
        }
        if (this.isWheeledHandling()) {
            // Both sides already moved the chassis. Sample wheels around that same
            // collision-resolved position; advancing only the wheels tips the hull.
            this.WheelMng.move(0.0D, 0.0D, 0.0D);
        } else {
            this.WheelMng.move(super.motionX, super.motionY, super.motionZ);
        }
    }

    public float getMaxSpeed() {
        return this.getTankInfo().speed + 0.0F;
    }

    //set angles is le turret (1.12.2)
    public void setAngles(Entity player, boolean fixRot, float fixYaw, float fixPitch, float deltaX, float deltaY, float x, float y, float partialTicks) {
        this.setAngles(player, fixRot, fixYaw, fixPitch, deltaX, deltaY, x, y, partialTicks, partialTicks);
    }

    public void setAngles(Entity player, boolean fixRot, float fixYaw, float fixPitch, float deltaX, float deltaY, float x, float y, float partialTicks, float renderPartialTicks) {
        // Hull heading comes from the server; turret limits and terrain presentation run per frame.
        partialTicks = this.normalizeControlTickDelta(partialTicks);
        float ac_pitch = this.getRotPitch();
        float ac_yaw = this.getRotYaw();
        float ac_roll = this.getRotRoll();
        if (this.isFreeLookMode()) {
            y = 0.0F;
            x = 0.0F;
        }

        float yaw = 0.0F;
        float pitch = 0.0F;
        float roll = 0.0F;
        MCH_Math.FMatrix m_add = MCH_Math.newMatrix();
        MCH_Math.MatTurnZ(m_add, roll / 180.0F * 3.1415927F);
        MCH_Math.MatTurnX(m_add, pitch / 180.0F * 3.1415927F);
        MCH_Math.MatTurnY(m_add, yaw / 180.0F * 3.1415927F);
        MCH_Math.MatTurnZ(m_add, (float) ((double) (this.getRotRoll() / 180.0F) * 3.141592653589793D));
        MCH_Math.MatTurnX(m_add, (float) ((double) (this.getRotPitch() / 180.0F) * 3.141592653589793D));
        MCH_Math.MatTurnY(m_add, (float) ((double) (this.getRotYaw() / 180.0F) * 3.141592653589793D));
        MCH_Math.FVector3D v = MCH_Math.MatrixToEuler(m_add);
        v.x = MCH_Lib.RNG(v.x, -90.0F, 90.0F);
        v.z = MCH_Lib.RNG(v.z, -90.0F, 90.0F);
        if (v.z > 180.0F) {
            v.z -= 360.0F;
        }

        if (v.z < -180.0F) {
            v.z += 360.0F;
        }

        // Preserve the server's heading and its tick snapshots for render interpolation.
        this.setRotYaw(ac_yaw);
        this.setRotPitch(v.x);
        this.setRotRoll(v.z);
        this.onUpdateAngles(partialTicks);
        if (this.getAcInfo().limitRotation) {
            v.x = MCH_Lib.RNG(this.getRotPitch(), -90.0F, 90.0F);
            v.z = MCH_Lib.RNG(this.getRotRoll(), -90.0F, 90.0F);
            this.setRotPitch(v.x);
            this.setRotRoll(v.z);
        }

        float RV = 180.0F;
        if (MathHelper.abs(this.getRotPitch()) > 90.0F) {
            MCH_Lib.DbgLog(true, "MCH_EntityAircraft.setAngles Error:Pitch=%.1f", new Object[]{Float.valueOf(this.getRotPitch())});
            this.setRotPitch(0.0F);
        }

        if (this.getRotRoll() > 180.0F) {
            this.setRotRoll(this.getRotRoll() - 360.0F);
        }

        if (this.getRotRoll() < -180.0F) {
            this.setRotRoll(this.getRotRoll() + 360.0F);
        }

        super.prevRotationRoll = this.getRotRoll();
        super.prevRotationPitch = this.getRotPitch();

        float deltaLimit = this.getAcInfo().cameraRotationSpeed * partialTicks;
        MCH_WeaponSet ws = this.getCurrentWeapon(player);
        MCH_WeaponInfo weaponInfo = ws == null ? null : ws.getInfo();
        deltaLimit *= weaponInfo == null ? 1.0F : weaponInfo.cameraRotationSpeedPitch;
        if (deltaX > deltaLimit) {
            deltaX = deltaLimit;
        }

        if (deltaX < -deltaLimit) {
            deltaX = -deltaLimit;
        }

        if (deltaY > deltaLimit) {
            deltaY = deltaLimit;
        }

        if (deltaY < -deltaLimit) {
            deltaY = -deltaLimit;
        }

        float viewYaw = this.calcRotYaw(renderPartialTicks);
        if (!this.isOverridePlayerYaw() && !fixRot) {
            player.setAngles(deltaX, 0.0F);
        } else {
            if (this.getRidingEntity() == null) {
                player.prevRotationYaw = viewYaw + fixYaw;
            } else {
                if (viewYaw - player.rotationYaw > 180.0F) {
                    player.prevRotationYaw += 360.0F;
                }

                if (viewYaw - player.rotationYaw < -180.0F) {
                    player.prevRotationYaw -= 360.0F;
                }
            }

            player.rotationYaw = viewYaw + fixYaw;
        }

        if (!this.isOverridePlayerPitch() && !fixRot) {
            player.setAngles(0.0F, deltaY);
        } else {
            player.prevRotationPitch = this.getRotPitch() + fixPitch;
            player.rotationPitch = this.getRotPitch() + fixPitch;
        }

        float playerYaw = MathHelper.wrapAngleTo180_float(viewYaw - player.rotationYaw);
        float playerPitch = this.getRotPitch() * MathHelper.cos((float) ((double) playerYaw * 3.141592653589793D / 180.0D)) + -this.getRotRoll() * MathHelper.sin((float) ((double) playerYaw * 3.141592653589793D / 180.0D));
        if (MCH_MOD.proxy.isFirstPerson()) {
            // These cabs have zero pitch travel when looking straight ahead. In freelook the horn
            // driver can move the camera independently of those limits.
            boolean hornCabFreelook = this.isFreeLookMode() && this.isPilot(player)
                && VehicleHudProfile.isLightUtilityTruck(this.getAcInfo().name)
                && (this.getCurrentWeaponID(player) < 0 || weaponInfo != null && "horn".equalsIgnoreCase(weaponInfo.name));
            if (!hornCabFreelook) {
                player.rotationPitch = MCH_Lib.RNG(player.rotationPitch, playerPitch + this.getAcInfo().minRotationPitch, playerPitch + this.getAcInfo().maxRotationPitch);
            }
            player.rotationPitch = MCH_Lib.RNG(player.rotationPitch, -90.0F, 90.0F);
        }

        player.prevRotationPitch = player.rotationPitch;
    }


    public float getSoundVolume() {
        return this.getAcInfo() != null && this.getAcInfo().throttleUpDown <= 0.0F ? 0.0F : this.soundVolume * 0.7F;
    }

    public void updateSound() {
        float target = (float) this.getCurrentThrottle();
        if (this.getRiddenByEntity() != null && (super.partCanopy == null || this.getCanopyRotation() < 1.0F)) {
            target += 0.1F;
        }

        if (!super.moveLeft && !super.moveRight && !super.throttleDown) {
            this.soundVolumeTarget *= 0.8F;
        } else {
            this.soundVolumeTarget += 0.1F;
            if (this.soundVolumeTarget > 0.75F) {
                this.soundVolumeTarget = 0.75F;
            }
        }

        if (target < this.soundVolumeTarget) {
            target = this.soundVolumeTarget;
        }

        if (this.soundVolume < target) {
            this.soundVolume += 0.02F;
            if (this.soundVolume >= target) {
                this.soundVolume = target;
            }
        } else if (this.soundVolume > target) {
            this.soundVolume -= 0.02F;
            if (this.soundVolume <= target) {
                this.soundVolume = target;
            }
        }

    }

    public float getSoundPitch() {
        float target1 = (float) (0.5D + this.getCurrentThrottle() * 0.5D);
        float target2 = (float) (0.5D + (double) this.soundVolumeTarget * 0.5D);
        return target1 > target2 ? target1 : target2;
    }

    public String getDefaultSoundName() {
        return "prop";
    }

    public boolean hasBrake() {
        return true;
    }

    public void updateParts(int stat) {
        super.updateParts(stat);
        if (!this.isDestroyed()) {
            MCH_Parts[] parts = new MCH_Parts[0];
            MCH_Parts[] arr$ = parts;
            int len$ = parts.length;

            for (int i$ = 0; i$ < len$; ++i$) {
                MCH_Parts p = arr$[i$];
                if (p != null) {
                    p.updateStatusClient(stat);
                    p.update();
                }
            }

        }
    }

    public float getUnfoldLandingGearThrottle() {
        return 0.7F;
    }

    // 根据部位碰撞箱，收紧Y轴位移（desiredY>0取各箱允许位移的最小值，<0取最大值）
    private double limitByExtrasY(double desiredY, double dx, double dz) {
        if (desiredY == 0.0D || this.extraBoundingBox == null) return desiredY;
        double limited = desiredY;
        for (MCH_BoundingBox ebb : this.extraBoundingBox) {
            if (ebb == null || ebb.boundingBox == null) continue;
            AxisAlignedBB eb = ebb.boundingBox.copy();
            // 按本帧期望位移建立碰撞查询
            List listE = getCollidingBoundingBoxes(this, eb.addCoord(dx, desiredY, dz));
            double allowed = this.calculateYOffset(listE, eb, desiredY); // 会offset eb
            if (desiredY > 0.0D) limited = Math.min(limited, allowed);
            else limited = Math.max(limited, allowed);
        }
        return limited;
    }

    // 收紧X轴位移（已应用Y=appliedY；Z仍是期望dz）
    private double limitByExtrasX(double desiredX, double appliedY, double dz) {
        if (desiredX == 0.0D || this.extraBoundingBox == null) return desiredX;
        double limited = desiredX;
        for (MCH_BoundingBox ebb : this.extraBoundingBox) {
            if (ebb == null || ebb.boundingBox == null) continue;
            AxisAlignedBB eb = ebb.boundingBox.copy();
            // 先把部位箱体按已应用的Y移动到正确基准
            eb.offset(0.0D, appliedY, 0.0D);
            List listE = getCollidingBoundingBoxes(this, eb.addCoord(desiredX, 0.0D, dz));
            double allowed = this.calculateXOffset(listE, eb, desiredX); // 会offset eb
            if (desiredX > 0.0D) limited = Math.min(limited, allowed);
            else limited = Math.max(limited, allowed);
        }
        return limited;
    }

    // 收紧Z轴位移（已应用X=appliedX、Y=appliedY）
    private double limitByExtrasZ(double desiredZ, double appliedX, double appliedY) {
        if (desiredZ == 0.0D || this.extraBoundingBox == null) return desiredZ;
        double limited = desiredZ;
        for (MCH_BoundingBox ebb : this.extraBoundingBox) {
            if (ebb == null || ebb.boundingBox == null) continue;
            AxisAlignedBB eb = ebb.boundingBox.copy();
            // 先把部位箱体按已应用的X、Y移动到正确基准
            eb.offset(appliedX, appliedY, 0.0D);
            List listE = getCollidingBoundingBoxes(this, eb.addCoord(0.0D, 0.0D, desiredZ));
            double allowed = this.calculateZOffset(listE, eb, desiredZ); // 会offset eb
            if (desiredZ > 0.0D) limited = Math.min(limited, allowed);
            else limited = Math.max(limited, allowed);
        }
        return limited;
    }


}
