package mcheli.hud;

import mcheli.weapon.MCH_WeaponInfo;

import java.util.Locale;
import java.util.regex.Pattern;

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
    HELICOPTER_GUIDED,
    BOMB,
    UTILITY,
    HARM;

    private static final Pattern HARM_NAME = Pattern.compile("(?i)(?:^|[^a-z0-9])(?:agm[-_ ]?88[a-z]?|harm)(?:$|[^a-z0-9])");

    public static WeaponHudProfile fighterReticleFor(MCH_WeaponInfo weapon) {
        if (weapon == null) return AUTO;
        if (weapon.hudProfile != AUTO) return weapon.hudProfile;
        if (weapon.isEwJammer()) return UTILITY;
        if (HARM_NAME.matcher(weapon.name).find() || HARM_NAME.matcher(weapon.displayName).find()) return HARM;
        if (weapon.isGun()) return GUN;
        if (weapon.isGPSMissile) return GPS;
        if (weapon.laserGuidance || weapon.antiRadiationMissile) return AUTO;
        if (usesRadarCircle(weapon)) return RADAR;
        if (isUnguidedRocket(weapon)) return ROCKET;
        if (weapon.isInfraredGroundSeeker() || ("aamissile".equalsIgnoreCase(weapon.type) && weapon.isHeatSeekerMissile)) return INFRARED;
        return AUTO;
    }

    public static boolean isUnguidedRocket(MCH_WeaponInfo weapon) {
        // The heat-seeker flag defaults to true and is only used by seeker weapons.
        return "rocket".equalsIgnoreCase(weapon == null ? null : weapon.type) && isUnguided(weapon);
    }

    public static boolean usesUnguidedCcip(MCH_WeaponInfo weapon) {
        return weapon != null && !weapon.isTosUnguidedRocket() && !weapon.isEwJammer() && (isUnguidedRocket(weapon)
            || ("bomb".equalsIgnoreCase(weapon.type) && !weapon.destruct && isUnguided(weapon)));
    }

    private static boolean isUnguided(MCH_WeaponInfo weapon) {
        return !weapon.isGPSMissile && !weapon.laserGuidance && !weapon.antiRadiationMissile
            && !usesRadarCircle(weapon);
    }

    public static WeaponHudProfile reticleFor(MCH_WeaponInfo weapon, boolean fighter) {
        if (fighter) return fighterReticleFor(weapon);
        if (weapon == null) return AUTO;
        if (weapon.hudProfile != AUTO) return weapon.hudProfile;
        if (weapon.isEwJammer()) return UTILITY;
        if (HARM_NAME.matcher(weapon.name).find() || HARM_NAME.matcher(weapon.displayName).find()) return HARM;
        if (weapon.isGPSMissile) return GPS;
        if (usesRadarCircle(weapon)) return RADAR;
        if (weapon.isInfraredGroundSeeker()) return INFRARED;
        return isUnguidedRocket(weapon) ? ROCKET : AUTO;
    }

    public static WeaponHudProfile reticleFor(MCH_WeaponInfo weapon, boolean fighter, VehicleHudProfile vehicle) {
        return reticleFor(weapon, fighter, vehicle, vehicle == VehicleHudProfile.ABRAMS || vehicle == VehicleHudProfile.BRADLEY);
    }

    public static WeaponHudProfile reticleFor(MCH_WeaponInfo weapon, boolean fighter, VehicleHudProfile vehicle, boolean ground) {
        if (weapon == null || weapon.hudProfile != AUTO) return weapon == null ? AUTO : weapon.hudProfile;
        if (vehicle == VehicleHudProfile.HELICOPTER && weapon.isGun()) return HELICOPTER_GUN;
        WeaponHudProfile profile = reticleFor(weapon, fighter);
        if (profile != AUTO) return profile;
        if (weapon.antiRadiationMissile) return OPTIC;
        if (weapon.laserGuidance) return HELICOPTER_LASER;
        if ("aamissile".equalsIgnoreCase(weapon.type) && weapon.isHeatSeekerMissile) return INFRARED;
        if ("tvmissile".equalsIgnoreCase(weapon.type)) return ground ? TANK_ATGM : HELICOPTER_GUIDED;
        if ("atmissile".equalsIgnoreCase(weapon.type) || "asmissile".equalsIgnoreCase(weapon.type)) {
            return vehicle == VehicleHudProfile.HELICOPTER ? HELICOPTER_GUIDED : GUIDED;
        }
        if ("bomb".equalsIgnoreCase(weapon.type)) return BOMB;
        if (isUtility(weapon)) return UTILITY;
        if (ground && weapon.isGun()) {
            // Content uses machine-gun types for cannons too. An explicit HudProfile still wins.
            String name = weapon.name.toLowerCase(Locale.ROOT);
            return name.startsWith("c_") || name.startsWith("ac_") || name.startsWith("mbt_")
                ? TANK_CANNON : TANK_MACHINE_GUN;
        }
        return AUTO;
    }

    private static boolean isUtility(MCH_WeaponInfo weapon) {
        return "targetingpod".equalsIgnoreCase(weapon.type) || "mkrocket".equalsIgnoreCase(weapon.type)
            || "dispenser".equalsIgnoreCase(weapon.type) || "smoke".equalsIgnoreCase(weapon.type)
            || "cas".equalsIgnoreCase(weapon.type);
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
