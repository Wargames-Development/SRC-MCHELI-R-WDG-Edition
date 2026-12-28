package mcheli.aircraft;

import mcheli.helicopter.MCH_HeliInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.ship.MCH_ShipInfo;
import mcheli.wrapper.modelloader.W_ModelCustom;
import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_VisualModelBoundsTest {
    private static final class Model extends W_ModelCustom {
        Model(float radius) { minX=minY=minZ=-radius;maxX=maxY=maxZ=radius; }
        public String getType() { return "fixture"; }public void renderAll() { }public void renderOnly(String... names) { }
        public void renderPart(String name) { }public void renderAllExcept(String... names) { }public boolean containsPart(String name) { return true; }
        public void renderAll(int start,int count) { }public void renderAllLine(int start,int count) { }public int getVertexNum() { return 8; }public int getFaceNum() { return 12; }
    }
    @Test public void bomberMarkersFitDhWithoutShrinkingRenderedAircraft() {
        checkBomber("tu160m", "T16", 36.23F, 16.36F, 57.44F, 9.65F, -47.1F);
        checkBomber("b1b", "B1", 31.83F, 15.17F, 54.65F, 9.19F, -46.69F);
        checkBomber("b2a", "B2", 30.15F, 5.38F, 19.85F, 0, 0);
    }

    private void checkBomber(String name, String label, float x, float y, float z, float py, float pz) {
        MCP_PlaneInfo info = new MCP_PlaneInfo(name);
        Model model = new Model(0);
        model.maxX = x;
        model.maxY = y;
        model.minZ = -z;
        info.model = model;
        if (pz != 0) {
            info.partSteeringWheel.add(info.new PartWheel(0, py, pz, 1, 0, 0, 10, "steering_wheel0"));
        }
        double full = MCH_VisualModelBounds.radius(info);
        assertEquals(pz != 0, full > 128);
        double marker = MCH_VisualModelBounds.markerRadius(info);
        assertTrue(marker >= z && marker <= 128);
        if (pz == 0) assertEquals(full, marker, 0.0D);
        assertEquals(full, MCH_VisualModelBounds.radius(info), 0.0D);
        info.nameOnModernAARadar = label;
        assertEquals(label, MCH_EntityAircraft.advancedAirRadarName(info));
        info.nameOnAdvancedAARadar = "custom";
        assertEquals("custom", MCH_EntityAircraft.advancedAirRadarName(info));
    }

    @Test public void shipMarkerUsesHullWhenDistantWeaponPivotsExceedDhLimit() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test_destroyer");
        Model hull = new Model(8);
        hull.minZ = -84;
        hull.maxZ = 36;
        hull.maxY = 35;
        ship.model = hull;
        double hullRadius = MCH_VisualModelBounds.radius(ship);
        ship.partWeaponBay.add(ship.new WeaponBay("launcher", 2, 6, 8, 1, 0, 0, 90, "forward", false));
        double withinLimit = MCH_VisualModelBounds.radius(ship);
        assertTrue(withinLimit > hullRadius && withinLimit <= 128);
        assertEquals(withinLimit, MCH_VisualModelBounds.markerRadius(ship), 0.0D);
        ship.partWeaponBay.add(ship.new WeaponBay("launcher", 2, 6, -53, 1, 0, 0, 90, "bay", false));
        double full = MCH_VisualModelBounds.radius(ship);
        assertTrue(full > 128);
        assertTrue(hullRadius < 128);
        assertEquals(hullRadius, MCH_VisualModelBounds.markerRadius(ship), 0.0D);
        assertEquals(full, MCH_VisualModelBounds.radius(ship), 0.0D);
        hull.maxX = Float.NaN;
        assertTrue(Double.isNaN(MCH_VisualModelBounds.markerRadius(ship)));
    }

    @Test public void namedBodyPartsRemainInsideBoundsDuringPivotRotation() {
        MCH_HeliInfo info=new MCH_HeliInfo("bounds");info.model=new Model(1);
        info.partRotPart.add(info.new RotPart(10,0,0,0,1,0,2,true,"part"));
        double radius=MCH_VisualModelBounds.radius(info);
        for(int degrees=0;degrees<360;degrees++) {
            double angle=Math.toRadians(degrees);
            for(int vertex=0;vertex<8;vertex++) {
                double x=(vertex&1)==0?-1:1,y=(vertex&2)==0?-1:1,z=(vertex&4)==0?-1:1;
                double rx=10+(x-10)*Math.cos(angle)+z*Math.sin(angle),rz=-(x-10)*Math.sin(angle)+z*Math.cos(angle);
                assertTrue(rx*rx+y*y+rz*rz<=radius*radius);
            }
        }
    }
    @Test public void childEnvelopesIncludeTheirParentPivot() {
        MCH_HeliInfo info=new MCH_HeliInfo("bounds");info.model=new Model(1);
        MCH_AircraftInfo.PartWeapon parent=info.new PartWeapon(new String[]{"gun"},false,false,false,true,true,20,0,0,"parent",0,1,0,0,false);
        parent.child.add(info.new PartWeaponChild(new String[]{"gun"},true,true,10,0,0,"child",0,1,0,0));info.partWeapon.add(parent);
        assertTrue(MCH_VisualModelBounds.radius(info)>=61);
    }
    @Test public void cyclicOrUnboundedAssetsAreWithheld() {
        MCH_HeliInfo info=new MCH_HeliInfo("bounds");Model model=new Model(1);info.model=model;
        model.maxX=Float.NaN;assertTrue(Double.isNaN(MCH_VisualModelBounds.radius(info)));model.maxX=1;
        MCH_AircraftInfo.PartWeapon parent=info.new PartWeapon(new String[]{"gun"},false,false,false,true,true,0,0,0,"parent",0,1,0,0,false);
        parent.child.add(parent);info.partWeapon.add(parent);assertTrue(Double.isNaN(MCH_VisualModelBounds.radius(info)));
    }
}
