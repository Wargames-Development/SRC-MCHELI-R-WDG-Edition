package mcheli.gltd;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Camera;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_KeyName;
import mcheli.aircraft.MCH_AircraftCommonGui;
import mcheli.wrapper.W_MovingObjectPosition;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

import java.util.Locale;

@SideOnly(Side.CLIENT)
public class MCH_GuiGLTD extends MCH_AircraftCommonGui {
    private static final int PANEL = 0xb419272e;
    private static final int GREEN = 0xff00ff00;
    private static final int WARNING = 0xffffcf75;
    private MCH_EntityGLTD lastDesignator;
    private EntityPlayer lastPlayer;
    private int sampledTick;
    private Vec3 target;

    public MCH_GuiGLTD(Minecraft minecraft) {
        super(minecraft);
    }

    @Override
    public boolean isDrawGui(EntityPlayer player) {
        return player != null && player.ridingEntity instanceof MCH_EntityGLTD;
    }

    @Override
    public void drawGui(EntityPlayer player, boolean thirdPerson) {
        if (!isDrawGui(player) || thirdPerson && !MCH_Config.DisplayHUDThirdPerson.prmBool) return;
        MCH_EntityGLTD gltd = (MCH_EntityGLTD) player.ridingEntity;
        MCH_Camera camera = gltd.camera;
        int mode = thirdPerson ? MCH_Camera.MODE_NORMAL : camera.getMode(0);
        int color = mode == MCH_Camera.MODE_THERMALVISION ? 0xfff5f5f5 : GREEN;
        sampleTarget(player, gltd);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(scaleFactor);
            if (mode == MCH_Camera.MODE_NIGHTVISION) drawNightVisionNoise();

            drawRect(centerX - 55, 5, centerX + 55, 40, PANEL);
            drawCenteredString("TARGET DESIGNATOR", centerX, 8, color);
            String modeLabel = mode == MCH_Camera.MODE_NORMAL ? "OPTICAL" : camera.getModeName(0);
            drawCenteredString(String.format(Locale.ROOT, "%s  %.1fx", modeLabel, camera.getCameraZoom()), centerX, 19, color);
            int heading = Math.round((player.rotationYaw % 360.0F + 540.0F) % 360.0F) % 360;
            drawCenteredString(String.format(Locale.ROOT, "%03d\u00b0  EL %+.0f\u00b0", heading, -player.rotationPitch), centerX, 30, color);

            if (mc.gameSettings.thirdPersonView != 2) {
                drawLine(new double[] {centerX - 13, centerY, centerX - 4, centerY, centerX + 4, centerY, centerX + 13, centerY,
                    centerX, centerY - 13, centerX, centerY - 4, centerX, centerY + 4, centerX, centerY + 13}, color, GL11.GL_LINES);
            }

            drawRect(8, height - 62, 133, height - 8, PANEL);
            drawString(String.format(Locale.ROOT, "POS %.0f / %.0f / %.0f", gltd.posX, gltd.posY, gltd.posZ), 12, height - 57, color);
            drawString("AIM POINT", 12, height - 45, color);
            if (target != null) {
                double dx = target.xCoord - camera.posX;
                double dy = target.yCoord - camera.posY;
                double dz = target.zCoord - camera.posZ;
                drawString(String.format(Locale.ROOT, "X %.0f  Y %.0f  Z %.0f", target.xCoord, target.yCoord, target.zCoord), 12, height - 36, color);
                drawString(String.format(Locale.ROOT, "RANGE %.0f m", Math.sqrt(dx * dx + dy * dy + dz * dz)),
                    12, height - 24, color);
                if (dx * dx + dz * dz < 400.0D) drawCenteredString("TARGET TOO CLOSE", centerX, centerY + 23, WARNING);
            } else {
                drawString("NO TERRAIN HIT", 12, height - 36, WARNING);
            }

            String support = gltd.countWait == 0 ? "SUPPORT READY" : "SUPPORT " + (Math.abs(gltd.countWait) + 19) / 20 + "s";
            drawCenteredString(support, centerX, centerY + 34, gltd.countWait == 0 ? color : WARNING);
            if (!MCH_Config.HideKeybind.prmBool || MCH_Key.isKeyDown(MCH_Config.KeyVehicleHints.prmInt)) {
                drawHint("Call support", MCH_Config.KeyUseWeapon.prmInt, height - 53, color);
                drawHint("Camera mode", MCH_Config.KeyCameraMode.prmInt, height - 42, color);
                drawHint("Zoom in", MCH_Config.KeyZoom.prmInt, height - 31, color);
                drawHint("Zoom out", MCH_Config.KeySwWeaponMode.prmInt, height - 20, color);
                int exit = MCH_Config.KeyUnmount.prmInt;
                drawHint("Dismount", exit != 0 ? exit : mc.gameSettings.keyBindSneak.getKeyCode(), height - 9, color);
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void sampleTarget(EntityPlayer player, MCH_EntityGLTD gltd) {
        if (lastDesignator == gltd && lastPlayer == player && sampledTick == player.ticksExisted) return;
        lastDesignator = gltd;
        lastPlayer = player;
        sampledTick = player.ticksExisted;
        MCH_Camera camera = gltd.camera;
        Vec3 direction = player.getLook(1.0F);
        Vec3 start = W_WorldFunc.getWorldVec3(player.worldObj, camera.posX, camera.posY, camera.posZ);
        // Match the existing support command's camera ray. The server still validates the request.
        Vec3 end = start.addVector(direction.xCoord * 300.0D, direction.yCoord * 300.0D, direction.zCoord * 300.0D);
        MovingObjectPosition hit = W_WorldFunc.clip(player.worldObj, start, end);
        target = W_MovingObjectPosition.isHitTypeTile(hit) ? hit.hitVec : null;
    }

    private void drawHint(String action, int key, int y, int color) {
        if (key == 0) return;
        String label = MCH_KeyName.getDescOrName(key) + "  " + action;
        drawString(label, width - 8 - mc.fontRenderer.getStringWidth(label), y, color);
    }
}
