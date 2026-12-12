package mcheli.aircraft;

import mcheli.MCH_MOD;
import mcheli.MCH_PacketNotifyLock;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.hud.VehicleHudProfile;
import mcheli.network.packets.PacketMissileLockType;
import mcheli.plane.MCP_EntityPlane;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_EntityAAMissile;
import mcheli.weapon.MCH_EntityASMissile;
import mcheli.weapon.MCH_EntityATMissile;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Lib;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import java.util.List;

public class MCH_MissileDetector {

    public static final int SEARCH_RANGE = 60;
    private static final double MAWS_TRIGGER_RANGE = 50.0D;
    private static final int RWR_MISSILE_REFRESH_TICK = 8;
    public byte missileLockType; // 0-未锁定 1-半主动 2-红外 3-主动 4-未知
    public byte vehicleLockType; // 0-未锁定 1-扫描 2-锁定-地面载具 3-锁定-空中载具 4-锁定-未知
    public byte missileLockDist; // 0-未锁定 1-50m内 2-150m内 3-600m内
    private MCH_EntityAircraft ac;
    private World world;
    private int alertCount;

    public MCH_MissileDetector(MCH_EntityAircraft aircraft, World w) {
        this.world = w;
        this.ac = aircraft;
        this.alertCount = 0;
    }

    public void update() {
        byte missileLockType = 0;
        byte missileLockDist = 0;
        byte vehicleLockType = 0;
        byte rwrSignalType = 0;
        String rwrSourceName = "";
        if (this.ac.getAcInfo() != null) {
            boolean missileOnly = VehicleHudProfile.usesMissileWarningOnly(this.ac.getAcInfo().name);
            if (this.alertCount > 0) {
                --this.alertCount;
            }

            boolean isLocked = this.ac.getEntityData().getBoolean("Tracking");
            if (isLocked) {
                this.ac.getEntityData().setBoolean("Tracking", false);
            }

            if (this.ac.getEntityData().getBoolean("LockOn")) {
                if (!missileOnly && this.alertCount == 0) {
                    this.alertCount = 10;
                    if (this.ac != null && !this.ac.isDestroyed()) {
                        for (int rider = 0; rider < 2; ++rider) {
                            Entity entity = this.ac.getEntityBySeatId(rider);
                            if (entity instanceof EntityPlayerMP) {
                                MCH_PacketNotifyLock.sendToPlayer((EntityPlayerMP) entity);
                            }
                        }
                    }
                }
                vehicleLockType = 1;
                Entity lockOperator = getAutoCountermeasureOperator();
                tryAutoReleaseCountermeasure(lockOperator, true);
                this.ac.getEntityData().setBoolean("LockOn", false);
            }

            if (!this.ac.isDestroyed()) {
                Entity var4 = this.ac.getRiddenByEntity();
                if (var4 == null) {
                    var4 = this.ac.getEntityBySeatId(1);
                }

                if (var4 != null) {
                    if (this.ac.getAcInfo().hasDIRCM && this.ac.isFlareUsing()) {
                        this.destroyMissileFlare();
                    }
                    if (this.ac.isECMJammerUsing()) {
                        this.destroyMissileECM();
                    }
                    if (!this.ac.isUAV() && !this.world.isRemote) {
                        LockResult result = isLockedByMissile();
                        MissileProximityResult mawsResult = getNearestMissileThreat(MAWS_TRIGGER_RANGE);
                        if (this.alertCount == 0 && (result.isLock || (!missileOnly && isLocked))) {
                            this.alertCount = 20;
                            if(ac.jammingTick <= 0) {
                                if (result.isRadarMissile) {
                                    W_WorldFunc.MOD_playSoundAtEntity(var4, "alert_radar", 3.0F, 1.0F);
                                } else if (result.isHeetseeker || missileOnly) {
                                    W_WorldFunc.MOD_playSoundAtEntity(var4, "alert", 3.0F, 1.0F);
                                }
                            }
                        }
                        if (ac.jammingTick <= 0) {
                            MCH_EntityBaseBullet rwrSource = selectRwrMissileSource(result, mawsResult);
                            if (rwrSource != null) {
                                rwrSignalType = 2;
                                rwrSourceName = getMissileRwrName(rwrSource);
                                long now = this.world.getTotalWorldTime();
                                this.ac.getEntityData().setLong("RWRMissileUntil", now + RWR_MISSILE_REFRESH_TICK);
                                this.ac.getEntityData().setString("RWRMissileSourceName", rwrSourceName);
                            }
                        }
                        if (result.isLock && ac.jammingTick <= 0) {
                            if (result.isRadarMissile) {
                                tryAutoReleaseCountermeasure(getAutoCountermeasureOperator(), true);
                            }

                            if (result.dist < 50) {
                                missileLockDist = 1;
                            } else if (result.dist < 150) {
                                missileLockDist = 2;
                            } else if (result.dist < 600) {
                                missileLockDist = 3;
                            }
                            MCH_EntityBaseBullet bullet = result.entity;
                            if (bullet != null && bullet.getInfo() != null) {
                                if (bullet.getInfo().passiveRadar) {
                                    missileLockType = 1;
                                } else if (bullet.getInfo().isHeatSeekerMissile) {
                                    missileLockType = 2;
                                } else if (bullet.getInfo().activeRadar) {
                                    missileLockType = 3;
                                } else {
                                    missileLockType = 4;
                                }
                                if (bullet.shootingAircraft instanceof MCH_EntityAircraft) {
                                    if (bullet.shootingAircraft instanceof MCH_EntityTank || bullet.shootingAircraft instanceof MCH_EntityVehicle) {
                                        vehicleLockType = 2;
                                    } else if (bullet.shootingAircraft instanceof MCP_EntityPlane || bullet.shootingAircraft instanceof MCH_EntityHeli) {
                                        vehicleLockType = 3;
                                    } else {
                                        vehicleLockType = 4;
                                    }
                                } else {
                                    vehicleLockType = 4;
                                }
                            }
                        }
                        if (ac.ticksExisted % 5 == 0) {
                            for (int rider = 0; rider < 2; ++rider) {
                                Entity entity = this.ac.getEntityBySeatId(rider);
                                if (entity instanceof EntityPlayerMP) {
                                    MCH_MOD.getPacketHandler().sendTo(new PacketMissileLockType(missileLockType, vehicleLockType, missileLockDist, rwrSignalType, rwrSourceName), (EntityPlayerMP) entity);
                                }
                            }
                        }
                    } else if (this.ac.isUAV() && this.world.isRemote && this.alertCount == 0 && (isLocked || isLockedByMissile().isLock)) {
                        this.alertCount = 20;
                        if (W_Lib.isClientPlayer(var4)) {
                            W_McClient.MOD_playSoundFX("alert", 1.0F, 1.0F);
                        }
                    }
                }

            }
        }
    }

    public void destroyMissileFlare() {
        if (world.isRemote) return;
        if (ac.getAcInfo() == null || !ac.getAcInfo().hasDIRCM) return;
        List list = this.world.getEntitiesWithinAABB(MCH_EntityBaseBullet.class, this.ac.boundingBox.expand(80.0D, 80.0D, 80.0D));
        if (list == null) {
            return;
        }
        for (Object o : list) {
            MCH_EntityBaseBullet msl = (MCH_EntityBaseBullet) o;
            if(!W_Entity.isEqual(msl.shootingAircraft, ac)) {
                if (msl instanceof MCH_EntityTvMissile) {
                    ((MCH_EntityTvMissile) msl).targeting = false;
                } else if (msl instanceof MCH_EntityASMissile) {
                    ((MCH_EntityASMissile) msl).targeting = false;
                }
            }
            if (msl.targetEntity != null && (this.ac.isMountedEntity(msl.targetEntity) || msl.targetEntity.equals(this.ac))) {
                if (msl.getInfo().isHeatSeekerMissile) {
                    msl.setTargetEntity(null);
                }
            }
        }
    }

    public void destroyMissileECM() {
        if (world.isRemote) return;
        if (this.ac.getAcInfo() == null || this.ac.getAcInfo().ecmJammerType != 2) {
            return;
        }
        double range = this.ac.getAcInfo().ecmJammerRange;
        if (range <= 0.0D) {
            return;
        }
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(
            this.ac.boundingBox.minX - range, -30000000.0D, this.ac.boundingBox.minZ - range,
            this.ac.boundingBox.maxX + range, 30000000.0D, this.ac.boundingBox.maxZ + range);
        List list = this.world.getEntitiesWithinAABB(MCH_EntityBaseBullet.class, area);
        if (list == null) {
            return;
        }
        for (Object o : list) {
            MCH_EntityBaseBullet msl = (MCH_EntityBaseBullet) o;
            if (msl.getInfo() == null || msl.targetEntity == null || isFriendlyMissile(msl)) {
                continue;
            }
            double dx = msl.posX - this.ac.posX;
            double dz = msl.posZ - this.ac.posZ;
            if (dx * dx + dz * dz > range * range) {
                continue;
            }
            if (msl.getInfo().isRadarMissile || msl.getInfo().activeRadar
                || msl.getInfo().passiveRadar || msl.getInfo().semiActiveRadar
                || msl.getInfo().antiRadiationMissile) {
                msl.setTargetEntity(null);
            }
        }

    }

    private boolean isFriendlyMissile(MCH_EntityBaseBullet missile) {
        if (W_Entity.isEqual(missile.shootingAircraft, this.ac)
            || W_Entity.isEqual(missile.shootingEntity, this.ac)
            || this.ac.isMountedEntity(missile.shootingEntity)) {
            return true;
        }
        for (int jammerSeat = 0; jammerSeat <= this.ac.getSeatNum(); ++jammerSeat) {
            Entity jammerCrew = this.ac.getEntityBySeatId(jammerSeat);
            if (!(jammerCrew instanceof EntityLivingBase)) {
                continue;
            }
            if (W_Entity.isEqual(jammerCrew, missile.shootingEntity)) {
                return true;
            }
            if (isSameTeam((EntityLivingBase)jammerCrew, missile.shootingEntity)) {
                return true;
            }
            if (missile.shootingAircraft instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft shootingAc = (MCH_EntityAircraft)missile.shootingAircraft;
                for (int shooterSeat = 0; shooterSeat <= shootingAc.getSeatNum(); ++shooterSeat) {
                    Entity shooter = shootingAc.getEntityBySeatId(shooterSeat);
                    if (W_Entity.isEqual(jammerCrew, shooter)
                        || isSameTeam((EntityLivingBase)jammerCrew, shooter)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isSameTeam(EntityLivingBase jammerCrew, Entity other) {
        return other instanceof EntityLivingBase
            && jammerCrew.getTeam() != null
            && ((EntityLivingBase)other).getTeam() != null
            && jammerCrew.isOnSameTeam((EntityLivingBase)other);
    }


    public LockResult isLockedByMissile() {
        boolean missileOnly = this.ac.getAcInfo() != null
            && VehicleHudProfile.usesMissileWarningOnly(this.ac.getAcInfo().name);
        List list = this.world.getEntitiesWithinAABB(MCH_EntityBaseBullet.class, this.ac.boundingBox.expand(600.0D, 600.0D, 600.0D));
        boolean result = false, hasRadar = false, hasHeetseeker = false;
        double minDist = Double.MAX_VALUE;
        MCH_EntityBaseBullet closestMissile = null;
        if (list != null) {
            for (Object o : list) {
                MCH_EntityBaseBullet msl = (MCH_EntityBaseBullet) o;
                if (missileOnly && (msl.isDead || !msl.isMissileProjectile() || msl.getInfo() == null)) continue;
                if (msl.targetEntity != null && (this.ac.isMountedEntity(msl.targetEntity) || msl.targetEntity.equals(this.ac))) {
                    if (!missileOnly && msl.getInfo() != null && msl.getInfo().antiRadiationMissile) {
                        // ARM lock should not trigger generic missile lock warning audio.
                        continue;
                    }
                    result = true;
                    double dx = msl.posX - this.ac.posX;
                    double dy = msl.posY - this.ac.posY;
                    double dz = msl.posZ - this.ac.posZ;
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist < minDist) {
                        minDist = dist;
                        closestMissile = msl;
                    }
                    if (msl.getInfo().isRadarMissile) {
                        hasRadar = true;
                    }
                    if (msl.getInfo().isHeatSeekerMissile) {
                        hasHeetseeker = true;
                    }
                }
            }
        }
        if (result) {
            return new LockResult(true, hasRadar, hasHeetseeker, (int) minDist, closestMissile);
        } else {
            return new LockResult();
        }
    }

    private MCH_EntityBaseBullet selectRwrMissileSource(LockResult lockResult, MissileProximityResult mawsResult) {
        if (mawsResult != null && mawsResult.entity != null) {
            return mawsResult.entity;
        }
        if (lockResult == null || !lockResult.isLock || lockResult.entity == null || lockResult.entity.getInfo() == null) {
            return null;
        }
        MCH_EntityBaseBullet bullet = lockResult.entity;
        if (!bullet.getInfo().activeRadar) {
            return bullet;
        }
        if (bullet.isActiveRadarCaptured()) {
            return bullet;
        }
        if (bullet.isDataLinkRelayMode() && bullet.isDataLinkTwsSelectedOnly()) {
            return null;
        }
        return bullet;
    }

    private MissileProximityResult getNearestMissileThreat(double range) {
        List list = this.world.getEntitiesWithinAABB(MCH_EntityBaseBullet.class, this.ac.boundingBox.expand(range, range, range));
        if (list == null || list.isEmpty()) {
            return null;
        }
        double rangeSq = range * range;
        double bestDistSq = rangeSq;
        MCH_EntityBaseBullet nearest = null;
        for (Object o : list) {
            MCH_EntityBaseBullet msl = (MCH_EntityBaseBullet) o;
            if (!isRwrRelevantMissile(msl)) {
                continue;
            }
            if (W_Entity.isEqual(msl.shootingAircraft, this.ac) || W_Entity.isEqual(msl.shootingEntity, this.ac)) {
                continue;
            }
            double dx = msl.posX - this.ac.posX;
            double dy = msl.posY - this.ac.posY;
            double dz = msl.posZ - this.ac.posZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                nearest = msl;
            }
        }
        if (nearest == null) {
            return null;
        }
        return new MissileProximityResult(nearest);
    }

    private boolean isRwrRelevantMissile(MCH_EntityBaseBullet bullet) {
        return bullet != null && !bullet.isDead && (
            bullet instanceof MCH_EntityAAMissile
                || bullet instanceof MCH_EntityATMissile
                || bullet instanceof MCH_EntityASMissile
                || bullet instanceof MCH_EntityTvMissile);
    }

    private void tryAutoReleaseCountermeasure(Entity operator, boolean radarThreat) {
        if (!radarThreat || operator == null || this.ac == null || this.ac.isDestroyed()) {
            return;
        }
        if (!isOperatorOnGunnerSeat(operator)) {
            return;
        }
        if (this.ac.canUseChaff()) {
            this.ac.useChaff();
            return;
        }
        if (this.ac.canUseECMJammer()) {
            this.ac.useECMJammer(operator);
        }
    }

    private Entity getAutoCountermeasureOperator() {
        if (this.ac == null) {
            return null;
        }
        for (int sid = 1; sid <= this.ac.getSeatNum(); sid++) {
            Entity crew = this.ac.getEntityBySeatId(sid);
            if (crew == null) {
                continue;
            }
            MCH_SeatInfo seat = this.ac.getSeatInfo(sid);
            if (seat != null && seat.gunner) {
                return crew;
            }
        }
        return null;
    }

    private boolean isOperatorOnGunnerSeat(Entity operator) {
        if (this.ac == null || operator == null) {
            return false;
        }
        int sid = this.ac.getSeatIdByEntity(operator);
        if (sid <= 0) {
            return false;
        }
        MCH_SeatInfo seat = this.ac.getSeatInfo(sid);
        return seat != null && seat.gunner;
    }

    private String getMissileRwrName(MCH_EntityBaseBullet bullet) {
        if (bullet == null) {
            return "MSL";
        }
        String name = bullet.nameOnRWR;
        if (name == null || name.trim().isEmpty()) {
            return "MSL";
        }
        return name.trim();
    }

    public void updateRwrSignalClient(byte rwrSignalType, String rwrSourceName) {
        if (this.ac == null || this.ac.worldObj == null || !this.ac.worldObj.isRemote) {
            return;
        }
        if (rwrSignalType <= 0) {
            return;
        }
        long now = this.ac.worldObj.getTotalWorldTime();
        this.ac.getEntityData().setLong("RWRMissileUntil", now + RWR_MISSILE_REFRESH_TICK);
        this.ac.getEntityData().setString("RWRMissileSourceName", getSafeRwrName(rwrSourceName));
    }

    private String getSafeRwrName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "MSL";
        }
        return name.trim();
    }

    private static class MissileProximityResult {
        private final MCH_EntityBaseBullet entity;

        private MissileProximityResult(MCH_EntityBaseBullet entity) {
            this.entity = entity;
        }
    }


    public static class LockResult {
        boolean isLock;
        boolean isRadarMissile;
        boolean isHeetseeker;
        int dist;
        MCH_EntityBaseBullet entity;

        public LockResult(boolean isLock, boolean isRadarMissile, boolean isHeetseeker, int dist, MCH_EntityBaseBullet entity) {
            this.isLock = isLock;
            this.isRadarMissile = isRadarMissile;
            this.isHeetseeker = isHeetseeker;
            this.dist = dist;
            this.entity = entity;
        }

        public LockResult() {
        }
    }
}
