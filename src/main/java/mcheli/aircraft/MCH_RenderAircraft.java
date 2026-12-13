package mcheli.aircraft;

import mcheli.*;
import mcheli.flare.MCH_EntityChaff;
import mcheli.flare.MCH_EntityFlare;
import mcheli.gui.MCH_Gui;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.lweapon.MCH_ClientLightWeaponTickHandler;
import mcheli.multiplay.MCH_GuiTargetMarker;
import mcheli.parachute.MCH_RenderParachute;
import mcheli.plane.MCP_EntityPlane;
import mcheli.render.MCH_RadarDisplayTextureManager;
import mcheli.render.MCH_RenderFarVehicle;
import mcheli.render.MCH_RWRDisplayTextureManager;
import mcheli.render.MCH_TextureRenderUtil;
import mcheli.render.MCH_WGMapOcclusion;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_WheeledControlMath;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.vector.Vector3f;
import mcheli.weapon.MCH_EntityGuidanceSystem;
import mcheli.weapon.MCH_IGuidanceSystem;
import mcheli.weapon.MCH_WeaponAAMissile;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.*;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.*;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public abstract class MCH_RenderAircraft extends W_Render {

    public static boolean renderingEntity = false;
    public static IModelCustom debugModel = null;
    private static final Map<String, ResourceLocation> ADD_SIGN_TEXTURES = new HashMap<String, ResourceLocation>();
    private static final float ADD_SIGN_BASE_SIZE = 0.7F;

    public static Random rand = new Random();

    private static final ResourceLocation THERMAL_WHITE = new ResourceLocation(W_MOD.DOMAIN, "textures/test.png");

    private static boolean shouldRenderAsThermalTarget(MCH_EntityAircraft ac) {
        if (ac == null || MCH_Camera.currentCameraMode != MCH_Camera.MODE_THERMALVISION || mcheli.render.MCH_FMURThermal.isAvailable()) {
            return false;
        }
        Entity viewer = MCH_Lib.getClientPlayer();
        return viewer == null || MCH_EntityAircraft.getAircraft_RiddenOrControl(viewer) != ac;
    }

    public static boolean shouldSkipRender(Entity entity) {
        if (entity instanceof MCH_IEntityCanRideAircraft) {
            MCH_IEntityCanRideAircraft e = (MCH_IEntityCanRideAircraft) entity;
            if (e.isSkipNormalRender()) {
                return !renderingEntity;
            }
        } else if ((entity.getClass().toString().indexOf("flansmod.common.driveables.EntityPlane") > 0 || entity.getClass().toString().indexOf("flansmod.common.driveables.EntityVehicle") > 0) && entity.ridingEntity instanceof MCH_EntitySeat) {
            return !renderingEntity;
        }

        return false;
    }

    public static void renderLight(double x, double y, double z, float tickTime, MCH_EntityAircraft ac, MCH_AircraftInfo info) {
        if (ac.haveSearchLight()) {
            if (ac.isSearchLightON()) {
                Entity entity = ac.getEntityBySeatId(1);
                if (entity != null) {
                    ac.lastSearchLightYaw = entity.rotationYaw;
                    ac.lastSearchLightPitch = entity.rotationPitch;
                } else {
                    entity = ac.getEntityBySeatId(0);
                    if (entity != null) {
                        ac.lastSearchLightYaw = entity.rotationYaw;
                        ac.lastSearchLightPitch = entity.rotationPitch;
                    }
                }
                float yaw = ac.lastSearchLightYaw;
                float pitch = ac.lastSearchLightPitch;
                RenderHelper.disableStandardItemLighting();
                GL11.glDisable(3553);
                GL11.glShadeModel(7425);
                GL11.glEnable(3042);
                GL11.glBlendFunc(770, 1);
                GL11.glDisable(3008);
                GL11.glDisable(2884);
                GL11.glDepthMask(false);
                float rot = ac.prevRotYawWheel + (ac.rotYawWheel - ac.prevRotYawWheel) * tickTime;
                for (Object o : info.searchLights) {
                    MCH_AircraftInfo.SearchLight sl = (MCH_AircraftInfo.SearchLight) o;
                    GL11.glPushMatrix();
                    GL11.glTranslated(sl.pos.xCoord, sl.pos.yCoord, sl.pos.zCoord);
                    float height;
                    if (!sl.fixDir) {
                        GL11.glRotatef(yaw - ac.getRotYaw() + sl.yaw, 0.0F, -1.0F, 0.0F);
                        GL11.glRotatef(pitch + 90.0F - ac.getRotPitch() + sl.pitch, 1.0F, 0.0F, 0.0F);
                    } else {
                        height = 0.0F;
                        if (sl.steering) {
                            height = -rot * sl.stRot;
                        }

                        GL11.glRotatef(0.0F + sl.yaw + height, 0.0F, -1.0F, 0.0F);
                        GL11.glRotatef(90.0F + sl.pitch, 1.0F, 0.0F, 0.0F);
                    }
                    height = sl.height;
                    float width = sl.width / 2.0F;
                    Tessellator tessellator = Tessellator.instance;
                    tessellator.startDrawing(6);
                    tessellator.setColorRGBA_I(16777215 & sl.colorStart, sl.colorStart >> 24 & 255);
                    tessellator.addVertex(0.0D, 0.0D, 0.0D);
                    tessellator.setColorRGBA_I(16777215 & sl.colorEnd, sl.colorEnd >> 24 & 255);
                    for (int i = 0; i < 25; ++i) {
                        float angle = (float) (15.0D * (double) i / 180.0D * 3.141592653589793D);
                        tessellator.addVertex(MathHelper.sin(angle) * width, height, MathHelper.cos(angle) * width);
                    }
                    tessellator.draw();
                    GL11.glPopMatrix();
                }
                GL11.glDepthMask(true);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glEnable(3553);
                GL11.glEnable(3008);
                GL11.glBlendFunc(770, 771);
                RenderHelper.enableStandardItemLighting();
            }
        }
    }

    public static void Test_Material(int light, float a, float b, float c) {
        GL11.glMaterial(1032, light, setColorBuffer(a, b, c, 1.0F));
    }

    public static void Test_Light(int light, float a, float b, float c) {
        GL11.glLight(16384, light, setColorBuffer(a, b, c, 1.0F));
        GL11.glLight(16385, light, setColorBuffer(a, b, c, 1.0F));
    }

    public static void renderBody(IModelCustom model) {
        if (model != null) {
            if (model instanceof W_ModelCustom) {
                if (((W_ModelCustom) model).containsPart("$body")) {
                    renderCachedPart(model, "$body");
                } else if (!MCH_ModelDisplayListCache.renderAll(model)) {
                    model.renderAll();
                }
            } else if (!MCH_ModelDisplayListCache.renderAll(model)) {
                model.renderAll();
            }
        }

    }

    public static void renderPart(IModelCustom model, IModelCustom modelBody, String partName) {
        if (model != null) {
            if (!MCH_ModelDisplayListCache.renderAll(model)) {
                model.renderAll();
            }
        } else if (modelBody instanceof W_ModelCustom && ((W_ModelCustom) modelBody).containsPart("$" + partName)) {
            renderCachedPart(modelBody, "$" + partName);
        }

    }

    private static void renderCachedPart(IModelCustom model, String partName) {
        if (!MCH_ModelDisplayListCache.renderPart(model, partName)) {
            model.renderPart(partName);
        }
    }

    public static void clearModelDisplayListCache() {
        MCH_ModelDisplayListCache.clear();
    }

    public static void beginRenderFrame() {
        MCH_ModelDisplayListCache.beginFrame();
    }

    public static void renderLightHatch(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (!info.lightHatchList.isEmpty()) {
            float rot = ac.prevRotLightHatch + (ac.rotLightHatch - ac.prevRotLightHatch) * tickTime;
            for (Object o : info.lightHatchList) {
                MCH_AircraftInfo.Hatch t = (MCH_AircraftInfo.Hatch) o;
                GL11.glPushMatrix();
                GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
                GL11.glRotated(rot * t.maxRot, t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
                GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
                renderPart(t.model, info.model, t.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderSteeringWheel(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (!info.partSteeringWheel.isEmpty()) {
            float rot = ac.prevRotYawWheel + (ac.rotYawWheel - ac.prevRotYawWheel) * tickTime;
            for (Object o : info.partSteeringWheel) {
                MCH_AircraftInfo.PartWheel t = (MCH_AircraftInfo.PartWheel) o;
                GL11.glPushMatrix();
                GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
                GL11.glRotated(rot * t.rotDir, t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
                GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
                renderPart(t.model, info.model, t.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderWheel(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (!info.partWheel.isEmpty()) {
            float yaw = ac.prevRotYawWheel + (ac.rotYawWheel - ac.prevRotYawWheel) * tickTime;
            for (Object o : info.partWheel) {
                MCH_AircraftInfo.PartWheel t = (MCH_AircraftInfo.PartWheel) o;
                GL11.glPushMatrix();
                GL11.glTranslated(t.pos2.xCoord, t.pos2.yCoord, t.pos2.zCoord);
                GL11.glRotated(yaw * t.rotDir, t.rot.xCoord, t.rot.yCoord, t.rot.zCoord);
                GL11.glTranslated(-t.pos2.xCoord, -t.pos2.yCoord, -t.pos2.zCoord);
                GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
                GL11.glRotatef(ac.prevRotWheel + (ac.rotWheel - ac.prevRotWheel) * tickTime, 1.0F, 0.0F, 0.0F);
                GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
                renderPart(t.model, info.model, t.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderRotPart(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (ac.haveRotPart()) {
            for (int i = 0; i < ac.rotPartRotation.length; ++i) {
                float rot = ac.rotPartRotation[i];
                float prevRot = ac.prevRotPartRotation[i];
                if (prevRot > rot) {
                    rot += 360.0F;
                }
                rot = MCH_Lib.smooth(rot, prevRot, tickTime);
                MCH_AircraftInfo.RotPart h = (MCH_AircraftInfo.RotPart) info.partRotPart.get(i);
                GL11.glPushMatrix();
                GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
                GL11.glRotatef(rot, (float) h.rot.xCoord, (float) h.rot.yCoord, (float) h.rot.zCoord);
                GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
                renderPart(h.model, info.model, h.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderTurretRotPart(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (ac.haveTurretRotPart()) {
            for (int i = 0; i < ac.turretRotPartRotation.length; ++i) {
                float rot = ac.turretRotPartRotation[i];
                float prevRot = ac.prevTurretRotPartRotation[i];
                if (prevRot > rot) {
                    rot += 360.0F;
                }
                rot = MCH_Lib.smooth(rot, prevRot, tickTime);
                MCH_AircraftInfo.TurretRotPart trp = (MCH_AircraftInfo.TurretRotPart) info.partTurretRotPart.get(i);
                GL11.glPushMatrix();
                GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
                float turretYaw = getTurretRenderYaw(ac, tickTime);
                GL11.glRotatef(turretYaw, 0.0F, -1.0F, 0.0F);
                GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
                GL11.glTranslated(trp.pos.xCoord, trp.pos.yCoord, trp.pos.zCoord);
                GL11.glRotatef(rot, (float) trp.rot.xCoord, (float) trp.rot.yCoord, (float) trp.rot.zCoord);
                GL11.glTranslated(-trp.pos.xCoord, -trp.pos.yCoord, -trp.pos.zCoord);
                renderPart(trp.model, info.model, trp.modelName);
                GL11.glPopMatrix();
            }
        }
    }

    protected static boolean shouldHideFirstPersonParts(MCH_EntityAircraft aircraft) {
        if (!W_Lib.isFirstPerson()) return false;

        // F5 selects first person before the chase camera has finished returning to the cockpit.
        Entity view = Minecraft.getMinecraft().renderViewEntity;
        return !(view instanceof MCH_3rdCamera) || ((MCH_3rdCamera) view).entity != aircraft;
    }

    public static void renderWeapon(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        MCH_WeaponSet beforeWs = null;
        Entity e = ac.getRiddenByEntity();
        boolean hideFirstPersonParts = shouldHideFirstPersonParts(ac);
        int weaponIndex = 0;
        for (Object o : info.partWeapon) {
            MCH_AircraftInfo.PartWeapon w = (MCH_AircraftInfo.PartWeapon) o;
            MCH_WeaponSet ws = ac.getWeaponByName(w.name[0]);
            if (ws != beforeWs) {
                weaponIndex = 0;
                beforeWs = ws;
            }
            float rotYaw = 0.0F;
            float prevYaw = 0.0F;
            float rotPitch = 0.0F;
            float prevPitch = 0.0F;
            boolean rev_sign;
            int len$;
            if (w.hideGM && hideFirstPersonParts) {
                if (ws != null) {
                    rev_sign = false;
                    String[] i$1 = w.name;
                    int wc = i$1.length;

                    for (len$ = 0; len$ < wc; ++len$) {
                        String i$2 = i$1[len$];
                        if (W_Lib.isClientPlayer(ac.getWeaponUserByWeaponName(i$2))) {
                            rev_sign = true;
                            break;
                        }
                    }

                    if (rev_sign) {
                        continue;
                    }
                } else if (ac.isMountedEntity(MCH_Lib.getClientPlayer())) {
                    continue;
                }
            }

            GL11.glPushMatrix();
            float var22;
            if (w.turret) {
                GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
                var22 = getTurretRenderYaw(ac, tickTime);
                GL11.glRotatef(var22, 0.0F, -1.0F, 0.0F);
                GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
            }

            GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
            if (w.yaw) {
                if (ws != null) {
                    rotYaw = prevYaw = ws.getInterpolatedYaw(ac, tickTime) - ws.defaultRotationYaw;
                } else if (e != null) {
                    rotYaw = e.rotationYaw - ac.getRotYaw();
                    prevYaw = e.prevRotationYaw - ac.prevRotationYaw;
                } else {
                    rotYaw = ac.getLastRiderYaw() - ac.rotationYaw;
                    prevYaw = ac.prevLastRiderYaw - ac.prevRotationYaw;
                }

                if (rotYaw - prevYaw > 180.0F) {
                    prevYaw += 360.0F;
                } else if (rotYaw - prevYaw < -180.0F) {
                    prevYaw -= 360.0F;
                }

                GL11.glRotatef(prevYaw + (rotYaw - prevYaw) * tickTime, 0.0F, -1.0F, 0.0F);
            }

            if (w.turret) {
                var22 = getTurretRenderYaw(ac, tickTime);
                if (ws != null) {
                    var22 -= ws.rotationTurretYaw;
                }
                GL11.glRotatef(-var22, 0.0F, -1.0F, 0.0F);
            }

            rev_sign = false;
            float var23;
            if (ws != null && (int) ws.defaultRotationYaw != 0) {
                var23 = MathHelper.wrapAngleTo180_float(ws.defaultRotationYaw);
                rev_sign = var23 >= 45.0F && var23 <= 135.0F || var23 <= -45.0F && var23 >= -135.0F;
                GL11.glRotatef(-ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
            }

            if (w.pitch) {
                if (ws != null) {
                    rotPitch = ws.rotationPitch;
                    prevPitch = ws.prevRotationPitch;
                } else if (e != null) {
                    rotPitch = e.rotationPitch;
                    prevPitch = e.prevRotationPitch;
                } else {
                    rotPitch = ac.getLastRiderPitch();
                    prevPitch = ac.prevLastRiderPitch;
                }

                if (rev_sign) {
                    rotPitch = -rotPitch;
                    prevPitch = -prevPitch;
                }

                GL11.glRotatef(prevPitch + (rotPitch - prevPitch) * tickTime, 1.0F, 0.0F, 0.0F);
            }

            if (ws != null && w.recoilBuf != 0.0F) {
                MCH_WeaponSet.Recoil var24 = ws.recoilBuf[0];
                if (w.name.length > 1) {
                    String[] var25 = w.name;
                    len$ = var25.length;

                    for (int var29 = 0; var29 < len$; ++var29) {
                        String wnm = var25[var29];
                        MCH_WeaponSet tws = ac.getWeaponByName(wnm);
                        if (tws != null && tws.recoilBuf[0].recoilBuf > var24.recoilBuf) {
                            var24 = tws.recoilBuf[0];
                        }
                    }
                }

                float var26 = var24.prevRecoilBuf + (var24.recoilBuf - var24.prevRecoilBuf) * tickTime;
                GL11.glTranslated(0.0D, 0.0D, (double) (w.recoilBuf * var26));
            }

            if (ws != null) {
                GL11.glRotatef(ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
                if (w.rotBarrel) {
                    var23 = ws.prevRotBarrel + (ws.rotBarrel - ws.prevRotBarrel) * tickTime;
                    GL11.glRotatef(var23, (float) w.rot.xCoord, (float) w.rot.yCoord, (float) w.rot.zCoord);
                }
            }

            GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
            boolean hideByCooldown = w.isMissile && ac.isWeaponNotCooldown(ws, weaponIndex);
            boolean hideByAmmo = false;
            if (w.isMissile && ws != null) {
                hideByAmmo = weaponIndex >= ws.getAmmoNum();
            }
            if (!hideByCooldown && !hideByAmmo) {
                renderPart(w.model, info.model, w.modelName);
                for (Object object : w.child) {
                    MCH_AircraftInfo.PartWeaponChild var28 = (MCH_AircraftInfo.PartWeaponChild) object;
                    GL11.glPushMatrix();
                    renderWeaponChild(ac, info, var28, ws, e, tickTime);
                    GL11.glPopMatrix();
                }
            }

            GL11.glPopMatrix();
            ++weaponIndex;
        }

    }

    public static void renderERA(MCH_EntityAircraft ac, MCH_AircraftInfo info) {
        if (!(info.model instanceof W_ModelCustom)) {
            return;
        }
        W_ModelCustom bodyModel = (W_ModelCustom) info.model;
        int eraIndex = 0;
        for (MCH_BoundingBox bb : ac.extraBoundingBox) {
            if (!bb.isERA) {
                continue;
            }
            if (bb.eraActive) {
                String partName = "$ERA" + eraIndex;
                if (bodyModel.containsPart(partName)) {
                    bodyModel.renderPart(partName);
                }
            }
            eraIndex++;
        }
    }

    public static void renderWeaponChild(MCH_EntityAircraft ac, MCH_AircraftInfo info, MCH_AircraftInfo.PartWeaponChild w, MCH_WeaponSet ws, Entity e, float tickTime) {
        float rotYaw = 0.0F;
        float prevYaw = 0.0F;
        float rotPitch = 0.0F;
        float prevPitch = 0.0F;
        GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
        if (w.yaw) {
            if (ws != null) {
                rotYaw = prevYaw = ws.getInterpolatedYaw(ac, tickTime) - ws.defaultRotationYaw;
            } else if (e != null) {
                rotYaw = e.rotationYaw - ac.getRotYaw();
                prevYaw = e.prevRotationYaw - ac.prevRotationYaw;
            } else {
                rotYaw = ac.getLastRiderYaw() - ac.rotationYaw;
                prevYaw = ac.prevLastRiderYaw - ac.prevRotationYaw;
            }

            if (rotYaw - prevYaw > 180.0F) {
                prevYaw += 360.0F;
            } else if (rotYaw - prevYaw < -180.0F) {
                prevYaw -= 360.0F;
            }

            GL11.glRotatef(prevYaw + (rotYaw - prevYaw) * tickTime, 0.0F, -1.0F, 0.0F);
        }

        boolean rev_sign = false;
        if (ws != null && (int) ws.defaultRotationYaw != 0) {
            float r = MathHelper.wrapAngleTo180_float(ws.defaultRotationYaw);
            rev_sign = r >= 45.0F && r <= 135.0F || r <= -45.0F && r >= -135.0F;
            GL11.glRotatef(-ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
        }

        if (w.pitch) {
            if (ws != null) {
                rotPitch = ws.rotationPitch;
                prevPitch = ws.prevRotationPitch;
            } else if (e != null) {
                rotPitch = e.rotationPitch;
                prevPitch = e.prevRotationPitch;
            } else {
                rotPitch = ac.getLastRiderPitch();
                prevPitch = ac.prevLastRiderPitch;
            }

            if (rev_sign) {
                rotPitch = -rotPitch;
                prevPitch = -prevPitch;
            }

            GL11.glRotatef(prevPitch + (rotPitch - prevPitch) * tickTime, 1.0F, 0.0F, 0.0F);
        }

        if (ws != null && w.recoilBuf != 0.0F) {
            MCH_WeaponSet.Recoil var17 = ws.recoilBuf[0];
            if (w.name.length > 1) {
                String[] recoilBuf = w.name;
                int len$ = recoilBuf.length;

                for (String wnm : recoilBuf) {
                    MCH_WeaponSet tws = ac.getWeaponByName(wnm);
                    if (tws != null && tws.recoilBuf[0].recoilBuf > var17.recoilBuf) {
                        var17 = tws.recoilBuf[0];
                    }
                }
            }

            float var18 = var17.prevRecoilBuf + (var17.recoilBuf - var17.prevRecoilBuf) * tickTime;
            GL11.glTranslated(0.0D, 0.0D, (double) (-w.recoilBuf * var18));
        }

        if (ws != null) {
            GL11.glRotatef(ws.defaultRotationYaw, 0.0F, -1.0F, 0.0F);
        }

        GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
        renderPart(w.model, info.model, w.modelName);
    }

    public static void renderTrackRoller(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (!info.partTrackRoller.isEmpty()) {
            float[] rot = ac.rotTrackRoller;
            float[] prevRot = ac.prevRotTrackRoller;
            for (Object o : info.partTrackRoller) {
                MCH_AircraftInfo.TrackRoller t = (MCH_AircraftInfo.TrackRoller) o;
                GL11.glPushMatrix();
                GL11.glTranslated(t.pos.xCoord, t.pos.yCoord, t.pos.zCoord);
                GL11.glRotatef(prevRot[t.side] + (rot[t.side] - prevRot[t.side]) * tickTime, 1.0F, 0.0F, 0.0F);
                GL11.glTranslated(-t.pos.xCoord, -t.pos.yCoord, -t.pos.zCoord);
                renderPart(t.model, info.model, t.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderCrawlerTrack(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (!info.partCrawlerTrack.isEmpty()) {
            boolean testMode = MCH_Config.TestMode.prmBool;
            int prevWidth = testMode ? GL11.glGetInteger(2833) : 0;
            Tessellator tessellator = Tessellator.instance;
            for (Object o : info.partCrawlerTrack) {
                MCH_AircraftInfo.CrawlerTrack c = (MCH_AircraftInfo.CrawlerTrack) o;
                int L;
                if (testMode) {
                    GL11.glPointSize(c.len * 20.0F);
                    GL11.glDisable(3553);
                    GL11.glDisable(3042);
                    tessellator.startDrawing(0);

                    for (L = 0; L < c.cx.length; ++L) {
                        tessellator.setColorRGBA((int) (255.0F / (float) c.cx.length * (float) L), 80, 255 - (int) (255.0F / (float) c.cx.length * (float) L), 255);
                        tessellator.addVertex((double) c.z, c.cx[L], c.cy[L]);
                    }

                    tessellator.draw();
                }

                GL11.glEnable(3553);
                GL11.glEnable(3042);
                L = c.lp.size() - 1;
                double rc = ac != null ? (double) ac.rotCrawlerTrack[c.side] : 0.0D;
                double pc = ac != null ? (double) ac.prevRotCrawlerTrack[c.side] : 0.0D;

                for (int i = 0; i < L; ++i) {
                    MCH_AircraftInfo.CrawlerTrackPrm cp = (MCH_AircraftInfo.CrawlerTrackPrm) c.lp.get(i);
                    MCH_AircraftInfo.CrawlerTrackPrm np = (MCH_AircraftInfo.CrawlerTrackPrm) c.lp.get((i + 1) % L);
                    double x1 = (double) cp.x;
                    double x2 = (double) np.x;
                    double r1 = (double) cp.r;
                    double y1 = (double) cp.y;
                    double y2 = (double) np.y;
                    double r2 = (double) np.r;
                    if (r2 - r1 < -180.0D) {
                        r2 += 360.0D;
                    }

                    if (r2 - r1 > 180.0D) {
                        r2 -= 360.0D;
                    }

                    double sx = x1 + (x2 - x1) * rc;
                    double sy = y1 + (y2 - y1) * rc;
                    double sr = r1 + (r2 - r1) * rc;
                    double ex = x1 + (x2 - x1) * pc;
                    double ey = y1 + (y2 - y1) * pc;
                    double er = r1 + (r2 - r1) * pc;
                    double x = sx + (ex - sx) * pc;
                    double y = sy + (ey - sy) * pc;
                    double r = sr + (er - sr) * pc;
                    GL11.glPushMatrix();
                    GL11.glTranslated(0.0D, x, y);
                    GL11.glRotatef((float) r, -1.0F, 0.0F, 0.0F);
                    renderPart(c.model, info.model, c.modelName);
                    GL11.glPopMatrix();
                }
            }

            GL11.glEnable(3042);
            if (testMode) {
                GL11.glPointSize((float) prevWidth);
            }
        }
    }

    public static void renderHatch(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (info.haveHatch() && ac.partHatch != null) {
            float rot = ac.getHatchRotation();
            float prevRot = ac.getPrevHatchRotation();
            for (Object o : info.hatchList) {
                MCH_AircraftInfo.Hatch h = (MCH_AircraftInfo.Hatch) o;
                GL11.glPushMatrix();
                if (h.isSlide) {
                    float r = ac.partHatch.rotation / ac.partHatch.rotationMax;
                    float pr = ac.partHatch.prevRotation / ac.partHatch.rotationMax;
                    float f = pr + (r - pr) * tickTime;
                    GL11.glTranslated(h.pos.xCoord * (double) f, h.pos.yCoord * (double) f, h.pos.zCoord * (double) f);
                } else {
                    GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
                    GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * h.maxRotFactor, (float) h.rot.xCoord, (float) h.rot.yCoord, (float) h.rot.zCoord);
                    GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
                }
                renderPart(h.model, info.model, h.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderThrottle(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (info.havePartThrottle()) {
            float throttle = MCH_Lib.smooth((float) ac.getCurrentThrottle(), (float) ac.getPrevCurrentThrottle(), tickTime);
            for (Object o : info.partThrottle) {
                MCH_AircraftInfo.Throttle h = (MCH_AircraftInfo.Throttle) o;
                GL11.glPushMatrix();
                GL11.glTranslated(h.pos.xCoord, h.pos.yCoord, h.pos.zCoord);
                GL11.glRotatef(throttle * h.rot2, (float) h.rot.xCoord, (float) h.rot.yCoord, (float) h.rot.zCoord);
                GL11.glTranslated(-h.pos.xCoord, -h.pos.yCoord, -h.pos.zCoord);
                GL11.glTranslated(h.slide.xCoord * (double) throttle, h.slide.yCoord * (double) throttle, h.slide.zCoord * (double) throttle);
                renderPart(h.model, info.model, h.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderWeaponBay(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        for (int i = 0; i < info.partWeaponBay.size(); ++i) {
            MCH_AircraftInfo.WeaponBay w = (MCH_AircraftInfo.WeaponBay) info.partWeaponBay.get(i);
            MCH_EntityAircraft.WeaponBay ws = ac.weaponBays[i];
            GL11.glPushMatrix();
            if (w.isSlide) {
                float r = ws.rot / 90.0F;
                float pr = ws.prevRot / 90.0F;
                float f = pr + (r - pr) * tickTime;
                GL11.glTranslated(w.pos.xCoord * (double) f, w.pos.yCoord * (double) f, w.pos.zCoord * (double) f);
            } else {
                GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
                GL11.glRotatef((ws.prevRot + (ws.rot - ws.prevRot) * tickTime) * w.maxRotFactor, (float) w.rot.xCoord, (float) w.rot.yCoord, (float) w.rot.zCoord);
                GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
            }

            renderPart(w.model, info.model, w.modelName);
            GL11.glPopMatrix();
        }

    }

    public static float getTurretRenderYaw(MCH_EntityAircraft ac, float tickTime) {
        if (ac instanceof MCH_EntityTank) {
            float aim = W_Lib.isClientPlayer(ac.getRiddenByEntity()) && !ac.hasGroundTurret() ? ac.getLastRiderYaw()
                    : MCH_Lib.smoothRot(ac.getLastRiderYaw(), ac.prevLastRiderYaw, tickTime);
            return MCH_WheeledControlMath.relativeRenderYaw(0.0F, aim, ac.calcRotYaw(tickTime));
        }
        return MCH_Lib.smooth(ac.getLastRiderYaw() - ac.getRotYaw(), ac.prevLastRiderYaw - ac.prevRotationYaw, tickTime);
    }

    public static void renderTurretWeaponBay(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        for (int i = 0; i < info.partTurretWeaponBay.size(); ++i) {
            MCH_AircraftInfo.WeaponBay w = (MCH_AircraftInfo.WeaponBay) info.partTurretWeaponBay.get(i);
            MCH_EntityAircraft.WeaponBay ws = ac.turretWeaponBays[i];
            GL11.glPushMatrix();
            GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
            float riderYaw = getTurretRenderYaw(ac, tickTime);
            GL11.glRotatef(riderYaw, 0.0F, -1.0F, 0.0F);
            GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
            if (w.isSlide) {
                float r = ws.rot / 90.0F;
                float pr = ws.prevRot / 90.0F;
                float f = pr + (r - pr) * tickTime;
                GL11.glTranslated(w.pos.xCoord * (double) f, w.pos.yCoord * (double) f, w.pos.zCoord * (double) f);
            } else {
                GL11.glTranslated(w.pos.xCoord, w.pos.yCoord, w.pos.zCoord);
                GL11.glRotatef((ws.prevRot + (ws.rot - ws.prevRot) * tickTime) * w.maxRotFactor, (float) w.rot.xCoord, (float) w.rot.yCoord, (float) w.rot.zCoord);
                GL11.glTranslated(-w.pos.xCoord, -w.pos.yCoord, -w.pos.zCoord);
            }

            renderPart(w.model, info.model, w.modelName);
            GL11.glPopMatrix();
        }
    }

    public static void renderCamera(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (info.havePartCamera()) {
            float rotYaw = ac.camera.partRotationYaw;
            float prevRotYaw = ac.camera.prevPartRotationYaw;
            float rotPitch = ac.camera.partRotationPitch;
            float prevRotPitch = ac.camera.prevPartRotationPitch;
            float yaw = prevRotYaw + (rotYaw - prevRotYaw) * tickTime - ac.getRotYaw();
            float pitch = prevRotPitch + (rotPitch - prevRotPitch) * tickTime - ac.getRotPitch();
            for (Object o : info.cameraList) {
                MCH_AircraftInfo.Camera c = (MCH_AircraftInfo.Camera) o;
                GL11.glPushMatrix();
                GL11.glTranslated(c.pos.xCoord, c.pos.yCoord, c.pos.zCoord);
                if (c.yawSync) {
                    GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
                }
                if (c.pitchSync) {
                    GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
                }
                GL11.glTranslated(-c.pos.xCoord, -c.pos.yCoord, -c.pos.zCoord);
                renderPart(c.model, info.model, c.modelName);
                GL11.glPopMatrix();
            }

        }
    }

    public static void renderCanopy(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (info.haveCanopy() && ac.partCanopy != null) {
            float rot = ac.getCanopyRotation();
            float prevRot = ac.getPrevCanopyRotation();
            for (Object o : info.canopyList) {
                MCH_AircraftInfo.Canopy c = (MCH_AircraftInfo.Canopy) o;
                GL11.glPushMatrix();
                if (c.isSlide) {
                    float r = ac.partCanopy.rotation / ac.partCanopy.rotationMax;
                    float pr = ac.partCanopy.prevRotation / ac.partCanopy.rotationMax;
                    float f = pr + (r - pr) * tickTime;
                    GL11.glTranslated(c.pos.xCoord * (double) f, c.pos.yCoord * (double) f, c.pos.zCoord * (double) f);
                } else {
                    GL11.glTranslated(c.pos.xCoord, c.pos.yCoord, c.pos.zCoord);
                    GL11.glRotatef((prevRot + (rot - prevRot) * tickTime) * c.maxRotFactor, (float) c.rot.xCoord, (float) c.rot.yCoord, (float) c.rot.zCoord);
                    GL11.glTranslated(-c.pos.xCoord, -c.pos.yCoord, -c.pos.zCoord);
                }
                renderPart(c.model, info.model, c.modelName);
                GL11.glPopMatrix();
            }
        }

    }

    public static void renderLandingGear(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (info.haveLandingGear() && ac.partLandingGear != null) {
            renderLandingGear(info, ac.getLandingGearRotation(), ac.getPrevLandingGearRotation(), tickTime);
        }
    }

    public static void renderLandingGear(MCH_AircraftInfo info, float rot, float prevRot, float tickTime) {
        if (info.haveLandingGear()) {
            float revR = 90.0F - rot;
            float revPr = 90.0F - prevRot;
            float rot1 = prevRot + (rot - prevRot) * tickTime;
            float rot1Rev = revPr + (revR - revPr) * tickTime;
            float rotHatch = 90.0F * MathHelper.sin(rot1 * 2.0F * 3.1415927F / 180.0F) * 3.0F;
            if (rotHatch > 90.0F) {
                rotHatch = 90.0F;
            }
            for (Object o : info.landingGear) {
                MCH_AircraftInfo.LandingGear n = (MCH_AircraftInfo.LandingGear) o;
                boolean render = true;
                GL11.glPushMatrix();
                GL11.glTranslated(n.pos.xCoord, n.pos.yCoord, n.pos.zCoord);
                if (n.scale) {
                    float scale = 1.0F - rot1 / 90.0F;
                    if (scale <= 0.001F) {
                        render = false;
                    } else {
                        GL11.glScalef(scale, scale, scale);
                    }
                } else if (!n.reverse) {
                    if (!n.hatch) {
                        GL11.glRotatef(rot1 * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
                    } else {
                        GL11.glRotatef(rotHatch * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
                    }
                } else {
                    GL11.glRotatef(rot1Rev * n.maxRotFactor, (float) n.rot.xCoord, (float) n.rot.yCoord, (float) n.rot.zCoord);
                }

                if (!n.scale && n.enableRot2) {
                    if (!n.reverse) {
                        GL11.glRotatef(rot1 * n.maxRotFactor2, (float) n.rot2.xCoord, (float) n.rot2.yCoord, (float) n.rot2.zCoord);
                    } else {
                        GL11.glRotatef(rot1Rev * n.maxRotFactor2, (float) n.rot2.xCoord, (float) n.rot2.yCoord, (float) n.rot2.zCoord);
                    }
                }

                GL11.glTranslated(-n.pos.xCoord, -n.pos.yCoord, -n.pos.zCoord);
                if (n.slide != null) {
                    float f = rot / 90.0F;
                    if (n.reverse) {
                        f = 1.0F - f;
                    }

                    GL11.glTranslated((double) f * n.slide.xCoord, (double) f * n.slide.yCoord, (double) f * n.slide.zCoord);
                }

                if (render) {
                    renderPart(n.model, info.model, n.modelName);
                }
                GL11.glPopMatrix();
            }
        }

    }

    public static void renderEntityMarker(Entity entity) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player != null) {
            if (!W_Entity.isEqual(player, entity)) {
                MCH_EntityAircraft ac = null; //玩家乘坐的实体
                if (player.ridingEntity instanceof MCH_EntityAircraft) {
                    ac = (MCH_EntityAircraft) player.ridingEntity;
                } else if (player.ridingEntity instanceof MCH_EntitySeat) {
                    ac = ((MCH_EntitySeat) player.ridingEntity).getParent();
                } else if (player.ridingEntity instanceof MCH_EntityUavStation) {
                    ac = ((MCH_EntityUavStation) player.ridingEntity).getControlAircract();
                }

                if (ac != null) {
                    if (!W_Entity.isEqual(ac, entity)) {
                        MCH_WeaponSet weaponSet = ac.getCurrentWeapon(player);
                        MCH_WeaponBase weapon = weaponSet != null ? weaponSet.getCurrentWeapon() : null;
                        if (weapon == null) {
                            return;
                        }
                        if (weapon instanceof MCH_WeaponAAMissile
                            && ((MCH_WeaponAAMissile)weapon).isPureHeatSeeker()) {
                            return;
                        }
                        MCH_WeaponInfo wi = weapon.getInfo();
                        // The Puma Spike LR already has a seeker cue in the shared vehicle HUD.
                        if (wi != null && "iragm_puma_spikelr".equalsIgnoreCase(wi.name)
                            && ac.getAcInfo() != null && "puma".equalsIgnoreCase(ac.getAcInfo().name)) {
                            return;
                        }
                        MCH_IGuidanceSystem guidanceSystem = weapon.getGuidanceSystem();
                        if (guidanceSystem == null) {
                            return;
                        }

                        if (guidanceSystem instanceof MCH_EntityGuidanceSystem) {
                            MCH_EntityGuidanceSystem gs = (MCH_EntityGuidanceSystem) guidanceSystem;
                            // 检查当前武器是否有引导系统，并且该引导系统是否能锁定目标实体
                            if (gs.canLockEntity(entity)) {
                                RenderManager rm = RenderManager.instance;
                                // 计算目标实体与玩家之间的平方距离
                                double dist = entity.getDistanceSqToEntity(rm.livingPlayer);
                                double distance = Math.sqrt(dist);
                                if (wi != null && ac.getAcInfo() != null
                                    && (ac.getAcInfo().enableBVR || isGroundRadarTarget(ac.getAcInfo(), entity))) {
                                    return;
                                }
                                double bvrDisplayMaxRange = 4096.0D;
                                if (ac.getAcInfo() != null && ac.getAcInfo().radarMaxTargetRange > 0.0F) {
                                    bvrDisplayMaxRange = Math.min(4096.0D, ac.getAcInfo().radarMaxTargetRange);
                                }
                                if (distance > bvrDisplayMaxRange) {
                                    return;
                                }
//                     if(entity instanceof MCH_EntityFlare) {
//                        long worldTime = Minecraft.getMinecraft().theWorld.getTotalWorldTime();
//                        float blinkBaseFrequency = 1.0F; // 基本闪烁频率（每秒闪烁一次）
//                        float randomFrequencyFactor = 0.5F + rand.nextFloat() * 0.5F; // 随机频率范围 [0.5, 1.0]
//                        float blinkFrequency = blinkBaseFrequency * randomFrequencyFactor;
//                        float sinValue = (float) Math.sin(worldTime * blinkFrequency * Math.PI * 2.0F); // 正弦波函数
//                        boolean isFlareVisible = sinValue > 0.0F; // 通过正弦波的值来决定是否显示框
//                        if(!isFlareVisible) return;
//                     }
                                Vec3 src = Vec3.createVectorHelper(RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ);
                                Vec3 dst = Vec3.createVectorHelper(entity.posX, entity.posY, entity.posZ);
                                MovingObjectPosition mop = player.worldObj.rayTraceBlocks(src, dst, true);
                                if (mop != null && mop.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                                    return;
                                }

                                // 计算实体相对于玩家的坐标偏移
                                double x = entity.posX - RenderManager.renderPosX;
                                double y = entity.posY - RenderManager.renderPosY;
                                double z = entity.posZ - RenderManager.renderPosZ;

                                // 与BVR框保持同一显示距离上限（min(4096, radarMaxTargetRange)）
                                if (dist < bvrDisplayMaxRange * bvrDisplayMaxRange) {
                                    float scl = 0.02666667F; // 缩放因子
                                    boolean lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
                                    boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
                                    boolean textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
                                    boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
                                    boolean depthWriteEnabled = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
                                    int srcBlend = GL11.glGetInteger(GL11.GL_BLEND_SRC);
                                    int dstBlend = GL11.glGetInteger(GL11.GL_BLEND_DST);
                                    int srcAlphaBlend = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
                                    int dstAlphaBlend = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
                                    float previousLineWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
                                    float brightnessX = OpenGlHelper.lastBrightnessX;
                                    float brightnessY = OpenGlHelper.lastBrightnessY;
                                    GL11.glPushMatrix();
                                    // 进行位置变换，将目标实体渲染到玩家视角中
                                    GL11.glTranslatef((float) x, (float) y + entity.height + 2F, (float) z);
                                    GL11.glNormal3f(0.0F, 1.0F, 0.0F);
                                    GL11.glRotatef(-rm.playerViewY, 0.0F, 1.0F, 0.0F);
                                    GL11.glRotatef(rm.playerViewX, 1.0F, 0.0F, 0.0F);
                                    GL11.glScalef(-0.02666667F, -0.02666667F, 0.02666667F);
                                    GL11.glTranslatef(0.0F, 9.374999F, 0.0F); // 上移一些偏移量

                                    GL11.glDisable(2896); // 禁用深度测试
                                    GL11.glDepthMask(false); // 禁用深度写入
                                    GL11.glEnable(3042); // 启用混合
                                    GL11.glBlendFunc(770, 771); // 设置混合模式
                                    GL11.glDisable(3553); // 禁用纹理
                                    GL11.glDisable(2929 /* GL_DEPTH_TEST */);

                                    // 获取绘制前的屏幕宽度
                                    // 设置目标实体大小（根据实体的宽度和高度进行调整）
                                    float size1 = Math.max(entity.width, entity.height) * 20.0F;
                                    if (entity instanceof MCH_EntityAircraft
                                        || entity instanceof MCH_EntityFlare
                                        || entity instanceof MCH_EntityChaff) {
                                        size1 *= 2.0F; // 飞机类型实体大小加倍
                                    }
                                    float size = size1 + (float) ((distance - 10.0D) / (300.0D - 10.0D)) * (300.0F - size1);
                                    // 确保字体大小在size1和100之间
                                    size = Math.max(size1, Math.min(300.0F, size));

                                    // 创建Tessellator对象，用于绘制图形
                                    Tessellator tessellator = Tessellator.instance;
                                    tessellator.startDrawing(2); // 开始绘制线条
                                    tessellator.setBrightness(240); // 设置亮度

                                    Vector3f playerVelocity = new Vector3f(ac.motionX, ac.motionY, ac.motionZ);  // 玩家机体的速度向量
                                    Vector3f targetVelocity = new Vector3f(entity.motionX, entity.motionY, entity.motionZ);  // 目标机体的速度向量
                                    float angleInDegrees = 0;
                                    if (playerVelocity.length() > 0.001 && targetVelocity.length() > 0.001) {
                                        // 计算两个向量的点积
                                        float dotProduct = Vector3f.dot(playerVelocity, targetVelocity);
                                        // 计算两个向量的长度
                                        float playerSpeed = playerVelocity.length();
                                        float targetSpeed = targetVelocity.length();
                                        // 计算夹角的余弦值
                                        float cosAngle = dotProduct / (playerSpeed * targetSpeed);
                                        // 确保夹角余弦值在合法范围内 [-1, 1]，避免浮动导致的异常值
                                        cosAngle = Math.max(-1.0f, Math.min(1.0f, cosAngle));
                                        // 计算夹角（弧度）
                                        float angle = (float) Math.acos(cosAngle);
                                        // 如果夹角大于90度，将其转换为锐角（90度以内）
                                        if (angle > Math.PI / 2) {
                                            angle = (float) (Math.PI - angle);  // 转换为锐角
                                        }
                                        // 将角度转化为度数（可选）
                                        angleInDegrees = (float) Math.toDegrees(angle);
                                    }

                                    // 检查当前是否锁定了目标实体
                                    boolean isLockEntity = gs.isLockingEntity(entity);
                                    float alpha = 1.0F;
                                    if (angleInDegrees > ac.getCurrentWeapon(player).getCurrentWeapon().getInfo().pdHDNMaxDegree) {
                                        //alpha = 0.4F * (float) (Math.sin(System.currentTimeMillis() * 1000) * MCH_ClientCommonTickHandler.smoothing + 1.0F);
                                        alpha = 0.2F;
                                    }
                                    if (distance > ac.getCurrentWeapon(player).getCurrentWeapon().getInfo().maxLockOnRange) {
                                        alpha = 0.2F;
                                    }

                                    if (isLockEntity) {
                                        GL11.glLineWidth((float) MCH_Gui.scaleFactor * 2.5F); // 设置线宽
                                        tessellator.setColorRGBA_F(1.0F, 0.0F, 0.0F, alpha); // 锁定状态下显示红色
                                    } else {
                                        GL11.glLineWidth((float) MCH_Gui.scaleFactor * 1.5F); // 设置线宽
                                        tessellator.setColorRGBA_F(0.0F, 1.0F, 0.0F, alpha); // 绿色
                                    }
                                    int color = 0x00ff00;
                                    if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION && !mcheli.render.MCH_FMURThermal.isAvailable()) {
                                        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                                        GL11.glColor4f(1.0F, 0.0F, 1.0F, 1.0F);
                                        tessellator.setColorRGBA_F(1.0F, 0.0F, 1.0F, 1.0F);
                                        color = 0xff00ff;
                                    }
                                    // 绘制矩形框，表示锁定范围
                                    tessellator.addVertex(-size - 1.0F, 0.0D, 0.0D);
                                    tessellator.addVertex(-size - 1.0F, size * 2.0F, 0.0D);
                                    tessellator.addVertex(size + 1.0F, size * 2.0F, 0.0D);
                                    tessellator.addVertex(size + 1.0F, 0.0D, 0.0D);
                                    tessellator.draw(); // 绘制线条

                                    // 获取距离并绘制文字
                                    String distanceText = String.format("%d", (int) distance); // 格式化为一位小数

                                    // 获取 FontRenderer 对象并设置颜色为绿色
                                    FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
                                    {
                                        GL11.glPushMatrix();
                                        GL11.glTranslatef(0.0F, size * 2.0F + 1.0F, 0.0F); // 将文本放置在矩形框的下方
                                        float fontSize = 5.0F + (float) ((distance - 10.0D) / (300.0D - 10.0D)) * (40.0F - 5.0F);
                                        // 确保字体大小在5和40之间
                                        fontSize = Math.max(5.0F, Math.min(40.0F, fontSize));
                                        GL11.glScalef(fontSize, fontSize, fontSize);
                                        // 绘制绿色文字，显示与目标的距离
                                        String text = "";
                                        if (gs.isHeatSeekerMissile) {
                                            text = "";
                                        } else if (gs.isRadarMissile) {
                                            if (entity instanceof MCH_EntityAircraft) {
                                                MCH_EntityAircraft entityAircraft = (MCH_EntityAircraft) entity;
                                                text = entityAircraft.getNameOnOtherRadar(ac);
                                            } else {
                                                text = "?";
                                            }
                                        }
                                        text += " " + distanceText;

//                              if(ac instanceof MCP_EntityPlane && entity instanceof MCP_EntityPlane && angleInDegrees != 0) {
//                                 // 将角度值作为文本输出
//                                 String angleText = String.format("%.1f", angleInDegrees);  // 保留一位小数
//                                 text += " " + angleText;
//                              }

                                        fontRenderer.drawString(text, -fontRenderer.getStringWidth(text) / 2, 0, color);

                                        GL11.glPopMatrix();
                                    }
                                    // 如果实体是无人机且当前视角是第一人称视角，并且目标实体被锁定，则绘制连接线
                                    if (!ac.isUAV() && isLockEntity && Minecraft.getMinecraft().gameSettings.thirdPersonView == 0) {
                                        GL11.glPushMatrix();
                                        tessellator.startDrawing(1); // 绘制点到点的连线
                                        GL11.glLineWidth(1.0F);
                                        tessellator.setColorRGBA_F(1.0F, 0.0F, 0.0F, 1.0F); // 设置颜色为红色
                                        // 连接线从实体的中心到飞机的上一个位置
                                        tessellator.addVertex(x, y + (double) (entity.height / 2.0F), z);
                                        tessellator.addVertex(ac.lastTickPosX - RenderManager.renderPosX, ac.lastTickPosY - RenderManager.renderPosY - 1.0D, ac.lastTickPosZ - RenderManager.renderPosZ);
                                        tessellator.setBrightness(240); // 设置亮度
                                        tessellator.draw(); // 绘制线条
                                        GL11.glPopMatrix(); // 恢复矩阵状态
                                    }

                                    // 恢复之前的线宽，启用纹理，恢复深度写入和深度测试
                                    GL11.glLineWidth(previousLineWidth);
                                    if (textureEnabled) GL11.glEnable(GL11.GL_TEXTURE_2D);
                                    else GL11.glDisable(GL11.GL_TEXTURE_2D);
                                    GL11.glDepthMask(depthWriteEnabled);
                                    if (lightingEnabled) GL11.glEnable(GL11.GL_LIGHTING);
                                    else GL11.glDisable(GL11.GL_LIGHTING);
                                    if (blendEnabled) GL11.glEnable(GL11.GL_BLEND);
                                    else GL11.glDisable(GL11.GL_BLEND);
                                    OpenGlHelper.glBlendFunc(srcBlend, dstBlend, srcAlphaBlend, dstAlphaBlend);
                                    if (depthEnabled) GL11.glEnable(GL11.GL_DEPTH_TEST);
                                    else GL11.glDisable(GL11.GL_DEPTH_TEST);
                                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightnessX, brightnessY);
                                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F); // 恢复默认颜色
                                    GL11.glPopMatrix();
                                }
                            }
                        }


                    }
                }
            }
        }
    }

    public static void renderStaticModel(IModelCustom model) {
        if (model != null && !MCH_ModelDisplayListCache.renderAll(model)) {
            model.renderAll();
        }
    }

    private static boolean isGroundRadarTarget(MCH_AircraftInfo info, Entity target) {
        if (info == null || info.radarSearchType == null
            || !(target instanceof MCH_EntityTank || target instanceof MCH_EntityVehicle)) {
            return false;
        }
        return "GMTI_SRC".equalsIgnoreCase(info.radarSearchType)
            || "GMTI_TWS".equalsIgnoreCase(info.radarSearchType)
            || "MULTI_SRC".equalsIgnoreCase(info.radarSearchType)
            || "MULTI_TWS".equalsIgnoreCase(info.radarSearchType);
    }

    public static void renderRope(MCH_EntityAircraft ac, MCH_AircraftInfo info, double x, double y, double z, float tickTime) {
        GL11.glPushMatrix();
        Tessellator tessellator = Tessellator.instance;
        if (ac.isRepelling()) {
            GL11.glDisable(3553);
            GL11.glDisable(2896);

            for (int i = 0; i < info.repellingHooks.size(); ++i) {
                tessellator.startDrawing(3);
                tessellator.setColorOpaque_I(0);
                tessellator.addVertex(((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.xCoord, ((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.yCoord, ((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.zCoord);
                tessellator.addVertex(((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.xCoord, ((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.yCoord + (double) ac.ropesLength, ((MCH_AircraftInfo.RepellingHook) info.repellingHooks.get(i)).pos.zCoord);
                tessellator.draw();
            }

            GL11.glEnable(2896);
            GL11.glEnable(3553);
        }

        GL11.glPopMatrix();
    }

    public void doRender(Entity entity, double posX, double posY, double posZ, float par8, float tickTime) {


        MCH_EntityAircraft ac = (MCH_EntityAircraft) entity;
        if (MCH_EntityInfoClientTracker.shouldSuppressAircraftRender(ac)) return;
        //this will fire like constantly so yay emoji
        //if(ac.getAcInfo() != null) {
        //   ac.getAcInfo().reload();
        //   ac.changeType(ac.getAcInfo().name);
        //   ac.onAcInfoReloaded();
        //}
        MCH_AircraftInfo info = ac.getAcInfo();
        if (info != null) {
            boolean skipNormalRender = shouldSkipRender(entity);
            // A carried aircraft is drawn recursively by its parent. The unified pass skips it
            // outside that recursion, so the nested call must retain normal model ownership.
            boolean nestedCarriedRender = renderingEntity && ac.isSkipNormalRender();
            boolean externalOwner=mcheli.lod.MCH_ExternalVehicleRenderer.ownsLegacy();
            boolean farRenderOwnsModel = externalOwner?mcheli.lod.MCH_ExternalVehicleRenderer.replaceNative(ac)
                :MCH_RenderFarVehicle.usesUnifiedRender(ac) && !nestedCarriedRender;
            if (!skipNormalRender && !farRenderOwnsModel) {
                boolean terrainSuppressed = !externalOwner && !nestedCarriedRender
                    && MCH_WGMapOcclusion.shouldSuppressAircraft(ac, tickTime);
                if (terrainSuppressed) return;
            }
            GL11.glPushMatrix();
            float yaw = this.calcRot(ac.getRotYaw(), ac.prevRotationYaw, tickTime);
            float pitch = ac.calcRotPitch(tickTime);
            float roll = this.calcRot(ac.getRotRoll(), ac.prevRotationRoll, tickTime);
            if (MCH_Config.EnableModEntityRender.prmBool) {
                this.renderRiddenEntity(ac, tickTime, yaw, pitch + info.entityPitch, roll + info.entityRoll, info.entityWidth, info.entityHeight);
            }

            if (!skipNormalRender && !farRenderOwnsModel) {
                this.setCommonRenderParam(info.smoothShading, ac.getBrightnessForRender(tickTime));
                if (ac.isDestroyed()) {
                    GL11.glColor4f(0.15F, 0.15F, 0.15F, 1.0F);
                } else {
                    //GL11.glColor4f(0.75F, 0.75F, 0.75F, 1.0F);
                    GL11.glColor4f(1F, 1F, 1F, 1.0F);
                }

                if (shouldRenderAsThermalTarget(ac)) {
                    RenderHelper.disableStandardItemLighting();
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                    GL11.glColor4f(1.0F, 0.0F, 1.0F, 1.0F);
                }

                if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_NIGHTVISION) {
                    GL11.glColor4f(10F, 10F, 0.2F, 1.0F);
                }

                if (ac.ironCurtainRunningTick > 0) {
                    float actualFactor = ac.ironCurtainLastFactor +
                        (ac.ironCurtainCurrentFactor - ac.ironCurtainLastFactor) *
                            (float) Math.sin(MCH_ClientEventHook.smoothing * Math.PI / 2);
                    GL11.glColor4f(0.8F * actualFactor, 0.4F * actualFactor, 0.4F * actualFactor, 1.0F);
                }

                this.renderAircraft(ac, posX, posY, posZ, yaw, pitch, roll, tickTime);
                this.renderCommonPart(ac, info, posX, posY, posZ, tickTime);
                MCH_RenderParachute.renderNativeVehicleCanopy(ac, posX, posY, posZ, yaw);
                renderLight(posX, posY, posZ, tickTime, ac, info);
                this.restoreCommonRenderParam();
                if(externalOwner) mcheli.lod.MCH_ExternalVehicleRenderer.observedNative(ac);
            }

            GL11.glPopMatrix();
            MCH_GuiTargetMarker.addMarkEntityPos(1, entity, posX, posY + (double) info.markerHeight, posZ);
            this.addMountedGunnerMarkers(ac, tickTime);
            MCH_ClientLightWeaponTickHandler.markEntity(entity, posX, posY, posZ);
            renderEntityMarker(ac);
            this.renderAddSigns(ac, info, posX, posY, posZ, tickTime);
        }

    }

    private void renderAddSigns(MCH_EntityAircraft ac, MCH_AircraftInfo info, double posX, double posY, double posZ, float tickTime) {
        if (info.signMarkers == null || info.signMarkers.isEmpty())
            return;
        float yaw = this.calcRot(ac.getRotYaw(), ac.prevRotationYaw, tickTime);
        float pitch = ac.calcRotPitch(tickTime);
        float roll = this.calcRot(ac.getRotRoll(), ac.prevRotationRoll, tickTime);
        float hpRatio = ac.getMaxHP() > 0 ? MathHelper.clamp_float((float)ac.getHP() / (float)ac.getMaxHP(), 0.0F, 1.0F) : 1.0F;
        float lostRatio = 1.0F - hpRatio;
        Tessellator tessellator = Tessellator.instance;
        for (Object o : info.signMarkers) {
            MCH_AircraftInfo.SignMarker sign = (MCH_AircraftInfo.SignMarker)o;
            Vec3 rotated = MCH_Lib.RotVec3(sign.pos, -yaw, -pitch, -roll);
            GL11.glPushMatrix();
            GL11.glTranslated(posX + rotated.xCoord, posY + rotated.yCoord, posZ + rotated.zCoord);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1.0F, 0.0F, 0.0F);
            float drawSize = ADD_SIGN_BASE_SIZE * sign.size;
            if (!sign.perspectiveScale) {
                double dx = posX + rotated.xCoord;
                double dy = posY + rotated.yCoord;
                double dz = posZ + rotated.zCoord;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                ScaledResolution sc = new ScaledResolution(Minecraft.getMinecraft(), Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
                double fovRad = Math.toRadians(Minecraft.getMinecraft().gameSettings.fovSetting);
                float unitPerPixel = (float)((2.0D * Math.max(dist, 1.0D) * Math.tan(fovRad * 0.5D)) / sc.getScaledHeight_double());
                float targetPixels = 64.0F * drawSize;
                drawSize = unitPerPixel * targetPixels;
            }
            GL11.glScalef(-drawSize, -drawSize, drawSize);
            boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            if (cullEnabled) {
                GL11.glDisable(GL11.GL_CULL_FACE);
            }
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            this.bindTexture(getAddSignTexture(sign.signName));
            double startDeg = -90.0D;
            double lostSweepDeg = 360.0D * lostRatio;
            double hpSweepDeg = 360.0D - lostSweepDeg;
            if (hpSweepDeg > 0.001D) {
                GL11.glColor4f(1.0F, 0.0F, 0.0F, 1.0F);
                drawSignSector(tessellator, startDeg + lostSweepDeg, hpSweepDeg, 0.0D);
            }
            if (lostSweepDeg > 0.001D) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.55F);
                drawSignSector(tessellator, startDeg, lostSweepDeg, 0.01D);
            }
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LIGHTING);
            if (cullEnabled) {
                GL11.glEnable(GL11.GL_CULL_FACE);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    private void drawSignSector(Tessellator tessellator, double startDeg, double sweepDeg, double z) {
        int segments = Math.max(8, (int)(Math.abs(sweepDeg) / 5.0D));
        tessellator.startDrawing(6);
        tessellator.addVertexWithUV(0.0D, 0.0D, z, 0.5D, 0.5D);
        for (int i = 0; i <= segments; ++i) {
            double a = Math.toRadians(startDeg + sweepDeg * (double)i / (double)segments);
            double px = Math.cos(a) * 0.5D;
            double py = Math.sin(a) * 0.5D;
            tessellator.addVertexWithUV(px, py, z, px + 0.5D, py + 0.5D);
        }
        tessellator.draw();
    }

    private ResourceLocation getAddSignTexture(String signName) {
        String key = signName == null ? "" : signName.trim().toLowerCase();
        if (key.isEmpty())
            key = "gpsposition";
        ResourceLocation location = ADD_SIGN_TEXTURES.get(key);
        if (location == null) {
            location = new ResourceLocation(W_MOD.DOMAIN, "textures/sign/" + key + ".png");
            ADD_SIGN_TEXTURES.put(key, location);
        }
        return location;
    }

    public void doRenderShadowAndFire(Entity entity, double p_76979_2_, double p_76979_4_, double p_76979_6_, float p_76979_8_, float p_76979_9_) {
        if (entity.canRenderOnFire()) {
            this.renderEntityOnFire(entity, p_76979_2_, p_76979_4_, p_76979_6_, p_76979_9_);
        }

    }

    private void renderEntityOnFire(Entity entity, double x, double y, double z, float tick) {
        GL11.glDisable(2896);
        IIcon iicon = Blocks.fire.getFireIcon(0);
        IIcon iicon1 = Blocks.fire.getFireIcon(1);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);
        float f1 = entity.width * 1.4F;
        GL11.glScalef(f1 * 2.0F, f1 * 2.0F, f1 * 2.0F);
        Tessellator tessellator = Tessellator.instance;
        float f2 = 1.5F;
        float f3 = 0.0F;
        float f4 = entity.height / f1;
        float f5 = (float) (entity.posY + entity.boundingBox.minY);
        GL11.glRotatef(-super.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, 0.0F, -0.3F + (float) ((int) f4) * 0.02F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        float f6 = 0.0F;
        int i = 0;
        tessellator.startDrawingQuads();

        while (f4 > 0.0F) {
            IIcon iicon2 = i % 2 == 0 ? iicon : iicon1;
            this.bindTexture(TextureMap.locationBlocksTexture);
            float f7 = iicon2.getMinU();
            float f8 = iicon2.getMinV();
            float f9 = iicon2.getMaxU();
            float f10 = iicon2.getMaxV();
            if (i / 2 % 2 == 0) {
                float f11 = f9;
                f9 = f7;
                f7 = f11;
            }

            tessellator.addVertexWithUV((double) (f2 - f3), (double) (0.0F - f5), (double) f6, (double) f9, (double) f10);
            tessellator.addVertexWithUV((double) (-f2 - f3), (double) (0.0F - f5), (double) f6, (double) f7, (double) f10);
            tessellator.addVertexWithUV((double) (-f2 - f3), (double) (1.4F - f5), (double) f6, (double) f7, (double) f8);
            tessellator.addVertexWithUV((double) (f2 - f3), (double) (1.4F - f5), (double) f6, (double) f9, (double) f8);
            f4 -= 0.45F;
            f5 -= 0.45F;
            f2 *= 0.9F;
            f6 += 0.03F;
            ++i;
        }

        tessellator.draw();
        GL11.glPopMatrix();
        GL11.glEnable(2896);
    }

    /*
    protected void bindTexture(String path, MCH_EntityAircraft ac) {
        if (MCH_ClientCommonTickHandler.cameraMode == 2) {
            super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, "textures/test.png"));
        } else {
            super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, path));
        }
    }


    protected void bindTexture(String path, MCH_EntityAircraft ac) {
        super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, path));
    }
    */

    //@Override
    protected void bindTexture(String path, MCH_EntityAircraft ac) {
        if (shouldRenderAsThermalTarget(ac)) {
            super.bindTexture(THERMAL_WHITE);
        } else {
            super.bindTexture(new ResourceLocation(W_MOD.DOMAIN, path));
        }
    }

    public void renderRiddenEntity(MCH_EntityAircraft ac, float tickTime, float yaw, float pitch, float roll, float width, float height) {
        MCH_ClientEventHook.setCancelRender(false);
        GL11.glPushMatrix();
        this.renderEntitySimple(ac, ac.riddenByEntity, tickTime, yaw, pitch, roll, width, height);
        MCH_EntitySeat[] arr$ = ac.getSeats();
        for (MCH_EntitySeat s : arr$) {
            if (s != null) {
                this.renderEntitySimple(ac, s.riddenByEntity, tickTime, yaw, pitch, roll, width, height);
            }
        }
        GL11.glPopMatrix();
        MCH_ClientEventHook.setCancelRender(true);
    }

    private void addMountedGunnerMarkers(MCH_EntityAircraft ac, float tickTime) {
        Set<Integer> marked = new HashSet<Integer>();
        this.addMountedGunnerMarkerEntity(ac.riddenByEntity, tickTime, marked);
        MCH_EntitySeat[] arr$ = ac.getSeats();
        for (MCH_EntitySeat s : arr$) {
            if (s != null) {
                this.addMountedGunnerMarkerEntity(s.riddenByEntity, tickTime, marked);
            }
        }
        List<mcheli.mob.MCH_EntityGunner> gunners = ac.worldObj.getEntitiesWithinAABB(mcheli.mob.MCH_EntityGunner.class, ac.boundingBox.expand(2.5D, 2.5D, 2.5D));
        for (int i = 0; i < gunners.size(); i++) {
            mcheli.mob.MCH_EntityGunner gunner = gunners.get(i);
            if (gunner == null || gunner.isDead) {
                continue;
            }
            Entity riding = gunner.ridingEntity;
            boolean mounted = riding == ac;
            if (!mounted && riding instanceof MCH_EntitySeat) {
                mounted = (((MCH_EntitySeat)riding).getParent() == ac);
            }
            if (mounted) {
                this.addMountedGunnerMarkerEntity((Entity)gunner, tickTime, marked);
            }
        }
    }

    private void addMountedGunnerMarkerEntity(Entity entity, float tickTime, Set<Integer> marked) {
        if (!(entity instanceof mcheli.mob.MCH_EntityGunner) || entity.isDead) {
            return;
        }
        if (marked != null && !marked.add(Integer.valueOf(entity.getEntityId()))) {
            return;
        }
        if (entity.ticksExisted == 0) {
            entity.lastTickPosX = entity.posX;
            entity.lastTickPosY = entity.posY;
            entity.lastTickPosZ = entity.posZ;
        }
        double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * (double)tickTime;
        double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * (double)tickTime;
        double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * (double)tickTime;
        double rx = x - RenderManager.renderPosX;
        double ry = y - RenderManager.renderPosY;
        double rz = z - RenderManager.renderPosZ;
        MCH_GuiTargetMarker.addMarkEntityPos(2, entity, rx, ry + (double)entity.height + 0.5D, rz);
    }

    public void renderEntitySimple(MCH_EntityAircraft ac, Entity entity, float tickTime, float yaw, float pitch, float roll, float width, float height) {
        if (entity != null) {
            boolean isPilot = ac.isPilot(entity);
            boolean isClientPlayer = W_Lib.isClientPlayer(entity);
            if (!isClientPlayer || !W_Lib.isFirstPerson() || isPilot && ac.getCameraId() > 0) {
                GL11.glPushMatrix();
                if (entity.ticksExisted == 0) {
                    entity.lastTickPosX = entity.posX;
                    entity.lastTickPosY = entity.posY;
                    entity.lastTickPosZ = entity.posZ;
                }
                double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * (double) tickTime;
                double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * (double) tickTime;
                double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * (double) tickTime;
                float f1 = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * tickTime;
                int i = entity.getBrightnessForRender(tickTime);
                if (entity.isBurning()) {
                    i = 15728880;
                }
                int j = i % 65536;
                int k = i / 65536;
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) j / 1.0F, (float) k / 1.0F);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                double dx = x - RenderManager.renderPosX;
                double dy = y - RenderManager.renderPosY;
                double dz = z - RenderManager.renderPosZ;
                GL11.glTranslated(dx, dy, dz);
                GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
                GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
                GL11.glScaled((double) width, (double) height, (double) width);
                GL11.glRotatef(-yaw, 0.0F, -1.0F, 0.0F);
                GL11.glTranslated(-dx, -dy, -dz);
                boolean bk = renderingEntity;
                renderingEntity = true;
                Entity ridingEntity = entity.ridingEntity;
                if (!W_Lib.isEntityLivingBase(entity) && !(entity instanceof MCH_IEntityCanRideAircraft)) {
                    entity.ridingEntity = null;
                }

                EntityLivingBase entityLiving = entity instanceof EntityLivingBase ? (EntityLivingBase) entity : null;
                float bkYaw = 0.0F;
                float bkPrevYaw = 0.0F;
                float bkPitch = 0.0F;
                float bkPrevPitch = 0.0F;
                if (isPilot && entityLiving != null) {
                    entityLiving.renderYawOffset = ac.getRotYaw();
                    entityLiving.prevRenderYawOffset = ac.getRotYaw();
                    if (ac.getCameraId() > 0) {
                        entityLiving.rotationYawHead = ac.getRotYaw();
                        entityLiving.prevRotationYawHead = ac.getRotYaw();
                        bkPitch = entityLiving.rotationPitch;
                        bkPrevPitch = entityLiving.prevRotationPitch;
                        entityLiving.rotationPitch = ac.getRotPitch();
                        entityLiving.prevRotationPitch = ac.getRotPitch();
                    }
                }

                W_EntityRenderer.renderEntityWithPosYaw(super.renderManager, entity, dx, dy, dz, f1, tickTime, false);
                if (isPilot && entityLiving != null && ac.getCameraId() > 0) {
                    entityLiving.rotationPitch = bkPitch;
                    entityLiving.prevRotationPitch = bkPrevPitch;
                }

                entity.ridingEntity = ridingEntity;
                renderingEntity = bk;
                GL11.glPopMatrix();
            }
        }

    }

    public abstract void renderAircraft(MCH_EntityAircraft var1, double var2, double var4, double var6, float var8, float var9, float var10, float var11);

    public float calcRot(float rot, float prevRot, float tickTime) {
        rot = MathHelper.wrapAngleTo180_float(rot);
        prevRot = MathHelper.wrapAngleTo180_float(prevRot);
        if (rot - prevRot < -180.0F) {
            prevRot -= 360.0F;
        } else if (prevRot - rot < -180.0F) {
            prevRot += 360.0F;
        }

        return prevRot + (rot - prevRot) * tickTime;
    }

    public void renderDebugHitBox(MCH_EntityAircraft e, double x, double y, double z, float yaw, float pitch) {
        if (MCH_Config.TestMode.prmBool && debugModel != null) {
            // 绘制机体整体包围盒
            GL11.glPushMatrix();
            GL11.glTranslated(x, y, z);
            GL11.glScalef(e.width, e.height, e.width);
            this.bindTexture("textures/hit_box.png");
            debugModel.renderAll();
            GL11.glPopMatrix();

            // 绘制每个附加包围盒：按自己的中心旋转
            GL11.glPushMatrix();
            // 先平移到载具在视图中的位置
            GL11.glTranslated(x, y, z);

            for (MCH_BoundingBox bb : e.extraBoundingBox) {
                GL11.glPushMatrix();
                // 平移到当前包围盒的中心（relative to aircraft）
                if (bb.rotatedOffset != null) {
                    GL11.glTranslated(bb.rotatedOffset.xCoord, bb.rotatedOffset.yCoord, bb.rotatedOffset.zCoord);
                }

                float yAngle = bb.rotationYaw;
                float pAngle = bb.rotationPitch;
                float rAngle = bb.rotationRoll;
                if (bb.boundingBoxType == EnumBoundingBoxType.TURRET) {
                    GL11.glRotatef(-yAngle, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(pAngle, 1.0F, 0.0F, 0.0F);
                    GL11.glRotatef(rAngle, 0.0F, 0.0F, 1.0F);
                    GL11.glRotatef(-bb.localRotYaw, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(bb.localRotPitch, 1.0F, 0.0F, 0.0F);
                    GL11.glRotatef(bb.localRotRoll, 0.0F, 0.0F, 1.0F);
                } else {
                    GL11.glRotatef(-yAngle, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(pAngle, 1.0F, 0.0F, 0.0F);
                    GL11.glRotatef(rAngle, 0.0F, 0.0F, 1.0F);
                }

                // 缩放到包围盒的实际大小
                GL11.glScalef(bb.width, bb.height, bb.widthZ);
                // 绘制包围盒模型
                String texture = "textures/bounding_box.png";
                if (bb.isERA) {
                    texture = bb.eraActive ? "textures/bounding_era_active.png" : "textures/bounding_era_negative.png";
                }
                bindTexture(texture);
                debugModel.renderAll();

                GL11.glPopMatrix();
                // 可选：绘制包围盒的坐标轴辅助线或文字
                drawHitBoxDetail(bb);
            }
            GL11.glPopMatrix();
        }
    }

    /**
     * 在调试视图中绘制包围盒的伤害系数文本。
     */
    public void drawHitBoxDetail(MCH_BoundingBox bb) {
        String s = String.format("%.2f", bb.damageFactor);
        float scale = 0.08F;
        GL11.glPushMatrix();
        if (bb.rotatedOffset != null) {
            GL11.glTranslated(bb.rotatedOffset.xCoord, bb.rotatedOffset.yCoord, bb.rotatedOffset.zCoord);
        }
        GL11.glTranslatef(0.0F, 0.5F + bb.height, 0.0F);

        GL11.glRotatef(-super.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(super.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-scale, -scale, scale);

        GL11.glDisable(GL11.GL_DEPTH_TEST);

        FontRenderer fontRenderer = this.getFontRendererFromRenderManager();
        int strWidth = fontRenderer.getStringWidth(s) / 2;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        tess.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.4F); // 半透明黑色背景
        tess.addVertex(-strWidth - 1, -1.0D, 0.0D);
        tess.addVertex(-strWidth - 1, 8.0D, 0.0D);
        tess.addVertex(strWidth + 1, 8.0D, 0.0D);
        tess.addVertex(strWidth + 1, -1.0D, 0.0D);
        tess.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        int color = 0xFFFFFFFF;
        fontRenderer.drawString(s, -fontRenderer.getStringWidth(s) / 2, 0, color);

        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glPopMatrix();
    }

    public void renderDebugPilotSeat(MCH_EntityAircraft e, double x, double y, double z, float yaw, float pitch, float roll) {
        if (MCH_Config.TestMode.prmBool && debugModel != null) {
            GL11.glPushMatrix();
            MCH_SeatInfo seat = e.getSeatInfo(0);
            GL11.glTranslated(x, y, z);
            GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
            GL11.glTranslated(seat.pos.xCoord, seat.pos.yCoord, seat.pos.zCoord);
            GL11.glScalef(1.0F, 1.0F, 1.0F);
            this.bindTexture("textures/seat_pilot.png");
            debugModel.renderAll();
            GL11.glPopMatrix();
        }

    }

    public void renderCommonPart(MCH_EntityAircraft ac, MCH_AircraftInfo info, double x, double y, double z, float tickTime) {
        if(!mcheli.lod.MCH_ExternalVehicleRenderer.isVisual(ac)) {
            renderRope(ac, info, x, y, z, tickTime);
            this.renderRadarDisplayPart(ac, info, tickTime);
            this.renderRWRDisplayPart(ac, info, tickTime);
        }
        renderERA(ac, info);
        renderWeapon(ac, info, tickTime);
        renderRotPart(ac, info, tickTime);
        renderTurretRotPart(ac, info, tickTime);
        renderHatch(ac, info, tickTime);
        renderTrackRoller(ac, info, tickTime);
        renderCrawlerTrack(ac, info, tickTime);
        renderSteeringWheel(ac, info, tickTime);
        renderLightHatch(ac, info, tickTime);
        renderWheel(ac, info, tickTime);
        renderThrottle(ac, info, tickTime);
        renderCamera(ac, info, tickTime);
        renderLandingGear(ac, info, tickTime);
        renderWeaponBay(ac, info, tickTime);
        renderTurretWeaponBay(ac, info, tickTime);
        renderCanopy(ac, info, tickTime);
    }

    private void renderRadarDisplayPart(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (ac == null || info == null || info.model == null || !(info.model instanceof W_ModelCustom)) {
            return;
        }
        if (!info.enableRadar || !ac.isRadarEnabledRuntime()) {
            return;
        }
        W_ModelCustom bodyModel = (W_ModelCustom)info.model;
        String partName = "$radardisplay";
        if (!bodyModel.containsPart(partName)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);

            // Pass 1: true opaque black base (ignore source texture alpha completely).
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(1.0F, 1.0F);
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 1.0F);
            renderCachedPart(bodyModel, partName);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);

            // Pass 2: overlay radar dynamic sweep/contacts from enableRadar data source.
            EntityPlayer player = Minecraft.getMinecraft().thePlayer;
            boolean isJammed = ac.jammingTick > 0;
            ResourceLocation radarDynamicTex;
            if (isJammed) {
                long worldTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
                radarDynamicTex = MCH_TextureRenderUtil.getSharedJamTexture(worldTick);
            } else {
                radarDynamicTex = MCH_RadarDisplayTextureManager.getTexture(ac, player, tickTime);
            }
            if (radarDynamicTex != null) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDepthMask(false);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                this.bindTexture(radarDynamicTex);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                renderCachedPart(bodyModel, partName);
            }
        } finally {
            GL11.glPopAttrib();
            this.bindAircraftTexture(ac);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    private void renderRWRDisplayPart(MCH_EntityAircraft ac, MCH_AircraftInfo info, float tickTime) {
        if (ac == null || info == null || info.model == null || !(info.model instanceof W_ModelCustom)) {
            return;
        }
        if (!info.hasRWR) {
            return;
        }
        W_ModelCustom bodyModel = (W_ModelCustom) info.model;
        String partName = "$rwrdisplay";
        if (!bodyModel.containsPart(partName)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);

            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(1.0F, 1.0F);
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 1.0F);
            renderCachedPart(bodyModel, partName);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);

            EntityPlayer player = Minecraft.getMinecraft().thePlayer;
            boolean isJammed = ac.jammingTick > 0;
            ResourceLocation rwrDynamicTex;
            if (isJammed) {
                long worldTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
                rwrDynamicTex = MCH_TextureRenderUtil.getSharedJamTexture(worldTick);
            } else {
                rwrDynamicTex = MCH_RWRDisplayTextureManager.getTexture(ac, player, tickTime);
            }
            if (rwrDynamicTex != null) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDepthMask(false);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                this.bindTexture(rwrDynamicTex);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                renderCachedPart(bodyModel, partName);
            }
        } finally {
            GL11.glPopAttrib();
            this.bindAircraftTexture(ac);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    private void bindAircraftTexture(MCH_EntityAircraft ac) {
        if (ac == null) {
            return;
        }
        if (ac instanceof MCP_EntityPlane) {
            this.bindTexture("textures/planes/" + ac.getTextureName() + ".png", ac);
        } else if (ac instanceof MCH_EntityHeli) {
            this.bindTexture("textures/helicopters/" + ac.getTextureName() + ".png", ac);
        } else if (ac instanceof MCH_EntityTank) {
            this.bindTexture("textures/tanks/" + ac.getTextureName() + ".png", ac);
        } else if (ac instanceof MCH_EntityVehicle) {
            this.bindTexture("textures/vehicles/" + ac.getTextureName() + ".png", ac);
        }
    }

}
