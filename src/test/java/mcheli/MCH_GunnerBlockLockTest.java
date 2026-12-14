package mcheli;

import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class MCH_GunnerBlockLockTest {
    @Test
    public void helicopterWaitsForContinuousIdleAndReacquiresOnce() {
        MCH_GunnerBlockLock lock = new MCH_GunnerBlockLock();
        Vec3 direction = Vec3.createVectorHelper(0, -1, 0);
        Vec3 eye = Vec3.createVectorHelper(35, 100, 0);
        org.junit.Assert.assertFalse(lock.manualHelicopterLook(false, 0));
        assertSame(eye, lock.aimToTrace(eye, direction, false).eye);
        org.junit.Assert.assertTrue(lock.manualHelicopterLook(true, 0));
        org.junit.Assert.assertTrue(lock.manualHelicopterLook(false, 50_000_000L));
        org.junit.Assert.assertTrue(lock.manualHelicopterLook(true, 90_000_000L));
        org.junit.Assert.assertTrue(lock.manualHelicopterLook(false, 209_000_000L));
        org.junit.Assert.assertFalse(lock.manualHelicopterLook(false, 210_000_000L));
        assertSame(eye, lock.aimToTrace(eye, direction, false).eye);
        assertNull(lock.aimToTrace(eye, direction, false));
        lock.manualHelicopterLook(true, 220_000_000L);
        lock.reset();
        org.junit.Assert.assertFalse(lock.manualHelicopterLook(false, 221_000_000L));
    }

    @Test
    public void firstStillFrameUsesTheLastSteeredRayFromBeforeTheAircraftMoved() {
        MCH_GunnerBlockLock lock = new MCH_GunnerBlockLock();
        Vec3 direction = Vec3.createVectorHelper(0, -1, 0);
        Vec3 lastAim = Vec3.createVectorHelper(15, 100, 0);
        Vec3 movedEye = Vec3.createVectorHelper(35, 100, 0);

        assertNull(lock.aimToTrace(Vec3.createVectorHelper(10, 100, 0), direction, true));
        assertNull(lock.aimToTrace(lastAim, direction, true));
        MCH_GunnerBlockLock.AimRay acquired = lock.aimToTrace(movedEye, Vec3.createVectorHelper(0, 0, 1), false);

        assertSame(lastAim, acquired.eye);
        assertSame(direction, acquired.direction);
        assertNull(lock.aimToTrace(movedEye, direction, false));
    }

    @Test
    public void aimingTracksTheSamePointFromEitherSide() {
        assertEquals(-45.0F, MCH_GunnerBlockLock.yawTo(10, 10, 0), 0.001F);
        assertEquals(45.0F, MCH_GunnerBlockLock.yawTo(-10, 10, 0), 0.001F);
        assertEquals(45.0F, MCH_GunnerBlockLock.pitchTo(0, -10, 10), 0.001F);
        assertEquals(90.0F, MCH_GunnerBlockLock.pitchTo(0, -10, 0), 0.001F);
    }

    @Test
    public void yawUsesTheNearestAngleAndPreservesHeadingDirectlyOverhead() {
        assertEquals(181.0F, MCH_GunnerBlockLock.yawTo(0.0174524, -0.9998477, 179), 0.001F);
        assertEquals(61.0F, MCH_GunnerBlockLock.yawTo(0, 0, 61), 0.001F);
    }

    @Test
    public void vehicleFollowUsesTheShortArcAndTheSameResponseAcrossFrameRates() {
        float slowFrame = MCH_GunnerBlockLock.smoothAngle(179.0F, -179.0F, 0.04D);
        float fastFrame = MCH_GunnerBlockLock.smoothAngle(179.0F, -179.0F, 0.02D);
        fastFrame = MCH_GunnerBlockLock.smoothAngle(fastFrame, -179.0F, 0.02D);

        assertEquals(slowFrame, fastFrame, 0.001F);
        org.junit.Assert.assertTrue(slowFrame > 179.0F && slowFrame < 181.0F);
    }

    @Test
    public void terrainAimKeepsItsHeadingThroughSmallDriftsAcrossThePointBelow() {
        assertEquals(35.0F, MCH_GunnerBlockLock.stabilizedYaw(1, -50, 0, 35, 0.02D, false), 0.001F);
        assertEquals(35.0F, MCH_GunnerBlockLock.stabilizedYaw(-1, -50, 0, 35, 0.02D, false), 0.001F);
        assertEquals(42.2F, MCH_GunnerBlockLock.stabilizedYaw(-3, -50, 0, 35, 0.02D, false), 0.001F);
    }

    @Test
    public void sightPitchRespectsGunElevationAndSeatLimitsAsHullPitchChanges() {
        assertEquals(45.0F, MCH_GunnerBlockLock.limitPitch(45, 0, -10, 70, -10, 70), 0.001F);
        assertEquals(70.0F, MCH_GunnerBlockLock.limitPitch(85, 5, -10, 70, -10, 70), 0.001F);
        assertEquals(60.0F, MCH_GunnerBlockLock.limitPitch(85, -10, -10, 70, -10, 70), 0.001F);
    }
}
