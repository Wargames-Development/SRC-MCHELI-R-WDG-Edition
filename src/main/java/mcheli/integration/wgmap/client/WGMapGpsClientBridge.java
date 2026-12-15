package mcheli.integration.wgmap.client;

import com.wdg.wgmap.integration.mchr.WaypointGpsAccess;
import com.wdg.wgmap.waypoint.client.WaypointClientController;
import com.wdg.wgmap.waypoint.model.Waypoint;
import com.wdg.wgmap.waypoint.model.WaypointAuthority;
import com.wdg.wgmap.waypoint.model.WaypointType;
import mcheli.MCH_ClientTickHandlerBase;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.integration.dh.DhLaserTerrainBridge;
import mcheli.render.MCH_RenderGPSPosition;
import mcheli.integration.wgmap.WGMapGpsTarget;
import mcheli.weapon.MCH_GPSPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Loaded by client input only when WGMap is installed. */
public final class WGMapGpsClientBridge {
    private static final double GUNNER_MARK_RANGE = 1500.0D; // Matches laser terrain designation range.
    // Cold DH snapshots can take several seconds to arrive on a multiplayer client.
    private static final int GUNNER_MARK_RETRY_TICKS = 120;
    private static final long GUNNER_MARK_COOLDOWN_NANOS = 1_000_000_000L;
    private static final long GUNNER_WARMUP_INTERVAL_NANOS = 200_000_000L;
    private static GunnerMark pendingMark;
    private static long nextGunnerMarkAt = System.nanoTime();
    private static long nextGunnerWarmupAt = nextGunnerMarkAt;
    private static WeakReference<World> selectionWorld = new WeakReference<World>(null);
    private static int selectionOwnerId;
    private static UUID selectedId;
    private static boolean cycled;
    private static boolean legacyArmedLookup;
    private static WGMapGpsTarget selectedTarget;
    private static final Map<UUID, WGMapGpsTarget> pinnedTargets = new LinkedHashMap<>();
    private static long lastSelectionCheck = Long.MIN_VALUE;
    private WGMapGpsClientBridge() { }

    public static void tickGunnerWaypoint(Minecraft mc, boolean enabled, boolean pressed, boolean control, boolean shift,
                                          Vec3[] tapAim, boolean clearAll, boolean deleteSingle) {
        WGMapTeamGpsClient.tick(mc);
        if (!enabled && !clearAll && !deleteSingle) {
            pendingMark = null;
            return;
        }
        long now = System.nanoTime();
        boolean delete = clearAll || deleteSingle || (pressed && control && !shift);
        boolean team = control && shift;
        boolean acceptPress = pressed && now - nextGunnerMarkAt >= 0L;
        boolean warmAim = now - nextGunnerWarmupAt >= 0L;
        if (pendingMark == null && !acceptPress && !warmAim && !delete) return;

        EntityPlayer player = mc.thePlayer;
        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        if (player == null || player.isDead || player.worldObj != mc.theWorld || mc.currentScreen != null
                || !mc.inGameHasFocus || mc.gameSettings.thirdPersonView != 0
                || aircraft == null || aircraft.isDead || aircraft.isDestroyed()) {
            pendingMark = null;
            return;
        }

        if (!aircraft.canCreateGpsWaypoint(player) && !(delete && aircraft.getIsGunnerMode(player))) {
            pendingMark = null;
            return;
        }

        if (delete) {
            pendingMark = null;
            if (deleteWaypoints(player, aircraft, clearAll)) MCH_ClientTickHandlerBase.playSoundOK();
            else MCH_ClientTickHandlerBase.playSoundNG();
            return;
        }

        if (pendingMark != null && (pendingMark.player != player || pendingMark.world != mc.theWorld
                || pendingMark.aircraft != aircraft || pendingMark.mount != player.ridingEntity)) {
            pendingMark = null;
        }
        if (pendingMark == null) {
            if (!acceptPress && !warmAim) return;
            nextGunnerWarmupAt = now + GUNNER_WARMUP_INTERVAL_NANOS;
            EntityLivingBase view = mc.renderViewEntity;
            if (view == null || view.worldObj != mc.theWorld || !DhLaserTerrainBridge.isPresent()) {
                if (acceptPress) MCH_ClientTickHandlerBase.playSoundNG();
                return;
            }

            // Sample the current pose each time. The warm-up only primes DH's cache.
            Vec3[] renderedAim = tapAim != null ? tapAim : MCH_RenderGPSPosition.getRenderedGunnerAim(player);
            if (renderedAim == null) return;
            Vec3 start = renderedAim[0];
            Vec3 look = renderedAim[1];
            Vec3 end = start.addVector(look.xCoord * GUNNER_MARK_RANGE, look.yCoord * GUNNER_MARK_RANGE,
                    look.zCoord * GUNNER_MARK_RANGE);
            if (!acceptPress) {
                WGMapLaserClientBridge.traceDetailed(mc.theWorld, start, end, null);
                return;
            }
            pendingMark = new GunnerMark(player, aircraft, start, end, team);
        }

        // Keep the keypress aim during retries, even as the aircraft moves.
        GunnerMark request = pendingMark;
        WGMapLaserClientBridge.Trace terrain = WGMapLaserClientBridge.traceDetailed(
                request.world, request.start, request.end, null);
        if (terrain.dhPending && --request.ticksLeft > 0) return;

        pendingMark = null;
        if (terrain.known && terrain.hit != null) {
            boolean saved = request.team
                ? WGMapTeamGpsClient.create(player, terrain.hit.hitVec)
                : saveGunnerMark(player, terrain.hit.hitVec);
            // WGMap can store the point and still report failure if arming it fails.
            nextGunnerMarkAt = System.nanoTime() + GUNNER_MARK_COOLDOWN_NANOS;
            if (saved) {
                MCH_ClientTickHandlerBase.playSound("mark");
                return;
            }
        }
        MCH_ClientTickHandlerBase.playSoundNG();
    }

    private static boolean deleteWaypoints(EntityPlayer player, MCH_EntityAircraft aircraft, boolean clearAll) {
        Vec3[] aim = clearAll ? null : MCH_RenderGPSPosition.getRenderedGunnerAim(player);
        if (!clearAll && aim == null) return false;
        try {
            WaypointClientController controller = WGMapTeamGpsClient.controller();
            if (controller == null || !controller.getSettings().isEnabled()) return false;
            // WGMap rebuilds its snapshot on every deletion. Collect the points first.
            List<Waypoint> matches = new ArrayList<>();
            Waypoint best = null;
            double bestScore = Double.POSITIVE_INFINITY;
            for (Waypoint waypoint : controller.getSnapshot().getWaypoints()) {
                if (!waypoint.isGps() || waypoint.getType() == WaypointType.DEATH || waypoint.getDimensionId() != player.dimension
                    || waypoint.isReadOnly()) continue;
                if (clearAll) {
                    matches.add(waypoint);
                    continue;
                }
                if (controller.isWaypointHidden(waypoint.getId())) continue;
                double score = waypointAimScore(aim[0], aim[1], waypoint.getX(), waypoint.getY(), waypoint.getZ(),
                    aircraft.camera.getCameraZoom());
                if (score < bestScore || (best != null && score == bestScore
                        && waypoint.getId().compareTo(best.getId()) < 0)) {
                    best = waypoint;
                    bestScore = score;
                }
            }
            if (best != null) matches.add(best);
            if (matches.isEmpty()) return false;
            checkContext(player);
            boolean success = true;
            for (Waypoint point : matches) {
                UUID id = point.getId();
                if (!controller.delete(id)) {
                    success = false;
                    continue;
                }
                pinnedTargets.remove(id);
                // Automatic nearest-point selection has no selectedId.
                MCH_GPSPosition active = MCH_GPSPosition.currentClientGPSPosition;
                if (id.equals(selectedId) || (!cycled && active.owner == player && active.isActive
                        && active.x == point.getX() && active.y == point.getY() && active.z == point.getZ())) {
                    selectedId = null;
                    selectedTarget = null;
                    applySelection(player);
                }
            }
            return success;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static double waypointAimScore(Vec3 eye, Vec3 look, double x, double y, double z, float zoom) {
        double dx = x - eye.xCoord, dy = y - eye.yCoord, dz = z - eye.zCoord;
        double depth = dx * look.xCoord + dy * look.yCoord + dz * look.zCoord;
        if (depth <= 0.0D || depth > GUNNER_MARK_RANGE) return Double.POSITIVE_INFINITY;
        double missSq = Math.max(0.0D, dx * dx + dy * dy + dz * dz - depth * depth);
        double tolerance = Math.min(8.0D, 0.75D + depth * 0.018D / Math.max(1.0F, zoom));
        return missSq <= tolerance * tolerance ? missSq / (depth * depth) : Double.POSITIVE_INFINITY;
    }

    private static boolean saveGunnerMark(EntityPlayer player, Vec3 hit) {
        try {
            return WaypointGpsAccess.apiVersion() == 1 && WaypointGpsAccess.createClientPersonalGps(
                    hit.xCoord, hit.yCoord, hit.zCoord, player.dimension);
        } catch (LinkageError incompatible) {
            return false;
        }
    }

    private static final class GunnerMark {
        final EntityPlayer player;
        final MCH_EntityAircraft aircraft;
        final Entity mount;
        final World world;
        final Vec3 start, end;
        final boolean team;
        int ticksLeft = GUNNER_MARK_RETRY_TICKS;

        GunnerMark(EntityPlayer player, MCH_EntityAircraft aircraft, Vec3 start, Vec3 end, boolean team) {
            this.player = player;
            this.aircraft = aircraft;
            this.mount = player.ridingEntity;
            this.world = player.worldObj;
            this.start = start;
            this.end = end;
            this.team = team;
        }
    }

    public static WGMapGpsTarget cycle(EntityPlayer player, int steps) {
        if (player == null || player.worldObj == null) return null;
        checkContext(player);
        List<Waypoint> points = selectableGpsPoints(player);
        List<UUID> ids = new ArrayList<UUID>(points.size());
        for (Waypoint point : points) ids.add(point.getId());
        int next = nextIndex(ids, selectedId, steps);
        cycled = true;
        selectedId = null;
        selectedTarget = null;
        if (next >= 0) {
            Waypoint point = points.get(next);
            selectedId = point.getId();
            selectedTarget = target(point);
        }        lastSelectionCheck = player.worldObj.getTotalWorldTime();
        applySelection(player);
        return selectedTarget;
    }

    static int nextIndex(List<UUID> ids, UUID selected) {
        return nextIndex(ids, selected, 1);
    }

    static int nextIndex(List<UUID> ids, UUID selected, int steps) {
        if (ids.isEmpty()) return -1;
        int index = ids.indexOf(selected);
        if (index < 0) index = steps > 0 ? -1 : 0;
        return Math.floorMod(index + steps, ids.size());
    }

    /** Called from client ticks, never the marker render loop. */
    public static void refreshSelection(EntityPlayer player) {
        if (player == null || player.worldObj == null) return;
        checkContext(player);
        if (!cycled) return;
        long now = player.worldObj.getTotalWorldTime();
        if (now >= lastSelectionCheck && now - lastSelectionCheck < 10L) return;
        lastSelectionCheck = now;
        selectedTarget = null;
        Map<UUID, WGMapGpsTarget> livePins = new LinkedHashMap<>();
        for (Waypoint point : gpsPoints(player)) {
            UUID id = point.getId();
            boolean pinned = pinnedTargets.containsKey(id);
            if ((!pinned && !id.equals(selectedId)) || (legacyArmedLookup && !isGpsEnabled(point))) continue;
            WGMapGpsTarget target = target(point);
            if (id.equals(selectedId)) selectedTarget = target;
            if (pinned) livePins.put(id, target);
        }
        pinnedTargets.keySet().retainAll(livePins.keySet());
        for (Map.Entry<UUID, WGMapGpsTarget> pin : livePins.entrySet()) {
            pinnedTargets.put(pin.getKey(), pin.getValue());
        }
        applySelection(player);
    }

    private static void checkContext(EntityPlayer player) {
        if (selectionWorld.get() != player.worldObj || selectionOwnerId != player.getEntityId()) {
            if (cycled) MCH_GPSPosition.clientSet(0, 0, 0, false, player);
            selectionWorld = new WeakReference<World>(player.worldObj);
            selectionOwnerId = player.getEntityId();
            selectedId = null;
            selectedTarget = null;
            pinnedTargets.clear();
            cycled = false;
            lastSelectionCheck = Long.MIN_VALUE;
        }
    }

    private static List<Waypoint> gpsPoints(EntityPlayer player) {
        try {
            if (WaypointGpsAccess.apiVersion() != 1) return Collections.emptyList();
            if (!legacyArmedLookup) {
                try {
                    return new ArrayList<Waypoint>(WaypointGpsAccess.clientArmedPoints(player.dimension));
                } catch (NoSuchMethodError olderWgMap) {
                    legacyArmedLookup = true;
                }
            }
            return new ArrayList<Waypoint>(WaypointGpsAccess.clientRadarPoints(
                    player.posX, player.posZ, player.dimension, 100_000_000.0D));
        } catch (LinkageError incompatible) {
            return Collections.emptyList();
        }
    }

    private static List<Waypoint> selectableGpsPoints(EntityPlayer player) {
        List<Waypoint> points = gpsPoints(player);
        if (legacyArmedLookup) points.removeIf(point -> !isGpsEnabled(point));
        // UUID order stays stable as the aircraft moves and distances change.
        Collections.sort(points, (a, b) -> a.getId().compareTo(b.getId()));
        return points;
    }

    public static List<HudWaypoint> hudWaypoints(EntityPlayer player) {
        boolean currentSelection = selectionWorld.get() == player.worldObj && selectionOwnerId == player.getEntityId();
        List<Waypoint> points = selectableGpsPoints(player);
        List<HudWaypoint> result = new ArrayList<>(points.size());
        for (Waypoint point : points) {
            UUID id = point.getId();
            result.add(new HudWaypoint(target(point), "W" + (result.size() + 1),
                currentSelection && id.equals(selectedId), currentSelection && pinnedTargets.containsKey(id)));
        }
        return result;
    }

    public static final class HudWaypoint {
        public final WGMapGpsTarget target;
        public final String label;
        public final boolean focused;
        public final boolean pinned;

        public HudWaypoint(WGMapGpsTarget target, String label, boolean focused, boolean pinned) {
            this.target = target;
            this.label = label;
            this.focused = focused;
            this.pinned = pinned;
        }
    }

    private static WGMapGpsTarget target(Waypoint point) {
        return new WGMapGpsTarget(point.getX(), point.getY(), point.getZ(),
                point.getAuthority() != WaypointAuthority.LOCAL, point.getName());
    }

    private static boolean isGpsEnabled(Waypoint point) {
        if (!point.isEnabled() || !point.isGps()) return false;
        // The radar API includes GPS-off points. The armed API is the public
        // boundary for their separate GPS toggle; checking identity avoids
        // accepting a disabled point just because another target is nearby.
        Waypoint armed = WaypointGpsAccess.nearestClientArmed(
                point.getX(), point.getZ(), point.getDimensionId());
        return armed != null && point.getId().equals(armed.getId());
    }

    private static void applySelection(EntityPlayer player) {
        WGMapGpsTarget point = selectedTarget;
        MCH_GPSPosition.clientSet(point != null ? point.x : 0, point != null ? point.y : 0,
                point != null ? point.z : 0, point != null, player);
    }

    public static WGMapGpsTarget select(EntityPlayer player, double originX, double originZ) {
        WGMapGpsTarget target = peek(player, originX, originZ);
        if (target != null) MCH_GPSPosition.clientSet(target.x, target.y, target.z, true, player);
        return target;
    }

    public static int togglePinnedTarget(EntityPlayer player) {
        refreshSelection(player);
        if (selectedTarget == null || selectedId == null) return 0;
        if (pinnedTargets.remove(selectedId) != null) return -1;
        pinnedTargets.put(selectedId, selectedTarget);
        return 1;
    }

    public static boolean isCursorPinned(EntityPlayer player) {
        return selectionWorld.get() == player.worldObj && selectionOwnerId == player.getEntityId()
            && selectedId != null && pinnedTargets.containsKey(selectedId);
    }

    public static WGMapGpsTarget peekPinnedTarget(EntityPlayer player) {
        if (player == null || player.worldObj == null) return null;
        refreshSelection(player);
        return pinnedTargets.isEmpty() ? null : pinnedTargets.values().iterator().next();
    }

    public static void advancePinnedTarget(WGMapGpsTarget fired) {
        advancePinnedTarget(pinnedTargets, fired);
    }

    static void advancePinnedTarget(Map<UUID, WGMapGpsTarget> pins, WGMapGpsTarget fired) {
        if (pins.isEmpty()) return;
        UUID next = pins.keySet().iterator().next();
        if (pins.get(next) == fired) {
            pins.remove(next);
            pins.put(next, fired);
        }
    }


    public static WGMapGpsTarget getSelectedTarget(EntityPlayer player) {
        if (player == null || player.worldObj == null) return null;
        refreshSelection(player);
        return selectedTarget;
    }

    /** Read-only half of the firing selection; select() also updates MCHR's client GPS state. */
    public static WGMapGpsTarget peek(EntityPlayer player, double originX, double originZ) {
        if (player == null || player.worldObj == null) return null;
        refreshSelection(player);
        if (cycled) return selectedTarget;
        try {
            if (WaypointGpsAccess.apiVersion() != 1) return null;
            Waypoint waypoint = WaypointGpsAccess.nearestClientArmed(originX, originZ, player.dimension);
            if (waypoint == null) return null;
            return target(waypoint);
        } catch (LinkageError incompatible) {
            return null;
        }
    }

    /** Radar presentation includes all eligible GPS points, not just the firing target. */
    public static List<WGMapGpsTarget> radarPoints(EntityPlayer player, double x, double z, double maxRange) {
        if (player == null) return Collections.emptyList();
        try {
            if (WaypointGpsAccess.apiVersion() != 1) return Collections.emptyList();
            List<Waypoint> points = WaypointGpsAccess.clientRadarPoints(x, z, player.dimension, maxRange);
            ArrayList<WGMapGpsTarget> targets = new ArrayList<WGMapGpsTarget>(points.size());
            for (Waypoint point : points) {
                if (isGpsEnabled(point)) targets.add(target(point));
            }
            return targets;
        } catch (LinkageError incompatible) {
            return Collections.emptyList();
        }
    }
}
