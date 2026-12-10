package mcheli.hud;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;

@SideOnly(Side.CLIENT)
final class MCH_TankSight {
    private MCH_TankSight() {}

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
