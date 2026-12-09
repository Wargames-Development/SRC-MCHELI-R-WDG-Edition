package mcheli;

import org.junit.Test;
import org.lwjgl.input.Keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_VehicleZoomInputTest {
    @Test
    public void legacyRightClickPresetCannotShadowTheToggle() {
        assertEquals(Keyboard.KEY_Z, MCH_VehicleControls.resolveZoomPresetBinding(-99, -99));
        assertEquals(Keyboard.KEY_X, MCH_VehicleControls.resolveZoomPresetBinding(Keyboard.KEY_X, -99));
        assertEquals(-99, MCH_VehicleControls.resolveZoomPresetBinding(-99, Keyboard.KEY_X));
        assertEquals(0, MCH_VehicleControls.resolveZoomPresetBinding(0, -99));
    }

    @Test
    public void tapsCycleOnceAcrossKeyboardEventsAndPolling() {
        MCH_VehicleControls.ZoomPresetInput zoom = new MCH_VehicleControls.ZoomPresetInput();
        for (int expected : new int[] {1, 2, 0}) {
            zoom.update(true, true);
            zoom.update(true, true);
            zoom.update(false, true);
            zoom.update(false, true);
            assertEquals(expected, zoom.stage);
        }
    }

    @Test
    public void aWheelAdjustmentKeepsTheCurrentPresetEvenIfItArrivesBeforeTheKeyEvent() {
        MCH_VehicleControls.ZoomPresetInput zoom = new MCH_VehicleControls.ZoomPresetInput();
        assertFalse(zoom.consumeWheel(false));
        assertTrue(zoom.consumeWheel(true));
        zoom.update(true, true);
        zoom.update(false, true);
        assertEquals(0, zoom.stage);

        zoom.update(true, true);
        zoom.update(false, true);
        assertEquals(1, zoom.stage);
    }

    @Test
    public void focusLossAndSeatChangeClearPendingTaps() {
        MCH_VehicleControls.ZoomPresetInput zoom = new MCH_VehicleControls.ZoomPresetInput();
        zoom.update(true, true);
        zoom.update(false, false);
        zoom.update(false, true);
        assertEquals(0, zoom.stage);

        zoom.update(true, true);
        zoom.reset();
        zoom.update(false, true);
        assertEquals(0, zoom.stage);
    }
}
