package mcheli.multiplay;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Config;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_FMURUtil;
import mcheli.MCH_MarkEntityPos;
import mcheli.MCH_ServerSettings;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.gui.MCH_Gui;
import mcheli.mob.MCH_EntityGunner;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.render.MCH_FMURThermal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Team;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

@SideOnly(Side.CLIENT)
public class MCH_GuiTargetMarker extends MCH_Gui {

    private static final double TRIANGLE_TIP_OFFSET = 10.0D;
    private static final double NAMEPLATE_GAP = 3.0D;
    private static FloatBuffer matModel = BufferUtils.createFloatBuffer(16);
    private static FloatBuffer matProjection = BufferUtils.createFloatBuffer(16);
    private static IntBuffer matViewport = BufferUtils.createIntBuffer(16);
    private static ArrayList<MCH_MarkEntityPos> entityPos = new ArrayList<>();
    private static HashMap<Integer, Integer> spotedEntity = new HashMap<>();
    private static HashSet<Integer> markedEntityIds = new HashSet<>();
    private static Minecraft s_minecraft;
    private static int spotedEntityCountdown = 0;
    private static boolean collectingEntityMarkers;
    private int cameraWidth, cameraHeight;
    private boolean thermalCamera;


    public MCH_GuiTargetMarker(Minecraft minecraft) {
        super(minecraft);
        s_minecraft = minecraft;
    }

    public static void onClientTick() {
        if (!Minecraft.getMinecraft().isGamePaused()) {
            ++spotedEntityCountdown;
        }

        if (spotedEntityCountdown >= 20) {
            spotedEntityCountdown = 0;
            Iterator i = spotedEntity.keySet().iterator();

            while (i.hasNext()) {
                Integer key = (Integer) i.next();
                int count = spotedEntity.get(key);
                if (count > 0) {
                    spotedEntity.put(key, count - 1);
                }
            }

            i = spotedEntity.values().iterator();

            while (i.hasNext()) {
                if ((Integer) i.next() <= 0) {
                    i.remove();
                }
            }
        }

    }

    public static boolean isSpotedEntity(Entity entity) {
        int entityId = entity.getEntityId();
        Iterator i$ = spotedEntity.keySet().iterator();

        int key;
        do {
            if (!i$.hasNext()) {
                return false;
            }

            key = (Integer) i$.next();
        } while (key != entityId);

        return true;
    }

    public static void addSpotedEntity(int entityId, int count) {
        if (spotedEntity.containsKey(entityId)) {
            int now = spotedEntity.get(entityId);
            if (count > now) {
                spotedEntity.put(entityId, count);
            }
        } else {
            spotedEntity.put(entityId, count);
        }

    }

    public static void addMarkEntityPos(int reserve, Entity entity, double x, double y, double z) {
        addMarkEntityPos(reserve, entity, x, y, z, false);
    }

    public static void addMarkEntityPos(int reserve, Entity entity, double x, double y, double z, boolean nazo) {
        // Model callbacks can run with rider/LOD transforms or a different camera active.
        // Only the world-last pass may register entity projections; point particles keep their own transform.
        if (reserve != 100 && !collectingEntityMarkers) {
            return;
        }
        if (isEnableEntityMarker()) {
            MCH_TargetType spotType = MCH_TargetType.NONE;
            EntityClientPlayerMP clientPlayer = s_minecraft.thePlayer;
            if (entity instanceof MCH_EntityAircraft) {
                MCH_EntityAircraft e = (MCH_EntityAircraft) entity;
                if (e.isMountedEntity(clientPlayer)) {
                    return;
                }

                if (e.isMountedSameTeamEntity(clientPlayer)) {
                    spotType = MCH_TargetType.SAME_TEAM_PLAYER;
                }
            } else if (entity instanceof EntityPlayer) {
                if (entity == clientPlayer || isPlayerMountedInAircraft(entity)) {
                    return;
                }

                if (clientPlayer.getTeam() != null && clientPlayer.isOnSameTeam((EntityLivingBase) entity)) {
                    spotType = MCH_TargetType.SAME_TEAM_PLAYER;
                }
            } else if (entity instanceof MCH_EntityGunner) {
                MCH_EntityGunner gunner = (MCH_EntityGunner) entity;
                int targetType = gunner.getTargetType();
                if (targetType == MCH_EntityGunner.TARGET_MONSTER) {
                    spotType = MCH_TargetType.SAME_TEAM_PLAYER;
                } else if (targetType == MCH_EntityGunner.TARGET_ENEMY) {
                    spotType = MCH_TargetType.OTHER_TEAM_PLAYER;
                }
            }

            if (spotType == MCH_TargetType.NONE && isSpotedEntity(entity)) {
                spotType = MCH_Multiplay.rangeFinderType(clientPlayer, entity);
            }

            if (MCH_FMURUtil.isSoldier(entity)) {
                Team t = MCH_FMURUtil.getSoldierTeam(entity);
                if (t == null) {
                    return;
                }
                if (clientPlayer.isOnTeam(t)) {
                    spotType = MCH_TargetType.SAME_TEAM_PLAYER;
                }
            }

            if (reserve == 100) {
                for (MCH_MarkEntityPos marker : entityPos) {
                    if (marker.entity == entity) return;
                }
                spotType = MCH_TargetType.POINT;
            }

            if (spotType != MCH_TargetType.NONE) {
                Integer entityId = null;
                if (spotType != MCH_TargetType.POINT) {
                    entityId = Integer.valueOf(entity.getEntityId());
                    if (markedEntityIds.contains(entityId)) {
                        return;
                    }
                }

                MCH_MarkEntityPos e1 = new MCH_MarkEntityPos(spotType.ordinal(), entity);
                if (!projectMarker(x, y, z, e1, nazo)
                    || (spotType != MCH_TargetType.POINT && !isFrontProjection(e1))) {
                    return;
                }
                if (spotType != MCH_TargetType.POINT && entity instanceof EntityPlayer && !MCH_FMURThermal.isHeatPass()) {
                    // Use the same render-relative feet position as the nameplate renderer.
                    e1.nameplateTop = WGCoreNameplates.screenTop((EntityPlayer) entity,
                        x, y - entity.height - 0.5D, z);
                }
                if (entityId != null && !markedEntityIds.add(entityId)) {
                    return;
                }
                entityPos.add(e1);
            }

        }
    }

    public static void addMarkEntityInfoPos(MCH_EntityInfo info, double x, double y, double z) {
        if (!collectingEntityMarkers || !isEnableEntityMarker() || info == null || info.entityId <= 0) {
            return;
        }
        EntityClientPlayerMP clientPlayer = s_minecraft.thePlayer;
        MCH_EntityAircraft ownAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(clientPlayer);
        Entity localEntity = clientPlayer != null && clientPlayer.worldObj != null
            ? clientPlayer.worldObj.getEntityByID(info.entityId) : null;
        if (clientPlayer == null
            || info.entityId == clientPlayer.getEntityId()
            || (ownAircraft != null && info.entityId == ownAircraft.getEntityId())
            || isPlayerMountedInAircraft(localEntity)
            || markedEntityIds.contains(Integer.valueOf(info.entityId))) {
            return;
        }

        MCH_TargetType type = snapshotMarkerType(clientPlayer.getTeam() == null ? null : clientPlayer.getTeam().getRegisteredName(),
                info.teamName, spotedEntity.containsKey(info.entityId));
        if (type == MCH_TargetType.NONE) return;
        MCH_MarkEntityPos marker = new MCH_MarkEntityPos(type.ordinal());
        if (!projectMarker(x, y, z, marker, false) || !isFrontProjection(marker)
            || !markedEntityIds.add(Integer.valueOf(info.entityId))) {
            return;
        }
        entityPos.add(marker);
    }

    static MCH_TargetType snapshotMarkerType(String playerTeam, String targetTeam, boolean spotted) {
        if (playerTeam != null && !playerTeam.isEmpty() && playerTeam.equals(targetTeam)) return MCH_TargetType.SAME_TEAM_PLAYER;
        if (!spotted) return MCH_TargetType.NONE;
        return targetTeam == null || targetTeam.isEmpty() ? MCH_TargetType.NO_TEAM_PLAYER : MCH_TargetType.OTHER_TEAM_PLAYER;
    }

    private static boolean projectMarker(double x, double y, double z, MCH_MarkEntityPos marker, boolean nazo) {
        matModel.clear();
        matProjection.clear();
        matViewport.clear();
        marker.pos.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matModel);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, matProjection);
        GL11.glGetInteger(GL11.GL_VIEWPORT, matViewport);
        return projectMarker(x, y, z, marker, nazo, matModel, matProjection, matViewport);
    }

    static boolean projectMarker(double x, double y, double z, MCH_MarkEntityPos marker, boolean nazo,
                                 FloatBuffer model, FloatBuffer projection, IntBuffer viewport) {
        marker.pos.clear();
        if (nazo) {
            if (!GLU.gluProject((float)z, (float)y, (float)x, model, projection, viewport, marker.pos)) {
                return false;
            }
            float projectedY = marker.pos.get(1);
            marker.pos.clear();
            if (!GLU.gluProject((float)x, (float)y, (float)z, model, projection, viewport, marker.pos)) {
                return false;
            }
            marker.pos.put(1, projectedY);
        } else if (!GLU.gluProject((float)x, (float)y, (float)z, model, projection, viewport, marker.pos)) {
            return false;
        }
        // Entity markers are HUD elements, so the camera's world far plane must not hide
        // a valid contact. Keep rejecting points behind the camera, but clamp forward
        // projections beyond the far plane into the visible window-depth range.
        if (marker.pos.get(2) >= 1.0F && isInFrontOfCamera(x, y, z, model)) {
            marker.pos.put(2, 0.999999F);
        }
        return isFinite(marker.pos.get(0)) && isFinite(marker.pos.get(1)) && isFinite(marker.pos.get(2));
    }

    private static boolean isInFrontOfCamera(double x, double y, double z, FloatBuffer model) {
        double eyeZ = (double)model.get(2) * x
            + (double)model.get(6) * y
            + (double)model.get(10) * z
            + (double)model.get(14);
        return eyeZ < 0.0D;
    }

    private static boolean isPlayerMountedInAircraft(Entity entity) {
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        if (MCH_EntityAircraft.getAircraft_RiddenOrControl(entity) != null) {
            return true;
        }
        if (entity.worldObj != null) {
            for (Object obj : entity.worldObj.loadedEntityList) {
                if (obj instanceof MCH_EntityAircraft && ((MCH_EntityAircraft)obj).isMountedEntity(entity)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isFrontProjection(MCH_MarkEntityPos marker) {
        float depth = marker.pos.get(2);
        return depth >= 0.0F && depth < 1.0F;
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static final class WGCoreNameplates {
        private static final Method SCREEN_TOP = findScreenTop();

        private static Method findScreenTop() {
            if (!Loader.isModLoaded("wgcore")) {
                return null;
            }
            try {
                return Class.forName("com.wdg.wgcore.client.nameplate.NameplateOverlayRenderer").getMethod(
                    "getNameplateScreenTop", EntityPlayer.class, double.class, double.class, double.class,
                    FloatBuffer.class, FloatBuffer.class, IntBuffer.class);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }

        private static float screenTop(EntityPlayer target, double x, double y, double z) {
            if (SCREEN_TOP != null) {
                try {
                    return (Float) SCREEN_TOP.invoke(null, target, x, y, z, matModel, matProjection, matViewport);
                } catch (ReflectiveOperationException | LinkageError unavailable) {
                    return Float.NaN;
                }
            }
            return Float.NaN;
        }
    }

    public static void clearMarkEntityPos() {
        entityPos.clear();
        markedEntityIds.clear();
        collectingEntityMarkers = false;
    }

    public static void beginEntityMarkerPass() {
        // FMUR swaps these two collections for secondary cameras. Keep their identity
        // and existing point markers, but rebuild entity markers for this view only.
        for (Iterator<MCH_MarkEntityPos> it = entityPos.iterator(); it.hasNext();) {
            if (it.next().type != MCH_TargetType.POINT.ordinal()) {
                it.remove();
            }
        }
        markedEntityIds.clear();
        collectingEntityMarkers = true;
    }

    public static void endEntityMarkerPass() {
        collectingEntityMarkers = false;
    }

    public static boolean isEnableEntityMarker() {
        if (MCH_Config.DisplayEntityMarker.prmBool && (Minecraft.getMinecraft().isSingleplayer() || MCH_ServerSettings.enableEntityMarker)) {
            return MCH_Config.EntityMarkerSize.prmDouble > 0.0D;
        }
        return false;
    }

    public static void drawRhombus(Tessellator tessellator, int dir, double x, double y, double z, double size, int color) {
        size *= 2.0D;
        tessellator.setColorRGBA_I(16777215 & color, color >> 24 & 255);
        double M = size / 3.0D;
        if ((dir & 1) != 0) {
            tessellator.addVertex(x - size, y, z);
            tessellator.addVertex(x - size + M, y - M, z);
            tessellator.addVertex(x - size, y, z);
            tessellator.addVertex(x - size + M, y + M, z);
        }

        if ((dir & 4) != 0) {
            tessellator.addVertex(x + size, y, z);
            tessellator.addVertex(x + size - M, y - M, z);
            tessellator.addVertex(x + size, y, z);
            tessellator.addVertex(x + size - M, y + M, z);
        }

        if ((dir & 8) != 0) {
            tessellator.addVertex(x, y - size, z);
            tessellator.addVertex(x + M, y - size + M, z);
            tessellator.addVertex(x, y - size, z);
            tessellator.addVertex(x - M, y - size + M, z);
        }

        if ((dir & 2) != 0) {
            tessellator.addVertex(x, y + size, z);
            tessellator.addVertex(x + M, y + size - M, z);
            tessellator.addVertex(x, y + size, z);
            tessellator.addVertex(x - M, y + size - M, z);
        }

    }

    public static void markPoint(int px, int py, int pz) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player != null && player.worldObj != null) {
            if (py < 1000) {
                MCH_ParticlesUtil.spawnMarkPoint(player, 0.5D + (double) px, 1.0D + (double) py, 0.5D + (double) pz);
            } else {
                MCH_ParticlesUtil.clearMarkPoint();
            }
        }

    }

    public void initGui() {
        super.initGui();
    }

    public boolean doesGuiPauseGame() {
        return false;
    }

    public boolean isDrawGui(EntityPlayer player) {
        return player != null && player.worldObj != null;
    }

    public void drawGui(EntityPlayer player, boolean isThirdPersonView) {
        GL11.glLineWidth((float) (MCH_Gui.scaleFactor * 2));
        if (this.isDrawGui(player)) {
            GL11.glDisable(3042);
            if (isEnableEntityMarker()) {
                this.drawMark();
            }

        }
    }

    /** Optional camera compositor entry; viewport dimensions are presentation metadata. */
    public void drawCameraGui(EntityPlayer player, boolean thirdPerson, int width, int height) {
        cameraWidth = width; cameraHeight = height;
        try { drawGui(player, thirdPerson); }
        finally { cameraWidth = 0; cameraHeight = 0; }
    }

    public void drawThermalGui(EntityPlayer player, boolean thirdPerson, int width, int height) {
        thermalCamera = true;
        try { drawCameraGui(player, thirdPerson, width, height); }
        finally { thermalCamera = false; }
    }

    void drawMark() {
        int[] COLOR_TABLE = new int[]{0, -808464433, -805371904, -805306624, -822018049, -805351649, -65536, 0};
        int scale = MCH_Gui.scaleFactor > 0 ? MCH_Gui.scaleFactor : 2;
        GL11.glEnable(3042);
        GL11.glDisable(3553);
        GL11.glBlendFunc(770, 771);
        GL11.glColor4b((byte) -1, (byte) -1, (byte) -1, (byte) -1);
        boolean depthTestEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        int DW = cameraWidth > 0 ? cameraWidth : super.mc.displayWidth;
        int DH = cameraHeight > 0 ? cameraHeight : super.mc.displayHeight;
        int DSW = DW / scale;
        int DSH = DH / scale;
        double x = 9999.0D;
        double z = 9999.0D;
        double y = 9999.0D;
        Tessellator tessellator = Tessellator.instance;

        for (int i = 0; i < 2; ++i) {
            if (i == 0) {
                tessellator.startDrawing(4);
            }

            for (Object entityPo : entityPos) {
                MCH_MarkEntityPos e = (MCH_MarkEntityPos) entityPo;
                int color = COLOR_TABLE[e.type];
                x = e.pos.get(0) / (float) scale;
                z = e.pos.get(2);
                y = e.pos.get(1) / (float) scale;
                if (!isFinite((float)x) || !isFinite((float)y) || !isFinite((float)z)
                    || (e.type < MCH_TargetType.POINT.ordinal() && (z < 0.0D || z >= 1.0D))) {
                    continue;
                }
                if (z < 1.0D) {
                    y = (double) DSH - y;
                } else if (x < (double) (DW / 2)) {
                    x = 10000.0D;
                } else if (x >= (double) (DW / 2)) {
                    x = -10000.0D;
                }

                double MARK_SIZE;
                if (i == 0) {
                    MARK_SIZE = MCH_Config.EntityMarkerSize.prmDouble;
                    if (isFinite(e.nameplateTop)) {
                        y = positionAboveNameplate(y, DSH - e.nameplateTop / scale);
                    }
                    if (e.type < MCH_TargetType.POINT.ordinal() && z < 1.0D && x >= 0.0D && x <= (double) DSW && y >= 0.0D && y <= (double) DSH) {
                        this.drawTriangle1(tessellator, x, y, MARK_SIZE, color);
                    }
                } else if (e.type == MCH_TargetType.POINT.ordinal() && e.entity != null) {
                    MARK_SIZE = MCH_Config.BlockMarkerSize.prmDouble;
                    double S;
                    if (z < 1.0D && x >= 0.0D && x <= (double) (DSW - 20) && y >= 0.0D && y <= (double) (DSH - 40)) {
                        if (!thermalCamera) {
                            S = super.mc.thePlayer.getDistanceToEntity(e.entity);
                            GL11.glEnable(3553);
                            this.drawCenteredString(String.format("%.0fm", S), (int) x, (int) (y + MARK_SIZE * 1.1D + 16.0D), color);
                            if (x >= (double) (DSW / 2 - 20) && x <= (double) (DSW / 2 + 20) && y >= (double) (DSH / 2 - 20) && y <= (double) (DSH / 2 + 20)) {
                                this.drawString(String.format("x : %.0f", e.entity.posX), (int) (x + MARK_SIZE + 18.0D), (int) y - 12, color);
                                this.drawString(String.format("y : %.0f", e.entity.posY), (int) (x + MARK_SIZE + 18.0D), (int) y - 4, color);
                                this.drawString(String.format("z : %.0f", e.entity.posZ), (int) (x + MARK_SIZE + 18.0D), (int) y + 4, color);
                            }
                        }

                        GL11.glDisable(3553);
                        tessellator.startDrawing(1);
                        drawRhombus(tessellator, 15, x, y, (double) super.zLevel, MARK_SIZE, color);
                    } else {
                        tessellator.startDrawing(1);
                        S = 30.0D;
                        if (x < S) {
                            drawRhombus(tessellator, 1, S, (double) (DSH / 2), (double) super.zLevel, MARK_SIZE, color);
                        } else if (x > (double) DSW - S) {
                            drawRhombus(tessellator, 4, (double) DSW - S, (double) (DSH / 2), (double) super.zLevel, MARK_SIZE, color);
                        }

                        if (y < S) {
                            drawRhombus(tessellator, 8, (double) (DSW / 2), S, (double) super.zLevel, MARK_SIZE, color);
                        } else if (y > (double) DSH - S * 2.0D) {
                            drawRhombus(tessellator, 2, (double) (DSW / 2), (double) DSH - S * 2.0D, (double) super.zLevel, MARK_SIZE, color);
                        }
                    }

                    tessellator.draw();
                }
            }

            if (i == 0) {
                tessellator.draw();
            }
        }

        GL11.glDepthMask(true);
        if (depthTestEnabled) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
        GL11.glEnable(3553);
        GL11.glDisable(3042);
    }

    static double positionAboveNameplate(double markerY, double nameplateTopY) {
        return Math.min(markerY, nameplateTopY + TRIANGLE_TIP_OFFSET - NAMEPLATE_GAP);
    }

    public void drawTriangle1(Tessellator tessellator, double x, double y, double size, int color) {
        tessellator.setColorRGBA_I(16777215 & color, color >> 24 & 255);
        double tipY = y - TRIANGLE_TIP_OFFSET;
        tessellator.addVertex(x + size / 2.0D, tipY - size, super.zLevel);
        tessellator.addVertex(x - size / 2.0D, tipY - size, super.zLevel);
        tessellator.addVertex(x, tipY, super.zLevel);
    }

    public void drawTriangle2(Tessellator tessellator, double x, double y, double size, int color) {
        tessellator.setColorRGBA_I(8355711 & color, color >> 24 & 255);
        tessellator.addVertex(x + size / 2.0D, y - 10.0D - size, super.zLevel);
        tessellator.addVertex(x - size / 2.0D, y - 10.0D - size, super.zLevel);
        tessellator.addVertex(x - size / 2.0D, y - 10.0D - size, super.zLevel);
        tessellator.addVertex(x + 0.0D, y - 10.0D, super.zLevel);
        tessellator.addVertex(x + 0.0D, y - 10.0D, super.zLevel);
        tessellator.addVertex(x + size / 2.0D, y - 10.0D - size, super.zLevel);
    }

}
