package mcheli.parachute;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.MCH_MOD;
import mcheli.MCH_ModelManager;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.wrapper.W_Render;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.Random;

@SideOnly(Side.CLIENT)
public class MCH_RenderParachute extends W_Render {

    private static final ResourceLocation CARGO_TEXTURE = new ResourceLocation("mcheli", "textures/parachute2.png");
    public static final Random rand = new Random();


    public MCH_RenderParachute() {
        super.shadowSize = 0.5F;
    }

    public void doRender(Entity entity, double posX, double posY, double posZ, float par8, float tickTime) {
        if (entity instanceof MCH_EntityParachute) {
            MCH_EntityParachute parachute = (MCH_EntityParachute) entity;
            int type = parachute.getType();
            if (type == 3 && parachute.riddenByEntity instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft cargo = (MCH_EntityAircraft) parachute.riddenByEntity;
                // The vehicle draws the attached canopy in whichever pass owns its body.
                if (cargo.getAcInfo() != null && cargo.ridingEntity == parachute) return;
            }
            if (type > 0) {
                GL11.glPushMatrix();
                GL11.glEnable(2884);
                GL11.glTranslated(posX, posY, posZ);
                float prevYaw = entity.prevRotationYaw;
                if (entity.rotationYaw - prevYaw < -180.0F) {
                    prevYaw -= 360.0F;
                } else if (prevYaw - entity.rotationYaw < -180.0F) {
                    prevYaw += 360.0F;
                }

                float yaw = prevYaw + (entity.rotationYaw - prevYaw) * tickTime;
                GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
                GL11.glColor4f(0.75F, 0.75F, 0.75F, 1.0F);
                GL11.glEnable(3042);
                int srcBlend = GL11.glGetInteger(3041);
                int dstBlend = GL11.glGetInteger(3040);
                GL11.glBlendFunc(770, 771);
                MCH_Config var10000 = MCH_MOD.config;
                if (MCH_Config.SmoothShading.prmBool) {
                    GL11.glShadeModel(7425);
                }

                switch (type) {
                    case 1:
                        this.bindTexture("textures/parachute1.png");
                        MCH_ModelManager.render("parachute1");
                        break;
                    case 2:
                        this.bindTexture("textures/parachute2.png");
                        if (parachute.isOpenParachute()) {
                            MCH_ModelManager.renderPart("parachute2", "$parachute");
                        } else {
                            MCH_ModelManager.renderPart("parachute2", "$seat");
                        }
                        break;
                    case 3:
                        this.bindTexture("textures/parachute2.png");
                        MCH_ModelManager.renderPart("parachute2", "$parachute");
                }

                GL11.glBlendFunc(srcBlend, dstBlend);
                GL11.glDisable(3042);
                GL11.glShadeModel(7424);
                GL11.glPopMatrix();
            }
        }
    }

    public static float vehicleCanopyOffset(MCH_EntityAircraft aircraft, float snapshotOffset) {
        if (aircraft == null) return snapshotOffset;
        if (aircraft.ridingEntity != null) return MCH_EntityParachute.cargoCanopyOffset(aircraft);
        return aircraft.onGround ? Float.NaN : snapshotOffset;
    }

    public static void renderNativeVehicleCanopy(MCH_EntityAircraft aircraft, double x, double y, double z, float yaw) {
        MCH_EntityInfo contact = MCH_EntityInfoClientTracker.getEntityInfo(aircraft.getEntityId());
        float snapshotOffset = contact != null && !contact.destroyed && Float.isFinite(contact.cargoCanopyOffset)
                && aircraft.getUniqueID().equals(contact.aircraftUuid)
            ? contact.cargoCanopyOffset : Float.NaN;
        renderVehicleCanopy(x, y, z, yaw, vehicleCanopyOffset(aircraft, snapshotOffset));
    }

    public static void renderVehicleCanopy(double x, double y, double z, float yaw, float offset) {
        if (!Float.isFinite(offset)) return;
        double angle = Math.toRadians(yaw);
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            // Invert the mount offset used by updateRiderPosition to recover the canopy origin.
            GL11.glTranslated(x + Math.sin(angle) * 0.1D, y + offset, z - Math.cos(angle) * 0.1D);
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glColor4f(0.75F, 0.75F, 0.75F, 1.0F);
            GL11.glShadeModel(MCH_Config.SmoothShading.prmBool ? GL11.GL_SMOOTH : GL11.GL_FLAT);
            Minecraft.getMinecraft().getTextureManager().bindTexture(CARGO_TEXTURE);
            MCH_ModelManager.renderPart("parachute2", "$parachute");
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static double vehicleCanopyRadius(float offset) {
        if (!Float.isFinite(offset)) return 0.0D;
        W_ModelCustom model = MCH_ModelManager.get("parachute2");
        if (model == null || model.minX > model.maxX || model.minY > model.maxY || model.minZ > model.maxZ) return 0.0D;
        double x = Math.max(Math.abs(model.minX), Math.abs(model.maxX));
        double y = Math.max(Math.abs(model.minY), Math.abs(model.maxY));
        double z = Math.max(Math.abs(model.minZ), Math.abs(model.maxZ));
        double radius = Math.sqrt(x * x + y * y + z * z) + Math.abs(offset) + 0.1D;
        return Double.isFinite(radius) ? radius : 0.0D;
    }

    protected ResourceLocation getEntityTexture(Entity entity) {
        return W_Render.TEX_DEFAULT;
    }

}
