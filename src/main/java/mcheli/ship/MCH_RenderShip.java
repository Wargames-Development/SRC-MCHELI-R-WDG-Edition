package mcheli.ship;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_RenderAircraft;
import mcheli.wrapper.W_Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_RenderShip extends MCH_RenderAircraft {
    @Override
    public void renderAircraft(MCH_EntityAircraft ship, double x, double y, double z,
                               float yaw, float pitch, float roll, float partialTicks) {
        if (ship.getAcInfo() == null) return;
        renderDebugHitBox(ship, x, y, z, yaw, pitch);
        renderDebugPilotSeat(ship, x, y, z, yaw, pitch, roll);
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        bindTexture(ship.getAcInfo().getTexturePath(ship.getTextureName()), ship);
        renderBody(ship.getAcInfo().model);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return W_Render.TEX_DEFAULT;
    }
}
