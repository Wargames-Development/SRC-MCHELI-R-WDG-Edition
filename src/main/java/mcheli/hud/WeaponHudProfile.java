package mcheli.hud;

public enum WeaponHudProfile {
    AUTO,
    GUN,
    GUIDED,
    OPTIC;

    public static WeaponHudProfile parse(String value) {
        for (WeaponHudProfile profile : values()) {
            if (profile.name().equalsIgnoreCase(value.trim())) return profile;
        }
        return AUTO;
    }
}
