package mcheli;

import mcheli.helicopter.MCH_EntityHeli;
import mcheli.plane.MCP_EntityPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_DamageFactor {

    public float damageVsLiving = 1f;
    public float damageVsPlayer = 1f;
    public float damageVsPlane = 1f;
    public float damageVsVehicle = 1f;
    public float damageVsTank = 1f;
    public float damageVsHeli = 1f;
    public float damageVsShip = 1f;

    static boolean isShip(Entity entity) {
        if (entity instanceof MCH_EntityShip) return true;
        // Older packs define boats as floating planes.
        if (!(entity instanceof MCP_EntityPlane)) return false;
        MCP_EntityPlane plane = (MCP_EntityPlane) entity;
        return plane.getAcInfo() != null && plane.getAcInfo().isFloat;
    }

    public float getDamageFactor(Entity entity) {
        if (entity instanceof EntityPlayer) return damageVsPlayer;
        else if (entity instanceof EntityLivingBase) return damageVsLiving;
        else if (isShip(entity)) return damageVsShip;
        else if (entity instanceof MCP_EntityPlane) return damageVsPlane;
        else if (entity instanceof MCH_EntityHeli) return damageVsHeli;
        else if (entity instanceof MCH_EntityTank) return damageVsTank;
        else if (entity instanceof MCH_EntityVehicle) return damageVsVehicle;
        return 1.0f;
    }

}
