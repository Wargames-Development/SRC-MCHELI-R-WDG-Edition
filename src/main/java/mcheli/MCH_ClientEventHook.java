package mcheli;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_RenderAircraft;
import mcheli.lweapon.MCH_ClientLightWeaponTickHandler;
import mcheli.multiplay.MCH_GuiTargetMarker;
import mcheli.mob.MCH_EntityGunner;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.render.MCH_RWRDisplayTextureManager;
import mcheli.render.MCH_RadarDisplayTextureManager;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_PacketBoardShip;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.wrapper.W_ClientEventHook;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.RenderLivingEvent.Specials.Post;
import net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre;
import mcheli.plane.MCP_EntityPlane;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.WorldEvent.Unload;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class MCH_ClientEventHook extends W_ClientEventHook {

    private static final double MARKER_SNAPSHOT_DISCONTINUITY_SQ = 64.0D * 64.0D;
    private static final ResourceLocation ir_strobe = new ResourceLocation("mcheli", "textures/ir_strobe.png");
    public static List haveSearchLightAircraft = new ArrayList();
    public static float smoothing;
    private static boolean cancelRender = true;
    MCH_TextureManagerDummy dummyTextureManager = null;
    private static final FloatBuffer THERMAL_PLAYER_COLOR = (FloatBuffer) BufferUtils.createFloatBuffer(4)
        .put(new float[] {1.0F, 0.0F, 1.0F, 1.0F}).flip();
    private EntityLivingBase thermalPlayer;
    private float thermalPlayerBrightnessX;
    private float thermalPlayerBrightnessY;

    public static void setCancelRender(boolean cancel) {
        cancelRender = cancel;
    }

    public void renderLivingEventSpecialsPre(Pre event) {
        endThermalPlayer(event.entity);
        MCH_Config var10000 = MCH_MOD.config;
        if (MCH_Config.DisableRenderLivingSpecials.prmBool) {
            MCH_EntityAircraft ac = MCH_EntityAircraft.getAircraft_RiddenOrControl(Minecraft.getMinecraft().thePlayer);
            if (ac != null && ac.isMountedEntity(event.entity)) {
                event.setCanceled(true);
                return;
            }
        }

    }

    public void renderLivingEventSpecialsPost(Post event) {
    }

    private void renderIRStrobe(EntityLivingBase entity, Post event) {
        int cm = MCH_ClientCommonTickHandler.cameraMode;
        if (cm != 0) {
            int ticks = entity.ticksExisted % 20;
            if (ticks < 4) {
                float alpha = ticks != 2 && ticks != 1 ? 0.5F : 1.0F;
                EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
                if (player != null) {
                    if (player.isOnSameTeam(entity)) {
                        short j = 240;
                        short k = 240;
                        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) j / 1.0F, (float) k / 1.0F);
                        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                        float f1 = 0.080000006F;
                        GL11.glPushMatrix();
                        GL11.glTranslated(event.x, event.y + (double) ((float) ((double) entity.height * 0.75D)), event.z);
                        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
                        GL11.glRotatef(-RenderManager.instance.playerViewY, 0.0F, 1.0F, 0.0F);
                        GL11.glRotatef(RenderManager.instance.playerViewX, 1.0F, 0.0F, 0.0F);
                        GL11.glScalef(-f1, -f1, f1);
                        GL11.glEnable(3042);
                        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
                        GL11.glEnable(3553);
                        RenderManager.instance.renderEngine.bindTexture(ir_strobe);
                        GL11.glAlphaFunc(516, 0.003921569F);
                        Tessellator tessellator = Tessellator.instance;
                        tessellator.startDrawingQuads();
                        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, alpha * (cm == 1 ? 0.9F : 0.5F));
                        int i = (int) Math.max(entity.width, entity.height) * 20;
                        tessellator.addVertexWithUV((double) (-i), (double) (-i), 0.1D, 0.0D, 0.0D);
                        tessellator.addVertexWithUV((double) (-i), (double) i, 0.1D, 0.0D, 1.0D);
                        tessellator.addVertexWithUV((double) i, (double) i, 0.1D, 1.0D, 1.0D);
                        tessellator.addVertexWithUV((double) i, (double) (-i), 0.1D, 1.0D, 0.0D);
                        tessellator.draw();
                        GL11.glEnable(2896);
                        GL11.glPopMatrix();
                    }
                }
            }
        }
    }

    public void mouseEvent(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.buttonstate && event.button >= 0 && event.button - 100 == mc.gameSettings.keyBindUseItem.getKeyCode()
            && mc.currentScreen == null && mc.inGameHasFocus && mc.thePlayer != null && mc.thePlayer.getHeldItem() == null
            && (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK)) {
            Entity hit = mc.objectMouseOver == null ? null : mc.objectMouseOver.entityHit;
            if (hit instanceof MCH_EntitySeat) hit = ((MCH_EntitySeat) hit).getParent();
            if (hit instanceof MCH_EntityHitBox) hit = ((MCH_EntityHitBox) hit).parent;
            boolean parking = mc.thePlayer.isSneaking()
                    && (hit instanceof MCP_EntityPlane || hit instanceof mcheli.helicopter.MCH_EntityHeli);
            if (hit == null || hit instanceof MCH_EntityShip || parking) {
                MCH_PacketBoardShip packet = MCH_PacketBoardShip.request(mc.thePlayer, parking);
                if (packet != null) {
                    MCH_MOD.getPacketHandler().sendToServer(packet);
                    event.setCanceled(true);
                    return;
                }
            }
        }
        // A short click can start and finish between the tool handler's key polls.
        if (event.buttonstate && event.button >= 0 && event.button - 100 == MCH_Config.KeyAttack.assignedKey()
                && mc.currentScreen == null && mc.inGameHasFocus && MCH_ItemRangeFinder.isUsingScope(mc.thePlayer)) {
            MCH_MOD.itemRangeFinder.spotEntity(mc.thePlayer, mc.thePlayer.getHeldItem());
            event.setCanceled(true);
        } else if (MCH_VehicleControls.handleMouse(mc, event)) {
            event.setCanceled(true);
        }

    }

    public void renderLivingEventPre(net.minecraftforge.client.event.RenderLivingEvent.Pre event) {
        Iterator rm = haveSearchLightAircraft.iterator();

        while (rm.hasNext()) {
            MCH_EntityAircraft ac = (MCH_EntityAircraft) rm.next();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, ac.getSearchLightValue(event.entity), 240.0F);
        }

        MCH_Config var10000 = MCH_MOD.config;
        if (MCH_Config.EnableModEntityRender.prmBool && cancelRender && (event.entity.ridingEntity instanceof MCH_EntityAircraft || event.entity.ridingEntity instanceof MCH_EntitySeat)) {
            if (event.entity instanceof MCH_EntityGunner) {
                MCH_GuiTargetMarker.addMarkEntityPos(2, event.entity, event.x, event.y + (double) event.entity.height + 0.5D, event.z);
            }
            event.setCanceled(true);
        } else {
            var10000 = MCH_MOD.config;
            if (MCH_Config.EnableReplaceTextureManager.prmBool) {
                RenderManager rm1 = W_Reflection.getRenderManager(event.renderer);
                if (rm1 != null && !(rm1.renderEngine instanceof MCH_TextureManagerDummy)) {
                    if (this.dummyTextureManager == null) {
                        this.dummyTextureManager = new MCH_TextureManagerDummy(rm1.renderEngine);
                    }

                    rm1.renderEngine = this.dummyTextureManager;
                }
            }

        }
    }

    public void renderLivingEventPost(net.minecraftforge.client.event.RenderLivingEvent.Post event) {
        endThermalPlayer(event.entity);
        MCH_GuiTargetMarker.addMarkEntityPos(2, event.entity, event.x, event.y + (double) event.entity.height + 0.5D, event.z);
        MCH_ClientLightWeaponTickHandler.markEntity(event.entity, event.x, event.y + (double) (event.entity.height / 2.0F), event.z);
        MCH_RenderAircraft.renderEntityMarker(event.entity);
    }

    public void renderPlayerPre(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if (event.entity != null) {
            if (event.entity.ridingEntity instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft v = (MCH_EntityAircraft) event.entity.ridingEntity;
                if (v.getAcInfo() != null && v.getAcInfo().hideEntity) {
                    event.setCanceled(true);
                    return;
                }
            }

        }
    }

    public void renderPlayerPost(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        endThermalPlayer(event.entity);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void beginThermalPlayer(net.minecraftforge.client.event.RenderLivingEvent.Pre event) {
        if (event.isCanceled() || thermalPlayer != null || !(event.entity instanceof EntityPlayer)
            || event.entity.isInvisible()
            || !shouldRenderPlayerAsThermalTarget((EntityPlayer) event.entity)) {
            return;
        }

        // This hook runs only for models Minecraft already chose to render; never use BVR snapshots.
        thermalPlayer = event.entity;
        thermalPlayerBrightnessX = OpenGlHelper.lastBrightnessX;
        thermalPlayerBrightnessY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_FOG_BIT);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glDisable(GL11.GL_FOG);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

        // Override RGB only: keep skin/armor alpha and vanilla poses, but ignore skin color and lighting.
        // The thermal post-process recognizes this same magenta marker on vehicles.
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
        GL11.glTexEnv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, THERMAL_PLAYER_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB, GL11.GL_REPLACE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_RGB, GL13.GL_CONSTANT);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND0_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_RGB_SCALE, 1);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_ALPHA, GL11.GL_MODULATE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_ALPHA, GL11.GL_TEXTURE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE1_ALPHA, GL13.GL_PRIMARY_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND0_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND1_ALPHA, GL11.GL_SRC_ALPHA);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void endThermalPlayerEquipment(net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre event) {
        endThermalPlayer(event.entity);
    }

    private void endThermalPlayer(Entity entity) {
        if (thermalPlayer == entity && thermalPlayer != null) {
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit,
                thermalPlayerBrightnessX, thermalPlayerBrightnessY);
            GL11.glPopAttrib();
            thermalPlayer = null;
        }
    }

    private boolean shouldRenderPlayerAsThermalTarget(EntityPlayer target) {
        if (MCH_Camera.currentCameraMode != MCH_Camera.MODE_THERMALVISION
            || MCH_RenderAircraft.renderingEntity || mcheli.render.MCH_FMURThermal.isAvailable()) {
            return false;
        }

        EntityPlayer viewer = Minecraft.getMinecraft().thePlayer;
        if (viewer == null || target == viewer) {
            return false;
        }

        MCH_EntityAircraft viewerAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(viewer);
        return viewerAircraft == null
            || MCH_EntityAircraft.getAircraft_RiddenOrControl(target) != viewerAircraft;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void renderWorldLast(RenderWorldLastEvent event) {
        collectEntityMarkers(event.partialTicks);
    }

    public static void collectEntityMarkers(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP clientPlayer = mc.thePlayer;
        if (clientPlayer == null || mc.theWorld == null || !MCH_GuiTargetMarker.isEnableEntityMarker()) {
            return;
        }

        MCH_GuiTargetMarker.beginEntityMarkerPass();
        try {
            collectEntityMarkers(mc, partialTicks);
        } finally {
            MCH_GuiTargetMarker.endEntityMarkerPass();
        }
    }

    private static void collectEntityMarkers(Minecraft mc, float partialTicks) {
        EntityClientPlayerMP clientPlayer = mc.thePlayer;
        // Use the active camera's origin and unmodified world matrices. Model visibility,
        // renderer replacement and nested rider transforms must not own HUD markers.
        double cameraX = RenderManager.instance.viewerPosX;
        double cameraY = RenderManager.instance.viewerPosY;
        double cameraZ = RenderManager.instance.viewerPosZ;
        // Far particles can be culled before their render callback projects the point.
        Entity point = MCH_ParticlesUtil.markPoint;
        if (point != null && !point.isDead && point.worldObj == mc.theWorld && mc.gameSettings.thirdPersonView == 0) {
            MCH_GuiTargetMarker.addMarkEntityPos(100, point, point.posX - cameraX, point.posY - cameraY, point.posZ - cameraZ);
        }
        for (Object obj : mc.theWorld.loadedEntityList) {
            if (!(obj instanceof EntityLivingBase) && !(obj instanceof MCH_EntityAircraft)) {
                continue;
            }

            Entity target = (Entity) obj;
            if (target == clientPlayer || target.isDead) {
                continue;
            }

            double markerHeight = target.height + 0.5D;
            if (target instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft aircraft = (MCH_EntityAircraft) target;
                if (aircraft.getAcInfo() == null || MCH_EntityInfoClientTracker.shouldSuppressAircraftRender(aircraft)) {
                    continue;
                }
                markerHeight = aircraft.getAcInfo().markerHeight;
            } else if (target instanceof EntityPlayer) {
                markerHeight -= target.yOffset + (target.isSneaking() ? 0.125D : 0.0D);
            }
            double x = target.lastTickPosX + (target.posX - target.lastTickPosX) * partialTicks - cameraX;
            double y = target.lastTickPosY + (target.posY - target.lastTickPosY) * partialTicks - cameraY + markerHeight;
            double z = target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partialTicks - cameraZ;
            MCH_GuiTargetMarker.addMarkEntityPos(2, target, x, y, z);
        }

        long now = System.currentTimeMillis();
        MCH_EntityAircraft ownAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(clientPlayer);
        for (MCH_EntityInfo info : MCH_EntityInfoClientTracker.getAllTrackedEntities()) {
            if (info == null || info.destroyed || info.entityId <= 0
                || info.entityId == clientPlayer.getEntityId()
                || (ownAircraft != null && info.entityId == ownAircraft.getEntityId())
                || !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(info.entityId)
                || now - info.lastUpdateTime > MCH_EntityInfoClientTracker.EXPIRATION_MS) {
                continue;
            }

            MCH_AircraftInfo aircraftInfo = MCH_AircraftInfo.allAircraftInfo.get(info.entityName);
            double markerHeight;
            if (aircraftInfo != null) {
                markerHeight = aircraftInfo.markerHeight;
            } else if (info.entityClassName != null && info.entityClassName.contains("EntityPlayer")) {
                markerHeight = 2.3D;
            } else {
                continue;
            }

            Entity localEntity = mc.theWorld.getEntityByID(info.entityId);
            double posX;
            double posY;
            double posZ;
            if (localEntity != null) {
                // Loaded entities were classified above using their current team/mount/death state.
                // A delayed snapshot must not resurrect or override their marker.
                continue;
            }
            double dx = info.posX - info.lastTickPosX;
            double dy = info.posY - info.lastTickPosY;
            double dz = info.posZ - info.lastTickPosZ;
            boolean continuous = dx * dx + dy * dy + dz * dz <= MARKER_SNAPSHOT_DISCONTINUITY_SQ;
            double interpolation = continuous ? partialTicks : 1.0D;
            posX = info.lastTickPosX + dx * interpolation;
            posY = info.lastTickPosY + dy * interpolation;
            posZ = info.lastTickPosZ + dz * interpolation;
            double x = posX - cameraX;
            double y = posY - cameraY + markerHeight;
            double z = posZ - cameraZ;
            MCH_GuiTargetMarker.addMarkEntityInfoPos(info, x, y, z);
        }
    }

    @SubscribeEvent
    public void renderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            return;
        }

        if (MCH_VehicleControls.occupied(mc) != null) {
            event.setCanceled(true);
            return;
        }

        Render render = RenderManager.instance.getEntityRenderObject(mc.thePlayer);
        if (render instanceof RenderPlayer) {
            RenderPlayer playerRender = (RenderPlayer) render;
            // Minecraft 1.7.10 reuses this model and does not clear the pose after rendering a rider.
            playerRender.modelBipedMain.isRiding = false;
            playerRender.modelBipedMain.isSneak = false;
        }
    }

    public void worldEventUnload(Unload event) {
        // Forge fires unload events for both sides in integrated singleplayer.
        // Never mutate the client camera singleton from the server thread.
        if (event.world == null || !event.world.isRemote) {
            return;
        }
        MCH_VehicleControls.clear();
        MCH_ItemRangeFinder.onStopUseItem();
        MCH_ClientCommonTickHandler.cleanupClientState("world_unload");
        mcheli.weapon.MCH_LaserStateStore.clearClientStates();
        MCH_RadarDisplayTextureManager.clear();
        MCH_RWRDisplayTextureManager.clear();
        MCH_EntityInfoClientTracker.resetTracker();
        MCH_ViewEntityDummy.onUnloadWorld(event.world);
    }

    public void entityJoinWorldEvent(EntityJoinWorldEvent event) {
        // Re-enter tracking range at the last observed sweep instead of unfolding on spawn.
        if (event.world.isRemote && event.entity instanceof MCP_EntityPlane) {
            MCP_EntityPlane plane = (MCP_EntityPlane) event.entity;
            MCH_EntityInfo info = MCH_EntityInfoClientTracker.getEntityInfo(plane.getEntityId());
            if (plane.partWing != null && info != null && plane.getUniqueID().equals(info.aircraftUuid)
                    && MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(plane.getEntityId())
                    && info.wingRotation >= 0 && info.wingRotation <= 90) {
                plane.partWing.prevRotation = plane.partWing.rotation = info.wingRotation;
            }
        }
        if (event.entity.isEntityEqual(MCH_Lib.getClientPlayer())) {
            MCH_EntityInfoClientTracker.resetTracker();
            MCH_Lib.DbgLog(true, "MCH_ClientEventHook.entityJoinWorldEvent : " + event.entity, new Object[0]);
            MCH_ItemRangeFinder.mode = 0;
            MCH_ParticlesUtil.clearMarkPoint();
        }

    }

    @SubscribeEvent
    public void renderTick(TickEvent.RenderTickEvent event) {
        switch (event.phase) {
            case START:
                smoothing = event.renderTickTime;
                break;
            case END:
                break;
        }
    }

}
