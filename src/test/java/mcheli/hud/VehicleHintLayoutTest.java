package mcheli.hud;

import mcheli.aircraft.MCH_AircraftClientTickHandler;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.weapon.MCH_WeaponInfo;
import org.junit.Test;

import static org.junit.Assert.*;

public class VehicleHintLayoutTest {
    @Test public void radarAndAutomaticSeekersDoNotAdvertiseHeldWeaponLock() {
        MCP_PlaneInfo plane = new MCP_PlaneInfo("f15ex");
        plane.enableRadar = plane.enableBVR = true;
        MCH_WeaponInfo info = new MCH_WeaponInfo("aim120d3");
        info.type = "aamissile";
        info.activeRadar = true;
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, true, false));
        info.activeRadar = false;
        info.semiActiveRadar = true;
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, false, false));
        info.semiActiveRadar = false;
        info.isHeatSeekerMissile = true;
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, false, false));
    }

    @Test public void legacyPassiveSeekersKeepTheHintOnlyWithManualAcquisition() {
        MCP_PlaneInfo plane = new MCP_PlaneInfo("legacy");
        MCH_WeaponInfo info = new MCH_WeaponInfo("legacy_sarh");
        info.type = "aamissile";
        info.passiveRadar = true;
        info.enableDataLink = true;
        assertTrue(MCH_VehicleHud.showWeaponLockHint(info, plane, false, false));
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, false, true));
        plane.enableRadar = true;
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, true, false));
        info.type = "atmissile";
        assertFalse(MCH_VehicleHud.showWeaponLockHint(info, plane, false, false));
        plane.enableRadar = false;
        assertTrue(MCH_VehicleHud.showWeaponLockHint(info, plane, false, false));
    }

    @Test public void modeKeyOnlyAdvertisesDataLinkWhenItCanToggle() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("hud_test");
        info.activeRadar = true;
        assertFalse(MCH_AircraftClientTickHandler.canToggleDataLink(info));
        info.enableDataLink = true;
        assertTrue(MCH_AircraftClientTickHandler.canToggleDataLink(info));
        info.onlyDataLink = true;
        assertFalse(MCH_AircraftClientTickHandler.canToggleDataLink(info));
        info.onlyDataLink = false;
        info.antiRadiationMissile = true;
        assertFalse(MCH_AircraftClientTickHandler.canToggleDataLink(info));
    }

    private static VehicleHintLayout fullMenu() {
        VehicleHintLayout menu = new VehicleHintLayout();
        for (VehicleHintLayout.Section section : menu.sections) {
            section.start("Vehicle controls");
            for (int i = 0; i < 10; i++) section.add("Control " + i, "Key " + i);
        }
        menu.vehicle.add("Camera distance", "Hold Right Click + Wheel");
        menu.crew.add("Team GPS", "L Ctrl + L Shift + Middle Click");
        menu.weapon.add("Change mode", "Number Lock");
        return menu;
    }

    @Test public void allSectionsFitAroundServerListAtEveryGuiScale() {
        VehicleHintLayout menu = fullMenu();
        int[][] displays = {{640, 480}, {720, 900}, {1280, 720}, {1365, 767}, {1920, 1080}, {3440, 1440}, {3840, 2160}};
        for (int[] size : displays) {
            for (int gui = 1; gui <= Math.min(size[0] / 320, size[1] / 240); gui++) {
                VehicleHudViewport hud = new VehicleHudViewport(size[0], size[1], gui);
                for (int players : new int[]{0, 10, 20, 40, 64, 100}) {
                    int columns = Math.max(1, (players + 19) / 20);
                    int rows = (players + columns - 1) / columns;
                    double half = Math.min(150, 300 / columns) * columns / hud.guiUnitsPerUnit / 2;
                    int left = (int) (hud.width / 2 - half) - 2;
                    int right = (int) (hud.width / 2 + half) + 2;
                    int bottom = players == 0 ? 0 : (int) Math.ceil((10 + 9 * rows) / hud.guiUnitsPerUnit);
                    menu.fit(hud.layoutWidth, hud.layoutHeight, left, right, bottom, 9, s -> s.length() * 6);
                    assertTrue(menu.scale > 0 && menu.scale <= 1);
                    for (VehicleHintLayout.Section a : menu.sections) {
                        double x2 = a.x + a.width * menu.scale, y2 = a.y + a.height * menu.scale;
                        assertTrue(a.x >= 0 && a.y >= 0 && x2 <= hud.width && y2 <= hud.height);
                        assertTrue(a.y >= bottom || x2 <= left || a.x >= right);
                        for (VehicleHintLayout.Section b : menu.sections) {
                            if (a != b) assertTrue(x2 <= b.x || y2 <= b.y || a.x >= b.x + b.width * menu.scale
                                || a.y >= b.y + b.height * menu.scale);
                        }
                    }
                }
            }
        }
    }

    @Test public void changingRoleClearsOldRowsAndEmptySections() {
        VehicleHintLayout menu = fullMenu();
        menu.fit(640, 360, 0, 0, 0, 9, s -> s.length() * 6);
        assertEquals(1, menu.scale, 0.001);
        assertTrue(menu.vehicle.width >= ("Camera distance" + "Hold Right Click + Wheel").length() * 6 + 24);
        menu.vehicle.start("Passenger");
        menu.vehicle.add("Dismount", "Hold Space");
        menu.weapon.start("Equipment");
        menu.fit(480, 360, 0, 0, 0, 9, s -> s.length() * 6);
        assertEquals(1, menu.vehicle.actions.size());
        assertEquals("Hold Space", menu.vehicle.keys.get(0));
        assertEquals(0, menu.weapon.height);
        assertTrue(menu.weapon.keys.isEmpty());
    }
}
