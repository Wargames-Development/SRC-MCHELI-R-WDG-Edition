package mcheli.weapon;

import mcheli.MCH_RadarDebug;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityAircraft;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class MCH_EntityAAMissile extends MCH_EntityBaseBullet implements MCH_IEntityLockChecker, MCH_IMissile {

    private static final int DL_RELAY_LOST_GRACE_TICK = 15;
    private static final int ARM_STATE_HOMING = 1;
    private static final int ARM_STATE_MEMORY = 2;
    private static final int ARM_STATE_LOST = 3;
    public boolean passiveRadarBVRLocking = false;
    public int passiveRadarBVRLockingPosX = 0;
    public int passiveRadarBVRLockingPosY = 0;
    public int passiveRadarBVRLockingPosZ = 0;
    private int dlRelayLostTick = 0;
    private int armGuidanceState = ARM_STATE_HOMING;
    private int armLastRadiationSeenTick = -1;

    // Client-side: track missiles fired by the local player so we can keep guiding them BVR
    // even after they leave render/tracking range.
    private static final Map<Integer, Long> CLIENT_BVR_MISSILES = new HashMap<Integer, Long>();
    private static final long CLIENT_BVR_MISSILE_TTL_MS = 30_000L; // keep ids for 30s


    @SideOnly(Side.CLIENT)
    public static int[] getClientTrackedBvrMissileIds() {
        long now = System.currentTimeMillis();

        // cull old entries
        Iterator<Map.Entry<Integer, Long>> it = CLIENT_BVR_MISSILES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Long> e = it.next();
            if (now - e.getValue() > CLIENT_BVR_MISSILE_TTL_MS) {
                it.remove();
            }
        }

        int[] out = new int[CLIENT_BVR_MISSILES.size()];
        int i = 0;
        for (Integer id : CLIENT_BVR_MISSILES.keySet()) {
            out[i++] = id;
        }
        return out;
    }

    private double calculateAngle(Entity viewer, double x, double y, double z) {
        double dx = x - viewer.posX;
        double dy = y - viewer.posY;
        double dz = z - viewer.posZ;

        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6) return 0.0;

        dx /= dist;
        dy /= dist;
        dz /= dist;

        double yawRad = Math.toRadians(viewer.rotationYaw);
        double pitchRad = Math.toRadians(viewer.rotationPitch);

        double fx = -Math.sin(yawRad) * Math.cos(pitchRad);
        double fy = -Math.sin(pitchRad);
        double fz =  Math.cos(yawRad) * Math.cos(pitchRad);

        double fLen = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fLen > 1e-6) {
            fx /= fLen;
            fy /= fLen;
            fz /= fLen;
        }

        double dot = dx * fx + dy * fy + dz * fz;
        dot = Math.max(-1.0, Math.min(1.0, dot));
        return Math.toDegrees(Math.acos(dot));
    }

    public MCH_EntityAAMissile(World par1World) {
        super(par1World);
        super.targetEntity = null;
    }

    public MCH_EntityAAMissile(World par1World, double posX, double posY, double posZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
        super(par1World, posX, posY, posZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
    }

    @SideOnly(Side.CLIENT)
    private static EntityPlayer tryGetClientPlayer() {
        return Minecraft.getMinecraft().thePlayer;
    }

    // Remember the assignment even after guidance clears the contact. An expended
    // interceptor must not start a new autonomous search or accept a client retarget.
    private boolean missileIntercept;
    private double closestInterceptSq = Double.POSITIVE_INFINITY;
    Entity illuminatedTarget;

    @Override
    protected boolean isDataLinkRelaySourceMaintained() {
        if (illuminatedTarget == null) return super.isDataLinkRelaySourceMaintained();
        return hasShipIllumination(targetEntity);
    }

    @Override
    protected boolean isRadarNotchTargetSupported(Entity target) {
        if (illuminatedTarget == null) return super.isRadarNotchTargetSupported(target);
        return hasShipIllumination(target);
    }

    private boolean hasShipIllumination(Entity target) {
        return target == illuminatedTarget && shootingAircraft instanceof MCH_EntityAircraft
            && MCH_MOD.rwrThreatManager != null
            && MCH_MOD.rwrThreatManager.canMaintainIllumination((MCH_EntityAircraft)shootingAircraft, target);
    }

    @Override
    public void setTargetEntity(Entity entity) {
        super.setTargetEntity(entity);
        if (!worldObj.isRemote && targetEntity instanceof MCH_IMissile && getInfo() != null
            && (fighterIntercept || getInfo().interceptIncomingMissiles)) {
            missileIntercept = true;
        }
    }

    private boolean spentInterceptor() {
        // An active SAM can launch without a lock. Limit stray rounds too, but
        // leave normal tracking and reacquisition against aircraft intact.
        if (!missileIntercept && targetEntity != null && !targetEntity.isDead) return false;
        if (getInfo() == null || (!fighterIntercept && !getInfo().interceptIncomingMissiles)) return false;
        if (fighterIntercept && !missileIntercept) return true;
        if (missileIntercept && (!(targetEntity instanceof MCH_EntityBaseBullet) || targetEntity.worldObj != worldObj
            || !(fighterIntercept ? ((MCH_EntityBaseBullet)targetEntity).isModeTargetFor(shootingAircraft, shootingEntity)
                : ((MCH_EntityBaseBullet)targetEntity).isIncomingMissileFor(shootingAircraft, shootingEntity)))) {
            return true;
        }

        // Allow for the offset launch cell and the vertical turn. Bound both
        // displacement and flight time so a stalled or circling shot also expires.
        int age = getCountOnUpdate();
        double limit = getInfo().maxLockOnRange * 1.25D;
        if (age >= 500 || (initPos != null && limit > 0
            && getDistanceSq(initPos.xCoord, initPos.yCoord, initPos.zCoord) > limit * limit)) return true;

        if (!missileIntercept || age <= getInfo().rigidityTime + 10) return false;
        double distanceSq = getDistanceSqToEntity(targetEntity);
        closestInterceptSq = Math.min(closestInterceptSq, distanceSq);
        // Only count a fly-by once the missile has been close and is opening out again.
        return closestInterceptSq < 64 * 64 && distanceSq > closestInterceptSq + 32 * 32;
    }

    private boolean withinInterceptorRange() {
        if (!(targetEntity instanceof MCH_IMissile) || (!fighterIntercept && !getInfo().interceptIncomingMissiles)
            || shootingAircraft == null) return false;
        double range = getInfo().maxLockOnRange;
        return shootingAircraft.getDistanceSqToEntity(targetEntity) <= range * range;
    }

    public boolean usesServerTarget() {
        // A distant missile can be absent from the client world. The server checks
        // continued illumination for semi-active intercepts on every guidance tick.
        return illuminatedTarget != null || fighterIntercept || missileIntercept || isDataLinkTwsSelectedOnly() || (targetEntity instanceof MCH_IMissile
            && getInfo() != null && getInfo().interceptIncomingMissiles);
    }

    @Override
    public void clientSetTargetEntity(Entity entity) {
        // Selection can move to the next shot while this missile follows its own server target.
        if (!usesServerTarget()) super.clientSetTargetEntity(entity);
    }

    // Server-only. Leave the shooter unset so the operator can use normal friendly-fire filters.
    private EntityPlayerMP testOperator;
    private TestSalvo testSalvo;

    private static final class TestSalvo {
        final int total;
        int intercepted, missed, blocked, cancelled;

        TestSalvo(int total) {
            this.total = total;
        }

        void record(EntityPlayerMP player, String result) {
            switch (result) {
                case "intercepted": intercepted++; break;
                case "missed": missed++; break;
                case "blocked by terrain": blocked++; break;
                default: cancelled++;
            }
            if (intercepted + missed + blocked + cancelled == total) {
                player.addChatMessage(new ChatComponentText("Salvo complete: " + intercepted + "/" + total
                    + " intercepted, " + missed + " missed, " + blocked + " blocked, " + cancelled + " cancelled."));
            }
        }
    }

    public static int[] spawnTestSalvo(EntityPlayerMP operator, MCH_EntityAircraft vehicle, MCH_WeaponInfo info,
                                       String profile, int range, int speed, int count) {
        if (count < 1 || count > 16 || vehicle.worldObj.isRemote) return null;
        TestSalvo salvo = count > 1 ? new TestSalvo(count) : null;
        int[] ids = new int[count];
        MCH_EntityAAMissile[] targets = new MCH_EntityAAMissile[count];
        // Equal ranges give simultaneous arrivals. Spread bearings symmetrically over at most 60 degrees.
        double spacing = Math.min(8.0, 60.0 / Math.max(1, count - 1));
        boolean complete = false;
        try {
            for (int i = 0; i < count; i++) {
                double yaw = operator.rotationYaw + (i - (count - 1) * 0.5) * spacing;
                targets[i] = spawnTestTarget(operator, vehicle, info, profile, range, speed, yaw);
                if (targets[i] == null) return null;
                targets[i].testSalvo = salvo;
                ids[i] = targets[i].getEntityId();
            }
            complete = true;
            return ids;
        } finally {
            // A rejected spawn or exhausted ticket pool must not leave a partial salvo flying.
            if (!complete) {
                for (MCH_EntityAAMissile target : targets) if (target != null) target.setDead();
            }
        }
    }

    public static MCH_EntityAAMissile spawnTestTarget(EntityPlayerMP operator, MCH_EntityAircraft vehicle,
                                                      MCH_WeaponInfo info, String profile, int range, int speed) {
        return spawnTestTarget(operator, vehicle, info, profile, range, speed, operator.rotationYaw);
    }

    private static MCH_EntityAAMissile spawnTestTarget(EntityPlayerMP operator, MCH_EntityAircraft vehicle,
                                                       MCH_WeaponInfo info, String profile, int range, int speed, double bearing) {
        double yaw = Math.toRadians(bearing);
        double elevation = Math.toRadians("dive".equals(profile) ? 40 : 8);
        double horizontal = range * Math.cos(elevation);
        double rise = range * Math.sin(elevation);
        double offset = "cross".equals(profile) ? range * 0.35 : 0;
        double x = vehicle.posX - Math.sin(yaw) * horizontal;
        double z = vehicle.posZ + Math.cos(yaw) * horizontal;
        double dx = vehicle.posX + Math.cos(yaw) * offset - x;
        double dz = vehicle.posZ + Math.sin(yaw) * offset - z;
        MCH_EntityAAMissile test = new MCH_EntityAAMissile(vehicle.worldObj, x, vehicle.posY + 16 + rise, z,
            dx, -rise, dz, (float)Math.toDegrees(Math.atan2(-dx, dz)),
            (float)Math.toDegrees(Math.atan2(rise, Math.hypot(dx, dz))), speed == 0 ? info.acceleration : speed);
        boolean spawned = false;
        try {
            test.testOperator = operator;
            test.fixedTrainingSpeed = speed != 0;
            test.setPower(0);
            test.setInfo(info.name, info);
            if (info.enableChunkLoader && !test.hasChunkTicket()) return null;
            test.setTargetEntity(vehicle);
            spawned = test.targetEntity == vehicle && vehicle.worldObj.spawnEntityInWorld(test);
            return spawned ? test : null;
        } finally {
            // setInfo can allocate a chunk ticket even if Forge cancels the spawn.
            if (!spawned) test.setDead();
        }
    }

    public boolean isSalvoFor(MCH_EntityAircraft vehicle) {
        return testSalvo != null && vehicle != null && targetEntity == vehicle && !isDead
            && MCH_EntityAircraft.getAircraft_RiddenOrControl(testOperator) == vehicle;
    }

    public boolean isTestFor(EntityPlayerMP player) {
        return !isDead && testOperator != null && testOperator == player;
    }

    @Override
    protected int flightLimitTicks() {
        // The longest training run starts 2,000 blocks away at one block per tick.
        return testOperator != null ? 2101 : super.flightLimitTicks();
    }

    @Override
    public boolean checkValid() {
        return testOperator != null || super.checkValid();
    }

    private void finishTest(String result) {
        if (!isDead && !testOperator.isDead) {
            if (testSalvo != null) {
                testSalvo.record(testOperator, result);
                testSalvo = null;
            } else {
                String range = targetEntity == null ? "" : " at " + Math.round(getDistanceToEntity(targetEntity)) + " blocks";
                testOperator.addChatMessage(new ChatComponentText("Missile test: " + result + range + "."));
            }
        }
        setDead();
    }

    @Override
    public void setDead() {
        // An external removal must not prevent the rest of the salvo from reporting.
        if (testSalvo != null && !isDead && !testOperator.isDead) {
            testSalvo.record(testOperator, "cancelled");
        }
        super.setDead();
    }

    @Override
    protected void onIntercepted() {
        if (testOperator != null) finishTest("intercepted");
        else super.onIntercepted();
    }

    @Override
    protected void onImpact(MovingObjectPosition hit, float damageFactor) {
        if (testOperator != null) finishTest("intercepted");
        else super.onImpact(hit, damageFactor);
    }

    @Override
    protected void onUpdateCollided() {
        if (testOperator == null) {
            super.onUpdateCollided();
            return;
        }
        // Only the defending projectile may initiate a hit. Never shoot through terrain or break blocks.
        Vec3 from = Vec3.createVectorHelper(posX, posY, posZ);
        if (worldObj.rayTraceBlocks(from, from.addVector(motionX, motionY, motionZ)) != null) {
            finishTest("blocked by terrain");
        }
    }

    public void onUpdate() {
        if (isDead) return;
        // Retire silently before the base tick can request another chunk or detonate a fuse.
        if (!worldObj.isRemote && spentInterceptor()) {
            setDead();
            return;
        }
        if (testOperator != null) {
            if (testOperator.isDead || testOperator.worldObj != worldObj || getCountOnUpdate() >= flightLimitTicks()
                || !(targetEntity instanceof MCH_EntityAircraft) || targetEntity.isDead
                || ((MCH_EntityAircraft)targetEntity).isDestroyed()
                || MCH_EntityAircraft.getAircraft_RiddenOrControl(testOperator) != targetEntity) {
                finishTest("cancelled");
                return;
            }
            if (getDistanceSqToEntity(targetEntity) <= 32 * 32
                || !isApproaching(targetEntity, posX, posY, posZ, motionX, motionY, motionZ)) {
                finishTest("missed");
                return;
            }
        }
        super.onUpdate();
        if (testOperator != null || isDead) return;

        if (this.getCountOnUpdate() > 4 && this.getInfo() != null && !this.getInfo().disableSmoke && this.isWithinTrajectoryParticleEndTick()) {
            this.spawnExplosionParticle(this.getInfo().trajectoryParticleName, 3, 7.0F * this.getInfo().smokeSize * 0.5F);
        }

        // CLIENT: remember missiles fired by me (for BVR guidance packets later)
        if (worldObj.isRemote && getInfo() != null && getInfo().passiveRadar && getInfo().enableBVR) {
            try {
                EntityPlayer me = tryGetClientPlayer();
                if (me != null) {
                    boolean firedByMe =
                            (this.shootingEntity == me) ||
                                    (this.shootingAircraft != null && me.ridingEntity == this.shootingAircraft);

                    if (firedByMe) {
                        CLIENT_BVR_MISSILES.put(this.getEntityId(), System.currentTimeMillis());
                    }
                }
            } catch (Throwable t) {
                // keep client safe if anything weird happens in obf/env
            }
        }

        // SERVER: guidance
        if (!worldObj.isRemote && this.getInfo() != null) {
            if (this.getInfo().antiRadiationMissile) {
                this.onUpdateArmGuidance();
                return;
            }
            if (super.targetEntity instanceof MCH_EntityAircraft
                && this.ticksExisted % this.getInfo().countermeasureScanInterval == 0) {
                this.tryDivertToCountermeasure();
            }
            if (this.updateRadarNotch()) {
                return;
            }
            boolean dlRelay = this.isDataLinkRelayMode();
            if (super.shootingEntity != null && super.targetEntity != null && !super.targetEntity.isDead) {
                if (dlRelay && (getInfo().passiveRadar || getInfo().semiActiveRadar) && !this.isDataLinkRelaySourceMaintained()) {
                    this.setTargetEntity(null);
                }
            }
            if (super.shootingEntity != null && super.targetEntity != null && !super.targetEntity.isDead) {
                if (dlRelay && this.dlRelayLostTick > 0) {
                    this.dlRelayLostTick = 0;
                }
                // Save last known target info in case we lose it.
                this.lastTargetPosX = super.targetEntity.posX;
                this.lastTargetPosY = super.targetEntity.posY;
                this.lastTargetPosZ = super.targetEntity.posZ;
                this.lastTargetVelX = super.targetEntity.motionX;
                this.lastTargetVelY = super.targetEntity.motionY;
                this.lastTargetVelZ = super.targetEntity.motionZ;
                this.hasLastKnownTarget = true;

                double x = super.posX - super.targetEntity.posX;
                double y = super.posY - super.targetEntity.posY;
                double z = super.posZ - super.targetEntity.posZ;
                double d = x * x + y * y + z * z;

                // Lock range is measured from the ship, which can be well behind the launch cell.
                if (d > 3422500.0D && !withinInterceptorRange()) {
                    if (MCH_RadarDebug.isEnabled()) {
                        MCH_RadarDebug.trace(this.worldObj, this,
                            "msl_death type=AA reason=TARGET_DISTANCE_LIMIT msl=%d target=%d dist=%.1f distSq=%.1f limitSq=3422500.0 pos=(%.1f,%.1f,%.1f) tpos=(%.1f,%.1f,%.1f)",
                            this.getEntityId(),
                            super.targetEntity.getEntityId(),
                            Math.sqrt(d), d,
                            this.posX, this.posY, this.posZ,
                            super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
                    }
                    setDead();
                } else if (getCountOnUpdate() > getInfo().rigidityTime) {
                    guidanceToTarget(super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
                    // A retained TWS contact never enters scanForTargets, which normally signals capture.
                    if (dlRelay && isDataLinkTwsSelectedOnly() && getInfo().activeRadar
                        && !isActiveRadarCaptured() && !isDataLinkActiveRadarDelayPhase()
                        && super.targetEntity != null && d <= (double)getInfo().maxLockOnRange * getInfo().maxLockOnRange) {
                        setActiveRadarCaptured(true);
                    }
                }
            } else {
                if (dlRelay) {
                    // Passive/semi-active datalink missiles lose relay => inertial flight (no autonomous reacquire).
                    if (getInfo().passiveRadar || getInfo().semiActiveRadar) {
                        this.dlRelayLostTick++;
                        if (this.dlRelayLostTick <= DL_RELAY_LOST_GRACE_TICK && this.hasLastKnownTarget) {
                            // Use last known target position + simple prediction during grace period.
                            double time = this.dlRelayLostTick;
                            double tx = this.lastTargetPosX + this.lastTargetVelX * time;
                            double ty = this.lastTargetPosY + this.lastTargetVelY * time;
                            double tz = this.lastTargetPosZ + this.lastTargetVelZ * time;
                            if (getCountOnUpdate() > getInfo().rigidityTime) {
                                guidanceToPos(tx, ty, tz);
                            }
                        } else if (this.dlRelayLostTick > DL_RELAY_LOST_GRACE_TICK) {
                            this.setDataLinkRelayMode(false);
                            this.setActiveRadarCaptured(false);
                            if (MCH_RadarDebug.isEnabled()) {
                                MCH_RadarDebug.trace(this.worldObj, this,
                                    "dl semi/passive relay timeout msl=%d grace=%d",
                                    this.getEntityId(), DL_RELAY_LOST_GRACE_TICK);
                            }
                        } else if (MCH_RadarDebug.isVerbose() && this.dlRelayLostTick == 1) {
                            MCH_RadarDebug.trace(this.worldObj, this,
                                "dl semi/passive relay grace start msl=%d grace=%d",
                                this.getEntityId(), DL_RELAY_LOST_GRACE_TICK);
                        }
                    } else if (getInfo().activeRadar) {
                        this.dlRelayLostTick = 0;
                        if (this.isDataLinkActiveRadarDelayPhase()) {
                            this.setActiveRadarCaptured(false);
                        } else if (this.isActiveRadarCaptured() && ticksExisted % getInfo().scanInterval == 0) {
                            // Active radar missile: autonomous scan starts only after onboard seeker capture phase.
                            scanForTargets();
                        }
                    }
                } else if (this.isSnapshotTargetUsable(3000L)) {
                    // Use snapshot fallback if entity is missing but snapshot is fresh (3 seconds).
                    double time = (System.currentTimeMillis() - this.snapshotLastUpdate) / 50.0;
                    double tx = this.snapshotPosX + this.snapshotVelX * time;
                    double ty = this.snapshotPosY + this.snapshotVelY * time;
                    double tz = this.snapshotPosZ + this.snapshotVelZ * time;
                    if (getCountOnUpdate() > getInfo().rigidityTime) {
                        guidanceToPos(tx, ty, tz);
                    }
                } else if ((getInfo().activeRadar || getInfo().passiveRadar || getInfo().semiActiveRadar)
                    && ticksExisted % getInfo().scanInterval == 0) {
                    if ((getInfo().passiveRadar || getInfo().semiActiveRadar) && this.wasDataLinkRelayEverEnabled()) {
                        return;
                    }
                    this.dlRelayLostTick = 0;
                    scanForTargets();
                }
            }
        }
    }

    private boolean isArmEmitterRadiating(Entity target) {
        if (!(target instanceof MCH_EntityAircraft)) {
            return false;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft) target;
        return isArmEmitterRadiatingSource(ac);
    }

    private void saveArmLastKnownFromTarget(Entity target) {
        this.lastTargetPosX = target.posX;
        this.lastTargetPosY = target.posY;
        this.lastTargetPosZ = target.posZ;
        this.lastTargetVelX = target.motionX;
        this.lastTargetVelY = target.motionY;
        this.lastTargetVelZ = target.motionZ;
        this.hasLastKnownTarget = true;
    }

    private void guideArmToPosition(double tx, double ty, double tz) {
        if (armHojCepActive) {
            tx += (super.rand.nextDouble() - 0.5D) * 14.0D;
            tz += (super.rand.nextDouble() - 0.5D) * 14.0D;
        }
        guidanceToPosWithCruise(tx, ty, tz);
    }

    private void onUpdateArmGuidance() {
        boolean hasValidTarget = super.shootingEntity != null && super.targetEntity != null && !super.targetEntity.isDead;
        if (hasValidTarget && isArmEmitterRadiating(super.targetEntity)) {
            this.armGuidanceState = ARM_STATE_HOMING;
            this.armLastRadiationSeenTick = this.ticksExisted;
            saveArmLastKnownFromTarget(super.targetEntity);
            double x = super.posX - super.targetEntity.posX;
            double y = super.posY - super.targetEntity.posY;
            double z = super.posZ - super.targetEntity.posZ;
            double d = x * x + y * y + z * z;
            if (d > 3422500.0D) {
                if (MCH_RadarDebug.isEnabled()) {
                    MCH_RadarDebug.trace(this.worldObj, this,
                        "msl_death type=AA_ARM reason=TARGET_DISTANCE_LIMIT msl=%d target=%d dist=%.1f distSq=%.1f limitSq=3422500.0 pos=(%.1f,%.1f,%.1f) tpos=(%.1f,%.1f,%.1f)",
                        this.getEntityId(),
                        super.targetEntity.getEntityId(),
                        Math.sqrt(d), d,
                        this.posX, this.posY, this.posZ,
                        super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
                }
                setDead();
                return;
            }
            if (getCountOnUpdate() > getInfo().rigidityTime) {
                guideArmToPosition(super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
            }
            return;
        }

        if (super.targetEntity != null && !isArmEmitterRadiating(super.targetEntity)) {
            this.setTargetEntity(null);
        }
        if (super.targetEntity == null) {
            // ARM seeker reacquires radiation source continuously (not gated by scanInterval).
            scanForTargets();
        }
        hasValidTarget = super.shootingEntity != null && super.targetEntity != null && !super.targetEntity.isDead;
        if (hasValidTarget && isArmEmitterRadiating(super.targetEntity)) {
            this.armGuidanceState = ARM_STATE_HOMING;
            this.armLastRadiationSeenTick = this.ticksExisted;
            saveArmLastKnownFromTarget(super.targetEntity);
            if (getCountOnUpdate() > getInfo().rigidityTime) {
                guideArmToPosition(super.targetEntity.posX, super.targetEntity.posY, super.targetEntity.posZ);
            }
            return;
        }

        int lostTick = this.armLastRadiationSeenTick < 0 ? Integer.MAX_VALUE : this.ticksExisted - this.armLastRadiationSeenTick;
        int armGraceTick = Math.max(0, getInfo().armEmitterLostGraceTick);
        int armMemoryTick = Math.max(0, getInfo().armMemoryTimeTick);
        if (this.hasLastKnownTarget && lostTick <= armGraceTick + armMemoryTick) {
            this.armGuidanceState = ARM_STATE_MEMORY;
            if (getCountOnUpdate() > getInfo().rigidityTime) {
                // Memory phase keeps flying to the last radiating coordinate only.
                guideArmToPosition(this.lastTargetPosX, this.lastTargetPosY, this.lastTargetPosZ);
            }
            return;
        }

        this.armGuidanceState = ARM_STATE_LOST;
        if (super.targetEntity != null) {
            this.setTargetEntity(null);
        }
    }


    public MCH_BulletModel getDefaultBulletModel() {
        return MCH_DefaultBulletModels.AAMissile;
    }

    @Override
    public boolean canLockEntity(Entity var1) {
        return false;
    }
}
