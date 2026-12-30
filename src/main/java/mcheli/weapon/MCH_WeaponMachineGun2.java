package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Lib;
import mcheli.MCH_FMURUtil;
import mcheli.MCH_MOD;
import mcheli.MCH_PlayerViewHandler;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.network.packets.PacketLaserGuidanceTargeting;
import mcheli.tank.MCH_EntityTank;
import mcheli.aircraft.MCH_EntityAircraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class MCH_WeaponMachineGun2 extends MCH_WeaponBase {

    public MCH_LaserGuidanceSystem guidanceSystem;

    public MCH_WeaponMachineGun2(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
        super(w, v, yaw, pitch, nm, wi);
        super.power = 16;
        super.acceleration = 4.0F;
        super.explosionPower = 1;
        super.numMode = 2;
        if (getInfo().laserGuidance) {
            this.guidanceSystem = new MCH_LaserGuidanceSystem();
            guidanceSystem.worldObj = w;
            guidanceSystem.hasLaserGuidancePod = wi.hasLaserGuidancePod;
            guidanceSystem.lockEntity = wi.lockEntity;
            guidanceSystem.cameraFollowLockEntity = wi.cameraFollowLockEntity;
            guidanceSystem.cameraFollowStrength = wi.cameraFollowStrength;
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

    public void modifyParameters() {
        if (super.explosionPower == 0) {
            super.numMode = 0;
        }

    }

    public String getName() {
        return super.getName() + (this.getCurrentMode() == 0 ? "" : " [HE]");
    }

    public boolean shot(MCH_WeaponParam prm) {
        float yaw, pitch;
        if (prm.entity instanceof MCH_EntityTank && !(this.onTurret && prm.user instanceof EntityPlayer)) {
            MCH_EntityTank tank = (MCH_EntityTank) prm.entity;
            if (getInfo().enableOffAxis) {
                yaw = prm.user.rotationYaw + super.fixRotationYaw;
                pitch = prm.user.rotationPitch + super.fixRotationPitch;
            } else {
                yaw = prm.entity.rotationYaw + super.fixRotationYaw;
                pitch = prm.entity.rotationPitch + super.fixRotationPitch;
            }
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
            pitch = MCH_Lib.RNG(pitch, playerPitch + minPitch, playerPitch + maxPitch);
            pitch = MCH_Lib.RNG(pitch, -90.0F, 90.0F);
        } else {
            yaw = prm.rotYaw;
            pitch = prm.rotPitch;
        }
        if (!super.worldObj.isRemote) {
            if (!getInfo().fmurBullet.isEmpty()) {
                if (!MCH_FMURUtil.spawnMountedBullet(this, prm, yaw, pitch)) return false;
                this.playMachineGunSound(prm);
                return true;
            }
            int rounds = Math.min(getInfo().roundsPerShot, Math.max(1, prm.roundsFired));
            prm.roundsFired = 0;
            for (int i = 0; i < rounds; ++i) {
                float shotYaw = yaw, shotPitch = pitch;
                if (getInfo().roundsPerShot > 1) {
                    shotYaw += (rand.nextFloat() - 0.5F) * getInfo().accuracy;
                    shotPitch += (rand.nextFloat() - 0.5F) * getInfo().accuracy;
                }
                double tX = -MathHelper.sin(shotYaw / 180.0F * 3.1415927F) * MathHelper.cos(shotPitch / 180.0F * 3.1415927F);
                double tZ = MathHelper.cos(shotYaw / 180.0F * 3.1415927F) * MathHelper.cos(shotPitch / 180.0F * 3.1415927F);
                double tY = -MathHelper.sin(shotPitch / 180.0F * 3.1415927F);
                MCH_EntityBullet e = new MCH_EntityBullet(super.worldObj, prm.posX, prm.posY, prm.posZ, tX, tY, tZ, shotYaw, shotPitch, super.acceleration);
                e.setAirburstDist(this.airburstDist);
                e.setInfoByName(super.name);
                e.setParameterFromWeapon(this, prm.entity, prm.user);
                e.spaaInterceptRound = (prm.option2 & OPTION_FLAG_MISSILE_MODE) != 0
                    && prm.entity instanceof MCH_EntityTank
                    && ((MCH_EntityTank)prm.entity).supportsMissileMode(prm.user, getInfo());
                if (this.getInfo().modeNum < 2) {
                    e.explosionPower = super.explosionPower;
                } else {
                    e.explosionPower = prm.option1 == 0 ? -super.explosionPower : super.explosionPower;
                }

                advanceGunRound(e, prm.entity);
                if (super.worldObj.spawnEntityInWorld(e)) ++prm.roundsFired;
            }
            if (prm.roundsFired == 0) return false;
        } else {
            super.optionParameter1 = this.getCurrentMode();
            super.optionParameter2 &= ~OPTION_FLAG_MISSILE_MODE;
            if (prm.entity instanceof MCH_EntityTank && MCH_EntityAircraft.isMissileMode(prm.entity, prm.user)) {
                super.optionParameter2 |= OPTION_FLAG_MISSILE_MODE;
            }
            MCH_PlayerViewHandler.applyRecoil(getInfo().getRecoilPitch(), getInfo().getRecoilYaw(), getInfo().recoilRecoverFactor);
            spawnMuzzleFlash(worldObj, prm, getInfo(), yaw, pitch, prm.muzzleFlashPosX, prm.muzzleFlashPosY, prm.muzzleFlashPosZ);
        }
        this.playMachineGunSound(prm);

        return true;
    }

    @Override
    public boolean lock(MCH_WeaponParam prm) {
        if (super.worldObj.isRemote) {
            if (guidanceSystem != null) {
                this.guidanceSystem.targeting = true;
                this.guidanceSystem.update();
            }
        }
        return false;
    }

    @Override
    public void onUnlock(MCH_WeaponParam prm) {
        if (super.worldObj.isRemote) {
            if (guidanceSystem != null) {
                this.guidanceSystem.targeting = false;
//                if (super.tick % 3 == 0) {
//                    MCH_MOD.getPacketHandler().sendToServer(new PacketLaserGuidanceTargeting(false, 0, 0, 0));
//                }
            }
        }
    }
}
