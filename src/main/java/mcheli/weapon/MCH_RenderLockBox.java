package mcheli.weapon;

import mcheli.MCH_Camera;
import mcheli.MCH_I18n;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.gui.MCH_Gui;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

import java.util.List;

public class MCH_RenderLockBox extends W_Render {
    private static final java.nio.FloatBuffer modelview=org.lwjgl.BufferUtils.createFloatBuffer(16);
    private static final double[] eye=new double[3];

    public static void renderGuidanceHUD() {
        renderGuidanceHUD(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ, 1.0F);
    }

    public static void renderGuidanceHUD(double originX, double originY, double originZ, float partialTicks) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) return;
        MCH_EntityAircraft ac = null;
        if (player.ridingEntity instanceof MCH_EntityAircraft) {
            ac = (MCH_EntityAircraft) player.ridingEntity;
        } else if (player.ridingEntity instanceof MCH_EntitySeat) {
            ac = ((MCH_EntitySeat) player.ridingEntity).getParent();
        } else if (player.ridingEntity instanceof MCH_EntityUavStation) {
            ac = ((MCH_EntityUavStation) player.ridingEntity).getControlAircract();
        }
        if (ac == null) return;
        MCH_WeaponSet weapons = ac.getCurrentWeapon(player);
        if (weapons == null || weapons.getCurrentWeapon() == null) return;
        MCH_IGuidanceSystem guidanceSystem = weapons.getCurrentWeapon().getGuidanceSystem();
        if (guidanceSystem == null) {
            return;
        }

        if (guidanceSystem instanceof MCH_LaserGuidanceSystem) {
            MCH_LaserGuidanceSystem laser = (MCH_LaserGuidanceSystem) guidanceSystem;
            if (!laser.shouldDrawMarker(player)) return;
            boolean pending = !laser.targetConfirmed;
            boolean thermal = MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION;

            Vec3 vehiclePoint = laser.getGunnerTrackedPoint(player, partialTicks);
            double lockPosX = vehiclePoint == null ? laser.getLockPosX() : vehiclePoint.xCoord;
            double lockPosY = vehiclePoint == null ? laser.getLockPosY() : vehiclePoint.yCoord;
            double lockPosZ = vehiclePoint == null ? laser.getLockPosZ() : vehiclePoint.zCoord;

            double x = lockPosX - originX;
            double y = lockPosY - originY;
            double z = lockPosZ - originZ;
            modelview.clear();
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelview);
            if (!mcheli.render.MCH_MarkerProjection.eye(modelview, eye)) return;
            double dx = x - eye[0], dy = y - eye[1], dz = z - eye[2];
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

            // Keep the laser HUD inside vanilla's far plane while retaining the real range label.
            double scale = Math.min(1.0D, Math.max(16.0D,
                    Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16.0D - 16.0D)
                    / Math.max(0.001D, distance));

            boolean jammed = false;
            {
                double r = 6.0D;
                AxisAlignedBB aabb = AxisAlignedBB.getBoundingBox(lockPosX - r, lockPosY - r, lockPosZ - r, lockPosX + r, lockPosY + r, lockPosZ + r);
                List list = player.worldObj.getEntitiesWithinAABB(mcheli.aircraft.MCH_EntityAircraft.class, aabb);
                for (Object o : list) {
                    MCH_EntityAircraft veh = (MCH_EntityAircraft) o;
                    if (veh != null && veh.getAcInfo() != null && (veh.getAcInfo().hasPhotoelectricJammer || veh.isUsingFlareType(10))) {
                        jammed = true;
                        break;
                    }
                }
            }

            // Place the billboard in camera space from the same frame and origin as its projection.
            double viewX = (modelview.get(0) * dx + modelview.get(4) * dy + modelview.get(8) * dz) * scale;
            double viewY = (modelview.get(1) * dx + modelview.get(5) * dy + modelview.get(9) * dz) * scale;
            double viewZ = (modelview.get(2) * dx + modelview.get(6) * dy + modelview.get(10) * dz) * scale;
            if (viewZ >= 0.0D) return;

            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
                    | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT | GL11.GL_TEXTURE_BIT);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glTranslated(viewX, viewY, viewZ);
            GL11.glScaled(scale, scale, scale);
            GL11.glScalef(0.02666667F, -0.02666667F, 0.02666667F);
            GL11.glDisable(2896);
            GL11.glDepthMask(false);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glDisable(3553);
            GL11.glDisable(2929);
            GL11.glDisable(GL11.GL_FOG);

            int prevWidth = GL11.glGetInteger(2849);
            float minDistance = 50.0F;
            float size1 = 20.0F;
            float maxDistance = 300.0F;
            float maxSize = 100.0F;
            float size = size1 + (float) ((distance - minDistance) / (maxDistance - minDistance)) * (maxSize - size1);
            size = Math.max(size1, Math.min(maxSize, size));

            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawing(2);
            tessellator.setBrightness(240);

            // The captured world projection magnifies the box with the camera lens.
            GL11.glLineWidth((float) MCH_Gui.scaleFactor * 1.5F);
            if (thermal) {
                tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, pending ? 0.55F : 1.0F);
            } else if (pending) {
                tessellator.setColorRGBA_F(1.0F, 0.8F, 0.4F, 0.55F);
            } else if (jammed) {
                tessellator.setColorRGBA_F(1.0F, 0.0F, 0.0F, 1.0F);
            } else {
                tessellator.setColorRGBA_F(0.0F, 1.0F, 0.0F, 1.0F);
            }

            tessellator.addVertex(-size - 1.0F, -size, 0.0D);
            tessellator.addVertex(-size - 1.0F, size, 0.0D);
            tessellator.addVertex(size + 1.0F, size, 0.0D);
            tessellator.addVertex(size + 1.0F, -size, 0.0D);
            tessellator.draw();

            if (distance > 0) {
                FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
                {
                    GL11.glPushMatrix();
                    GL11.glTranslatef(0.0F, size + 1.0F, 0.0F);
                    float fontSize = 5.0F + (float) ((distance - 10.0D) / (300.0D - 10.0D)) * (40.0F - 5.0F);
                    fontSize = Math.max(5.0F, Math.min(40.0F, fontSize));
                    String text;
                    int color;
                    if (thermal) {
                        text = String.format("%.1fm", distance);
                        color = 0xffffff;
                    } else if (pending) {
                        text = "...";
                        color = 0xffcc66;
                    } else if (jammed) {
                        text = MCH_I18n.format("message.mcheli.jamming");
                        color = 0xff0000;
                    } else {
                        text = String.format("%.1fm", distance);
                        color = 0x00ff00;
                    }
                    GL11.glScalef(fontSize, fontSize, fontSize);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    fontRenderer.drawString(text, -fontRenderer.getStringWidth(text) / 2, 0, color, thermal);
                    GL11.glPopMatrix();
                }
            }

            GL11.glPopMatrix();
            GL11.glLineWidth((float) prevWidth);
            GL11.glEnable(3553);
            GL11.glDepthMask(true);
            GL11.glEnable(2896);
            GL11.glDisable(3042);
            GL11.glEnable(2929);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    @Override
    public void doRender(Entity entity, double posX, double posY, double posZ, float par8, float tickTime) {
        // The HUD overlay draws once, independently of this entity's chunk/frustum culling.
    }
}
