package mcheli.render;

import java.util.Arrays;
import mcheli.MCH_EntityInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.render.MCH_RenderBVRLockBox.HudMarker;
import mcheli.ship.MCH_ShipInfo;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import org.junit.Test;

import static org.junit.Assert.*;

public class MCH_RadarSearchTest {
    @Test public void denseReturnsKeepOneLockedMarkerAtItsOwnPosition() {
        HudMarker[] markers = new HudMarker[20];
        for (int i = 0; i < markers.length; i++) {
            markers[i] = new HudMarker(90 + i, 80, 46, 23, 39, i == 19, i == 7, false, 300 + i);
        }
        HudMarker locked = markers[19];
        HudMarker.group(Arrays.asList(markers));
        assertSame(locked, markers[0]);
        assertEquals(109, (locked.left + locked.right) / 2, 0);
        assertEquals("[NVL 319 m] +19", locked.label("[NVL 319 m]"));
        for (int i = 1; i < markers.length; i++) assertTrue(markers[i].grouped);
    }

    @Test public void selectionWinsButAnOverlappingMissileStillFlagsTheCount() {
        HudMarker selected = new HudMarker(80, 30, 55, 21, 37, false, true, false, 500);
        HudMarker missile = new HudMarker(96, 73, 40, 9, 25, false, false, true, 100);
        HudMarker separate = new HudMarker(200, 30, 40, 9, 25, false, false, false, 50);
        HudMarker.group(Arrays.asList(missile, separate, selected));
        assertFalse(selected.grouped);
        assertTrue(missile.grouped);
        assertEquals("UAV \u00a7c+1", selected.label("UAV"));
        assertFalse(separate.grouped);
        assertEquals("NVL", separate.label("NVL"));
    }

    @Test public void unselectedGroupsPreferMissilesThenTheClosestReturn() {
        HudMarker plane = new HudMarker(50, 30, 40, 9, 25, false, false, false, 70);
        HudMarker near = new HudMarker(50, 30, 40, 9, 25, false, false, true, 200);
        HudMarker far = new HudMarker(50, 30, 40, 9, 25, false, false, true, 500);
        HudMarker.group(Arrays.asList(plane, far, near));
        assertTrue(far.grouped && plane.grouped);
        assertEquals(2, near.extra);
    }

    @Test public void navalMarkerFollowsTheBridgeAboveTheWaterline() {
        MCH_ShipInfo ship = new MCH_ShipInfo("destroyer");
        assertEquals(1.2, MCH_RenderBVRLockBox.shipMarkerHeight(ship), 0.001);
        ship.loadItemData("addseat", "0,17.3,-5.6");
        assertEquals(17.3, MCH_RenderBVRLockBox.shipMarkerHeight(ship), 0.001);
        MCH_ShipInfo boat = new MCH_ShipInfo("boat");
        boat.loadItemData("addseat", "0.2,0.3,-0.8");
        assertEquals(1.2, MCH_RenderBVRLockBox.shipMarkerHeight(boat), 0.001);
    }

    @Test public void shipSnapshotsRequireSurfaceSearch() {
        MCH_EntityInfo ship = new MCH_EntityInfo(1, "world", "test_ship", "mcheli.ship.MCH_EntityShip",
            900, 63, 900, 900, 63, 900);
        assertTrue(MCH_RenderRWR.isRadarVehicle(ship.entityClassName));
        assertTrue(MCH_RenderRWR.isSurfaceVehicle(ship.entityClassName));
        for (String mode : new String[]{"MULTI_SRC", "MULTI_TWS", "GMTI_SRC", "GMTI_TWS"}) {
            assertTrue(mode, MCH_RenderRWR.isTrackableForSearchType(ship, mode));
        }
        assertFalse(MCH_RenderRWR.isTrackableForSearchType(ship, "SRC"));
        assertFalse(MCH_RenderRWR.isTrackableForSearchType(ship, "TWS"));
        assertFalse(MCH_RenderRWR.isSurfaceVehicle("MCP_EntityPlane"));
        assertTrue(MCH_RenderRWR.isSurfaceVehicle("MCH_EntityTank"));
    }

    @Test public void ordinaryAirframeHoldsItsContactThroughTheNextSweep() {
        MCP_PlaneInfo aircraft = new MCP_PlaneInfo("ordinary_test_plane");
        boolean fullSignature = MCH_RenderRWR.hasFullAirframeRadarSignature(aircraft);
        assertTrue(fullSignature);
        assertEquals(41, MCH_RenderRWR.computeSearchContactHoldTick(10, 1.0F, 40, fullSignature));
        assertEquals(60, MCH_RenderRWR.computeSearchContactHoldTick(60, 1.0F, 40, fullSignature));
    }

    @Test public void reducedSignaturesRetainTheirConfiguredHoldTime() {
        MCP_PlaneInfo aircraft = new MCP_PlaneInfo("stealth_test_plane");
        aircraft.radarRcsFrontFactor = 0.5F;
        assertFalse(MCH_RenderRWR.hasFullAirframeRadarSignature(aircraft));
        aircraft.radarRcsFrontFactor = 1.0F;
        aircraft.radarRcsTimeFactor = 0.5F;
        assertFalse(MCH_RenderRWR.hasFullAirframeRadarSignature(aircraft));
        assertEquals(5, MCH_RenderRWR.computeSearchContactHoldTick(10, 0.5F, 40, false));
        aircraft.radarRcsTimeFactor = 1.0F;
        aircraft.stealthFactor = 0.5F;
        assertFalse(MCH_RenderRWR.hasFullAirframeRadarSignature(aircraft));
        aircraft.stealthFactor = 1.0F;
        aircraft.stealth = 0.5F;
        assertFalse(MCH_RenderRWR.hasFullAirframeRadarSignature(aircraft));
    }

    @Test public void radarAltitudeUsesServerMeasurementWithoutClientTerrain() {
        MCH_EntityInfo contact = new MCH_EntityInfo(1, "world", "plane", "MCP_EntityPlane", 900, 150, 900, 899, 150, 900);
        assertTrue(Double.isNaN(MCH_RenderRWR.resolveTrackedAgl(null, contact, 900, 150, 900)));
        contact.altitudeAboveGround = 30.0D;
        assertEquals(30.0D, MCH_RenderRWR.resolveTrackedAgl(null, contact, 900, 150, 900), 0.0D);
    }

    @Test public void clientChunkPlaceholderDoesNotProvideAnAltitude() {
        ChunkProviderClient provider = new ChunkProviderClient(null);
        assertTrue(provider.chunkExists(56, 56));
        assertTrue(Double.isNaN(MCH_RenderRWR.resolveClientAgl(provider, 900, 150, 900)));
    }
}
