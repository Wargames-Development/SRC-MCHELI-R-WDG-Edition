package mcheli;

import mcheli.vector.Quaternion;
import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MCH_ThirdPersonCameraTest {
    @Test public void planeChaseRespondsFasterWithoutFrameRateDependence() {
        float step = MCH_3rdCamera.chaseBlend(0.055D, true);
        assertEquals(0.5F, step, 0.0001F);
        assertTrue(step > MCH_3rdCamera.chaseBlend(0.055D, false));
        assertEquals(1 - step, Math.pow(1 - MCH_3rdCamera.chaseBlend(0.011D, true), 5), 0.0001D);
    }

    private static Quaternion pose(float yaw, float pitch, float roll) {
        Quaternion result = new Quaternion();
        MCH_3rdCamera.setOrientation(result, yaw, pitch, roll);
        return result;
    }

    @Test
    public void chaseTakesShortArcAcrossNorthInBothDirections() {
        for (int sign : new int[]{-1, 1}) {
            Quaternion camera = pose(sign * 359, 25, 63);
            MCH_3rdCamera.interpolate(camera, pose(sign, 25, 63), 0.5F);
            assertEquals(1.0F, Math.abs(Quaternion.dot(camera, pose(0, 25, 63))), 0.000001F);
        }
    }

    @Test
    public void framingStaysAboveCockpitThroughFullRoll() {
        for (double distance : new double[]{8, 20, 50}) {
            for (int roll = -180; roll <= 180; roll += 15) {
                Vec3 offset = MCH_3rdCamera.planeFramingOffset(pose(45, 0, roll), distance);
                assertEquals(0.235D, offset.yCoord / distance, 0.00001D);
                assertEquals(0.0D, offset.xCoord, 0.00001D);
                assertEquals(0.0D, offset.zCoord, 0.00001D);
            }
        }
    }

    @Test
    public void levelCameraKeepsHeadingAtVerticalAndTakesShortArcAcrossNorth() {
        assertEquals(30, MCH_3rdCamera.horizonYaw(Vec3.createVectorHelper(0, 1, 0), 30, 0.05), 0.0001);
        assertEquals(361, MCH_3rdCamera.horizonYaw(MCH_3rdCamera.forward(pose(1, 0, 174), false),
                359, 1.0 / 60), 0.0001);
        assertEquals(9, Math.abs(MCH_3rdCamera.horizonYaw(Vec3.createVectorHelper(0, 0, -1),
                0, 1.0 / 60)), 0.0001);
    }

    @Test
    public void framingPassesSmoothlyThroughVertical() {
        Vec3 before = MCH_3rdCamera.planeFramingOffset(pose(0, 89.99F, 0), 20);
        Vec3 after = MCH_3rdCamera.planeFramingOffset(pose(180, 89.99F, 180), 20);
        assertTrue(before.distanceTo(after) < 0.002D);
    }

    @Test
    public void invertedPassShowsUndersideWithoutInvertingCamera() {
        Quaternion inverted = pose(0, 0, 180);
        Vec3 offset = MCH_3rdCamera.planeFramingOffset(inverted, 20);
        assertEquals(4.7D, offset.yCoord, 0.00001D);
        assertEquals(0.0D, MCH_3rdCamera.horizonYaw(MCH_3rdCamera.forward(inverted, false), 0, 0.05), 0.0001);
    }

    @Test
    public void verticalLoopKeepsRollWhenHeadingIsAmbiguous() {
        for (int pitch : new int[]{-90, 90}) {
            Quaternion camera = pose(130, pitch, 42);
            float roll = MCH_3rdCamera.cameraRoll(camera, 55, pitch);
            assertEquals(1.0F, Math.abs(Quaternion.dot(camera, pose(55, pitch, roll))), 0.000001F);
        }
    }

    @Test
    public void chaseLagsAFlipAndSettlesAtTheSameRateAcrossFrameRates() {
        for (int fps : new int[]{30, 60, 144, 240}) {
            Quaternion camera = pose(0, 0, 0);
            Quaternion inverted = pose(0, 0, 170);
            for (int frame = 0; frame < fps; frame++) {
                MCH_3rdCamera.interpolate(camera, inverted, MCH_3rdCamera.chaseBlend(1.0D / fps));
                if (frame == 0) assertTrue(camera.w > 0.98F);
            }
            double remaining = 170.0D * Math.pow(0.5D, 1.0D / 0.16D);
            assertEquals(170.0D - remaining, MCH_3rdCamera.cameraRoll(camera, 0, 0), 0.002D);
        }
    }

    @Test
    public void planePullbackStartsInTheCockpitAndEasesIntoChaseView() {
        assertEquals(0.0F, MCH_3rdCamera.cockpitExitBlend(0L), 0.0F);
        assertEquals(0.5F, MCH_3rdCamera.cockpitExitBlend(190_000_000L), 0.00001F);
        assertEquals(1.0F, MCH_3rdCamera.cockpitExitBlend(380_000_000L), 0.0F);
        assertEquals(1.0F, MCH_3rdCamera.cockpitExitBlend(500_000_000L), 0.0F);

        float firstFrame = MCH_3rdCamera.cockpitExitBlend(16_000_000L);
        assertTrue(firstFrame > 0.0F && firstFrame < 0.01F);
    }
}
