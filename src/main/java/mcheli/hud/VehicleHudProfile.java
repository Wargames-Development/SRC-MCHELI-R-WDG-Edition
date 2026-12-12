package mcheli.hud;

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

    public static boolean usesMissileWarningOnly(String name) {
        return "fmtv".equalsIgnoreCase(name) || "ural4320".equalsIgnoreCase(name)
            || "m1161itv".equalsIgnoreCase(name) || "vdv".equalsIgnoreCase(name);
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
