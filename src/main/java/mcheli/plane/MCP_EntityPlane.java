package mcheli.plane;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_AircraftControlMath;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_PacketStatusRequest;
import mcheli.aircraft.MCH_Parts;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.ship.MCH_EntityShip;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_WeaponGuidanceSystem;
import mcheli.wrapper.W_Block;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.util.AxisAlignedBB;
public class MCP_EntityPlane extends MCH_EntityAircraft {

    static final float MAX_TAXI_STEP = 0.5F;
    // Et Futurum dirt paths can have a 15/16-block collision surface.
    private static final double RUNWAY_TOLERANCE = 1.0D / 16.0D;
    private static final double TERRAIN_CONTACT_MARGIN = 1.0E-7D;
    public float soundVolume;
    public MCH_Parts partNozzle;
    public MCH_Parts partWing;
    public float rotationRotor;
    /** Unwrapped cosmetic phase for distant sampling; never used by flight or weapon simulation. */
    public double presentationRotorPhase;
    public float prevRotationRotor;
    public float addkeyRotValue;
    private MCP_PlaneInfo planeInfo = null;
    private boolean clientFixedWingGrounded;
    private double runwayDistance;
    private double runwayHeight;
    private float runwayYaw;
    private boolean taxiing;
    private MCH_EntityShip landingShip;
    private long deckTick = -10, runwayTick = -10;
    private double deckMotionX, deckMotionZ;
    private MCP_PlaneInterpolation pilotInterpolation;
    private int lastFlightCatchTraceTick = -20;

    public float prevRotationExhaustFlameX;
    public float prevRotationExhaustFlameY;
    public float prevRotationExhaustFlameZ;
    public float rotationExhaustFlameX;
    public float rotationExhaustFlameY;
    public float rotationExhaustFlameZ;

    @SideOnly(Side.CLIENT)
    public ExhaustAnimState exhaustAnimState;


    public MCP_EntityPlane(World world) {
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
        this.partNozzle = null;
        this.partWing = null;
        super.stepHeight = MAX_TAXI_STEP;
        this.rotationRotor = 0.0F;
        this.prevRotationRotor = 0.0F;
    }

    public String getKindName() {
        return "planes";
    }

    public String getEntityType() {
        return "Plane";
    }

    public MCP_PlaneInfo getPlaneInfo() {
        return this.planeInfo;
    }

    public void changeType(String type) {
        if (!type.isEmpty()) {
            this.planeInfo = MCP_PlaneInfoManager.get(type);
        }

        if (this.planeInfo == null) {
            if (this.shouldDiscardForMissingAircraftInfo(type)) {
                MCH_Lib.Log(this, "##### MCP_EntityPlane changePlaneType() Plane info null %d, %s, %s", new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), type, this.getEntityName()});
                this.setDead();
            }
        } else {
            this.markAircraftInfoResolved();
            this.setAcInfo(this.planeInfo);
            this.newSeats(this.getAcInfo().getNumSeatAndRack());
            this.partNozzle = this.createNozzle(this.planeInfo);
            this.partWing = this.createWing(this.planeInfo);
            super.weapons = this.createWeapon(1 + this.getSeatNum());
            this.initPartRotation(this.getRotYaw(), this.getRotPitch());
        }

    }

    public Item getItem() {
        return this.getPlaneInfo() != null ? this.getPlaneInfo().item : null;
    }

    public boolean canMountWithNearEmptyMinecart() {
        return MCH_Config.MountMinecartPlane.prmBool;
    }

    protected void entityInit() {
        super.entityInit();
    }

    protected void writeEntityToNBT(NBTTagCompound par1NBTTagCompound) {
        super.writeEntityToNBT(par1NBTTagCompound);
    }

    protected void readEntityFromNBT(NBTTagCompound par1NBTTagCompound) {
        super.readEntityFromNBT(par1NBTTagCompound);
        if (this.planeInfo == null) {
            this.planeInfo = MCP_PlaneInfoManager.get(this.getTypeName());
            if (this.planeInfo == null) {
                MCH_Lib.Log((Entity) this, "##### MCP_EntityPlane readEntityFromNBT() Plane info null %d, %s", new Object[]{Integer.valueOf(W_Entity.getEntityId(this)), this.getEntityName()});
                this.setDead();
            } else {
                this.setAcInfo(this.planeInfo);
            }
        }

    }

    public void setDead() {
        super.setDead();
    }

    public int getNumEjectionSeat() {
        if (this.getAcInfo() != null && this.getAcInfo().isEnableEjectionSeat) {
            int n = this.getSeatNum() + 1;
            return n <= 2 ? n : 0;
        } else {
            return 0;
        }
    }

    public void onInteractFirst(EntityPlayer player) {
        this.addkeyRotValue = 0.0F;
    }

    public boolean canSwitchGunnerMode() {
        if (!super.canSwitchGunnerMode()) {
            return false;
        } else {
            float roll = MathHelper.abs(MathHelper.wrapAngleTo180_float(this.getRotRoll()));
            float pitch = MathHelper.abs(MathHelper.wrapAngleTo180_float(this.getRotPitch()));
            return roll <= 40.0F && pitch <= 40.0F && this.getCurrentThrottle() > 0.6000000238418579D && MCH_Lib.getBlockIdY(this, 3, -5) == 0;
        }
    }

    public void onUpdateAircraft() {
        // Position interpolation on the client skips movePlane, including its takeoff cleanup.
        if (landingShip != null && !onRunway(0, 0)) landingShip = null;
        if (this.planeInfo == null) {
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
            this.onUpdate_Control();
            this.prevRotationRotor = this.rotationRotor;
            this.rotationRotor = (float) ((double) this.rotationRotor + this.getCurrentThrottle() * (double) this.getAcInfo().rotorSpeed);
            this.presentationRotorPhase += (double)this.rotationRotor - (double)this.prevRotationRotor;
            if (this.rotationRotor > 360.0F) {
                this.rotationRotor -= 360.0F;
                this.prevRotationRotor -= 360.0F;
            }

            if (this.rotationRotor < 0.0F) {
                this.rotationRotor += 360.0F;
                this.prevRotationRotor += 360.0F;
            }

            if (super.onGround && this.getVtolMode() == 0 && this.planeInfo.isDefaultVtol) {
                this.switchVtolMode(true);
            }

            super.prevPosX = super.posX;
            super.prevPosY = super.posY;
            super.prevPosZ = super.posZ;
            if (!this.isDestroyed() && this.isHovering() && MathHelper.abs(this.getRotPitch()) < 70.0F) {
                this.setRotPitch(this.getRotPitch() * 0.95F, "isHovering()");
            }

            if (this.isDestroyed() && this.getCurrentThrottle() > 0.0D) {
                if (MCH_Lib.getBlockIdY(this, 3, -2) > 0) {
                    this.setCurrentThrottle(this.getCurrentThrottle() * 0.8D);
                }

                if (this.isExploded()) {
                    this.setCurrentThrottle(this.getCurrentThrottle() * 0.98D);
                }
            }

            this.updateCameraViewers();
            if (super.worldObj.isRemote) {
                this.onUpdate_Client();
            } else {
                this.onUpdate_Server();
            }

        }
    }

    public void nearRunway(double gap) {
        runwayTick = worldObj.getTotalWorldTime();
        // A vertical approach needs more power than the normal gear deployment threshold.
        if (motionY <= 0 && gap <= 10
                && (getNozzleStat() || gap <= 0.08D || getCurrentThrottle() < getUnfoldLandingGearThrottle())) {
            unfoldLandingGear();
        }
    }

    public void landedOn(MCH_EntityShip ship, float oldYaw, double dx, double dz) {
        float turn = MathHelper.wrapAngleTo180_float(ship.rotationYaw - oldYaw);
        if (!worldObj.isRemote) {
            // Deck travel is applied by the ship. Keep only wheel travel in plane physics.
            if (landingShip != ship && getDirectRiddenByEntity() != null) {
                motionX -= dx;
                motionZ -= dz;
            }
            double angle = Math.toRadians(turn), c = Math.cos(angle), s = Math.sin(angle);
            double x = motionX, z = motionZ;
            motionX = x * c - z * s;
            motionZ = z * c + x * s;
            deckMotionX = dx;
            deckMotionZ = dz;
        }
        if (!worldObj.isRemote || W_Lib.isClientPlayer(getDirectRiddenByEntity())) {
            setRotYaw(getRotYaw() + turn);
        }
        landingShip = ship;
        deckTick = worldObj.getTotalWorldTime();
    }

    private boolean onRunway(double dx, double dz) {
        return landingShip != null && worldObj.getTotalWorldTime() - deckTick <= 1
            && !isDestroyed() && landingShip.supportsPlane(this, dx, dz);
    }

    @Override
    public void setUnmountPosition(Entity rider, Vec3 seat) {
        if (worldObj.isRemote && worldObj.getTotalWorldTime() - deckTick <= 2) return;
        if (onRunway(0, 0) && landingShip.dismountAircraft(this, rider)) return;
        super.setUnmountPosition(rider, seat);
    }

    public boolean canUpdateYaw(Entity player) {
        if (onRunway(0, 0)) return false;
        if (this.isPilotedFixedWingAirborne()) {
            return this.getCountOnUpdate() >= 30;
        }
        return super.canUpdateYaw(player) && !this.isHovering();
    }

    public boolean canUpdatePitch(Entity player) {
        if (this.isHovering() || onRunway(0, 0)) {
            return false;
        }

        if (this.hasBlockImmediatelyInFrontOfEntityBox()) {
            return false;
        }

        if (this.isPilotedFixedWingAirborne()) {
            return this.getCountOnUpdate() >= 30;
        }
        return super.canUpdatePitch(player);
    }

    public boolean canUpdateRoll(Entity player) {
        if (onRunway(0, 0)) return false;
        if (this.isPilotedFixedWingAirborne()) {
            return this.getCountOnUpdate() >= 30;
        }
        return super.canUpdateRoll(player) && !this.isHovering();
    }

    private boolean isPilotedFixedWingAirborne() {
        return this.usesPilotedFixedWingFlight() && !this.isFixedWingGrounded();
    }

    private boolean isFixedWingGrounded() {
        return super.worldObj.isRemote ? this.clientFixedWingGrounded : super.onGround || this.taxiing;
    }

    private boolean usesPilotedFixedWingFlight() {
        return this.planeInfo != null && !this.isUAV() && !this.isTargetDrone()
                && this.getDirectRiddenByEntity() instanceof EntityPlayer && this.getRidingEntity() == null
                && !this.isDestroyed() && !this.isHovering() && this.getVtolMode() == 0 && !this.isInWater();
    }

    private boolean isNearGroundForFrontBlockCheck() {
        return this.usesPilotedFixedWingFlight() ? this.isFixedWingGrounded()
                : super.onGround || MCH_Lib.getBlockIdY(this, 1, -2) > 0;
    }

    private boolean hasBlockImmediatelyInFrontOfEntityBox() {
        if (this.getAcInfo() == null) {
            return false;
        }

        // Ignore this logic in VTOL / nozzle mode
        if (this.getNozzleRotation() > 0.01F) {
            return false;
        }

        // Only care while on or very near the ground
        if (!this.isNearGroundForFrontBlockCheck()) {
            return false;
        }

        // Use plane forward direction based on yaw only
        Vec3 fwd = MCH_Lib.Rot2Vec3(this.getRotYaw(), -10.0F);

        double len = Math.sqrt(fwd.xCoord * fwd.xCoord + fwd.zCoord * fwd.zCoord);
        if (len < 1.0E-4D) {
            return false;
        }

        double dirX = fwd.xCoord / len;
        double dirZ = fwd.zCoord / len;

        // Step assistance can still carry a coasting plane over a slab, but it breaks a level roll.
        double clearance = usesPilotedFixedWingFlight() ? RUNWAY_TOLERANCE : Math.min(super.stepHeight, MAX_TAXI_STEP);
        AxisAlignedBB baseSlice = AxisAlignedBB.getBoundingBox(
                super.boundingBox.minX,
                super.boundingBox.minY + clearance + TERRAIN_CONTACT_MARGIN,
                super.boundingBox.minZ,
                super.boundingBox.maxX,
                super.boundingBox.minY + 1.05D,
                super.boundingBox.maxZ
        );

        // Move that slice just in front of the blue entity box face
        double forwardOffset = (super.width * 0.5D) + 0.10D;
        AxisAlignedBB probe = baseSlice.offset(dirX * forwardOffset, 0.0D, dirZ * forwardOffset);

        return !super.worldObj.getCollidingBoundingBoxes(this, probe).isEmpty();
    }

    @Override
    public AxisAlignedBB getCollisionBox(Entity other) {
        if (this.getDirectRiddenByEntity() instanceof EntityPlayer && !this.isUAV() && !this.isTargetDrone()) {
            if (other instanceof MCH_EntityFlare || other instanceof MCH_EntityChaff) {
                return null;
            }
            // Projectile impact checks already ignore the launching aircraft. Aircraft movement
            // also needs to ignore ordnance released into the path of its own collision box.
            if (other instanceof MCH_EntityBaseBullet && ((MCH_EntityBaseBullet) other).shootingAircraft == this) {
                return null;
            }
        }
        return super.getCollisionBox(other);
    }

    @Override
    public void moveEntity(double x, double y, double z) {
        movePlane(x, y, z, false);
    }

    private void movePlane(double x, double y, double z, boolean clearedForTakeoff) {
        // Keep a taxiing plane within half a block of support, including while it settles onto a slab.
        if (!clearedForTakeoff && (x != 0.0D || z != 0.0D) && y <= 0.0D && this.getNozzleRotation() <= 0.01F
                && !this.isPilotedFixedWingAirborne()
                && !this.isInWater() && this.hasTaxiGround(0.0D, 0.0D) && !this.hasTaxiGround(x, z)) {
            if (x != 0.0D && this.hasTaxiGround(x, 0.0D)) {
                z = 0.0D;
                super.motionZ = 0.0D;
            } else {
                x = 0.0D;
                super.motionX = 0.0D;
                if (z != 0.0D && !this.hasTaxiGround(0.0D, z)) {
                    z = 0.0D;
                    super.motionZ = 0.0D;
                }
            }
        }

        float configuredStep = super.stepHeight;
        super.stepHeight = Math.min(configuredStep, MAX_TAXI_STEP);
        try {
            boolean supported = onRunway(0, 0);
            super.moveEntity(x, supported && y < 0 ? 0 : y, z, taxiing ? RUNWAY_TOLERANCE : 0.0D);
            if (supported && y <= 0 && onRunway(0, 0)) {
                motionY = 0;
                onGround = true;
                fallDistance = 0;
            } else if (landingShip != null) {
                if (supported && !worldObj.isRemote) {
                    motionX += deckMotionX;
                    motionZ += deckMotionZ;
                }
                landingShip = null;
            }
        } finally {
            super.stepHeight = configuredStep;
        }
    }

    private boolean hasTaxiGround(double x, double z) {
        return this.hasGroundBelow(x, z, MAX_TAXI_STEP);
    }

    private boolean hasLevelRunwayAhead() {
        // The full taxi box can still touch the last block after the center has passed the edge.
        double yaw = Math.toRadians(getRotYaw());
        double x = posX - 0.5D * Math.sin(yaw);
        double z = posZ + 0.5D * Math.cos(yaw);
        if (onRunway(x - posX, z - posZ)) return true;
        double y = boundingBox.minY;
        // Touching faces alone do not intersect in 1.7.10.
        double reach = RUNWAY_TOLERANCE + TERRAIN_CONTACT_MARGIN;
        AxisAlignedBB probe = AxisAlignedBB.getBoundingBox(x - 0.05D, y - reach, z - 0.05D,
                x + 0.05D, y + reach, z + 0.05D);
        for (Object collision : getCollidingBoundingBoxes(this, probe)) {
            if (isLevelRunway(((AxisAlignedBB) collision).maxY, y)) return true;
        }
        return false;
    }

    private boolean hasGroundBelow(double x, double z, double clearance) {
        if (onRunway(x, z)) return true;
        AxisAlignedBB box = super.boundingBox;
        AxisAlignedBB below = AxisAlignedBB.getBoundingBox(box.minX + x,
            box.minY - clearance - TERRAIN_CONTACT_MARGIN, box.minZ + z,
            box.maxX + x, box.minY + TERRAIN_CONTACT_MARGIN, box.maxZ + z);
        return !getCollidingBoundingBoxes(this, below).isEmpty();
    }

    public float getYawFactor() {
        float yaw = this.getVtolMode() > 0 ? this.getPlaneInfo().vtolYaw : super.getYawFactor();
        return yaw * 0.8F;
    }

    public float getPitchFactor() {
        float pitch = this.getVtolMode() > 0 ? this.getPlaneInfo().vtolPitch : super.getPitchFactor();
        return pitch * 0.8F;
    }

    public float getRollFactor() {
        float roll = this.getVtolMode() > 0 ? this.getPlaneInfo().vtolYaw : super.getRollFactor();
        return roll * 0.8F;
    }

    public double getAddRotationRollLimit() {
        float mobility = this.getAcInfo() != null ? this.getAcInfo().mobilityRoll : 1.0F;
        return MCH_AircraftControlMath.planeRollLimit(mobility, MCH_Config.MouseControlFlightSimMode.prmBool);
    }

    public boolean isOverridePlayerPitch() {
        return super.isOverridePlayerPitch() && !this.isHovering();
    }

    public boolean isOverridePlayerYaw() {
        return super.isOverridePlayerYaw() && !this.isHovering();
    }

    public float getControlRotYaw(float mouseX, float mouseY, float tick) {
        if (MCH_Config.MouseControlFlightSimMode.prmBool) {
            this.rotationByKey(tick);
            return this.addkeyRotValue * 20.0F;
        } else {
            return this.isPilotedFixedWingAirborne() ? mouseX * 0.45F : mouseX;
        }
    }

    public float getControlRotPitch(float mouseX, float mouseY, float tick) {
        return mouseY;
    }

    public float getControlRotRoll(float mouseX, float mouseY, float tick) {
        boolean flightSim = MCH_Config.MouseControlFlightSimMode.prmBool;
        float key = 0.0F;
        if (!flightSim && this.isAirborneForSteering() && !this.isFreeLookMode() && !super.isGunnerMode
                && (!this.getAcInfo().isFloat || this.getWaterDepth() <= 0.0D)) {
            this.rotationByKey(tick);
            key = this.addkeyRotValue;
        }
        return MCH_AircraftControlMath.planeRollInput(mouseX, key, this.getAcInfo().mobilityRoll,
                flightSim, this.getVtolMode() != 0);
    }

    private void rotationByKey(float partialTicks) {
        float rot = 0.2F;
        if (!MCH_Config.MouseControlFlightSimMode.prmBool && this.getVtolMode() != 0) {
            rot *= 0.0F;
        }

        if (super.moveLeft && !super.moveRight) {
            this.addkeyRotValue -= rot * partialTicks;
        }

        if (super.moveRight && !super.moveLeft) {
            this.addkeyRotValue += rot * partialTicks;
        }

    }

    private boolean isAirborneForSteering() {
        if (this.getVtolMode() != 0 && onRunway(0, 0)) return false;
        return this.usesPilotedFixedWingFlight() ? !this.isFixedWingGrounded() : MCH_Lib.getBlockIdY(this, 3, -3) == 0;
    }

    public void onUpdateAngles(float partialTicks) {
        onUpdateAngles(partialTicks, 0.0F);
    }

    @Override
    protected void onUpdateAngles(float partialTicks, float steeringYaw) {
        if (!this.isDestroyed()) {
            if (super.isGunnerMode) {
                this.setRotPitch(this.getRotPitch() * MCH_AircraftControlMath.retention(0.95F, partialTicks));
                this.setRotYaw(this.getRotYaw() + this.getAcInfo().autoPilotRot * 0.2F * partialTicks);
                if (MathHelper.abs(this.getRotRoll()) > 20.0F) {
                    this.setRotRoll(this.getRotRoll() * MCH_AircraftControlMath.retention(0.95F, partialTicks));
                }
            }

            boolean isFly = this.isAirborneForSteering();
            if (isFly && this.usesPilotedFixedWingFlight() && this.getCountOnUpdate() >= 30) {
                double speed = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
                float turnRate = MCH_AircraftControlMath.planeBankYawRate(this.getRotRoll(), this.getRotPitch(),
                        MCH_AircraftControlMath.planeFlightSpeedFactor(speed, this.getMaxSpeed()),
                        this.getAcInfo().mobilityYaw);
                this.setRotYaw(this.getRotYaw() + MCH_AircraftControlMath.remainingBankYaw(
                        turnRate * partialTicks, steeringYaw));
            }
            float rot;
            boolean keyboardRoll = isFly && !this.isFreeLookMode() && !super.isGunnerMode
                    && (!this.getAcInfo().isFloat || this.getWaterDepth() <= 0.0D);
            if (!keyboardRoll) {
                rot = this.getAcInfo().mobilityYaw * (this.getVtolMode() > 0 ? this.getPlaneInfo().vtolYaw : 1.0F);
                if (!isFly) {
                    rot = this.getAcInfo().mobilityYawOnGround;
                    if (!this.getAcInfo().canRotOnGround) {
                        Block block = MCH_Lib.getBlockY(this, 3, -2, false);
                        if (!W_Block.isEqual(block, W_Block.getWater()) && !W_Block.isEqual(block, Blocks.air) && !W_Block.isEqual(block, Blocks.flowing_water)) {
                            rot = 0.0F;
                        }
                    }
                }

                if (super.moveLeft && !super.moveRight) {
                    this.setRotYaw(this.getRotYaw() - 0.6F * rot * partialTicks);
                }

                if (super.moveRight && !super.moveLeft) {
                    this.setRotYaw(this.getRotYaw() + 0.6F * rot * partialTicks);
                }
            }

            this.addkeyRotValue *= MCH_AircraftControlMath.retention(0.9F, partialTicks);
            if (!isFly && MathHelper.abs(this.getRotPitch()) < 40.0F) {
                this.applyOnGroundPitch(MCH_AircraftControlMath.retention(0.97F, partialTicks));
            }

            if (this.getNozzleRotation() > 0.001F) {
                rot = MCH_AircraftControlMath.retention(0.97F, partialTicks);
                this.setRotPitch(this.getRotPitch() * rot);
                rot = MCH_AircraftControlMath.retention(0.9F, partialTicks);
                this.setRotRoll(this.getRotRoll() * rot);
            }

            this.updateExhaustFlameRotation(partialTicks);

        }
    }

    protected void onUpdate_Control() {
        if (super.isGunnerMode && !this.canUseFuel()) {
            this.switchGunnerMode(false);
        }

        super.throttleBack = (float) ((double) super.throttleBack * 0.8D);
        if (this.getRiddenByEntity() != null && !this.getRiddenByEntity().isDead && this.isCanopyClose() && this.canUseWing() && this.canUseFuel() && !this.isDestroyed()) {
            this.onUpdate_ControlNotHovering();
        } else if (this.isTargetDrone() && this.canUseFuel() && !this.isDestroyed()) {
            super.throttleUp = true;
            this.onUpdate_ControlNotHovering();
        } else if (this.getCurrentThrottle() > 0.0D) {
            this.addCurrentThrottle(-0.0025D * (double) this.getAcInfo().throttleUpDown);
        } else {
            this.setCurrentThrottle(0.0D);
        }

        if (this.getCurrentThrottle() < 0.0D) {
            this.setCurrentThrottle(0.0D);
        }

        if (super.worldObj.isRemote) {
            if (!W_Lib.isClientPlayer(this.getRiddenByEntity())) {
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

    protected void onUpdate_ControlNotHovering() {
        // 判断是否不处于炮手模式
        if (!super.isGunnerMode) {
            // 获取油门上下状态
            float throttleUpDown = this.getAcInfo().throttleUpDown;

            // 判断是否是转向状态（只左转或只右转）
            boolean turn = super.moveLeft && !super.moveRight || !super.moveLeft && super.moveRight;

            // 获取旋转转向油门
            float pivotTurnThrottle = this.getAcInfo().pivotTurnThrottle;

            // 本地油门上升状态
            boolean localThrottleUp = super.throttleUp;

            // 如果是转向且当前油门小于旋转油门阈值，并且没有加速和减速
            if (turn && this.getCurrentThrottle() < (double) this.getAcInfo().pivotTurnThrottle && !localThrottleUp && !super.throttleDown) {
                // 设置本地油门上升状态为true
                localThrottleUp = true;
                // 加速倍增
                throttleUpDown *= 2.0F;
            }

            // 如果本地油门上升
            if (localThrottleUp) {
                // 设置油门为当前油门
                float f = throttleUpDown;

                // 如果骑乘的实体不为空，调整油门
                if (this.getRidingEntity() != null) {
                    double mx = this.getRidingEntity().motionX;
                    double mz = this.getRidingEntity().motionZ;
                    // 基于骑乘实体的速度调整油门
                    f = throttleUpDown * MathHelper.sqrt_double(mx * mx + mz * mz) * this.getAcInfo().throttleUpDownOnEntity;
                }

                // 如果允许倒车并且油门向后，则递减后退油门
                if (this.getAcInfo().enableBack && super.throttleBack > 0.0F) {
                    super.throttleBack = (float) ((double) super.throttleBack - 0.01D * (double) f);
                } else {
                    // 否则，设置后退油门为0
                    super.throttleBack = 0.0F;
                    // 如果当前油门小于1，则增加油门
                    if (this.getCurrentThrottle() < 1.0D) {
                        this.addCurrentThrottle(0.01D * (double) f);
                    } else {
                        // 否则，设置油门为最大值1
                        this.setCurrentThrottle(1.0D);
                    }
                }
            }
            // 如果本地油门下降
            else if (super.throttleDown) {
                // 如果当前油门大于0，则递减油门
                if (this.getCurrentThrottle() > 0.0D) {
                    this.addCurrentThrottle(-0.01D * (double) throttleUpDown);
                } else {
                    // 否则，设置油门为0
                    this.setCurrentThrottle(0.0D);
                    // 如果允许倒车，则增加后退油门
                    if (this.getAcInfo().enableBack) {
                        super.throttleBack = (float) ((double) super.throttleBack + 0.0025D * (double) throttleUpDown);
                        // 限制后退油门不超过0.6
                        if (super.throttleBack > 0.6F) {
                            super.throttleBack = 0.6F;
                        }
                    }
                }
            }
            // 如果启用了自动油门降低，并且当前油门大于0，则逐步降低油门
            else if (super.cs_planeAutoThrottleDown && this.getCurrentThrottle() > 0.0D) {
                this.addCurrentThrottle(-0.005D * (double) throttleUpDown);
                // 如果油门低于0，则设置为0
                if (this.getCurrentThrottle() <= 0.0D) {
                    this.setCurrentThrottle(0.0D);
                }
            }
        }
    }


    protected void onUpdate_Particle() {
        if (super.worldObj.isRemote) {
            this.onUpdate_ParticleLandingGear();
            this.onUpdate_ParticleNozzle();
        }

    }

    protected void onUpdate_Particle2() {
        if (super.worldObj.isRemote) {
            if ((double) this.getHP() < (double) this.getMaxHP() * 0.5D) {
                if (this.getPlaneInfo() != null) {
                    int rotorNum = this.getPlaneInfo().rotorList.size();

                    if (super.isFirstDamageSmoke) {
                        super.prevDamageSmokePos = new Vec3[rotorNum + 1];
                    }

                    float yaw = this.getRotYaw();
                    float pitch = this.getRotPitch();
                    float roll = this.getRotRoll();
                    boolean spawnSmoke = true;

                    int px;
                    for (px = 0; px < rotorNum; ++px) {
                        if ((double) this.getHP() >= (double) this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                            int rotor_pos = (int) (((double) this.getHP() / (double) this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                            if (rotor_pos > 0 && super.rand.nextInt(rotor_pos) > 0) {
                                spawnSmoke = false;
                            }
                        }

                        Vec3 var16 = ((MCP_PlaneInfo.Rotor) this.getPlaneInfo().rotorList.get(px)).pos;
                        Vec3 py = MCH_Lib.RotVec3(var16, -yaw, -pitch, -roll);
                        double x = super.posX + py.xCoord;
                        double y = super.posY + py.yCoord;
                        double z = super.posZ + py.zCoord;
                        this.onUpdate_Particle2SpawnSmoke(px, x, y, z, 1.0F, spawnSmoke);
                    }

                    spawnSmoke = true;
                    if ((double) this.getHP() >= (double) this.getMaxHP() * 0.2D && this.getMaxHP() > 0) {
                        px = (int) (((double) this.getHP() / (double) this.getMaxHP() - 0.2D) / 0.3D * 15.0D);
                        if (px > 0 && super.rand.nextInt(px) > 0) {
                            spawnSmoke = false;
                        }
                    }

                    double var15 = super.posX;
                    double var17 = super.posY;
                    double pz = super.posZ;
                    if (this.getSeatInfo(0) != null && this.getSeatInfo(0).pos != null) {
                        Vec3 pos = MCH_Lib.RotVec3(0.0D, this.getSeatInfo(0).pos.yCoord, -2.0D, -yaw, -pitch, -roll);
                        var15 += pos.xCoord;
                        var17 += pos.yCoord;
                        pz += pos.zCoord;
                    }

                    this.onUpdate_Particle2SpawnSmoke(rotorNum, var15, var17, pz, rotorNum == 0 ? 2.0F : 1.0F, spawnSmoke);
                    super.isFirstDamageSmoke = false;
                }
            }
        }
    }

    public void onUpdate_Particle2SpawnSmoke(int ri, double x, double y, double z, float size, boolean spawnSmoke) {
        if (super.isFirstDamageSmoke || super.prevDamageSmokePos[ri] == null) {
            super.prevDamageSmokePos[ri] = Vec3.createVectorHelper(x, y, z);
        }

        Vec3 prev = super.prevDamageSmokePos[ri];
        double dx = x - prev.xCoord;
        double dy = y - prev.yCoord;
        double dz = z - prev.zCoord;
        int num = (int) ((double) MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz) / 0.3D) + 1;

        for (int i = 0; i < num; ++i) {
            float c = 0.2F + super.rand.nextFloat() * 0.3F;
            MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", prev.xCoord + (x - prev.xCoord) * (double) i / 3.0D, prev.yCoord + (y - prev.yCoord) * (double) i / 3.0D, prev.zCoord + (z - prev.zCoord) * (double) i / 3.0D);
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
        double d = super.motionX * super.motionX + super.motionZ * super.motionZ;
        if (d > 0.01D) {
            int x = MathHelper.floor_double(super.posX + 0.5D);
            int y = MathHelper.floor_double(super.posY - 0.5D);
            int z = MathHelper.floor_double(super.posZ + 0.5D);
            MCH_ParticlesUtil.spawnParticleTileCrack(super.worldObj, x, y, z, super.posX + ((double) super.rand.nextFloat() - 0.5D) * (double) super.width, super.boundingBox.minY + 0.1D, super.posZ + ((double) super.rand.nextFloat() - 0.5D) * (double) super.width, -super.motionX * 4.0D, 1.5D, -super.motionZ * 4.0D);
        }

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

                for (Object o : this.getAcInfo().particleSplashs) {
                    MCH_AircraftInfo.ParticleSplash p = (MCH_AircraftInfo.ParticleSplash) o;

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

    public void onUpdate_ParticleNozzle() {
        if (this.planeInfo != null && this.planeInfo.haveNozzle()) {
            if (this.getCurrentThrottle() > 0.10000000149011612D) {
                float yaw = this.getRotYaw();
                float pitch = this.getRotPitch();
                float roll = this.getRotRoll();
                Vec3 nozzleRot = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -yaw - 180.0F, pitch - this.getNozzleRotation(), roll);

                for (Object o : this.planeInfo.nozzles) {
                    MCH_AircraftInfo.DrawnPart nozzle = (MCH_AircraftInfo.DrawnPart) o;
                    if ((double) super.rand.nextFloat() <= this.getCurrentThrottle() * 1.5D) {
                        Vec3 nozzlePos = MCH_Lib.RotVec3(nozzle.pos, -yaw, -pitch, -roll);
                        double x = super.posX + nozzlePos.xCoord + nozzleRot.xCoord;
                        double y = super.posY + nozzlePos.yCoord + nozzleRot.yCoord;
                        double z = super.posZ + nozzlePos.zCoord + nozzleRot.zCoord;
                        float a = 0.7F;
                        if (W_WorldFunc.getBlockId(super.worldObj, (int) (x + nozzleRot.xCoord * 3.0D), (int) (y + nozzleRot.yCoord * 3.0D), (int) (z + nozzleRot.zCoord * 3.0D)) != 0) {
                            a = 2.0F;
                        }

                        MCH_ParticleParam prm = new MCH_ParticleParam(super.worldObj, "smoke", x, y, z, nozzleRot.xCoord + (double) ((super.rand.nextFloat() - 0.5F) * a), nozzleRot.yCoord, nozzleRot.zCoord + (double) ((super.rand.nextFloat() - 0.5F) * a), 5.0F * this.getAcInfo().particlesScale);
                        MCH_ParticlesUtil.spawnParticle(prm);
                    }
                }

            }
        }
    }

    public void destroyAircraft(DamageSource source) {
        super.destroyAircraft(source);
        byte inv = 1;
        if (this.getRotRoll() >= 0.0F) {
            if (this.getRotRoll() > 90.0F) {
                inv = -1;
            }
        } else if (this.getRotRoll() > -90.0F) {
            inv = -1;
        }

        super.rotDestroyedRoll = (0.5F + super.rand.nextFloat()) * (float) inv;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean wdgWorldBorderClientSeam(double[] state, float yaw, float delta) {
        if (!super.wdgWorldBorderClientSeam(state, yaw, delta)) return false;
        // A packet gap must not extrapolate the pre-crossing flight direction.
        this.pilotInterpolation = null;
        return true;
    }

    protected void onUpdate_Client() {
        if (this.getRiddenByEntity() != null && W_Lib.isClientPlayer(this.getRiddenByEntity())) {
            this.getRiddenByEntity().rotationPitch = this.getRiddenByEntity().prevRotationPitch;
        }

        boolean smoothFlight = W_Lib.isClientPlayer(this.getDirectRiddenByEntity())
                && !MCH_MOD.proxy.isSinglePlayer() && this.isPilotedFixedWingAirborne();
        if (smoothFlight) {
            if (this.pilotInterpolation == null) this.pilotInterpolation = new MCP_PlaneInterpolation();
        } else {
            this.pilotInterpolation = null;
        }
        if (this.pilotInterpolation != null && this.pilotInterpolation.step(
                this.aircraftX - this.posX, this.aircraftY - this.posY, this.aircraftZ - this.posZ,
                this.aircraftPosRotInc, this.getMaxSpeed())) {
            this.setPosition(this.posX + this.pilotInterpolation.x, this.posY + this.pilotInterpolation.y,
                    this.posZ + this.pilotInterpolation.z);
            if (this.aircraftPosRotInc > 0) {
                this.setRotation(this.getRotYaw(), this.getRotPitch());
                --this.aircraftPosRotInc;
            }
        } else if (super.aircraftPosRotInc > 0) {
            this.applyServerPositionAndRotation();
        } else {
            this.setPosition(super.posX + super.motionX, super.posY + super.motionY, super.posZ + super.motionZ);
            if (!this.isDestroyed() && this.isNearGroundForFrontBlockCheck()) {
                super.motionX *= 0.95D;
                super.motionZ *= 0.95D;
                this.applyOnGroundPitch(0.95F);
            }

            if (this.isInWater()) {
                super.motionX *= 0.99D;
                super.motionZ *= 0.99D;
            }
        }

        // Position packets in 1.7.10 do not carry the server's ground-contact flag.
        this.clientFixedWingGrounded = this.usesPilotedFixedWingFlight() && this.hasGroundBelow(0.0D, 0.0D, RUNWAY_TOLERANCE);
        if (clientFixedWingGrounded && W_Lib.isClientPlayer(this.getRiddenByEntity())
                && (hasBlockImmediatelyInFrontOfEntityBox() || (getThrottle() == 0 && !hasLevelRunwayAhead()))) {
            setCurrentThrottle(0.0D);
        }

        if (this.isDestroyed()) {
            if (MCH_Lib.getBlockIdY(this, 3, -3) == 0) {
                if (MathHelper.abs(this.getRotPitch()) < 10.0F) {
                    this.setRotPitch(this.getRotPitch() + super.rotDestroyedPitch);
                }

                float roll = MathHelper.abs(this.getRotRoll());
                if (roll < 45.0F || roll > 135.0F) {
                    this.setRotRoll(this.getRotRoll() + super.rotDestroyedRoll);
                }
            } else if (MathHelper.abs(this.getRotPitch()) > 20.0F) {
                this.setRotPitch(this.getRotPitch() * 0.99F);
            }
        }

        this.getRiddenByEntity();

        this.updateSound();
        this.onUpdate_Particle();
        this.onUpdate_Particle2();
        this.onUpdate_ParticleSplash();
        this.onUpdate_ParticleSandCloud(true);
        this.updateCamera(super.posX, super.posY, super.posZ);
    }

    private void redirectFlightMomentum(double noseAngle, double blend) {
        double yaw = Math.toRadians(this.getRotYaw());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double forward = super.motionX * forwardX + super.motionZ * forwardZ;
        double alongNose = forward * Math.cos(noseAngle) + super.motionY * Math.sin(noseAngle);
        float speedFactor = MCH_AircraftControlMath.planeFlightSpeedFactor(
                forward + blend * (alongNose - forward), this.getMaxSpeed());

        if (blend > 0.0D && alongNose > 0.0D) {
            double step = MCH_AircraftControlMath.planePitchStep(forward, super.motionY, noseAngle, blend);
            double sin = Math.sin(step);
            double cos = Math.cos(step);
            double change = forward * (cos - 1.0D) - super.motionY * sin;
            super.motionX += change * forwardX;
            super.motionZ += change * forwardZ;
            super.motionY = forward * sin + super.motionY * cos;
        }

        // Yaw becomes ambiguous as the nose passes through vertical.
        double slip = (super.motionX * forwardZ - super.motionZ * forwardX) * 0.12D * speedFactor;
        slip *= 1.0D - blend;
        super.motionX -= slip * forwardZ;
        super.motionZ += slip * forwardX;
        super.motionY += (1.0D - blend) * MCH_AircraftControlMath.planeLiftAdjustment(
                speedFactor, this.getRotRoll(), this.getCurrentThrottle());
    }

    static boolean isLevelRunway(double height, double reference) {
        return Math.abs(height - reference) <= RUNWAY_TOLERANCE + TERRAIN_CONTACT_MARGIN;
    }

    static double forwardComponent(double x, double z, double yawRadians) {
        return z * Math.cos(yawRadians) - x * Math.sin(yawRadians);
    }

    static boolean readyForTakeoff(double distance, double forwardSpeed, float yawChange, boolean blocked) {
        return !blocked && distance >= 8.0D && forwardSpeed >= 0.2D
            && Math.abs(MathHelper.wrapAngleTo180_float(yawChange)) <= 15.0F;
    }

    private void onUpdate_Server() {
        boolean pilotedFixedWing = this.usesPilotedFixedWingFlight();
        double initialVerticalSpeed = super.motionY;
        // Leaving the seat must not release stored thrust when the taxi restrictions end.
        if ((taxiing || landingShip != null) && getDirectRiddenByEntity() == null) {
            if (landingShip != null) motionX = motionZ = 0;
            setCurrentThrottle(0.0D);
            setThrottle(0.0D);
            throttleBack = 0.0F;
        }
        taxiing = pilotedFixedWing && (super.onGround || (taxiing ? hasTaxiGround(0, 0)
            : super.motionY == 0.0D && hasGroundBelow(0, 0, RUNWAY_TOLERANCE)));
        if (!taxiing) runwayDistance = 0.0D;
        boolean airborneFixedWing = pilotedFixedWing && !taxiing;
        double noseAngle = -Math.toRadians(this.getRotPitch());
        double pitchBlend = airborneFixedWing ? MCH_AircraftControlMath.planePitchBlend(noseAngle) : 0.0D;
        double prevMotion = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
        boolean frontBlocked = hasBlockImmediatelyInFrontOfEntityBox();
        double yaw = Math.toRadians(getRotYaw());
        double forwardSpeed = taxiing ? forwardComponent(motionX, motionZ, yaw) : 0.0D;
        boolean clearedForTakeoff = taxiing && readyForTakeoff(runwayDistance, forwardSpeed,
                getRotYaw() - runwayYaw, frontBlocked);
        boolean runwayBlocked = taxiing && !clearedForTakeoff && (frontBlocked || !hasLevelRunwayAhead());
        if (runwayBlocked) {
            setCurrentThrottle(0.0D);
            setThrottle(0.0D);
        }
        double dp = 0.0D;
        if (this.canFloatWater()) {
            dp = this.getWaterDepth();
        }

        boolean levelOff = super.isGunnerMode;
        if (dp == 0.0D) {
            // 如果是目标无人机，并且有足够的燃料且没有被摧毁，则执行以下代码
            if (this.isTargetDrone() && this.canUseFuel() && !this.isDestroyed()) {

                // 获取无人机当前位置3个单位向下、40个单位向前的方块
                Block throttle = MCH_Lib.getBlockY(this, 3, -100, true);

                // 如果方块不为空且不是空气方块（即存在某个物体）
                if (throttle != null && !W_Block.isEqual(throttle, Blocks.air)) {

                    // 如果没有找到目标方块，或者目标方块是空气方块，则执行下面的代码
                    throttle = MCH_Lib.getBlockY(this, 3, -5, true);

                    // 如果目标方块为空或是空气方块，进行自动驾驶的旋转和俯仰调整
                    if (throttle == null || W_Block.isEqual(throttle, Blocks.air)) {

                        // 根据自动驾驶旋转量调整航向（Yaw）
                        this.setRotYaw(this.getRotYaw() + this.getAcInfo().autoPilotRot * 2.0F);

                        // 如果俯仰角度大于-20度，则逐渐减小俯仰角度
                        if (this.getRotPitch() > -20.0F) {
                            this.setRotPitch(this.getRotPitch() - 0.5F);
                        }
                    }
                } else {
                    // 如果没有遇到障碍物，则按照自动驾驶的旋转量调整航向（Yaw）
                    this.setRotYaw(this.getRotYaw() + this.getAcInfo().autoPilotRot * 1.0F);

                    // 自动调整俯仰角度，使其逐渐减小
                    this.setRotPitch(this.getRotPitch() * 0.95F);

                    // 如果可以收起起落架，则执行收起起落架的操作
                    if (this.canFoldLandingGear()) {
                        this.foldLandingGear();
                    }

                    // 标记为平稳飞行状态
                    levelOff = true;
                }
            }


            if (!levelOff) {
                super.motionY += 0.04D + (double) this.getEffectiveAircraftGravity(this.isInWater());
                super.motionY += -0.047D * (1.0D - this.getCurrentThrottle());
            } else {
                super.motionY *= 0.8D;
            }
        } else {
            this.setRotPitch(this.getRotPitch() * 0.8F, "getWaterDepth != 0");
            if (MathHelper.abs(this.getRotRoll()) < 40.0F) {
                this.setRotRoll(this.getRotRoll() * 0.9F);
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

        // 计算油门1的值，当前油门除以10
        // Smoothly reduce current throttle while a block is directly in front
        if (frontBlocked && !taxiing) {
            double ct = this.getCurrentThrottle() - 0.08D;
            if (ct < 0.0D) {
                ct = 0.0D;
            }
            this.setCurrentThrottle(ct);
        }

        // 计算油门1的值，当前油门除以10
        float throttle1 = (float)(this.getCurrentThrottle() / 10.0D);
        Vec3 v;

        // 如果喷嘴的旋转角度大于0.001F
        if (this.getNozzleRotation() > 0.001F) {
            // 根据喷嘴旋转角度调整飞机俯仰角度
            this.setRotPitch(this.getRotPitch() * 0.95F);
            // 根据航向角和俯仰角计算方向向量
            v = MCH_Lib.Rot2Vec3(this.getRotYaw(), this.getRotPitch() - this.getNozzleRotation());
            // 如果喷嘴旋转角度大于等于90度，缩小x和z方向的速度
            if (this.getNozzleRotation() >= 90.0F) {
                v.xCoord *= 0.800000011920929D;
                v.zCoord *= 0.800000011920929D;
            }
        } else {
            // 否则，计算默认的方向向量，俯仰角度减去10度
            v = MCH_Lib.Rot2Vec3(this.getRotYaw(), this.getRotPitch() - 10.0F);
        }

        // 如果没有达到平稳飞行状态
        if (!levelOff) {
            // 如果喷嘴旋转角度小于等于0.01F，根据油门调整垂直方向上的速度
            if (this.getNozzleRotation() <= 0.01F) {
                if (airborneFixedWing) {
                    this.redirectFlightMomentum(noseAngle, pitchBlend);
                    if (pitchBlend > 0.0D) {
                        // Fade out the cruise pitch offset so thrust cannot reverse at the top of a loop.
                        v = MCH_Lib.Rot2Vec3(this.getRotYaw(), this.getRotPitch() - 10.0F * (float)(1.0D - pitchBlend));
                    }
                }
                super.motionY += v.yCoord * throttle1 * (0.5D + 0.5D * pitchBlend);
            } else {
                super.motionY += v.yCoord * (double) throttle1 / 8.0D;
            }
        }

        if (worldObj.getTotalWorldTime() - runwayTick > 1 && !MCH_WeaponGuidanceSystem.isEntityOnGround(this, 15)) {
            if (this.canFoldLandingGear()) {
                this.foldLandingGear();
            }
        }

        // 判断是否可以在地面移动
        boolean canMove = true;
        if (!this.getAcInfo().canMoveOnGround && !airborneFixedWing) {
            // 获取地面方块信息，判断是否可以移动
            Block motion = MCH_Lib.getBlockY(this, 3, -2, false);
            // 如果方块不是水或者空气方块，设置canMove为false，表示不能移动
            if (!W_Block.isEqual(motion, W_Block.getWater()) && !W_Block.isEqual(motion, Blocks.air) && !W_Block.isEqual(motion, Blocks.flowing_water)) {
                canMove = false;
            }
        }

        // 如果可以移动，则更新水平速度
        // 如果可以移动，则更新水平速度
        if (canMove) {
            // 如果启用了倒车功能，并且油门向后，则根据油门倒退
            if (this.getAcInfo().enableBack && super.throttleBack > 0.0F) {
                super.motionX -= v.xCoord * (double) super.throttleBack;
                super.motionZ -= v.zCoord * (double) super.throttleBack;
            } else {
                // 否则，根据油门前进
                super.motionX += v.xCoord * (double) throttle1;
                super.motionZ += v.zCoord * (double) throttle1;
            }

            // 顶着前方障碍物时，额外衰减水平速度，避免“蓄力弹出”
            if (frontBlocked) {
                super.motionX *= 0.75D;
                super.motionZ *= 0.75D;
            }
        }

        // 对垂直速度进行衰减
        super.motionY *= 0.95D + 0.025D * pitchBlend * this.getCurrentThrottle();
        // 根据飞行器的运动系数衰减水平速度
        super.motionX *= this.getAcInfo().motionFactor;
        super.motionZ *= this.getAcInfo().motionFactor;

        // 计算当前水平速度的大小
        double motion1 = Math.sqrt(super.motionX * super.motionX + super.motionZ * super.motionZ);
        // 获取最大速度限制
        float speedLimit = this.getMaxSpeed();
        if (pitchBlend > 0.0D) {
            double speed = Math.hypot(motion1, super.motionY);
            if (speed > speedLimit && speed > 0.0D) {
                double scale = 1.0D + pitchBlend * (speedLimit / speed - 1.0D);
                super.motionX *= scale;
                super.motionY *= scale;
                super.motionZ *= scale;
                motion1 *= scale;
            }
        }
        // 如果当前速度超过最大速度限制，按最大速度比例缩小水平速度
        if (motion1 > (double) speedLimit) {
            super.motionX *= (double) speedLimit / motion1;
            super.motionZ *= (double) speedLimit / motion1;
            motion1 = speedLimit;
        }

        // 如果当前速度大于上一帧的速度，并且当前速度小于最大速度限制，逐步增加速度
        if (motion1 > prevMotion && super.currentSpeed < (double) speedLimit) {
            super.currentSpeed += ((double) speedLimit - super.currentSpeed) / 35.0D;
            if (super.currentSpeed > (double) speedLimit) {
                super.currentSpeed = (double) speedLimit;
            }
        } else {
            // 否则逐步减少速度，保持最低速度0.07
            super.currentSpeed -= (super.currentSpeed - 0.07D) / 35.0D;
            if (super.currentSpeed < 0.07D) {
                super.currentSpeed = 0.07D;
            }
        }

        // 如果飞行器在地面或距离地面较近，则缩减水平速度，应用地面俯仰角度
        if (this.isNearGroundForFrontBlockCheck()) {
            super.motionX *= this.getAcInfo().motionFactor;
            super.motionZ *= this.getAcInfo().motionFactor;
            // 如果俯仰角度小于40度，则根据地面状态调整俯仰角度
            if (MathHelper.abs(this.getRotPitch()) < 40.0F) {
                this.applyOnGroundPitch(0.8F);
            }
        }

        int vtol = getVtolMode();
        if (vtol != 0 && !isDestroyed()) {
            boolean grounded = super.onGround || onRunway(0, 0);
            if (grounded) {
                // The ship supplies deck motion. Hold the wheels while the nozzles rotate
                // so spooling up during the transition can't launch the jet off the bow.
                super.motionX = super.motionZ = 0;
                if (vtol == 1) super.motionY = Math.min(super.motionY, -0.001D);
            }
            if (vtol == 2 && getDirectRiddenByEntity() instanceof EntityPlayer && canUseFuel() && !this.isInWater()) {
                super.motionX *= 0.94D;
                super.motionZ *= 0.94D;
                // Give a level pilot a small trim band around hover, damping existing vertical momentum.
                if (getCurrentThrottle() >= 0.74D && getCurrentThrottle() <= 0.76D
                        && Math.abs(getRotPitch()) <= 10 && Math.abs(getRotRoll()) <= 10) {
                    super.motionY = Math.abs(initialVerticalSpeed) < 0.002D ? 0 : initialVerticalSpeed * 0.8D;
                    if (grounded) super.motionY = -0.001D;
                }
            }
        }
        if (taxiing && !clearedForTakeoff) {
            // Downward contact keeps vanilla step handling active across slabs and paths.
            super.motionY = Math.min(super.motionY, -0.08D);
        }
        double startX = super.posX;
        double startY = super.posY;
        double startZ = super.posZ;
        double requestedX = super.motionX;
        double requestedZ = super.motionZ;
        double requestedY = super.motionY;
        if (clearedForTakeoff && requestedY > 0.0D) {
            // Clear the path lip on rotation. Once airborne the plane loses step assistance.
            // Keep the engine's vertical speed and let normal collision checks limit travel.
            double lip = Math.ceil(boundingBox.minY) - boundingBox.minY;
            if (lip <= RUNWAY_TOLERANCE) requestedY = Math.max(requestedY, lip);
        }
        this.movePlane(requestedX, requestedY, requestedZ, clearedForTakeoff);
        if (taxiing) {
            double forward = forwardComponent(posX - startX, posZ - startZ, yaw);
            // Vertical collision is resolved before horizontal travel, so onGround can lag a deck exit.
            if (clearedForTakeoff && ((requestedY > 0 && posY > startY && !onGround) || !hasTaxiGround(0, 0))) {
                onGround = false;
                taxiing = false;
                runwayDistance = 0;
            } else if (runwayBlocked || (isCollidedHorizontally && posY <= startY) || forward < 0.05D
                    || !isLevelRunway(boundingBox.minY, runwayHeight)
                    || Math.abs(MathHelper.wrapAngleTo180_float(getRotYaw() - runwayYaw)) > 15.0F) {
                runwayDistance = 0;
                runwayHeight = boundingBox.minY;
                runwayYaw = getRotYaw();
            } else {
                runwayDistance += forward;
            }
        }
        if (MCH_Config.DebugLog && pilotedFixedWing && this.getCurrentThrottle() >= 0.95D
                && this.getCountOnUpdate() - this.lastFlightCatchTraceTick >= 20) {
            double requestedSq = requestedX * requestedX + requestedY * requestedY + requestedZ * requestedZ;
            double movedX = super.posX - startX;
            double movedY = super.posY - startY;
            double movedZ = super.posZ - startZ;
            if (requestedSq >= 0.01D && movedX * movedX + movedY * movedY + movedZ * movedZ < requestedSq * 0.25D) {
                this.lastFlightCatchTraceTick = this.getCountOnUpdate();
                MCH_Lib.DbgTrace(super.worldObj,
                        "event=plane_motion_blocked entity=%d pos=(%.2f,%.2f,%.2f) requested=(%.3f,%.3f,%.3f) moved=(%.3f,%.3f,%.3f) ground=%s frontBlocked=%s collided=%s",
                        this.getEntityId(), super.posX, super.posY, super.posZ, requestedX, requestedY, requestedZ,
                        movedX, movedY, movedZ, super.onGround, frontBlocked, super.isCollided);
            }
        }

        // 更新旋转角度
        this.setRotation(this.getRotYaw(), this.getRotPitch());
        // 更新方块信息
        this.onUpdate_updateBlock();

        // 如果骑乘的实体存在并且已经死亡，则解除骑乘
        if (this.getRiddenByEntity() != null && this.getRiddenByEntity().isDead) {
            this.unmountEntity();
            super.riddenByEntity = null;
        }


    }

    public float getMaxSpeed() {
        float f = 0.0F;
        if (this.partWing != null && this.getPlaneInfo().isVariableSweepWing) {
            f = (this.getPlaneInfo().sweepWingSpeed - this.getPlaneInfo().speed) * this.partWing.getFactor();
        } else if (super.partHatch != null && this.getPlaneInfo().isVariableSweepWing) {
            f = (this.getPlaneInfo().sweepWingSpeed - this.getPlaneInfo().speed) * super.partHatch.getFactor();
        }

        return this.getPlaneInfo().speed + f;
    }

    public float getSoundVolume() {
        return this.getAcInfo() != null && this.getAcInfo().throttleUpDown <= 0.0F ? 0.0F : this.soundVolume * 0.7F;
    }

    public void updateSound() {
        float target = (float) this.getCurrentThrottle();
        if (this.getRiddenByEntity() != null && (super.partCanopy == null || this.getCanopyRotation() < 1.0F)) {
            target += 0.1F;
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
        return (float) (0.6D + this.getCurrentThrottle() * 0.4D);
    }

    public String getDefaultSoundName() {
        return "plane";
    }

    public void updateParts(int stat) {
        super.updateParts(stat);
        if (!this.isDestroyed()) {
            MCH_Parts[] parts = new MCH_Parts[]{this.partNozzle, this.partWing};
            MCH_Parts[] arr$ = parts;
            int len$ = parts.length;

            for (int i$ = 0; i$ < len$; ++i$) {
                MCH_Parts p = arr$[i$];
                if (p != null) {
                    p.updateStatusClient(stat);
                    p.update();
                }
            }

            if (!super.worldObj.isRemote && this.partWing != null && this.getPlaneInfo().isVariableSweepWing && this.partWing.isON() && this.getCurrentThrottle() >= 0.20000000298023224D && (this.getCurrentThrottle() < 0.5D || MCH_Lib.getBlockIdY(this, 1, -10) != 0)) {
                this.partWing.setStatusServer(false);
            }

        }
    }

    public float getUnfoldLandingGearThrottle() {
        return 0.7F;
    }

    public boolean canSwitchVtol() {
        if (this.planeInfo != null && this.planeInfo.isEnableVtol && this.partNozzle != null && !this.isDestroyed()) {
            if (this.getModeSwitchCooldown() > 0) {
                return false;
            } else if (this.getVtolMode() == 1) {
                return false;
            } else if (MathHelper.abs(MathHelper.wrapAngleTo180_float(this.getRotRoll())) > 30.0F) {
                return false;
            } else if (super.onGround && this.planeInfo.isDefaultVtol) {
                return false;
            } else {
                this.setModeSwitchCooldown(20);
                return true;
            }
        } else {
            return false;
        }
    }

    public boolean getNozzleStat() {
        return this.partNozzle != null && this.partNozzle.getStatus();
    }

    public int getVtolMode() {
        return !this.getNozzleStat() ? (this.getNozzleRotation() <= 0.005F ? 0 : 1) : (this.getNozzleRotation() >= 89.995F ? 2 : 1);
    }

    public float getNozzleRotation() {
        return this.partNozzle != null ? this.partNozzle.rotation : 0.0F;
    }

    public float getPrevNozzleRotation() {
        return this.partNozzle != null ? this.partNozzle.prevRotation : 0.0F;
    }

    public void switchVtolMode(boolean mode) {
        if (this.partNozzle != null) {
            if (this.planeInfo.isDefaultVtol && super.onGround && !mode) {
                return;
            }

            // The gunner autopilot holds altitude and ignores throttle input.
            if (this.isGunnerMode) this.switchGunnerMode(false);
            if (!super.worldObj.isRemote) {
                this.partNozzle.setStatusServer(mode);
            }

            if (this.getRiddenByEntity() != null && !this.getRiddenByEntity().isDead) {
                this.getRiddenByEntity().rotationPitch = this.getRiddenByEntity().prevRotationPitch = 0.0F;
            }
        }

    }

    protected MCH_Parts createNozzle(MCP_PlaneInfo info) {
        MCH_Parts nozzle = null;
        if (info.haveNozzle() || info.haveRotor() || info.isEnableVtol) {
            nozzle = new MCH_Parts(this, 1, 31, "Nozzle");
            nozzle.rotationMax = 90.0F;
            nozzle.rotationInv = 1.5F;
            nozzle.soundStartSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
            nozzle.soundEndSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
            nozzle.soundStartSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
            nozzle.soundEndSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
            nozzle.soundSwitching.setPrm("plane_cv", 1.0F, 0.5F);
            if (info.isDefaultVtol) {
                nozzle.forceSwitch(true);
            }
        }

        return nozzle;
    }

    protected MCH_Parts createWing(MCP_PlaneInfo info) {
        MCH_Parts wing = null;
        if (this.planeInfo.haveWing()) {
            wing = new MCH_Parts(this, 3, 31, "Wing");
            wing.rotationMax = 90.0F;
            wing.rotationInv = 2.5F;
            wing.soundStartSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
            wing.soundEndSwichOn.setPrm("plane_cc", 1.0F, 0.5F);
            wing.soundStartSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
            wing.soundEndSwichOff.setPrm("plane_cc", 1.0F, 0.5F);
        }

        return wing;
    }

    public boolean usesCargoHatchControl() {
        return this.getPlaneInfo() != null && "c5m".equalsIgnoreCase(this.getPlaneInfo().name);
    }

    @Override
    protected boolean canLoadCargoRack() {
        if (!this.usesCargoHatchControl()) return true;
        // The C-5M content animates its cargo doors using the wing part.
        MCH_Parts doors = this.getPlaneInfo().haveHatch() ? this.partHatch : this.partWing;
        return doors != null && doors.isON();
    }

    public boolean canUseWing() {
        return this.usesCargoHatchControl() || this.partWing == null || (this.getPlaneInfo().isVariableSweepWing ? (!(this.getCurrentThrottle() < 0.2D) || this.partWing.isOFF()) : this.partWing.isOFF());
    }

    public boolean canFoldWing() {
        if (this.partWing != null && this.getModeSwitchCooldown() <= 0) {
            if (this.usesCargoHatchControl()) return this.partWing.isOFF();
            if (!this.getPlaneInfo().isEnableManualWingControl) return false;
            if (this.getPlaneInfo().isVariableSweepWing) {
                if (!super.onGround && MCH_Lib.getBlockIdY(this, 3, -20) == 0) {
                    if (this.getCurrentThrottle() < 0.699999988079071D) {
                        return false;
                    }
                } else if (this.getCurrentThrottle() > 0.10000000149011612D) {
                    return false;
                }
            } else {
                if (!super.onGround && MCH_Lib.getBlockIdY(this, 3, -3) == 0) {
                    return false;
                }

                if (this.getCurrentThrottle() > 0.009999999776482582D) {
                    return false;
                }
            }

            return this.partWing.isOFF();
        } else {
            return false;
        }
    }

    public boolean canUnfoldWing() {
        return this.partWing != null && this.getModeSwitchCooldown() <= 0 && this.partWing.isON()
            && (this.usesCargoHatchControl() || this.getPlaneInfo().isEnableManualWingControl);
    }

    public void foldWing(boolean fold) {
        if (fold ? this.canFoldWing() : this.canUnfoldWing()) {
            this.partWing.setStatusServer(fold);
            this.setModeSwitchCooldown(20);
        }
    }

    public float getWingRotation() {
        return this.partWing != null ? this.partWing.rotation : 0.0F;
    }

    public float getPrevWingRotation() {
        return this.partWing != null ? this.partWing.prevRotation : 0.0F;
    }

    private void updateExhaustFlameRotation(float partialTicks) {
        this.prevRotationExhaustFlameY = this.rotationExhaustFlameY;
        float key = 0.0F;
        if (this.moveLeft && !this.moveRight) key = -1.0F;
        if (this.moveRight && !this.moveLeft) key =  1.0F;
        float target = key;
        float follow = 0.1F * partialTicks;
        if (follow > 1.0F) follow = 1.0F;
        this.rotationExhaustFlameY += (target - this.rotationExhaustFlameY) * follow;
        if (this.rotationExhaustFlameY >  1.0F) this.rotationExhaustFlameY =  1.0F;
        if (this.rotationExhaustFlameY < -1.0F) this.rotationExhaustFlameY = -1.0F;
        this.prevRotationExhaustFlameX = this.rotationExhaustFlameX;
        this.prevRotationExhaustFlameZ = this.rotationExhaustFlameZ;
    }

    public static class ExhaustAnimState {
        final int[] frame;
        final int[] tick;
        ExhaustAnimState(int n) {
            this.frame = new int[n];
            this.tick = new int[n];
        }
    }

}
