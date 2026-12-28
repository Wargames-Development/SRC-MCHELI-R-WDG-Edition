package mcheli.vehicle;

import mcheli.MCH_BaseInfo;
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
    public void stationaryVehiclesResolveTheirOwnModelParts() throws Exception {
        assertFalse(Files.exists(Paths.get("content/tanks/m2browning.txt")));
        checkVehicle("m2browning", "M2 Browning", "mg_m2browning_m2hb", 2, 8);
        checkVehicle("kord", "Kord", "kord127", 1, 0);
    }

    private void checkVehicle(String name, String display, String id, int parts, int children) throws Exception {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo(id);
        load(weapon, "content/weapons/" + id + ".txt");
        weapon.checkData();
        assertEquals("machinegun1", weapon.type);
        // The directory loader logs via the Forge proxy, unavailable in a plain JUnit JVM.
        Field field = MCH_WeaponInfoManager.class.getDeclaredField("map");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, MCH_WeaponInfo> registry = (Map<String, MCH_WeaponInfo>) field.get(null);
        MCH_WeaponInfo previous = registry.put(id, weapon);
        try {
            MCH_VehicleInfo vehicle = new MCH_VehicleInfo(name);
            load(vehicle, "content/vehicles/" + name + ".txt");
            assertTrue(vehicle.isValidData());
            assertEquals(display, vehicle.displayName);
            assertEquals("vehicles", vehicle.getDirectoryName());
            assertFalse(vehicle.isEnableMove);
            assertFalse(vehicle.isEnableRot);
            assertEquals(50, vehicle.maxHp);
            assertEquals(1, vehicle.getNumSeat());
            assertEquals(1, vehicle.getWeaponNum());
            assertEquals(id, vehicle.getWeaponSetNameById(0));
            assertEquals(parts, vehicle.partWeapon.size());
            for (Object part : vehicle.partWeapon) {
                assertEquals(id, ((MCH_AircraftInfo.PartWeapon) part).name[0]);
            }
            MCH_AircraftInfo.PartWeapon main = (MCH_AircraftInfo.PartWeapon) vehicle.partWeapon.get(0);
            assertEquals(children, main.child == null ? 0 : main.child.size());
            assertEquals(0, vehicle.speed, 0);
            assertEquals(0, vehicle.throttleUpDown, 0);
            assertFalse(vehicle.enableBack);
            assertFalse(vehicle.isThermalEnabled(vehicle.cameraPosition.get(0), 0));
        } finally {
            if (previous == null) registry.remove(id);
            else registry.put(id, previous);
        }
    }
}
