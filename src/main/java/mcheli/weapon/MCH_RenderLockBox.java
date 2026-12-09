package mcheli.weapon;

import mcheli.MCH_Camera;
import mcheli.MCH_I18n;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.render.MCH_MarkerProjection;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.List;

public class MCH_RenderLockBox extends W_Render {
    private static final float BOX_HALF_SIZE = 12.0F;
    private static final FloatBuffer modelview = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer projection = BufferUtils.createFloatBuffer(16);
    private static final double[] eye = new double[3];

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
        if (!(guidanceSystem instanceof MCH_LaserGuidanceSystem)) return;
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
        projection.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelview);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projection);
        Vec3 offset = MCH_MarkerProjection.screenOffset(modelview, projection, x, y, z);
        if (offset == null || !MCH_MarkerProjection.eye(modelview, eye)) return;

        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution screen = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        double halfWidth = screen.getScaledWidth_double() * 0.5D;
        double halfHeight = screen.getScaledHeight_double() * 0.5D;
        double screenX = offset.xCoord * halfWidth;
        double screenY = offset.yCoord * halfHeight;
        if (Math.abs(screenX) > halfWidth + BOX_HALF_SIZE || Math.abs(screenY) > halfHeight + BOX_HALF_SIZE) return;

        double dx = x - eye[0];
        double dy = y - eye[1];
        double dz = z - eye[2];
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean jammed = !thermal && !pending && isJammed(player, lockPosX, lockPosY, lockPosZ);
        int color = thermal ? 0xffffff : pending ? 0xffcc66 : jammed ? 0xff0000 : 0x00ff00;
        String label = !thermal && pending ? "..." : jammed ? MCH_I18n.format("message.mcheli.jamming")
            : String.format("%.1fm", distance);

        // Project only the designation point. Draw the box and its label in GUI pixels.
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(-halfWidth, halfWidth, halfHeight, -halfHeight, -1.0D, 1.0D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        try {
            GL11.glTranslated(screenX, screenY, 0.0D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glLineWidth(screen.getScaleFactor() * 1.5F);

            Tessellator tess = Tessellator.instance;
            tess.startDrawing(GL11.GL_LINE_LOOP);
            tess.setColorRGBA_I(color, pending ? 140 : 255);
            tess.addVertex(-BOX_HALF_SIZE, -BOX_HALF_SIZE, 0.0D);
            tess.addVertex(-BOX_HALF_SIZE, BOX_HALF_SIZE, 0.0D);
            tess.addVertex(BOX_HALF_SIZE, BOX_HALF_SIZE, 0.0D);
            tess.addVertex(BOX_HALF_SIZE, -BOX_HALF_SIZE, 0.0D);
            tess.draw();

            GL11.glEnable(GL11.GL_TEXTURE_2D);
            FontRenderer font = mc.fontRenderer;
            int textWidth = font.getStringWidth(label);
            int gap = (int) BOX_HALF_SIZE + 4;
            int labelX = screenX + gap + textWidth + 2 <= halfWidth ? gap : -gap - textWidth;
            font.drawString(label, labelX, -font.FONT_HEIGHT / 2, color, thermal);
        } finally {
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
        }
    }

    private static boolean isJammed(EntityClientPlayerMP player, double x, double y, double z) {
        double radius = 6.0D;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x - radius, y - radius, z - radius,
            x + radius, y + radius, z + radius);
        List<?> nearby = player.worldObj.getEntitiesWithinAABB(MCH_EntityAircraft.class, area);
        for (Object entity : nearby) {
            MCH_EntityAircraft aircraft = (MCH_EntityAircraft) entity;
            if (aircraft.getAcInfo() != null && (aircraft.getAcInfo().hasPhotoelectricJammer || aircraft.isUsingFlareType(10))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void doRender(Entity entity, double posX, double posY, double posZ, float par8, float tickTime) {
        // The HUD overlay draws once, independently of this entity's chunk/frustum culling.
    }
}
