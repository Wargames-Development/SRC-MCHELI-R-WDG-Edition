package mcheli.hud;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class VehicleHudViewportTest {
    @Test
    public void commonWidescreenModesPreserveHudAndRingProportions() {
        for (int height : new int[]{720, 1080, 1440, 2160}) {
            for (int scale = 1; scale <= height / 240; scale++) {
                VehicleHudViewport hud = new VehicleHudViewport(height * 16 / 9, height, scale);
                assertEquals(640, hud.layoutWidth);
                assertEquals(360, hud.layoutHeight);
                assertEquals(height / 360.0, hud.guiUnitsPerUnit * scale, 0.00001);
            }
        }
    }

    @Test
    public void narrowOddAndUltrawideWindowsPreserveThePhysicalCenter() {
        for (int[] size : new int[][]{{800, 600}, {720, 900}, {1365, 767}, {3440, 1440}}) {
            VehicleHudViewport hud = new VehicleHudViewport(size[0], size[1], 2);
            assertTrue(hud.width >= 480 && hud.height >= 360);
            assertEquals(size[0] / 2.0, hud.width * 0.5 * hud.pixelsPerUnit, 0.00001);
            assertEquals(size[1] / 2.0, hud.height * 0.5 * hud.pixelsPerUnit, 0.00001);
        }
    }
}
