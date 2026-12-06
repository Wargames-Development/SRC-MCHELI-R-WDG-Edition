package mcheli.tank;

import com.google.common.io.ByteStreams;
import mcheli.aircraft.MCH_AircraftInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.world.World;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class MCH_TankSteeringTest {
    @Test public void trackedIntentSteersAtRestMovingAndInReverseOnServerTicks() throws Exception {
        for (boolean left : new boolean[]{true, false}) {
            for (double movement : new double[]{0.0D, 0.5D, -0.5D}) {
                TestTank tank = tank(false);
                MCH_TankPacketPlayerControl intent = intent(left, !left, movement < 0, false);
                for (int tick = 0; tick < 20; ++tick) {
                    tank.ticksExisted = tick;
                    if (tick % 5 == 0) tank.receiveGroundControl(tank.riddenByEntity, intent);
                    assertTrue(apply(tank));
                    tank.prevPosX = tank.posX - movement;
                    tank.onUpdateAngles(1.0F);
                }
                float expected = left ? -12.0F : 12.0F;
                if (movement < 0) expected = -expected;
                assertEquals(expected, tank.getRotYaw(), 0.001F);
            }
        }
    }

    @Test public void inputReleaseExpiryAndDriverChangesClearSteering() throws Exception {
        TestTank tank = tank(false);
        tank.receiveGroundControl(tank.riddenByEntity, intent(true, false, false, false));
        assertTrue(apply(tank));
        assertTrue(tank.moveLeft);
        tank.receiveGroundControl(tank.riddenByEntity, intent(false, false, false, false));
        assertTrue(apply(tank));
        assertFalse(tank.moveLeft || tank.moveRight);
        tank.receiveGroundControl(tank.riddenByEntity, intent(false, true, false, false));
        assertTrue(apply(tank));
        tank.ticksExisted += 21;
        assertFalse(apply(tank));
        assertFalse(tank.moveLeft || tank.moveRight);
        tank.receiveGroundControl(tank.riddenByEntity, intent(true, false, false, false));
        tank.riddenByEntity = allocate(EntityItem.class);
        assertFalse(apply(tank));
        assertFalse(tank.moveLeft || tank.moveRight);
    }

    @Test public void stoppedBrakeAndRotationPermissionStillPreventPivot() throws Exception {
        TestTank tank = tank(false);
        tank.receiveGroundControl(tank.riddenByEntity, intent(true, false, false, true));
        apply(tank);
        tank.onUpdateAngles(1.0F);
        assertEquals(0.0F, tank.getRotYaw(), 0.0F);
        tank.info.canRotOnGround = false;
        tank.receiveGroundControl(tank.riddenByEntity, intent(true, false, false, false));
        apply(tank);
        tank.onUpdateAngles(1.0F);
        assertEquals(0.0F, tank.getRotYaw(), 0.0F);
    }

    @Test public void renderFramesDoNotIntegrateTrackedOrWheeledHeading() throws Exception {
        for (boolean wheeled : new boolean[]{false, true}) {
            TestTank tank = tank(true);
            tank.info.loadItemData("WheeledHandling", Boolean.toString(wheeled));
            tank.moveLeft = true;
            tank.setRotYaw(45.0F);
            for (int frame = 0; frame < 240; ++frame) tank.onUpdateAngles(1.0F / 12.0F);
            assertEquals(45.0F, tank.getRotYaw(), 0.0F);
        }
    }

    private static boolean apply(TestTank tank) throws Exception {
        Method method = MCH_EntityTank.class.getDeclaredMethod("applyGroundControl");
        method.setAccessible(true);
        return (Boolean)method.invoke(tank);
    }

    private static MCH_TankPacketPlayerControl intent(boolean left, boolean right, boolean reverse, boolean brake) {
        MCH_TankPacketPlayerControl source = new MCH_TankPacketPlayerControl();
        source.moveLeft = left;
        source.moveRight = right;
        source.throttleDown = reverse;
        source.useBrake = brake;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        source.writeData(new DataOutputStream(bytes));
        MCH_TankPacketPlayerControl decoded = new MCH_TankPacketPlayerControl();
        decoded.readData(ByteStreams.newDataInput(bytes.toByteArray()));
        return decoded;
    }

    private static TestTank tank(boolean client) throws Exception {
        TestTank tank = allocate(TestTank.class);
        tank.worldObj = new MCH_WheeledStepTest.StepWorld(100, false);
        World.class.getField("isRemote").setBoolean(tank.worldObj, client);
        tank.posY = 1.0D;
        tank.info = new MCH_TankInfo("tracked_steering");
        tank.info.loadItemData("WeightType", "tank");
        tank.info.pivotTurnThrottle = 0.0F;
        tank.info.mobilityYawOnGround = 1.0F;
        Field wheels = MCH_EntityTank.class.getDeclaredField("WheelMng");
        wheels.setAccessible(true);
        wheels.set(tank, new MCH_WheelManager(tank));
        Field pending = MCH_EntityTank.class.getDeclaredField("pendingGroundInput");
        pending.setAccessible(true);
        pending.set(tank, new AtomicReference<Object>());
        tank.riddenByEntity = allocate(EntityItem.class);
        return tank;
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(((sun.misc.Unsafe)singleton.get(null)).allocateInstance(type));
    }

    private static final class TestTank extends MCH_EntityTank {
        MCH_TankInfo info;
        boolean brake;
        TestTank(World world) { super(world); }
        @Override public MCH_AircraftInfo getAcInfo() { return this.info; }
        @Override public boolean isWheeledHandling() { return this.info.isWheeledHandling(); }
        @Override public boolean isPilot(Entity player) { return player == this.riddenByEntity; }
        @Override public boolean isCanopyClose() { return true; }
        @Override public void setBrake(boolean brake) { this.brake = brake; }
        @Override public boolean getBrake() { return this.brake; }
    }
}
