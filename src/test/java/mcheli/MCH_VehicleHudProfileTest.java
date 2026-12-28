package mcheli;

import mcheli.hud.VehicleHudProfile;
import mcheli.hud.WeaponHudProfile;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.tank.MCH_TankInfo;
import mcheli.weapon.MCH_WeaponInfo;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_VehicleHudProfileTest {
    @Test
    public void lightGroundVehiclesShareTheTruckHudWithSeparateWarningPolicy() {
        for (String name : new String[]{"fmtv", "ural4320", "m1161itv", "vdv"}) {
            assertEquals(VehicleHudProfile.TRUCK, VehicleHudProfile.forVehicle(name));
            assertTrue(VehicleHudProfile.usesMissileWarningOnly(name));
        }
        for (String name : new String[]{"mrap", "spm3"}) {
            assertEquals(VehicleHudProfile.TRUCK, VehicleHudProfile.forVehicle(name));
            assertFalse(VehicleHudProfile.usesMissileWarningOnly(name));
        }
        assertEquals(VehicleHudProfile.TRUCK, VehicleHudProfile.parse("truck", "custom_transport"));
    }

    @Test
    public void infraredAtgmsUseTheSeekerHudAcrossVehicleProfiles() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("iratgm_mi28_kh39t");
        weapon.type = "atmissile";
        weapon.isHeatSeekerMissile = true;
        assertTrue(weapon.isInfraredGroundSeeker());
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.fighterReticleFor(weapon));
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.HELICOPTER));
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.BRADLEY));

        weapon.activeRadar = true;
        assertFalse(weapon.isInfraredGroundSeeker());
        assertEquals(WeaponHudProfile.RADAR, WeaponHudProfile.reticleFor(weapon, false));
        weapon.activeRadar = false;
        weapon.isHeatSeekerMissile = false;
        assertEquals(WeaponHudProfile.HELICOPTER_GUIDED, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.HELICOPTER));
    }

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

    @Test
    public void harmUsesItsOwnReticleAndRespectsExplicitOverrides() {
        MCH_WeaponInfo harm = new MCH_WeaponInfo("at_agm-88_2");
        harm.type = "atmissile";
        harm.activeRadar = true;
        assertEquals(WeaponHudProfile.HARM, WeaponHudProfile.fighterReticleFor(harm));
        assertEquals(WeaponHudProfile.HARM, WeaponHudProfile.reticleFor(harm, false, VehicleHudProfile.STANDARD));
        harm.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.fighterReticleFor(harm));
    }

    @Test
    public void fighterReticleFollowsWeaponTypeAndExplicitOptics() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("test");
        weapon.type = "machinegun2";
        weapon.laserGuidance = true;
        assertEquals(WeaponHudProfile.GUN, WeaponHudProfile.fighterReticleFor(weapon));

        weapon.laserGuidance = false;
        weapon.type = "rocket";
        assertEquals(WeaponHudProfile.ROCKET, WeaponHudProfile.fighterReticleFor(weapon));

        weapon.type = "aamissile";
        weapon.isHeatSeekerMissile = true;
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.fighterReticleFor(weapon));
        weapon.activeRadar = true;
        assertEquals(WeaponHudProfile.RADAR, WeaponHudProfile.fighterReticleFor(weapon));

        weapon.activeRadar = false;
        weapon.type = "bomb";
        weapon.isGPSMissile = true;
        assertEquals(WeaponHudProfile.GPS, WeaponHudProfile.fighterReticleFor(weapon));
        weapon.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.fighterReticleFor(weapon));
    }

    @Test
    public void standardAircraftUseGpsAndUnguidedRocketReticles() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("test");
        weapon.type = "rocket";
        assertEquals(WeaponHudProfile.ROCKET, WeaponHudProfile.reticleFor(weapon, false));

        weapon.laserGuidance = true;
        assertEquals(WeaponHudProfile.AUTO, WeaponHudProfile.reticleFor(weapon, false));

        weapon.type = "bomb";
        weapon.laserGuidance = false;
        weapon.isGPSMissile = true;
        assertEquals(WeaponHudProfile.GPS, WeaponHudProfile.reticleFor(weapon, false));

        weapon.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.reticleFor(weapon, false));
    }

    @Test
    public void sharedUnguidedCcipIgnoresLegacyHudOverridesAndExcludesGuidedWeapons() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("test");
        weapon.hudProfile = WeaponHudProfile.OPTIC;
        for (String type : new String[]{"rocket", "bomb"}) {
            weapon.type = type;
            assertTrue(WeaponHudProfile.usesUnguidedCcip(weapon));
            weapon.isGPSMissile = true;
            assertFalse(WeaponHudProfile.usesUnguidedCcip(weapon));
            weapon.isGPSMissile = false;
            weapon.laserGuidance = true;
            assertFalse(WeaponHudProfile.usesUnguidedCcip(weapon));
            weapon.laserGuidance = false;
        }
        weapon.destruct = true;
        assertFalse(WeaponHudProfile.usesUnguidedCcip(weapon));
    }

    @Test
    public void rangeSuffixUsesConfiguredLimitsAndLegacyGuidedDefaults() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("range_test");
        weapon.loadItemData("type", "rocket");
        assertEquals("", weapon.getRangeDisplaySuffix());
        weapon.loadItemData("MaxLockOnRange", "1000");
        assertEquals(" [1000m]", weapon.getRangeDisplaySuffix());

        MCH_WeaponInfo gpsBomb = new MCH_WeaponInfo("gps_bomb");
        gpsBomb.loadItemData("type", "bomb");
        gpsBomb.isGPSMissile = true;
        assertEquals(" [300m]", gpsBomb.getRangeDisplaySuffix());
    }

    @Test
    public void ewJammersUseUtilityHudWithoutCcip() {
        for (String name : new String[]{"jammer_aa", "jammer_as"}) {
            MCH_WeaponInfo weapon = new MCH_WeaponInfo(name);
            weapon.type = "rocket";
            weapon.ccip = true;
            assertFalse(WeaponHudProfile.usesUnguidedCcip(weapon));

            weapon.checkData();

            assertFalse(weapon.ccip);
            assertEquals(WeaponHudProfile.UTILITY, WeaponHudProfile.reticleFor(weapon, false));
            assertEquals(WeaponHudProfile.UTILITY, WeaponHudProfile.reticleFor(weapon, true));
        }
    }

    @Test
    public void onlyTosUnguidedRocketSuppressesAutomaticAndExplicitCcip() {
        for (String name : new String[]{"mlrs_tos_rocket", "other_rocket"}) {
            MCH_WeaponInfo weapon = new MCH_WeaponInfo(name);
            weapon.type = "rocket";
            weapon.ccip = true;
            weapon.checkData();

            boolean tos = "mlrs_tos_rocket".equals(name);
            assertEquals(tos, weapon.isTosUnguidedRocket());
            assertEquals(!tos, WeaponHudProfile.usesUnguidedCcip(weapon));
            assertEquals(!tos, weapon.ccip);
        }
    }

    @Test
    public void abramsAndBradleyUseTheirAssignedWeaponSights() {
        MCH_TankInfo abrams = new MCH_TankInfo("m1a2");
        MCH_TankInfo bradley = new MCH_TankInfo("m2a3");
        assertEquals(VehicleHudProfile.ABRAMS, abrams.hudProfile);
        assertEquals(VehicleHudProfile.BRADLEY, bradley.hudProfile);

        for (String name : new String[] {"c_m1a2sepv3_m829a4", "c_m1a2sepv3_m830a1", "mg_762", "mg_m1a2sepv3_m2hb"}) {
            MCH_WeaponInfo weapon = new MCH_WeaponInfo(name);
            weapon.type = "MachineGun1";
            WeaponHudProfile expected = name.startsWith("c_") ? WeaponHudProfile.TANK_CANNON : WeaponHudProfile.TANK_MACHINE_GUN;
            assertEquals(expected, WeaponHudProfile.reticleFor(weapon, false, abrams.hudProfile));
            assertEquals(expected, WeaponHudProfile.reticleFor(weapon, false, bradley.hudProfile));
        }

        MCH_WeaponInfo tow = new MCH_WeaponInfo("tvagm_m2a3_tow2n");
        tow.type = "TVMissile";
        assertEquals(WeaponHudProfile.TANK_ATGM, WeaponHudProfile.reticleFor(tow, false, bradley.hudProfile));
        assertEquals(WeaponHudProfile.TANK_ATGM, WeaponHudProfile.reticleFor(tow, false, abrams.hudProfile));

        tow.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.reticleFor(tow, false, bradley.hudProfile));
    }

    @Test
    public void genericGroundMountsUseTheExistingCannonAndGuidanceSights() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("ac_2k22_30mm");
        weapon.type = "machinegun2";
        assertEquals(WeaponHudProfile.TANK_CANNON, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.STANDARD, true));

        weapon.type = "aamissile";
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.STANDARD, true));
        weapon.semiActiveRadar = true;
        assertEquals(WeaponHudProfile.RADAR, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.STANDARD, true));

        weapon.antiRadiationMissile = true;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.STANDARD, true));
    }

    @Test
    public void alternateEquipmentNeverFallsBackToAWeaponTypeFromUnrelatedFlags() {
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("utility");
        for (String type : new String[] {"targetingpod", "dispenser", "mkrocket", "smoke", "cas"}) {
            weapon.type = type;
            assertEquals(WeaponHudProfile.UTILITY, WeaponHudProfile.reticleFor(weapon, false, VehicleHudProfile.STANDARD, true));
        }
        weapon.type = "bomb";
        assertEquals(WeaponHudProfile.BOMB, WeaponHudProfile.reticleFor(weapon, true, VehicleHudProfile.STANDARD, false));
        weapon.isGPSMissile = true;
        assertEquals(WeaponHudProfile.GPS, WeaponHudProfile.reticleFor(weapon, true, VehicleHudProfile.STANDARD, false));
        weapon.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.reticleFor(weapon, true, VehicleHudProfile.STANDARD, false));
    }

    @Test
    public void helicoptersDefaultToSharedHudAndRespectOverrides() {
        for (String name : new String[] {"ah6j", "ah64e", "transport"}) {
            MCH_HeliInfo heli = new MCH_HeliInfo(name);
            assertEquals(VehicleHudProfile.HELICOPTER, heli.hudProfile);
            heli.loadItemData("hudprofile", "standard");
            assertEquals(VehicleHudProfile.STANDARD, heli.hudProfile);
            heli.loadItemData("hudprofile", "unknown");
            assertEquals(VehicleHudProfile.HELICOPTER, heli.hudProfile);
            heli.loadItemData("hudprofile", "standard");
            heli.preReload();
            assertEquals(VehicleHudProfile.HELICOPTER, heli.hudProfile);
        }
    }

    @Test
    public void helicopterSightsUseWeaponMechanismInEverySeat() {
        VehicleHudProfile heli = VehicleHudProfile.HELICOPTER;
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("test");
        weapon.type = "MachineGun2";
        weapon.laserGuidance = true;
        assertEquals(WeaponHudProfile.HELICOPTER_GUN, WeaponHudProfile.reticleFor(weapon, false, heli));

        weapon.type = "TVMissile";
        assertEquals(WeaponHudProfile.HELICOPTER_LASER, WeaponHudProfile.reticleFor(weapon, false, heli));
        weapon.laserGuidance = false;
        assertEquals(WeaponHudProfile.HELICOPTER_GUIDED, WeaponHudProfile.reticleFor(weapon, false, heli));

        weapon.type = "ATMissile";
        weapon.activeRadar = true;
        assertEquals(WeaponHudProfile.RADAR, WeaponHudProfile.reticleFor(weapon, false, heli));
        weapon.activeRadar = false;
        weapon.type = "AAMissile";
        assertEquals(WeaponHudProfile.INFRARED, WeaponHudProfile.reticleFor(weapon, false, heli));

        weapon.type = "Rocket";
        assertEquals(WeaponHudProfile.ROCKET, WeaponHudProfile.reticleFor(weapon, false, heli));
        weapon.isGPSMissile = true;
        assertEquals(WeaponHudProfile.GPS, WeaponHudProfile.reticleFor(weapon, false, heli));
        weapon.hudProfile = WeaponHudProfile.OPTIC;
        assertEquals(WeaponHudProfile.OPTIC, WeaponHudProfile.reticleFor(weapon, false, heli));
    }
}
