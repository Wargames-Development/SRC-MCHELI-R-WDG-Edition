package mcheli.weapon;

import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_PlayerViewHandler;
import mcheli.MCH_RadarDebug;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.network.packets.PacketLockTargetBVR;
import mcheli.plane.MCP_EntityPlane;
import mcheli.render.MCH_RenderRWR;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.wrapper.W_Entity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
public class MCH_WeaponAAMissile extends MCH_WeaponEntitySeeker {
    private static final int OPTION_FLAG_DATALINK = 1 << 8;
    private static final int OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY = 1 << 9;
    private static final int OPTION_FLAG_ARM_NARROW_BAND = 1 << 10;
    private static final long SNAPSHOT_TARGET_STALE_MS = 1500L;
    private static final int SNAPSHOT_ACQUIRE_INTERVAL_TICKS = 3;
    private static final double LOCAL_HEAT_SEEKER_SCAN_RANGE = 256.0D;
    private int snapshotHeatSeekerTargetId;
    private boolean snapshotHeatSeekerLockActive;
    private int snapshotHeatSeekerAcquireCooldown;

    public MCH_WeaponAAMissile(World w, Vec3 v, float yaw, float pitch, String nm, MCH_WeaponInfo wi) {
        super(w, v, yaw, pitch, nm, wi);
        super.power = 12;
        super.acceleration = 2.5F;
        super.explosionPower = 4;
        super.interval = 5;
        super.guidanceSystem.canLockInAir = true;
        super.guidanceSystem.airTargetsOnly = wi.airTargetsOnly;
        super.guidanceSystem.interceptIncomingMissiles = wi.interceptIncomingMissiles;
        super.guidanceSystem.ridableOnly = wi.ridableOnly;
        super.guidanceSystem.playDefaultLockSounds = !("aamissile".equals(wi.type)
            && wi.isHeatSeekerMissile && !wi.activeRadar && !wi.passiveRadar
            && !wi.semiActiveRadar && !wi.antiRadiationMissile);
        this.snapshotHeatSeekerTargetId = 0;
        this.snapshotHeatSeekerLockActive = false;
        this.snapshotHeatSeekerAcquireCooldown = 0;
    }

    public boolean isCooldownCountReloadTime() {
        return true;
    }

    public void update(int countWait) {
        super.update(countWait);
        // MCH_WeaponGuidanceSystem clears a lock when it was not refreshed by the
        // selected weapon this tick. Mirror that lifecycle for snapshot-only IR locks.
        if (super.worldObj.isRemote && this.snapshotHeatSeekerTargetId > 0
            && super.guidanceSystem.lockCount == 0 && super.guidanceSystem.prevLockCount == 0) {
            this.snapshotHeatSeekerTargetId = 0;
            this.snapshotHeatSeekerLockActive = false;
            super.optionParameter1 = 0;
        }
    }

    @Override
    public boolean shot(MCH_WeaponParam prm) {
        if (worldObj.isRemote) {
            super.optionParameter2 &= ~OPTION_FLAG_MISSILE_MODE;
            if (getInfo().isFighterInterceptor() && MCH_EntityAircraft.isMissileMode(prm.entity, prm.user)) {
                super.optionParameter2 |= OPTION_FLAG_MISSILE_MODE;
            }
        }
        if (getInfo().antiRadiationMissile) {
            super.optionParameter2 &= ~OPTION_FLAG_ARM_NARROW_BAND;
            if (isArmNarrowBandMode()) {
                super.optionParameter2 |= OPTION_FLAG_ARM_NARROW_BAND;
                if (super.worldObj.isRemote && prm.entity instanceof MCH_EntityAircraft && prm.user != null) {
                    MCH_EntityAircraft ac = (MCH_EntityAircraft) prm.entity;
                    int armLockTargetId = MCH_RenderRWR.getArmTrackingTargetId(ac);
                    prm.option1 = Math.max(0, armLockTargetId);
                    super.optionParameter1 = prm.option1;
                }
            }
        }
        if (shouldBlockShotByDataLink(prm)) {
            return false;
        }
        if (shouldBlockShotWithoutBvrRadarTrack(prm)) {
            return false;
        }
        if (shouldBlockShotByArmBandConstraint(prm)) {
            return false;
        }
        boolean intercept = ((worldObj.isRemote ? super.optionParameter2 : prm.option2) & OPTION_FLAG_MISSILE_MODE) != 0;
        if (intercept && (!getInfo().isFighterInterceptor() || !(prm.entity instanceof MCH_EntityAircraft)
            || !((MCH_EntityAircraft)prm.entity).supportsMissileMode(prm.user, getInfo())
            || (worldObj.isRemote ? super.optionParameter1 : prm.option1) <= 0)) return false;
        boolean result = false;
        float yaw, pitch;
        if (prm.entity instanceof MCH_EntityTank) {
            MCH_EntityTank tank = (MCH_EntityTank) prm.entity;
            // MCH_WeaponSet has already combined the hull and turret rotations here.
            yaw = prm.rotYaw;
            pitch = prm.rotPitch;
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
        } else {
            yaw = getLaunchYaw(prm);
            pitch = getLaunchPitch(prm);
        }
        if (!super.worldObj.isRemote) {
            if (getInfo().passiveRadar || getInfo().activeRadar || getInfo().semiActiveRadar) {
                Entity tgtEnt = prm.user.worldObj.getEntityByID(prm.option1);
                if (!getInfo().antiRadiationMissile) {
                    boolean validTarget = isValidServerTarget(prm, tgtEnt);
                    boolean requiresTrackedTarget = intercept || requiresBvrRadarTrack(prm)
                        || getInfo().passiveRadar || getInfo().semiActiveRadar;
                    if (requiresTrackedTarget && !validTarget) {
                        return false;
                    }
                    if (!validTarget) {
                        tgtEnt = null;
                    }
                }
                MCH_EntityShip illuminator = null;
                if (prm.entity instanceof MCH_EntityShip && getInfo().semiActiveRadar && getInfo().onlyDataLink
                    && ((MCH_EntityShip)prm.entity).getShipInfo().radarIlluminationChannels > 0) {
                    illuminator = (MCH_EntityShip)prm.entity;
                    if ((prm.option2 & OPTION_FLAG_DATALINK) == 0 || tgtEnt == null
                        || !requiresBvrRadarTrack(prm) || !illuminator.isPilot(prm.user)) return false;
                    if (!illuminator.hasIlluminationChannel(tgtEnt)) {
                        if (prm.user instanceof EntityPlayer) {
                            ((EntityPlayer)prm.user).addChatMessage(new ChatComponentText("All illumination channels busy. Wait for a track to clear."));
                        }
                        return false;
                    }
                }
                double tX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                double tZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                double tY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
                MCH_EntityAAMissile e = new MCH_EntityAAMissile(super.worldObj, prm.posX, prm.posY, prm.posZ, tX, tY, tZ, yaw, pitch, (double) super.acceleration);
                if (yaw > 180.0F) {
                    yaw -= 360.0F;
                } else if (yaw < -180.0F) {
                    yaw += 360.0F;
                }
                e.setInfoByName(super.name);
                e.setParameterFromWeapon(this, prm.entity, prm.user);
                e.fighterIntercept = intercept;
                e.setDataLinkRelayMode((prm.option2 & OPTION_FLAG_DATALINK) != 0);
                e.setDataLinkTwsSelectedOnly((prm.option2 & OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY) != 0);
                if (tgtEnt != null) {
                    e.setTargetEntity(tgtEnt);
                }
                if (illuminator != null && e.targetEntity != tgtEnt) {
                    e.setDead();
                    return false;
                }
                if (MCH_RadarDebug.isEnabled()) {
                    double dist = -1.0D;
                    if (tgtEnt != null) {
                        double dx = prm.posX - tgtEnt.posX;
                        double dy = prm.posY - tgtEnt.posY;
                        double dz = prm.posZ - tgtEnt.posZ;
                        dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    }
                    MCH_RadarDebug.trace(super.worldObj, prm.entity,
                        "msl_spawn type=AA msl=%d reqTargetId=%d resolved=%s resolvedId=%d dist=%.1f dlRelay=%s twsSelOnly=%s option2=0x%X",
                        e.getEntityId(),
                        prm.option1,
                        String.valueOf(tgtEnt != null && !tgtEnt.isDead),
                        tgtEnt != null ? tgtEnt.getEntityId() : -1,
                        dist,
                        String.valueOf(e.isDataLinkRelayMode()),
                        String.valueOf(e.isDataLinkTwsSelectedOnly()),
                        prm.option2);
                }
                result = e.spawnProjectile();
                if (result) {
                    if (illuminator != null) {
                        e.illuminatedTarget = tgtEnt;
                        illuminator.registerIllumination(e, tgtEnt);
                    }
                    this.playSound(prm.entity);
                }
            } else {
                Entity tgtEnt = prm.user.worldObj.getEntityByID(prm.option1);
                boolean validTarget = tgtEnt != null && !tgtEnt.isDead;
                if (isPureHeatSeeker() || intercept) {
                    validTarget = isValidServerHeatSeekerTarget(prm, tgtEnt);
                }
                if (validTarget) {
                    double tX = -MathHelper.sin(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                    double tZ = MathHelper.cos(yaw / 180.0F * 3.1415927F) * MathHelper.cos(pitch / 180.0F * 3.1415927F);
                    double tY = -MathHelper.sin(pitch / 180.0F * 3.1415927F);
                    MCH_EntityAAMissile e = new MCH_EntityAAMissile(super.worldObj, prm.posX, prm.posY, prm.posZ, tX, tY, tZ, yaw, pitch, (double) super.acceleration);
                    if (yaw > 180.0F) {
                        yaw -= 360.0F;
                    } else if (yaw < -180.0F) {
                        yaw += 360.0F;
                    }
                    e.setInfoByName(super.name);
                    e.setParameterFromWeapon(this, prm.entity, prm.user);
                    e.fighterIntercept = intercept;
                    e.setDataLinkTwsSelectedOnly(false);
                    e.setTargetEntity(tgtEnt);
                    result = e.spawnProjectile();
                    if (result) {
                        this.playSound(prm.entity);
                    }
                }
            }
        } else {
            if (getInfo().activeRadar) {
                result = true;
            } else if ((getInfo().passiveRadar || getInfo().semiActiveRadar)
                && (getInfo().antiRadiationMissile || super.optionParameter1 > 0)) {
                result = true;
            } else if (isPureHeatSeeker()) {
                // Snapshot-only IR locks have no local guidance target. An early fire
                // attempt must not run the local seeker and erase their progress.
                result = super.optionParameter1 > 0;
            } else if (super.guidanceSystem.lock(prm.user) && super.guidanceSystem.lastLockEntity != null) {
                result = true;
                super.optionParameter1 = W_Entity.getEntityId(super.guidanceSystem.lastLockEntity);
            }
            if(result) {
                MCH_PlayerViewHandler.applyRecoil(getInfo().getRecoilPitch(), getInfo().getRecoilYaw(), getInfo().recoilRecoverFactor);
                spawnMuzzleFlash(worldObj, prm, getInfo(), yaw, pitch, prm.muzzleFlashPosX, prm.muzzleFlashPosY, prm.muzzleFlashPosZ);
            }
        }

        return result;
    }

    public boolean isPureHeatSeeker() {
        return "aamissile".equals(getInfo().type)
            && getInfo().isHeatSeekerMissile
            && !getInfo().activeRadar
            && !getInfo().passiveRadar
            && !getInfo().semiActiveRadar
            && !getInfo().antiRadiationMissile;
    }

    public Vec3 getClientHeatSeekerHudPoint(float partialTicks) {
        if (!worldObj.isRemote || !isPureHeatSeeker() || guidanceSystem.getLockCount() <= 0) return null;
        if (this.snapshotHeatSeekerLockActive) {
            MCH_EntityInfo snapshot = MCH_EntityInfoClientTracker.getEntityInfo(this.snapshotHeatSeekerTargetId);
            if (snapshot == null || snapshot.destroyed) return null;
            long ageMillis = System.currentTimeMillis() - snapshot.lastUpdateTime;
            if (ageMillis > SNAPSHOT_TARGET_STALE_MS) {
                return null;
            }
            double ageTicks = Math.max(0.0D, Math.min(2.0D, ageMillis / 50.0D));
            return Vec3.createVectorHelper(
                snapshot.posX + (snapshot.posX - snapshot.lastTickPosX) * ageTicks,
                snapshot.posY + (snapshot.posY - snapshot.lastTickPosY) * ageTicks + 0.5D,
                snapshot.posZ + (snapshot.posZ - snapshot.lastTickPosZ) * ageTicks);
        }
        Entity target = guidanceSystem.getLockingEntity();
        if (target == null) return null;
        return Vec3.createVectorHelper(
            target.lastTickPosX + (target.posX - target.lastTickPosX) * partialTicks,
            target.lastTickPosY + (target.posY - target.lastTickPosY) * partialTicks + target.height * 0.5D,
            target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partialTicks);
    }

    public double getClientHeatSeekerDistance(Entity observer) {
        if (guidanceSystem.getLockCount() <= 0) return -1.0D;
        if (this.snapshotHeatSeekerLockActive) {
            MCH_EntityInfo snapshot = MCH_EntityInfoClientTracker.getEntityInfo(this.snapshotHeatSeekerTargetId);
            return snapshot == null ? -1.0D : Math.sqrt(snapshot.getDistanceSqToEntity(observer));
        }
        Entity target = guidanceSystem.getLockingEntity();
        return target == null ? -1.0D : Math.sqrt(observer.getDistanceSqToEntity(target));
    }

    public boolean isClientHeatSeekerLocked() {
        return worldObj.isRemote && isPureHeatSeeker() && this.optionParameter1 > 0;
    }

    private boolean isValidServerTarget(MCH_WeaponParam prm, Entity target) {
        if (prm == null || prm.entity == null || target == null || target.isDead || target == prm.entity || target == prm.user) {
            return false;
        }
        if (!getInfo().antiRadiationMissile && target instanceof MCH_EntityAircraft
            && (getInfo().isRadarMissile || getInfo().activeRadar || getInfo().passiveRadar || getInfo().semiActiveRadar)
            && ((MCH_EntityAircraft)target).isECMJammerUsing()) {
            return false;
        }
        if ((prm.option2 & OPTION_FLAG_MISSILE_MODE) != 0) {
            if (!(prm.entity instanceof MCH_EntityAircraft)
                || !((MCH_EntityAircraft)prm.entity).supportsMissileMode(prm.user, getInfo())
                || !getInfo().isFighterInterceptor() || !(target instanceof MCH_EntityBaseBullet)
                || !((MCH_EntityBaseBullet)target).isModeTargetFor(prm.entity, prm.user)) return false;
        } else if (getInfo().interceptIncomingMissiles && target instanceof MCH_EntityBaseBullet) {
            if (getInfo().semiActiveRadar && getInfo().onlyDataLink && (prm.option2 & OPTION_FLAG_DATALINK) == 0) {
                return false;
            }
            if (!getInfo().canLockMissile || !((MCH_EntityBaseBullet)target).isIncomingMissileFor(prm.entity, prm.user)) {
                return false;
            }
        } else if (target instanceof MCH_IMissile && prm.entity instanceof MCH_EntityTank
            && ((MCH_EntityTank)prm.entity).isRadarTank()) {
            return false;
        } else if (!super.guidanceSystem.canLockEntity(target)) {
            return false;
        }
        double maxRange = Math.max(1.0D, getInfo().maxLockOnRange);
        if (requiresBvrRadarTrack(prm)) {
            MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
            if ((prm.option2 & OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY) != 0) {
                if (!isTwsDataLinkLaunch(ac, prm.option2)
                    || !MCH_MOD.rwrThreatManager.canEngageTwsAirContact(ac, target, getInfo())
                    || !MCH_WeaponGuidanceSystem.inLockCone(ac, getLaunchYaw(prm), getLaunchPitch(prm),
                        target, (float)getInfo().getEffectiveMaxDegreeOfMissile(0))) {
                    return false;
                }
            } else if (!ac.isRadarEnabledRuntime()
                || !MCH_MOD.rwrThreatManager.isEmitterTrackingTarget(ac.getEntityId(), target.getEntityId(),
                    MCH_MOD.rwrThreatManager.getCurrentTick())) {
                return false;
            }
            if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
                maxRange = Math.min(maxRange, ac.getAcInfo().radarMaxTargetRange);
            }
        }
        return prm.entity.getDistanceSqToEntity(target) <= maxRange * maxRange;
    }

    private boolean requiresBvrRadarTrack(MCH_WeaponParam prm) {
        if (prm == null || !(prm.entity instanceof MCH_EntityAircraft) || getInfo().antiRadiationMissile
            || !(getInfo().activeRadar || getInfo().passiveRadar || getInfo().semiActiveRadar)) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        return ac.getAcInfo() != null && ac.getAcInfo().enableBVR && ac.getAcInfo().enableRadar;
    }

    private boolean isTwsDataLinkLaunch(MCH_EntityAircraft ac, int options) {
        String mode = ac.getAcInfo().radarSearchType;
        return (options & OPTION_FLAG_DATALINK) != 0 && (options & OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY) != 0
            && getInfo().enableDataLink && getInfo().activeRadar && !getInfo().passiveRadar && !getInfo().semiActiveRadar
            && ac.isRadarEnabledRuntime() && ("TWS".equals(mode) || "MULTI_TWS".equals(mode));
    }

    private boolean shouldBlockShotWithoutBvrRadarTrack(MCH_WeaponParam prm) {
        if (!super.worldObj.isRemote || !requiresBvrRadarTrack(prm)) {
            return false;
        }
        if (prm.user == null || prm.user.worldObj == null) {
            return true;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        // The datalink gate already checked the selected contact or its fresh snapshot.
        if (isTwsDataLinkLaunch(ac, super.optionParameter2)) {
            return false;
        }
        int targetId = ac.isRadarEnabledRuntime()
            ? Math.max(0, MCH_RenderRWR.getRadarTrackingTargetId(ac)) : 0;
        Entity target = targetId > 0 ? prm.user.worldObj.getEntityByID(targetId) : null;
        if (target != null && target.isDead) {
            target = null;
            targetId = 0;
        }
        MCH_EntityInfo snapshot = targetId > 0 && target == null
            ? MCH_EntityInfoClientTracker.getEntityInfo(targetId) : null;
        if (snapshot != null && System.currentTimeMillis() - snapshot.lastUpdateTime > SNAPSHOT_TARGET_STALE_MS) {
            snapshot = null;
        }
        setClientTarget(prm.user, targetId, target, snapshot);
        // The maintained radar track supplies launch intent outside client entity range.
        // The server still resolves the ID and validates the track, target and range.
        super.optionParameter1 = targetId;
        if (targetId <= 0) {
            sendDenyMessage(prm.user, "weapon.deny.radar_lock_first");
            return true;
        }
        return false;
    }

    private boolean isValidServerHeatSeekerTarget(MCH_WeaponParam prm, Entity target) {
        if (!isValidServerTarget(prm, target)
            || isOwnMissile(prm, target)
            || (!(target instanceof MCH_IMissile) && MCH_WeaponGuidanceSystem.isEntityOnGround(target, getInfo().lockMinHeight))) {
            return false;
        }

        float launchYaw = getLaunchYaw(prm);
        float launchPitch = getLaunchPitch(prm);
        Entity cueOrigin = getInfo().enableHMS ? prm.user : prm.entity;
        float cueYaw = getInfo().enableHMS ? prm.user.rotationYaw : launchYaw;
        float cuePitch = getInfo().enableHMS ? prm.user.rotationPitch : launchPitch;
        if (!MCH_WeaponGuidanceSystem.inLockAngle(cueOrigin, cueYaw, cuePitch, target, getInfo().maxLockOnAngle)
            || !MCH_WeaponGuidanceSystem.inLockCone(prm.entity, launchYaw, launchPitch, target,
                (float)getInfo().getEffectiveMaxDegreeOfMissile(0))) {
            return false;
        }

        // Pure IR BVR locks use the sensor-independent entity snapshot stream. Do not ray
        // trace across distant terrain here: that would reintroduce chunk/render-distance
        // dependence and can force expensive world traversal. The server still validates
        // target identity, air/ground state, configured range, and seeker geometry above.
        return true;
    }

    private boolean usesMountRotation(MCH_WeaponParam prm) {
        // The weapon set already applied the launcher's traverse and elevation limits.
        return prm.entity instanceof MCH_EntityTank
            || (prm.entity instanceof MCH_EntityVehicle && this.onTurret)
            || (prm.entity instanceof MCH_EntityShip && getInfo().shipBarrelLength > 0 && !getInfo().enableOffAxis);
    }

    private float getLaunchYaw(MCH_WeaponParam prm) {
        if (usesMountRotation(prm)) {
            return prm.rotYaw;
        }
        return getInfo().enableOffAxis
            ? prm.user.rotationYaw + super.fixRotationYaw
            : prm.entity.rotationYaw + super.fixRotationYaw;
    }

    private float getLaunchPitch(MCH_WeaponParam prm) {
        if (usesMountRotation(prm)) {
            return prm.rotPitch;
        }
        return getInfo().enableOffAxis
            ? prm.user.rotationPitch + super.fixRotationPitch
            : prm.entity.rotationPitch + super.fixRotationPitch;
    }

    private boolean hasIntegratedRadar(MCH_WeaponParam prm) {
        if (!(prm.entity instanceof MCH_EntityAircraft)) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        return ac.getAcInfo() != null && ac.getAcInfo().enableRadar && ac.isRadarEnabledRuntime();
    }

    private void setClientTarget(Entity user, int targetId, Entity target, MCH_EntityInfo snapshot) {
        if (targetId <= 0 || (target == null && snapshot == null)) {
            super.optionParameter1 = 0;
        } else {
            super.optionParameter1 = targetId;
        }

        if (user != null && MCH_EntityAircraft.isMissileMode(user.ridingEntity, user)) return;
        boolean shipChannels = user != null && user.ridingEntity instanceof MCH_EntityShip
            && ((MCH_EntityShip)user.ridingEntity).getShipInfo().radarIlluminationChannels > 0;
        for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, user, getInfo().maxLockOnRange)) {
            if (shipChannels && bullet.getInfo().semiActiveRadar && bullet.getInfo().onlyDataLink) continue;
            // An active interceptor owns its launch track even outside client entity range.
            if (bullet.getInfo().interceptIncomingMissiles && bullet.getInfo().activeRadar) continue;
            bullet.clientSetTargetEntity(target);
            if (target == null && snapshot != null) {
                double vx = snapshot.posX - snapshot.lastTickPosX;
                double vy = snapshot.posY - snapshot.lastTickPosY;
                double vz = snapshot.posZ - snapshot.lastTickPosZ;
                bullet.setSnapshotTarget(targetId, snapshot.posX, snapshot.posY, snapshot.posZ, vx, vy, vz);
            }
        }
    }

    private boolean updateRadarTargetFromTrack(MCH_WeaponParam prm) {
        if (prm.user == null || !hasIntegratedRadar(prm) || getInfo().antiRadiationMissile
            || !(getInfo().activeRadar || getInfo().passiveRadar || getInfo().semiActiveRadar)) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        int targetId = Math.max(0, MCH_RenderRWR.getRadarTrackingTargetId(ac));
        Entity target = targetId > 0 ? prm.user.worldObj.getEntityByID(targetId) : null;
        // Validate maintained tracks on the server even as a client entity replaces a snapshot.
        if (target != null && (target.isDead || (!requiresBvrRadarTrack(prm) && !super.guidanceSystem.canLockEntity(target)))) {
            target = null;
            targetId = 0;
        }
        MCH_EntityInfo snapshot = targetId > 0 && target == null ? MCH_EntityInfoClientTracker.getEntityInfo(targetId) : null;
        if (snapshot != null && System.currentTimeMillis() - snapshot.lastUpdateTime > SNAPSHOT_TARGET_STALE_MS) {
            snapshot = null;
        }
        setClientTarget(prm.user, targetId, target, snapshot);
        if (requiresBvrRadarTrack(prm)) {
            super.optionParameter1 = targetId;
        }
        return true;
    }

    private void updateIndependentHeatSeekerTarget(MCH_WeaponParam prm) {
        if (prm == null || prm.user == null || prm.entity == null) {
            clearSnapshotHeatSeekerLock();
            return;
        }

        if (this.snapshotHeatSeekerAcquireCooldown > 0) {
            --this.snapshotHeatSeekerAcquireCooldown;
        }

        // Once snapshot tracking begins, keep the stable entity ID even if the normal
        // Minecraft entity appears again. This prevents lock progress from resetting at
        // the vanilla tracking/render boundary.
        if (this.snapshotHeatSeekerLockActive && this.snapshotHeatSeekerTargetId > 0) {
            if (updateSnapshotHeatSeekerLock(prm)) {
                return;
            }
        }

        float launchYaw = getLaunchYaw(prm);
        float launchPitch = getLaunchPitch(prm);
        Entity cueOrigin = getInfo().enableHMS ? prm.user : prm.entity;
        float cueYaw = getInfo().enableHMS ? prm.user.rotationYaw : launchYaw;
        float cuePitch = getInfo().enableHMS ? prm.user.rotationPitch : launchPitch;

        int previousTargetId = this.snapshotHeatSeekerTargetId;
        int previousLockCount = super.guidanceSystem.lockCount;
        int previousContinueLockCount = super.guidanceSystem.continueLockCount;

        // Keep the normal seeker for close targets so dogfight tracking stays responsive,
        // but cap its AABB scan so a 1000+ block MaxLockOnRange does not cause a huge
        // client-world entity query every tick. Far targets are handled by snapshots.
        double configuredLockRange = super.guidanceSystem.lockRange;
        super.guidanceSystem.lockRange = Math.min(configuredLockRange, LOCAL_HEAT_SEEKER_SCAN_RANGE);
        boolean complete;
        try {
            complete = super.guidanceSystem.lock(prm.user, cueOrigin, cueYaw, cuePitch,
                prm.entity, launchYaw, launchPitch, (float)getInfo().getEffectiveMaxDegreeOfMissile(0));
        } finally {
            super.guidanceSystem.lockRange = configuredLockRange;
        }

        Entity localTarget = super.guidanceSystem.getLockingEntity();
        if (localTarget != null) {
            this.snapshotHeatSeekerTargetId = W_Entity.getEntityId(localTarget);
            this.snapshotHeatSeekerLockActive = false;
            super.optionParameter1 = complete && super.guidanceSystem.lastLockEntity != null
                ? W_Entity.getEntityId(super.guidanceSystem.lastLockEntity) : 0;
            return;
        }

        // If the same target just disappeared from the local entity list (or moved beyond
        // the deliberately bounded local scan), continue the existing lock count against
        // its snapshot instead of starting over at one tick. This also makes the transition
        // robust when terrain LOS causes the local seeker path to drop the entity.
        if (previousTargetId > 0 && previousLockCount > 0) {
            this.snapshotHeatSeekerTargetId = previousTargetId;
            this.snapshotHeatSeekerLockActive = true;
            super.guidanceSystem.lockCount = previousLockCount;
            super.guidanceSystem.continueLockCount = previousContinueLockCount;
            super.guidanceSystem.prevLockCount = Math.max(0, previousLockCount - 1);
            if (updateSnapshotHeatSeekerLock(prm)) {
                return;
            }
        }

        // Snapshot acquisition is intentionally throttled. The snapshot stream itself only
        // updates every two server ticks, so scanning its small cached collection every
        // client tick adds work without providing fresher target information.
        if (this.snapshotHeatSeekerAcquireCooldown > 0) {
            super.optionParameter1 = 0;
            return;
        }
        this.snapshotHeatSeekerAcquireCooldown = SNAPSHOT_ACQUIRE_INTERVAL_TICKS;

        if (!acquireSnapshotHeatSeekerTarget(prm, cueOrigin, cueYaw, cuePitch, launchYaw, launchPitch)) {
            super.optionParameter1 = 0;
        }
    }

    private boolean acquireSnapshotHeatSeekerTarget(MCH_WeaponParam prm, Entity cueOrigin,
                                                     float cueYaw, float cuePitch,
                                                     float launchYaw, float launchPitch) {
        MCH_EntityInfo best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        long now = System.currentTimeMillis();

        for (MCH_EntityInfo snapshot : MCH_EntityInfoClientTracker.getAllTrackedEntities()) {
            if (!isSnapshotHeatSeekerTargetUsable(prm, snapshot, now)) {
                continue;
            }
            float acquireAngle = (float)getInfo().maxLockOnAngle;
            if (!inSnapshotLockAngle(cueOrigin, cueYaw, cuePitch, snapshot, acquireAngle)
                || !inSnapshotLockCone(prm.entity, launchYaw, launchPitch, snapshot,
                    (float)getInfo().getEffectiveMaxDegreeOfMissile(0))) {
                continue;
            }

            double distanceSq = snapshot.getDistanceSqToEntity(cueOrigin);
            if (distanceSq >= bestDistanceSq) continue;
            if (cueOrigin instanceof EntityPlayer) {
                // A snapshot must not bypass a wall blocking the handheld sight.
                Vec3 from = Vec3.createVectorHelper(cueOrigin.posX, cueOrigin.posY + cueOrigin.getEyeHeight(), cueOrigin.posZ);
                Vec3 to = Vec3.createVectorHelper(snapshot.posX, snapshot.posY + 0.5D, snapshot.posZ);
                if (worldObj.func_147447_a(from, to, false, true, false) != null) continue;
            }
            best = snapshot;
            bestDistanceSq = distanceSq;
        }

        if (best == null) {
            return false;
        }

        super.guidanceSystem.clearLock();
        super.guidanceSystem.lastLockEntity = null;
        this.snapshotHeatSeekerTargetId = best.entityId;
        this.snapshotHeatSeekerLockActive = true;
        super.guidanceSystem.lockCount = 1;
        super.guidanceSystem.prevLockCount = 0;
        super.optionParameter1 = getSnapshotLockCountMax() <= 1 ? best.entityId : 0;
        return true;
    }

    private boolean updateSnapshotHeatSeekerLock(MCH_WeaponParam prm) {
        MCH_EntityInfo snapshot = MCH_EntityInfoClientTracker.getEntityInfo(this.snapshotHeatSeekerTargetId);
        long now = System.currentTimeMillis();
        if (!isSnapshotHeatSeekerTargetUsable(prm, snapshot, now)) {
            clearSnapshotHeatSeekerLock();
            return false;
        }

        float launchYaw = getLaunchYaw(prm);
        float launchPitch = getLaunchPitch(prm);
        Entity cueOrigin = getInfo().enableHMS ? prm.user : prm.entity;
        float cueYaw = getInfo().enableHMS ? prm.user.rotationYaw : launchYaw;
        float cuePitch = getInfo().enableHMS ? prm.user.rotationPitch : launchPitch;
        boolean inAngles = inSnapshotLockAngle(cueOrigin, cueYaw, cuePitch, snapshot, getInfo().maxLockOnAngle)
            && inSnapshotLockCone(prm.entity, launchYaw, launchPitch, snapshot,
                (float)getInfo().getEffectiveMaxDegreeOfMissile(0));

        int max = getSnapshotLockCountMax();
        if (inAngles) {
            if (super.guidanceSystem.lockCount < max) {
                ++super.guidanceSystem.lockCount;
            }
        } else if (super.guidanceSystem.continueLockCount > 0) {
            --super.guidanceSystem.continueLockCount;
            if (super.guidanceSystem.continueLockCount <= 0 && super.guidanceSystem.lockCount > 0) {
                --super.guidanceSystem.lockCount;
            }
        } else {
            super.guidanceSystem.continueLockCount = 0;
            if (super.guidanceSystem.lockCount > 0) {
                --super.guidanceSystem.lockCount;
            }
        }

        if (super.guidanceSystem.lockCount <= 0) {
            clearSnapshotHeatSeekerLock();
            return false;
        }

        if (super.guidanceSystem.lockCount >= max) {
            super.guidanceSystem.lockCount = max;
            if (super.guidanceSystem.continueLockCount <= 0) {
                super.guidanceSystem.continueLockCount = Math.min(20, Math.max(1, max / 3));
            }
            // Keep GuidanceSystem.update() from treating an unchanged complete lock as stale.
            super.guidanceSystem.prevLockCount = super.guidanceSystem.lockCount - 1;
            super.optionParameter1 = snapshot.entityId;
        } else {
            super.optionParameter1 = 0;
        }
        return true;
    }

    private boolean isSnapshotHeatSeekerTargetUsable(MCH_WeaponParam prm, MCH_EntityInfo snapshot, long now) {
        if (snapshot == null || snapshot.entityId <= 0 || snapshot.entityId == prm.entity.getEntityId()
            || snapshot.destroyed || !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(snapshot.entityId)
            || now - snapshot.lastUpdateTime > SNAPSHOT_TARGET_STALE_MS) {
            return false;
        }
        if (!isSnapshotAirTarget(prm, snapshot)) return false;
        if (!MCH_EntityAircraft.isMissileMode(prm.entity, prm.user) && (Double.isNaN(snapshot.altitudeAboveGround)
            || Double.isInfinite(snapshot.altitudeAboveGround)
            || snapshot.altitudeAboveGround <= (double)getInfo().lockMinHeight)) {
            return false;
        }
        // Do not compare WorldInfo names here: multiplayer clients commonly call the
        // remote world "MpServer" while the authoritative server uses its save name.
        // Entity snapshots are already sent per dimension and cleared on world unload.
        if (!isSnapshotVelocityGateValid(prm, snapshot)) {
            return false;
        }

        double range = Math.max(1.0D, getInfo().maxLockOnRange);
        if (prm.entity instanceof EntityPlayer) {
            range = Math.min(range, guidanceSystem.lockRange);
        }
        return range > 0.0D && snapshot.getDistanceSqToEntity(prm.entity) <= range * range;
    }

    private boolean isSnapshotAirTarget(MCH_WeaponParam prm, MCH_EntityInfo snapshot) {
        if (snapshot == null || snapshot.entityClassName == null) {
            return false;
        }
        if (MCH_EntityAircraft.isMissileMode(prm.entity, prm.user)) {
            return MCH_RenderRWR.isFighterMissileContact(prm.entity, prm.user, snapshot);
        }
        if (snapshot.entityClassName.contains("MCP_EntityPlane")
            || snapshot.entityClassName.contains("MCH_EntityHeli")) return true;
        if (getInfo().interceptIncomingMissiles) {
            return getInfo().canLockMissile && MCH_RenderRWR.isIncomingMissileContact(prm.entity, prm.user, snapshot);
        }
        // Beyond the local seeker scan, use the same missile classes as the air radar.
        return getInfo().airTargetsOnly && getInfo().canLockMissile
            && MCH_RenderRWR.isAirRadarTargetEntity(snapshot)
            && !isOwnMissile(prm, worldObj.getEntityByID(snapshot.entityId));
    }

    private boolean isOwnMissile(MCH_WeaponParam prm, Entity target) {
        if (!getInfo().airTargetsOnly || !(target instanceof MCH_EntityBaseBullet)) return false;
        MCH_EntityBaseBullet missile = (MCH_EntityBaseBullet)target;
        return missile.shootingAircraft == prm.entity || (prm.user != null && missile.shootingEntity == prm.user);
    }

    private boolean isSnapshotVelocityGateValid(MCH_WeaponParam prm, MCH_EntityInfo snapshot) {
        if (!(prm.entity instanceof MCP_EntityPlane)
            || !MCP_EntityPlane.class.getName().equals(snapshot.entityClassName)) {
            return true;
        }
        double sx = prm.entity.motionX;
        double sy = prm.entity.motionY;
        double sz = prm.entity.motionZ;
        double tx = snapshot.posX - snapshot.lastTickPosX;
        double ty = snapshot.posY - snapshot.lastTickPosY;
        double tz = snapshot.posZ - snapshot.lastTickPosZ;
        double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (sl <= 0.001D || tl <= 0.001D) {
            return true;
        }
        double dot = (sx * tx + sy * ty + sz * tz) / (sl * tl);
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        double angle = Math.acos(dot);
        if (angle > Math.PI / 2.0D) {
            angle = Math.PI - angle;
        }
        return Math.toDegrees(angle) <= (double)getInfo().pdHDNMaxDegree;
    }

    private int getSnapshotLockCountMax() {
        return Math.max(1, super.guidanceSystem.lockCountMax);
    }

    private static boolean inSnapshotLockAngle(Entity origin, float yaw, float pitch,
                                                MCH_EntityInfo target, float angle) {
        if (origin == null || target == null) {
            return false;
        }
        double dx = target.posX - origin.posX;
        double dy = target.posY + 0.5D - origin.posY;
        double dz = target.posZ - origin.posZ;
        float originYaw = (float)MCH_Lib.getRotate360((double)yaw);
        float targetYaw = (float)MCH_Lib.getRotate360(Math.atan2(dz, dx) * 180.0D / Math.PI);
        float diffYaw = (float)MCH_Lib.getRotate360((double)(targetYaw - originYaw - 90.0F));
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float targetPitch = -((float)(Math.atan2(dy, horizontal) * 180.0D / Math.PI));
        return (diffYaw < angle || diffYaw > 360.0F - angle) && Math.abs(targetPitch - pitch) < angle;
    }

    private static boolean inSnapshotLockCone(Entity origin, float yaw, float pitch,
                                               MCH_EntityInfo target, float angle) {
        if (origin == null || target == null || angle < 0.0F) {
            return false;
        }
        double dx = target.posX - origin.posX;
        double dy = target.posY + 0.5D - origin.posY;
        double dz = target.posZ - origin.posZ;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length <= 1.0E-6D) {
            return true;
        }
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double lookX = -Math.sin(yawRad) * Math.cos(pitchRad);
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(yawRad) * Math.cos(pitchRad);
        double dot = (dx * lookX + dy * lookY + dz * lookZ) / length;
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        return Math.toDegrees(Math.acos(dot)) <= (double)angle;
    }

    private void clearSnapshotHeatSeekerLock() {
        this.snapshotHeatSeekerTargetId = 0;
        this.snapshotHeatSeekerLockActive = false;
        super.optionParameter1 = 0;
        super.guidanceSystem.clearLock();
        super.guidanceSystem.lastLockEntity = null;
    }

    private boolean isArmNarrowBandMode() {
        return getInfo().antiRadiationMissile && this.getCurrentMode() == 1;
    }

    private boolean shouldBlockShotByArmBandConstraint(MCH_WeaponParam prm) {
        if (!getInfo().antiRadiationMissile) {
            return false;
        }
        boolean narrowBand = (super.optionParameter2 & OPTION_FLAG_ARM_NARROW_BAND) != 0;
        if (!narrowBand) {
            return false;
        }
        boolean hasTarget = prm.user != null && prm.user.worldObj != null && prm.option1 > 0
            && (prm.user.worldObj.getEntityByID(prm.option1) != null
                || mcheli.MCH_EntityInfoClientTracker.getEntityInfo(prm.option1) != null);
        if (!hasTarget) {
            if (super.worldObj.isRemote) {
                sendDenyMessage(prm.user, "weapon.deny.narrow_band");
            }
            return true;
        }
        return false;
    }

    private boolean shouldBlockShotByDataLink(MCH_WeaponParam prm) {
        super.optionParameter2 &= ~(OPTION_FLAG_DATALINK | OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY);
        if (!(prm.entity instanceof MCH_EntityAircraft) || prm.user == null || !super.worldObj.isRemote) {
            return false;
        }
        if (getInfo().antiRadiationMissile || !(getInfo().activeRadar || getInfo().passiveRadar || getInfo().semiActiveRadar)) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        MCH_WeaponSet ws = ac.getCurrentWeapon(prm.user);
        if (ws == null || ws.getInfo() == null || !ws.getInfo().enableDataLink) {
            return false;
        }
        boolean dlMode = ws.getInfo().onlyDataLink || ws.isDataLinkMode();
        if (!dlMode) {
            return false;
        }
        String searchType = MCH_RenderRWR.getRadarSearchType(ac);
        int trackingId = MCH_RenderRWR.getRadarTrackingTargetId(ac);
        int selectedId = MCH_RenderRWR.getRadarSelectedTargetId(ac);
        int targetId = -1;
        boolean twsSelectedOnlyLaunch = false;
        if (getInfo().passiveRadar || getInfo().semiActiveRadar) {
            if (trackingId <= 0 && selectedId > 0 && prm.user instanceof EntityPlayer && requiresBvrRadarTrack(prm)) {
                trackingId = MCH_RenderRWR.acquireShipSamTrack((EntityPlayer)prm.user, ac, getInfo());
            }
            targetId = trackingId;
            if (targetId <= 0) {
                sendDenyMessage(prm.user, "weapon.deny.lock_first");
                return true;
            }
        } else if (getInfo().activeRadar) {
            boolean srcLike = "SRC".equals(searchType) || "GMTI_SRC".equals(searchType) || "MULTI_SRC".equals(searchType);
            if (srcLike) {
                targetId = trackingId;
            } else {
                targetId = trackingId > 0 ? trackingId : selectedId;
                twsSelectedOnlyLaunch = trackingId <= 0 && selectedId > 0;
            }
            if (targetId <= 0) {
                sendDenyMessage(prm.user, "weapon.deny.select_or_lock");
                return true;
            }
        }
        // A weapon switch and fire can arrive before the next radar update clears a surface track.
        if (getInfo().airTargetsOnly && !MCH_RenderRWR.isAirRadarTargetEntity(MCH_EntityInfoClientTracker.getEntityInfo(targetId))) {
            sendDenyMessage(prm.user, "weapon.deny.select_or_lock");
            return true;
        }
        boolean maintainedFireControlTrack = targetId > 0 && targetId == trackingId
            && requiresBvrRadarTrack(prm);
        if (!maintainedFireControlTrack) {
            Entity target = prm.user.worldObj.getEntityByID(targetId);
            if (target != null && !target.isDead) {
                if (!isTargetInMissileFov(prm.user, target)) {
                    sendDenyMessage(prm.user, "weapon.deny.lock_first");
                    return true;
                }
            } else {
                MCH_EntityInfo snap = MCH_EntityInfoClientTracker.getEntityInfo(targetId);
                if (!isSnapshotTargetUsable(prm.user, snap)) {
                    sendDenyMessage(prm.user, "weapon.deny.lock_first");
                    return true;
                }
            }
        }
        super.optionParameter1 = targetId;
        super.optionParameter2 |= OPTION_FLAG_DATALINK;
        if (twsSelectedOnlyLaunch) {
            super.optionParameter2 |= OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY;
        } else {
            super.optionParameter2 &= ~OPTION_FLAG_DATALINK_TWS_SELECTED_ONLY;
        }
        return false;
    }

    private boolean isTargetInMissileFov(Entity user, Entity target) {
        if (user == null || target == null) {
            return false;
        }
        Vec3 look = user.getLookVec();
        Vec3 to = Vec3.createVectorHelper(target.posX - user.posX, target.posY + target.height * 0.5D - (user.posY + user.height * 0.5D), target.posZ - user.posZ);
        double len = to.lengthVector();
        if (len <= 1.0E-6D) {
            return false;
        }
        to = to.normalize();
        double dot = look.dotProduct(to);
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        double angle = Math.acos(dot) * 180.0D / Math.PI;
        return angle <= getInfo().getEffectiveMaxDegreeOfMissile(0);
    }

    private boolean isSnapshotTargetUsable(Entity user, MCH_EntityInfo snap) {
        if (user == null || snap == null) {
            return false;
        }
        if (System.currentTimeMillis() - snap.lastUpdateTime > SNAPSHOT_TARGET_STALE_MS) {
            return false;
        }
        return isTargetInMissileFov(user, snap.posX, snap.posY, snap.posZ);
    }

    private boolean isTargetInMissileFov(Entity user, double targetX, double targetY, double targetZ) {
        if (user == null) {
            return false;
        }
        Vec3 look = user.getLookVec();
        if (look == null) {
            return false;
        }
        Vec3 to = Vec3.createVectorHelper(targetX - user.posX, targetY - (user.posY + user.height * 0.5D), targetZ - user.posZ);
        double len = to.lengthVector();
        if (len <= 1.0E-6D) {
            return false;
        }
        to = to.normalize();
        double dot = look.dotProduct(to);
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        double angle = Math.acos(dot) * 180.0D / Math.PI;
        return angle <= getInfo().getEffectiveMaxDegreeOfMissile(0);
    }

    private void sendDenyMessage(Entity user, String translationKey) {
        if (user instanceof EntityPlayer) {
            ((EntityPlayer)user).addChatMessage(new ChatComponentTranslation(translationKey));
        }
    }

    @Override
    public int getLockCountMax() {
        if (this.snapshotHeatSeekerTargetId > 0) {
            MCH_EntityInfo snapshot = MCH_EntityInfoClientTracker.getEntityInfo(this.snapshotHeatSeekerTargetId);
            if (snapshot != null) {
                return getSnapshotLockCountMax();
            }
        }
        return super.getLockCountMax();
    }

    @Override
    public boolean lock(MCH_WeaponParam prm) {
        if (!super.worldObj.isRemote) {
            // do nothing
        } else {
            if (requiresBvrRadarTrack(prm)) {
                super.guidanceSystem.clearLock();
                if (!updateRadarTargetFromTrack(prm)) {
                    setClientTarget(prm.user, 0, null, null);
                }
                return false;
            }
            if (updateDataLinkTargetsFromRadar(prm, false)) {
                return false;
            }
            if (updateRadarTargetFromTrack(prm)) {
                return false;
            }
            if (isPureHeatSeeker()) {
                updateIndependentHeatSeekerTarget(prm);
                return false;
            }
            if (getInfo().passiveRadar) {
                if (!super.guidanceSystem.lock(prm.user)) {
//               if(getInfo().enableBVR && tick % 5 == 0) {
//                  Map<Integer, MCH_EntityInfo> map = MCH_RenderBVRLockBox.currentLockedEntities;
//                  if(!map.isEmpty()) {
//                     MCH_EntityInfo info = (MCH_EntityInfo) map.values().toArray()[rand.nextInt(map.size())];
//                     if(info != null) {
//                        MCH_EntityAAMissile.clientTrackingMissile.forEach((K, V) -> {
//                           int mslId = K;
//                           if (V.getInfo() != null && V.getInfo().passiveRadar && V.getInfo().enableBVR) {
//                              MCH_MOD.getPacketHandler().sendToServer(new PacketLockTargetBVR(
//                                      mslId, (int) info.posX, (int) info.posY, (int) info.posZ
//                              ));
//                           }
//                        });
//                     }
//                  }
//               }
                }
                if (guidanceSystem.isLockComplete()) {
                    Entity target = guidanceSystem.lastLockEntity;
                    super.optionParameter1 = W_Entity.getEntityId(target);
                    //获取玩家射击的AA弹
                    for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                        bullet.clientSetTargetEntity(target);
                    }
                } else {
                    super.optionParameter1 = 0;
                    for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                        bullet.clientSetTargetEntity(null);
                    }
                }


            }
        }
        return false; // (keep as-is unless you want non-SARH lock here)
    }


    @Override
    public void onUnlock(MCH_WeaponParam prm) {
        if (worldObj.isRemote) {
            if (requiresBvrRadarTrack(prm)) {
                super.guidanceSystem.clearLock();
                if (!updateRadarTargetFromTrack(prm)) {
                    setClientTarget(prm.user, 0, null, null);
                }
                return;
            }
            if (updateDataLinkTargetsFromRadar(prm, false)) {
                return;
            }
            if (updateRadarTargetFromTrack(prm)) {
                return;
            }
            if (isPureHeatSeeker()) {
                clearSnapshotHeatSeekerLock();
                return;
            }
            if (guidanceSystem != null && prm.user != null) {
                if (!guidanceSystem.isLockComplete()) {
                    super.optionParameter1 = 0;
                    for (MCH_EntityBaseBullet bullet : getShootBullets(worldObj, prm.user, getInfo().maxLockOnRange)) {
                        bullet.clientSetTargetEntity(null);
                    }
                }
            }

            // BVR: disable guidance on unlock
            if (getInfo() != null && getInfo().enableBVR && getInfo().passiveRadar) {
                int[] missileIds = MCH_EntityAAMissile.getClientTrackedBvrMissileIds();
                for (int mslId : missileIds) {
                    MCH_MOD.getPacketHandler().sendToServer(new PacketLockTargetBVR(mslId, 0, 0, -1, 0));
                }
            }
        }
    }

    private boolean updateDataLinkTargetsFromRadar(MCH_WeaponParam prm, boolean forceClear) {
        if (!(prm.entity instanceof MCH_EntityAircraft) || prm.user == null) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft)prm.entity;
        MCH_WeaponSet ws = ac.getCurrentWeapon(prm.user);
        if (ws == null || ws.getInfo() == null || !ws.getInfo().enableDataLink || ws.getInfo().antiRadiationMissile
            || (ws.getInfo().isHeatSeekerMissile && !ws.getInfo().activeRadar && !ws.getInfo().passiveRadar && !ws.getInfo().semiActiveRadar)) {
            return false;
        }
        boolean dlMode = ws.getInfo().onlyDataLink || ws.isDataLinkMode();
        if (!dlMode) {
            return false;
        }
        int targetId = 0;
        if (!forceClear) {
            String searchType = MCH_RenderRWR.getRadarSearchType(ac);
            int trackingId = MCH_RenderRWR.getRadarTrackingTargetId(ac);
            int selectedId = MCH_RenderRWR.getRadarSelectedTargetId(ac);
            if (getInfo().passiveRadar || getInfo().semiActiveRadar) {
                targetId = Math.max(0, trackingId);
            } else if (getInfo().activeRadar) {
                boolean srcLike = "SRC".equals(searchType) || "GMTI_SRC".equals(searchType) || "MULTI_SRC".equals(searchType);
                targetId = srcLike ? Math.max(0, trackingId) : Math.max(0, trackingId > 0 ? trackingId : selectedId);
            }
        }
        Entity target = targetId > 0 ? prm.user.worldObj.getEntityByID(targetId) : null;
        MCH_EntityInfo snapshot = targetId > 0 && target == null ? MCH_EntityInfoClientTracker.getEntityInfo(targetId) : null;
        setClientTarget(prm.user, targetId, target, snapshot);
        return true;
    }
}
