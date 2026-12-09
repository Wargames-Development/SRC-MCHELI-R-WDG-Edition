package mcheli;

import mcheli.hud.VehicleHudProfile;
import mcheli.hud.WeaponHudProfile;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.weapon.MCH_WeaponInfo;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MCH_VehicleHudProfileTest {
    @Test
    public void fighterDefinitionsGetTheModernProfileAndCanOverrideIt() {
        MCP_PlaneInfo f15 = new MCP_PlaneInfo("f15ex");
        MCP_PlaneInfo f35 = new MCP_PlaneInfo("f35a");
        MCP_PlaneInfo a10 = new MCP_PlaneInfo("a10");
        MCP_PlaneInfo other = new MCP_PlaneInfo("transport");
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, f15.hudProfile);
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, f35.hudProfile);
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, a10.hudProfile);
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, new MCP_PlaneInfo("f16").hudProfile);
        assertEquals(VehicleHudProfile.STANDARD, other.hudProfile);

        f15.loadItemData("hudprofile", "standard");
        other.loadItemData("hudprofile", "Modern_Fighter");
        f35.loadItemData("hudprofile", "unknown");
        assertEquals(VehicleHudProfile.STANDARD, f15.hudProfile);
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, other.hudProfile);
        assertEquals(VehicleHudProfile.MODERN_FIGHTER, f35.hudProfile);
    }

    @Test
    public void weaponProfileIsOptionalAndIgnoresUnknownValues() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("test");
        assertEquals(WeaponHudProfile.AUTO, weapon.hudProfile);
        weapon.loadItemData("hudprofile", " optic ");
        assertEquals(WeaponHudProfile.OPTIC, weapon.hudProfile);
        weapon.loadItemData("hudprofile", "unknown");
        assertEquals(WeaponHudProfile.AUTO, weapon.hudProfile);
    }
}
