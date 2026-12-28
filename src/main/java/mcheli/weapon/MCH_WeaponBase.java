package mcheli.weapon;

import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.ship.MCH_EntityShip;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_MOD;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public abstract class MCH_WeaponBase {

    protected static final Random rand = new Random();
    public final World worldObj;
    public final Vec3 position;
    public Vec3 muzzleFlashPosition;
    public final float fixRotationYaw;
    public final float fixRotationPitch;
    public final String name;
    public final MCH_WeaponInfo weaponInfo;
    public int chemYield;
    public String displayName;
    public int power;
    public float acceleration;
    public int explosionPower;
    public int explosionPowerInWater;
    public String explosionType;
    public int nukeYield;
    public int interval;
    public int numMode;
    public int lockTime;
    public int piercing;
    public int heatCount;
    public MCH_Cartridge cartridge;
    public boolean onTurret;
    public MCH_EntityAircraft aircraft;
    public int tick;
    public int optionParameter1;
    public int optionParameter2;
    public boolean canPlaySound;
    public int airburstDist = 0;
    public List<MCH_EntityBaseBullet> shootBullets = new ArrayList<>();
    private int currentMode;
    /** Server-only cadence per mounted barrel; failed shots do not consume a belt position. */
    public int fmurShotsSinceTracer;


    public MCH_WeaponBase(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
        this.worldObj = w;
        this.position = v;
        this.fixRotationYaw = yaw;
        this.fixRotationPitch = pitch;
        this.name = nm;
        this.weaponInfo = wi;
        this.displayName = wi != null ? wi.displayName : "";
        this.power = 0;
        this.acceleration = 0.0F;
        this.explosionPower = 0;
        this.explosionPowerInWater = 0;
        // The GLTD can be created without its optional a10gau8 content definition.
        this.explosionType = wi != null ? wi.explosionType : "";
        this.nukeYield = wi != null ? wi.nukeYield : 0;
        this.chemYield = wi != null ? wi.chemYield : 0;
        this.interval = 1;
        this.numMode = 0;
        this.lockTime = 0;
        this.heatCount = 0;
        this.cartridge = null;
        this.tick = 0;
        this.optionParameter1 = 0;
        this.optionParameter2 = 0;
        this.setCurrentMode(0);
        this.canPlaySound = true;
    }

    public MCH_WeaponInfo getInfo() {
        return this.weaponInfo;
    }

    public String getName() {
        return this.displayName + (this.weaponInfo != null ? this.weaponInfo.getRangeDisplaySuffix() : "");
    }

    public abstract boolean shot(MCH_WeaponParam var1);

    public boolean lock(MCH_WeaponParam prm) {
        return false;
    }

    public void onUnlock(MCH_WeaponParam prm) {
    }

    public void setLockChecker(MCH_IEntityLockChecker checker) {
    }

    public int getLockCount() {
        return 0;
    }

    public int getLockCountMax() {
        return 0;
    }

    public void setLockCountMax(int n) {
    }

    public final int getNumAmmoMax() {
        return this.getInfo().round;
    }

    public int getCurrentMode() {
        return this.getInfo() != null && this.getInfo().fixMode > 0 ? this.getInfo().fixMode : this.currentMode;
    }

    public void setCurrentMode(int currentMode) {
        this.currentMode = currentMode;
    }

    public final int getAllAmmoNum() {
        return this.getInfo().maxAmmo;
    }

    public final int getReloadCount() {
        return this.getInfo().reloadTime;
    }

    public final MCH_SightType getSightType() {
        return this.getInfo().sight;
    }

    public MCH_IGuidanceSystem getGuidanceSystem() {
        return null;
    }

    public void update(int countWait) {
        if (countWait != 0) {
            ++this.tick;
        }

    }

    public boolean isCooldownCountReloadTime() {
        return false;
    }

    public void modifyCommonParameters() {
        this.modifyParameters();

    }

    public void modifyParameters() {
    }

    public boolean switchMode() {
        if (this.getInfo() != null && this.getInfo().fixMode > 0) {
            return false;
        } else {
            int beforeMode = this.getCurrentMode();
            if (this.numMode > 0) {
                this.setCurrentMode((this.getCurrentMode() + 1) % this.numMode);
            } else {
                this.setCurrentMode(0);
            }

            if (beforeMode != this.getCurrentMode()) {
                this.onSwitchMode();
            }

            return beforeMode != this.getCurrentMode();
        }
    }

    public void onSwitchMode() {
    }

    public boolean use(MCH_WeaponParam prm) {
        Vec3 v = this.getShotPos(prm.entity);
        prm.posX += v.xCoord;
        prm.posY += v.yCoord;
        prm.posZ += v.zCoord;
        Vec3 v1 = hasShipBarrel(prm.entity) ? v : this.getMuzzleFlashPos(prm.entity);
        prm.muzzleFlashPosX += v1.xCoord;
        prm.muzzleFlashPosY += v1.yCoord;
        prm.muzzleFlashPosZ += v1.zCoord;

        if (this.shot(prm)) {
            this.tick = 0;
            return true;
        } else {
            return false;
        }
    }

    public Vec3 getShotPos(Entity entity) {
        if (hasShipBarrel(entity)) {
            MCH_EntityShip ship = (MCH_EntityShip) entity;
            MCH_WeaponSet mount = ship.getWeaponByName(name);
            if (mount != null) {
                // The pivot rotates with the hull. Only the tube beyond it follows the gunner.
                Vec3 pivot = MCH_Lib.RotVec3(position, -ship.getRotYaw(), -ship.getRotPitch(), -ship.getRotRoll());
                return shipMuzzle(pivot, getInfo().shipBarrelLength,
                    ship.getRotYaw() + mount.rotationYaw + fixRotationYaw,
                    ship.getRotPitch() + mount.rotationPitch + fixRotationPitch);
            }
        }
        if (entity instanceof MCH_EntityAircraft && this.onTurret) {
            return ((MCH_EntityAircraft) entity).calcOnTurretPos(this.position);
        } else {
            Vec3 v = Vec3.createVectorHelper(this.position.xCoord, this.position.yCoord, this.position.zCoord);
            float roll = entity instanceof MCH_EntityAircraft ? ((MCH_EntityAircraft) entity).getRotRoll() : 0.0F;
            return MCH_Lib.RotVec3(v, -entity.rotationYaw, -entity.rotationPitch, -roll);
        }
    }

    private boolean hasShipBarrel(Entity entity) {
        return entity instanceof MCH_EntityShip && getInfo() != null && getInfo().shipBarrelLength > 0;
    }

    static Vec3 shipMuzzle(Vec3 pivot, float length, float yaw, float pitch) {
        Vec3 tube = MCH_Lib.RotVec3(0, 0, length, -yaw, -pitch);
        return pivot.addVector(tube.xCoord, tube.yCoord, tube.zCoord);
    }

    protected void advanceGunRound(MCH_EntityBullet bullet, Entity source) {
        // Standard guns clear their mounting point with a half step. Measured barrels already end at the muzzle.
        if (hasShipBarrel(source)) return;
        bullet.posX += bullet.motionX * 0.5D;
        bullet.posY += bullet.motionY * 0.5D;
        bullet.posZ += bullet.motionZ * 0.5D;
    }

    public Vec3 getMuzzleFlashPos(Entity entity) {
        Vec3 muzzlePos = this.muzzleFlashPosition != null ? this.muzzleFlashPosition : this.position;
        if (muzzlePos == null) {
            return Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        }
        if (entity instanceof MCH_EntityAircraft && this.onTurret) {
            return ((MCH_EntityAircraft) entity).calcOnTurretPos(muzzlePos);
        } else {
            Vec3 v = Vec3.createVectorHelper(muzzlePos.xCoord, muzzlePos.yCoord, muzzlePos.zCoord);
            float roll = entity instanceof MCH_EntityAircraft ? ((MCH_EntityAircraft) entity).getRotRoll() : 0.0F;
            return MCH_Lib.RotVec3(v, -entity.rotationYaw, -entity.rotationPitch, -roll);
        }
    }

    protected void playMachineGunSound(MCH_WeaponParam prm) {
        if (!this.canPlaySound) return;
        Entity source = prm.entity;
        MCH_WeaponInfo info = this.getInfo();
        if (!(source instanceof MCH_EntityAircraft) || !(prm.user instanceof EntityPlayer) || info.delay > 4
            || (!source.worldObj.isRemote && !(prm.user instanceof EntityPlayerMP))) {
            this.playSound(source);
            return;
        }

        // The operator already predicts recoil and flash. Waiting for S29 batches the sound
        // behind chunk traffic. Keep the vanilla broadcast origin and radius for everyone else.
        String sound = W_MOD.DOMAIN + ":" + info.soundFileName;
        float volume = info.soundVolume;
        float pitch = info.soundPitch * (1.0F - info.soundPitchRandom) + rand.nextFloat() * info.soundPitchRandom;
        if (source.worldObj.isRemote) {
            source.worldObj.playSound(source.posX, source.posY, source.posZ, sound, volume, pitch, false);
        } else {
            EntityPlayerMP operator = (EntityPlayerMP)prm.user;
            operator.mcServer.getConfigurationManager().sendToAllNearExcept(operator,
                source.posX, source.posY, source.posZ, 16.0D * Math.max(1.0F, volume), source.dimension,
                new S29PacketSoundEffect(sound, source.posX, source.posY, source.posZ, volume, pitch));
        }
    }

    public void playSound(Entity e) {
        this.playSound(e, this.getInfo().soundFileName);
    }

    public void playSound(Entity e, String snd) {
        if (!e.worldObj.isRemote && this.canPlaySound && this.getInfo() != null) {
            float prnd = this.getInfo().soundPitchRandom;
            W_WorldFunc.MOD_playSoundEffect(this.worldObj, e.posX, e.posY, e.posZ, snd, this.getInfo().soundVolume, this.getInfo().soundPitch * (1.0F - prnd) + rand.nextFloat() * prnd);
        }

    }

    public void playSoundClient(Entity e, float volume, float pitch) {
        if (e.worldObj.isRemote && this.getInfo() != null) {
            W_McClient.MOD_playSoundFX(this.getInfo().soundFileName, volume, pitch);
        }
    }

    public double getLandInDistance(MCH_WeaponParam prm) {
        if (this.weaponInfo == null) {
            return -1.0D;
        } else if (this.weaponInfo.gravity >= 0.0F) {
            return -1.0D;
        } else {
            Vec3 v = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -prm.rotYaw, -prm.rotPitch, -prm.rotRoll);
            double s = Math.sqrt(v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord);
            double acc = this.acceleration < 4.0F ? (double) this.acceleration : 4.0D;
            double accFac = (double) this.acceleration / acc;
            double my = v.yCoord * (double) this.acceleration / s;
            if (my <= 0.0D) {
                return -1.0D;
            } else {
                double mx = v.xCoord * (double) this.acceleration / s;
                double mz = v.zCoord * (double) this.acceleration / s;
                double ls = my / (double) this.weaponInfo.gravity;
                double gravity = (double) this.weaponInfo.gravity * accFac;
                double spx;
                if (ls < -12.0D) {
                    spx = ls / -12.0D;
                    mx *= spx;
                    my *= spx;
                    mz *= spx;
                    gravity *= spx * spx * 0.95D;
                }

                spx = prm.posX;
                double spy = prm.posY + 3.0D;
                double spz = prm.posZ;
                Vec3 vs = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
                Vec3 ve = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);

                for (int i = 0; i < 50; ++i) {
                    vs.xCoord = spx;
                    vs.yCoord = spy;
                    vs.zCoord = spz;
                    ve.xCoord = spx + mx;
                    ve.yCoord = spy + my;
                    ve.zCoord = spz + mz;
                    MovingObjectPosition mop = this.worldObj.rayTraceBlocks(vs, ve);
                    double dx;
                    double dz;
                    if (mop != null && mop.typeOfHit == MovingObjectType.BLOCK) {
                        dx = (double) mop.blockX - prm.posX;
                        dz = (double) mop.blockZ - prm.posZ;
                        return Math.sqrt(dx * dx + dz * dz);
                    }

                    my += gravity;
                    spx += mx;
                    spy += my;
                    spz += mz;
                    if (spy < prm.posY) {
                        dx = spx - prm.posX;
                        dz = spz - prm.posZ;
                        return Math.sqrt(dx * dx + dz * dz);
                    }
                }

                return -1.0D;
            }
        }
    }

    public Vec3 getPredictedImpactPoint(MCH_WeaponParam prm) {
        if (this.weaponInfo == null) {
            return null;
        }
        Vec3 v = MCH_Lib.RotVec3(0.0D, 0.0D, 1.0D, -prm.rotYaw, -prm.rotPitch, -prm.rotRoll);
        double s = Math.sqrt(v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord);
        if (s <= 1.0E-7D) {
            return null;
        }
        double acceleration = this.acceleration;
        if (this.weaponInfo.speedDependsAircraft && prm.entity instanceof MCH_EntityAircraft) {
            Entity ac = prm.entity;
            acceleration += Math.sqrt(ac.motionX * ac.motionX + ac.motionY * ac.motionY + ac.motionZ * ac.motionZ);
        }
        double speed = acceleration < 4.0D ? acceleration : 4.0D;
        boolean bomb = "bomb".equalsIgnoreCase(this.weaponInfo.type);
        if (bomb ? prm.entity == null : speed <= 1.0E-7D) {
            return null;
        }
        double accelerationFactor = 1.0D;
        if (this.weaponInfo.type != null && this.weaponInfo.type.equalsIgnoreCase("rocket") && acceleration > 4.0D) {
            accelerationFactor = acceleration / 4.0D;
        }
        // A released bomb inherits aircraft motion instead of launching along the sight.
        double motionX = bomb ? prm.entity.motionX : v.xCoord * speed / s;
        double motionY = bomb ? prm.entity.motionY : v.yCoord * speed / s;
        double motionZ = bomb ? prm.entity.motionZ : v.zCoord * speed / s;
        double posX = prm.posX;
        double posY = prm.posY;
        double posZ = prm.posZ;
        Vec3 from = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        Vec3 to = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 240; ++i) {
            if (bomb && i > 0) {
                motionX *= 0.999D;
                motionZ *= 0.999D;
            }
            // Bomb physics updates velocity before the first movement. Preserve the existing rocket sampling order.
            if (bomb || i > 0) {
                int speedTick = bomb ? i + 1 : i - 1;
                double currentSpeed = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
                if (currentSpeed > 1.0E-7D) {
                    double dirX = motionX / currentSpeed;
                    double dirY = motionY / currentSpeed;
                    double dirZ = motionZ / currentSpeed;
                    if (speedTick > this.weaponInfo.speedFactorStartTick && speedTick < this.weaponInfo.speedFactorEndTick) {
                        motionX += dirX * this.weaponInfo.speedFactor;
                        motionY += dirY * this.weaponInfo.speedFactor;
                        motionZ += dirZ * this.weaponInfo.speedFactor;
                    }
                    motionX -= dirX * this.weaponInfo.dragInAir;
                    motionZ -= dirZ * this.weaponInfo.dragInAir;
                }
                motionY += this.weaponInfo.gravity;
            }
            double nextX = posX + motionX * accelerationFactor;
            double nextY = posY + motionY * accelerationFactor;
            double nextZ = posZ + motionZ * accelerationFactor;
            from.xCoord = posX;
            from.yCoord = posY;
            from.zCoord = posZ;
            to.xCoord = nextX;
            to.yCoord = nextY;
            to.zCoord = nextZ;
            MovingObjectPosition mop = this.worldObj.rayTraceBlocks(from, to);
            if (mop != null && mop.typeOfHit == MovingObjectType.BLOCK) {
                if (mop.hitVec != null) {
                    return Vec3.createVectorHelper(mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord);
                }
                return Vec3.createVectorHelper(mop.blockX + 0.5D, mop.blockY + 0.5D, mop.blockZ + 0.5D);
            }
            posX = nextX;
            posY = nextY;
            posZ = nextZ;
            if (posY < -4.0D) {
                return null;
            }
        }
        return null;
    }

    public void setAirburstDist(int dist) {
        this.airburstDist = dist;
    }

    public static void spawnMuzzleFlash(World w, MCH_WeaponParam prm, MCH_WeaponInfo info, float yaw, float pitch, double posX, double posY, double posZ) {
        if (prm.entity != null && w.isRemote) {
            double dirX = -MathHelper.sin(yaw / 180.0F * (float) Math.PI) * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
            double dirY = -MathHelper.sin(pitch / 180.0F * (float) Math.PI);
            double dirZ = MathHelper.cos(yaw / 180.0F * (float) Math.PI) * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
            Vec3 direction = Vec3.createVectorHelper(-dirX, -dirY, -dirZ);
            if (prm.entity instanceof MCH_EntityAircraft) {
                ((MCH_EntityAircraft)prm.entity).spawnParticleMuzzleFlash(w, info, posX, posY, posZ, direction);
            }
        }
    }
}
