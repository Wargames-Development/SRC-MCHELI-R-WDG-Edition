package mcheli.hud;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_3rdCamera;
import mcheli.MCH_Lib;
import mcheli.MCH_Math;
import mcheli.MCH_ViewEntityDummy;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.render.MCH_RenderGPSPosition;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

@SideOnly(Side.CLIENT)
final class MCH_TankSight {
    private static final int RED = 0xffff5048;
    private static final double CHASE_SIGHT_DISTANCE = 32.0D;

    private MCH_TankSight() {}

    static void drawTurretAim(Tessellator mesh, MCH_EntityAircraft tank, EntityPlayer player, MCH_WeaponSet set,
                              float cx, float cy, float ticks, boolean mbtOptic, int green) {
        Minecraft mc = Minecraft.getMinecraft();
        MCH_WeaponBase weapon = set.getCurrentWeapon();
        Vec3 origin = null;
        if (mc.gameSettings.thirdPersonView == 1) {
            Vec3 muzzle = weapon.muzzleFlashPosition == null ? weapon.position : weapon.muzzleFlashPosition;
            origin = tank.getGroundCameraOffset(muzzle, weapon.onTurret, ticks).addVector(
                tank.lastTickPosX + (tank.posX - tank.lastTickPosX) * ticks,
                tank.lastTickPosY + (tank.posY - tank.lastTickPosY) * ticks,
                tank.lastTickPosZ + (tank.posZ - tank.lastTickPosZ) * ticks);
        }
        Vec3 barrel = projectAim(tank, origin, set.getTurretDirection(tank, weapon, ticks));
        float fill = reloadFraction(set, weapon, ticks);
        if (mbtOptic) {
            drawMbtOptic(mesh, cx + offset(barrel, true, cx, cy), cy + offset(barrel, false, cx, cy), Math.min(cx, cy), fill, green);
            return;
        }

        boolean frameAim = mc.renderViewEntity instanceof MCH_3rdCamera
            || (mc.gameSettings.thirdPersonView == 0 && mc.renderViewEntity instanceof MCH_ViewEntityDummy);
        Vec3 look = MCH_Math.aimDirection(
            frameAim ? player.rotationYaw : MCH_Lib.smoothRot(player.rotationYaw, player.prevRotationYaw, ticks),
            frameAim ? player.rotationPitch : MCH_Lib.smooth(player.rotationPitch, player.prevRotationPitch, ticks));
        Vec3 aim = projectAim(tank, origin, look);
        ring(mesh, cx + offset(aim, true, cx, cy), cy + offset(aim, false, cx, cy), 12.0F, fill, green);
        if (barrel != null) ring(mesh, cx + offset(barrel, true, cx, cy), cy + offset(barrel, false, cx, cy), 5.0F, 1.0F, green);
    }

    private static Vec3 projectAim(MCH_EntityAircraft tank, Vec3 origin, Vec3 direction) {
        if (origin != null) {
            // A fixed point on the muzzle's sight line accounts for chase-camera parallax without tracing the world.
            Vec3 point = origin.addVector(direction.xCoord * CHASE_SIGHT_DISTANCE,
                direction.yCoord * CHASE_SIGHT_DISTANCE, direction.zCoord * CHASE_SIGHT_DISTANCE);
            Vec3 projected = MCH_RenderGPSPosition.projectHudOffset(tank.worldObj, point);
            if (projected != null) return projected;
        }
        return MCH_RenderGPSPosition.projectHudDirection(tank.worldObj, direction);
    }

    private static float offset(Vec3 point, boolean horizontal, float cx, float cy) {
        if (point == null) return 0.0F;
        double scale = Math.max(1.0D, Math.max(Math.abs(point.xCoord) * cx / Math.max(1.0F, cx - 14.0F),
            Math.abs(point.yCoord) * cy / Math.max(1.0F, cy - 14.0F)));
        return (float) ((horizontal ? point.xCoord * cx : point.yCoord * cy) / scale);
    }

    private static float reloadFraction(MCH_WeaponSet set, MCH_WeaponBase weapon, float ticks) {
        int cycle = set.getAmmoNumMax() == 1 && set.countWait > 0 ? weapon.interval : 0;
        int remaining = Math.max(set.countReloadWait, cycle > 0 ? set.countWait : 0);
        if (remaining <= 0) return 1.0F;
        int duration = Math.max(cycle, set.countReloadWait > 0 ? weapon.getReloadCount() : 0);
        return MathHelper.clamp_float(1.0F - (remaining - ticks) / Math.max(1, duration), 0.0F, 1.0F);
    }

    private static void drawMbtOptic(Tessellator mesh, float x, float y, float halfViewport, float fill, int green) {
        float u = Math.min(1.0F, halfViewport / 118.0F);
        ring(mesh, x, y, 7.0F * u, fill, green);
        mesh.setColorRGBA_I(green & 0xffffff, green >>> 24);
        line(mesh, x - u, y, x + u, y);
        line(mesh, x, y - 26 * u, x, y - 7 * u);
        line(mesh, x, y + 7 * u, x, y + 109 * u);
        for (int side = -1; side <= 1; side += 2) {
            line(mesh, x + side * 7 * u, y, x + side * 21 * u, y);
            line(mesh, x + side * 27 * u, y, x + side * 74 * u, y);
        }
        for (int tick = 0; tick < 8; tick++) {
            float row = y + (17 + tick * 12) * u;
            line(mesh, x - 8 * u, row, x + 8 * u, row);
        }
    }

    private static void ring(Tessellator mesh, float x, float y, float radius, float fraction, int green) {
        int segments = 48;
        for (int i = 0; i < segments; ++i) {
            float start = i / (float) segments;
            float end = (i + 1) / (float) segments;
            if (start < fraction && fraction < end) {
                arc(mesh, x, y, radius, start, fraction, green);
                arc(mesh, x, y, radius, fraction, end, RED);
            } else {
                arc(mesh, x, y, radius, start, end, end <= fraction ? green : RED);
            }
        }
    }

    private static void arc(Tessellator mesh, float x, float y, float radius, float start, float end, int color) {
        double from = 2.0D * Math.PI * start;
        double to = 2.0D * Math.PI * end;
        mesh.setColorRGBA_I(color & 0xffffff, color >>> 24);
        line(mesh, x + radius * (float) Math.sin(from), y - radius * (float) Math.cos(from),
            x + radius * (float) Math.sin(to), y - radius * (float) Math.cos(to));
    }

    static String ammoLabel(WeaponHudProfile profile, int loaded) {
        switch (profile) {
            case TANK_CANNON: return "CANNON " + loaded;
            case TANK_MACHINE_GUN: return "GUN " + loaded;
            case TANK_ATGM: return "ATGM " + loaded;
            default: return "";
        }
    }

    static void draw(Tessellator mesh, WeaponHudProfile profile, float x, float y, int color) {
        mesh.setColorRGBA_I(color & 0xffffff, color >>> 24);
        switch (profile) {
            case TANK_CANNON:
                drawCannon(mesh, x, y);
                break;
            case TANK_MACHINE_GUN:
                drawMachineGun(mesh, x, y);
                break;
            case TANK_ATGM:
                drawTow(mesh, x, y);
                break;
            default:
                break;
        }
    }

    private static void drawCannon(Tessellator mesh, float x, float y) {
        line(mesh, x - 27, y, x - 7, y);
        line(mesh, x + 7, y, x + 27, y);
        line(mesh, x, y - 17, x, y - 6);
        line(mesh, x - 1, y, x + 1, y);
        line(mesh, x, y + 6, x, y + 27);
        for (int tick = 1; tick <= 3; tick++) {
            float row = y + tick * 7 + 5;
            float halfWidth = 2 + tick * 2;
            line(mesh, x - halfWidth, row, x + halfWidth, row);
        }
    }

    private static void drawMachineGun(Tessellator mesh, float x, float y) {
        float radius = 8.0F;
        int segments = 24;
        float lastX = x + radius;
        float lastY = y;
        for (int step = 1; step <= segments; step++) {
            double angle = 2.0D * Math.PI * step / segments;
            float nextX = x + (float) Math.cos(angle) * radius;
            float nextY = y + (float) Math.sin(angle) * radius;
            line(mesh, lastX, lastY, nextX, nextY);
            lastX = nextX;
            lastY = nextY;
        }
        for (int side = -1; side <= 1; side += 2) {
            line(mesh, x + side * 10, y, x + side * 14, y);
            line(mesh, x, y + side * 10, x, y + side * 14);
        }
        line(mesh, x - 1, y, x + 1, y);
    }

    private static void drawTow(Tessellator mesh, float x, float y) {
        for (int horizontal = -1; horizontal <= 1; horizontal += 2) {
            for (int vertical = -1; vertical <= 1; vertical += 2) {
                float cornerX = x + horizontal * 22;
                float cornerY = y + vertical * 15;
                line(mesh, cornerX, cornerY, cornerX - horizontal * 8, cornerY);
                line(mesh, cornerX, cornerY, cornerX, cornerY - vertical * 6);
            }
        }
        line(mesh, x - 4, y, x + 4, y);
        line(mesh, x, y - 4, x, y + 4);
    }

    private static void line(Tessellator mesh, float x1, float y1, float x2, float y2) {
        mesh.addVertex(x1, y1, 0.0D);
        mesh.addVertex(x2, y2, 0.0D);
    }
}
