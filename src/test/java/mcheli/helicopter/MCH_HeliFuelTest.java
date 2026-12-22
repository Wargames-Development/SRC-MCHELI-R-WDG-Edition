package mcheli.helicopter;

import mcheli.aircraft.MCH_AircraftInventory;
import mcheli.aircraft.MCH_ItemFuel;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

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

public class MCH_HeliFuelTest {
    @Test public void helicopterRefuelsOnPartialGroundContact() throws Throwable {
        runInForge("runScenarios");
    }

    @Test public void pilotExitsHoverAtSeventyFivePercentCollective() throws Throwable {
        runInForge("runHoverScenario");
    }

    private void runInForge(String scenario) throws Throwable {
        Set<URL> paths = new LinkedHashSet<URL>();
        for (ClassLoader current = getClass().getClassLoader(); current != null; current = current.getParent())
            if (current instanceof URLClassLoader) Collections.addAll(paths, ((URLClassLoader)current).getURLs());
        try (LaunchClassLoader loader = new LaunchClassLoader(paths.toArray(new URL[paths.size()]))) {
            loader.addClassLoaderExclusion("org.junit.");
            ClassLoader previous = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(loader);
                loader.loadClass("cpw.mods.fml.common.Loader").getMethod("injectData", Object[].class).invoke(null,
                    new Object[]{new Object[]{"7", "10", "99", "99", "1.7.10", "9.05",
                        new File("build/heli-fuel-test-runtime"), Collections.emptyList()}});
                loader.loadClass(getClass().getName()).getMethod(scenario).invoke(null);
            } catch (InvocationTargetException failed) { throw failed.getCause(); }
            finally { Thread.currentThread().setContextClassLoader(previous); }
        }
    }

    private static TestHeli createHeli() throws Exception {
        Bootstrap.func_151354_b();
        Field mods = cpw.mods.fml.common.Loader.class.getDeclaredField("namedMods");
        mods.setAccessible(true); mods.set(cpw.mods.fml.common.Loader.instance(), Collections.emptyMap());

        return createHeli(new TestWorld());
    }

    private static TestHeli createHeli(TestWorld world) throws Exception {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        TestHeli heli = (TestHeli) ((sun.misc.Unsafe) field.get(null)).allocateInstance(TestHeli.class);
        heli.worldObj = world;
        return heli;
    }

    public static void runHoverScenario() throws Exception {
        TestHeli heli = createHeli();
        heli.info = new MCH_HeliInfo("hover");
        heli.setFuel(100);
        heli.setCurrentThrottle(0.0D);
        heli.switchHoveringMode(true);
        assertTrue(heli.isHoveringMode());
        for (int i = 0; i < 40; i++) heli.onUpdate_ControlHovering();
        assertEquals("idle hover", 1.0D, heli.getCurrentThrottle(), 0.0D);
        heli.exitHoveringModeByPilot();
        assertFalse(heli.isHoveringMode());
        assertEquals("exit after zero-collective descent", 0.75D, heli.getCurrentThrottle(), 0.0D);

        heli.throttleDown = true;
        heli.onUpdate_ControlNotHovering();
        heli.throttleDown = false;
        double manual = heli.getCurrentThrottle();
        assertTrue(manual < 0.75D);
        heli.exitHoveringModeByPilot();
        assertEquals("duplicate exit", manual, heli.getCurrentThrottle(), 0.0D);

        heli.setCurrentThrottle(1.0D);
        heli.switchHoveringMode(true);
        heli.exitHoveringModeByPilot();
        assertEquals("immediate exit from full collective", 0.75D, heli.getCurrentThrottle(), 0.0D);

        heli.setCurrentThrottle(0.55D);
        heli.switchHoveringMode(true);
        heli.onUpdate_ControlHovering();
        heli.switchHoveringMode(false);
        assertEquals("automatic exit", 0.55D, heli.getCurrentThrottle(), 0.0D);

        heli.enterGunnerMode();
        for (int i = 0; i < 30; i++) heli.onUpdate_ControlHovering();
        assertEquals("gunner mode", 1.0D, heli.getCurrentThrottle(), 0.0D);
    }

    public static void runScenarios() throws Exception {
        TestHeli heli = createHeli();
        TestWorld world = (TestWorld) heli.worldObj;
        heli.inventory = new MCH_AircraftInventory(heli);
        ItemStack can = new ItemStack(new MCH_ItemFuel(0));
        heli.inventory.setInventorySlotContents(0, can);
        Field bounds = Entity.class.getDeclaredField("boundingBox");
        bounds.setAccessible(true);
        bounds.set(heli, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));

        // The only solid block is at (-2, 63, 0). The rounded supply column is (-1, 1).
        heli.park(-1.5, 64, 0.5);
        heli.onGround = true;
        assertTrue(heli.isStationaryForReload());
        assertFalse("the single-column supply check misses the landing block", heli.canSupply());
        heli.updateFuel();
        assertEquals("grounded on one block", 100, heli.getFuel());
        assertEquals(100, can.getItemDamage());

        // No downward motion this tick, and only the edge of the hull overlaps the block.
        heli.park(-0.25, 64, 0.5);
        heli.onGround = false;
        heli.updateFuel();
        assertEquals("partial support", 200, heli.getFuel());
        assertEquals(200, can.getItemDamage());

        heli.park(-0.25, 70, 0.5);
        heli.updateFuel();
        assertEquals("airborne", 200, heli.getFuel());
        heli.park(-0.25, 64, 0.5);
        heli.wet = true;
        heli.updateFuel();
        assertEquals("non-floating helicopter in water", 200, heli.getFuel());
        assertEquals(200, can.getItemDamage());

        // A grounded supply vehicle uses the same receiver check as a can.
        TestHeli supplier = createHeli(world);
        supplier.setEntityId(2);
        supplier.info = new MCH_HeliInfo("supplier");
        supplier.info.fuelSupplyRange = 12;
        supplier.onGround = true;
        bounds.set(supplier, AxisAlignedBB.getBoundingBox(2, 64, 0, 4, 65, 2));
        world.receiver = heli;
        heli.wet = false;
        supplier.supplyFuel();
        assertEquals("ground supply on ledge", 230, heli.getFuel());
        heli.park(-0.25, 70, 0.5);
        supplier.supplyFuel();
        assertEquals("ground supply cannot reach an airborne receiver", 230, heli.getFuel());
        assertEquals(200, can.getItemDamage());
    }

    private static final class TestHeli extends MCH_EntityHeli {
        int fuel;
        boolean wet;
        MCH_HeliInfo info;
        MCH_AircraftInventory inventory;
        TestHeli(World world) { super(world); }
        void enterGunnerMode() { isGunnerMode = true; }
        @Override protected boolean canUseBlades() { return true; }
        void park(double x, double y, double z) {
            posX = x;
            posY = y + 0.35;
            posZ = z;
            boundingBox.setBounds(x - 1, y, z - 1, x + 1, y + 0.7, z + 1);
        }
        @Override public int getCountOnUpdate() { return 10; }
        @Override public MCH_HeliInfo getAcInfo() { return info; }
        @Override public int getMaxFuel() { return 1000; }
        @Override public int getFuel() { return fuel; }
        @Override public void setFuel(int value) { fuel = value; }
        @Override public boolean isInWater() { return wet; }
        @Override public MCH_AircraftInventory getGuiInventory() { return inventory; }
    }

    private static final class TestWorld extends World {
        TestHeli receiver;
        TestWorld() {
            super(null, "fuel", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override public boolean blockExists(int x, int y, int z) { return true; }
        @Override public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            return Collections.singletonList(receiver);
        }
        @Override public Block getBlock(int x, int y, int z) {
            return x == -2 && y == 63 && z == 0 ? Blocks.stone : Blocks.air;
        }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
