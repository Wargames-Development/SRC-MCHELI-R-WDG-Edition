package mcheli;

import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.render.MCH_RenderRWR;
import net.minecraft.entity.Entity;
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
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class MCH_RadarSignatureTest {
    private final MCP_PlaneInfo radar = new MCP_PlaneInfo("test_radar");
    private final MCP_PlaneInfo jet = new MCP_PlaneInfo("test_b2_signature");
    private TestWorld world;
    private TestPlane emitter, target;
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
        fixture.directionalLimitsInterpolateAndIncludeHeight();
        fixture.distantSnapshotStaysVisibleBetweenSweepsAndDropsOnExit();
        fixture.acmCannotBypassStealthRange();
        fixture.bothServerReportsDropOnTurnAndRequireFreshAcquisition();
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
    }

    private static class TestPlane extends MCP_EntityPlane {
        MCP_PlaneInfo type;
        TestPlane(World world) { super(world); }
        @Override public MCP_PlaneInfo getAcInfo() { return type; }
        @Override public boolean isRadarEnabledRuntime() { return true; }
        @Override public int getSeatNum() { return 0; }
        @Override public Entity getRiddenByEntity() { return riddenByEntity; }
    }

    private static class TestWorld extends World {
        long time;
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
