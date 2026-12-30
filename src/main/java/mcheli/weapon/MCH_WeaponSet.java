package mcheli.weapon;

import mcheli.MCH_Lib;
import mcheli.MCH_Math;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.mob.MCH_EntityGunner;
import mcheli.ship.MCH_EntityShip;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_EntityPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.Random;

public class MCH_WeaponSet {

    private static final int WAIT_CLEAR_USED_COUNT = 4;
    private static final float TICKS_PER_SECOND = 20.0F;
    private static final float TURRET_PITCH_RATIO = 0.67F;
    private static Random rand = new Random();
    private final String name;
    public MCH_WeaponBase[] weapons;
    public float rotationYaw;
    public float rotationPitch;
    public float prevRotationYaw;
    public float prevRotationPitch;
    public float defaultRotationYaw;
    public float rotationTurretYaw;
    public float rotBay;
    public float prevRotBay;
    public MCH_WeaponSet.Recoil[] recoilBuf;
    private MCH_WeaponSet heatOwner = this;
    public int currentHeat;
    public int cooldownSpeed;
    public int countWait;
    public int countReloadWait;

    public int soundWait;
    public float rotBarrelSpd;
    public float rotBarrel;
    public float prevRotBarrel;
    protected int numAmmo;
    protected int numRestAllAmmo;
    protected int[] lastUsedCount;
    private int currentWeaponIndex;
    private int lastUsedOptionParameter1;
    private int lastUsedOptionParameter2;
    private boolean dataLinkMode;
    private volatile Entity pendingServerUseUser;
    private int pendingServerUseOption1;
    private int pendingServerUseOption2;
    private MCH_GPSPosition pendingServerGpsTarget;
    private boolean pendingServerRepeat;


    public MCH_WeaponSet(MCH_WeaponBase[] weapon) {
        this.lastUsedOptionParameter1 = 0;
        this.lastUsedOptionParameter2 = 0;
        this.dataLinkMode = false;
        this.pendingServerUseUser = null;
        this.pendingServerUseOption1 = 0;
        this.pendingServerUseOption2 = 0;
        this.pendingServerGpsTarget = null;
        this.name = weapon[0].name;
        this.weapons = weapon;
        shareClientLaserDesignator();
        this.currentWeaponIndex = 0;
        this.countWait = 0;
        this.countReloadWait = 0;
        this.lastUsedCount = new int[weapon.length];
        this.rotationYaw = 0.0F;
        this.prevRotationYaw = 0.0F;
        this.rotationPitch = 0.0F;
        this.prevRotationPitch = 0.0F;
        this.setAmmoNum(0);
        this.setRestAllAmmoNum(0);
        this.currentHeat = 0;
        this.soundWait = 0;
        this.cooldownSpeed = 1;
        this.rotBarrelSpd = 0.0F;
        this.rotBarrel = 0.0F;
        this.prevRotBarrel = 0.0F;
        this.recoilBuf = new MCH_WeaponSet.Recoil[weapon.length];

        for (int i = 0; i < this.recoilBuf.length; ++i) {
            this.recoilBuf[i] = new MCH_WeaponSet.Recoil(weapon[i].getInfo().recoilBufCount, weapon[i].getInfo().recoilBufCountSpeed);
        }

        this.defaultRotationYaw = 0.0F;
    }

    public MCH_WeaponSet(MCH_WeaponBase weapon) {
        this(new MCH_WeaponBase[]{weapon});
    }

    private void shareClientLaserDesignator() {
        MCH_WeaponBase first = this.weapons[0];
        if (this.weapons.length < 2 || !(first.getGuidanceSystem() instanceof MCH_LaserGuidanceSystem)
                || !first.worldObj.isRemote) {
            return;
        }
        MCH_LaserGuidanceSystem designator = (MCH_LaserGuidanceSystem) first.getGuidanceSystem();
        // Firing advances the hardpoint index while the operator is still designating.
        for (int i = 1; i < this.weapons.length; ++i) {
            MCH_WeaponBase weapon = this.weapons[i];
            if (weapon.getInfo() != first.getInfo()) continue;
            if (weapon instanceof MCH_WeaponASMissile) {
                ((MCH_WeaponASMissile) weapon).guidanceSystem = designator;
            } else if (weapon instanceof MCH_WeaponTvMissile) {
                ((MCH_WeaponTvMissile) weapon).guidanceSystem = designator;
            }
        }
    }

    public void shareHeatWith(MCH_WeaponSet cannon) {
        heatOwner = cannon.heatOwner;
    }

    public int getCurrentHeat() {
        return heatOwner.currentHeat;
    }

    public int getCooldownSpeed() {
        return heatOwner.cooldownSpeed;
    }

    public boolean isEqual(String s) {
        return this.name.equalsIgnoreCase(s);
    }

    public int getAmmoNum() {
        return this.numAmmo;
    }

    public void setAmmoNum(int n) {
        this.numAmmo = MathHelper.clamp_int(n, 0, this.getAmmoNumMax());
        if (getInfo().fireByRemainingAmmo) currentWeaponIndex = loadedHardpoint();
    }

    private int loadedHardpoint() {
        // Missile parts are drawn for indices [0, ammo). Fire the one that will disappear.
        return MathHelper.clamp_int(numAmmo - 1, 0, weapons.length - 1);
    }

    public int getAmmoNumMax() {
        return this.getFirstWeapon().getNumAmmoMax();
    }

    public int getRestAllAmmoNum() {
        return this.numRestAllAmmo;
    }

    public void setRestAllAmmoNum(int n) {
        int debugBefore = this.numRestAllAmmo;
        int maxReserve = Math.max(0, this.getInfo().maxAmmo - this.getAmmoNum());
        this.numRestAllAmmo = MathHelper.clamp_int(n, 0, maxReserve);
        MCH_Lib.DbgLog(this.getFirstWeapon().worldObj, "MCH_WeaponSet.setRestAllAmmoNum:%s %d->%d (%d)", new Object[]{this.getName(), Integer.valueOf(debugBefore), Integer.valueOf(this.numRestAllAmmo), Integer.valueOf(n)});
    }

    public int getAllAmmoNum() {
        return this.getFirstWeapon().getAllAmmoNum();
    }

    public void supplyRestAllAmmo() {
        this.supplyAmmo(this.getInfo().suppliedNum);
    }

    public void supplyAmmo(int amount) {
        int loaded = this.getAmmoNum();
        int reserve = this.getRestAllAmmoNum();
        int accepted = Math.min(amount, this.getAllAmmoNum() - loaded - reserve);
        if (accepted <= 0 || this.getFirstWeapon().worldObj.isRemote) return;

        // Empty magazines still need the timed reload, even when more supplies arrive mid-reload.
        int topUp = loaded > 0 ? Math.min(accepted, this.getAmmoNumMax() - loaded) : 0;
        this.setAmmoNum(loaded + topUp);
        this.setRestAllAmmoNum(reserve + accepted - topUp);
    }

    public void restoreAmmoState(int savedAmmo, int savedReserve, int savedReloadWait) {
        int ammo = Math.max(0, savedAmmo);
        int total = (int)Math.min((long)this.getAllAmmoNum(), (long)ammo + Math.max(0, savedReserve));
        this.setAmmoNum(Math.min(ammo, total));
        this.setRestAllAmmoNum(total - this.getAmmoNum());
        // Older top-offs could save a reload timer with a round already chambered.
        this.countReloadWait = this.getAmmoNum() == 0 && this.getRestAllAmmoNum() > 0
            ? Math.max(0, savedReloadWait) : 0;
    }

    public boolean isInPreparation() {
        return this.countWait < 0 || this.countReloadWait > 0;
    }

    public String getName() {
        MCH_WeaponBase w = this.getCurrentWeapon();
        return w != null ? w.getName() : "";
    }

    public boolean canUse() {
        // return this.countWait == 0;
        // Block firing during switch-delay AND during reload countdown.
        return this.countWait == 0 && this.countReloadWait == 0;
    }

    public boolean hasPendingServerUse() {
        return this.pendingServerUseUser != null;
    }

    public boolean hasPendingServerUseFor(Entity user) {
        return this.pendingServerUseUser == user;
    }

    private boolean isOneTickGun() {
        MCH_WeaponBase gun = this.getCurrentWeapon();
        return (gun instanceof MCH_WeaponMachineGun1 || gun instanceof MCH_WeaponMachineGun2)
            && gun.interval >= 0 && gun.interval <= 1;
    }

    public synchronized void queueServerUse(MCH_WeaponParam prm) {
        if (prm == null || prm.user == null) return;
        if (this.pendingServerUseUser != null) {
            // Up to two ticks of identical, already received requests. Never turn a
            // single press into held fire or replay an unbounded backlog after a stall.
            if (this.countWait == 1 && this.countReloadWait == 0 && isOneTickGun()
                && this.pendingServerUseUser == prm.user && this.pendingServerUseOption1 == prm.option1
                && this.pendingServerUseOption2 == prm.option2 && this.pendingServerGpsTarget == null
                && prm.gpsTarget == null) {
                this.pendingServerRepeat = true;
            }
            return;
        }
        this.pendingServerUseUser = prm.user;
        this.pendingServerUseOption1 = prm.option1;
        this.pendingServerUseOption2 = prm.option2;
        this.pendingServerGpsTarget = prm.gpsTarget;
    }

    public synchronized MCH_WeaponParam consumePendingServerUse(Entity shooter) {
        if (this.pendingServerUseUser == null || shooter == null) {
            return null;
        }
        MCH_WeaponParam prm = new MCH_WeaponParam();
        prm.entity = shooter;
        prm.user = this.pendingServerUseUser;
        prm.option1 = this.pendingServerUseOption1;
        prm.option2 = this.pendingServerUseOption2;
        prm.gpsTarget = this.pendingServerGpsTarget;
        prm.setPosition(shooter.posX, shooter.posY, shooter.posZ);
        if (this.pendingServerRepeat) {
            this.pendingServerRepeat = false;
        } else {
            clearPendingServerUse();
        }
        return prm;
    }

    public synchronized void clearPendingServerUse() {
        this.pendingServerRepeat = false;
        this.pendingServerUseUser = null;
        this.pendingServerUseOption1 = 0;
        this.pendingServerUseOption2 = 0;
        this.pendingServerGpsTarget = null;
    }

    public boolean isLongDelayWeapon() {
        return this.getInfo().delay > 4;
    }

    public void reload() {
        if (this.countReloadWait == 0 && this.getAmmoNum() == 0 && this.getRestAllAmmoNum() > 0 && this.getAmmoNumMax() > 0) {
            MCH_WeaponBase weapon = this.getCurrentWeapon();
            if (!weapon.worldObj.isRemote) this.countReloadWait = Math.max(1, weapon.getReloadCount());
        }
    }

    private void reloadMag() {
        int restAmmo = this.getRestAllAmmoNum();
        int nAmmo = this.getAmmoNumMax() - this.getAmmoNum();
        if (nAmmo > 0) {
            if (nAmmo > restAmmo) {
                nAmmo = restAmmo;
            }

            this.setAmmoNum(this.getAmmoNum() + nAmmo);
            this.setRestAllAmmoNum(this.getRestAllAmmoNum() - nAmmo);
        }

    }

    public void switchMode() {
        boolean isChanged = false;
        MCH_WeaponBase[] cntSwitch = this.weapons;
        int len$ = cntSwitch.length;

        for (int i$ = 0; i$ < len$; ++i$) {
            MCH_WeaponBase w = cntSwitch[i$];
            if (w != null) {
                isChanged = w.switchMode() || isChanged;
            }
        }

        if (isChanged) {
            byte var6 = 15;
            if (this.countWait >= -var6) {
                if (this.countWait > var6) {
                    this.countWait = -this.countWait;
                } else {
                    this.countWait = -var6;
                }
            }

            if (this.getCurrentWeapon().worldObj.isRemote) {
                W_McClient.DEF_playSoundFX("random.click", 1.0F, 1.0F);
            }
        }

    }

    public void onSwitchWeapon() {
        if (hasPendingServerUse() && isOneTickGun()) clearPendingServerUse();
        int cntSwitch = getCurrentWeapon().getInfo().weaponSwitchCount;
        if (this.countWait >= -cntSwitch) {
            if (this.countWait > cntSwitch) {
                this.countWait = -this.countWait;
            } else {
                this.countWait = -cntSwitch;
            }
        }

        this.currentWeaponIndex = getInfo().fireByRemainingAmmo ? loadedHardpoint() : 0;
    }

    public boolean isUsed(int index) {
        MCH_WeaponBase w = this.getFirstWeapon();
        if (w != null && index < this.lastUsedCount.length) {
            int cnt = this.lastUsedCount[index];
            return w.interval >= 4 && cnt > w.interval / 2 || cnt >= 4;
        } else {
            return false;
        }
    }

    public void update(Entity shooter, boolean canContinueReload, boolean isUsed) {
        if (this.getCurrentWeapon().getInfo() != null) {
            if (hasPendingServerUse() && isOneTickGun() && (this.countWait != 1 || this.countReloadWait != 0)) {
                clearPendingServerUse();
            }
            if (canContinueReload && this.countReloadWait > 0) {
                --this.countReloadWait;
                if (this.countReloadWait == 0 && !this.getFirstWeapon().worldObj.isRemote) {
                    this.reloadMag();
                }
            }

            for (int arr$ = 0; arr$ < this.lastUsedCount.length; ++arr$) {
                if (this.lastUsedCount[arr$] > 0) {
                    if (this.lastUsedCount[arr$] == 4) {
                        if (this.countWait == 0 && (this.getCurrentWeaponIndex() == 0 || this.getAmmoNum() == 0)) {
                            --this.lastUsedCount[arr$];
                        }
                    } else {
                        --this.lastUsedCount[arr$];
                    }
                }
            }

            if (heatOwner == this && this.currentHeat > 0) {
                if (this.currentHeat < this.getCurrentWeapon().getInfo().maxHeatCount) {
                    ++this.cooldownSpeed;
                }

                this.currentHeat -= this.cooldownSpeed / 20 + 1;
                if (this.currentHeat < 0) {
                    this.currentHeat = 0;
                }
            }

            if (this.countWait > 0) {
                --this.countWait;
            }

            if (this.countWait < 0) {
                ++this.countWait;
            }

            this.prevRotationYaw = this.rotationYaw;
            this.prevRotationPitch = this.rotationPitch;
            if (this.weapons != null && this.weapons.length > 0) {
                MCH_WeaponBase[] var8 = this.weapons;
                int len$ = var8.length;

                for (int i$ = 0; i$ < len$; ++i$) {
                    MCH_WeaponBase w = var8[i$];
                    if (w != null) {
                        // The next successful shot renews soundWait. A missed interval ends the burst once.
                        if (this.soundWait == 0) w.finishGunBurst(shooter);
                        w.update(this.countWait);
                    }
                }
            }

            if (this.soundWait > 0) {
                --this.soundWait;
            }

            if (isUsed && this.rotBarrelSpd < 75.0F) {
                this.rotBarrelSpd += (float) (25 + rand.nextInt(3));
                if (this.rotBarrelSpd > 74.0F) {
                    this.rotBarrelSpd = 74.0F;
                }
            }

            this.prevRotBarrel = this.rotBarrel;
            this.rotBarrel += this.rotBarrelSpd;
            if (this.rotBarrel >= 360.0F) {
                this.rotBarrel -= 360.0F;
                this.prevRotBarrel -= 360.0F;
            }

            if (this.rotBarrelSpd > 0.0F) {
                --this.rotBarrelSpd;
                if (this.rotBarrelSpd < 0.0F) {
                    this.rotBarrelSpd = 0.0F;
                }
            }

        }
    }

    public void updateWeapon(Entity shooter, boolean isUsed, int index) {
        MCH_WeaponBase crtWpn = this.getWeapon(index);
        float rb;
        if (isUsed && shooter.worldObj.isRemote && crtWpn != null && crtWpn.cartridge != null) {
            Vec3 r = crtWpn.getShotPos(shooter);
            rb = shooter.rotationYaw;
            float pitch = shooter.rotationPitch;
            if (shooter instanceof MCH_EntityVehicle && shooter.riddenByEntity != null) {
                ;
            }

            MCH_EntityCartridge.spawnCartridge(shooter.worldObj, crtWpn.cartridge, shooter.posX + r.xCoord, shooter.posY + r.yCoord, shooter.posZ + r.zCoord, shooter.motionX, shooter.motionY, shooter.motionZ, rb + this.rotationYaw, pitch + this.rotationPitch);
        }

        if (index < this.recoilBuf.length) {
            MCH_WeaponSet.Recoil var8 = this.recoilBuf[index];
            var8.prevRecoilBuf = var8.recoilBuf;
            if (isUsed && var8.recoilBufCount <= 0) {
                var8.recoilBufCount = var8.recoilBufCountMax;
            }

            if (var8.recoilBufCount > 0) {
                if (var8.recoilBufCountMax <= 1) {
                    var8.recoilBuf = 1.0F;
                } else if (var8.recoilBufCountMax == 2) {
                    var8.recoilBuf = var8.recoilBufCount == 2 ? 1.0F : 0.6F;
                } else {
                    if (var8.recoilBufCount > var8.recoilBufCountMax / 2) {
                        var8.recoilBufCount -= var8.recoilBufCountSpeed;
                    }

                    rb = (float) var8.recoilBufCount / (float) var8.recoilBufCountMax;
                    var8.recoilBuf = MathHelper.sin(rb * 3.1415927F);
                }

                --var8.recoilBufCount;
            } else {
                var8.recoilBuf = 0.0F;
            }
        }

    }

    public boolean lock(MCH_WeaponParam prm) {
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null && prm.entity != null) {
            setWeaponRotation(prm, crtWpn);
            return crtWpn.lock(prm);
        }
        return false;
    }

    public void onUnlock(MCH_WeaponParam prm) {
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null) {
            crtWpn.onUnlock(prm);
        }
    }

    public boolean use(MCH_WeaponParam prm) {
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null && prm.entity != null) {
            MCH_WeaponInfo info = crtWpn.getInfo();

            // Reject an out-of-range GPS shot before any weapon state or visuals are changed.
            if (info.isGPSMissile) {
                MCH_GPSPosition gpsPosition = prm.gpsTarget != null
                    ? prm.gpsTarget : MCH_GPSPosition.getForWeaponUse(prm.user);
                if (MCH_GPSPosition.isUsableTarget(gpsPosition)
                    && !MCH_GPSPosition.isWithinHorizontalRange(prm.entity, gpsPosition, info.maxLockOnRange)) {
                    if (prm.user instanceof EntityPlayer) {
                        W_EntityPlayer.addChatMessage((EntityPlayer)prm.user,
                            "GPS target is not in range. Max range is " + info.maxLockOnRange + "m.");
                    }
                    return false;
                }
            }

            boolean usesStoredAmmo = this.getAmmoNumMax() > 0 && !prm.isInfinity;
            if ((!usesStoredAmmo || this.getAmmoNum() > 0) && (info.maxHeatCount <= 0 || heatOwner.currentHeat < info.maxHeatCount)) {
                crtWpn.canPlaySound = this.soundWait == 0;
                setWeaponRotation(prm, crtWpn);
                if (info.accuracy > 0.0F && info.roundsPerShot == 1) {
                    float randYaw = rand.nextFloat() - 0.5F;
                    float randPitch = rand.nextFloat() - 0.5F;
                    prm.randYaw = randYaw * info.accuracy;
                    prm.randPitch = randPitch * info.accuracy;
                    prm.rotYaw += randYaw * info.accuracy;
                    prm.rotPitch += randPitch * info.accuracy;
                }

                prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
                prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
                int heatBeforeClientPrediction = heatOwner.currentHeat;
                int cooldownSpeedBeforeClientPrediction = heatOwner.cooldownSpeed;
                prm.roundsFired = usesStoredAmmo ? Math.min(info.roundsPerShot, this.getAmmoNum()) : info.roundsPerShot;
                if (crtWpn.use(prm)) {
                    // Predict timing and visuals locally, but keep ammo and heat unchanged until
                    // the server confirms that it accepted and spawned the projectile.
                    boolean applyShotState = prm.entity.worldObj.isRemote
                        || prm.user instanceof EntityPlayer
                        || prm.user instanceof MCH_EntityGunner;
                    if (applyShotState) {
                        if (info.maxHeatCount > 0) {
                            heatOwner.cooldownSpeed = 1;
                            heatOwner.currentHeat += crtWpn.heatCount * prm.roundsFired;
                            if (heatOwner.currentHeat >= info.maxHeatCount) {
                                heatOwner.currentHeat += 30;
                            }
                        }

                        if (info.soundDelay > 0 && this.soundWait == 0) {
                            this.soundWait = info.soundDelay;
                        }

                        this.lastUsedOptionParameter1 = crtWpn.optionParameter1;
                        this.lastUsedOptionParameter2 = crtWpn.optionParameter2;
                        this.lastUsedCount[this.currentWeaponIndex] = crtWpn.interval > 0 ? crtWpn.interval : -crtWpn.interval;
                        if (crtWpn.isCooldownCountReloadTime() && crtWpn.getReloadCount() - 10 > this.lastUsedCount[this.currentWeaponIndex]) {
                            this.lastUsedCount[this.currentWeaponIndex] = crtWpn.getReloadCount() - 10;
                        }

                        // Delay=0 still represents at most one player request per game tick.
                        this.countWait = crtWpn.interval == 0 && prm.user instanceof EntityPlayer && isOneTickGun()
                            ? 1 : crtWpn.interval;
                        this.currentWeaponIndex = (this.currentWeaponIndex + 1) % this.weapons.length;
                        if (usesStoredAmmo && !prm.entity.worldObj.isRemote) {
                            this.setAmmoNum(this.getAmmoNum() - prm.roundsFired);
                            if (this.getAmmoNum() == 0 && (!(prm.entity instanceof MCH_EntityAircraft)
                                || ((MCH_EntityAircraft) prm.entity).isStationaryForReload())) {
                                this.reload();
                            }
                        }

                        prm.result = true;
                        if (prm.entity.worldObj.isRemote) {
                            heatOwner.currentHeat = heatBeforeClientPrediction;
                            heatOwner.cooldownSpeed = cooldownSpeedBeforeClientPrediction;
                        }
                    } else {
                        if (prm.user instanceof EntityPlayer) {
                            this.lastUsedCount[this.currentWeaponIndex] = crtWpn.interval > 0 ? crtWpn.interval : -crtWpn.interval;
                            if (crtWpn.isCooldownCountReloadTime() && crtWpn.getReloadCount() - 10 > this.lastUsedCount[this.currentWeaponIndex]) {
                                this.lastUsedCount[this.currentWeaponIndex] = crtWpn.getReloadCount() - 10;
                            }
                        }
                        this.currentWeaponIndex = (this.currentWeaponIndex + 1) % this.weapons.length;
                        this.lastUsedOptionParameter1 = crtWpn.optionParameter1;
                        this.lastUsedOptionParameter2 = crtWpn.optionParameter2;
                        prm.result = true;
                    }
                }
            }
        }

        return prm.result;
    }

    public static boolean usesShipTurretAim(MCH_EntityAircraft aircraft, MCH_WeaponBase weapon) {
        if (!(aircraft instanceof MCH_EntityShip) || weapon == null) return false;
        MCH_WeaponInfo info = weapon.getInfo();
        return info != null && info.shipBarrelLength > 0 && info.isGun();
    }

    public static boolean usesGroundTurretAim(MCH_EntityAircraft ground, MCH_WeaponBase weapon) {
        if (usesShipTurretAim(ground, weapon)) return true;
        return weapon != null && weapon.onTurret
            && (weapon.getInfo().isGun() || weapon.getInfo().isTosUnguidedRocket()) && ground.hasGroundTurret();
    }

    private void setWeaponRotation(MCH_WeaponParam prm, MCH_WeaponBase weapon) {
        if (prm.user instanceof EntityPlayer && prm.entity instanceof MCH_EntityAircraft
            && usesGroundTurretAim((MCH_EntityAircraft) prm.entity, weapon)) {
            Vec3 direction = getTurretDirection((MCH_EntityAircraft) prm.entity, weapon, 1.0F);
            prm.rotYaw = aimYaw(direction);
            prm.rotPitch = aimPitch(direction);
            return;
        }
        prm.rotYaw = prm.entity.rotationYaw + this.rotationYaw + weapon.fixRotationYaw;
        prm.rotPitch = prm.entity.rotationPitch + this.rotationPitch + weapon.fixRotationPitch;
        prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
        prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
    }

    public static float slewTurretYaw(float current, float target, float base, float minYaw, float maxYaw) {
        return slewTurretYaw(current, target, base, minYaw, maxYaw, MCH_AircraftInfo.DEFAULT_TURRET_ROTATION_SPEED);
    }

    public static float slewTurretYaw(float current, float target, float base, float minYaw, float maxYaw, float degreesPerSecond) {
        float delta = MathHelper.wrapAngleTo180_float(target - current);
        if (maxYaw - minYaw < 360.0F) {
            float from = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(current - base), minYaw, maxYaw);
            float to = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(target - base), minYaw, maxYaw);
            current = base + from;
            delta = to - from;
        }
        float yawStep = degreesPerSecond / TICKS_PER_SECOND;
        return MathHelper.wrapAngleTo180_float(current + MathHelper.clamp_float(delta, -yawStep, yawStep));
    }

    public void updateGroundTurretAim(MCH_EntityAircraft ground, MCH_AircraftInfo.Weapon mount, EntityPlayer operator) {
        Vec3 local = localAim(ground, operator);
        float baseYaw = MathHelper.wrapAngleTo180_float(ground.getLastRiderYaw() - ground.getRotYaw());
        float speed = ground.getAcInfo().turretRotationSpeed;
        if (ground instanceof MCH_EntityShip) {
            // Ship stations traverse independently of the helm. Centre each arc to keep the stern wrap inside it.
            float half = (mount.maxYaw - mount.minYaw) * 0.5F;
            float centre = mount.defaultYaw + mount.minYaw + half;
            this.rotationYaw = slewTurretYaw(rotationYaw, aimYaw(local), centre, -half, half, speed);
        } else {
            this.rotationYaw = ground.getRiddenByEntity() == operator
                ? baseYaw : slewTurretYaw(this.rotationYaw, aimYaw(local), baseYaw + mount.defaultYaw, mount.minYaw, mount.maxYaw, speed);
        }
        float targetPitch = MathHelper.clamp_float(aimPitch(local), mount.minPitch, mount.maxPitch);
        float pitchStep = speed / TICKS_PER_SECOND * TURRET_PITCH_RATIO;
        this.rotationPitch += MathHelper.clamp_float(targetPitch - this.rotationPitch, -pitchStep, pitchStep);
        this.rotationTurretYaw = 0.0F;
    }

    public static float groundTurretTargetYaw(MCH_EntityAircraft ground, Entity operator) {
        return ground.getRotYaw() + aimYaw(localAim(ground, operator));
    }

    private static Vec3 localAim(MCH_EntityAircraft ground, Entity operator) {
        Vec3 look = MCH_Math.aimDirection(operator.rotationYaw, operator.rotationPitch);
        return MCH_Math.rotateWorldVecToLocal(look.xCoord, look.yCoord, look.zCoord,
            ground.getRotYaw(), ground.getRotPitch(), ground.getRotRoll());
    }

    public float getInterpolatedYaw(MCH_EntityAircraft ground, float partialTicks) {
        Entity pilot = ground.getRiddenByEntity();
        if (this.getFirstWeapon().onTurret && pilot instanceof EntityPlayer && ground.hasGroundTurret()
            && ground.getWeaponUserByWeaponName(this.name) == pilot) {
            float turretYaw = MCH_Lib.smoothRot(ground.getLastRiderYaw(), ground.prevLastRiderYaw, partialTicks);
            return MathHelper.wrapAngleTo180_float(turretYaw - ground.calcRotYaw(partialTicks));
        }
        return MCH_Lib.smoothRot(this.rotationYaw, this.prevRotationYaw, partialTicks);
    }

    public Vec3 getTurretDirection(MCH_EntityAircraft ground, MCH_WeaponBase weapon, float partialTicks) {
        float yaw = getInterpolatedYaw(ground, partialTicks) + weapon.fixRotationYaw;
        float pitch = MCH_Lib.smooth(this.rotationPitch, this.prevRotationPitch, partialTicks) + weapon.fixRotationPitch;
        Vec3 forward = MCH_Math.aimDirection(yaw, pitch);
        return MCH_Lib.RotVec3(forward, -ground.calcRotYaw(partialTicks), -ground.calcRotPitch(partialTicks), -ground.calcRotRoll(partialTicks));
    }

    private static float aimYaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.xCoord, direction.zCoord));
    }

    private static float aimPitch(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.yCoord, Math.hypot(direction.xCoord, direction.zCoord)));
    }

    public void applyGroupedCooldown() {
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null) {
            this.countWait = crtWpn.interval;
        }

    }

    public int getLastUsedOptionParameter1() {
        return this.lastUsedOptionParameter1;
    }

    public int getLastUsedOptionParameter2() {
        return this.lastUsedOptionParameter2;
    }

    public boolean isDataLinkMode() {
        return this.dataLinkMode;
    }

    public void setDataLinkMode(boolean value) {
        this.dataLinkMode = value;
    }

    public void toggleDataLinkMode() {
        this.dataLinkMode = !this.dataLinkMode;
    }

    public MCH_WeaponBase getFirstWeapon() {
        return this.getWeapon(0);
    }

    public int getCurrentWeaponIndex() {
        return this.currentWeaponIndex;
    }

    public void applyServerUseState(int ammo, int restAmmo, int heat, int weaponIndex, int wait, int reloadWait) {
        applyServerUseState(ammo, restAmmo, heat, weaponIndex, wait, reloadWait, 1);
    }

    public void applyServerUseState(int ammo, int restAmmo, int heat, int weaponIndex, int wait, int reloadWait, int coolingSpeed) {
        heatOwner.cooldownSpeed = Math.max(1, coolingSpeed);
        this.setAmmoNum(ammo);
        this.setRestAllAmmoNum(restAmmo);
        heatOwner.currentHeat = Math.max(0, heat);
        // This acknowledges an earlier predicted shot. Reapplying its full positive
        // cooldown on arrival makes automatic fire depend on round-trip latency.
        // Reload/switch delays still reconcile exactly; the server validates every shot.
        this.countWait = this.countWait >= 0 && wait >= 0 && reloadWait <= 0
            ? Math.min(this.countWait, wait) : wait;
        this.countReloadWait = Math.max(0, reloadWait);
        if (this.weapons != null && this.weapons.length > 0) {
            this.currentWeaponIndex = MathHelper.clamp_int(weaponIndex, 0, this.weapons.length - 1);
        }
    }

    public MCH_WeaponBase getCurrentWeapon() {
        return this.getWeapon(this.currentWeaponIndex);
    }

    public MCH_WeaponBase getWeapon(int idx) {
        return this.weapons != null && this.weapons.length > 0 && idx < this.weapons.length ? this.weapons[idx] : null;
    }

    public int getWeaponNum() {
        return this.weapons != null ? this.weapons.length : 0;
    }

    public MCH_WeaponInfo getInfo() {
        return this.getFirstWeapon().getInfo();
    }

    public double getLandInDistance(MCH_WeaponParam prm) {
        double ret = -1.0D;
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null) {
            MCH_WeaponInfo info = crtWpn.getInfo();
            prm.rotYaw = prm.entity != null ? prm.entity.rotationYaw : 0.0F;
            prm.rotPitch = prm.entity != null ? prm.entity.rotationPitch : 0.0F;
            prm.rotYaw += this.rotationYaw + crtWpn.fixRotationYaw;
            prm.rotPitch += this.rotationPitch + crtWpn.fixRotationPitch;
            prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
            prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
            return crtWpn.getLandInDistance(prm);
        } else {
            return ret;
        }
    }

    public Vec3 getPredictedImpactPoint(MCH_WeaponParam prm) {
        MCH_WeaponBase crtWpn = this.getCurrentWeapon();
        if (crtWpn != null && crtWpn.getInfo() != null) {
            prm.rotYaw = prm.entity != null ? prm.entity.rotationYaw : 0.0F;
            prm.rotPitch = prm.entity != null ? prm.entity.rotationPitch : 0.0F;
            prm.rotRoll = prm.entity instanceof mcheli.aircraft.MCH_EntityAircraft ? ((mcheli.aircraft.MCH_EntityAircraft)prm.entity).getRotRoll() : 0.0F;
            prm.rotYaw += this.rotationYaw + crtWpn.fixRotationYaw;
            prm.rotPitch += this.rotationPitch + crtWpn.fixRotationPitch;
            prm.rotYaw = MathHelper.wrapAngleTo180_float(prm.rotYaw);
            prm.rotPitch = MathHelper.wrapAngleTo180_float(prm.rotPitch);
            Vec3 shotPos = crtWpn.getShotPos(prm.entity);
            prm.posX += shotPos.xCoord;
            prm.posY += shotPos.yCoord;
            prm.posZ += shotPos.zCoord;
            return crtWpn.getPredictedImpactPoint(prm);
        } else {
            return null;
        }
    }


    public class Recoil {

        public final int recoilBufCountMax;
        public final int recoilBufCountSpeed;
        public int recoilBufCount;
        public float recoilBuf;
        public float prevRecoilBuf;


        public Recoil(int max, int spd) {
            this.recoilBufCountMax = max;
            this.recoilBufCountSpeed = spd;
        }
    }
}
