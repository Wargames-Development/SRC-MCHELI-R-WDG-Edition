package mcheli.tank;

import mcheli.aircraft.MCH_BoundingBox;
import mcheli.wrapper.W_Reflection;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class MCH_WheeledStepTest {
    private static final Block SOLID = new Block(Material.rock) { };

    @Test public void fastDiagonalAcrossStepCornerUnderOverhangKeepsFloorClear() throws Exception {
        TestTank tank = tank(new StepWorld(3, false));
        tank.motionX = 1.5D;
        tank.motionZ = 0.5D;
        tank.moveEntity(tank.motionX, -0.1D, tank.motionZ);

        assertEquals(1.5D, tank.posX, 1.0E-9D);
        assertEquals(2.4D, tank.posZ, 1.0E-9D);
        assertEquals(1.0D, tank.boundingBox.minY, 1.0E-9D);
        tank.moveEntity(tank.motionX, -0.1D, tank.motionZ);
        assertEquals(3.0D, tank.posX, 1.0E-9D);
        assertFalse(tank.isCollidedHorizontally);
    }

    @Test public void stepsOntoSupportedTreadWithClippedButSufficientLift() throws Exception {
        TestTank tank = tank(new StepWorld(3, false));
        tank.motionX = 1.5D;
        tank.moveEntity(tank.motionX, -0.1D, 0.0D);

        assertEquals(2.0D, tank.boundingBox.minY, 1.0E-9D);
        assertEquals(1.5D, tank.motionX, 1.0E-9D);
        assertTrue(tank.onGround);
    }

    @Test public void refusesWallsAndStepsWithoutHeadroom() throws Exception {
        for (StepWorld world : new StepWorld[]{new StepWorld(3, true), new StepWorld(2, false)}) {
            TestTank tank = tank(world);
            tank.motionX = 1.5D;
            tank.moveEntity(tank.motionX, -0.1D, 0.0D);

            assertEquals(0.0D, tank.posX, 1.0E-9D);
            assertEquals(0.0D, tank.motionX, 1.0E-9D);
            assertEquals(1.0D, tank.boundingBox.minY, 1.0E-9D);
            assertTrue(tank.isCollidedHorizontally);
        }
    }

    @Test public void fallingAcrossShallowDitchKeepsHorizontalMomentum() throws Exception {
        for (double speed : new double[]{0.5D, 1.5D, 1.9D}) {
            TestTank tank = tank(new DitchWorld());
            tank.stepHeight = 0.6F;
            tank.setPosition(2.0D, 0.96D, 1.5D);
            // The hull has just descended into the three-block gap and lost ground contact.
            tank.onGround = false;
            tank.motionX = speed;
            for (int tick = 0; tick < 8; ++tick) {
                tank.moveEntity(tank.motionX, -0.08D, 0.0D);
                assertEquals(speed, tank.motionX, 1.0E-9D);
                assertFalse(tank.isCollidedHorizontally);
            }
            assertTrue(tank.posX > 5.0D);
            assertEquals(1.0D, tank.boundingBox.minY, 1.0E-9D);
        }
    }

    @Test public void airborneStepStillRefusesTallWallsAndUnsupportedHops() throws Exception {
        for (boolean wall : new boolean[]{true, false}) {
            TestTank tank = tank(new StepWorld(100, false) {
                @Override public Block getBlock(int x, int y, int z) {
                    return x == 4 && y >= 0 && y <= (wall ? 3 : 0) ? SOLID : null;
                }
            });
            tank.stepHeight = 0.6F;
            tank.setPosition(2.9D, 0.96D, 1.5D);
            tank.onGround = false;
            tank.motionX = 4.0D;
            tank.moveEntity(tank.motionX, -0.08D, 0.0D);
            assertEquals(0.0D, tank.motionX, 0.0D);
            assertTrue(tank.isCollidedHorizontally);
            assertTrue(tank.boundingBox.maxX <= 4.0D);
        }
    }

    private static TestTank tank(World world) throws Exception {
        // The aircraft constructor needs live mod initialization. Supply only the state used by moveEntity.
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        TestTank tank = (TestTank)((sun.misc.Unsafe)singleton.get(null)).allocateInstance(TestTank.class);
        tank.worldObj = world;
        tank.extraBoundingBox = new MCH_BoundingBox[0];
        tank.stepHeight = 1.5F;
        tank.width = 2.0F;
        tank.height = 0.7F;
        tank.onGround = true;
        tank.posY = 1.0D;
        tank.posZ = 1.9D;
        W_Reflection.setBoundingBox(tank, AxisAlignedBB.getBoundingBox(-1.0D, 1.0D, 0.9D, 1.0D, 1.7D, 2.9D));
        return tank;
    }

    private static final class TestTank extends MCH_EntityTank {
        TestTank(World world) { super(world); }
        @Override public boolean isWheeledHandling() { return true; }
        @Override protected void doBlockCollisions() { }
    }

    static class StepWorld extends World {
        private final int overheadY;
        private final boolean wall;

        StepWorld(int overheadY, boolean wall) {
            super(null, "vehicle_step", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() { }
                @Override public void calculateInitialWeather() { }
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
            this.overheadY = overheadY;
            this.wall = wall;
        }

        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() { }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override public boolean blockExists(int x, int y, int z) { return true; }
        @Override public Block getBlock(int x, int y, int z) {
            if (y == 0 || x == 1 && z == 0 && (y == 1 || wall && y == 2)
                || x == 0 && z == 1 && y == overheadY) return SOLID;
            return null;
        }
        @Override public List getEntitiesWithinAABBExcludingEntity(Entity entity, AxisAlignedBB box) {
            return Collections.emptyList();
        }
    }

    private static final class DitchWorld extends StepWorld {
        DitchWorld() { super(100, false); }
        @Override public Block getBlock(int x, int y, int z) {
            return y == -1 || y == 0 && (x < 1 || x >= 4) ? SOLID : null;
        }
    }
}
