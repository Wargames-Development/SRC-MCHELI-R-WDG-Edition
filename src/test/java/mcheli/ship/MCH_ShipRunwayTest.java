package mcheli.ship;

import mcheli.MCH_Config;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.mob.MCH_GunnerEngagementTest;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class MCH_ShipRunwayTest {
    @Test public void aircraftOnMovingRunway() throws Throwable {
        ClassLoader loader = MCH_GunnerEngagementTest.newAircraftTestLoader();
        try {
            loader.loadClass(getClass().getName()).getMethod("runScenarios").invoke(null);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    public static void runScenarios() throws Exception {
        mcheli.MCH_MOD.proxy = new mcheli.MCH_CommonProxy();
        new MCH_Config(".", "unused.cfg");
        TestWorld world = new TestWorld();
        MCH_EntityShip ship = new MCH_EntityShip(world);
        MCH_ShipInfo carrier = new MCH_ShipInfo("carrier");
        carrier.loadItemData("adddecksection", "-128.6256, 17.98, 18.6");
        carrier.loadItemData("adddecksection", "128.6256, 17.98, 18.6");
        carrier.loadItemData("helipad", "-120, 112");
        ship.setAcInfo(carrier);
        ship.prevPosY = ship.posY = 64;
        MCP_PlaneInfo jet = new MCP_PlaneInfo("jet");
        jet.loadItemData("addseat", "0, 1, 1");
        jet.loadItemData("addpartlg", "0, 1.7, 2.1, 1, 0, 0, 90");
        jet.speed = 0.90F;
        jet.gravity = -0.038F;
        jet.motionFactor = 0.96F;
        jet.throttleUpDown = 0.45F;
        MCP_PlaneInfoManager.map.put(jet.name, jet);
        MCP_EntityPlane plane = new MCP_EntityPlane(world);
        plane.changeType(jet.name);
        world.aircraft = plane;
        plane.setPosition(6, 82.45 + plane.yOffset, -100);
        plane.prevPosY = plane.posY + 0.25;
        plane.motionY = -0.25;
        plane.motionZ = 0.6;
        carrier.deck.update(ship, 0);
        assertFalse(plane.onGround);
        carrier.loadItemData("planerunway", "-128.6256, 128.6256");
        carrier.deck.validate();
        carrier.deck.update(ship, 0);
        assertTrue(plane.onGround);
        assertEquals(82.6, plane.boundingBox.minY, 0.00001);
        assertEquals(0.6, plane.motionZ, 0.00001);
        plane.moveEntity(0, -0.08, 0.6);
        assertEquals(-99.4, plane.posZ, 0.00001);
        assertEquals(82.6, plane.boundingBox.minY, 0.00001);
        assertTrue(plane.onGround);
        MCH_Config.Collision_DestroyBlock.prmBool = false;
        plane.onUpdateAircraft();
        assertEquals(0, plane.motionZ, 0);
        ship.posZ = 0.45;
        ship.rotationYaw = 0.2F;
        carrier.deck.update(ship, 0);
        assertEquals(0.2, plane.rotationYaw, 0.00001);
        assertEquals(-99.4, MCH_ShipDeck.local(plane, 0, 64, 0.45, 0.2F).zCoord, 0.00001);
        plane.moveEntity(0, 0.25, 0.35);
        assertFalse(plane.onGround);
        assertEquals(82.85, plane.boundingBox.minY, 0.00001);
        assertEquals(plane.posZ - 0.35 + 99.4, plane.motionZ, 0.00001);

        // Exercise the normal piloted ground roll, with the carrier advancing 0.4 blocks per tick.
        ship.rotationYaw = ship.prevRotationYaw = 0;
        ship.prevPosZ = ship.posZ = 0;
        plane.setPosition(6, 82.6 + plane.yOffset, -100);
        plane.motionX = plane.motionY = plane.motionZ = 0;
        plane.setRotYaw(0);
        carrier.deck.update(ship, 0);
        EntityPlayer pilot = MCH_GunnerEngagementTest.newAircraftTestPilot(world);
        Field bounds = Entity.class.getDeclaredField("boundingBox");
        bounds.setAccessible(true);
        bounds.set(pilot, AxisAlignedBB.getBoundingBox(-0.3, 0, -0.3, 0.3, 1.8, 0.3));
        pilot.height = 1.8F;
        pilot.width = 0.6F;
        plane.riddenByEntity = pilot;
        pilot.ridingEntity = plane;
        for (int tick = 0; tick < 230; tick++) {
            world.tick = tick;
            ship.prevPosZ = ship.posZ;
            ship.posZ += 0.4;
            carrier.deck.update(ship, 0);
            plane.throttleUp = tick >= 30;
            plane.onUpdateAircraft();
            if (tick < 30) {
                assertTrue(plane.onGround);
                assertEquals(-100, plane.posZ - ship.posZ, 0.00001);
            }
            if (!plane.onGround) break;
        }
        assertFalse("The plane should rotate before it runs out of deck", plane.onGround);
        assertTrue(plane.boundingBox.minY > 82.6);
        assertTrue(plane.posZ - ship.posZ > -92 && plane.posZ - ship.posZ < 125);
        for (int tick = 0; tick < 15; tick++) {
            world.tick++;
            ship.prevPosZ = ship.posZ;
            ship.posZ += 0.4;
            plane.onUpdateAircraft();
            carrier.deck.update(ship, 0);
            assertFalse(plane.onGround);
        }

        // Cross the surface while braking with the plane updating before the ship.
        plane.foldLandingGear();
        assertTrue(plane.isLandingGearFolded());
        plane.setModeSwitchCooldown(0);
        plane.setCurrentThrottle(0.15);
        plane.setPosition(6, 90 + plane.yOffset, ship.posZ - 90);
        plane.motionY = -0.2;
        carrier.deck.update(ship, 0);
        assertFalse(plane.isLandingGearFolded());
        assertFalse(plane.onGround);
        plane.setPosition(6, 82.75 + plane.yOffset, ship.posZ - 85);
        plane.motionX = 0;
        plane.motionY = -0.24;
        plane.motionZ = 0.8;
        plane.throttleUp = false;
        plane.throttleDown = true;
        for (int tick = 0; tick < 80; tick++) {
            world.tick++;
            ship.prevPosZ = ship.posZ;
            ship.posZ += 0.4;
            plane.onUpdateAircraft();
            carrier.deck.update(ship, 0);
            assertTrue("Touchdown and rollout at tick " + tick, plane.onGround);
            assertEquals(82.6, plane.boundingBox.minY, 0.00001);
        }
        assertTrue(plane.posZ - ship.posZ > -85 && plane.posZ - ship.posZ < -60);
        assertEquals(0, plane.motionZ, 0.005);

        pilot.ridingEntity = null;
        plane.riddenByEntity = null;
        plane.setUnmountPosition(pilot, net.minecraft.util.Vec3.createVectorHelper(0, 1, 1));
        assertEquals(82.62, pilot.boundingBox.minY, 0.00001);
        assertEquals(3.5, plane.posX - pilot.posX, 0.00001);

        plane.setPosition(6, 79 + plane.yOffset, ship.posZ);
        plane.prevPosY = plane.posY;
        plane.onGround = false;
        carrier.deck.update(ship, 0);
        assertFalse(plane.onGround);
        assertEquals(79, plane.boundingBox.minY, 0.00001);

        MCH_EntityHeli heli = new MCH_EntityHeli(world);
        heli.setAcInfo(new MCH_HeliInfo("helicopter"));
        world.aircraft = heli;
        heli.setPosition(6, 82.6 + heli.yOffset, ship.posZ);
        heli.motionZ = 0.2;
        carrier.deck.update(ship, 0);
        assertTrue(heli.onGround);
        assertEquals(0, heli.motionZ, 0);
    }

    private static final class TestWorld extends World {
        private static final Block AIR = new Block(Material.air) {
            @Override public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) { return null; }
        };
        long tick;
        @Override public long getTotalWorldTime() { return tick; }
        Entity aircraft;
        TestWorld() {
            super(null, "test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override public boolean blockExists(int x, int y, int z) { return true; }
        @Override public Block getBlock(int x, int y, int z) { return AIR; }
        @Override public boolean checkChunksExist(int a, int b, int c, int d, int e, int f) { return true; }
        @Override public List getEntitiesWithinAABBExcludingEntity(Entity entity, AxisAlignedBB box) { return Collections.emptyList(); }
        @Override public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            return type.isInstance(aircraft) && box.intersectsWith(aircraft.boundingBox)
                    ? Collections.singletonList(aircraft) : Collections.emptyList();
        }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
