package mcheli.tank;

import mcheli.MCH_BaseInfo;
import mcheli.MCH_Config;
import mcheli.MCH_ConfigPrm;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import org.junit.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;

import static org.junit.Assert.*;

public class MCH_BrowningDefinitionTest {
    private static void load(MCH_BaseInfo info, String path) throws Exception {
        for (String line : Files.readAllLines(Paths.get(path))) {
            String[] field = line.split("=", 2);
            if (field.length == 2) info.loadItemData(field[0].trim().toLowerCase(Locale.ROOT), field[1].trim());
        }
    }

    @Test
    public void stationaryMountResolvesBothModelPartsToOneWeapon() throws Exception {
        String id = "mg_m2browning_m2hb";
        MCH_WeaponInfo weapon = new MCH_WeaponInfo(id);
        load(weapon, "content/weapons/" + id + ".txt");
        weapon.checkData();
        assertEquals("machinegun1", weapon.type);
        // The directory loader logs via the Forge proxy, unavailable in a plain JUnit JVM.
        Field field = MCH_WeaponInfoManager.class.getDeclaredField("map");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, MCH_WeaponInfo> registry = (Map<String, MCH_WeaponInfo>) field.get(null);
        MCH_ConfigPrm speed = MCH_Config.AllTankSpeed;
        MCH_WeaponInfo previous = registry.put(id, weapon);
        try {
            MCH_Config.AllTankSpeed = new MCH_ConfigPrm("AllTankSpeed", 1.0D);
            MCH_TankInfo tank = new MCH_TankInfo("m2browning");
            load(tank, "content/tanks/m2browning.txt");
            assertTrue(tank.isValidData());
            assertEquals("M2 Browning", tank.displayName);
            assertEquals(1, tank.getNumSeat());
            assertEquals(1, tank.getWeaponNum());
            assertEquals(id, tank.getWeaponSetNameById(0));
            assertEquals(2, tank.partWeapon.size());
            for (Object part : tank.partWeapon) {
                assertEquals(id, ((MCH_AircraftInfo.PartWeapon) part).name[0]);
            }
            assertEquals(8, ((MCH_AircraftInfo.PartWeapon) tank.partWeapon.get(0)).child.size());
            assertEquals(0, tank.speed, 0);
            assertEquals(0, tank.throttleUpDown, 0);
            assertFalse(tank.enableBack);
            assertFalse(tank.isThermalEnabled(tank.cameraPosition.get(0), 0));
        } finally {
            if (previous == null) registry.remove(id);
            else registry.put(id, previous);
            MCH_Config.AllTankSpeed = speed;
        }
    }
}
