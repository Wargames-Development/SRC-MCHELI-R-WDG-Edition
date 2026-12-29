package mcheli.mob;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.gui.MCH_Gui;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

public class MCH_GuiSpawnGunner extends MCH_Gui {
    public MCH_GuiSpawnGunner(Minecraft minecraft) {
        super(minecraft);
    }

    public void initGui() {
        super.initGui();
    }

    public boolean doesGuiPauseGame() {
        return false;
    }

    public boolean isDrawGui(EntityPlayer player) {
        return (player != null && player.worldObj != null && player.getCurrentEquippedItem() != null && player.getCurrentEquippedItem().getItem() instanceof MCH_ItemSpawnGunner);
    }

    public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
        if (isThirdPersonView)
            return;
        if (!isDrawGui(player))
            return;
        GL11.glLineWidth(scaleFactor);
        GL11.glDisable(3042);
        MCH_ItemSpawnGunner item = (MCH_ItemSpawnGunner) player.getCurrentEquippedItem().getItem();
        this.draw(player, item.findTarget(player));
    }

    void draw(EntityPlayer player, Entity entity) {
        if (entity == null)
            return;
        GL11.glEnable(3042);
        GL11.glColor4f(0.0F, 0.0F, 0.0F, 1.0F);
        int srcBlend = GL11.glGetInteger(3041);
        int dstBlend = GL11.glGetInteger(3040);
        GL11.glBlendFunc(770, 771);
        double size = 512.0D;
        for (; size < this.width || size < this.height; size *= 2.0D) ;
        GL11.glBlendFunc(srcBlend, dstBlend);
        GL11.glDisable(3042);
        double factor = size / 512.0D;
        double SCALE_FACTOR = scaleFactor * factor;
        double CX = (this.mc.displayWidth / 2);
        double CY = (this.mc.displayHeight / 2);
        double px = (CX - 0.0D) / SCALE_FACTOR;
        double py = (CY + 0.0D) / SCALE_FACTOR;
        GL11.glPushMatrix();
        if (entity instanceof MCH_EntityGunner) {
            MCH_EntityGunner gunner = (MCH_EntityGunner)entity;
            String seatName = "";
            if (gunner.ridingEntity instanceof MCH_EntitySeat) {
                seatName = "(seat " + (((MCH_EntitySeat)gunner.ridingEntity).seatID + 2) + ")";
            } else if (gunner.ridingEntity instanceof MCH_EntityAircraft) {
                seatName = "(seat 1)";
            }
            drawCenteredString(gunner.getTeamName() + " Gunner " + seatName, (int)px, (int)py + 20, -8355840);
            int S = 10;
            drawLine(new double[] { px - S, py - S, px + S, py - S, px + S, py + S, px - S, py + S }, -8355840, 2);
        } else if (entity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat)entity;
            if (seat.riddenByEntity == null) {
                drawCenteredString("seat " + (seat.seatID + 2), (int)px, (int)py + 20, -16711681);
                int S = 10;
                drawLine(new double[] { px - S, py - S, px + S, py - S, px + S, py + S, px - S, py + S }, -16711681, 2);
            } else {
                drawCenteredString("seat " + (seat.seatID + 2), (int)px, (int)py + 20, -65536);
                int S = 10;
                drawLine(new double[] { px - S, py - S, px + S, py - S, px + S, py + S, px - S, py + S }, -65536, 2);
                drawLine(new double[] { px - S, py - S, px + S, py + S }, -65536);
                drawLine(new double[] { px + S, py - S, px - S, py + S }, -65536);
            }
        } else if (entity instanceof MCH_EntityAircraft) {
            MCH_EntityAircraft ac = (MCH_EntityAircraft)entity;
            if (ac.getRiddenByEntity() == null) {
                drawCenteredString("seat 1", (int)px, (int)py + 20, -16711681);
                int S = 10;
                drawLine(new double[] { px - S, py - S, px + S, py - S, px + S, py + S, px - S, py + S }, -16711681, 2);
            } else {
                drawCenteredString("seat 1", (int)px, (int)py + 20, -65536);
                int S = 10;
                drawLine(new double[] { px - S, py - S, px + S, py - S, px + S, py + S, px - S, py + S }, -65536, 2);
                drawLine(new double[] { px - S, py - S, px + S, py + S }, -65536);
                drawLine(new double[] { px + S, py - S, px - S, py + S }, -65536);
            }
        }
        GL11.glPopMatrix();
    }
}
