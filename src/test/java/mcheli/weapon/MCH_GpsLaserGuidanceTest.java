package mcheli.weapon;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.*;

public class MCH_GpsLaserGuidanceTest {
    private static final int PILOT = 412;

    @After public void clearDesignation() {
        MCH_LaserStateStore.clearOwner(PILOT);
    }

    private MCH_WeaponInfo store() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("test_store");
        info.loadItemData("type", "ASMissile");
        info.loadItemData("IsGPSMissile", "true");
        info.loadItemData("LaserGuidance", "true");
        info.loadItemData("GPSLaserDelayTicks", "40");
        info.checkData();
        return info;
    }

    @Test public void handoffUsesEachBombsAgeAndOnlyItsPilotsAircraftSpot() {
        MCH_WeaponInfo info = store();
        MCH_LaserStateStore.upsertServerState(PILOT, MCH_LaserStateStore.SOURCE_HANDHELD, 9, 5, 6, true, 1, 500);
        assertNull(MCH_LaserTargeting.terminalSpot(info, 40, PILOT, 500, null));
        MCH_LaserStateStore.upsertServerState(PILOT, MCH_LaserStateStore.SOURCE_AIRCRAFT, 7, 2, 3, true, 1, 500);
        assertNull(MCH_LaserTargeting.terminalSpot(info, 39, PILOT, 500, null));
        assertNull(MCH_LaserTargeting.terminalSpot(info, 40, PILOT + 1, 500, null));
        assertEquals(7, MCH_LaserTargeting.terminalSpot(info, 40, PILOT, 500, null).x, 0);
        assertNull(MCH_LaserTargeting.terminalSpot(info, 90, PILOT, 550, null));
        MCH_LaserStateStore.upsertServerState(PILOT, MCH_LaserStateStore.SOURCE_AIRCRAFT, 7, 2, 3, false, 2, 551);
        assertNull(MCH_LaserTargeting.terminalSpot(info, 91, PILOT, 551, null));
    }

    @Test public void ordinaryGpsAndTvWeaponsDoNotOptIn() {
        MCH_WeaponInfo info = store();
        info.loadItemData("GPSLaserDelayTicks", "0");
        assertFalse(info.usesGpsLaserGuidance());
        info = store();
        info.loadItemData("LaserGuidance", "false");
        assertFalse(info.usesGpsLaserGuidance());
        info = store();
        info.loadItemData("type", "TVMissile");
        assertFalse(info.usesGpsLaserGuidance());
    }
}
