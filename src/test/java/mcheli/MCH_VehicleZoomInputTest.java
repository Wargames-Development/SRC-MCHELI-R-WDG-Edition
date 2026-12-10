package mcheli;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_VehicleZoomInputTest {
    @Test
    public void buttonTogglesOnlyOnRelease() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        assertFalse(zoom.update(true));
        assertFalse(zoom.update(true));
        assertTrue(zoom.update(false));
        assertFalse(zoom.update(false));
    }

    @Test
    public void anyScrollDuringTheHoldSuppressesTheReleaseToggle() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        assertFalse(zoom.consumeWheel());
        zoom.update(true);
        assertTrue(zoom.consumeWheel());
        assertTrue(zoom.consumeWheel());
        assertFalse(zoom.update(false));
        assertFalse(zoom.consumeWheel());

        zoom.update(true);
        assertTrue(zoom.update(false));
    }

    @Test
    public void cancelingTheGestureDiscardsItsPendingToggle() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        zoom.update(true);
        zoom.cancel();
        assertFalse(zoom.update(false));
        assertFalse(zoom.consumeWheel());
    }
}
