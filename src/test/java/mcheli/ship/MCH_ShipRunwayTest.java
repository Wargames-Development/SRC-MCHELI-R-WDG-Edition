package mcheli.ship;

import mcheli.MCH_Config;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_AircraftPacketHandler;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.mob.MCH_GunnerEngagementTest;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_PlanePacketHandler;
import mcheli.plane.MCP_PlanePacketPlayerControl;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class MCH_ShipRunwayTest {
    @Test public void aircraftOnMovingRunway() throws Throwable {
        // The automatic gear sensor checks block IDs. Unregistered test air has ID -1.
        Set<URL> paths = new LinkedHashSet<URL>();
        for (ClassLoader current = getClass().getClassLoader(); current != null; current = current.getParent())
            if (current instanceof URLClassLoader) Collections.addAll(paths, ((URLClassLoader) current).getURLs());
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        try (LaunchClassLoader loader = new LaunchClassLoader(paths.toArray(new URL[paths.size()]))) {
            loader.addClassLoaderExclusion("org.junit.");
            Thread.currentThread().setContextClassLoader(loader);
            loader.loadClass("cpw.mods.fml.common.Loader").getMethod("injectData", Object[].class).invoke(null,
                    new Object[]{new Object[]{"7", "10", "99", "99", "1.7.10", "9.05",
                            new File("build/runway-test-runtime"), Collections.emptyList()}});
            loader.loadClass("net.minecraft.init.Bootstrap").getMethod("func_151354_b").invoke(null);
            ClassLoader aircraft = (ClassLoader) loader.loadClass(MCH_GunnerEngagementTest.class.getName())
                    .getMethod("newAircraftTestLoader").invoke(null);
            aircraft.loadClass(getClass().getName()).getMethod("runScenarios").invoke(null);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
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

        jet.loadItemData("enablevtol", "true");
        checkVerticalFlight(world, ship, carrier, jet, pilot);

        MCH_EntityHeli heli = new MCH_EntityHeli(world);
        heli.setAcInfo(new MCH_HeliInfo("helicopter"));
        world.aircraft = heli;
        heli.setPosition(6, 82.6 + heli.yOffset, ship.posZ);
        heli.motionZ = 0.2;
        carrier.deck.update(ship, 0);
        assertTrue(heli.onGround);
        assertEquals(0, heli.motionZ, 0);
        checkHangar(world, carrier, jet, pilot);
        checkDeckSeats(pilot);
    }

    private static void selectSeat(EntityPlayer pilot, int number) {
        Entity original = pilot.ridingEntity;
        MCH_AircraftPacketHandler.onPacket_PlayerControl(pilot,
                com.google.common.io.ByteStreams.newDataInput(new byte[]{(byte) (number << 4)}));
        assertSame(original, pilot.ridingEntity);
        MCH_AircraftPacketHandler.drainShipSeats();
    }

    private static void checkDeckSeats(EntityPlayer pilot) throws Exception {
        MCH_ShipInfo info = new MCH_ShipInfo("destroyer");
        info.loadItemData("adddecksection", "-80,10,7");
        info.loadItemData("adddecksection", "80,10,7");
        info.loadItemData("addseat", "0,17,-5.6");
        info.loadItemData("addgunnerseat", "0,11,18,0,13,18,false,-65,10,false");
        info.loadItemData("addgunnerseat", "8.31,8.44,-75.73,8.31,9.85,-75.73,false,-50,20,false");
        assertTrue(info.isValidData());
        MCH_ShipInfoManager.map.put(info.name, info);
        checkStations(pilot, info);
    }

    private static void checkStations(EntityPlayer pilot, MCH_ShipInfo info) {
        TestWorld world = new TestWorld();
        pilot.worldObj = world;
        pilot.setSneaking(false);
        world.playerEntities.add(pilot);
        MCH_EntityShip ship = new MCH_EntityShip(world);
        ship.setTypeName(info.name);
        ship.setPosition(0, 64, 0);
        world.aircraft = ship;
        ship.createSeats("test-ship");
        MCH_EntitySeat aft = ship.getSeat(1);
        assertTrue(aft.posZ < -75);
        pilot.mountEntity(ship);
        for (int i = 0; i < 5; i++) {
            selectSeat(pilot, 3);
            assertSame(aft, pilot.ridingEntity);
            assertSame(pilot, aft.riddenByEntity);
            assertEquals(2, ship.getSeatIdByEntity(pilot));
            selectSeat(pilot, 1);
            assertSame(ship, pilot.ridingEntity);
        }
        // Simulate the stern unloading between an Alt+3 request and the server tick.
        MCH_AircraftPacketHandler.onPacket_PlayerControl(pilot,
                com.google.common.io.ByteStreams.newDataInput(new byte[]{0x30}));
        world.stations.remove(aft);
        world.sternLoaded = false;
        MCH_AircraftPacketHandler.drainShipSeats();
        assertSame(ship, pilot.ridingEntity);
        for (int i = 0; i < 45; i++) ship.onUpdate_Seats();
        assertNull(ship.getSeat(1));
        assertFalse(aft.isDead);
        world.sternLoaded = true;
        world.stations.add(aft);
        for (int i = 0; i < 45; i++) ship.onUpdate_Seats();
        assertSame(aft, ship.getSeat(1));
        assertSame(ship, aft.getParent());
        assertEquals(info.getNumSeat() - 1, world.stations.size());
        selectSeat(pilot, 3);
        assertSame(aft, pilot.ridingEntity);
        assertFalse(aft.writeMountToNBT(new NBTTagCompound()));
        net.minecraft.entity.EntityList.classToStringMapping.put(MCH_EntitySeat.class, "test.station");
        NBTTagCompound station = new NBTTagCompound();
        assertTrue(aft.writeToNBTOptional(station));
        assertEquals(ship.getCommonUniqueId(), station.getString("ParentUniqueID"));
        assertEquals(1, station.getInteger("SeatID"));
        MCH_AircraftPacketHandler.onPacket_PlayerControl(pilot,
                com.google.common.io.ByteStreams.newDataInput(new byte[]{0x10}));
        new mcheli.MCH_ServerTickHandler().onLogout(new cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent(pilot));
        MCH_AircraftPacketHandler.drainShipSeats();
        assertNull(pilot.ridingEntity);
        assertNull(aft.riddenByEntity);
    }

    private static void checkHangar(TestWorld world, MCH_ShipInfo carrier, MCP_PlaneInfo jet, EntityPlayer pilot) throws Exception {
        // The isolated class loader strips mod startup. Supply the normal removal callback and player health.
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) singleton.get(null);
        Field field = mcheli.MCH_MOD.class.getField("entityInfoManager");
        unsafe.putObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field),
                unsafe.allocateInstance(mcheli.MCH_EntityInfoManager.class));
        Field watcher = Entity.class.getDeclaredField("dataWatcher");
        watcher.setAccessible(true);
        watcher.set(pilot, new net.minecraft.entity.DataWatcher(pilot));
        pilot.getDataWatcher().addObject(6, 20F);
        pilot.ridingEntity = null;
        pilot.setSneaking(true);
        world.playerEntities.add(pilot);
        world.getScoreboard().createTeam("crew");
        world.getScoreboard().createTeam("other");
        world.getScoreboard().func_151392_a(pilot.getCommandSenderName(), "crew");
        world.difficultySetting = net.minecraft.world.EnumDifficulty.NORMAL;
        carrier.loadItemData("addseat", "0, 1, 1");
        carrier.loadItemData("hangardeck", "7.4, 14, -93, 84");
        carrier.loadItemData("addhangarlift", "8, -42, 21.32, 12, -24");
        carrier.loadItemData("addhangarbay", "-72");
        MCH_ShipInfoManager.map.put(carrier.name, carrier);
        MCH_EntityShip ship = new MCH_EntityShip(world);
        ship.setTypeName(carrier.name);
        ship.setPosition(0, 64, 0);
        pilot.setPosition(11, 82.6, -42);
        jet.maxFuel = 900;
        MCP_EntityPlane plane = new MCP_EntityPlane(world);
        plane.setTypeName(jet.name);
        plane.setTextureName("camo");
        plane.setFuel(321);
        plane.setDamageTaken(25);
        plane.getGuiInventory().setInventorySlotContents(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.apple, 3));
        plane.setPosition(8, 82.6 + plane.yOffset, -42);
        plane.onGround = true;
        world.aircraft = plane;
        EntityPlayer visitor = MCH_GunnerEngagementTest.newAircraftTestPilot(world);
        Field name = visitor.getClass().getDeclaredField("name");
        name.setAccessible(true);
        name.set(visitor, "visitor");
        watcher.set(visitor, new net.minecraft.entity.DataWatcher(visitor));
        visitor.getDataWatcher().addObject(6, 20F);
        Field bounds = Entity.class.getDeclaredField("boundingBox");
        bounds.setAccessible(true);
        bounds.set(visitor, pilot.boundingBox.copy());
        visitor.height = 1.8F;
        visitor.width = 0.6F;
        visitor.setSneaking(true);
        world.playerEntities.add(visitor);
        world.getScoreboard().func_151392_a("visitor", "other");
        ship.riddenByEntity = visitor;
        ship.board(pilot);
        assertFalse(plane.isDead);
        ship.riddenByEntity = null;
        String deckOnly = "Hangar reserved for naval jets. Park this aircraft on deck";
        MCH_EntityHeli heli = new MCH_EntityHeli(world);
        heli.setAcInfo(new MCH_HeliInfo("helicopter"));
        heli.setPosition(8, 82.6 + heli.yOffset, -42);
        heli.onGround = true;
        world.aircraft = heli;
        assertEquals(deckOnly, ship.hangar.use(pilot));
        assertFalse(heli.isDead);
        assertTrue(ship.hangar.empty());
        world.aircraft = plane;
        assertEquals(deckOnly, ship.hangar.use(pilot));
        assertFalse(plane.isDead);
        assertTrue(ship.hangar.empty());
        assertEquals(321, plane.getFuel());
        assertEquals(3, plane.getGuiInventory().getStackInSlot(0).stackSize);
        jet.loadItemData("carrierstorage", "true");
        plane.motionZ = 0.4;
        ship.board(pilot);
        assertFalse(plane.isDead);
        plane.motionZ = 0;
        plane.riddenByEntity = pilot;
        ship.board(pilot);
        assertFalse(plane.isDead);
        plane.riddenByEntity = null;
        assertTrue(ship.canReachDeck(pilot));
        visitor.openContainer = new mcheli.aircraft.MCH_AircraftGuiContainer(visitor, plane);
        ship.board(pilot);
        assertFalse(plane.isDead);
        assertTrue(ship.hangar.empty());
        visitor.openContainer = null;
        ship.board(pilot);
        assertTrue(plane.isDead);
        assertFalse(ship.canPickUpByAttack(pilot));
        assertTrue(ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY).contains("jet,camo"));
        assertFalse(ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY).contains("321"));
        net.minecraft.nbt.NBTTagCompound saved = new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.entity.EntityList.classToStringMapping.put(MCH_EntityShip.class, "test.ship");
        pilot.mountEntity(ship);
        assertFalse(ship.writeMountToNBT(new NBTTagCompound()));
        assertTrue(ship.writeToNBTOptional(saved));
        new mcheli.MCH_ServerTickHandler().onLogout(new cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent(pilot));
        assertNull(pilot.ridingEntity);
        assertNull(ship.riddenByEntity);
        assertEquals(1, saved.getTagList("ShipHangar", 10).tagCount());
        // The aircraft was stored before its eligibility changed.
        jet.loadItemData("carrierstorage", "false");
        ship = new MCH_EntityShip(world);
        ship.readFromNBT(saved);
        pilot.setPosition(12, 82.6, -24);
        ship.board(pilot);
        assertEquals(71.42, pilot.boundingBox.minY, 0.01);
        ship.prevPosX = ship.posX;
        ship.prevPosZ = ship.posZ;
        ship.prevPosY = ship.posY;
        ship.posZ = 0.4;
        carrier.deck.update(ship, 0);
        assertEquals(-23.6, pilot.posZ, 0.001);
        assertEquals(71.4, pilot.boundingBox.minY, 0.001);
        ship.board(pilot);
        assertEquals(82.62, pilot.boundingBox.minY, 0.01);
        visitor.setPosition(4, 71.4, -72);
        ship.board(visitor);
        assertTrue(ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY).startsWith(";"));
        world.getScoreboard().func_151392_a("visitor", "crew");
        ship.board(visitor);
        assertFalse(ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY).startsWith(";"));
        world.getScoreboard().func_151392_a("visitor", "other");
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        pilot.setPosition(4, 71.4, -72);
        ship.board(pilot);
        ship.onChunkLoad();
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        assertEquals(0, world.spawns);
        ship.board(pilot);
        ship.board(pilot);
        world.tick += MCH_ShipHangar.TRAVEL;
        world.blocked = true;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        world.blocked = false;
        ship.board(pilot);
        world.tick += MCH_ShipHangar.TRAVEL;
        world.reject = true;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        world.reject = false;
        MCP_EntityPlane duplicate = new MCP_EntityPlane(world);
        duplicate.readFromNBT(saved.getTagList("ShipHangar", 10).getCompoundTagAt(0).getCompoundTag("Aircraft"));
        world.loadedEntityList.add(duplicate);
        ship.board(pilot);
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        assertEquals(0, world.spawns);
        world.loadedEntityList.remove(duplicate);
        // A creative player may fly out to watch a lift they called from a bay.
        // Check the real end-of-travel decision, including the player's obstruction of the pad.
        world.observer = pilot;
        pilot.capabilities.isFlying = true;
        pilot.capabilities.isCreativeMode = false;
        ship.board(pilot);
        pilot.setPosition(35, 95, -42);
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        assertFalse(ship.hangar.empty());
        pilot.capabilities.isCreativeMode = true;
        for (double[] position : new double[][]{{115, 95, -42}, {8, 83, -42}}) {
            pilot.setPosition(4, 71.4, -72);
            ship.board(pilot);
            pilot.setPosition(position[0], position[1], position[2]);
            world.tick += MCH_ShipHangar.TRAVEL;
            ship.hangar.tick();
            assertFalse(ship.hangar.empty());
            assertEquals(0, world.spawns);
        }
        pilot.setPosition(4, 71.4, -72);
        ship.board(pilot);
        pilot.setPosition(35, 95, -42);
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        ship.hangar.tick();
        pilot.capabilities.isCreativeMode = pilot.capabilities.isFlying = false;
        world.observer = null;
        pilot.setPosition(4, 71.4, -72);
        assertTrue(ship.hangar.empty());
        assertEquals(1, world.spawns);
        MCP_EntityPlane restored = (MCP_EntityPlane) world.aircraft;
        assertNotSame(plane, restored);
        assertEquals(plane.getUniqueID(), restored.getUniqueID());
        assertEquals(25, restored.getDamageTaken());
        assertEquals(321, restored.getFuel());
        assertEquals(3, restored.getGuiInventory().getStackInSlot(0).stackSize);
        assertEquals("camo", restored.getTextureName());
        NBTTagCompound planeSave = new NBTTagCompound();
        restored.writeToNBT(planeSave);
        assertEquals(1L, planeSave.getCompoundTag("ForgeData").getLong(MCH_HangarTransfers.CYCLE));
        // A stale carrier chunk must not release another copy after the deployed jet has unloaded.
        NBTTagCompound receipts = new NBTTagCompound();
        MCH_HangarTransfers.get(world).writeToNBT(receipts);
        TestWorld restarted = new TestWorld();
        MCH_HangarTransfers.get(restarted).readFromNBT(receipts);
        MCH_EntityShip stale = new MCH_EntityShip(restarted);
        stale.readFromNBT(saved);
        pilot.worldObj = restarted;
        restarted.playerEntities.add(pilot);
        stale.board(pilot);
        restarted.tick += MCH_ShipHangar.TRAVEL;
        stale.hangar.tick();
        assertEquals(0, restarted.spawns);
        assertFalse(stale.hangar.empty());
        pilot.worldObj = world;
        assertEquals(82.6, restored.boundingBox.minY, 0.001);
        pilot.setPosition(11, 82.6, -42);
        assertEquals(deckOnly, ship.hangar.use(pilot));
        assertFalse(restored.isDead);
        assertTrue(ship.hangar.empty());
        jet.loadItemData("carrierstorage", "true");
        ship.board(pilot);
        assertFalse(ship.hangar.empty());
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        jet.loadItemData("boundingbox", "0, 1.5, -2, 4, 3, 9, 1, DEFAULT, FUSELAGE");
        pilot.setPosition(4, 71.4, -72);
        ship.board(pilot);
        world.observer = pilot;
        pilot.capabilities.isCreativeMode = pilot.capabilities.isFlying = true;
        pilot.setPosition(8, 89.6, -42);
        world.tick += MCH_ShipHangar.TRAVEL;
        ship.hangar.tick();
        assertTrue("Flying seven blocks over a clear plane should allow delivery", ship.hangar.empty());
        assertEquals(2, world.spawns);
        pilot.capabilities.isCreativeMode = pilot.capabilities.isFlying = false;
        world.observer = null;
        pilot.setPosition(11, 82.6, -42);
        ship.board(pilot);
        assertFalse(ship.hangar.empty());
        NBTTagCompound beforeLoss = new NBTTagCompound();
        ship.writeToNBT(beforeLoss);
        assertFalse(MCH_HangarTransfers.get(world).used(beforeLoss.getTagList("ShipHangar", 10).getCompoundTagAt(0)));
        ship.destroyAircraft(net.minecraft.util.DamageSource.generic);
        assertTrue(MCH_HangarTransfers.get(world).used(beforeLoss.getTagList("ShipHangar", 10).getCompoundTagAt(0)));
        assertTrue(ship.hangar.empty());
        assertEquals("", ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY));
        assertEquals("Destroying the ship must not release the stored jet", 2, world.spawns);
    }

    private static void requestVtol(EntityPlayer pilot, int mode) {
        MCP_PlanePacketPlayerControl packet = new MCP_PlanePacketPlayerControl();
        packet.switchVtol = (byte) mode;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.writeData(new DataOutputStream(bytes));
        MCP_PlanePacketHandler.onPacket_PlayerControl(pilot, com.google.common.io.ByteStreams.newDataInput(bytes.toByteArray()));
    }

    private static void checkVerticalFlight(TestWorld world, MCH_EntityShip ship, MCH_ShipInfo carrier,
                                            MCP_PlaneInfo jet, EntityPlayer pilot) {
        MCP_EntityPlane plane = new MCP_EntityPlane(world);
        plane.changeType(jet.name);
        plane.setFuel(jet.maxFuel);
        world.aircraft = plane;
        pilot.ridingEntity = plane;
        plane.riddenByEntity = pilot;
        ship.prevPosZ = ship.posZ;
        plane.setPosition(6, 82.6 + plane.yOffset, ship.posZ + 45);
        carrier.deck.update(ship, 0);
        assertTrue(plane.onGround);
        requestVtol(pilot, 2);
        assertEquals(0, plane.getVtolMode());
        requestVtol(pilot, 1);
        assertEquals(1, plane.getVtolMode());
        requestVtol(pilot, 0);
        assertTrue("Cannot reverse an unfinished transition", plane.getNozzleStat());
        plane.setCurrentThrottle(1);
        for (int i = 0; i < 150; i++) {
            verticalTick(world, ship, carrier, plane);
            if (plane.getVtolMode() == 1) {
                assertTrue(plane.onGround);
                assertEquals(45, plane.posZ - ship.posZ, 0.0001);
            }
        }
        assertEquals(2, plane.getVtolMode());
        assertFalse(plane.onGround);
        assertTrue(plane.boundingBox.minY > 82.6 + 15);
        assertTrue(plane.isLandingGearFolded());
        plane.setCurrentThrottle(0.75);
        for (int i = 0; i < 40; i++) verticalTick(world, ship, carrier, plane);
        assertEquals(0, plane.motionY, 0.0001);
        plane.setCurrentThrottle(0.61);
        for (int i = 0; i < 140 && plane.boundingBox.minY > 95; i++) verticalTick(world, ship, carrier, plane);
        plane.setCurrentThrottle(0.71);
        for (int i = 0; i < 80 && plane.boundingBox.minY > 91; i++) verticalTick(world, ship, carrier, plane);
        assertFalse(plane.onGround);
        assertFalse("Extend before contact even above conventional approach throttle", plane.isLandingGearFolded());
        plane.setCurrentThrottle(0.64);
        for (int i = 0; i < 110 && !plane.onGround; i++) verticalTick(world, ship, carrier, plane);
        assertTrue(plane.onGround);
        assertEquals(82.6, plane.boundingBox.minY, 0.00001);
        double parked = plane.posZ - ship.posZ;
        for (int i = 0; i < 20; i++) verticalTick(world, ship, carrier, plane);
        assertEquals(parked, plane.posZ - ship.posZ, 0.0001);
        plane.setCurrentThrottle(1);
        for (int i = 0; i < 45; i++) verticalTick(world, ship, carrier, plane);
        assertFalse(plane.onGround);
        requestVtol(pilot, 0);
        for (int i = 0; i < 65; i++) verticalTick(world, ship, carrier, plane);
        assertEquals(0, plane.getVtolMode());
        assertTrue(plane.motionZ > 0.5);
        assertFalse(plane.onGround);

        // Leave room aft for the deck to travel under the aircraft during the hover and descent.
        plane.setPosition(6, 105 + plane.yOffset, ship.posZ - 60);
        plane.setCurrentThrottle(0.75);
        requestVtol(pilot, 1);
        for (int i = 0; i < 115; i++) verticalTick(world, ship, carrier, plane);
        assertEquals(2, plane.getVtolMode());
        assertEquals(0, plane.motionZ, 0.01);
        assertEquals(0, plane.motionY, 0.001);
        assertFalse(plane.onGround);
        plane.setCurrentThrottle(0.60);
        for (int i = 0; i < 240 && !plane.onGround; i++) verticalTick(world, ship, carrier, plane);
        assertTrue("Touchdown after conversion, deck Z = " + (plane.posZ - ship.posZ), plane.onGround);
        assertEquals(82.6, plane.boundingBox.minY, 0.00001);
        pilot.ridingEntity = null;
        plane.riddenByEntity = null;
        plane.setUnmountPosition(pilot, net.minecraft.util.Vec3.createVectorHelper(0, 1, 1));
        assertEquals(82.62, pilot.boundingBox.minY, 0.00001);
        verticalTick(world, ship, carrier, plane);
        assertEquals(0, plane.getCurrentThrottle(), 0);
    }

    private static void verticalTick(TestWorld world, MCH_EntityShip ship, MCH_ShipInfo carrier, MCP_EntityPlane plane) {
        world.tick++;
        ship.prevPosZ = ship.posZ;
        ship.posZ += 0.4;
        carrier.deck.update(ship, 0);
        // Exercise the aircraft tick without the unrelated world and radar updates in EntityAircraft.
        plane.setModeSwitchCooldown(Math.max(0, plane.getModeSwitchCooldown() - 1));
        plane.updateParts(0);
        plane.onUpdateAircraft();
    }

    private static final class TestWorld extends World {
        long tick;
        @Override public long getTotalWorldTime() { return tick; }
        Entity aircraft;
        TestWorld() {
            super(null, "test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        final List<MCH_EntitySeat> stations = new java.util.ArrayList<>();
        boolean sternLoaded = true;
        @Override public boolean blockExists(int x, int y, int z) { return sternLoaded || z > -70; }
        @Override public Block getBlock(int x, int y, int z) { return Blocks.air; }
        boolean blocked, reject;
        int spawns;
        @Override public boolean spawnEntityInWorld(Entity entity) {
            if (reject) return false;
            if (entity instanceof MCH_EntitySeat) return stations.add((MCH_EntitySeat) entity);
            if (entity instanceof mcheli.aircraft.MCH_EntityAircraft)
                ((mcheli.aircraft.MCH_EntityAircraft) entity).createSeats(java.util.UUID.randomUUID().toString());
            aircraft = entity;
            spawns++;
            return true;
        }
        @Override public boolean checkChunksExist(int a, int b, int c, int d, int e, int f) { return !blocked; }
        EntityPlayer observer;
        @Override public List getEntitiesWithinAABBExcludingEntity(Entity entity, AxisAlignedBB box) {
            return observer != null && box.intersectsWith(observer.boundingBox)
                    ? Collections.singletonList(observer) : Collections.emptyList();
        }
        @Override public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            if (type == MCH_EntitySeat.class) {
                List<MCH_EntitySeat> found = new java.util.ArrayList<>();
                for (MCH_EntitySeat s : stations) if (s.boundingBox.intersectsWith(box)) found.add(s);
                return found;
            }
            return type.isInstance(aircraft) && box.intersectsWith(aircraft.boundingBox)
                    ? Collections.singletonList(aircraft) : Collections.emptyList();
        }
        @Override public Entity getEntityByID(int id) {
            for (MCH_EntitySeat station : stations) if (station.getEntityId() == id) return station;
            return aircraft != null && aircraft.getEntityId() == id ? aircraft : null;
        }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
