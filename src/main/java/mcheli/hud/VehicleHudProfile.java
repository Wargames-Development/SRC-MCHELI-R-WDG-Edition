package mcheli.hud;

public enum VehicleHudProfile {
    STANDARD,
    MODERN_FIGHTER;

    public static VehicleHudProfile forVehicle(String name) {
        if ("f15ex".equalsIgnoreCase(name) || "f35a".equalsIgnoreCase(name) || "a10".equalsIgnoreCase(name)
                || "f16".equalsIgnoreCase(name)) {
            return MODERN_FIGHTER;
        }
        return STANDARD;
    }

    public static VehicleHudProfile parse(String value, String vehicle) {
        for (VehicleHudProfile profile : values()) {
            if (profile.name().equalsIgnoreCase(value.trim())) return profile;
        }
        return forVehicle(vehicle);
    }
}
