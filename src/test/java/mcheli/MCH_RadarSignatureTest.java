package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.network.packets.PacketLockTarget;
import mcheli.network.packets.PacketLockTargetBVR;
import mcheli.network.packets.PacketRadarLockState;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.render.MCH_RenderRWR;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.weapon.MCH_EntityAAMissile;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.weapon.MCH_WeaponAAMissile;
import mcheli.weapon.MCH_WeaponATMissile;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.profiler.Profiler;
import net.minecraft.scoreboard.Team;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class MCH_RadarSignatureTest {
    private final MCP_PlaneInfo radar = new MCP_PlaneInfo("test_radar");
    private final MCP_PlaneInfo jet = new MCP_PlaneInfo("test_b2_signature");
    private TestWorld world;
    private TestPlane emitter, target;
    private TestShip ship;
    private TestPilot pilot;

    @Test public void radarScenariosWithForgeTracker() throws Throwable {
        Set<URL> paths = new LinkedHashSet<>();
        for (ClassLoader cl = getClass().getClassLoader(); cl != null; cl = cl.getParent()) {
            if (cl instanceof URLClassLoader) Collections.addAll(paths, ((URLClassLoader)cl).getURLs());
        }
        try (LaunchClassLoader loader = new LaunchClassLoader(paths.toArray(new URL[0]))) {
            loader.addClassLoaderExclusion("org.junit.");
            loader.registerTransformer("cpw.mods.fml.common.asm.transformers.EventSubscriptionTransformer");
            ClassLoader previous = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(loader);
                loader.loadClass("cpw.mods.fml.common.Loader").getMethod("injectData", Object[].class).invoke(null,
                    new Object[]{new Object[]{"7", "10", "99", "99", "1.7.10", "9.05",
                        new File("build/radar-test-runtime"), Collections.emptyList()}});
                loader.loadClass(getClass().getName()).getMethod("runScenarios").invoke(null);
            } catch (InvocationTargetException failed) { throw failed.getCause(); }
            finally { Thread.currentThread().setContextClassLoader(previous); }
        }
    }

    public static void runScenarios() throws Exception {
        // The IR altitude check reads block IDs, including vanilla air.
        net.minecraft.init.Bootstrap.func_151354_b();
        // The tracker registers a tick listener. Give the isolated event bus a mod owner.
        cpw.mods.fml.common.Loader fml = cpw.mods.fml.common.Loader.instance();
        cpw.mods.fml.common.LoadController controller = new cpw.mods.fml.common.LoadController(fml);
        java.lang.reflect.Field active = controller.getClass().getDeclaredField("activeContainer");
        active.setAccessible(true);
        active.set(controller, fml.getMinecraftModContainer());
        java.lang.reflect.Field field = fml.getClass().getDeclaredField("modController");
        field.setAccessible(true);
        field.set(fml, controller);
        MCH_RadarSignatureTest fixture = new MCH_RadarSignatureTest();
        fixture.setup();
        fixture.indexedThreatsStayWithEachReceiver();
        fixture.directionalLimitsInterpolateAndIncludeHeight();
        fixture.distantSnapshotStaysVisibleBetweenSweepsAndDropsOnExit();
        fixture.acmCannotBypassStealthRange();
        fixture.bothServerReportsDropOnTurnAndRequireFreshAcquisition();
        fixture.handheldIrFollowsAircraftAcrossTrackingBoundary();
        fixture.advancedAaSeesFlyingBombers();
        fixture.manualTvFollowsServerBeyondTrackingUntilChunkEdgeOrImpact();
        MCH_RadarSignatureTest naval = new MCH_RadarSignatureTest();
        naval.setup();
        naval.surfaceRadarTracksAndLocksSilentShip();
        MCH_RadarSignatureTest tws = new MCH_RadarSignatureTest();
        tws.setup();
        tws.selectedAirContactSupportsActiveDatalink();
        MCH_RadarSignatureTest sam = new MCH_RadarSignatureTest();
        sam.setup();
        sam.shipSamAcquiresAndRequiresFireControlTrack();
    }

    private void shipSamAcquiresAndRequiresFireControlTrack() throws Exception {
        world.time = 600;
        ship.worldObj = world;
        ship.setEntityId(8401);
        ship.riddenByEntity = pilot;
        pilot.ridingEntity = ship;
        emitter.riddenByEntity = null;
        world.loadedEntityList.add(ship);
        ship.type = new MCH_ShipInfo("test_sam_ship");
        ship.type.enableRadar = ship.type.enableBVR = true;
        ship.type.radarSearchType = "MULTI_TWS";
        ship.type.radarScanAzimuthDeg = ship.type.radarTrackAzimuthDeg = 360;
        ship.type.radarScanElevationDeg = ship.type.radarTrackElevationDeg = 180;
        ship.type.radarElevationCoverage = "FULL";
        ship.type.radarDetectChanceBase = 1;
        ship.type.radarMaxTargetRange = 2400;
        target.posZ = 250;
        target.rotationYaw = 180;
        assertTrue(MCH_RenderRWR.isRadarContactVisible(ship, pilot, publish(250, 180), 1));
        assertEquals(1, MCH_RenderRWR.cycleRadarSelection(pilot, ship, 1, true));
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_ship_sarh");
        info.type = "aamissile";
        info.semiActiveRadar = info.isRadarMissile = info.enableBVR = true;
        info.onlyDataLink = info.enableDataLink = true;
        info.isHeatSeekerMissile = false;
        info.maxDegreeOfMissile = 180;
        info.maxLockOnRange = 200;
        assertEquals(-1, MCH_RenderRWR.acquireShipSamTrack(pilot, ship, info));
        info.maxLockOnRange = 1400;
        ship.jammingTick = 5;
        assertEquals(-1, MCH_RenderRWR.acquireShipSamTrack(pilot, ship, info));
        ship.jammingTick = 0;
        // Exercise the lock and its packet separately without starting a Netty channel.
        assertEquals(8102, MCH_RenderRWR.acquireShipSamTrack(pilot, ship, info));
        MCH_WeaponAAMissile missile = new MCH_WeaponAAMissile(world, Vec3.createVectorHelper(0, 0, 0),
            0, -90, info.name, info);
        ship.weapon = new MCH_WeaponSet(missile);
        MCH_WeaponParam aim = new MCH_WeaponParam();
        aim.entity = ship;
        aim.user = pilot;
        world.isRemote = true;
        assertTrue(missile.shot(aim));
        aim.option1 = missile.optionParameter1;
        aim.option2 = missile.optionParameter2;
        assertEquals(8102, aim.option1);
        assertEquals(0x100, aim.option2);
        world.isRemote = false;
        world.loadedEntityList.add(target);
        Method valid = MCH_WeaponAAMissile.class.getDeclaredMethod("isValidServerTarget", MCH_WeaponParam.class, Entity.class);
        valid.setAccessible(true);
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        new PacketRadarLockState(8401, 8102).handleServerSide(pilot);
        assertEquals(Boolean.TRUE, valid.invoke(missile, aim, target));
        new PacketRadarLockState(8401, -1).handleServerSide(pilot);
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
    }

    private void selectedAirContactSupportsActiveDatalink() throws Exception {
        emitter.setEntityId(8201);
        radar.enableBVR = true;
        radar.radarSearchType = "MULTI_TWS";
        radar.radarScanAzimuthDeg = radar.radarScanElevationDeg = 120;
        radar.radarElevationCoverage = "FULL";
        radar.radarDetectChanceBase = 1;
        world.time = 500;
        target.posZ = 250;
        target.rotationYaw = 180;
        assertTrue(MCH_RenderRWR.isRadarContactVisible(emitter, pilot, publish(250, 180), 1));
        assertEquals(1, MCH_RenderRWR.cycleRadarSelection(pilot, emitter, 1, true));
        assertTrue(MCH_RenderRWR.getRadarTrackingTargetId(emitter) <= 0);
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_tws");
        info.type = "aamissile";
        info.loadItemData("airtargetsonly", "true");
        info.activeRadar = info.isRadarMissile = info.enableDataLink = info.enableBVR = true;
        info.isHeatSeekerMissile = false;
        info.maxDegreeOfMissile = 39;
        info.maxLockOnRange = 1000;
        MCH_WeaponAAMissile missile = new MCH_WeaponAAMissile(world, Vec3.createVectorHelper(0, 0, 0),
            0, 0, info.name, info);
        emitter.weapon = new MCH_WeaponSet(missile);
        MCH_WeaponParam aim = new MCH_WeaponParam();
        aim.entity = emitter;
        aim.user = pilot;
        world.isRemote = true;
        assertFalse(missile.shot(aim));
        emitter.weapon.setDataLinkMode(true);
        // The distant contact has a radar snapshot but no local Minecraft entity.
        assertTrue(missile.shot(aim));
        aim.option1 = missile.optionParameter1;
        aim.option2 = missile.optionParameter2;
        assertEquals(8102, aim.option1);
        assertEquals(0x300, aim.option2);
        radar.radarSearchType = "MULTI_SRC";
        assertFalse(missile.shot(aim));
        radar.radarSearchType = "MULTI_TWS";
        world.loadedEntityList.add(target);
        assertTrue(missile.shot(aim));
        world.isRemote = false;
        Method valid = MCH_WeaponAAMissile.class.getDeclaredMethod("isValidServerTarget", MCH_WeaponParam.class, Entity.class);
        valid.setAccessible(true);
        assertEquals(Boolean.TRUE, valid.invoke(missile, aim, target));
        assertFalse(MCH_MOD.rwrThreatManager.isEmitterTrackingTarget(8201, 8102, 0));
        MCH_EntityAAMissile launched = new MCH_EntityAAMissile(world);
        launched.setInfo(info.name, info);
        launched.shootingEntity = pilot;
        launched.shootingAircraft = emitter;
        launched.setDataLinkRelayMode(true);
        launched.setDataLinkTwsSelectedOnly(true);
        launched.setTargetEntity(target);
        world.loadedEntityList.add(launched);
        new PacketLockTarget(0, launched.getEntityId()).handleServerSide(pilot);
        new PacketLockTargetBVR(launched.getEntityId(), 0, 0, -1, 0).handleServerSide(pilot);
        assertSame(target, launched.targetEntity);
        aim.option2 = 0x100;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        aim.option2 = 0x300;
        radar.radarSearchType = "SRC";
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        radar.radarSearchType = "TWS";
        info.semiActiveRadar = true;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        info.semiActiveRadar = false;
        target.posZ = -250;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        target.posZ = 250;
        info.maxLockOnRange = 200;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        info.maxLockOnRange = 1000;
        aim.option2 = 0;
        MCH_MOD.rwrThreatManager.reportRadarTracking(pilot, 8201, 8102);
        assertEquals(Boolean.TRUE, valid.invoke(missile, aim, target));
    }

    private void surfaceRadarTracksAndLocksSilentShip() {
        emitter.setEntityId(8301); // Isolate this radar's track-toggle cooldown from the preceding ACM scenario.
        world.ocean = true;
        world.rand.setSeed(42L);
        emitter.posY = 160;
        radar.radarType = mcheli.aircraft.EnumRadarType.MODERN_AA;
        radar.radarSearchType = "MULTI_TWS";
        radar.radarDetectChanceBase = 0.9F;
        radar.radarMinScanAltitude = 5;
        radar.radarMaxScanAltitude = 10;
        ship.type = new MCH_ShipInfo("test_ship");
        ship.type.nameOnModernAARadar = "DDG";
        MCH_ShipInfoManager.map.put(ship.type.name, ship.type);
        MCH_ShipInfo.allAircraftInfo.put(ship.type.name, ship.type);
        ship.worldObj = world;
        ship.setEntityId(8103);
        ship.posY = 64;
        ship.posZ = 900;
        MCH_EntityInfo contact = new MCH_EntityInfo(8103, "world", ship.type.name, MCH_EntityShip.class.getName(),
            0, 64, 900, 0, 64, 900);
        contact.altitudeAboveGround = 0;
        boolean detected = false;
        for (int i = 0; i < 20 && !detected; i++) {
            world.time += radar.radarScanTick;
            MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(contact), world.time);
            detected = MCH_RenderRWR.isRadarContactVisible(emitter, pilot, contact, 1);
        }
        assertTrue(detected);
        assertEquals("DDG", emitter.getNameOnMyRadar(contact));
        MCH_WeaponInfo sam = new MCH_WeaponInfo("test_essm");
        sam.type = "aamissile";
        sam.activeRadar = sam.isRadarMissile = sam.enableBVR = sam.onlyDataLink = sam.enableDataLink = true;
        sam.isHeatSeekerMissile = false;
        sam.lockMinHeight = 0;
        sam.maxLockOnRange = 1200;
        sam.maxDegreeOfMissile = 180;
        sam.loadItemData("AirTargetsOnly", "true");
        assertTrue(sam.airTargetsOnly);
        MCH_WeaponAAMissile launcher = new MCH_WeaponAAMissile(world,
            Vec3.createVectorHelper(0, 0, 0), 0, -90, sam.name, sam);
        MCH_WeaponSet airOnly = new MCH_WeaponSet(launcher);
        emitter.weapon = airOnly;
        assertEquals(2, MCH_RenderRWR.cycleRadarSelection(pilot, emitter, 1, true));
        assertTrue(MCH_RenderRWR.isRadarContactVisible(emitter, pilot, contact, 1));
        assertFalse(launcher.guidanceSystem.canLockEntity(ship));
        emitter.weapon = null;
        // A valid ship snapshot should identify the target before its model is locally loaded.
        assertEquals(1, MCH_RenderRWR.cycleRadarSelection(pilot, emitter, 1, true));
        assertSame(contact, MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        assertEquals("DDG", MCH_RenderRWR.radarContactName(emitter, contact));
        assertEquals(1, MCH_RenderRWR.handleRadarTrackToggleKey(true, pilot, emitter));
        for (int yaw = 0; yaw < 360; yaw += 45) {
            contact.rotationYaw = yaw;
            assertTrue(MCH_RenderRWR.isRadarTargetTracking(emitter, contact.entityId));
            assertSame(contact, MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        }
        // Expire the last search sweep while the ship remains under continuous track.
        world.time += 2 * radar.radarScanTick;
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(contact), world.time);
        MCH_RenderRWR.tickWarnings(emitter, false);
        assertSame(contact, MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        contact.destroyed = true;
        assertNull(MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        contact.destroyed = false;
        emitter.jammingTick = 5;
        assertNull(MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        emitter.jammingTick = 0;
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(contact), ++world.time,
            emitter.getEntityId(), Collections.singletonList(contact.entityId));
        assertNull(MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(contact), ++world.time);
        assertSame(contact, MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        world.loadedEntityList.add(ship);
        MCH_RWRThreatManager manager = new MCH_RWRThreatManager();
        manager.reportRadarTracking(pilot, emitter.getEntityId(), ship.getEntityId());
        assertTrue(manager.isEmitterTrackingTarget(emitter.getEntityId(), ship.getEntityId(), 0));
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_surface");
        info.type = "atmissile";
        info.activeRadar = true;
        info.isRadarMissile = true;
        info.isHeatSeekerMissile = false;
        info.ridableOnly = true;
        info.maxLockOnRange = 1200;
        info.lockMinHeight = 50;
        MCH_WeaponATMissile missile = new MCH_WeaponATMissile(world,
            Vec3.createVectorHelper(0, 0, 0), 0, 0, info.name, info);
        assertTrue(missile.guidanceSystem.canLockEntity(ship));
        // Switching to the SAM must not inherit the anti-ship weapon's lock, even on the same tick.
        emitter.weapon = airOnly;
        radar.enableBVR = true;
        MCH_WeaponParam aim = new MCH_WeaponParam();
        aim.entity = emitter;
        aim.user = pilot;
        aim.option1 = ship.getEntityId();
        aim.option2 = 0x100;
        world.isRemote = true;
        assertFalse(launcher.shot(aim));
        assertNull(MCH_RenderRWR.getRadarHudTarget(emitter, pilot));
        world.isRemote = false;
        MCH_MOD.rwrThreatManager.reportRadarTracking(pilot, emitter.getEntityId(), ship.getEntityId());
        assertTrue(MCH_MOD.rwrThreatManager.isEmitterTrackingTarget(emitter.getEntityId(), ship.getEntityId(), 0));
        assertFalse(launcher.shot(aim));
        assertEquals(-1, MCH_RenderRWR.buildRadarDisplayFrame(emitter, pilot, 1).trackingTargetId);
        assertEquals(-1, MCH_RenderRWR.getRadarSelectedTargetId(emitter));
        MCH_EntityAAMissile launched = new MCH_EntityAAMissile(world);
        launched.setInfo(sam.name, sam);
        launched.shootingEntity = pilot;
        launched.shootingAircraft = emitter;
        launched.setTargetEntity(target);
        world.loadedEntityList.add(launched);
        new PacketLockTarget(ship.getEntityId(), launched.getEntityId()).handleServerSide(pilot);
        assertSame(target, launched.targetEntity);
        ship.chaffUseTime = 10;
        assertFalse(missile.guidanceSystem.canLockEntity(ship));
    }

    @SuppressWarnings("unchecked")
    private void indexedThreatsStayWithEachReceiver() throws Exception {
        assertTrue(MCH_EntityInfoManager.mountedIds(world.loadedEntityList).contains(pilot.getEntityId()));
        MCH_RWRThreatManager manager = new MCH_RWRThreatManager();
        Method touch = MCH_RWRThreatManager.class.getDeclaredMethod("touchThreatFromPosition",
                MCH_EntityAircraft.class, int.class, byte.class, byte.class, String.class,
                double.class, double.class, double.class, long.class, int.class, float.class);
        Method index = MCH_RWRThreatManager.class.getDeclaredMethod("indexThreats", long.class);
        Method collect = MCH_RWRThreatManager.class.getDeclaredMethod("collectThreatEvents", List.class, long.class);
        touch.setAccessible(true);
        index.setAccessible(true);
        collect.setAccessible(true);
        byte aircraft = MCH_RWRThreatEvent.EMITTER_AIRCRAFT;
        for (int i = 1; i <= 15; i++) {
            touch.invoke(manager, emitter, i, aircraft, MCH_RWRThreatEvent.MODE_SEARCH, "search",
                    emitter.posX + i, emitter.posY, emitter.posZ, 90L, 20, 1F);
        }
        touch.invoke(manager, emitter, 20, aircraft, MCH_RWRThreatEvent.MODE_STT, "lock",
                2000D, 0D, 0D, 99L, 5, 1F);
        touch.invoke(manager, target, 21, aircraft, MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK, "old",
                200D, 0D, 0D, 99L, 10, 1F);
        touch.invoke(manager, target, 22, aircraft, MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK, "fresh",
                201D, 0D, 0D, 100L, 10, 1F);
        Map<Integer, List<?>> groups = (Map<Integer, List<?>>)index.invoke(manager, 100L);
        List<MCH_RWRThreatEvent> first = (List<MCH_RWRThreatEvent>)collect.invoke(manager, groups.get(8101), 100L);
        List<MCH_RWRThreatEvent> second = (List<MCH_RWRThreatEvent>)collect.invoke(manager, groups.get(8102), 100L);
        assertEquals(12, first.size());
        assertEquals(20, first.get(0).emitterId);
        assertEquals(4, first.get(0).ttlTick);
        for (int i = 1; i < 12; i++) assertEquals(i, first.get(i).emitterId);
        assertEquals(1, second.size());
        assertEquals(22, second.get(0).emitterId);
        assertTrue(((Map<?, ?>)index.invoke(manager, 111L)).isEmpty());
    }

    private void manualTvFollowsServerBeyondTrackingUntilChunkEdgeOrImpact() {
        MCH_EntityInfoClientTracker.resetTracker();
        world.isRemote = true;
        world.chunks = new ChunkProviderClient(world);
        world.chunks.loadChunk(0, 3);
        world.chunks.loadChunk(0, 6);
        MCH_EntityTvMissile missile = new MCH_EntityTvMissile(world);
        missile.setEntityId(42);
        missile.setInfo("tow", new MCH_WeaponInfo("tow"));
        missile.shootingEntity = pilot;
        missile.shootingAircraft = emitter;
        missile.setTVMissile(true);
        emitter.setTVMissile(missile);
        missile.posZ = 60;
        world.loadedEntityList.add(missile);
        emitter.updateTvCameraLink(pilot);
        assertSame(missile, emitter.getTVMissile());
        assertNull(emitter.getTvCameraSnapshot());

        world.loadedEntityList.remove(missile);
        missile.isDead = true;
        MCH_EntityInfo snapshot = new MCH_EntityInfo(42, "world", "tow", missile.getClass().getName(),
            0, 70, 102, 0, 70, 99);
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(snapshot), 2);
        emitter.updateTvCameraLink(pilot);
        assertSame(missile, emitter.getTVMissile());
        assertTrue(missile.isDead);
        assertSame(snapshot, emitter.getTvCameraSnapshot());
        long time = snapshot.lastUpdateTime;
        assertFalse(MCH_EntityTvMissile.matchesCameraSnapshot(snapshot, true, 42, "tow", time + 501));
        assertFalse(MCH_EntityTvMissile.matchesCameraSnapshot(snapshot, true, 43, "tow", time));
        assertFalse(MCH_EntityTvMissile.matchesCameraSnapshot(snapshot, true, 42, "other", time));
        assertEquals(0.5, MCH_EntityTvMissile.cameraSnapshotTicks(snapshot, time + 25), 0.0);
        assertEquals(2.0, MCH_EntityTvMissile.cameraSnapshotTicks(snapshot, time + 250), 0.0);

        MCH_EntityInfoClientTracker.updateEntities(Collections.<MCH_EntityInfo>emptyList(), 4);
        emitter.updateTvCameraLink(pilot);
        assertNull(emitter.getTVMissile());
        assertNull(emitter.getTvCameraSnapshot());

        emitter.setTVMissile(missile);
        snapshot.posZ = 112;
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(snapshot), 6);
        emitter.updateTvCameraLink(pilot);
        assertNull(emitter.getTVMissile());
        assertNull(emitter.getTvCameraSnapshot());
    }

    private void advancedAaSeesFlyingBombers() {
        radar.radarType = mcheli.aircraft.EnumRadarType.ADVANCED_AA;
        radar.radarSearchType = "TWS";
        radar.radarScanAzimuthDeg = 360;
        radar.radarMinScanAltitude = 5;
        int id = 8200;
        for (int range : new int[]{2600, 1500}) {
            radar.radarMaxTargetRange = range;
            radar.radarScanTick = range == 2600 ? 10 : 16;
            for (String name : new String[]{"tu160m", "b1b", "b2a"}) {
                MCP_PlaneInfo bomber = new MCP_PlaneInfo(name);
                boolean stealth = name.equals("b2a");
                bomber.nameOnModernAARadar = stealth ? "B2" : name.equals("tu160m") ? "T16" : "B1";
                if (stealth) {
                    bomber.radarRcsFrontFactor = 0.015F;
                    bomber.radarRcsSideFactor = 0.08F;
                    bomber.radarRcsRearFactor = 0.04F;
                    bomber.radarDetectionRangeFactor = 0.5F;
                }
                MCP_PlaneInfoManager.map.put(name, bomber);
                MCP_PlaneInfo.allAircraftInfo.put(name, bomber);
                world.time += 100;
                double z = stealth ? 80 : range - 100;
                MCH_EntityInfo contact = new MCH_EntityInfo(++id, "world", name, "MCP_EntityPlane",
                    0, 20, z, 0, 20, z + 1);
                contact.rotationYaw = 180;
                contact.altitudeAboveGround = 100;
                MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(contact), world.time);
                assertTrue(name, MCH_RenderRWR.isRadarContactVisible(emitter, pilot, contact, 1));
                assertEquals(bomber.nameOnModernAARadar, emitter.getNameOnMyRadar(contact));
            }
        }
    }

    private void setup() throws Exception {
        radar.enableRadar = true;
        radar.radarMaxTargetRange = 2400;
        radar.radarScanTick = 20;
        radar.radarContactHoldTick = 5;
        radar.radarDetectChanceBase = 0.001F;
        jet.radarRcsFrontFactor = 0.015F;
        jet.radarRcsSideFactor = 0.08F;
        jet.radarRcsRearFactor = 0.04F;
        jet.radarRcsTimeFactor = 0.35F;
        // Like the other headless aircraft tests, bypass Forge registry initialization.
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        sun.misc.Unsafe allocator = (sun.misc.Unsafe)field.get(null);
        world = new TestWorld();
        emitter = (TestPlane)allocator.allocateInstance(TestPlane.class);
        target = (TestPlane)allocator.allocateInstance(TestPlane.class);
        ship = (TestShip)allocator.allocateInstance(TestShip.class);
        pilot = (TestPilot)allocator.allocateInstance(TestPilot.class);
        pilot.worldObj = emitter.worldObj = target.worldObj = world;
        emitter.setEntityId(8101);
        target.setEntityId(8102);
        emitter.riddenByEntity = pilot;
        pilot.ridingEntity = emitter;
        emitter.type = radar;
        target.type = jet;
        world.loadedEntityList.add(emitter);
        MCP_PlaneInfoManager.map.put(jet.name, jet);
        MCH_EntityInfoClientTracker.resetTracker();
    }

    @Test public void b2HalvesIncomingDetectionDistanceAtEveryAspect() throws Exception {
        MCP_PlaneInfo b2 = new MCP_PlaneInfo("b2a");
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("content/planes/b2a.txt"))) {
            String[] pair = line.split("=", 2);
            if (pair.length == 2 && pair[0].trim().startsWith("Radar")) {
                b2.loadItemData(pair[0].trim().toLowerCase(java.util.Locale.ROOT), pair[1].trim());
            }
        }
        radar.radarMaxTargetRange = 2400;
        assertEquals(0.5F, b2.radarDetectionRangeFactor, 0F);
        assertEquals(1F, jet.radarDetectionRangeFactor, 0F);
        assertEquals(0.35F, b2.radarRcsTimeFactor, 0F);
        jet.radarRcsFrontFactor = b2.radarRcsFrontFactor;
        jet.radarRcsSideFactor = b2.radarRcsSideFactor;
        jet.radarRcsRearFactor = b2.radarRcsRearFactor;
        for (int yaw = 0; yaw < 360; yaw += 5) {
            for (int distance = 1; distance <= 900; distance++) {
                assertEquals(MCH_RadarSignature.inRange(radar, jet, 0, 0, distance, yaw),
                    MCH_RadarSignature.inRange(radar, b2, 0, 0, distance * 0.5D, yaw));
            }
        }
        assertTrue(MCH_RadarSignature.inRange(b2, radar, 0, 0, 1650, 0));
        assertFalse(MCH_RadarSignature.inRange(b2, radar, 0, 0, 1651, 0));
    }

    private void directionalLimitsInterpolateAndIncludeHeight() {
        assertTrue(MCH_RadarSignature.inRange(radar, jet, 0, 0, 295, 0));
        assertFalse(MCH_RadarSignature.inRange(radar, jet, 0, 0, 296, 0));
        assertFalse(MCH_RadarSignature.inRange(radar, jet, 0, 100, 290, 0));
        assertTrue(MCH_RadarSignature.inRange(radar, jet, 0, 0, -820, 0));
        assertFalse(MCH_RadarSignature.inRange(radar, jet, 0, 0, -821, 0));
        assertTrue(MCH_RadarSignature.inRange(radar, jet, 517, 0, 0, 0));
        assertFalse(MCH_RadarSignature.inRange(radar, jet, -518, 0, 0, 0));
        assertTrue(MCH_RadarSignature.inRange(radar, jet, 0, 0, 668, 135));
        assertFalse(MCH_RadarSignature.inRange(radar, jet, 0, 0, 669, 135));
        assertEquals(0.0475F, MCH_RadarSignature.computeAspectRcsFactor(0, 1, 45, .015F, .08F, .04F), .00001F);
        assertTrue(MCH_RadarSignature.inRange(radar, radar, 0, 0, 2400, 0));
        assertFalse(MCH_RadarSignature.inRange(radar, radar, 0, 0, 2401, 0));
    }

    private void bothServerReportsDropOnTurnAndRequireFreshAcquisition() {
        world.loadedEntityList.add(target);
        MCH_RWRThreatManager manager = new MCH_RWRThreatManager();
        target.posZ = 450;
        target.rotationYaw = 90;
        manager.reportRadarTracking(pilot, 8101, 8102);
        assertTrue(manager.isEmitterTrackingTarget(8101, 8102, 0));
        manager.reportGunnerTracking(emitter, null, target);
        target.rotationYaw = 180;
        manager.validateRadarTracks(emitter);
        assertFalse(manager.isEmitterTrackingTarget(8101, 8102, 1));
        target.rotationYaw = 90;
        target.posZ = 1100;
        manager.reportRadarTracking(pilot, 8101, 8102);
        manager.reportGunnerTracking(emitter, null, target);
        assertFalse(manager.isEmitterTrackingTarget(8101, 8102, 2));
        target.posZ = 400;
        manager.validateRadarTracks(emitter);
        assertFalse(manager.isEmitterTrackingTarget(8101, 8102, 3));
        manager.reportGunnerTracking(emitter, null, target);
        assertTrue(manager.isEmitterTrackingTarget(8101, 8102, 3));
    }

    private void distantSnapshotStaysVisibleBetweenSweepsAndDropsOnExit() {
        MCH_EntityInfo snapshot = publish(250, 180);
        for (world.time = 100; world.time < 200; world.time++) {
            assertTrue(MCH_RenderRWR.isRadarContactVisible(emitter, pilot, snapshot, 1));
        }
        assertEquals(1, MCH_RenderRWR.cycleRadarSelection(pilot, emitter, 1, false));
        assertEquals(1, MCH_RenderRWR.handleRadarTrackToggleKey(true, pilot, emitter));
        assertEquals(8102, MCH_RenderRWR.getRadarTrackingTargetId(emitter));
        snapshot = publish(1100, 90);
        MCH_RenderRWR.tickWarnings(emitter, false);
        assertFalse(MCH_RenderRWR.isRadarContactVisible(emitter, pilot, snapshot, 1));
        assertEquals(-1, MCH_RenderRWR.getRadarTrackingTargetId(emitter));
        assertEquals(-1, MCH_RenderRWR.getRadarSelectedTargetId(emitter));

        world.time += 20;
        snapshot = publish(250, 180);
        assertTrue(MCH_RenderRWR.isRadarContactVisible(emitter, pilot, snapshot, 1));
        assertEquals(-1, MCH_RenderRWR.getRadarTrackingTargetId(emitter));
        assertEquals(1, MCH_RenderRWR.cycleRadarSelection(pilot, emitter, 1, false));
        assertEquals(1, MCH_RenderRWR.handleRadarTrackToggleKey(true, pilot, emitter));
        // No new sweep for longer than the contact lifetime, even though still in range.
        world.time += 22;
        MCH_RenderRWR.tickWarnings(emitter, false);
        assertEquals(-1, MCH_RenderRWR.getRadarTrackingTargetId(emitter));
        assertEquals(-1, MCH_RenderRWR.getRadarSelectedTargetId(emitter));
    }

    private void acmCannotBypassStealthRange() {
        world.time = 300;
        publish(450, 180);
        assertEquals(1, MCH_RenderRWR.handleRadarAcmToggleKey(true, pilot, emitter));
        assertEquals(-1, MCH_RenderRWR.buildRadarDisplayFrame(emitter, pilot, 1).trackingTargetId);
        world.time += 5;
        publish(450, 90);
        assertEquals(8102, MCH_RenderRWR.buildRadarDisplayFrame(emitter, pilot, 1).trackingTargetId);
        world.time++;
        publish(450, 180);
        assertEquals(-1, MCH_RenderRWR.buildRadarDisplayFrame(emitter, pilot, 1).trackingTargetId);
        assertEquals(-1, MCH_RenderRWR.getRadarSelectedTargetId(emitter));
    }

    private void handheldIrFollowsAircraftAcrossTrackingBoundary() throws Exception {
        MCH_EntityInfoClientTracker.resetTracker();
        world.isRemote = true;
        pilot.ridingEntity = null;
        pilot.setEntityId(8103);
        java.lang.reflect.Field box = Entity.class.getField("boundingBox");
        box.setAccessible(true);
        box.set(pilot, AxisAlignedBB.getBoundingBox(-0.3, 0, -0.3, 0.3, 1.8, 0.3));
        MCH_WeaponInfo info = new MCH_WeaponInfo("fim92");
        info.type = "aamissile";
        info.maxLockOnRange = 300;
        info.maxLockOnAngle = 10;
        info.lockMinHeight = 10;
        info.enableOffAxis = true;
        MCH_WeaponAAMissile missile = new MCH_WeaponAAMissile(world, Vec3.createVectorHelper(0, 0, 0),
            0, 0, info.name, info);
        missile.setLockCountMax(40);
        MCH_WeaponParam aim = new MCH_WeaponParam();
        aim.user = aim.entity = pilot;
        target.posZ = 100;
        world.localTarget = target;
        for (int i = 1; i <= 41; i++) {
            if (i == 11) {
                target.isDead = true;
                world.localTarget = null;
            }
            double distance = i <= 10 ? 100 : i <= 20 ? 175 : 300;
            world.time++;
            publish(distance, 0);
            missile.lock(aim);
            if (i <= 10) assertSame(target, missile.guidanceSystem.getLockingEntity());
            else assertNull(missile.guidanceSystem.getLockingEntity());
            assertEquals("lock progress at tick " + i, Math.min(40, i), missile.getLockCount());
            assertEquals(distance, missile.getClientHeatSeekerDistance(pilot), 0.001);
            assertEquals(i >= 40, missile.isClientHeatSeekerLocked());
            assertEquals(i >= 40 ? 8102 : 0, missile.optionParameter1);
            missile.guidanceSystem.update();
        }
        publish(301, 0);
        missile.lock(aim);
        assertFalse(missile.isClientHeatSeekerLocked());
        assertEquals(0, missile.getLockCount());
        assertEquals(0, missile.optionParameter1);

        // Start with no local copy, including at the exact configured limit.
        publish(300, 0).entityClassName = "MCH_EntityHeli";
        world.blocked = true;
        for (int i = 0; i < 5; i++) missile.lock(aim);
        assertEquals(0, missile.getLockCount());
        world.blocked = false;
        missile.guidanceSystem.lockRange = 260;
        for (int i = 0; i < 5; i++) missile.lock(aim);
        assertEquals(0, missile.getLockCount());
        missile.guidanceSystem.lockRange = 300;
        for (int i = 0; i < 45; i++) {
            missile.lock(aim);
            missile.guidanceSystem.update();
        }
        assertTrue(missile.isClientHeatSeekerLocked());
        assertEquals(8102, missile.optionParameter1);
        MCH_EntityInfoClientTracker.updateEntities(Collections.<MCH_EntityInfo>emptyList(), ++world.time);
        missile.lock(aim);
        assertEquals(0, missile.optionParameter1);
        assertEquals(0, missile.getLockCount());

        // Exercise the server launch gate without spawning a projectile in the test world.
        world.isRemote = false;
        target.isDead = false;
        java.lang.reflect.Method valid = MCH_WeaponAAMissile.class.getDeclaredMethod(
            "isValidServerHeatSeekerTarget", MCH_WeaponParam.class, Entity.class);
        valid.setAccessible(true);
        target.posZ = 300;
        assertEquals(Boolean.TRUE, valid.invoke(missile, aim, target));
        target.posZ = 301;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
        target.posZ = 200;
        target.onGround = true;
        assertEquals(Boolean.FALSE, valid.invoke(missile, aim, target));
    }

    private MCH_EntityInfo publish(double z, float yaw) {
        MCH_EntityInfo snapshot = new MCH_EntityInfo(8102, "world", jet.name, "MCP_EntityPlane",
            0, 0, z, 0, 0, z - 1);
        snapshot.rotationYaw = yaw;
        snapshot.altitudeAboveGround = 100;
        MCH_EntityInfoClientTracker.updateEntities(Collections.singletonList(snapshot), world.time);
        return snapshot;
    }

    private static class TestPilot extends EntityPlayerMP {
        TestPilot() { super(null, null, null, null); }
        @Override public Team getTeam() { return null; }
        @Override public void addChatMessage(net.minecraft.util.IChatComponent message) { }
    }

    private static class TestPlane extends MCP_EntityPlane {
        MCP_PlaneInfo type;
        MCH_WeaponSet weapon;
        @Override public MCH_WeaponSet getCurrentWeapon(Entity user) { return weapon; }
        TestPlane(World world) { super(world); }
        @Override public MCP_PlaneInfo getAcInfo() { return type; }
        @Override public boolean isRadarEnabledRuntime() { return true; }
        @Override public int getSeatNum() { return 0; }
        @Override public Entity getRiddenByEntity() { return riddenByEntity; }
    }

    private static class TestShip extends MCH_EntityShip {
        MCH_ShipInfo type;
        MCH_WeaponSet weapon;
        @Override public MCH_WeaponSet getCurrentWeapon(Entity user) { return weapon; }
        @Override public boolean isRadarEnabledRuntime() { return true; }
        @Override public int getSeatNum() { return 0; }
        @Override public Entity getRiddenByEntity() { return riddenByEntity; }
        TestShip(World world) { super(world); }
        @Override public MCH_ShipInfo getAcInfo() { return type; }
    }

    private static class TestWorld extends World {
        ChunkProviderClient chunks;
        @Override public IChunkProvider getChunkProvider() { return chunks; }
        long time;
        Entity localTarget;
        boolean blocked;
        boolean ocean;
        @Override public java.util.List getEntitiesWithinAABB(Class type, AxisAlignedBB bounds) {
            return Collections.emptyList();
        }
        @Override public java.util.List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB bounds) {
            return localTarget == null ? Collections.emptyList() : Collections.singletonList(localTarget);
        }
        @Override public net.minecraft.block.Block getBlock(int x, int y, int z) {
            return ocean && y <= 63 ? net.minecraft.init.Blocks.water : net.minecraft.init.Blocks.air;
        }
        @Override public MovingObjectPosition func_147447_a(Vec3 from, Vec3 to, boolean liquids, boolean ignore, boolean last) {
            return blocked ? new MovingObjectPosition(0, 0, 0, 0, from) : null;
        }
        TestWorld() {
            super(null, "radar_test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override public long getTotalWorldTime() { return time; }
        @Override public Entity getEntityByID(int id) {
            for (Object e : loadedEntityList) if (((Entity)e).getEntityId() == id) return (Entity)e;
            return null;
        }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
