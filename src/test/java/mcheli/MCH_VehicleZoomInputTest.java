package mcheli;

import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_VehicleZoomInputTest {
    @Test public void onlyOldStockRangeFinderDistancesMigrate() {
        assertTrue(MCH_Config.legacyRangeFinderDefault("2.0.0_X438", 400));
        assertTrue(MCH_Config.legacyRangeFinderDefault("2.0.0_X439", 400));
        assertFalse(MCH_Config.legacyRangeFinderDefault("2.0.0_X439", 600));
        assertFalse(MCH_Config.legacyRangeFinderDefault("2.0.0_X440", 400));
        assertFalse(MCH_Config.legacyRangeFinderDefault("unknown", 400));
    }

    @Test public void rangeFinderWheelZoomIsReversibleAndBounded() {
        float zoom = MCH_ItemRangeFinder.scrollMagnification(2, 4);
        assertTrue(zoom > 2);
        assertEquals(2, MCH_ItemRangeFinder.scrollMagnification(zoom, -4), 0.00001F);
        assertEquals(1.2F, MCH_ItemRangeFinder.scrollMagnification(2, -120), 0);
        assertEquals(10, MCH_ItemRangeFinder.scrollMagnification(2, 120), 0);
    }

    @Test
    public void onlyStandaloneHeavyGunsLimitZoomToTwo() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        for (String name : new String[]{"m2browning", "kord"}) {
            assertEquals(2.0F, zoom.adjust(120, name), 0);
            assertEquals(1.0F, zoom.adjust(-120, name), 0);
        }
        assertEquals(12.0F, zoom.adjust(120, "bradley"), 0);
    }

    @Test
    public void tapForChaseSightDoesNotChangeZoom() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        assertFalse(zoom.update(true));
        assertFalse(zoom.update(true));
        assertTrue(zoom.update(false));
        assertFalse(zoom.update(false));
        assertEquals(1.0F, zoom.adjust(0, "abrams"), 0.0F);
    }

    @Test
    public void firstHoldZoomsImmediatelyAndReleaseKeepsMagnification() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        assertFalse(zoom.consumeWheel(false));
        zoom.update(true);
        assertTrue(zoom.consumeWheel(true));
        assertEquals(1.5F, zoom.adjust(1, "abrams"), 0.0F);
        assertTrue(zoom.consumeWheel(true));
        assertEquals(3.0F, zoom.adjust(3, "abrams"), 0.0F);
        assertFalse(zoom.update(false));
        assertFalse(zoom.consumeWheel(false));
        assertEquals(3.0F, zoom.adjust(0, "abrams"), 0.0F);
        zoom.update(true);
        assertTrue(zoom.consumeWheel(true));
        assertEquals(1.0F, zoom.adjust(-4, "abrams"), 0.0F);
        assertFalse(zoom.update(false));
    }

    @Test
    public void zoomIsBoundedAndOnlyMountChangesResetSelection() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        assertEquals(1.0F, zoom.adjust(-120, "abrams"), 0.0F);
        assertEquals(12.0F, zoom.adjust(120, "abrams"), 0.0F);
        zoom.cancel();
        assertEquals(11.5F, zoom.adjust(-1, "abrams"), 0.0F);
        zoom.reset();
        assertEquals(1.0F, zoom.adjust(0, "abrams"), 0.0F);
    }

    @Test
    public void cancelingTheGestureDiscardsItsPendingTap() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        zoom.update(true);
        zoom.cancel();
        assertFalse(zoom.update(false));
        assertFalse(zoom.consumeWheel(false));
    }

    @Test
    public void wheelRecoversHeldButtonAfterSeatChangeWithoutTriggeringTap() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        zoom.update(true);
        zoom.reset();
        assertTrue(zoom.consumeWheel(true));
        assertFalse(zoom.update(false));
    }

    @Test
    public void missedReleaseDoesNotStealNormalScrolling() {
        MCH_VehicleControls.ZoomInput zoom = new MCH_VehicleControls.ZoomInput();
        zoom.update(true);
        assertFalse(zoom.consumeWheel(false));
        assertFalse(zoom.update(false));
    }
}
