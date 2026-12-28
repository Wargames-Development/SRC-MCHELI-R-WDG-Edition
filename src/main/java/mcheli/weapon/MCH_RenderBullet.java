package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Lib;
import mcheli.plane.MCP_EntityPlane;
import mcheli.wrapper.W_Render;
import net.minecraft.util.Vec3;
import mcheli.render.MCH_FMURTracer;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class MCH_RenderBullet extends MCH_RenderBulletBase {

    public void renderBullet(Entity entity, double posX, double posY, double posZ, float yaw, float tickTime) {
        MCH_EntityBaseBullet blt = (MCH_EntityBaseBullet) entity;
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(posX, posY, posZ);
            if (blt instanceof MCH_EntityBullet) alignFirstFrame((MCH_EntityBullet) blt, tickTime);
            if (blt.getInfo() != null && blt.getInfo().fmurTracerGlow && MCH_FMURTracer.render(blt, tickTime)) return;
            GL11.glRotatef(-entity.rotationYaw, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(entity.rotationPitch, 1.0F, 0.0F, 0.0F);
            this.renderModel(blt);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void alignFirstFrame(MCH_EntityBullet bullet, float partialTicks) {
        if (bullet.visualOrigin == null || bullet.getCountOnUpdate() > 1) return;
        Entity source = bullet.worldObj.getEntityByID(bullet.visualPlaneId);
        if (!(source instanceof MCP_EntityPlane) || source.isDead) return;
        MCP_EntityPlane plane = (MCP_EntityPlane) source;
        Vec3 muzzle = MCH_Lib.RotVec3(bullet.visualOrigin, -plane.calcRotYaw(partialTicks),
                -plane.calcRotPitch(partialTicks), -MCH_Lib.smoothRot(plane.getRotRoll(), plane.prevRotationRoll, partialTicks));
        double dx = plane.lastTickPosX + (plane.posX - plane.lastTickPosX) * partialTicks + muzzle.xCoord - bullet.lastTickPosX;
        double dy = plane.lastTickPosY + (plane.posY - plane.lastTickPosY) * partialTicks + muzzle.yCoord - bullet.lastTickPosY;
        double dz = plane.lastTickPosZ + (plane.posZ - plane.lastTickPosZ) * partialTicks + muzzle.zCoord - bullet.lastTickPosZ;
        if (dx * dx + dy * dy + dz * dz > 32.0D * 32.0D) return;
        double weight = bullet.getCountOnUpdate() == 0 ? 1.0D : 1.0D - partialTicks;
        GL11.glTranslated(dx * weight, dy * weight, dz * weight);
    }

    protected ResourceLocation getEntityTexture(Entity entity) {
        return W_Render.TEX_DEFAULT;
    }
}
