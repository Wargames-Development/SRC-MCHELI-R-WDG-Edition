package mcheli.weapon;

import mcheli.aircraft.MCH_EntityAircraft;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;

/** Settings are server-owned and copied onto each MOP at release. */
public final class MCH_MopFuseSettings {
    private static final String NBT_KEY = "MCHMopFuse";
    public final boolean enabled;
    public final int depth;
    public final int height;

    public MCH_MopFuseSettings(boolean enabled, int depth, int height) {
        if (!isValid(depth, height)) throw new IllegalArgumentException("Invalid MOP fuse settings");
        this.enabled = enabled;
        this.depth = depth;
        this.height = height;
    }

    public static boolean isValid(double depth, double height) {
        return depth >= 0 && depth < 200 && depth == Math.floor(depth)
            && height >= 1 && height <= 200 && height == Math.floor(height);
    }

    public static boolean isMop(MCH_WeaponInfo info, Entity aircraft) {
        if (info == null || !info.isBunkerBuster || !info.useConcreteCrackerWarhead
                || !(aircraft instanceof MCH_EntityAircraft)) return false;
        String type = ((MCH_EntityAircraft)aircraft).getTypeName();
        return ("b2a".equalsIgnoreCase(type) || "b2".equalsIgnoreCase(type))
            && ("bgps_b2a_gbu57".equalsIgnoreCase(info.name) || "gbu57".equalsIgnoreCase(info.name));
    }

    public static boolean canConfigure(Entity player) {
        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        if (aircraft == null || aircraft.isDestroyed() || aircraft.getSeatIdByEntity(player) < 0) return false;
        MCH_WeaponSet weapon = aircraft.getCurrentWeapon(player);
        return weapon != null && isMop(weapon.getInfo(), aircraft);
    }

    public static MCH_MopFuseSettings get(Entity player) {
        NBTTagCompound tag = player.getEntityData().getCompoundTag(NBT_KEY);
        int depth = tag.getInteger("depth");
        int height = tag.getInteger("height");
        return isValid(depth, height) ? new MCH_MopFuseSettings(tag.getBoolean("enabled"), depth, height)
            : new MCH_MopFuseSettings(false, 35, 3);
    }

    public void store(Entity player) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("enabled", enabled);
        tag.setInteger("depth", depth);
        tag.setInteger("height", height);
        player.getEntityData().setTag(NBT_KEY, tag);
    }
}
