package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_PlayerViewHandler;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_PacketNotifyTVMissileEntity;
import mcheli.network.packets.PacketLaserGuidanceTargeting;
import mcheli.network.packets.PacketLaserStateSync;
import mcheli.tank.MCH_EntityTank;
import mcheli.wrapper.W_Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponTvMissile extends MCH_WeaponBase {

    private static final int ACTIVE_LASER_SYNC_INTERVAL_TICKS = 2;

    public MCH_LaserGuidanceSystem guidanceSystem;
    protected MCH_EntityTvMissile lastShotTvMissile;
    protected Entity lastShotEntity;
    protected boolean isTVGuided;

    public MCH_WeaponTvMissile(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
        super(w, v, yaw, pitch, nm, wi);
        super.power = 32;
        super.acceleration = 2.0F;
        super.explosionPower = 4;
        super.interval = -100;

        super.numMode = 2;
        this.lastShotEntity = null;
        this.lastShotTvMissile = null;
        this.isTVGuided = false;

        if (getInfo().laserGuidance) {
            this.guidanceSystem = new MCH_LaserGuidanceSystem();
            guidanceSystem.worldObj = w;
            guidanceSystem.hasLaserGuidancePod = wi.hasLaserGuidancePod;
            guidanceSystem.lockEntity = wi.lockEntity;
            guidanceSystem.cameraFollowLockEntity = wi.cameraFollowLockEntity;
            guidanceSystem.cameraFollowStrength = wi.cameraFollowStrength;
            guidanceSystem.sendToServer = true;
            if (w.isRemote) {
                initGuidanceSystemClient();
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public void initGuidanceSystemClient() {
        guidanceSystem.user = Minecraft.getMinecraft().thePlayer;
    }

    @Override
    public MCH_LaserGuidanceSystem getGuidanceSystem() {
        return this.guidanceSystem;
    }

    public void update(int countWait) {
        super.update(countWait);

        if (!super.worldObj.isRemote) {
            if (this.isTVGuided && super.tick <= 9) {
                if (super.tick % 3 == 0 && this.lastShotTvMissile != null && !this.lastShotTvMissile.isDead && this.lastShotEntity != null && !this.lastShotEntity.isDead) {
                    MCH_PacketNotifyTVMissileEntity.send(
                        W_Entity.getEntityId(this.lastShotEntity),
                        W_Entity.getEntityId(this.lastShotTvMissile),
                        W_Entity.getEntityId(this.lastShotTvMissile.shootingEntity)
                    );
                }

                if (super.tick == 9) {
                    this.lastShotEntity = null;
                    this.lastShotTvMissile = null;
                }
            }

        }

    }

    public boolean shot(MCH_WeaponParam prm) {
        float yaw, pitch;
        if (getInfo().enableOffAxis) {
            yaw = prm.user.rotationYaw + super.fixRotationYaw;
            pitch = prm.user.rotationPitch + super.fixRotationPitch;
        } else {
            yaw = prm.entity.rotationYaw + super.fixRotationYaw;
            pitch = prm.entity.rotationPitch + super.fixRotationPitch;
        }
        if (prm.entity instanceof MCH_EntityTank) {
            MCH_EntityTank tank = (MCH_EntityTank) prm.entity;
            yaw += prm.randYaw;
            pitch += prm.randPitch;
            int wid = tank.getCurrentWeaponID(prm.user);
            MCH_AircraftInfo.Weapon w = tank.getAcInfo().getWeaponById(wid);
            float minPitch = w == null ? tank.getAcInfo().minRotationPitch : w.minPitch;
            float maxPitch = w == null ? tank.getAcInfo().maxRotationPitch : w.maxPitch;
            float playerYaw = MathHelper.wrapAngleTo180_float(tank.getRotYaw() - yaw);
            float playerPitch = tank.getRotPitch() * MathHelper.cos((float) (playerYaw * Math.PI / 180.0D))
                + -tank.getRotRoll() * MathHelper.sin((float) (playerYaw * Math.PI / 180.0D));
            float playerYawRel = MathHelper.wrapAngleTo180_float(yaw - tank.getRotYaw());
            float yawLimit = (w == null ? 360F : w.maxYaw);
            float relativeYaw = MCH_Lib.RNG(playerYawRel, -yawLimit, yawLimit);
            yaw = MathHelper.wrapAngleTo180_float(tank.getRotYaw() + relativeYaw);
            if(fixRotationPitch == 0) {
                pitch = MCH_Lib.RNG(pitch, playerPitch + minPitch, playerPitch + maxPitch);
            }
            pitch = MCH_Lib.RNG(pitch, -90.0F, 90.0F);
        }
        if(!worldObj.isRemote) {
            // Runtime mode:
            // mode=0 -> TV guidance
            // mode=1 -> laser guidance when configured, otherwise fixed-mode manual TV guidance
            // Non-laser TV weapons in existing content packs commonly use FixMode=1.
            // Keep those on manual camera guidance; only mode 1 with LaserGuidance is laser-guided.
            this.isTVGuided = prm.option1 == 0 || !getInfo().laserGuidance;
            if (this.isTVGuided && prm.entity instanceof MCH_EntityAircraft && prm.user instanceof EntityPlayer) {
                pitch = MCH_EntityTvMissile.clampManualPitch(pitch);
            }
            Vec3 direction = MCH_Lib._Rot2Vec3(yaw, pitch, 0.0F);
            float acr = super.acceleration;
            if (prm.option1 != 0) {
                acr = (float) ((double) acr * 1.5D);
            }

            MCH_EntityTvMissile e = new MCH_EntityTvMissile(super.worldObj, prm.posX, prm.posY, prm.posZ,
                direction.xCoord, direction.yCoord, direction.zCoord, yaw, pitch, acr);
            e.setInfoByName(super.name);
            e.setTVMissile(isTVGuided);
            e.setParameterFromWeapon(this, prm.entity, prm.user);
            if (!super.worldObj.spawnEntityInWorld(e)) {
                return false;
            }
            this.lastShotEntity = prm.entity;
            this.lastShotTvMissile = e;
            if (this.isTVGuided && prm.entity instanceof MCH_EntityAircraft) {
                ((MCH_EntityAircraft) prm.entity).setTVMissile(e);
            }
            this.playSound(prm.entity);
        } else {
            super.optionParameter2 = 0;
            super.optionParameter1 = this.getCurrentMode();
            MCH_PlayerViewHandler.applyRecoil(getInfo().getRecoilPitch(), getInfo().getRecoilYaw(), getInfo().recoilRecoverFactor);
            spawnMuzzleFlash(worldObj, prm, getInfo(), yaw, pitch, prm.muzzleFlashPosX, prm.muzzleFlashPosY, prm.muzzleFlashPosZ);
        }
        return true;
    }

    @Override
    public boolean lock(MCH_WeaponParam prm) {
        if (super.worldObj.isRemote) {
            if (guidanceSystem != null) {
                // mode 0 = TV guide, mode 1 = laser/terminal attack
                this.guidanceSystem.targeting = this.getCurrentMode() == 1;
                this.guidanceSystem.update();
                if (this.guidanceSystem.targeting && this.guidanceSystem.targetConfirmed && prm != null && prm.user != null) {
                    this.publishAircraftLaserState(prm.user, true, this.guidanceSystem.targetPosX, this.guidanceSystem.targetPosY, this.guidanceSystem.targetPosZ);
                } else if (prm != null && prm.user != null) {
                    this.publishAircraftLaserState(prm.user, false, 0.0D, 0.0D, 0.0D);
                }
            }
        }
        return false;
    }

    @Override
    public void onUnlock(MCH_WeaponParam prm) {
        if (super.worldObj.isRemote) {
            if (guidanceSystem != null) {
                this.guidanceSystem.targeting = false;
                if (prm != null && prm.user != null) {
                    this.publishAircraftLaserState(prm.user, false, 0.0D, 0.0D, 0.0D);
                }
                if (super.tick % 3 == 0) {
                    MCH_MOD.getPacketHandler().sendToServer(new PacketLaserGuidanceTargeting(false, 0, 0, 0));
                }
            }
        }
    }

    private void publishAircraftLaserState(Entity user, boolean active, double x, double y, double z) {
        if (user == null || user.worldObj == null) {
            return;
        }
        long now = user.worldObj.getTotalWorldTime();
        int ownerId = user.getEntityId();
        long sequence = MCH_LaserStateStore.updateClientStateForNetwork(ownerId, MCH_LaserStateStore.SOURCE_AIRCRAFT,
            x, y, z, active, now, ACTIVE_LASER_SYNC_INTERVAL_TICKS);
        if (sequence == MCH_LaserStateStore.NO_NETWORK_UPDATE) {
            return;
        }
        MCH_MOD.getPacketHandler().sendToServer(
            new PacketLaserStateSync(MCH_LaserStateStore.SOURCE_AIRCRAFT, sequence, active, x, y, z, ownerId)
        );
    }
}
