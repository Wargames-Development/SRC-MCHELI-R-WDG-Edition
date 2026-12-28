package mcheli.ship;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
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
import java.util.Set;

import static org.junit.Assert.*;

public class MCH_ShipLilyPadTest {
    @Test public void lilyPadsClearBeforeHullCollision() throws Throwable {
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
                        new File("build/ship-test-runtime"), Collections.emptyList()}});
                loader.loadClass(getClass().getName()).getMethod("runScenarios").invoke(null);
            } catch (InvocationTargetException failed) { throw failed.getCause(); }
            finally { Thread.currentThread().setContextClassLoader(previous); }
        }
    }

    public static void runScenarios() throws Exception {
        Bootstrap.func_151354_b();
        Field mods = cpw.mods.fml.common.Loader.class.getDeclaredField("namedMods");
        mods.setAccessible(true); mods.set(cpw.mods.fml.common.Loader.instance(), Collections.emptyMap());

        TestWorld world = new TestWorld();
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        MCH_EntityShip ship = (MCH_EntityShip) ((sun.misc.Unsafe)field.get(null)).allocateInstance(MCH_EntityShip.class);
        ship.worldObj = world;
        AxisAlignedBB hull = AxisAlignedBB.getBoundingBox(-1, 64.015625, -1, 1, 64.72, 1);
        ship.clearLilyPads(hull.addCoord(0, 0, 0.8));
        assertEquals(1, world.broken);
        world.padZ = -2;
        ship.clearLilyPads(hull.addCoord(0, 0, -0.8));
        assertEquals(2, world.broken);
        world.padZ = 0;
        ship.clearLilyPads(hull);
        assertEquals(3, world.broken);
        world.isRemote = true;
        ship.clearLilyPads(hull);
        assertEquals(3, world.broken);
    }

    private static final class TestWorld extends World {
        int padZ = 1;
        int broken;
        TestWorld() {
            super(null, "pads", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override public boolean blockExists(int x, int y, int z) { return x >= 0; }
        @Override public Block getBlock(int x, int y, int z) {
            assertTrue("No unloaded chunk reads", x >= 0);
            return y == 64 && z == padZ ? Blocks.waterlily : Blocks.stone;
        }
        @Override public boolean func_147480_a(int x, int y, int z, boolean drops) {
            assertSame(Blocks.waterlily, getBlock(x, y, z));
            broken++;
            return true;
        }
        @Override public net.minecraft.entity.Entity getEntityByID(int id) { return null; }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
