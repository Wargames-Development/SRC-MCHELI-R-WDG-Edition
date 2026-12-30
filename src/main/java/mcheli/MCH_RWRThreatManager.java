package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.mob.MCH_EntityGunner;
import mcheli.network.packets.PacketRWRThreatSync;
import mcheli.plane.MCP_EntityPlane;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_IMissile;
import mcheli.weapon.MCH_WeaponInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MCH_RWRThreatManager {

    private static final long LOCK_REPORT_EXPIRE_TICK = 40L;
    private static final int MIN_SCAN_DISTANCE = 15;
    private static final int LOCK_EVENT_TTL_TICK = 8;
    private static final int SEARCH_EVENT_TTL_TICK = 40;
    private static final int MISSILE_EVENT_TTL_TICK = 8;
    private static final int MAX_RADAR_SCAN_TICK = 400;
    private static final long SCAN_COUNTER_STALE_TICK = 400L;
    private static final long THREAT_STALE_TICK = 200L;
    private final Map<Integer, RadarTrackingReport> trackingReports = new ConcurrentHashMap<Integer, RadarTrackingReport>();
    private final Map<Integer, RadarTrackingReport> gunnerTrackingReports = new ConcurrentHashMap<Integer, RadarTrackingReport>();
    private final Map<Long, Integer> scanHitCounters = new HashMap<Long, Integer>();
    private final Map<Long, Long> scanPairLastSlot = new HashMap<Long, Long>();
    private final Map<Long, Long> scanPairLastTouchedTick = new HashMap<Long, Long>();
    private final Map<ThreatKey, ActiveThreatState> activeThreats = new HashMap<ThreatKey, ActiveThreatState>();
    private long snapshotSeq = 0L;
    private volatile long threatManagerTick = 0L;

    public long getCurrentTick() {
        return this.threatManagerTick;
    }

    public void reportRadarTracking(EntityPlayerMP reporter, int emitterAircraftId, int trackingTargetId) {
        if (reporter == null || reporter.worldObj == null || emitterAircraftId <= 0) {
            return;
        }
        Entity emitter = reporter.worldObj.getEntityByID(emitterAircraftId);
        if (!(emitter instanceof MCH_EntityAircraft)) {
            return;
        }
        MCH_EntityAircraft ac = (MCH_EntityAircraft) emitter;
        if (!isReporterControllingAircraft(ac, reporter)) {
            return;
        }
        long now = this.threatManagerTick;
        if (trackingTargetId <= 0 || !canEmitRadarThreat(ac)
            || !validRadarTarget(ac, reporter.worldObj.getEntityByID(trackingTargetId))) {
            trackingReports.remove(emitterAircraftId);
        } else {
            trackingReports.put(emitterAircraftId, new RadarTrackingReport(trackingTargetId, now + LOCK_REPORT_EXPIRE_TICK));
        }
    }

    public void reportGunnerTracking(MCH_EntityAircraft emitter, Entity tracker, Entity targetEntity) {
        if (emitter == null || emitter.worldObj == null) {
            return;
        }
        int emitterAircraftId = emitter.getEntityId();
        if (emitterAircraftId <= 0) {
            return;
        }
        if (!canEmitRadarThreat(emitter)) {
            gunnerTrackingReports.remove(emitterAircraftId);
            return;
        }
        if (tracker != null && emitter.getSeatIdByEntity(tracker) < 0) {
            return;
        }
        long now = this.threatManagerTick;
        MCH_EntityAircraft target = resolveThreatReceiverAircraft(targetEntity);
        if (!validRadarTarget(emitter, target)) {
            gunnerTrackingReports.remove(emitterAircraftId);
            return;
        }
        gunnerTrackingReports.put(emitterAircraftId, new RadarTrackingReport(target.getEntityId(), now + LOCK_REPORT_EXPIRE_TICK));
    }

    private boolean validRadarTarget(MCH_EntityAircraft emitter, Entity entity) {
        if (entity == null || entity == emitter || entity.isDead || entity.worldObj != emitter.worldObj) return false;
        if (!(entity instanceof MCH_EntityAircraft)) return true;
        MCH_EntityAircraft target = (MCH_EntityAircraft)entity;
        return !target.isDestroyed() && !isSameTeam(emitter, target)
            && MCH_RadarSignature.inRange(emitter.getAcInfo(), target.getAcInfo(),
                emitter.posX - target.posX, emitter.posY - target.posY, emitter.posZ - target.posZ, target.rotationYaw);
    }

    // Recheck both sources even when one is masked by a higher priority report.
    void validateRadarTracks(MCH_EntityAircraft emitter) {
        validateReport(emitter, trackingReports);
        validateReport(emitter, gunnerTrackingReports);
    }

    private void validateReport(MCH_EntityAircraft emitter, Map<Integer, RadarTrackingReport> reports) {
        int id = emitter.getEntityId();
        RadarTrackingReport report = reports.get(id);
        if (report != null && !validRadarTarget(emitter, emitter.worldObj.getEntityByID(report.targetEntityId))) {
            // A packet may have replaced this report since the lookup.
            reports.remove(id, report);
        }
    }

    public String getEmitterTrackingDebugLine(int emitterAircraftId) {
        if (emitterAircraftId <= 0) {
            return "tracking emitterId=invalid";
        }
        long now = this.threatManagerTick;
        RadarTrackingReport packet = trackingReports.get(emitterAircraftId);
        RadarTrackingReport gunner = gunnerTrackingReports.get(emitterAircraftId);
        String packetTarget = (packet != null && packet.expireTick >= now && packet.targetEntityId > 0) ? String.valueOf(packet.targetEntityId) : "-";
        long packetTtl = (packet != null && packet.expireTick >= now) ? (packet.expireTick - now) : -1L;
        String gunnerTarget = (gunner != null && gunner.expireTick >= now && gunner.targetEntityId > 0) ? String.valueOf(gunner.targetEntityId) : "-";
        long gunnerTtl = (gunner != null && gunner.expireTick >= now) ? (gunner.expireTick - now) : -1L;
        return String.format(Locale.ROOT, "tracking emitter=%d packetTarget=%s packetTtl=%d gunnerTarget=%s gunnerTtl=%d",
            emitterAircraftId, packetTarget, packetTtl, gunnerTarget, gunnerTtl);
    }

    public boolean isEmitterTrackingTarget(int emitterAircraftId, int targetEntityId, long now) {
        if (emitterAircraftId <= 0 || targetEntityId <= 0) {
            return false;
        }
        TrackingSource tracking = selectTrackingSource(emitterAircraftId, now);
        // Weapon packets may read this on Netty; world traversal stays on the server tick.
        if (MCH_RadarTerrain.isKnownBlocked(emitterAircraftId, targetEntityId)) return false;
        return tracking != null
            && tracking.report != null
            && tracking.report.targetEntityId == targetEntityId
            && tracking.report.expireTick >= now;
    }

    // Only an already-launched SARH round can use this check. It grants no
    // launch authority and does not replace the operator's current radar track.
    public boolean canMaintainIllumination(MCH_EntityAircraft emitter, Entity target) {
        if (!canEmitRadarThreat(emitter) || emitter.isDead || !validRadarTarget(emitter, target)
            || emitter.worldObj.getEntityByID(emitter.getEntityId()) != emitter
            || emitter.worldObj.getEntityByID(target.getEntityId()) != target
            || (target instanceof MCH_EntityAircraft && isTargetCountermeasureActive((MCH_EntityAircraft)target))) return false;
        return isTargetInsideScanCone(emitter, target, emitter.getAcInfo().radarMaxTargetRange,
            emitter.getAcInfo().radarTrackAzimuthDeg, emitter.getAcInfo().radarTrackElevationDeg)
            && !MCH_RadarTerrain.isBlocked(emitter, target);
    }

    // A TWS selection is launch intent only. Never publish it as a hard lock to the receiver.
    public boolean canEngageTwsAirContact(MCH_EntityAircraft emitter, Entity target) {
        return canEngageTwsAirContact(emitter, target, null);
    }

    public boolean canEngageTwsAirContact(MCH_EntityAircraft emitter, Entity target, MCH_WeaponInfo weapon) {
        // The launch check also validates the operator, ownership and closing direction.
        boolean missile = weapon != null && ((weapon.interceptIncomingMissiles && weapon.canLockMissile)
            || (emitter instanceof MCP_EntityPlane && weapon.isFighterInterceptor()))
            && target instanceof MCH_IMissile && target instanceof MCH_EntityBaseBullet
            && ((MCH_EntityBaseBullet)target).isInterceptable();
        if (!(target instanceof MCP_EntityPlane || target instanceof MCH_EntityHeli || missile)
            || !canEmitRadarThreat(emitter) || !validRadarTarget(emitter, target)
            || selectTrackingSource(emitter.getEntityId(), threatManagerTick) != null
            || MCH_RadarTerrain.isKnownBlocked(emitter.getEntityId(), target.getEntityId())) {
            return false;
        }
        double range = emitter.getAcInfo().radarMaxTargetRange;
        return (missile || !isTargetCountermeasureActive((MCH_EntityAircraft)target))
            && isTargetInsideScanCone(emitter, target, range > 0 ? range : 4096.0D,
                emitter.getAcInfo().radarScanAzimuthDeg, emitter.getAcInfo().radarScanElevationDeg);
    }

    public void serverTick() {
        this.threatManagerTick++;
        WorldServer[] worlds = MinecraftServer.getServer().worldServers;
        if (worlds == null) {
            return;
        }
        long now = this.threatManagerTick;
        boolean shouldWatchLog = MCH_RadarDebug.isRwrWatchEnabled()
            && now % Math.max(1, MCH_RadarDebug.getRwrWatchIntervalTick()) == 0L;
        int activeTrackingReports = 0;
        int activeGunnerTrackingReports = 0;
        int gunnerAircraftTargets = 0;
        snapshotSeq++;
        for (WorldServer world : worlds) {
            if (world == null) {
                continue;
            }
            @SuppressWarnings("unchecked")
            List<Entity> loaded = world.loadedEntityList;
            // Keep the world's iteration order, including ineligible targets for scan-slot accounting.
            List<MCH_EntityAircraft> aircraft = new ArrayList<>();
            for (Entity entity : loaded) {
                if (entity instanceof MCH_EntityAircraft) aircraft.add((MCH_EntityAircraft) entity);
            }
            for (MCH_EntityAircraft emitter : aircraft) {
                if (!canEmitRadarThreat(emitter)) {
                    trackingReports.remove(emitter.getEntityId());
                    gunnerTrackingReports.remove(emitter.getEntityId());
                    continue;
                }
                validateRadarTracks(emitter);
                if (shouldWatchLog) {
                    RadarTrackingReport report = trackingReports.get(emitter.getEntityId());
                    if (report != null && report.expireTick >= now && report.targetEntityId > 0) {
                        activeTrackingReports++;
                    }
                    RadarTrackingReport gunnerReport = gunnerTrackingReports.get(emitter.getEntityId());
                    if (gunnerReport != null && gunnerReport.expireTick >= now && gunnerReport.targetEntityId > 0) {
                        activeGunnerTrackingReports++;
                    }
                    gunnerAircraftTargets += countGunnerAircraftTargets(emitter);
                }
                emitScanThreatForEmitter(emitter, aircraft, now);
                emitLockThreatForEmitter(emitter, now);
            }
            emitMissileThreats(world, loaded, now);
        }
        if (shouldWatchLog) {
            MCH_RadarDebug.appendManual(
                "RWRWATCH-SV tick=%d trackingReports=%d gunnerAircraftTargets=%d activeThreats=%d",
                now, activeTrackingReports + activeGunnerTrackingReports, gunnerAircraftTargets, activeThreats.size()
            );
        }
        cleanup(now);
        dispatchThreatTables(now);
    }

    private void emitScanThreatForEmitter(MCH_EntityAircraft emitter, List<MCH_EntityAircraft> aircraft, long now) {
        if (emitter.getAcInfo() == null) {
            return;
        }
        double maxRange = emitter.getAcInfo().radarMaxTargetRange > 0.0F ? emitter.getAcInfo().radarMaxTargetRange : 4096.0D;
        float scanAz = Math.max(0.0F, Math.min(360.0F, emitter.getAcInfo().radarScanAzimuthDeg));
        float scanEl = Math.max(0.0F, Math.min(180.0F, emitter.getAcInfo().radarScanElevationDeg));
        int radarScanTick = normalizeRadarScanTick(emitter.getAcInfo().radarScanTick);
        int hitNeed = getScanHitNeed(radarScanTick);
        long scanSlot = now / radarScanTick;
        String sourceName = getEmitterRwrName(emitter);
        for (MCH_EntityAircraft target : aircraft) {
            if (target == emitter) continue;
            long key = toPairKey(emitter.getEntityId(), target.getEntityId());
            Long lastSlot = scanPairLastSlot.get(key);
            if (lastSlot != null && lastSlot.longValue() == scanSlot) {
                continue;
            }
            scanPairLastSlot.put(key, scanSlot);
            scanPairLastTouchedTick.put(key, now);
            if (!isTargetRwrReceivable(target)) {
                continue;
            }
            if (isSameTeam(emitter, target)) {
                continue;
            }
            if (!isTargetInsideScanCone(emitter, target, maxRange, scanAz, scanEl)
                || MCH_RadarTerrain.isBlocked(emitter, target)) {
                decreaseScanHitCounter(emitter.getEntityId(), target.getEntityId());
                continue;
            }
            int hit = scanHitCounters.containsKey(key) ? scanHitCounters.get(key) + 1 : 1;
            if (hit >= hitNeed) {
                scanHitCounters.put(key, 0);
                touchThreat(target, emitter.getEntityId(), getEmitterKind(emitter), MCH_RWRThreatEvent.MODE_SEARCH,
                    sourceName, now, SEARCH_EVENT_TTL_TICK, 0.85F, maxRange);
            } else {
                scanHitCounters.put(key, hit);
            }
        }
    }

    private void emitLockThreatForEmitter(MCH_EntityAircraft emitter, long now) {
        TrackingSource tracking = selectTrackingSource(emitter.getEntityId(), now);
        if (tracking == null || tracking.report == null) {
            return;
        }
        RadarTrackingReport report = tracking.report;
        if (report.targetEntityId <= 0 || emitter.worldObj == null) {
            return;
        }
        Entity targetEntity = emitter.worldObj.getEntityByID(report.targetEntityId);
        if (!(targetEntity instanceof MCH_EntityAircraft)) {
            return;
        }
        MCH_EntityAircraft target = (MCH_EntityAircraft) targetEntity;
        if (MCH_RadarTerrain.isBlocked(emitter, target)) {
            return;
        }
        if (!isTargetRwrReceivable(target) || isSameTeam(emitter, target)) {
            return;
        }
        if (isTargetCountermeasureActive(target)) {
            return;
        }
        String sourceName = getEmitterRwrName(emitter);
        touchThreat(target, emitter.getEntityId(), getEmitterKind(emitter), MCH_RWRThreatEvent.MODE_STT,
            sourceName, now, LOCK_EVENT_TTL_TICK, 1.0F,
            emitter.getAcInfo().radarMaxTargetRange > 0.0F ? emitter.getAcInfo().radarMaxTargetRange : 4096.0D);
        if (MCH_RadarDebug.isRwrWatchEnabled() && now % Math.max(1, MCH_RadarDebug.getRwrWatchIntervalTick()) == 0L) {
            MCH_RadarDebug.appendManual(
                "RWRLOCK emitter=%d target=%d source=%s ttl=%d",
                emitter.getEntityId(), target.getEntityId(), tracking.source, LOCK_EVENT_TTL_TICK
            );
        }
    }

    private TrackingSource selectTrackingSource(int emitterAircraftId, long now) {
        RadarTrackingReport packet = trackingReports.get(emitterAircraftId);
        if (packet != null && packet.expireTick >= now && packet.targetEntityId > 0) {
            return new TrackingSource(packet, "packet_report");
        }
        RadarTrackingReport gunner = gunnerTrackingReports.get(emitterAircraftId);
        if (gunner != null && gunner.expireTick >= now && gunner.targetEntityId > 0) {
            return new TrackingSource(gunner, "gunner_report");
        }
        return null;
    }

    private int countGunnerAircraftTargets(MCH_EntityAircraft emitter) {
        if (emitter == null) {
            return 0;
        }
        int count = 0;
        count += countGunnerAircraftTargetOnEntity(emitter, emitter.getRiddenByEntity());
        for (int sid = 1; sid <= emitter.getSeatNum(); sid++) {
            count += countGunnerAircraftTargetOnEntity(emitter, emitter.getEntityBySeatId(sid));
        }
        return count;
    }

    private int countGunnerAircraftTargetOnEntity(MCH_EntityAircraft emitter, Entity crew) {
        if (!(crew instanceof MCH_EntityGunner)) {
            return 0;
        }
        MCH_EntityGunner gunner = (MCH_EntityGunner) crew;
        MCH_EntityAircraft target = resolveThreatReceiverAircraft(gunner.targetEntity);
        if (target == null || target == emitter || isSameTeam(emitter, target)) {
            return 0;
        }
        return 1;
    }

    private void emitMissileThreats(WorldServer world, List<Entity> loaded, long now) {
        if (world == null || loaded == null) {
            return;
        }
        for (Entity e : loaded) {
            if (!(e instanceof MCH_EntityBaseBullet) || !(e instanceof MCH_IMissile)) {
                continue;
            }
            MCH_EntityBaseBullet bullet = (MCH_EntityBaseBullet) e;
            if (bullet.isDead || bullet.targetEntity == null || bullet.targetEntity.isDead) {
                continue;
            }
            if (!bullet.isActiveRadarCaptured() && bullet.isDataLinkRelayMode() && bullet.isDataLinkTwsSelectedOnly()) continue;
            if (bullet.shootingAircraft instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft shooter = (MCH_EntityAircraft) bullet.shootingAircraft;
                if (isTargetRwrReceivable(shooter)) {
                    touchThreatFromPosition(shooter, shooter.getEntityId(), MCH_RWRThreatEvent.EMITTER_MISSILE,
                        MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK, "MSL", bullet.posX, bullet.posY, bullet.posZ, now, 1, 1.0F);
                }
            }
            MCH_EntityAircraft target = resolveThreatReceiverAircraft(bullet.targetEntity);
            if (!isTargetRwrReceivable(target) || target.worldObj != world) {
                continue;
            }
            byte mode;
            if (bullet.isActiveRadarCaptured()) {
                mode = MCH_RWRThreatEvent.MODE_MSL_ACTIVE;
            } else if (bullet.isDataLinkRelayMode()) {
                mode = MCH_RWRThreatEvent.MODE_MSL_DATALINK;
            } else {
                mode = MCH_RWRThreatEvent.MODE_MSL_ACTIVE;
            }
            int emitterId = bullet.getEntityId();
            if (bullet.shootingAircraft != null) {
                emitterId = bullet.shootingAircraft.getEntityId();
            } else if (bullet.shootingEntity != null) {
                emitterId = bullet.shootingEntity.getEntityId();
            }
            String sourceName = bullet.nameOnRWR != null && !bullet.nameOnRWR.trim().isEmpty() ? bullet.nameOnRWR.trim() : "MSL";
            touchThreatFromPosition(target, emitterId, MCH_RWRThreatEvent.EMITTER_MISSILE, mode, sourceName,
                bullet.posX, bullet.posY, bullet.posZ, now, MISSILE_EVENT_TTL_TICK, 1.0F);
        }
    }

    private MCH_EntityAircraft resolveThreatReceiverAircraft(Entity targetEntity) {
        if (targetEntity == null || targetEntity.isDead) {
            return null;
        }
        if (targetEntity instanceof MCH_EntityAircraft) {
            return (MCH_EntityAircraft) targetEntity;
        }
        if (targetEntity instanceof EntityPlayer) {
            return MCH_EntityAircraft.getAircraft_RiddenOrControl((EntityPlayer) targetEntity);
        }
        if (targetEntity.ridingEntity instanceof MCH_EntityAircraft) {
            return (MCH_EntityAircraft) targetEntity.ridingEntity;
        }
        if (targetEntity.ridingEntity instanceof MCH_EntitySeat) {
            return ((MCH_EntitySeat) targetEntity.ridingEntity).getParent();
        }
        return null;
    }

    private void touchThreat(MCH_EntityAircraft receiver, int emitterId, byte emitterKind, byte mode,
                             String sourceName, long now, int ttlTick, float confidence, double maxRange) {
        if (receiver == null || receiver.worldObj == null) {
            return;
        }
        Entity emitter = receiver.worldObj.getEntityByID(emitterId);
        if (emitter == null) {
            return;
        }
        touchThreatFromPosition(receiver, emitterId, emitterKind, mode, sourceName,
            emitter.posX, emitter.posY, emitter.posZ, now, ttlTick, confidence);
    }

    private void touchThreatFromPosition(MCH_EntityAircraft receiver, int emitterId, byte emitterKind, byte mode,
                                         String sourceName, double ex, double ey, double ez,
                                         long now, int ttlTick, float confidence) {
        if (receiver == null) {
            return;
        }
        ThreatKey key = new ThreatKey(receiver.getEntityId(), emitterId, mode);
        double dx = ex - receiver.posX;
        double dy = ey - receiver.posY;
        double dz = ez - receiver.posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float bearing = getRelativeBearing(receiver, dx, dz);
        float strength = (float) Math.max(0.0D, Math.min(1.0D, 1.0D - distance / 4096.0D));
        ActiveThreatState state = activeThreats.get(key);
        if (state == null) {
            state = new ActiveThreatState();
            activeThreats.put(key, state);
        }
        state.key = key;
        state.emitterKind = emitterKind;
        state.sourceName = sourceName != null && !sourceName.trim().isEmpty() ? sourceName.trim() : "?";
        state.bearingDeg = bearing;
        state.distanceMeters = (float) distance;
        state.strength = MCH_RWRThreatEvent.clamp01(strength);
        state.confidence = MCH_RWRThreatEvent.clamp01(confidence);
        state.expireTick = Math.max(state.expireTick, now + Math.max(1, ttlTick));
        state.lastTouchTick = now;
    }

    private void dispatchThreatTables(long now) {
        @SuppressWarnings("unchecked")
        List<EntityPlayerMP> players = MinecraftServer.getServer().getConfigurationManager().playerEntityList;
        if (players == null) {
            return;
        }
        Map<Integer, List<ActiveThreatState>> byReceiver = null;
        for (EntityPlayerMP player : players) {
            if (player == null || player.isDead) {
                continue;
            }
            MCH_EntityAircraft ac = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
            if (ac == null || !isTargetRwrReceivable(ac)) {
                continue;
            }
            if (byReceiver == null) byReceiver = indexThreats(now);
            List<MCH_RWRThreatEvent> events = collectThreatEvents(byReceiver.get(ac.getEntityId()), now);
            MCH_RWRThreatTable table = new MCH_RWRThreatTable(ac.getEntityId(), snapshotSeq, events);
            MCH_MOD.getPacketHandler().sendTo(new PacketRWRThreatSync(table), player);
        }
    }

    // Built after cleanup, only if a player can receive a table. Preserve encounter order for tied priorities.
    private Map<Integer, List<ActiveThreatState>> indexThreats(long now) {
        if (activeThreats.isEmpty()) return Collections.emptyMap();
        Map<Integer, List<ActiveThreatState>> byReceiver = new HashMap<>();
        for (ActiveThreatState s : activeThreats.values()) {
            if (s == null || s.key == null || s.expireTick < now) continue;
            if (s.key.mode == MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK && s.lastTouchTick != now) continue;
            byReceiver.computeIfAbsent(s.key.receiverId, id -> new ArrayList<>()).add(s);
        }
        return byReceiver;
    }

    private List<MCH_RWRThreatEvent> collectThreatEvents(List<ActiveThreatState> states, long now) {
        if (states == null) return Collections.emptyList();
        List<MCH_RWRThreatEvent> list = new ArrayList<>(states.size());
        for (ActiveThreatState s : states) {
            int ttl = (int) Math.max(1L, s.expireTick - now);
            list.add(new MCH_RWRThreatEvent(
                s.key.emitterId,
                s.emitterKind,
                s.key.mode,
                s.bearingDeg,
                s.strength,
                ttl,
                s.confidence,
                s.distanceMeters,
                s.sourceName
            ));
        }
        Collections.sort(list, new Comparator<MCH_RWRThreatEvent>() {
            @Override
            public int compare(MCH_RWRThreatEvent a, MCH_RWRThreatEvent b) {
                int pa = threatPriority(a.threatMode);
                int pb = threatPriority(b.threatMode);
                if (pa != pb) {
                    return Integer.compare(pb, pa);
                }
                return Float.compare(a.distanceMeters, b.distanceMeters);
            }
        });
        if (list.size() > 12) {
            return new ArrayList<MCH_RWRThreatEvent>(list.subList(0, 12));
        }
        return list;
    }

    private int threatPriority(byte mode) {
        if (mode == MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK) return 5;
        if (mode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE || mode == MCH_RWRThreatEvent.MODE_MSL_DATALINK) {
            return 4;
        }
        if (mode == MCH_RWRThreatEvent.MODE_STT) {
            return 3;
        }
        if (mode == MCH_RWRThreatEvent.MODE_TRACK) {
            return 2;
        }
        return 1;
    }

    private float getRelativeBearing(MCH_EntityAircraft receiver, double dx, double dz) {
        // Keep handedness consistent with radar projection: right positive, left negative.
        double absYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double yaw = interpolateRotation(receiver.prevRotationYaw, receiver.rotationYaw, 1.0F);
        double rel = absYaw - yaw;
        while (rel > 180.0D) {
            rel -= 360.0D;
        }
        while (rel < -180.0D) {
            rel += 360.0D;
        }
        return (float) rel;
    }

    private byte getEmitterKind(MCH_EntityAircraft emitter) {
        if (emitter instanceof MCH_EntityAircraft) {
            return MCH_RWRThreatEvent.EMITTER_AIRCRAFT;
        }
        return MCH_RWRThreatEvent.EMITTER_GROUND_VEHICLE;
    }

    private boolean canEmitRadarThreat(MCH_EntityAircraft ac) {
        return ac != null
            && ac.getAcInfo() != null
            && ac.getAcInfo().enableRadar
            && ac.isRadarEnabledRuntime()
            && isAircraftMannedForEmission(ac)
            && !ac.isDestroyed();
    }

    private boolean isAircraftMannedForEmission(MCH_EntityAircraft ac) {
        if (ac == null) {
            return false;
        }
        if (ac.getRiddenByEntity() != null) {
            return true;
        }
        for (int sid = 1; sid <= ac.getSeatNum(); sid++) {
            if (ac.getEntityBySeatId(sid) != null) {
                return true;
            }
        }
        return false;
    }

    private boolean isReporterControllingAircraft(MCH_EntityAircraft ac, EntityPlayerMP reporter) {
        if (ac == null || reporter == null) {
            return false;
        }
        if (ac.getRiddenByEntity() == reporter) {
            return true;
        }
        MCH_EntityAircraft controlled = MCH_EntityAircraft.getAircraft_RiddenOrControl(reporter);
        if (controlled != null && controlled.getEntityId() == ac.getEntityId()) {
            return true;
        }
        if (reporter.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat) reporter.ridingEntity;
            if (seat.getParent() != null && seat.getParent().getEntityId() == ac.getEntityId()) {
                return true;
            }
        }
        return ac.getSeatIdByEntity(reporter) >= 0;
    }

    private boolean isTargetRwrReceivable(MCH_EntityAircraft target) {
        return target != null && target.getAcInfo() != null && target.getAcInfo().hasRWR;
    }

    private boolean isTargetCountermeasureActive(MCH_EntityAircraft target) {
        if (target == null || target.getAcInfo() == null) {
            return false;
        }
        return target.isECMJammerUsing()
            || target.jammingTick > 0
            ;
    }

    private boolean isTargetInsideScanCone(MCH_EntityAircraft emitter, Entity target, double maxRange, float scanAzDeg, float scanElDeg) {
        double dx = target.posX - emitter.posX;
        double dy = target.posY - emitter.posY;
        double dz = target.posZ - emitter.posZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < MIN_SCAN_DISTANCE * MIN_SCAN_DISTANCE || distSq > maxRange * maxRange) {
            return false;
        }
        if (target instanceof MCH_EntityAircraft) {
            MCH_EntityAircraft aircraft = (MCH_EntityAircraft)target;
            if (MCH_RadarSignature.hasReducedAspect(aircraft.getAcInfo())
                && !MCH_RadarSignature.inRange(emitter.getAcInfo(), aircraft.getAcInfo(), -dx, -dy, -dz, target.rotationYaw)) {
                return false;
            }
        }
        double yaw = Math.toRadians(interpolateRotation(emitter.prevRotationYaw, emitter.rotationYaw, 1.0F));
        double pitch = Math.toRadians(interpolateRotation(emitter.prevRotationPitch, emitter.rotationPitch, 1.0F));
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double forwardPitch = Math.toDegrees(Math.atan2(fy, Math.sqrt(fx * fx + fz * fz)));
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz <= 1.0E-6D) {
            horiz = 1.0E-6D;
        }
        double targetPitch = Math.toDegrees(Math.atan2(dy, horiz));
        double relElev = targetPitch - forwardPitch;

        double fhl = Math.sqrt(fx * fx + fz * fz);
        if (fhl <= 1.0E-6D) {
            return false;
        }
        double fhx = fx / fhl;
        double fhz = fz / fhl;
        double thx = dx / horiz;
        double thz = dz / horiz;
        double dot = fhx * thx + fhz * thz;
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        double relAz = Math.toDegrees(Math.acos(dot));
        double crossY = fhx * thz - fhz * thx;
        if (crossY < 0.0D) {
            relAz = -relAz;
        }
        if (Math.abs(relAz) > scanAzDeg * 0.5D) {
            return false;
        }
        String coverage = emitter.getAcInfo().radarElevationCoverage;
        if ("FULL".equalsIgnoreCase(coverage)) {
            return Math.abs(relElev) <= scanElDeg * 0.5D;
        }
        if ("DOWN_ONLY".equalsIgnoreCase(coverage)) {
            return relElev <= 0.0D && relElev >= -scanElDeg;
        }
        return relElev >= 0.0D && relElev <= scanElDeg;
    }

    private int getScanHitNeed(int radarScanTick) {
        if (radarScanTick >= 80) {
            return 1;
        }
        if (radarScanTick > 20) {
            return 2;
        }
        return 4;
    }

    private int normalizeRadarScanTick(int radarScanTick) {
        if (radarScanTick <= 0) {
            return 1;
        }
        return Math.min(radarScanTick, MAX_RADAR_SCAN_TICK);
    }

    private void decreaseScanHitCounter(int emitterId, int targetId) {
        long key = toPairKey(emitterId, targetId);
        Integer hit = scanHitCounters.get(key);
        if (hit == null || hit.intValue() <= 0) {
            return;
        }
        int next = hit.intValue() - 1;
        if (next <= 0) {
            scanHitCounters.remove(key);
        } else {
            scanHitCounters.put(key, next);
        }
    }

    private boolean isSameTeam(MCH_EntityAircraft emitter, MCH_EntityAircraft target) {
        if (emitter == null || target == null) {
            return false;
        }
        Entity eOp = getPrimaryOperator(emitter);
        Entity tOp = getPrimaryOperator(target);
        if (!(eOp instanceof EntityLivingBase) || !(tOp instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase a = (EntityLivingBase) eOp;
        EntityLivingBase b = (EntityLivingBase) tOp;
        return a.getTeam() != null && b.getTeam() != null && a.isOnSameTeam(b);
    }

    private Entity getPrimaryOperator(MCH_EntityAircraft ac) {
        if (ac == null) {
            return null;
        }
        Entity pilot = ac.getRiddenByEntity();
        if (pilot instanceof EntityLivingBase) {
            return pilot;
        }
        for (int sid = 1; sid <= ac.getSeatNum(); sid++) {
            Entity crew = ac.getEntityBySeatId(sid);
            if (crew instanceof EntityLivingBase) {
                return crew;
            }
        }
        return null;
    }

    private String getEmitterRwrName(MCH_EntityAircraft emitter) {
        if (emitter == null || emitter.getAcInfo() == null) {
            return "?";
        }
        String n = emitter.getAcInfo().nameOnRWR;
        if (n == null || n.trim().isEmpty()) {
            return "?";
        }
        return n.trim();
    }

    private void cleanup(long now) {
        trackingReports.entrySet().removeIf(e -> e.getValue() == null || e.getValue().expireTick < now);
        gunnerTrackingReports.entrySet().removeIf(e -> e.getValue() == null || e.getValue().expireTick < now);
        scanPairLastTouchedTick.entrySet().removeIf(e -> e.getValue() == null || now - e.getValue() > SCAN_COUNTER_STALE_TICK);
        scanPairLastSlot.entrySet().removeIf(e -> !scanPairLastTouchedTick.containsKey(e.getKey()));
        scanHitCounters.entrySet().removeIf(e -> !scanPairLastTouchedTick.containsKey(e.getKey()));
        Iterator<Map.Entry<ThreatKey, ActiveThreatState>> it = activeThreats.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ThreatKey, ActiveThreatState> en = it.next();
            ActiveThreatState s = en.getValue();
            if (s == null || s.expireTick < now || now - s.lastTouchTick > THREAT_STALE_TICK) {
                it.remove();
            }
        }
    }

    private long toPairKey(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    private float interpolateRotation(float prev, float cur, float factor) {
        return prev + (cur - prev) * factor;
    }

    private static class RadarTrackingReport {
        final int targetEntityId;
        final long expireTick;

        RadarTrackingReport(int targetEntityId, long expireTick) {
            this.targetEntityId = targetEntityId;
            this.expireTick = expireTick;
        }
    }

    private static class TrackingSource {
        final RadarTrackingReport report;
        final String source;

        TrackingSource(RadarTrackingReport report, String source) {
            this.report = report;
            this.source = source;
        }
    }

    private static class ThreatKey {
        final int receiverId;
        final int emitterId;
        final byte mode;

        ThreatKey(int receiverId, int emitterId, byte mode) {
            this.receiverId = receiverId;
            this.emitterId = emitterId;
            this.mode = mode;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof ThreatKey)) {
                return false;
            }
            ThreatKey o = (ThreatKey) obj;
            return this.receiverId == o.receiverId && this.emitterId == o.emitterId && this.mode == o.mode;
        }

        @Override
        public int hashCode() {
            int h = receiverId;
            h = 31 * h + emitterId;
            h = 31 * h + mode;
            return h;
        }
    }

    private static class ActiveThreatState {
        ThreatKey key;
        byte emitterKind;
        String sourceName;
        float bearingDeg;
        float strength;
        float confidence;
        float distanceMeters;
        long expireTick;
        long lastTouchTick;
    }
}
