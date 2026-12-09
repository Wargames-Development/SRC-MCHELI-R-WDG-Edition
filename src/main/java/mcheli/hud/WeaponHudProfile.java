package mcheli.hud;

import mcheli.weapon.MCH_WeaponInfo;

public enum WeaponHudProfile {
    AUTO,
    GUN,
    GUIDED,
    OPTIC,
    ROCKET,
    INFRARED,
    RADAR,
    GPS,
    TANK_CANNON,
    TANK_MACHINE_GUN,
    TANK_ATGM,
    HELICOPTER_GUN,
    HELICOPTER_LASER,
    HELICOPTER_GUIDED;

    public static WeaponHudProfile fighterReticleFor(MCH_WeaponInfo weapon) {
        if (weapon == null) return AUTO;
        if (weapon.hudProfile != AUTO) return weapon.hudProfile;
        if (weapon.isGun()) return GUN;
        if (weapon.isGPSMissile) return GPS;
        if (weapon.laserGuidance || weapon.antiRadiationMissile) return AUTO;
        if (usesRadarCircle(weapon)) return RADAR;
        if (isUnguidedRocket(weapon)) return ROCKET;
        if ("aamissile".equalsIgnoreCase(weapon.type) && weapon.isHeatSeekerMissile) return INFRARED;
        return AUTO;
    }

    public static boolean isUnguidedRocket(MCH_WeaponInfo weapon) {
        // The heat-seeker flag defaults to true and is only used by seeker weapons.
        return weapon != null && "rocket".equalsIgnoreCase(weapon.type) && !weapon.isGPSMissile
            && !weapon.laserGuidance && !weapon.antiRadiationMissile
            && !weapon.activeRadar && !weapon.passiveRadar && !weapon.semiActiveRadar;
    }

    public static WeaponHudProfile reticleFor(MCH_WeaponInfo weapon, boolean fighter) {
        if (fighter) return fighterReticleFor(weapon);
        if (weapon == null) return AUTO;
        if (weapon.hudProfile != AUTO) return weapon.hudProfile;
        if (weapon.isGPSMissile) return GPS;
        if (usesRadarCircle(weapon)) return RADAR;
        return isUnguidedRocket(weapon) ? ROCKET : AUTO;
    }

    public static WeaponHudProfile reticleFor(MCH_WeaponInfo weapon, boolean fighter, VehicleHudProfile vehicle) {
        if (vehicle == VehicleHudProfile.HELICOPTER) return helicopterReticleFor(weapon);
        WeaponHudProfile profile = reticleFor(weapon, fighter);
        if (weapon == null || profile != AUTO) return profile;
        String name = weapon.name;
        if (vehicle == VehicleHudProfile.ABRAMS) {
            if ("c_m1a2sepv3_m829a4".equalsIgnoreCase(name) || "c_m1a2sepv3_m830a1".equalsIgnoreCase(name)) {
                return TANK_CANNON;
            }
            if ("mg_762".equalsIgnoreCase(name) || "mg_m1a2sepv3_m2hb".equalsIgnoreCase(name)) {
                return TANK_MACHINE_GUN;
            }
        } else if (vehicle == VehicleHudProfile.BRADLEY && "tvagm_m2a3_tow2n".equalsIgnoreCase(name)) {
            return TANK_ATGM;
        }
        return AUTO;
    }

    private static WeaponHudProfile helicopterReticleFor(MCH_WeaponInfo weapon) {
        if (weapon == null) return AUTO;
        if (weapon.hudProfile != AUTO) return weapon.hudProfile;
        if (weapon.isGun()) return HELICOPTER_GUN;
        WeaponHudProfile shared = reticleFor(weapon, false);
        if (shared != AUTO) return shared;
        if (weapon.laserGuidance) return HELICOPTER_LASER;
        if ("aamissile".equalsIgnoreCase(weapon.type) && weapon.isHeatSeekerMissile && !weapon.antiRadiationMissile) return INFRARED;
        if ("atmissile".equalsIgnoreCase(weapon.type) || "tvmissile".equalsIgnoreCase(weapon.type)) return HELICOPTER_GUIDED;
        return AUTO;
    }

    public boolean isHelicopterSight() {
        return this == HELICOPTER_GUN || this == HELICOPTER_LASER || this == HELICOPTER_GUIDED;
    }

    public boolean isTankSight() {
        return this == TANK_CANNON || this == TANK_MACHINE_GUN || this == TANK_ATGM;
    }

    private static boolean usesRadarCircle(MCH_WeaponInfo weapon) {
        return !weapon.laserGuidance && !weapon.antiRadiationMissile
            && (weapon.activeRadar || weapon.passiveRadar || weapon.semiActiveRadar);
    }

    public static WeaponHudProfile parse(String value) {
        for (WeaponHudProfile profile : values()) {
            if (profile.name().equalsIgnoreCase(value.trim())) return profile;
        }
        return AUTO;
    }
}
