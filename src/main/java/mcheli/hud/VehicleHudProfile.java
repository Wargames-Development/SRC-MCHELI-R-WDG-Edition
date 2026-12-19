package mcheli.hud;

import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;

public enum VehicleHudProfile {
    STANDARD,
    MODERN_FIGHTER,
    ABRAMS,
    BRADLEY,
    HELICOPTER,
    TRUCK;

    public static VehicleHudProfile forVehicle(String name) {
        if ("f15ex".equalsIgnoreCase(name) || "f35a".equalsIgnoreCase(name) || "a10".equalsIgnoreCase(name)
                || "f16".equalsIgnoreCase(name)) {
            return MODERN_FIGHTER;
        }
        if ("m1a2".equalsIgnoreCase(name)) return ABRAMS;
        if ("m2a3".equalsIgnoreCase(name)) return BRADLEY;
        if (usesMissileWarningOnly(name) || "mrap".equalsIgnoreCase(name) || "spm3".equalsIgnoreCase(name)) return TRUCK;
        return STANDARD;
    }

    public static boolean usesSimpleGunSight(String name) {
        return "m2browning".equalsIgnoreCase(name) || "kord".equalsIgnoreCase(name);
    }

    public static boolean usesMissileWarningOnly(String name) {
        return "fmtv".equalsIgnoreCase(name) || "ural4320".equalsIgnoreCase(name)
            || isLightUtilityTruck(name);
    }

    public static boolean usesMissileWarningOnly(MCH_EntityAircraft aircraft) {
        MCH_AircraftInfo info = aircraft.getAcInfo();
        if (info == null) return false;
        if (usesMissileWarningOnly(info.name)) return true;
        if (!(aircraft instanceof MCH_EntityTank) && !(aircraft instanceof MCH_EntityVehicle)) return false;
        if ("lav25ad".equalsIgnoreCase(info.name) || info.hasMortarRadar) return true;

        // Keep the warning policy consistent when a crew member switches to another weapon.
        for (int id = 0; id < info.getWeaponNum(); id++) {
            MCH_WeaponInfo weapon = MCH_WeaponInfoManager.get(info.getWeaponSetNameById(id));
            if (weapon != null && weapon.hasMortarRadar) return true;
        }
        return false;
    }

    public static boolean isMbtOrIfv(MCH_EntityAircraft aircraft) {
        MCH_AircraftInfo info = aircraft.getAcInfo();
        if (info == null || !(aircraft instanceof MCH_EntityTank || aircraft instanceof MCH_EntityVehicle)) return false;
        return info.hudProfile == ABRAMS || info.hudProfile == BRADLEY || "puma".equalsIgnoreCase(info.name)
            || "MBT".equalsIgnoreCase(info.nameOnAdvancedAARadar) || "IFV".equalsIgnoreCase(info.nameOnAdvancedAARadar);
    }

    public static boolean isLightUtilityTruck(String name) {
        return "m1161itv".equalsIgnoreCase(name) || "vdv".equalsIgnoreCase(name);
    }

    public static boolean usesSpaaHud(MCH_EntityAircraft aircraft) {
        if (!(aircraft instanceof MCH_EntityTank) || aircraft.getAcInfo() == null) return false;
        String name = aircraft.getAcInfo().name;
        return "g1a4".equalsIgnoreCase(name) || "2k22".equalsIgnoreCase(name) || "cssa5".equalsIgnoreCase(name);
    }

    public static VehicleHudProfile parse(String value, String vehicle) {
        return parse(value, forVehicle(vehicle));
    }

    public static VehicleHudProfile parse(String value, VehicleHudProfile fallback) {
        for (VehicleHudProfile profile : values()) {
            if (profile.name().equalsIgnoreCase(value.trim())) return profile;
        }
        return fallback;
    }
}
