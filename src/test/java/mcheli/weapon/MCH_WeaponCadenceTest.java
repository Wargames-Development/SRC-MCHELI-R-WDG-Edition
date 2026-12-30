package mcheli.weapon;

import java.util.ArrayDeque;
import java.util.Queue;
import mcheli.plane.MCP_EntityPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.vehicle.MCH_EntityVehicle;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_WeaponCadenceTest {
    @Test public void batchedIntentsDrainOncePerTickAtCurrentPositionAndStop() throws Exception {
        MCH_WeaponSet gun = gun(1);
        MCH_WeaponParam request = new MCH_WeaponParam();
        request.user = allocate(EntityPlayerMP.class);
        MCP_EntityPlane plane = allocate(MCP_EntityPlane.class);
        gun.countWait = 1;
        for (int i = 0; i < 10; ++i) gun.queueServerUse(request);
        for (int tick = 1; tick <= 2; ++tick) {
            assertFalse(gun.canUse());
            gun.update(plane, false, false);
            assertTrue(gun.canUse());
            plane.posX = 5.0D * tick;
            MCH_WeaponParam next = gun.consumePendingServerUse(plane);
            assertSame(request.user, next.user);
            assertEquals(plane.posX, next.posX, 0.0D);
            gun.countWait = 1;
        }
        assertNull(gun.consumePendingServerUse(plane));
    }

    @Test public void noRepeatAcrossOperatorsOptionsReloadsSwitchesOrSlowWeapons() throws Exception {
        MCH_WeaponParam request = new MCH_WeaponParam();
        request.user = allocate(EntityPlayerMP.class);
        MCH_WeaponParam other = new MCH_WeaponParam();
        other.user = allocate(EntityPlayerMP.class);
        MCH_WeaponSet gun = gun(1);
        gun.countWait = 1;
        gun.queueServerUse(request);
        gun.queueServerUse(other);
        other.user = request.user;
        other.option1 = 1;
        gun.queueServerUse(other);
        assertSame(request.user, gun.consumePendingServerUse(request.user).user);
        assertFalse(gun.hasPendingServerUse());
        gun.queueServerUse(request);
        gun.queueServerUse(request);
        gun.onSwitchWeapon();
        assertFalse(gun.hasPendingServerUse());
        gun.countWait = 1;
        gun.queueServerUse(request);
        gun.countReloadWait = 2;
        gun.update(null, false, false);
        assertFalse(gun.hasPendingServerUse());
        MCH_WeaponSet slow = gun(5);
        slow.countWait = 1;
        slow.queueServerUse(request);
        slow.queueServerUse(request);
        assertNotNull(slow.consumePendingServerUse(request.user));
        assertFalse(slow.hasPendingServerUse());
    }

    @Test public void operatorHearsRapidFireLocallyWithSoundDelayRespected() throws Exception {
        MCH_WeaponBase weapon = gun(1).getCurrentWeapon();
        SoundWorld world = allocate(SoundWorld.class);
        World.class.getField("isRemote").setBoolean(world, true);
        MCH_WeaponParam shot = new MCH_WeaponParam();
        shot.entity = allocate(MCP_EntityPlane.class);
        shot.entity.worldObj = world;
        shot.user = allocate(EntityPlayerMP.class);
        weapon.getInfo().delay = 1;
        weapon.playMachineGunSound(shot);
        assertEquals(1, world.sounds);
        weapon.canPlaySound = false;
        weapon.playMachineGunSound(shot);
        weapon.canPlaySound = true;
        weapon.getInfo().delay = 10;
        weapon.playMachineGunSound(shot);
        assertEquals(1, world.sounds);
    }

    @Test public void shipBurstStartsOnceSustainsAndStopsAtTheMovingMuzzle() throws Exception {
        checkBurstPlayback(allocate(MCH_EntityShip.class), 4);
    }

    @Test public void landCiwsBurstsUseTheSameSoundCadenceForBothCalibers() throws Exception {
        checkBurstPlayback(allocate(MCH_EntityVehicle.class), 4);
        checkBurstPlayback(allocate(MCH_EntityVehicle.class), 8);
    }

    private static void checkBurstPlayback(Entity mount, int roundsPerShot) throws Exception {
        World world = allocateWorld();
        mount.worldObj = world;
        EntityPlayerMP gunner = allocate(EntityPlayerMP.class);
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_ciws");
        info.type = "machinegun2";
        info.roundsPerShot = roundsPerShot;
        if (mount instanceof MCH_EntityShip) info.shipBarrelLength = 2;
        info.soundDelay = 4;
        info.loadItemData("Sound", "test_snd");
        info.loadItemData("BurstSound", "true");
        Queue<String> events = new ArrayDeque<>();
        MCH_WeaponBase weapon = new MCH_WeaponMachineGun2(world, Vec3.createVectorHelper(0, 0, 0),
                0, 0, info.name, info) {
            @Override public Vec3 getShotPos(Entity source) { return Vec3.createVectorHelper(3, 0, 0); }
            @Override public boolean shot(MCH_WeaponParam shot) {
                playMachineGunSound(shot);
                return true;
            }
            @Override void playGunSample(Entity source, Entity user, String name, double x, double y, double z) {
                assertSame(gunner, user);
                assertEquals(mount.posX + 3, x, 0);
                events.add(name);
            }
        };
        MCH_WeaponSet set = new MCH_WeaponSet(weapon);
        for (int tick = 0; tick < 30; tick++) {
            mount.posX = tick;
            boolean firing = tick < 12 || tick == 18;
            if (firing) {
                MCH_WeaponParam shot = new MCH_WeaponParam();
                shot.entity = mount;
                shot.user = gunner;
                shot.posX = mount.posX;
                shot.isInfinity = true;
                assertTrue(set.use(shot));
                assertEquals(roundsPerShot, shot.roundsFired);
            }
            set.update(mount, false, firing);
            if (tick == 11) assertEquals(3, events.size());
            if (tick == 12) assertEquals(4, events.size());
        }
        assertArrayEquals(new String[]{"test_snd_start", "test_snd", "test_snd", "test_snd_stop",
            "test_snd_start", "test_snd_stop"}, events.toArray());
    }

    private static class SoundWorld extends WorldClient {
        int sounds;
        SoundWorld() { super(null, null, 0, null, null); }
        @Override public void playSound(double x, double y, double z, String name, float volume, float pitch, boolean delay) {
            assertFalse(delay);
            assertTrue(name.startsWith("mcheli:"));
            ++sounds;
        }
    }

    @Test public void sharedBarrelCoolsOnceAndKeepsSeparateAmmo() throws Exception {
        MCH_WeaponSet ap = gun(2);
        MCH_WeaponSet he = gun(2);
        ap.getInfo().maxHeatCount = he.getInfo().maxHeatCount = 400;
        he.shareHeatWith(ap);
        ap.applyServerUseState(10, 0, 80, 0, 0, 0, 19);
        assertEquals(80, he.getCurrentHeat());
        he.update(null, true, false);
        ap.update(null, true, false);
        assertEquals(78, he.getCurrentHeat());
        assertEquals(20, he.getCooldownSpeed());
        he.applyServerUseState(5, 0, 120, 0, 0, 0, 1);
        assertEquals(120, ap.getCurrentHeat());
        assertEquals(10, ap.getAmmoNum());
        assertEquals(5, he.getAmmoNum());
    }

    @Test public void heatBarTracksServerAfterLongBurstsAndPartialCooldown() throws Exception {
        MCH_WeaponSet client = gun(2);
        MCH_WeaponSet server = gun(2);
        server.getCurrentWeapon().getInfo().maxHeatCount = 100;
        client.getCurrentWeapon().getInfo().maxHeatCount = 100;
        client.cooldownSpeed = 201;
        server.currentHeat = 130;
        client.applyServerUseState(50, 100, 130, 0, 0, 0);
        for (int tick = 0; tick < 100; tick++) {
            if (tick == 53) {
                client.cooldownSpeed = 1;
                client.applyServerUseState(50, 100, server.currentHeat, 0, 0, 0, server.cooldownSpeed);
            }
            server.update(null, true, false);
            client.update(null, true, false);
            assertEquals(server.currentHeat, client.currentHeat);
        }
        assertEquals(0, client.currentHeat);
    }

    @Test public void delayedShotAcknowledgementDoesNotRestartAnElapsedCooldown() throws Exception {
        MCH_WeaponSet gun = gun(3);
        gun.countWait = 3;
        for (int tick = 0; tick < 3; ++tick) gun.update(null, true, false);
        assertTrue(gun.canUse());
        gun.applyServerUseState(99, 100, 0, 0, 2, 0);
        assertTrue("The reply describes the earlier shot, not a new cooldown", gun.canUse());
        assertEquals(99, gun.getAmmoNum());
    }

    @Test public void ciwsPlayerCadenceSurvivesTwoTickRoundTripAcknowledgements() throws Exception {
        for (int delay : new int[]{1, 2}) {
            MCH_WeaponSet gun = gun(delay + 1); // Existing client-side interval adjustment.
            Queue<Integer> replies = new ArrayDeque<Integer>();
            int shots = 0;
            for (int tick = 0; tick < 120; ++tick) {
                gun.update(null, true, false);
                while (!replies.isEmpty() && replies.peek() <= tick) {
                    replies.remove();
                    gun.applyServerUseState(100, 100, 0, 0, delay, 0);
                }
                if (gun.canUse()) {
                    ++shots;
                    gun.countWait = delay + 1;
                    replies.add(tick + 2);
                }
            }
            assertEquals("Delayed acknowledgements must not lower CIWS request cadence", 120 / (delay + 1), shots);
        }
    }

    @Test public void reloadsSwitchDelaysAndServerCooldownRemainBlocking() throws Exception {
        MCH_WeaponSet gun = gun(2);
        gun.applyServerUseState(50, 100, 5, 0, -10, 0);
        assertEquals(-10, gun.countWait);
        assertFalse(gun.canUse());
        gun.applyServerUseState(50, 100, 5, 0, 2, 20);
        assertEquals(20, gun.countReloadWait);
        assertFalse(gun.canUse());
        gun.countReloadWait = 0;
        gun.countWait = 2;
        assertFalse(gun.canUse());
        gun.update(null, true, false);
        assertFalse(gun.canUse());
        gun.update(null, true, false);
        assertTrue(gun.canUse());
    }

    @Test public void laserDesignationSurvivesHardpointReconciliation() throws Exception {
        World world = allocateWorld();
        World.class.getField("isRemote").setBoolean(world, true);
        MCH_WeaponInfo info = new MCH_WeaponInfo("laser_guided");
        info.type = "tvmissile";
        info.laserGuidance = true;
        MCH_WeaponTvMissile left = laserHardpoint(world, info);
        MCH_WeaponTvMissile right = laserHardpoint(world, info);
        MCH_WeaponSet set = new MCH_WeaponSet(new MCH_WeaponBase[]{left, right});

        MCH_LaserGuidanceSystem designator = left.getGuidanceSystem();
        designator.targeting = true;
        designator.targetConfirmed = true;
        set.applyServerUseState(0, 0, 0, 1, 0, 0);

        assertSame(right, set.getCurrentWeapon());
        assertSame(designator, right.getGuidanceSystem());
        assertTrue(right.getGuidanceSystem().targeting);
        assertTrue(right.getGuidanceSystem().targetConfirmed);
    }

    @Test public void pairedGpsStoresKeepTheirLaserAndUseTheRemainingMount() throws Exception {
        World world = allocateWorld();
        World.class.getField("isRemote").setBoolean(world, true);
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_pair");
        info.type = "asmissile";
        info.isGPSMissile = info.laserGuidance = true;
        info.gpsLaserDelayTicks = 100;
        info.loadItemData("firebyremainingammo", "true");
        info.round = info.maxAmmo = 2;
        MCH_WeaponASMissile left = new MCH_WeaponASMissile(world, Vec3.createVectorHelper(-1, 0, 0), 0, 0, info.name, info);
        MCH_WeaponASMissile right = new MCH_WeaponASMissile(world, Vec3.createVectorHelper(1, 0, 0), 0, 0, info.name, info);
        MCH_WeaponSet pair = new MCH_WeaponSet(new MCH_WeaponBase[]{left, right});
        pair.setAmmoNum(2);
        pair.onSwitchWeapon();
        assertSame(right, pair.getCurrentWeapon());
        right.getGuidanceSystem().targeting = true;
        pair.applyServerUseState(1, 0, 0, 0, 0, 0);
        pair.onSwitchWeapon();
        assertSame(left, pair.getCurrentWeapon());
        assertTrue(left.getGuidanceSystem().targeting);
        pair.setAmmoNum(2);
        assertSame(right, pair.getCurrentWeapon());
    }

    @Test public void unrestrictedTurretTraversesTheShortWayAcrossYawWrap() {
        float yaw = MCH_WeaponSet.slewTurretYaw(179.0F, -175.0F, 0.0F, -360.0F, 360.0F);
        assertEquals(-178.0F, yaw, 0.0F);
        assertEquals(-175.0F, MCH_WeaponSet.slewTurretYaw(yaw, -175.0F, 0.0F, -360.0F, 360.0F), 0.0F);
    }

    @Test public void limitedTurretStopsAtItsMountLimit() {
        assertEquals(110.0F, MCH_WeaponSet.slewTurretYaw(108.0F, 160.0F, 80.0F, -20.0F, 30.0F), 0.0F);
        assertEquals(107.0F, MCH_WeaponSet.slewTurretYaw(110.0F, 30.0F, 80.0F, -20.0F, 30.0F), 0.0F);
    }

    private static MCH_WeaponTvMissile laserHardpoint(World world, MCH_WeaponInfo info) {
        return new MCH_WeaponTvMissile(world, Vec3.createVectorHelper(0, 0, 0), 0, 0, info.name, info) {
            @Override
            public void initGuidanceSystemClient() {
                // The test has no running Minecraft client.
            }
        };
    }

    private static World allocateWorld() throws Exception {
        return allocate(WorldClient.class);
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        java.lang.reflect.Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) singleton.get(null)).allocateInstance(type));
    }

    private static MCH_WeaponSet gun(int interval) throws Exception {
        new mcheli.MCH_Config(".", "unused.cfg");
        World world = allocateWorld();
        MCH_WeaponInfo info = new MCH_WeaponInfo("ciws_cadence");
        info.type = "machinegun2"; info.round = info.maxAmmo = 100;
        MCH_WeaponMachineGun2 gun = new MCH_WeaponMachineGun2(world, Vec3.createVectorHelper(0, 0, 0), 0, 0, info.name, info);
        gun.interval = interval;
        return new MCH_WeaponSet(gun);
    }
}
