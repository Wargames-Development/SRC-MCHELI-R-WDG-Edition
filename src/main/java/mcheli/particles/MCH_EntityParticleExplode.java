package mcheli.particles;

import mcheli.MCH_Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

public class MCH_EntityParticleExplode extends MCH_EntityParticleBase {

    private static final ResourceLocation texture = new ResourceLocation("textures/entity/explosion.png");
    private static final ResourceLocation texture_white = new ResourceLocation("textures/entity/explosion_white.png");
    private int nowCount;
    private int endCount;
    private TextureManager theRenderEngine;
    private float size;


    public MCH_EntityParticleExplode(World w, double x, double y, double z, double size, double age, double mz) {
        super(w, x, y, z, 0.0D, 0.0D, 0.0D);
        this.theRenderEngine = Minecraft.getMinecraft().renderEngine;
        this.endCount = 1 + (int) age;
        this.size = (float) size;
    }

    public void renderParticle(Tessellator tessellator, float p_70539_2_, float p_70539_3_, float p_70539_4_, float p_70539_5_, float p_70539_6_, float p_70539_7_) {
        int i = (int) (((float) this.nowCount + p_70539_2_) * 15.0F / (float) this.endCount);
        if (i <= 15) {
            double dx = posX - EntityFX.interpPosX, dy = posY - EntityFX.interpPosY, dz = posZ - EntityFX.interpPosZ;
            float scale = MCH_ParticlesUtil.projectionScale(dx*dx + dy*dy + dz*dz,
                Minecraft.getMinecraft().gameSettings.renderDistanceChunks, distantExplosion);
            if (scale == 0) return;
            boolean depthWrite = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            GL11.glDepthMask(false);
            GL11.glEnable(3042);
            int srcBlend = GL11.glGetInteger(3041);
            int dstBlend = GL11.glGetInteger(3040);
            GL11.glBlendFunc(770, 771);
            GL11.glDisable(2884);
            if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION && !mcheli.render.MCH_FMURThermal.isAvailable()) {
                this.theRenderEngine.bindTexture(texture_white);
            } else this.theRenderEngine.bindTexture(texture);
            float f6 = (float) (i % 4) / 4.0F;
            float f7 = f6 + 0.24975F;
            float f8 = (float) (i / 4) / 4.0F;
            float f9 = f8 + 0.24975F;
            float f10 = 2.0F * this.size;
            float f11 = (float) (super.prevPosX + (super.posX - super.prevPosX) * (double) p_70539_2_ - EntityFX.interpPosX);
            float f12 = (float) (super.prevPosY + (super.posY - super.prevPosY) * (double) p_70539_2_ - EntityFX.interpPosY);
            float f13 = (float) (super.prevPosZ + (super.posZ - super.prevPosZ) * (double) p_70539_2_ - EntityFX.interpPosZ);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            f10 *= scale;
            f11 *= scale;
            f12 *= scale;
            f13 *= scale;
            RenderHelper.disableStandardItemLighting();
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_F(super.particleRed, super.particleGreen, super.particleBlue, super.particleAlpha);
            tessellator.setNormal(0.0F, 1.0F, 0.0F);
            tessellator.setBrightness(15728880);
            if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION && !mcheli.render.MCH_FMURThermal.isAvailable()) {
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                GL11.glColor4f(1.0F, 0.0F, 1.0F, 1.0F);
                tessellator.setColorRGBA_F(1.0F, 0.0F, 1.0F, 1.0F);
            }
            tessellator.addVertexWithUV((double) (f11 - p_70539_3_ * f10 - p_70539_6_ * f10), (double) (f12 - p_70539_4_ * f10), (double) (f13 - p_70539_5_ * f10 - p_70539_7_ * f10), (double) f7, (double) f9);
            tessellator.addVertexWithUV((double) (f11 - p_70539_3_ * f10 + p_70539_6_ * f10), (double) (f12 + p_70539_4_ * f10), (double) (f13 - p_70539_5_ * f10 + p_70539_7_ * f10), (double) f7, (double) f8);
            tessellator.addVertexWithUV((double) (f11 + p_70539_3_ * f10 + p_70539_6_ * f10), (double) (f12 + p_70539_4_ * f10), (double) (f13 + p_70539_5_ * f10 + p_70539_7_ * f10), (double) f6, (double) f8);
            tessellator.addVertexWithUV((double) (f11 + p_70539_3_ * f10 - p_70539_6_ * f10), (double) (f12 - p_70539_4_ * f10), (double) (f13 + p_70539_5_ * f10 - p_70539_7_ * f10), (double) f6, (double) f9);
            tessellator.draw();
            GL11.glPolygonOffset(0.0F, 0.0F);
            GL11.glEnable(2896);
            GL11.glEnable(2884);
            GL11.glBlendFunc(srcBlend, dstBlend);
            GL11.glDisable(3042);
            GL11.glDepthMask(depthWrite);
        }

    }

    public int getBrightnessForRender(float p_70070_1_) {
        return 15728880;
    }

    public void onUpdate() {
        super.prevPosX = super.posX;
        super.prevPosY = super.posY;
        super.prevPosZ = super.posZ;
        if (distantExplosion) updateExplosionBounds();
        ++this.nowCount;
        if (this.nowCount == this.endCount) {
            this.setDead();
        }

    }

    public int getFXLayer() {
        return 3;
    }

}
