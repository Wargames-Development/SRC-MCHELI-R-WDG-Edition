package mcheli.hud;

import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;

import java.util.regex.Pattern;

public enum VehicleHudProfile {
    STANDARD,
    MODERN_FIGHTER,
    ABRAMS,
    BRADLEY,
    HELICOPTER,
    TRUCK;

    private static final Pattern SU_57 = Pattern.compile("(?i)(?:^|[^a-z0-9])su[-_ ]?57(?:$|[^a-z0-9])");

    public static boolean showsWingSweep(MCP_PlaneInfo plane) {
        return plane.haveWing() && plane.isVariableSweepWing
            && !SU_57.matcher(plane.name).find() && !SU_57.matcher(plane.displayName).find();
    }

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
