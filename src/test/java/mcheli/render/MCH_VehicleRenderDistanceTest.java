package mcheli.render;

import mcheli.MCH_Config;
import mcheli.MCH_ConfigPrm;
import mcheli.MCH_EntityInfoManager;
import mcheli.ship.MCH_ShipInfo;
import mcheli.wrapper.modelloader.W_MetasequoiaObject;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public final class MCH_VehicleRenderDistanceTest {
    @Test public void largeShipUsesItsModelWhenPaddedHullExceedsDhLimit() {
        MCH_ShipInfo ship = new MCH_ShipInfo("large_ship");
        ship.loadItemData("boundingbox", "0, 5, -18.314, 32.31, 26.52, 220.62, 1, DEFAULT, HULL");
        assertEquals(257.248, 2 * Math.abs(ship.bbZmin), 0.001);
        ship.model = hull(12863);
        MCH_RenderFarVehicle.RenderDefinition definition = new MCH_RenderFarVehicle.RenderDefinition(ship);
        double radius = definition.distantBodyRadius();
        assertEquals(Math.sqrt(26 * 26 + 58 * 58 + 128.63 * 128.63) + 1, radius, 0.001);
        assertTrue(radius <= 256);

        ship.model = hull(15000);
        assertTrue(definition.distantBodyRadius() > radius);
        ship.bbZmin = -128;
        assertEquals(256, definition.distantBodyRadius(), 0);
        ship.bbZmin = -106;
        assertEquals(212, definition.distantBodyRadius(), 0);
    }

    private static W_MetasequoiaObject hull(int halfLength) {
        String mqo = "Object \"Hull\" {\n vertex 3 {\n -2600 0 -" + halfLength
                + "\n 2600 0 " + halfLength + "\n 0 5800 0\n }\n face 1 {\n 3 V(0 1 2) M(0)\n }\n}\nEof\n";
        return new W_MetasequoiaObject("hull.mqo", new ByteArrayInputStream(mqo.getBytes(StandardCharsets.US_ASCII)));
    }

    @Test public void carrierLaunchersUseLocalPivotReachAndRefreshWhenTheModelChanges() {
        MCH_ShipInfo ship = new MCH_ShipInfo("carrier");
        ship.loadItemData("boundingbox", "0, 5, -115.8, 27.5, 21.3, 25.6, 1, DEFAULT, STERN");
        ship.loadItemData("addpartweapon", "launcher, false, true, false, 0, 0, -100");
        ship.loadItemData("addpartweaponchild", "false, true, 0, 2, -100, 0.5");
        ship.loadItemData("addpartrotweapon", "gun, false, true, true, 0, 0, 95, 0, 0, 1");
        assertEquals(2, ship.partWeapon.size());
        MCH_RenderFarVehicle.RenderDefinition definition = new MCH_RenderFarVehicle.RenderDefinition(ship);
        ship.model = carrierMesh(-9700);
        double hullRadius = Math.sqrt(1 + 4 + 128.63 * 128.63) + 1;
        assertEquals(hullRadius, definition.distantBodyRadius(), 0.001);

        // An inboard barrel can swing out past the stern. Include the unprefixed
        // group after the child, but stop at the independent forward gun.
        ship.model = carrierMesh(-4000);
        assertEquals(100 + 2 + 60 + 0.5 + 1, definition.distantBodyRadius(), 0.001);
        ship.model = carrierMesh(6000);
        assertTrue(definition.distantBodyRadius() > 256);
    }

    private static W_MetasequoiaObject carrierMesh(int tip) {
        String mqo = triangle("$body", 0, -12862) + triangle("$weapon0", 0, -10000)
                + triangle("$weapon0_0", 200, -10000) + triangle("Barrel", 200, tip)
                + triangle("$weapon1", 0, 9500) + "Eof\n";
        return new W_MetasequoiaObject("carrier.mqo", new ByteArrayInputStream(mqo.getBytes(StandardCharsets.US_ASCII)));
    }

    private static String triangle(String name, int y, int z) {
        return "Object \"" + name + "\" {\n vertex 3 {\n 0 " + y + " " + z
                + "\n 100 " + y + " " + (z - 1) + "\n -100 " + y + " " + (z - 1)
                + "\n }\n face 1 {\n 3 V(0 1 2) M(0)\n }\n}\n";
    }

    @Test public void identifiesAmdFromTheActiveOpenGlVendor() {
        assertTrue(MCH_RenderFarVehicle.isAmdOpenGlVendor("ATI Technologies Inc."));
        assertTrue(MCH_RenderFarVehicle.isAmdOpenGlVendor("AMD"));
        assertTrue(MCH_RenderFarVehicle.isAmdOpenGlVendor("Advanced Micro Devices, Inc."));
        assertFalse(MCH_RenderFarVehicle.isAmdOpenGlVendor("NVIDIA Corporation"));
        assertFalse(MCH_RenderFarVehicle.isAmdOpenGlVendor("Intel"));
        assertFalse(MCH_RenderFarVehicle.isAmdOpenGlVendor(null));
    }

    @Test public void closeNativeDepthRequiresALoadedVehicleInsideTheNativeTerrainBand() {
        assertTrue(MCH_RenderFarVehicle.canDrawCloseVehicleInMainDepth(true, false, 15, 0, 0));
        assertTrue(MCH_RenderFarVehicle.canDrawCloseVehicleInMainDepth(true, false, 0, 0, 24));
        assertFalse(MCH_RenderFarVehicle.canDrawCloseVehicleInMainDepth(true, false, 0, 1, 24));
        assertFalse(MCH_RenderFarVehicle.canDrawCloseVehicleInMainDepth(false, false, 5, 0, 0));
        assertFalse(MCH_RenderFarVehicle.canDrawCloseVehicleInMainDepth(true, true, 5, 0, 0));
    }

    @Test public void existingConfigLoaderRegistersTheNewDefaultAndReadsOverrides() throws Exception {
        MCH_Config config = new MCH_Config("", "unused-test.cfg");
        assertEquals(750, MCH_Config.VehicleLodRenderDistance.prmInt);
        boolean registered = false;
        for (MCH_ConfigPrm parameter : MCH_Config.General)
            registered |= parameter == MCH_Config.VehicleLodRenderDistance;
        assertTrue(registered);
        java.lang.reflect.Method read = MCH_Config.class.getDeclaredMethod("readConfigData", String.class);
        read.setAccessible(true);
        read.invoke(config, "VehicleLodRenderDistance = 1250");
        assertEquals(1250D, MCH_RenderFarVehicle.getVehicleRenderDistance(), 0D);
    }

    @Test public void defaultAndConfiguredDistanceOnlyGatePresentation() {
        MCH_ConfigPrm saved = MCH_Config.VehicleLodRenderDistance;
        try {
            MCH_Config.VehicleLodRenderDistance = null;
            assertEquals(750D, MCH_RenderFarVehicle.getVehicleRenderDistance(), 0D);
            assertTrue(MCH_RenderFarVehicle.withinVehicleRenderDistance(750, 0, 0, 750));
            assertFalse(MCH_RenderFarVehicle.withinVehicleRenderDistance(750.01, 0, 0, 750));
            assertFalse(MCH_RenderFarVehicle.withinVehicleRenderDistance(600, 600, 0, 750));
            MCH_Config.VehicleLodRenderDistance = new MCH_ConfigPrm("VehicleLodRenderDistance", 1200);
            assertEquals(1200D, MCH_RenderFarVehicle.getVehicleRenderDistance(), 0D);
            MCH_Config.VehicleLodRenderDistance.prmInt = -100;
            assertEquals(1D, MCH_RenderFarVehicle.getVehicleRenderDistance(), 0D);
            MCH_Config.VehicleLodRenderDistance.prmInt = Integer.MAX_VALUE;
            assertEquals(4096D, MCH_RenderFarVehicle.getVehicleRenderDistance(), 0D);
            assertEquals("BVR contact tracking keeps its original range", 4096D,
                    MCH_EntityInfoManager.ENTITY_INFO_SYNC_RANGE, 0D);
        } finally { MCH_Config.VehicleLodRenderDistance = saved; }
    }
}
