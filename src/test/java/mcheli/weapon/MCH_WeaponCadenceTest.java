package mcheli.weapon;

import java.util.ArrayDeque;
import java.util.Queue;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_WeaponCadenceTest {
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
        java.lang.reflect.Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return (World) ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(WorldClient.class);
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
