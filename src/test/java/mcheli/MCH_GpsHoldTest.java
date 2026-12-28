package mcheli;

import org.junit.Test;
import static mcheli.MCH_GpsHold.Action.*;
import static org.junit.Assert.*;

public class MCH_GpsHoldTest {
    private final MCH_GpsHold hold = new MCH_GpsHold();
    private static final int MIDDLE = -98;

    private MCH_GpsHold.Action poll(int clear, int single, int pressed, boolean valid, long ms) {
        return hold.update(clear, single, clear != 0 && clear == pressed, single != 0 && single == pressed,
            valid, ms * 1_000_000L);
    }

    @Test public void clearFiresOnceAtThreeSecondsAndDoesNotTapOnRelease() {
        poll(MIDDLE, 0, 0, true, 0);
        assertEquals(START, poll(MIDDLE, 0, MIDDLE, true, 100));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 3099));
        assertEquals("Clear all GPS in 1s", hold.countdown(3_099_000_000L));
        assertEquals(CLEAR_ALL, poll(MIDDLE, 0, MIDDLE, true, 3100));
        assertNull(hold.countdown(3_100_000_000L));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 12000));
        assertEquals(NONE, poll(MIDDLE, 0, 0, true, 12100));
    }

    @Test public void tapAndInterruptedCountdownAreDistinct() {
        poll(MIDDLE, 0, 0, true, 0);
        poll(MIDDLE, 0, MIDDLE, true, 50);
        assertEquals(TAP, poll(MIDDLE, 0, 0, true, 200));
        poll(MIDDLE, 0, MIDDLE, true, 300);
        assertEquals(NONE, poll(MIDDLE, 0, 0, true, 3200));
    }

    @Test public void aimWinsSharedBindingAndAlsoWorksAlone() {
        for (int clear : new int[] {MIDDLE, 0, 42}) {
            poll(clear, MIDDLE, 0, true, 0);
            assertEquals(START, poll(clear, MIDDLE, MIDDLE, true, 50));
            assertEquals(DELETE_AIMED, poll(clear, MIDDLE, MIDDLE, true, 3050));
        }
    }

    @Test public void contextChangeAndRebindingRequireFreshPress() {
        poll(MIDDLE, 0, 0, true, 0);
        poll(MIDDLE, 0, MIDDLE, true, 50);
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, false, 5000));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 11000));
        poll(MIDDLE, 0, 0, true, 12000);
        poll(MIDDLE, 0, MIDDLE, true, 13000);
        assertEquals(NONE, poll(0, MIDDLE, MIDDLE, true, 18000));
        assertEquals(NONE, poll(0, MIDDLE, MIDDLE, true, 24000));
    }
}
