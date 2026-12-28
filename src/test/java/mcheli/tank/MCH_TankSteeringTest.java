package mcheli.tank;

import com.google.common.io.ByteStreams;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponMachineGun2;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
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

    @Test public void emptySurvivalTankCannotDriveEvenWithLegacyInfiniteFuelEnabled() throws Exception {
        for (boolean wheeled : new boolean[]{false, true}) {
            TestTank tank = tank(false);
            tank.info.loadItemData("WheeledHandling", Boolean.toString(wheeled));
            tank.info.loadItemData("MaxFuel", "100");
            tank.info.enableBack = true;
            tank.setCommonStatus(4, true);
            EntityPlayerMP driver = allocate(EntityPlayerMP.class);
            driver.capabilities = new PlayerCapabilities();
            tank.riddenByEntity = driver;
            MCH_TankPacketPlayerControl reverse = intent(true, false, true, false);

            tank.setCurrentThrottle(0.8D);
            tank.throttleBack = 0.3F;
            tank.receiveGroundControl(driver, reverse);
            tank.onUpdate_Control(1.0F);
            assertFalse(tank.canUseFuel());
            assertEquals(0.0D, tank.getThrottle(), 0.0D);
            assertEquals(0.0D, tank.getCurrentThrottle(), 0.0D);
            assertEquals(0.0F, tank.throttleBack, 0.0F);
            if (wheeled) {
                assertFalse(tank.throttleDown);
            }
            tank.onUpdateAngles(1.0F);
            assertEquals(0.0F, tank.getRotYaw(), 0.0F);

            tank.setFuel(10);
            tank.receiveGroundControl(driver, reverse);
            tank.onUpdate_Control(1.0F);
            assertTrue(tank.canUseFuel());
            assertTrue(tank.throttleDown);
            assertTrue(wheeled ? tank.getCurrentThrottle() > 0.0D : tank.throttleBack > 0.0F);

            tank.setFuel(0);
            driver.capabilities.isCreativeMode = true;
            assertTrue(tank.canUseFuel());
        }
    }

    @Test public void trackedReversePropulsionConsumesFuel() throws Exception {
        TestTank tank = tank(false);
        tank.info.loadItemData("MaxFuel", "100");
        tank.info.loadItemData("FuelConsumption", "2.0");
        tank.setFuel(10);
        tank.throttleBack = 0.8F;
        tank.updateFuel();
        assertEquals(8, tank.getFuel());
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

    @Test public void renderedTurretHoldsWorldAimWhileBothKindsOfHullTurn() throws Exception {
        for (boolean wheeled : new boolean[]{false, true}) {
            TestTank tank = tank(true);
            tank.info.loadItemData("WheeledHandling", Boolean.toString(wheeled));
            EntityPlayerMP driver = allocate(EntityPlayerMP.class);
            tank.riddenByEntity = driver;
            MCH_WeaponSet weapon = installTurret(tank);

            for (float[] headings : new float[][]{{20.0F, 26.0F}, {179.0F, -175.0F}, {-179.0F, 175.0F}}) {
                tank.prevRotationYaw = headings[0];
                tank.setRotYaw(headings[1]);
                driver.rotationYaw = tank.prevLastRiderYaw = tank.lastRiderYaw = 73.0F;
                for (float frame : new float[]{0.0F, 0.25F, 0.5F, 0.75F, 1.0F}) {
                    tank.updateWeaponsRotationForRender(frame);
                    float renderedAim = tank.calcRotYaw(frame) + weapon.getInterpolatedYaw(tank, frame);
                    assertEquals(73.0F, MathHelper.wrapAngleTo180_float(renderedAim), 0.0001F);
                    assertEquals(0.0F, weapon.rotationYaw, 0.0F);
                    assertEquals(headings[0], tank.prevRotationYaw, 0.0F);
                    assertEquals(headings[1], tank.getRotYaw(), 0.0F);
                }
            }

            // Mouse input steers the camera immediately, while render frames preserve the simulated turret pose.
            tank.prevRotationYaw = 20.0F;
            tank.setRotYaw(20.0F);
            for (float aim : new float[]{40.0F, 43.0F, 46.0F}) {
                driver.rotationYaw = aim;
                tank.updateWeaponsRotationForRender(0.5F);
                assertEquals(53.0F, weapon.getInterpolatedYaw(tank, 0.5F), 0.0001F);
            }
            tank.lastRiderYaw = MCH_WeaponSet.slewTurretYaw(73.0F, driver.rotationYaw, tank.getRotYaw(), -360.0F, 360.0F);
            assertEquals(51.5F, weapon.getInterpolatedYaw(tank, 0.5F), 0.0001F);
        }
    }

    private static MCH_WeaponSet installTurret(TestTank tank) {
        String name = "test_turret";
        MCH_AircraftInfo.WeaponSet definition = tank.info.new WeaponSet(name);
        definition.weapons.add(tank.info.new Weapon(0, 0, 0, 0, 0, 0, 0, 0,
                true, 0, 0, -360, 360, -20, 30, true));
        tank.info.weaponSetList.add(definition);
        MCH_WeaponInfo info = new MCH_WeaponInfo(name);
        info.type = "machinegun2";
        MCH_WeaponSet weapon = new MCH_WeaponSet(new MCH_WeaponMachineGun2(tank.worldObj,
                Vec3.createVectorHelper(0, 0, 0), 0, 0, name, info));
        weapon.getFirstWeapon().onTurret = true;
        tank.weapons = new MCH_WeaponSet[]{weapon};
        return weapon;
    }

    @Test public void turretPreservesFineZoomedAimOnBothAxes() throws Exception {
        TestTank tank = tank(false);
        EntityPlayerMP driver = allocate(EntityPlayerMP.class);
        tank.riddenByEntity = driver;
        MCH_WeaponSet weapon = installTurret(tank);
        for (float angle : new float[]{-0.002F, -0.001F, 0, 0.001F, 0.002F}) {
            driver.rotationYaw = angle;
            driver.rotationPitch = angle;
            tank.lastRiderYaw = MCH_WeaponSet.groundTurretTargetYaw(tank, driver);
            weapon.updateGroundTurretAim(tank, tank.info.getWeaponById(0), driver);
            Vec3 direction = weapon.getTurretDirection(tank, weapon.getCurrentWeapon(), 1.0F);
            assertEquals(angle, Math.toDegrees(Math.atan2(-direction.xCoord, direction.zCoord)), 0.000001D);
            assertEquals(angle, Math.toDegrees(Math.asin(-direction.yCoord)), 0.000001D);
        }
    }

    @Test public void barrelElevationSlewsAndStopsAtTheMountLimit() throws Exception {
        TestTank tank = tank(false);
        EntityPlayerMP driver = allocate(EntityPlayerMP.class);
        tank.riddenByEntity = driver;
        MCH_WeaponSet weapon = installTurret(tank);
        MCH_AircraftInfo.Weapon mount = tank.info.getWeaponById(0);

        driver.rotationPitch = 45.0F;
        weapon.updateGroundTurretAim(tank, mount, driver);
        assertEquals(2.01F, weapon.rotationPitch, 0.0001F);
        for (int tick = 0; tick < 20; ++tick) weapon.updateGroundTurretAim(tank, mount, driver);
        assertEquals(30.0F, weapon.rotationPitch, 0.0001F);

        Vec3 direction = weapon.getTurretDirection(tank, weapon.getCurrentWeapon(), 1.0F);
        assertEquals(-0.5D, direction.yCoord, 0.001D);
        assertEquals(45.0F, driver.rotationPitch, 0.0F);
    }

    @Test public void configuredTraverseRateUsesDegreesPerSecondForBothAxes() throws Exception {
        TestTank tank = tank(false);
        tank.info.loadItemData("TurretRotationSpeed", "120");
        EntityPlayerMP driver = allocate(EntityPlayerMP.class);
        tank.riddenByEntity = driver;
        MCH_WeaponSet weapon = installTurret(tank);
        MCH_AircraftInfo.Weapon mount = tank.info.getWeaponById(0);

        driver.rotationPitch = 45.0F;
        tank.lastRiderYaw = MCH_WeaponSet.slewTurretYaw(0.0F, 90.0F, 0.0F, mount.minYaw, mount.maxYaw,
            tank.info.turretRotationSpeed);
        weapon.updateGroundTurretAim(tank, mount, driver);
        assertEquals(6.0F, weapon.rotationYaw, 0.0001F);
        assertEquals(4.02F, weapon.rotationPitch, 0.0001F);

        tank.info.preReload();
        assertEquals(60.0F, tank.info.turretRotationSpeed, 0.0F);
    }

    @Test public void artilleryCrewCanMarkGpsWhileCombatTankAndIfvCrewCannot() throws Exception {
        TestTank tank = tank(true);
        EntityPlayerMP driver = allocate(EntityPlayerMP.class);
        driver.setEntityId(1);
        EntityPlayerMP unmounted = allocate(EntityPlayerMP.class);
        unmounted.setEntityId(2);
        tank.riddenByEntity = driver;
        for (String name : new String[]{"m109", "tos1m", "2c35", "m142"}) {
            tank.info = new MCH_TankInfo(name);
            assertTrue(tank.canCreateGpsWaypoint(driver));
            assertFalse(tank.canCreateGpsWaypoint(unmounted));
        }
        tank.info = new MCH_TankInfo("zbd04a");
        tank.info.nameOnAdvancedAARadar = "IFV";
        assertTrue(tank.canCreateGpsWaypoint(driver));
        assertFalse(tank.canCreateGpsWaypoint(unmounted));

        for (String role : new String[]{"MBT", "IFV"}) {
            tank.info = new MCH_TankInfo("combat_vehicle");
            tank.info.nameOnAdvancedAARadar = role;
            tank.info.isEnableGunnerMode = true;
            tank.setGunnerModeForTest();
            assertTrue(tank.getIsGunnerMode(driver));
            assertFalse(tank.canCreateGpsWaypoint(driver));
        }
    }

    @Test public void pumaGunnerCannotMarkGpsWaypoints() throws Exception {
        TestTank tank = tank(true);
        EntityPlayerMP driver = allocate(EntityPlayerMP.class);
        driver.setEntityId(1);
        tank.riddenByEntity = driver;
        tank.info = new MCH_TankInfo("puma");
        tank.info.nameOnAdvancedAARadar = "PUM";
        tank.info.isEnableGunnerMode = true;
        tank.setGunnerModeForTest();

        assertTrue(tank.getIsGunnerMode(driver));
        assertFalse(tank.canCreateGpsWaypoint(driver));
    }

    @Test public void cockpitOffsetInterpolatesWithTheTurretWhileTheHullTurns() throws Exception {
        TestTank tank = tank(true);
        tank.prevRotationYaw = 0.0F;
        tank.setRotYaw(60.0F);
        tank.prevLastRiderYaw = 0.0F;
        tank.lastRiderYaw = 90.0F;
        Vec3 offset = Vec3.createVectorHelper(0.0D, 2.0D, 2.0D);

        Vec3 cockpit = tank.getGroundCameraOffset(offset, true, 0.5F);
        assertEquals(-Math.sqrt(2.0D), cockpit.xCoord, 0.001D);
        assertEquals(2.0D, cockpit.yCoord, 0.001D);
        assertEquals(Math.sqrt(2.0D), cockpit.zCoord, 0.001D);

        Vec3 hullCamera = tank.getGroundCameraOffset(offset, false, 0.5F);
        assertEquals(-1.0D, hullCamera.xCoord, 0.001D);
        assertEquals(Math.sqrt(3.0D), hullCamera.zCoord, 0.001D);

        tank.prevLastRiderYaw = 179.0F;
        tank.lastRiderYaw = -179.0F;
        Vec3 acrossWrap = tank.getGroundCameraOffset(offset, true, 0.5F);
        assertEquals(0.0D, acrossWrap.xCoord, 0.001D);
        assertEquals(-2.0D, acrossWrap.zCoord, 0.001D);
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
        tank.watcher = new DataWatcher(tank);
        tank.watcher.addObject(19, 0);
        tank.watcher.addObject(23, 0);
        tank.watcher.addObject(25, 0);
        tank.watcher.addObject(29, 0);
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
        DataWatcher watcher;
        boolean brake;
        TestTank(World world) { super(world); }
        @Override public MCH_AircraftInfo getAcInfo() { return this.info; }
        @Override public DataWatcher getDataWatcher() { return this.watcher; }
        @Override public boolean canSupply() { return false; }
        @Override public boolean isWheeledHandling() { return this.info.isWheeledHandling(); }
        @Override public boolean isPilot(Entity player) { return player == this.riddenByEntity; }
        @Override public boolean isCanopyClose() { return true; }
        @Override public void setBrake(boolean brake) { this.brake = brake; }
        @Override public boolean getBrake() { return this.brake; }
        void setGunnerModeForTest() { this.isGunnerMode = true; }
    }
}
