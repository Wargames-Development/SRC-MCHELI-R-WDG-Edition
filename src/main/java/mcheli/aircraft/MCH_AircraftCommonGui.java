package mcheli.aircraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.gui.MCH_Gui;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.wrapper.W_McClient;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public abstract class MCH_AircraftCommonGui extends MCH_Gui {

    public MCH_AircraftCommonGui(Minecraft minecraft) {
        super(minecraft);
    }

    public void drawNightVisionNoise() {
        GL11.glEnable(3042);
        GL11.glColor4f(0.0F, 1.0F, 0.0F, 0.3F);
        int srcBlend = GL11.glGetInteger(3041);
        int dstBlend = GL11.glGetInteger(3040);
        GL11.glBlendFunc(1, 1);
        W_McClient.MOD_bindTexture("textures/gui/alpha.png");
        this.drawTexturedModalRectRotate(0.0D, 0.0D, (double) super.width, (double) super.height, (double) super.rand.nextInt(256), (double) super.rand.nextInt(256), 256.0D, 256.0D, 0.0F);
        GL11.glBlendFunc(srcBlend, dstBlend);
        GL11.glDisable(3042);
    }

    public void drawHitBullet(int hs, int hsMax, int color) {
        if (hs > 0) {
            int cx = super.centerX;
            int cy = super.centerY;
            byte IVX = 10;
            byte IVY = 10;
            byte SZX = 5;
            byte SZY = 5;
            double[] ls = new double[]{(double) (cx - IVX), (double) (cy - IVY), (double) (cx - SZX), (double) (cy - SZY), (double) (cx - IVX), (double) (cy + IVY), (double) (cx - SZX), (double) (cy + SZY), (double) (cx + IVX), (double) (cy - IVY), (double) (cx + SZX), (double) (cy - SZY), (double) (cx + IVX), (double) (cy + IVY), (double) (cx + SZX), (double) (cy + SZY)};
            MCH_Config var10000 = MCH_MOD.config;
            color = MCH_Config.hitMarkColorRGB;
            int alpha = hs * (256 / hsMax);
            MCH_Config var10001 = MCH_MOD.config;
            color |= (int) (MCH_Config.hitMarkColorAlpha * (float) alpha) << 24;
            this.drawLine(ls, color);
        }

    }

    public void drawHitBullet(MCH_EntityAircraft ac, int color, int seatID) {
        this.drawHitBullet(ac.getHitStatus(), ac.getMaxHitStatus(), color);
    }

    protected void drawTvMissileNoise(MCH_EntityAircraft ac, MCH_EntityTvMissile tvmissile) {
        if (!ac.isMissileCameraMode(tvmissile.shootingEntity)) {
            return;
        }
        GL11.glEnable(3042);
        GL11.glColor4f(0.5F, 0.5F, 0.5F, 0.4F);
        int srcBlend = GL11.glGetInteger(3041);
        int dstBlend = GL11.glGetInteger(3040);
        GL11.glBlendFunc(1, 1);
        W_McClient.MOD_bindTexture("textures/gui/noise.png");
        this.drawTexturedModalRectRotate(0.0D, 0.0D, (double) super.width, (double) super.height, (double) super.rand.nextInt(256), (double) super.rand.nextInt(256), 256.0D, 256.0D, 0.0F);
        GL11.glBlendFunc(srcBlend, dstBlend);
        GL11.glDisable(3042);
    }

}
