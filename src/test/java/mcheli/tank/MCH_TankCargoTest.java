package mcheli.tank;

import mcheli.aircraft.MCH_EntitySeat;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.wrapper.W_Reflection;
import net.minecraft.entity.DataWatcher;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.junit.Test;

import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class MCH_TankCargoTest {
    @Test public void rackAndParachuteSkipTankMovementAndRestartWheelProbesAtRelease() throws Exception {
        for (boolean client : new boolean[]{false, true}) {
            for (boolean wheeled : new boolean[]{false, true}) {
                checkTransportAndRelease(tank(client, wheeled));
            }
        }
    }

    private static void checkTransportAndRelease(TestTank tank) {
        RecordingWheels wheels = (RecordingWheels) tank.WheelMng;
        tank.ridingEntity = new MCH_EntitySeat(tank.worldObj);
        tank.onGround = true;
        tank.setPosition(512.0D, 90.0D, 512.0D);
        tank.onUpdateAircraft();

        assertFalse(tank.onGround);
        assertEquals(512.0D, tank.posX, 0.0D);
        assertEquals(0, tank.hullMoves);
        assertEquals(0, wheels.sweeps);

        MCH_EntityParachute parachute = new MCH_EntityParachute(tank.worldObj);
        parachute.setType(3);
        tank.ridingEntity = parachute;
        tank.setPosition(528.0D, 80.0D, 512.0D);
        tank.onUpdateAircraft();

        assertEquals(528.0D, tank.posX, 0.0D);
        assertEquals(0, tank.hullMoves);
        assertEquals(0, wheels.sweeps);

        tank.ridingEntity = null;
        tank.onUpdateAircraft();

        assertEquals(tank.worldObj.isRemote ? 0 : 1, tank.hullMoves);
        assertEquals(1, wheels.sweeps);
        assertEquals(529.0D, wheels.probeStartX, 0.0D);
    }

    private static TestTank tank(boolean client, boolean wheeled) throws Exception {
        // Avoid starting the mod singleton while exercising the tank's real tick dispatch.
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        TestTank tank = (TestTank) ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(TestTank.class);
        tank.worldObj = new MCH_WheeledStepTest.StepWorld(100, false);
        World.class.getField("isRemote").setBoolean(tank.worldObj, client);
        tank.info = new MCH_TankInfo("cargo_test");
        tank.info.loadItemData("WheeledHandling", Boolean.toString(wheeled));
        tank.info.canMoveOnGround = true;
        tank.isRequestedSyncStatus = true;
        tank.watcher = new DataWatcher(tank);
        tank.watcher.addObject(17, 0.0F);
        tank.watcher.addObject(18, 0.0F);
        Field info = MCH_EntityTank.class.getDeclaredField("tankInfo");
        info.setAccessible(true);
        info.set(tank, tank.info);
        Field wheels = MCH_EntityTank.class.getDeclaredField("WheelMng");
        wheels.setAccessible(true);
        wheels.set(tank, new RecordingWheels(tank));
        W_Reflection.setBoundingBox(tank, AxisAlignedBB.getBoundingBox(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D));
        return tank;
    }

    private static final class RecordingWheels extends MCH_WheelManager {
        int sweeps;
        double probeStartX;

        RecordingWheels(TestTank tank) {
            super(tank);
            MCH_EntityWheel wheel = new MCH_EntityWheel(tank.worldObj);
            wheel.setWheelPos(Vec3.createVectorHelper(1.0D, 0.0D, 0.0D), this.weightedCenter);
            this.wheels = new MCH_EntityWheel[]{wheel};
        }

        @Override public void move(double x, double y, double z) {
            ++this.sweeps;
            this.probeStartX = this.wheels[0].posX;
        }
    }

    private static final class TestTank extends MCH_EntityTank {
        MCH_TankInfo info;
        DataWatcher watcher;
        int hullMoves;

        TestTank(World world) { super(world); }
        @Override public MCH_TankInfo getAcInfo() { return this.info; }
        @Override public DataWatcher getDataWatcher() { return this.watcher; }
        @Override public boolean isDestroyed() { return false; }
        @Override public void updateWeapons() { }
        @Override public void onUpdate_Seats() { }
        @Override protected void onUpdate_Control(float partialTicks) { }
        @Override public void updateCameraViewers() { }
        @Override public void moveEntity(double x, double y, double z) { ++this.hullMoves; }
        @Override protected void onUpdate_updateBlock() { }
        @Override public void updateCollisionBox() { }
        @Override public void onUpdate_ParticleLandingGear() { }
        @Override protected void onUpdate_Particle2() { }
        @Override protected void onUpdate_ParticleSandCloud(boolean seaOnly) { }
        @Override public void updateSound() { }
        @Override public void updateCamera(double x, double y, double z) { }
    }
}
