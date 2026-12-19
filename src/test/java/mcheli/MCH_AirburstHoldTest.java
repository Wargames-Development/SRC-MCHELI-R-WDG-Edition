package mcheli;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static mcheli.MCH_AirburstHold.Action.*;

public class MCH_AirburstHoldTest {
    @Test public void tapSetsHoldResetsOnceAndWeaponChangesCancel() {
        MCH_AirburstHold hold = new MCH_AirburstHold();
        Object weapon = new Object();
        assertEquals(NONE, hold.update(weapon, true, true, 0));
        assertEquals(SET, hold.update(weapon, false, false, 999_999_999L));
        hold.update(weapon, true, true, 0);
        assertEquals(RESET, hold.update(weapon, false, true, 1_000_000_000L));
        assertEquals(NONE, hold.update(weapon, false, true, 3_000_000_000L));
        assertEquals(NONE, hold.update(weapon, false, false, 4_000_000_000L));
        hold.update(weapon, true, true, 0);
        assertEquals(NONE, hold.update(new Object(), false, true, 1_000_000_000L));
        assertEquals(NONE, hold.update(weapon, false, false, 2_000_000_000L));
    }
}
