package mcheli.render;

import java.nio.FloatBuffer;
import net.minecraft.util.Vec3;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MCH_GpsMarkerProjectionTest {
    @Test public void vehicleMouseGainAccountsForNarrowedFovWithoutCountingOpticalZoomTwice() {
        FloatBuffer projection = FloatBuffer.allocate(16);
        projection.put(11, -1.0F);
        for (float zoom : new float[]{1.5F, 2, 6, 12}) {
            for (float fov : new float[]{70, 45, 35, 7}) {
                double focalLength = 1.0D / Math.tan(Math.toRadians(fov / 2.0D));
                projection.put(5, (float) (zoom * focalLength));
                double expected = focalLength * Math.tan(Math.toRadians(35));
                assertEquals(expected, MCH_RenderGPSPosition.fovMagnification(projection, 70, zoom), 0.00001D);
            }
        }
        projection.put(11, 0);
        assertEquals(1, MCH_RenderGPSPosition.fovMagnification(projection, 70, 12), 0);
    }

    @Test public void barrelDirectionIgnoresCameraTranslationAndPreservesTurnSide() {
        FloatBuffer model = FloatBuffer.allocate(16);
        model.put(0, 1.0F);
        model.put(5, 1.0F);
        model.put(10, 1.0F);
        model.put(15, 1.0F);
        FloatBuffer projection = FloatBuffer.allocate(16);
        projection.put(0, 2.0F);
        projection.put(5, 3.0F);
        projection.put(11, -1.0F);
        Vec3 barrel = Vec3.createVectorHelper(0.25D, 0.1D, -1.0D);
        Vec3 firstPerson = MCH_MarkerProjection.screenDirection(model, projection, barrel);

        model.put(12, 6.0F);
        model.put(13, 2.0F);
        model.put(14, -15.0F);
        Vec3 chase = MCH_MarkerProjection.screenDirection(model, projection, barrel);
        assertEquals(0.5D, chase.xCoord, 1.0E-9D);
        assertEquals(firstPerson.xCoord, chase.xCoord, 0.0D);
        assertEquals(firstPerson.yCoord, chase.yCoord, 0.0D);
        assertTrue(MCH_MarkerProjection.screenDirection(model, projection, Vec3.createVectorHelper(0.25D, 0, 1)).xCoord > 1.0D);
    }

    @Test public void hudOffsetUsesCameraRollAndZoomWithoutClippingDistantTargets() {
        FloatBuffer model = FloatBuffer.allocate(16);
        model.put(1, 1.0F); // Roll sends world-right to view-up.
        model.put(4, -1.0F);
        model.put(10, 1.0F);
        model.put(15, 1.0F);
        FloatBuffer projection = FloatBuffer.allocate(16);
        projection.put(0, 2.0F);
        projection.put(5, 3.0F);
        projection.put(11, -1.0F);

        Vec3 offset = MCH_MarkerProjection.screenOffset(model, projection, 600, -300, -6000);
        assertNotNull(offset);
        assertEquals(0.1D, offset.xCoord, 1.0E-9D);
        assertEquals(-0.3D, offset.yCoord, 1.0E-9D);
        assertNull(MCH_MarkerProjection.screenOffset(model, projection, 0, 0, 100));
    }

    @Test public void seekerBoundaryTracksHorizontalAndVerticalCameraScale() {
        FloatBuffer projection = FloatBuffer.allocate(16);
        projection.put(0, 0.5625F);
        projection.put(5, 1.0F);
        projection.put(11, -1.0F);

        Vec3 boundary = MCH_MarkerProjection.coneRadii(projection, 30.0D);
        assertNotNull(boundary);
        assertEquals(Math.tan(Math.toRadians(30.0D)), boundary.yCoord, 1.0E-9D);
        assertEquals(boundary.yCoord * 0.5625D, boundary.xCoord, 1.0E-9D);

        projection.put(0, 1.125F);
        projection.put(5, 2.0F);
        Vec3 zoomed = MCH_MarkerProjection.coneRadii(projection, 30.0D);
        assertEquals(2.0D * boundary.xCoord, zoomed.xCoord, 1.0E-9D);
        assertEquals(2.0D * boundary.yCoord, zoomed.yCoord, 1.0E-9D);
    }

    @Test public void wideSeekerBoundaryCanExtendPastAllFourCorners() {
        FloatBuffer projection = FloatBuffer.allocate(16);
        projection.put(0, 0.5625F);
        projection.put(5, 1.0F);
        projection.put(11, -1.0F);

        Vec3 boundary = MCH_MarkerProjection.coneRadii(projection, 70.0D);
        assertTrue(Math.hypot(1.0D / boundary.xCoord, 1.0D / boundary.yCoord) < 1.0D);
        Vec3 cameraPlane = MCH_MarkerProjection.coneRadii(projection, 90.0D);
        assertTrue(Double.isFinite(cameraPlane.xCoord) && cameraPlane.xCoord > boundary.xCoord);
        assertNull(MCH_MarkerProjection.coneRadii(projection, 0.0D));
        assertNull(MCH_MarkerProjection.coneRadii(projection, Double.NaN));
    }

    @Test public void nearbyMarkerKeepsItsPhysicalPosition() {
        assertEquals(1.0D, MCH_RenderGPSPosition.markerProjectionScale(50, 8), 0.0D);
        assertEquals(1.0D, MCH_RenderGPSPosition.markerProjectionScale(112, 8), 0.0D);
    }

    @Test public void distantMarkerKeepsDirectionAndPixelSizeInsideFarPlane() {
        for (int chunks : new int[]{1, 2, 8, 16, 32, 128}) {
            double safe = Math.max(16, chunks * 16 - 16);
            for (double distance : new double[]{4_096, 50_000, 80_000_000}) {
                double scale = MCH_RenderGPSPosition.markerProjectionScale(distance, chunks);
                assertTrue(scale > 0 && scale <= 1);
                assertTrue(distance * scale <= safe + 8.000001D);
                // Applying the same factor to position and glyph size preserves angular size.
                assertEquals(24.0D, (24 * distance * scale) / (distance * scale), 0.000001D);
                assertEquals(0.6D, (distance * 0.6D * scale) / (distance * scale), 0.000001D);
            }
        }
    }

    @Test public void invalidDistancesRejectAndMissingSettingsUseDefault() {
        assertTrue(Double.isNaN(MCH_RenderGPSPosition.markerProjectionScale(Double.NaN, 8)));
        assertTrue(Double.isNaN(MCH_RenderGPSPosition.markerProjectionScale(Double.POSITIVE_INFINITY, 8)));
        assertTrue(Double.isNaN(MCH_RenderGPSPosition.markerProjectionScale(0, 8)));
        assertEquals(MCH_RenderGPSPosition.markerProjectionScale(5_000, 8),
                MCH_RenderGPSPosition.markerProjectionScale(5_000, 0), 0.0D);
    }
    @org.junit.Test public void cameraEyeOffsetSurvivesLongRangePositionClamping() {
        java.nio.FloatBuffer m=java.nio.FloatBuffer.allocate(16);m.put(0,1);m.put(5,1);m.put(10,1);m.put(15,1);
        for(float eyeHeight:new float[]{0,1.62F,4}) {
            m.put(13,-eyeHeight);double[] eye=new double[3];org.junit.Assert.assertTrue(MCH_MarkerProjection.eye(m,eye));
            for(double scale:new double[]{1,.5,.01}) {
                double x=MCH_MarkerProjection.scaled(30,eye[0],scale),y=MCH_MarkerProjection.scaled(25,eye[1],scale),z=MCH_MarkerProjection.scaled(-750,eye[2],scale);
                org.junit.Assert.assertEquals(30.0/750,x/-z,1e-12);
                org.junit.Assert.assertEquals((25.0-eyeHeight)/750.0,(y-eyeHeight)/-z,1e-12);
                org.junit.Assert.assertEquals(750*scale,MCH_MarkerProjection.depth(m,x,y,z),1e-12);
            }
        }
    }
}
