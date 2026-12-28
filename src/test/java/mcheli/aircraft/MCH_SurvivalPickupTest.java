package mcheli.aircraft;

import mcheli.MCH_Config;
import mcheli.MCH_ConfigPrm;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.tank.MCH_TankInfo;
import mcheli.vehicle.MCH_VehicleInfo;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class MCH_SurvivalPickupTest {
    private MCH_ConfigPrm previousPickupConfig;
    private MCH_ConfigPrm previousPickaxeConfig;

    @Before
    public void configurePickup() {
        previousPickupConfig = MCH_Config.EnableSurvivalVehiclePickup;
        previousPickaxeConfig = MCH_Config.BreakableOnlyPickaxe;
        MCH_Config.EnableSurvivalVehiclePickup = new MCH_ConfigPrm("EnableSurvivalVehiclePickup", false);
        MCH_Config.BreakableOnlyPickaxe = new MCH_ConfigPrm("BreakableOnlyPickaxe", true);
    }

    @After
    public void restoreConfig() {
        MCH_Config.EnableSurvivalVehiclePickup = previousPickupConfig;
        MCH_Config.BreakableOnlyPickaxe = previousPickaxeConfig;
    }

    @Test
    public void everyVehicleTypeInheritsGlobalDefaultAndSupportsBothOverrides() {
        for (MCH_AircraftInfo info : new MCH_AircraftInfo[]{
                new MCH_VehicleInfo("tow"), new MCH_TankInfo("abrams"),
                new MCP_PlaneInfo("a10"), new MCH_HeliInfo("heli")}) {
            MCH_Config.EnableSurvivalVehiclePickup.prmBool = false;
            assertFalse(info.isSurvivalPickupAllowed());
            info.loadItemData("survivalpickup", " TrUe ");
            assertTrue(info.isSurvivalPickupAllowed());
            MCH_Config.EnableSurvivalVehiclePickup.prmBool = true;
            info.loadItemData("SurvivalPickup", "false");
            assertFalse(info.isSurvivalPickupAllowed());
            info.preReload();
            assertTrue(info.isSurvivalPickupAllowed());
            MCH_Config.EnableSurvivalVehiclePickup.prmBool = false;
            assertFalse(info.isSurvivalPickupAllowed());
        }
    }

    @Test
    public void launcherCanOverridePickaxeRequirementAndInheritAgainAfterReload() {
        for (String launcher : new String[]{"m220tow", "9m133"}) {
            MCH_AircraftInfo info = new MCH_VehicleInfo(launcher);
            MCH_Config.BreakableOnlyPickaxe.prmBool = true;
            info.loadItemData("breakableonlypickaxe", " FaLsE ");
            assertFalse(info.isSurvivalPickupAllowed());
            assertFalse(info.requiresPickaxeForSurvivalPickup());
            info.loadItemData("SurvivalPickup", "true");
            assertTrue(info.isSurvivalPickupAllowed());
            assertFalse(info.requiresPickaxeForSurvivalPickup());

            info.preReload();
            assertTrue(info.requiresPickaxeForSurvivalPickup());
            MCH_Config.BreakableOnlyPickaxe.prmBool = false;
            assertFalse(info.requiresPickaxeForSurvivalPickup());
            info.loadItemData("BreakableOnlyPickaxe", "true");
            assertTrue(info.requiresPickaxeForSurvivalPickup());
        }
    }

    @Test
    public void malformedOverridesFailDefinitionLoading() {
        for (String key : new String[]{"SurvivalPickup", "BreakableOnlyPickaxe"}) {
            for (String value : new String[]{"", "yes", "1", "default"}) {
                try {
                    new MCH_VehicleInfo("invalid").loadItemData(key, value);
                    fail("Accepted invalid " + key + ": " + value);
                } catch (IllegalArgumentException expected) {
                    assertTrue(expected.getMessage().contains(key));
                }
            }
        }
    }
}
