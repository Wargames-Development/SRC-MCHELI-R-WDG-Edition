package mcheli.render;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import mcheli.MCH_Camera;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.MCH_MOD;
import mcheli.MCH_RadarDebug;
import mcheli.MCH_RadarSignature;
import mcheli.MCH_RWRThreatClientTracker;
import mcheli.MCH_RWRThreatEvent;
import mcheli.MCH_RWRThreatTable;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.hud.VehicleHudViewport;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.network.packets.PacketRadarLockState;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_EntityPlane;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.hud.VehicleHudProfile;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vehicle.MCH_VehicleInfoManager;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_IGuidanceSystem;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponGuidanceSystem;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_MOD;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureManager;
import mcheli.wrapper.W_TextureUtil;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Collections;
import java.util.Comparator;

public class MCH_RenderRWR {

    private static final ResourceLocation RWR = new ResourceLocation(W_MOD.DOMAIN, "textures/rwr.png");
    private static final ResourceLocation RWR_HELI = new ResourceLocation(W_MOD.DOMAIN, "textures/rwr_heli.png");
    private static final ResourceLocation RWR_TANK = new ResourceLocation(W_MOD.DOMAIN, "textures/rwr_tank.png");
    private static final ResourceLocation RWR_FAC = new ResourceLocation(W_MOD.DOMAIN, "textures/rwr_fac.png");
    private static final ResourceLocation RWR_jammed = new ResourceLocation(W_MOD.DOMAIN, "textures/rwr_jammed.png");
    private static final ResourceLocation[] CIRCLE_TEXTURES = {RWR, RWR_HELI, RWR_TANK, RWR_FAC, RWR_jammed};

    public static void preloadCircleTextures(TextureManager manager) {
        for (ResourceLocation texture : CIRCLE_TEXTURES) W_TextureUtil.preload(manager, texture);
    }
    private static final int RADAR_UI_COLOR_AMBER = 0xFFE400;
    private static final int RADAR_UI_COLOR_GREEN = 0x00FF00;
    private static final double PLANE_UI_BASE_WIDTH = 960.0D;
    private static final double PLANE_UI_BASE_HEIGHT = 500.0D;
    private static final int RADAR_TITLE_Y = 4;
    private static final int RADAR_RANGE_GAP = 11;
    private static final int RADAR_SWEEP_GAP = 14;
    private static final int _RWR_SIZE = 180;
    private static final int _RWR_CENTER_X = 100;
    private static final int _RWR_CENTER_Y = 280;
    private static final double SCREEN_HEIGHT_ADAPT_CONSTANT = 520;
    private static final int EMPLACEMENT_RADAR_SIZE = 128;
    private static final int EMPLACEMENT_RADAR_MARGIN = 8;
    private static final int RWR_SCAN_EVENT_TTL = 40;
    private static final int RWR_LOCK_SOUND_INTERVAL = 24;
    private static final int MISSILE_SOUND_INTERVAL = 4;
    private static final int RWR_LOCK_HEARTBEAT_INTERVAL = 10;
    private static final int RWR_EVENT_MAX_ROWS = 4;
    private static final String RWR_SCAN_SOUND = "rwr_scan";
    private static final String RWR_LOCK_SOUND = "rwr_lock";
    // Keep radar tracking quieter than the full-volume alert_radar missile warning.
    private static final float RWR_LOCK_SOUND_VOLUME = 0.20F;
    private static final String RWR_SCAN_SOUND_FALLBACK = "alert";
    private static final String RWR_LOCK_SOUND_FALLBACK = "locked";
    private static final int RWR_LOCK_BLINK_TICK = 5;
    private static final int RWR_MSL_BLINK_TICK = 3;

    private static final double _MIN_DISTANCE = 50.0;  // 最小显示距离（米）
    private static final double _MAX_DISTANCE = 4096.0; // 雷达/火控最大处理距离（米）
    private static final double _RWR_RING_MAX_DISTANCE = 4096.0; // 仅RWR威胁环的显示最大距离（米）
    private static final double AIR_SPEED_GATE_BLOCK_PER_TICK = 0.5D / 3.0D;
    private static final double AIR_SPEED_GATE_SQ = AIR_SPEED_GATE_BLOCK_PER_TICK * AIR_SPEED_GATE_BLOCK_PER_TICK;
    private static final int _MIN_RADIUS = 30;          // 最小显示半径（像素
    private static final Map<Integer, Map<Integer, RadarContact>> radarContactCache = new HashMap<Integer, Map<Integer, RadarContact>>();
    private static final Map<Integer, Long> radarLastDecayTick = new HashMap<Integer, Long>();
    private static final Map<Integer, Long> radarLastScanSlot = new HashMap<Integer, Long>();
    private static final Map<Integer, Long> radarLastAcmScanSlot = new HashMap<Integer, Long>();
    private static final Map<Integer, RadarTrackState> radarTrackStateMap = new HashMap<Integer, RadarTrackState>();
    private static final Map<Integer, Long> radarLockHeartbeatLastSendTick = new HashMap<Integer, Long>();
    private static final Map<Integer, Long> dataLinkWatchLastLogTick = new HashMap<Integer, Long>();
    private static final Map<Integer, Long> rwrLastScanSoundTickMap = new HashMap<Integer, Long>();
    private static MCH_EntityAircraft warningAircraft;
    private static MCH_RWRThreatTable warningTable;
    private static int lockTicks;
    private static int missileTicks;
    private static int soundCooldown;
    private static boolean missilePlaying;
    private static boolean playedLockSound;
    private static ISound warningSound;
    private static final Map<Integer, RwrHudState> rwrHudStateMap = new HashMap<Integer, RwrHudState>();
    private static final Map<Integer, Map<Integer, ArmBvrContact>> armBvrContactCache = new HashMap<Integer, Map<Integer, ArmBvrContact>>();
    private static final Map<Integer, ArmTrackState> armTrackStateMap = new HashMap<Integer, ArmTrackState>();
    private static boolean radarSelectKeyPrevDown = false;
    private static boolean radarAcmKeyPrevDown = false;
    private static boolean armSelectKeyPrevDown = false;
    private static boolean armTrackKeyPrevDown = false;
    private static final int ARM_BVR_BASE_COLOR = 0xFEE400;
    private static final int ARM_BVR_STT_COLOR = 0xFFF27A;
    private static final int ARM_BVR_REFRESH_MIN_TICK = 3;
    private static final int ARM_TRACK_LOCK_GUARD_TICK = 8;
    private static final int ARM_TRACK_LOST_GRACE_TICK = 10;
    private static final int ARM_TRACK_UNLOCK_INPUT_GUARD_TICK = 10;

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        //获取基本信息
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        World world = mc.theWorld;
        if (player == null || world == null) return;

        //获取玩家机载武器
        MCH_EntityAircraft ac = null;
        if (player.ridingEntity instanceof MCH_EntityAircraft) {
            ac = (MCH_EntityAircraft) player.ridingEntity;
        } else if (player.ridingEntity instanceof MCH_EntitySeat) {
            ac = ((MCH_EntitySeat) player.ridingEntity).getParent();
        } else if (player.ridingEntity instanceof MCH_EntityUavStation) {
            ac = ((MCH_EntityUavStation) player.ridingEntity).getControlAircract();
        }

        if (ac == null || ac.getAcInfo() == null) {
            return;
        }
        VehicleHudViewport sc = new VehicleHudViewport(mc.displayWidth, mc.displayHeight, event.resolution.getScaleFactor());
        GL11.glPushMatrix();
        try {
            sc.applyScale();
            renderPanels(mc, sc, ac, player, world, event.partialTicks);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderPanels(Minecraft mc, VehicleHudViewport sc, MCH_EntityAircraft ac, EntityPlayer player,
                              World world, float partialTicks) {
        boolean tank = ac instanceof MCH_EntityTank;
        // Ships keep the warning audio without reserving space for the ring or LCK/TRK boxes.
        if (ac instanceof MCH_EntityShip && ac.getAcInfo().hasRWR) {
            updateRwrHudState(ac, world.getTotalWorldTime());
        }
        boolean hasLegacyRwr = showsLegacyRwr(ac);
        boolean enableRadarPanel = ac.getAcInfo().enableRadar;
        if (tank && enableRadarPanel && hasLegacyRwr) {
            hasLegacyRwr = false;
        }
        if (enableRadarPanel && !ac.isRadarEnabledRuntime()) {
            handleRadarPowerStateChanged(ac, false);
        }
        if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION || ac.isAirToGroundGunnerMode(player)) {
            return;
        }
        if (enableRadarPanel && ac.isRadarEnabledRuntime()) {
            renderRadarScanPanel(mc, sc, player, ac, partialTicks);
            if (isStationaryEmplacement(ac)) {
                if (hasLegacyRwr) updateRwrHudState(ac, world.getTotalWorldTime());
                return;
            }
            if (tank) {
                return;
            }
        }
        if (!hasLegacyRwr) {
            return;
        }

        LegacyRwrLayout layout = legacyRwrLayout(ac, sc.layoutWidth, sc.layoutHeight);
        if (layout == null) return;
        ResourceLocation rwr = tank ? RWR_TANK : ac instanceof MCH_EntityHeli ? RWR_HELI
            : ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat ? RWR_FAC : RWR;
        GL11.glPushMatrix();
        try {
            drawRWRCircle(layout.x, layout.y, sc, rwr, layout.size);
            if (ac.jammingTick > 0) {
                drawRWRCircle(layout.x, layout.y, sc, RWR_jammed, layout.size);
            }
            long nowTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
            RwrHudState hudState = updateRwrHudState(ac, nowTick);
            renderRwrThreatRing(mc, sc, ac, player, layout.x, layout.y, layout.size, partialTicks, hudState, nowTick);
            if (layout.hasIndicators) {
                drawLockIndicators(mc, layout.x, layout.y + layout.radius, layout.radius, hasOutgoingLock(ac, player),
                    hudState.ownMissileTracking, hudState.lockUntilTick >= nowTick, hudState.missileUntilTick >= nowTick, nowTick);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static LegacyRwrLayout legacyRwrLayout(MCH_EntityAircraft ac, int width, int height) {
        if (isStationaryEmplacement(ac)) {
            LegacyRwrLayout layout = leftRadarLayout(width, height);
            return layout.size > 0 ? layout : null;
        }
        boolean tank = ac instanceof MCH_EntityTank;
        boolean floatPlane = ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat;
        boolean flightGauges = (ac instanceof MCP_EntityPlane || ac instanceof MCH_EntityHeli) && !ac.getAcInfo().isFloat;
        int size = floatPlane ? 160 : tank ? 100 : _RWR_SIZE;
        double x = height * ((floatPlane ? 220 : _RWR_CENTER_X) / SCREEN_HEIGHT_ADAPT_CONSTANT);
        double y = height * ((floatPlane ? 370 : tank ? 340 : _RWR_CENTER_Y) / SCREEN_HEIGHT_ADAPT_CONSTANT);
        double bottom = height - (flightGauges ? 130.0D : tank ? 111.0D : 24.0D);
        int sizeLimit = (int) (Math.min(bottom - 8.0D, width - 16.0D) * SCREEN_HEIGHT_ADAPT_CONSTANT / height);
        size = Math.min(size * 6 / 5, sizeLimit);
        if (ac instanceof MCP_EntityPlane && !floatPlane
            && (ac.getAcInfo().hudProfile == VehicleHudProfile.MODERN_FIGHTER || !((MCP_EntityPlane) ac).getPlaneInfo().haveRotor())) {
            size = size * 3 / 4;
        }
        if (size <= 0) return null;
        double radius = height * (size / SCREEN_HEIGHT_ADAPT_CONSTANT) * 0.5D;
        x = tank ? radius + 8.0D : Math.max(radius + 8.0D, Math.min(x, width - radius - 8.0D));
        y = Math.min(flightGauges ? height * 0.66D : y, bottom - radius);
        boolean hasIndicators = !tank || (ac.getAcInfo().hudProfile != VehicleHudProfile.ABRAMS
            && !"MBT".equalsIgnoreCase(ac.getAcInfo().nameOnAdvancedAARadar));
        return new LegacyRwrLayout(x, y, radius, size, hasIndicators);
    }

    public static int legacyRwrRightEdge(MCH_EntityAircraft ac, EntityPlayer player, VehicleHudViewport resolution, int top, int bottom) {
        if (top >= bottom || MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION
            || ac.isAirToGroundGunnerMode(player)) return 0;
        boolean leftScan = ac.getAcInfo().enableRadar && ac.isRadarEnabledRuntime() && usesLeftRadarPanel(ac);
        if (leftScan) return leftScanRightEdge(ac, resolution, top, bottom);
        if ((ac instanceof MCH_EntityTank && ac.getAcInfo().enableRadar) || !showsLegacyRwr(ac)) return 0;
        int width = resolution.layoutWidth;
        int height = resolution.layoutHeight;
        LegacyRwrLayout layout = legacyRwrLayout(ac, width, height);
        if (layout == null || layout.size <= 0) return 0;
        double right = 0;
        if (bottom > layout.y - layout.radius && top < layout.y + layout.radius) right = layout.x + layout.radius;
        int indicatorsY = (int) Math.ceil(layout.y + layout.radius) + 4;
        if (layout.hasIndicators && bottom > indicatorsY && top < indicatorsY + 14) {
            right = Math.max(right, Math.round(layout.x) + 3 + lockIndicatorWidth(layout.radius));
        }
        return (int) Math.ceil(right);
    }

    private static boolean isStationaryEmplacement(MCH_EntityAircraft ac) {
        return ac instanceof MCH_EntityVehicle && !((MCH_EntityVehicle) ac).getVehicleInfo().isEnableMove;
    }

    private static boolean usesLeftRadarPanel(MCH_EntityAircraft ac) {
        return ac instanceof MCH_EntityShip || isStationaryEmplacement(ac) || VehicleHudProfile.usesSpaaHud(ac)
            || (ac instanceof MCH_EntityTank && "s300".equalsIgnoreCase(ac.getAcInfo().name));
    }

    private static LegacyRwrLayout leftRadarLayout(int width, int height) {
        return leftRadarLayout(width, height, 0);
    }

    private static LegacyRwrLayout leftRadarLayout(int width, int height, int headerWidth) {
        double availableWidth = Math.max(0.0D, width / 3.0D - EMPLACEMENT_RADAR_MARGIN);
        double maxDiameter = headerWidth > 0 ? Math.min(availableWidth, headerWidth) : availableWidth;
        int size = Math.min(EMPLACEMENT_RADAR_SIZE, (int) (maxDiameter * SCREEN_HEIGHT_ADAPT_CONSTANT / height));
        double radius = height * size / SCREEN_HEIGHT_ADAPT_CONSTANT / 2.0D;
        double centerX = EMPLACEMENT_RADAR_MARGIN + (headerWidth > 0 ? headerWidth / 2.0D : radius);
        return new LegacyRwrLayout(centerX, height / 2.0D, radius, size, true);
    }

    private static int leftScanRightEdge(MCH_EntityAircraft ac, VehicleHudViewport resolution, int top, int bottom) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.fontRenderer == null) return 0;
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        boolean acmMode = state != null && state.acmMode;
        boolean tracking = state != null && state.trackingTargetId > 0;
        double maxDistance = radarPanelMaxDistance(ac);
        double range = acmMode ? radarPanelAcmDistance(ac, maxDistance) : maxDistance;
        String title = radarPanelTitle(getRadarSearchType(ac), acmMode, tracking);
        String scaleText = radarPanelRangeText(mc, ac.getAcInfo().radarScanAzimuthDeg, range);
        int headerWidth = radarHeaderWidth(mc, title, scaleText);
        LegacyRwrLayout layout = leftRadarLayout(resolution.layoutWidth, resolution.layoutHeight, headerWidth);
        int titleY = radarPanelTitleY(layout.y, layout.radius, true);
        return top < layout.y + layout.radius && bottom > titleY ? EMPLACEMENT_RADAR_MARGIN + headerWidth : 0;
    }

    private static final class LegacyRwrLayout {
        final double x, y, radius;
        final int size;
        final boolean hasIndicators;

        LegacyRwrLayout(double x, double y, double radius, int size, boolean hasIndicators) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.size = size;
            this.hasIndicators = hasIndicators;
        }
    }

    private static boolean hasOutgoingLock(MCH_EntityAircraft ac, EntityPlayer player) {
        if (isArmNarrowBandCurrentWeapon(ac, player) && getArmTrackingTargetId(ac) > 0) return true;
        if (ac.getAcInfo().enableRadar && ac.isRadarEnabledRuntime()) {
            if (getRadarTrackingTargetId(ac) > 0) return true;
        } else if (ac.getAcInfo().enableBVR && MCH_RenderLeadCircle.getFireControlLockedTargetId() > 0
            && MCH_EntityInfoClientTracker.getEntityInfo(MCH_RenderLeadCircle.getFireControlLockedTargetId()) != null) {
            return true;
        }
        MCH_WeaponSet set = ac.getCurrentWeapon(player);
        MCH_WeaponBase weapon = set == null ? null : set.getCurrentWeapon();
        MCH_IGuidanceSystem guidance = weapon == null ? null : weapon.getGuidanceSystem();
        return guidance instanceof MCH_WeaponGuidanceSystem && ((MCH_WeaponGuidanceSystem) guidance).isLockComplete();
    }

    private static void drawLockIndicators(Minecraft mc, double center, double ringBottom, double radius,
                                           boolean ownLock, boolean ownMissile, boolean incomingLock, boolean incomingMissile,
                                           long nowTick) {
        int y = (int) Math.ceil(ringBottom) + 4;
        int width = lockIndicatorWidth(radius);
        int mid = (int) Math.round(center);
        int lockFill = indicatorFill(ownLock, incomingLock && ((nowTick / RWR_LOCK_BLINK_TICK) & 1L) == 0);
        int trackFill = indicatorFill(ownMissile, incomingMissile && ((nowTick / RWR_MSL_BLINK_TICK) & 1L) == 0);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            drawLockIndicator(mc, "LCK", mid - width - 3, y, width, lockFill);
            drawLockIndicator(mc, "TRK", mid + 3, y, width, trackFill);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static int lockIndicatorWidth(double radius) {
        return Math.max(24, (int) (radius * 0.74D));
    }

    private static int indicatorFill(boolean outgoing, boolean incomingPulse) {
        return incomingPulse ? 0x44ff3434 : outgoing ? 0x4400ff00 : 0;
    }

    private static void drawLockIndicator(Minecraft mc, String label, int x, int y, int width, int fill) {
        int color = 0xff00ff00;
        int right = x + width;
        int bottom = y + 14;
        if (fill != 0) Gui.drawRect(x + 1, y + 1, right - 1, bottom - 1, fill);
        Gui.drawRect(x, y, right, y + 1, color);
        Gui.drawRect(x, bottom - 1, right, bottom, color);
        Gui.drawRect(x, y + 1, x + 1, bottom - 1, color);
        Gui.drawRect(right - 1, y + 1, right, bottom - 1, color);
        mc.fontRenderer.drawStringWithShadow(label, x + (width - mc.fontRenderer.getStringWidth(label)) / 2, y + 3, color);
    }

    private void renderRwrThreatRing(Minecraft mc, VehicleHudViewport sc, MCH_EntityAircraft ac, EntityPlayer player,
                                     double centerX, double centerY, int rwrSize, float partialTicks, RwrHudState state, long nowTick) {
        if (mc == null || sc == null || ac == null || player == null || ac.worldObj == null) {
            return;
        }
        double halfSize = sc.layoutHeight * (rwrSize / SCREEN_HEIGHT_ADAPT_CONSTANT) * 0.5D;
        double outerRadius = halfSize * 0.88D;
        double innerRadius = Math.max(10.0D, outerRadius * 0.22D);
        double minDistance = _MIN_DISTANCE;
        double maxDistance = _RWR_RING_MAX_DISTANCE;
        if (ac.getAcInfo() != null && ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        if (maxDistance <= minDistance) {
            minDistance = Math.max(0.0D, maxDistance - 50.0D);
        }
        List<RwrThreatPlot> plots = new ArrayList<RwrThreatPlot>();
        List<MCH_RWRThreatEvent> events = MCH_RWRThreatClientTracker.getEvents(ac.getEntityId());
        for (MCH_RWRThreatEvent evt : events) {
            if (evt == null || evt.emitterId == ac.getEntityId()) {
                continue;
            }
            String name = normalizeRwrSourceName(evt.sourceName);
            if (name.isEmpty() || "?".equals(name)) {
                continue;
            }
            double distance = evt.distanceMeters > 0.0F ? evt.distanceMeters
                : (maxDistance - MCH_RWRThreatEvent.clamp01(evt.strength) * (maxDistance - minDistance));
            if (distance <= 1.0E-4D) {
                continue;
            }
            distance = Math.max(minDistance, Math.min(maxDistance, distance));
            double rangeNorm = (distance - minDistance) / Math.max(1.0D, maxDistance - minDistance);
            rangeNorm = Math.max(0.0D, Math.min(1.0D, rangeNorm));
            double ringRadius = innerRadius + (outerRadius - innerRadius) * rangeNorm;
            double ang = Math.toRadians(evt.bearingDeg - 90.0D);
            double px = centerX + Math.cos(ang) * ringRadius;
            double py = centerY + Math.sin(ang) * ringRadius;
            boolean isMsl = evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE || evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK;
            int color = resolveThreatColor(evt, nowTick);
            if (isMsl && state != null && state.missileUntilTick >= nowTick) {
                boolean strong = ((nowTick / RWR_MSL_BLINK_TICK) & 1L) == 0L;
                color = strong ? 0xFF2D2D : 0xCC3030;
            }
            plots.add(new RwrThreatPlot(px, py, color, name, isMsl, distance));
        }
        if (plots.isEmpty()) {
            return;
        }
        Collections.sort(plots, new Comparator<RwrThreatPlot>() {
            @Override
            public int compare(RwrThreatPlot a, RwrThreatPlot b) {
                return Double.compare(b.distance, a.distance);
            }
        });
        int maxPlots = Math.min(12, plots.size());
        for (int i = 0; i < maxPlots; i++) {
            RwrThreatPlot p = plots.get(i);
            drawRadarText(mc, sc, p.label, p.x, p.y, p.color, true, 0.90F);
        }
    }

    private static int resolveThreatColor(MCH_RWRThreatEvent evt, long nowTick) {
        byte threatMode = evt.threatMode;
        if (threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE || threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK) {
            boolean strong = ((nowTick / RWR_MSL_BLINK_TICK) & 1L) == 0L;
            return strong ? 0xFF2D2D : 0xCC3030;
        }
        if (threatMode == MCH_RWRThreatEvent.MODE_STT) {
            return 0xFF4A4A;
        }
        if (threatMode == MCH_RWRThreatEvent.MODE_TRACK) {
            return 0xFF8A3A;
        }
        if (evt.emitterKind == MCH_RWRThreatEvent.EMITTER_AIRCRAFT) {
            return RADAR_UI_COLOR_GREEN;
        }
        return RADAR_UI_COLOR_AMBER;
    }

    private boolean isRwrEmitterThreat(MCH_EntityAircraft emitter, MCH_EntityAircraft target) {
        if (emitter == null || target == null || emitter == target || emitter.getAcInfo() == null || target.getAcInfo() == null) {
            return false;
        }
        if (!emitter.getAcInfo().enableRadar || !emitter.isRadarEnabledRuntime() || emitter.isDestroyed() || !isAircraftMannedForEmissionAnySeat(emitter)) {
            return false;
        }
        double maxRange = emitter.getAcInfo().radarMaxTargetRange > 0.0F ? emitter.getAcInfo().radarMaxTargetRange : _MAX_DISTANCE;
        float scanAz = Math.max(0.0F, Math.min(360.0F, emitter.getAcInfo().radarScanAzimuthDeg));
        float scanEl = Math.max(0.0F, Math.min(180.0F, emitter.getAcInfo().radarScanElevationDeg));
        if (scanAz <= 0.0F || scanEl <= 0.0F) {
            return false;
        }
        double dx = target.posX - emitter.posX;
        double dy = target.posY - emitter.posY;
        double dz = target.posZ - emitter.posZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < _MIN_DISTANCE * _MIN_DISTANCE || distSq > maxRange * maxRange) {
            return false;
        }
        double yaw = Math.toRadians(interpolate(emitter.rotationYaw, emitter.prevRotationYaw, 1.0F));
        double pitch = Math.toRadians(interpolate(emitter.rotationPitch, emitter.prevRotationPitch, 1.0F));
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double forwardPitch = Math.toDegrees(Math.atan2(fy, Math.sqrt(fx * fx + fz * fz)));
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz <= 1.0E-6D) {
            horiz = 1.0E-6D;
        }
        double targetPitch = Math.toDegrees(Math.atan2(dy, horiz));
        double relElev = targetPitch - forwardPitch;
        double fhl = Math.sqrt(fx * fx + fz * fz);
        if (fhl <= 1.0E-6D) {
            return false;
        }
        double fhx = fx / fhl;
        double fhz = fz / fhl;
        double thx = dx / horiz;
        double thz = dz / horiz;
        double dot = fhx * thx + fhz * thz;
        dot = Math.max(-1.0D, Math.min(1.0D, dot));
        double relAz = Math.toDegrees(Math.acos(dot));
        double crossY = fhx * thz - fhz * thx;
        if (crossY < 0.0D) {
            relAz = -relAz;
        }
        return Math.abs(relAz) <= scanAz * 0.5D && Math.abs(relElev) <= scanEl * 0.5D;
    }

    private boolean isAircraftMannedForEmissionAnySeat(MCH_EntityAircraft ac) {
        if (ac == null) {
            return false;
        }
        if (ac.getRiddenByEntity() != null) {
            return true;
        }
        for (int sid = 1; sid <= ac.getSeatNum(); sid++) {
            if (ac.getEntityBySeatId(sid) != null) {
                return true;
            }
        }
        return false;
    }

    private static class RwrThreatPlot {
        final double x;
        final double y;
        final int color;
        final String label;
        final boolean isMissile;
        final double distance;

        RwrThreatPlot(double x, double y, int color, String label, boolean isMissile, double distance) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.label = label;
            this.isMissile = isMissile;
            this.distance = distance;
        }
    }

    private static RwrHudState updateRwrHudState(MCH_EntityAircraft ac, long nowTick) {
        int aircraftId = ac.getEntityId();
        boolean shouldWatchLog = MCH_RadarDebug.isRwrWatchEnabled()
            && nowTick % Math.max(1, MCH_RadarDebug.getRwrWatchIntervalTick()) == 0L;
        RwrHudState state = rwrHudStateMap.get(aircraftId);
        if (state == null) {
            state = new RwrHudState();
            rwrHudStateMap.put(aircraftId, state);
        }
        state.ownMissileTracking = false;
        MCH_RWRThreatTable table = MCH_RWRThreatClientTracker.getTable(aircraftId);
        if (table == null || table.events == null) {
            state.scanEvents.clear();
            state.lockSourceName = "";
            state.lockUntilTick = -1L;
            state.missileSourceName = "";
            state.missileUntilTick = -1L;
            if (shouldWatchLog) {
                MCH_RadarDebug.appendManual(
                    "RWRWATCH acId=%d tick=%d table=empty scanPulse=false scanSound=false lockSound=false lock=false msl=false",
                    aircraftId, nowTick
                );
            }
            return state;
        }
        state.scanEvents.clear();
        state.lockSourceName = "";
        state.lockUntilTick = -1L;
        state.missileSourceName = "";
        state.missileUntilTick = -1L;
        Map<Integer, Integer> newSearchTtlByEmitter = new HashMap<Integer, Integer>();
        boolean scanPulseTriggered = false;

        for (MCH_RWRThreatEvent evt : table.events) {
            if (evt == null || evt.ttlTick <= 0) {
                continue;
            }
            long until = nowTick + evt.ttlTick;
            String source = normalizeRwrSourceName(evt.sourceName);
            if (evt.threatMode == MCH_RWRThreatEvent.MODE_OWN_MISSILE_TRACK) {
                state.ownMissileTracking = true;
            } else if (evt.threatMode == MCH_RWRThreatEvent.MODE_SEARCH) {
                Long old = state.scanEvents.get(source);
                if (old == null || until > old.longValue()) {
                    state.scanEvents.put(source, until);
                }
                Integer prevTtl = state.searchTtlByEmitter.get(evt.emitterId);
                if (prevTtl == null || evt.ttlTick > prevTtl.intValue() + 1) {
                    scanPulseTriggered = true;
                }
                newSearchTtlByEmitter.put(evt.emitterId, evt.ttlTick);
            } else if (evt.threatMode == MCH_RWRThreatEvent.MODE_TRACK || evt.threatMode == MCH_RWRThreatEvent.MODE_STT) {
                if (until > state.lockUntilTick) {
                    state.lockUntilTick = until;
                    state.lockSourceName = source;
                }
            } else if (evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE || evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK) {
                if (until > state.missileUntilTick) {
                    state.missileUntilTick = until;
                    state.missileSourceName = source;
                }
            }
        }

        while (state.scanEvents.size() > RWR_EVENT_MAX_ROWS) {
            String oldest = state.scanEvents.keySet().iterator().next();
            state.scanEvents.remove(oldest);
        }
        state.searchTtlByEmitter.clear();
        state.searchTtlByEmitter.putAll(newSearchTtlByEmitter);
        boolean playedScanSound = false;
        if (scanPulseTriggered && !missilePlaying && soundCooldown == 0) {
            long lastScanSound = rwrLastScanSoundTickMap.containsKey(aircraftId) ? rwrLastScanSoundTickMap.get(aircraftId) : -RWR_SCAN_EVENT_TTL;
            if (nowTick - lastScanSound >= 2L) {
                playedScanSound = playRwrSoundWithFallback(ac, RWR_SCAN_SOUND, RWR_SCAN_SOUND_FALLBACK);
                if (playedScanSound) {
                    rwrLastScanSoundTickMap.put(aircraftId, nowTick);
                }
            }
        }
        if (shouldWatchLog) {
            MCH_RadarDebug.appendManual(
                "RWRWATCH acId=%d tick=%d events=%d scanRows=%d scanPulse=%s scanSound=%s lockSound=%s lock=%s lockSrc=%s lockTtl=%d msl=%s mslSrc=%s mslTtl=%d scanSrc=%s",
                aircraftId,
                nowTick,
                table.events.size(),
                state.scanEvents.size(),
                String.valueOf(scanPulseTriggered),
                String.valueOf(playedScanSound),
                String.valueOf(playedLockSound),
                String.valueOf(state.lockUntilTick >= nowTick && !state.lockSourceName.isEmpty()),
                state.lockSourceName.isEmpty() ? "-" : state.lockSourceName,
                state.lockUntilTick >= nowTick ? (state.lockUntilTick - nowTick) : -1L,
                String.valueOf(state.missileUntilTick >= nowTick && !state.missileSourceName.isEmpty()),
                state.missileSourceName.isEmpty() ? "-" : state.missileSourceName,
                state.missileUntilTick >= nowTick ? (state.missileUntilTick - nowTick) : -1L,
                state.scanEvents.keySet().toString()
            );
        }
        return state;
    }

    // Use one cockpit sound channel so even a long resource-pack sample can be interrupted.
    public static void tickWarnings(MCH_EntityAircraft ac, boolean notifiedLock) {
        if (ac != null && (ac.isDestroyed() || ac.getAcInfo() == null)) ac = null;
        playedLockSound = false;
        if (ac != warningAircraft) {
            stopWarning();
            warningAircraft = ac;
            warningTable = null;
            lockTicks = missileTicks = soundCooldown = 0;
            missilePlaying = false;
        }
        if (ac == null) return;

        // A hidden radar panel must not leave an old selection or lock active.
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        if (state != null && (state.trackingTargetId > 0 || state.selectedTargetId > 0)) {
            decayRadarContactsStatic(ac.getEntityId(), ac.worldObj.getTotalWorldTime());
            dropLostStealthContact(ac, state, state.trackingTargetId);
            if (state.selectedTargetId != state.trackingTargetId) {
                dropLostStealthContact(ac, state, state.selectedTargetId);
            }
        }

        MCH_RWRThreatTable table = MCH_RWRThreatClientTracker.getTable(ac.getEntityId());
        // Count down once per tick. Rendering the same snapshot must not extend a warning.
        if (table != warningTable) {
            warningTable = table;
            lockTicks = missileTicks = 0;
            if (table != null && table.events != null && (showsLegacyRwr(ac)
                || (ac instanceof MCH_EntityShip && ac.getAcInfo().hasRWR))) {
                for (MCH_RWRThreatEvent event : table.events) {
                    if (event == null) continue;
                    if (event.threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE
                        || event.threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK) {
                        missileTicks = Math.max(missileTicks, event.ttlTick);
                    } else if (event.threatMode == MCH_RWRThreatEvent.MODE_TRACK
                        || event.threatMode == MCH_RWRThreatEvent.MODE_STT) {
                        lockTicks = Math.max(lockTicks, event.ttlTick);
                    }
                }
            }
        }

        boolean missile = missileTicks > 0 || (ac.missileDetector != null && ac.missileDetector.hasClientMissileWarning());
        if (missile != missilePlaying) {
            stopWarning();
            missilePlaying = missile;
            soundCooldown = 0;
        }
        if (soundCooldown > 0) --soundCooldown;
        if (soundCooldown == 0) {
            if (missile) {
                byte type = ac.missileDetector != null ? ac.missileDetector.missileLockType : 0;
                boolean radar = type == 1 || type == 3 || (missileTicks > 0 && type != 2);
                playRwrSoundWithFallback(ac, radar ? "alert_radar" : "alert", radar ? "alert" : null);
                soundCooldown = MISSILE_SOUND_INTERVAL;
            } else if (lockTicks > 0 || notifiedLock) {
                playedLockSound = playRwrSoundWithFallback(ac, lockTicks > 0 ? RWR_LOCK_SOUND : RWR_LOCK_SOUND_FALLBACK,
                    lockTicks > 0 ? RWR_LOCK_SOUND_FALLBACK : null);
                soundCooldown = RWR_LOCK_SOUND_INTERVAL;
            }
        }
        if (lockTicks > 0) --lockTicks;
        if (missileTicks > 0) --missileTicks;
    }

    private static void stopWarning() {
        if (warningSound != null) {
            Minecraft.getMinecraft().getSoundHandler().stopSound(warningSound);
            warningSound = null;
        }
    }

    private static boolean playRwrSoundWithFallback(MCH_EntityAircraft ac, String primary, String fallback) {
        boolean lockWarning = RWR_LOCK_SOUND.equals(primary) || RWR_LOCK_SOUND_FALLBACK.equals(primary);
        ResourceLocation sound = new ResourceLocation(W_MOD.DOMAIN, primary);
        if (Minecraft.getMinecraft().getSoundHandler().getSound(sound) == null) {
            MCH_RadarDebug.traceVerbose(ac.worldObj, ac, "RWR sound missing primary=%s", primary);
            if (fallback == null) return false;
            sound = new ResourceLocation(W_MOD.DOMAIN, fallback);
            if (Minecraft.getMinecraft().getSoundHandler().getSound(sound) == null) return false;
        }
        stopWarning();
        float volume = lockWarning ? RWR_LOCK_SOUND_VOLUME : 1.0F;
        float pitch = missilePlaying ? 1.6F : lockWarning ? 0.85F : 1.0F;
        // Cockpit warnings must not fade as the aircraft leaves the sound's start position.
        // Minecraft still applies the user's sound settings and its final volume cap.
        warningSound = new PositionedSoundRecord(
            sound, volume, pitch, 0.0F, 0.0F, 0.0F) {
            @Override
            public ISound.AttenuationType getAttenuationType() {
                return ISound.AttenuationType.NONE;
            }
        };
        Minecraft.getMinecraft().getSoundHandler().playSound(warningSound);
        return true;
    }

    private static String normalizeRwrSourceName(String sourceName) {
        if (sourceName == null) {
            return "?";
        }
        String n = sourceName.trim();
        return n.isEmpty() ? "?" : n;
    }

    private void drawRwrHudAlerts(Minecraft mc, VehicleHudViewport sc, MCH_EntityAircraft ac, double centerX, double centerY, int rwrSize, RwrHudState state, long nowTick) {
        if (mc == null || sc == null || state == null) {
            return;
        }
        if (!hasVisibleRwrAlerts(state, nowTick)) {
            return;
        }
        RwrHudLayout layout = resolveRwrHudLayout(ac, rwrSize, sc);
        double clipX = centerX + layout.offsetX;
        double clipY = centerY + layout.offsetY;
        double clipW = layout.width;
        double clipH = layout.height;
        drawRwrAlertMask(clipX, clipY, clipW, clipH, layout.frameColor, nowTick);
        ScissorState ss = beginScissor(mc, sc, clipX, clipY, clipW, clipH);
        try {
            double lineY = clipY + 2.0D;
            if (state.missileUntilTick >= nowTick && !state.missileSourceName.isEmpty()) {
                boolean blinkStrong = ((nowTick / RWR_MSL_BLINK_TICK) & 1L) == 0L;
                int mslColor = blinkStrong ? withAlpha(0xFF2D2D, 0xFF) : withAlpha(0xFF2D2D, 0x8C);
                drawRadarText(mc, sc, state.missileSourceName, clipX + 3.0D, lineY, mslColor, false, layout.fontScale);
                lineY += layout.lineStep + 1.0D;
            }
            if (state.lockUntilTick >= nowTick && !state.lockSourceName.isEmpty()) {
                boolean blinkStrong = ((nowTick / RWR_LOCK_BLINK_TICK) & 1L) == 0L;
                int lockColor = blinkStrong ? withAlpha(0xFF4A4A, 0xFF) : withAlpha(0xFF4A4A, 0x90);
                drawRadarText(mc, sc, state.lockSourceName, clipX + 3.0D, lineY, lockColor, false, layout.fontScale);
                lineY += layout.lineStep + 1.0D;
            }
            for (Map.Entry<String, Long> e : state.scanEvents.entrySet()) {
                if (e.getValue() < nowTick || lineY + layout.lineStep > clipY + clipH) {
                    continue;
                }
                long remain = e.getValue() - nowTick;
                float t = Math.max(0.0F, Math.min(1.0F, remain / (float) RWR_SCAN_EVENT_TTL));
                int alpha = (int) (100.0F + 155.0F * t);
                int color = withAlpha(layout.scanColor, alpha);
                drawRadarText(mc, sc, e.getKey(), clipX + 3.0D, lineY, color, false, layout.fontScale);
                lineY += layout.lineStep;
            }
        } finally {
            endScissor(ss);
        }
    }

    private boolean hasVisibleRwrAlerts(RwrHudState state, long nowTick) {
        if (state == null) {
            return false;
        }
        if (state.missileUntilTick >= nowTick && !state.missileSourceName.isEmpty()) {
            return true;
        }
        if (state.lockUntilTick >= nowTick && !state.lockSourceName.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, Long> e : state.scanEvents.entrySet()) {
            if (e.getValue() >= nowTick) {
                return true;
            }
        }
        return false;
    }

    private static RwrHudLayout resolveRwrHudLayout(MCH_EntityAircraft ac, int rwrSize, VehicleHudViewport sc) {
        double halfSize = sc.layoutHeight * (rwrSize / SCREEN_HEIGHT_ADAPT_CONSTANT) * 0.5D;
        RwrHudLayout layout = new RwrHudLayout();
        if (ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat) {
            layout.offsetX = -halfSize * 0.75D;
            layout.offsetY = halfSize * 0.25D;
            layout.width = halfSize * 1.20D;
            layout.height = halfSize * 0.55D;
            layout.fontScale = 0.86F;
            layout.lineStep = 9.0D;
            layout.scanColor = 0xFFCF45;
            layout.frameColor = 0x66FFCC00;
            return layout;
        }
        if (ac instanceof MCH_EntityTank || ac instanceof MCH_EntityVehicle) {
            layout.offsetX = -halfSize * 0.72D;
            layout.offsetY = halfSize * 0.22D;
            layout.width = halfSize * 1.16D;
            layout.height = halfSize * 0.56D;
            layout.fontScale = 0.85F;
            layout.lineStep = 9.0D;
            layout.scanColor = 0xFFDD55;
            layout.frameColor = 0x66FFE400;
            return layout;
        }
        if (ac instanceof MCH_EntityHeli) {
            layout.offsetX = -halfSize * 0.70D;
            layout.offsetY = halfSize * 0.26D;
            layout.width = halfSize * 1.12D;
            layout.height = halfSize * 0.52D;
            layout.fontScale = 0.87F;
            layout.lineStep = 9.0D;
            layout.scanColor = 0x66FF66;
            layout.frameColor = 0x6600FF66;
            return layout;
        }
        layout.offsetX = -halfSize * 0.70D;
        layout.offsetY = halfSize * 0.24D;
        layout.width = halfSize * 1.12D;
        layout.height = halfSize * 0.52D;
        layout.fontScale = 0.87F;
        layout.lineStep = 9.0D;
        layout.scanColor = 0x66FF66;
        layout.frameColor = 0x6600FF66;
        return layout;
    }

    private void drawRwrAlertMask(double x, double y, double w, double h, int frameArgb, long nowTick) {
        float baseAlpha = ((frameArgb >>> 24) & 0xFF) / 255.0F;
        prepareShapeRenderState(frameArgb & 0x00FFFFFF, baseAlpha);
        Tessellator tess = Tessellator.instance;
        // Subtle background plate to make text integrated with custom RWR artwork.
        tess.startDrawingQuads();
        tess.addVertex(x, y + h, 0.0D);
        tess.addVertex(x + w, y + h, 0.0D);
        tess.addVertex(x + w, y, 0.0D);
        tess.addVertex(x, y, 0.0D);
        tess.draw();
        restoreShapeRenderState();
        // Top sweep line with tick-based opacity alternation.
        int sweepAlpha = ((nowTick / 5L) & 1L) == 0L ? 0xAA : 0x55;
        prepareShapeRenderState(frameArgb & 0x00FFFFFF, sweepAlpha / 255.0F);
        GL11.glLineWidth(1.0F);
        tess.startDrawing(GL11.GL_LINES);
        tess.addVertex(x + 1.0D, y + 1.0D, 0.0D);
        tess.addVertex(x + w - 1.0D, y + 1.0D, 0.0D);
        tess.draw();
        restoreShapeRenderState();
        // Border frame.
        prepareShapeRenderState(frameArgb & 0x00FFFFFF, 0xCC / 255.0F);
        GL11.glLineWidth(1.0F);
        tess.startDrawing(GL11.GL_LINE_LOOP);
        tess.addVertex(x, y + h, 0.0D);
        tess.addVertex(x + w, y + h, 0.0D);
        tess.addVertex(x + w, y, 0.0D);
        tess.addVertex(x, y, 0.0D);
        tess.draw();
        restoreShapeRenderState();
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    private ScissorState beginScissor(Minecraft mc, VehicleHudViewport sc, double x, double y, double w, double h) {
        ScissorState state = new ScissorState();
        state.wasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        double scale = sc.pixelsPerUnit;
        int sx = (int) Math.floor(x * scale);
        int sy = (int) Math.floor((sc.height - (y + h)) * scale);
        int sw = Math.max(1, (int) Math.ceil(w * scale));
        int sh = Math.max(1, (int) Math.ceil(h * scale));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
        return state;
    }

    private void endScissor(ScissorState state) {
        if (state == null || !state.wasEnabled) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    public static Vec3 getDirection(Entity e, float factor) {
        float f1;
        float f2;
        float f3;
        float f4;

        if (factor == 1.0F) {
            f1 = MathHelper.cos(-e.rotationYaw * 0.017453292F - (float) Math.PI);
            f2 = MathHelper.sin(-e.rotationYaw * 0.017453292F - (float) Math.PI);
            f3 = -MathHelper.cos(-e.rotationPitch * 0.017453292F);
            f4 = MathHelper.sin(-e.rotationPitch * 0.017453292F);
            return Vec3.createVectorHelper(f2 * f3, f4, f1 * f3);
        } else {
            f1 = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * factor;
            f2 = e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * factor;
            f3 = MathHelper.cos(-f2 * 0.017453292F - (float) Math.PI);
            f4 = MathHelper.sin(-f2 * 0.017453292F - (float) Math.PI);
            float f5 = -MathHelper.cos(-f1 * 0.017453292F);
            float f6 = MathHelper.sin(-f1 * 0.017453292F);
            return Vec3.createVectorHelper(f4 * f5, f6, f3 * f5);
        }
    }


    // 新增实体校验方法
    private static boolean isValidEntity(MCH_EntityInfo entity, EntityPlayer player, double minDist, String searchType) {
        if (entity.destroyed || entity.entityClassName.contains("MCH_EntityChaff") || entity.entityClassName.contains("MCH_EntityFlare")) {
            return false;
        }
        if (isFacGroundTargetEntity(entity) && !isMultiMode(searchType) && !isGmtiMode(searchType)) {
            return false;
        }
        if (entity.getDistanceSqToEntity(player) < minDist * minDist) {
            return false;
        }
        return true;
    }

    public static String radarContactName(MCH_EntityAircraft ac, MCH_EntityInfo entity) {
        String name = null;
        if (ac.getAcInfo().rwrType == mcheli.aircraft.EnumRWRType.DIGITAL) {
            if (isRadarVehicle(entity.entityClassName)) {
                name = ac.getNameOnMyRadar(entity);
            } else if (isRadarMissile(entity.entityClassName)) {
                MCH_WeaponInfo wi = MCH_WeaponInfoManager.get(entity.entityName);
                if (wi != null) name = wi.nameOnRWR;
            }
        }
        return name == null || name.isEmpty() ? "?" : name;
    }

    public MCH_RWRResult getTargetTypeOnRadar(MCH_EntityInfo entity, MCH_EntityAircraft ac) {
        int color = ac instanceof MCH_EntityTank || (ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat)
            ? 0xFFCC00 : 0x00FF00;
        return new MCH_RWRResult(radarContactName(ac, entity), isMissile(entity.entityClassName) ? 0xFF0000 : color);
    }


    private void drawRWRCircle(double x, double y, VehicleHudViewport sc, ResourceLocation rwr, int size) {
        if (!W_TextureUtil.textureReady(Minecraft.getMinecraft().getTextureManager(), rwr)) return;
        prepareRenderState();
        Minecraft.getMinecraft().renderEngine.bindTexture(rwr);
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        double halfSize = sc.layoutHeight * (size / SCREEN_HEIGHT_ADAPT_CONSTANT) / 2.0;
        tess.addVertexWithUV(x - halfSize, y + halfSize, 0, 0, 1);
        tess.addVertexWithUV(x + halfSize, y + halfSize, 0, 1, 1);
        tess.addVertexWithUV(x + halfSize, y - halfSize, 0, 1, 0);
        tess.addVertexWithUV(x - halfSize, y - halfSize, 0, 0, 0);
        tess.draw();
        restoreRenderState();
    }

    private void prepareRenderState() {
        GL11.glEnable(3042);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glBlendFunc(770, 771);
    }

    private void restoreRenderState() {
        GL11.glDisable(3042);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static double interpolate(double now, double old, float partialTicks) {
        return old + (now - old) * partialTicks;
    }

    public static List<MCH_EntityInfo> getServerLoadedEntityStatic() {
        return new ArrayList<>(MCH_EntityInfoClientTracker.getAllTrackedEntities());
    }

    public static int getEnableRadarUiColor(MCH_EntityAircraft ac) {
        if (ac == null || ac.getAcInfo() == null) {
            return RADAR_UI_COLOR_AMBER;
        }
        if (ac instanceof MCP_EntityPlane && !ac.getAcInfo().isFloat) {
            return RADAR_UI_COLOR_GREEN;
        }
        if (ac instanceof MCH_EntityHeli) {
            return RADAR_UI_COLOR_GREEN;
        }
        return RADAR_UI_COLOR_AMBER;
    }

    public List<MCH_EntityInfo> getServerLoadedEntity() {
        return getServerLoadedEntityStatic();
    }

    public boolean isVehicle(String className) {
        return isRadarVehicle(className);
    }

    static boolean isRadarVehicle(String className) {
        return className != null && (className.contains("MCH_EntityHeli")
            || className.contains("MCP_EntityPlane")
            || isSurfaceVehicle(className));
    }

    static boolean isSurfaceVehicle(String className) {
        return className != null && (className.contains("MCH_EntityTank")
            || className.contains("MCH_EntityVehicle")
            || className.contains("MCH_EntityShip"));
    }

    public boolean isMissile(String className) {
        return isRadarMissile(className);
    }

    private static boolean isRadarMissile(String className) {
        return className != null && (className.contains("MCH_EntityAAMissile")
            || className.contains("MCH_EntityASMissile")
            || className.contains("MCH_EntityATMissile")
            || className.contains("MCH_EntityTvMissile"));
    }

    private void renderRadarScanPanel(Minecraft mc, VehicleHudViewport sc, EntityPlayer player, MCH_EntityAircraft ac, float partialTicks) {
        int panelSize = _RWR_SIZE;
        int panelCenterX = _RWR_CENTER_X;
        int panelCenterY = _RWR_CENTER_Y;
        int radarUiColor = RADAR_UI_COLOR_AMBER;
        boolean planeAdaptiveLayout = false;
        boolean leftAligned = usesLeftRadarPanel(ac);

        if (ac instanceof MCP_EntityPlane) {
            if (ac.getAcInfo().isFloat) {
                panelSize = 160;
                panelCenterX = 220;
                panelCenterY = 370;
            } else {
                // Fixed-wing radar panel anchor (reference resolution 960x500), then adapt to current width/height.
                panelSize = 168;
                panelCenterX = 760;
                planeAdaptiveLayout = true;
                radarUiColor = RADAR_UI_COLOR_GREEN;
            }
        } else if (ac instanceof MCH_EntityHeli) {
            // Helicopter uses the same radar panel style/layout as fixed-wing.
            panelSize = 168;
            panelCenterX = 760;
            planeAdaptiveLayout = true;
            radarUiColor = RADAR_UI_COLOR_GREEN;
        } else if (ac instanceof MCH_EntityVehicle) {
            // FAC/Vehicle follows tank radar style.
            panelSize = 160;
            panelCenterX = 220;
            panelCenterY = 370;
            radarUiColor = RADAR_UI_COLOR_AMBER;
        } else if (ac instanceof MCH_EntityTank) {
            panelSize = 160;
            panelCenterX = 220;
            panelCenterY = 370;
        }

        double sx;
        double sy;
        double radius;
        if (planeAdaptiveLayout) {
            sx = sc.width * (panelCenterX / PLANE_UI_BASE_WIDTH);
            sy = RADAR_TITLE_Y + RADAR_RANGE_GAP + RADAR_SWEEP_GAP;
            double sw = sc.width / PLANE_UI_BASE_WIDTH;
            double sh = sc.height / PLANE_UI_BASE_HEIGHT;
            double scale = Math.min(sw, sh);
            radius = panelSize * scale * 0.5D;
        } else {
            sx = sc.layoutHeight * (panelCenterX / SCREEN_HEIGHT_ADAPT_CONSTANT);
            sy = sc.layoutHeight * (panelCenterY / SCREEN_HEIGHT_ADAPT_CONSTANT);
            radius = sc.layoutHeight * (panelSize / SCREEN_HEIGHT_ADAPT_CONSTANT) / 2.0D;
        }
        double maxDistance = radarPanelMaxDistance(ac);
        double minDistance = radarPanelMinDistance(ac, maxDistance);
        boolean tankStyleRange = usesTankRadarRange(ac);
        int minRadius = tankStyleRange ? 30 : _MIN_RADIUS;
        float scanAngleDeg = ac.getAcInfo().radarScanAzimuthDeg;
        float trackAzDeg = ac.getAcInfo().radarTrackAzimuthDeg;
        float panelFillAlpha = ac.getAcInfo().radarPanelFillAlpha;
        float elevationDeg = ac.getAcInfo().radarScanElevationDeg;
        String elevationRef = ac.getAcInfo().radarElevationReference;
        String elevationCoverage = ac.getAcInfo().radarElevationCoverage;
        String searchType = normalizeRadarSearchType(ac.getAcInfo().radarSearchType);
        boolean followTurretYaw = (ac instanceof MCH_EntityTank) && ac.getAcInfo().radarFollowTurretYaw;
        double adjustedCy = planeAdaptiveLayout ? sy + radius
            : computeRadarPanelCenterY(sy, radius, scanAngleDeg, elevationDeg, elevationRef, elevationCoverage);
        boolean cameraUp = leftAligned && isTwsLikeMode(searchType);
        double cameraYaw = RenderManager.instance.playerViewY;
        double axisDeg = -90.0D;
        if (cameraUp) {
            // Cancel the reference already subtracted from contact bearings. AIRCRAFT uses hull yaw.
            boolean turretReference = followTurretYaw && !"AIRCRAFT".equalsIgnoreCase(elevationRef);
            axisDeg += getRadarReferenceYawDeg(ac, partialTicks, turretReference) - cameraYaw;
        }
        int scanTick = Math.max(1, ac.getAcInfo().radarScanTick);
        long t = ac.worldObj.getTotalWorldTime();
        int aircraftId = ac.getEntityId();
        RadarTrackState trackState = getOrCreateRadarTrackState(aircraftId);
        tickRadarTrackState(trackState, t);
        boolean acmMode = trackState.acmMode;
        float acmFovDeg = 5.0F;
        double renderMaxDistance = acmMode ? radarPanelAcmDistance(ac, maxDistance) : maxDistance;
        int acmScanTick = Math.max(1, scanTick / 4);
        int usedScanTick = acmMode ? acmScanTick : scanTick;
        double phase = ((double)(t % usedScanTick) + partialTicks) / (double)usedScanTick;
        if (phase > 1.0D) {
            phase = phase - Math.floor(phase);
        }
        float scanAzClamp = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        float scanElClamp = Math.max(0.0F, Math.min(180.0F, elevationDeg));
        decayRadarContactsStatic(aircraftId, t);
        validateTrackingStateImmediate(ac, player, aircraftId, partialTicks, elevationRef, followTurretYaw,
            elevationCoverage, scanAzClamp, scanElClamp, ac.getAcInfo().radarMinScanAltitude, ac.getAcInfo().radarMaxScanAltitude, maxDistance, searchType);
        pruneRadarContactsImmediate(ac, player, aircraftId, partialTicks, elevationRef, followTurretYaw,
            elevationCoverage, scanAzClamp, scanElClamp, ac.getAcInfo().radarMinScanAltitude, ac.getAcInfo().radarMaxScanAltitude, maxDistance, searchType);
        if (ac.jammingTick <= 0) {
            if (acmMode) {
                refreshRadarContactsAcm(aircraftId, ac, player, t, partialTicks, usedScanTick, acmFovDeg, elevationDeg, elevationRef, elevationCoverage, followTurretYaw, minDistance, renderMaxDistance);
                if (!trackState.acmMode) {
                    acmMode = false;
                } else if (trackState.trackingTargetId > 0) {
                    trackState.acmMode = false;
                    acmMode = false;
                }
            } else {
                refreshRadarContacts(aircraftId, ac, player, t, partialTicks, usedScanTick, scanAngleDeg, elevationDeg, elevationRef, elevationCoverage, followTurretYaw, minDistance, maxDistance);
            }
        }
        String title = radarPanelTitle(searchType, acmMode, trackState.trackingTargetId > 0);
        String scaleText = radarPanelRangeText(mc, scanAngleDeg, renderMaxDistance);
        if (leftAligned) {
            int headerWidth = radarHeaderWidth(mc, title, scaleText);
            LegacyRwrLayout layout = leftRadarLayout(sc.layoutWidth, sc.layoutHeight, headerWidth);
            panelSize = layout.size;
            radius = layout.radius;
            sx = layout.x;
            adjustedCy = layout.y;
            if (tankStyleRange) minRadius = (int)Math.round(radius * 30.0D / 80.0D);
        }
        boolean srcLikeMode = isSrcLikeMode(searchType);
        boolean hideSweepOnLock = !acmMode && srcLikeMode && trackState.trackingTargetId > 0;
        boolean showMainSweep = !hideSweepOnLock && !acmMode;
        // Keep normal radar panel elements visible in ACM; only replace the sweep animation.
        drawRadarScanSkeleton(sx, adjustedCy, radius, scanAngleDeg, phase, axisDeg, panelFillAlpha, radarUiColor, showMainSweep);
        drawTrackingSectorOverlay(sx, adjustedCy, radius, axisDeg, scanAngleDeg, trackAzDeg, panelFillAlpha, radarUiColor);
        if (acmMode) {
            drawAcmRadarSectorOverlay(ac, player, sx, adjustedCy, radius, axisDeg, phase, acmFovDeg, elevationRef, followTurretYaw, partialTicks, radarUiColor);
            drawAcmScanOverlay(sc, acmFovDeg, radarUiColor, ac.ticksExisted, followTurretYaw);
        }
        drawDataLinkFovRing(ac, player, trackState, sc);
        if (cameraUp) {
            // Minecraft yaw 180 is north. Screen angles start at the right and increase clockwise.
            double north = Math.toRadians(90.0D - cameraYaw);
            double insetRadius = radius - 7.0D;
            drawRadarText(mc, sc, "N", sx + Math.cos(north) * insetRadius,
                adjustedCy + Math.sin(north) * insetRadius - 4.0D, radarUiColor, true, 0.9F);
        }
        int modeY = radarPanelTitleY(adjustedCy, radius, leftAligned);
        int scaleY = Math.max(modeY + RADAR_RANGE_GAP, radarPanelScaleY(adjustedCy, radius));
        drawRadarText(mc, sc, title, sx, modeY, radarUiColor, true, 1.00F);
        drawRadarText(mc, sc, scaleText, sx, scaleY, radarUiColor, true, 1.00F);
        if (ac.jammingTick <= 0) {
            renderRadarContacts(mc, sc, ac, player, aircraftId, sx, adjustedCy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, renderMaxDistance, radarUiColor);
        }
        if (ac.jammingTick > 0) {
            drawRWRCircle(sx, adjustedCy, sc, RWR_jammed, panelSize);
        }
        sendRadarLockHeartbeat(ac, aircraftId, trackState, t);
        maybeLogDataLinkWatch(ac, player, trackState, searchType, t);
    }

    private void maybeLogDataLinkWatch(MCH_EntityAircraft ac, EntityPlayer player, RadarTrackState state, String searchType, long worldTick) {
        if (ac == null || player == null || state == null || !MCH_RadarDebug.isDataLinkWatchEnabled()) {
            return;
        }
        int acId = ac.getEntityId();
        long last = dataLinkWatchLastLogTick.containsKey(acId) ? dataLinkWatchLastLogTick.get(acId) : -1L;
        int interval = Math.max(5, MCH_RadarDebug.getDataLinkWatchIntervalTick());
        if (last >= 0L && worldTick - last < interval) {
            return;
        }
        dataLinkWatchLastLogTick.put(acId, worldTick);
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        MCH_WeaponInfo wi = ws != null ? ws.getInfo() : null;
        String weaponName = ws != null ? ws.getName() : "(none)";
        boolean dlEnabled = wi != null && wi.enableDataLink;
        boolean dlOnly = wi != null && wi.onlyDataLink;
        boolean dlMode = ws != null && (dlOnly || ws.isDataLinkMode());
        int selected = state.selectedTargetId;
        int tracking = state.trackingTargetId;
        int missileCount = 0;
        int relayCount = 0;
        int capturedCount = 0;
        if (ac.worldObj != null) {
            for (Object o : ac.worldObj.loadedEntityList) {
                if (!(o instanceof MCH_EntityBaseBullet)) {
                    continue;
                }
                MCH_EntityBaseBullet m = (MCH_EntityBaseBullet)o;
                if (m.shootingAircraft == ac || m.shootingEntity == ac || m.shootingEntity == player) {
                    missileCount++;
                    if (m.isDataLinkRelayMode()) {
                        relayCount++;
                    }
                    if (m.isActiveRadarCaptured()) {
                        capturedCount++;
                    }
                }
            }
        }
        MCH_RadarDebug.appendManual("DLWATCH tick=%d acId=%d weapon=%s dlEnabled=%s dlOnly=%s dlMode=%s search=%s sel=%d trk=%d self=%d relay=%d captured=%d",
            worldTick, acId, weaponName, dlEnabled, dlOnly, dlMode, searchType, selected, tracking, missileCount, relayCount, capturedCount);
    }

    private static boolean usesTankRadarRange(MCH_EntityAircraft ac) {
        return ac instanceof MCH_EntityTank || (ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat);
    }

    private static double radarPanelMaxDistance(MCH_EntityAircraft ac) {
        float configuredRange = ac.getAcInfo().radarMaxTargetRange;
        return configuredRange > 0.0F ? Math.min(_MAX_DISTANCE, configuredRange) : _MAX_DISTANCE;
    }

    private static double radarPanelMinDistance(MCH_EntityAircraft ac, double maxDistance) {
        double minDistance = usesTankRadarRange(ac) ? 15.0D : _MIN_DISTANCE;
        return maxDistance <= minDistance ? Math.max(0.0D, maxDistance - 50.0D) : minDistance;
    }

    private static double radarPanelAcmDistance(MCH_EntityAircraft ac, double maxDistance) {
        float configuredRange = ac.getAcInfo().radarMaxTargetRange;
        double range = configuredRange > 0.0F ? configuredRange : maxDistance;
        return Math.max(radarPanelMinDistance(ac, maxDistance) + 1.0D, range * 0.5D);
    }

    private static String radarPanelTitle(String searchType, boolean acmMode, boolean tracking) {
        if (acmMode) return "RADAR ACM";
        String mode = searchType.replace('_', ' ');
        if (tracking) mode = isSrcLikeMode(searchType) ? mode.replace("SRC", "STT") : mode + "*";
        return "RADAR " + mode;
    }

    private static String radarPanelRangeText(Minecraft mc, float scanAngleDeg, double maxDistance) {
        String degUnit = getDegreeUnit(mc);
        float clampedAz = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        int halfAz = clampedAz >= 359.9F ? 180 : Math.round(clampedAz * 0.5F);
        int maxDistInt = (int)Math.round(maxDistance);
        return "-" + halfAz + degUnit + "   " + maxDistInt + "m   " + halfAz + degUnit;
    }

    private static int radarHeaderWidth(Minecraft mc, String title, String scaleText) {
        return mc.fontRenderer == null ? 0 : Math.max(mc.fontRenderer.getStringWidth(title), mc.fontRenderer.getStringWidth(scaleText));
    }

    private static int radarPanelTitleY(double cy, double radius, boolean leftAligned) {
        return leftAligned ? Math.max(RADAR_TITLE_Y, radarPanelScaleY(cy, radius) - RADAR_RANGE_GAP) : RADAR_TITLE_Y;
    }

    private static int radarPanelScaleY(double cy, double radius) {
        return (int)Math.round(cy - radius - RADAR_SWEEP_GAP);
    }

    private static String getDegreeUnit(Minecraft mc) {
        if (mc != null && mc.gameSettings != null && mc.gameSettings.language != null) {
            String lang = mc.gameSettings.language.toLowerCase(Locale.ROOT);
            if (lang.startsWith("zh")) {
                return "度";
            }
        }
        return "deg";
    }

    private void drawRadarScanSkeleton(double cx, double cy, double radius, float scanAngleDeg, double phase, double axisDeg, float panelFillAlpha, int radarUiColor, boolean showSweepLine) {
        float clamped = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        float fillAlpha = Math.max(0.0F, Math.min(1.0F, panelFillAlpha));
        if (clamped <= 0.0F || radius <= 1.0D) {
            return;
        }
        if (clamped >= 359.9F) {
            drawCircleFilled(cx, cy, radius, radarUiColor, fillAlpha);
            drawCircleOutline(cx, cy, radius, radarUiColor, 1.0F);
            if (showSweepLine) {
                drawCircleSweepLine(cx, cy, radius, phase, axisDeg, radarUiColor, 1.0F);
            }
        } else {
            drawSectorFilled(cx, cy, radius, clamped, axisDeg, radarUiColor, fillAlpha);
            drawSectorOutline(cx, cy, radius, clamped, axisDeg, radarUiColor, 1.0F);
            if (showSweepLine) {
                drawSectorSweepLine(cx, cy, radius, clamped, phase, axisDeg, radarUiColor, 1.0F);
            }
        }
    }

    private void drawTrackingSectorOverlay(double cx, double cy, double radius, double axisDeg, float scanAngleDeg, float trackAzDeg, float panelFillAlpha, int radarUiColor) {
        float scanClamp = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        float trackClamp = Math.max(0.0F, Math.min(scanClamp, trackAzDeg));
        if (trackClamp <= 0.0F || radius <= 2.0D) {
            return;
        }
        // Track sector must reflect RadarTrackAzimuthDeg angle accurately on the same radar scale.
        double trackRadius = radius;
        int color = radarUiColor;
        float fillAlpha = Math.max(0.0F, Math.min(1.0F, panelFillAlpha * 1.5F));
        if (trackClamp >= 359.9F) {
            // Full-circle track overlay should not use sector outline, otherwise
            // the sector boundary seam adds an extra radial line at 0/360 degrees.
            drawCircleFilled(cx, cy, trackRadius, color, fillAlpha);
            drawCircleOutline(cx, cy, trackRadius, color, 1.0F);
        } else {
            drawSectorFilled(cx, cy, trackRadius, trackClamp, axisDeg, color, fillAlpha);
            drawSectorOutline(cx, cy, trackRadius, trackClamp, axisDeg, color, 1.0F);
        }
    }

    private void drawDataLinkFovRing(MCH_EntityAircraft ac, EntityPlayer player, RadarTrackState state, VehicleHudViewport sc) {
        if (ac == null || player == null || state == null || sc == null) {
            return;
        }
        if (state.selectedTargetId <= 0 && state.trackingTargetId <= 0) {
            return;
        }
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        if (ws == null || ws.getInfo() == null) {
            return;
        }
        MCH_WeaponInfo wi = ws.getInfo();
        if (wi.antiRadiationMissile || !wi.enableDataLink) {
            return;
        }
        if (!(wi.activeRadar || wi.passiveRadar || wi.semiActiveRadar) && !(("aamissile".equals(wi.type) || "atmissile".equals(wi.type)) && wi.isHeatSeekerMissile && !wi.activeRadar && !wi.passiveRadar && !wi.semiActiveRadar)) {
            return;
        }
        boolean dlMode = wi.onlyDataLink || ws.isDataLinkMode();
        if (!dlMode) {
            return;
        }
        float halfFovDeg = Math.max(0.0F, Math.min(89.0F, (float) wi.getHudPreferredMissileFovDeg()));
        if (halfFovDeg <= 0.0F) {
            return;
        }
        long tick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
        float blinkAlpha = ((tick / 5L) % 2L == 0L) ? 1.0F : 0.45F;
        // Draw around the mouse lock position (crosshair/screen center).
        double cx = sc.width * 0.5D;
        double cy = sc.height * 0.5D;
        Minecraft mc = Minecraft.getMinecraft();
        float cameraFovDeg = mc != null && mc.gameSettings != null ? mc.gameSettings.fovSetting : 70.0F;
        cameraFovDeg = Math.max(20.0F, Math.min(170.0F, cameraFovDeg));
        double baseRadius = Math.min(sc.width, sc.height) * 0.5D;
        double ringRadius = baseRadius * Math.tan(Math.toRadians(halfFovDeg)) / Math.tan(Math.toRadians(cameraFovDeg * 0.5D));
        double maxScreenRadius = Math.hypot(sc.width * 0.5D, sc.height * 0.5D);
        ringRadius = Math.max(12.0D, Math.min(maxScreenRadius, ringRadius));
        prepareShapeRenderState(0xFFFFFF, blinkAlpha);
        GL11.glLineWidth(2.0F);
        Tessellator tess = Tessellator.instance;
        int seg = 32;
        double step = 360.0D / seg;
        tess.startDrawing(GL11.GL_LINE_LOOP);
        for (int i = 0; i < seg; ++i) {
            double ang = Math.toRadians(step * i);
            tess.addVertex(cx + Math.cos(ang) * ringRadius, cy + Math.sin(ang) * ringRadius, 0.0D);
        }
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawAcmScanOverlay(VehicleHudViewport sc, float acmFovDeg, int radarUiColor, int ticks, boolean followTurretYaw) {
        if (sc == null) {
            return;
        }
        // Keep ACM box centered on current view direction (crosshair).
        double cx = sc.width * 0.5D;
        double cy = sc.height * 0.5D;
        Minecraft mc = Minecraft.getMinecraft();
        float cameraFovDeg = mc != null && mc.gameSettings != null ? mc.gameSettings.fovSetting : 70.0F;
        cameraFovDeg = Math.max(20.0F, Math.min(170.0F, cameraFovDeg));
        double baseRadius = Math.min(sc.width, sc.height) * 0.5D;
        double acmRadius = baseRadius
            * Math.tan(Math.toRadians(acmFovDeg * 0.5D))
            / Math.tan(Math.toRadians(cameraFovDeg * 0.5D));
        acmRadius = Math.max(8.0D, Math.min(baseRadius * 0.35D, acmRadius));
        float alpha = (ticks / 3) % 2 == 0 ? 1.0F : 0.45F;
        prepareShapeRenderState(radarUiColor, alpha);
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINE_LOOP);
        tess.addVertex(cx - acmRadius, cy - acmRadius, 0.0D);
        tess.addVertex(cx + acmRadius, cy - acmRadius, 0.0D);
        tess.addVertex(cx + acmRadius, cy + acmRadius, 0.0D);
        tess.addVertex(cx - acmRadius, cy + acmRadius, 0.0D);
        tess.draw();
        double sweepPhase = ((ticks % 6) + 0.5D) / 6.0D;
        double sx = cx - acmRadius + acmRadius * 2.0D * sweepPhase;
        tess.startDrawing(GL11.GL_LINES);
        tess.addVertex(sx, cy - acmRadius, 0.0D);
        tess.addVertex(sx, cy + acmRadius, 0.0D);
        tess.draw();
        restoreShapeRenderState();
    }

    private static double[] getMouseScreenPosStatic(VehicleHudViewport sc) {
        double sw = sc.width;
        double sh = sc.height;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return new double[]{sw * 0.5D, sh * 0.5D};
        }
        double mx = (double)Mouse.getX() * sw / (double)mc.displayWidth;
        // LWJGL mouse Y origin is bottom-left; GUI uses top-left.
        double my = sh - (double)Mouse.getY() * sh / (double)mc.displayHeight - 1.0D;
        mx = Math.max(0.0D, Math.min(sw, mx));
        my = Math.max(0.0D, Math.min(sh, my));
        return new double[]{mx, my};
    }

    private void drawAcmRadarSectorOverlay(MCH_EntityAircraft ac, EntityPlayer player, double cx, double cy, double radius,
                                           double axisDeg, double phase, float acmFovDeg, String elevationRef,
                                           boolean followTurretYaw, float partialTicks, int radarUiColor) {
        if (ac == null || player == null || radius <= 1.0D) {
            return;
        }
        double centerBearing = 0.0D;
        double[] center = computeAcmCenterAnglesFromMouse(ac, player, partialTicks, elevationRef, followTurretYaw);
        if (center != null) {
            centerBearing = center[0];
        }
        double localAxisDeg = axisDeg + centerBearing;
        float fillAlpha = 0.10F;
        drawSectorFilled(cx, cy, radius, acmFovDeg, localAxisDeg, radarUiColor, fillAlpha);
        drawSectorOutline(cx, cy, radius, acmFovDeg, localAxisDeg, radarUiColor, 1.0F);
        drawSectorSweepLine(cx, cy, radius, acmFovDeg, phase, localAxisDeg, radarUiColor, 1.0F);
    }

    private void drawSectorFilled(double cx, double cy, double radius, float scanAngleDeg, double axisDeg, int rgb, float alpha) {
        int seg = Math.max(24, (int)(scanAngleDeg / 3.0F));
        double start = axisDeg - scanAngleDeg * 0.5D;
        double step = scanAngleDeg / seg;
        prepareShapeRenderState(rgb, alpha);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_TRIANGLE_FAN);
        tess.addVertex(cx, cy, 0.0D);
        for (int i = 0; i <= seg; i++) {
            double ang = Math.toRadians(start + step * i);
            tess.addVertex(cx + Math.cos(ang) * radius, cy + Math.sin(ang) * radius, 0.0D);
        }
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawSectorOutline(double cx, double cy, double radius, float scanAngleDeg, double axisDeg, int rgb, float alpha) {
        int seg = Math.max(24, (int)(scanAngleDeg / 3.0F));
        double start = axisDeg - scanAngleDeg * 0.5D;
        double step = scanAngleDeg / seg;
        prepareShapeRenderState(rgb, alpha);
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINE_STRIP);
        tess.addVertex(cx, cy, 0.0D);
        for (int i = 0; i <= seg; i++) {
            double ang = Math.toRadians(start + step * i);
            tess.addVertex(cx + Math.cos(ang) * radius, cy + Math.sin(ang) * radius, 0.0D);
        }
        tess.addVertex(cx, cy, 0.0D);
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawCircleFilled(double cx, double cy, double radius, int rgb, float alpha) {
        int seg = 96;
        prepareShapeRenderState(rgb, alpha);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_TRIANGLE_FAN);
        tess.addVertex(cx, cy, 0.0D);
        for (int i = 0; i <= seg; i++) {
            double ang = Math.toRadians((360.0D / seg) * i - 90.0D);
            tess.addVertex(cx + Math.cos(ang) * radius, cy + Math.sin(ang) * radius, 0.0D);
        }
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawCircleOutline(double cx, double cy, double radius, int rgb, float alpha) {
        int seg = 96;
        prepareShapeRenderState(rgb, alpha);
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINE_STRIP);
        for (int i = 0; i <= seg; i++) {
            double ang = Math.toRadians((360.0D / seg) * i - 90.0D);
            tess.addVertex(cx + Math.cos(ang) * radius, cy + Math.sin(ang) * radius, 0.0D);
        }
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawSectorSweepLine(double cx, double cy, double radius, float scanAngleDeg, double phase, double axisDeg, int rgb, float alpha) {
        double half = scanAngleDeg * 0.5D;
        double start = axisDeg - half;
        double p = Math.max(0.0D, Math.min(1.0D, phase));
        // Ping-pong: 0->1->0 in one period
        double pingPong = p <= 0.5D ? (p * 2.0D) : (2.0D - p * 2.0D);
        double angleDeg = start + scanAngleDeg * pingPong;
        drawSweepLine(cx, cy, radius, angleDeg, rgb, alpha);
    }

    private void drawCircleSweepLine(double cx, double cy, double radius, double phase, double axisDeg, int rgb, float alpha) {
        double p = Math.max(0.0D, Math.min(1.0D, phase));
        // Single direction: 0->360 in one period
        double angleDeg = axisDeg + 360.0D * p;
        drawSweepLine(cx, cy, radius, angleDeg, rgb, alpha);
    }

    private void drawSweepLine(double cx, double cy, double radius, double angleDeg, int rgb, float alpha) {
        double ang = Math.toRadians(angleDeg);
        double x2 = cx + Math.cos(ang) * radius;
        double y2 = cy + Math.sin(ang) * radius;
        prepareShapeRenderState(rgb, alpha);
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINES);
        tess.addVertex(cx, cy, 0.0D);
        tess.addVertex(x2, y2, 0.0D);
        tess.draw();
        restoreShapeRenderState();
    }

    private void prepareShapeRenderState(int rgb, float alpha) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        GL11.glColor4f(r, g, b, alpha);
    }

    private void restoreShapeRenderState() {
        GL11.glDepthMask(true);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopAttrib();
    }

    private void renderRadarContacts(Minecraft mc, VehicleHudViewport sc, MCH_EntityAircraft ac, EntityPlayer player, int aircraftId, double cx, double cy, double radius, int minRadius, double axisDeg, float partialTicks, String elevationRef, boolean followTurretYaw, double minDistance, double maxDistance, int radarUiColor) {
        float scanAzClamp = Math.max(0.0F, Math.min(360.0F, ac.getAcInfo().radarScanAzimuthDeg));
        float scanElClamp = Math.max(0.0F, Math.min(180.0F, ac.getAcInfo().radarScanElevationDeg));
        float minAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMinScanAltitude : 10.0F;
        float maxAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMaxScanAltitude : 25.0F;
        String elevationCoverage = ac.getAcInfo() != null ? ac.getAcInfo().radarElevationCoverage : "UP_ONLY";
        String searchType = normalizeRadarSearchType(ac.getAcInfo() != null ? ac.getAcInfo().radarSearchType : "SRC");
        boolean srcLikeMode = isSrcLikeMode(searchType);
        boolean twsLikeMode = isTwsLikeMode(searchType);
        RadarTrackState state = getOrCreateRadarTrackState(aircraftId);
        if (srcLikeMode && state.trackingTargetId > 0) {
            RadarRenderPoint p = renderSingleContact(mc, sc, ac, player, state.trackingTargetId, cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, true, radarUiColor);
            if (p != null) {
                drawTrackingLink(cx, cy, p.x, p.y, 0xFF4040);
            }
            renderRadarMissileOverlays(ac, player, cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, radarUiColor, state);
            return;
        }
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        // A maintained TWS track can outlive the last search return between sweeps.
        if (cache == null) cache = Collections.emptyMap();
        Iterator<Map.Entry<Integer, RadarContact>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, RadarContact> e = it.next();
            MCH_EntityInfo entity = MCH_EntityInfoClientTracker.getEntityInfo(e.getKey());
            if (entity == null) {
                it.remove();
                continue;
            }
            RadarRenderPoint p = renderSingleContact(mc, sc, ac, player, e.getKey(), cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, false, radarUiColor);
            if (p == null) {
                continue;
            }
        }
        if (twsLikeMode && state.selectedTargetId > 0 && state.selectedTargetId != state.trackingTargetId
            && cache.containsKey(state.selectedTargetId)) {
            RadarRenderPoint sp = renderSingleContact(mc, sc, ac, player, state.selectedTargetId, cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, false, radarUiColor);
            if (sp != null) {
                drawContactLink(aircraftId, state.selectedTargetId, cx, cy, sp, true);
            }
        }
        if (twsLikeMode && state.trackingTargetId > 0) {
            RadarRenderPoint tp = renderSingleContact(mc, sc, ac, player, state.trackingTargetId, cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, true, radarUiColor);
            if (tp != null) {
                drawContactLink(aircraftId, state.trackingTargetId, cx, cy, tp, false);
            }
        }
        renderRadarMissileOverlays(ac, player, cx, cy, radius, minRadius, axisDeg, partialTicks, elevationRef, followTurretYaw, minDistance, maxDistance, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, searchType, radarUiColor, state);
    }

    private void renderRadarMissileOverlays(MCH_EntityAircraft ac, EntityPlayer player,
                                            double cx, double cy, double radius, int minRadius, double axisDeg, float partialTicks,
                                            String elevationRef, boolean followTurretYaw, double minDistance, double maxDistance,
                                            float scanAzClamp, float scanElClamp, String elevationCoverage, float minAltitude, float maxAltitude,
                                            String searchType, int radarUiColor, RadarTrackState state) {
        if (ac == null || ac.worldObj == null) {
            return;
        }
        for (Object obj : ac.worldObj.loadedEntityList) {
            if (!(obj instanceof MCH_EntityBaseBullet)) {
                continue;
            }
            MCH_EntityBaseBullet missile = (MCH_EntityBaseBullet)obj;
            if (!isMissile(missile.getClass().getName())) {
                continue;
            }
            if (!isOwnLaunchedMissile(ac, player, missile)) {
                continue;
            }
            MCH_WeaponInfo wi = missile.getInfo();
            if (wi == null || wi.antiRadiationMissile || !(wi.activeRadar || wi.passiveRadar || wi.semiActiveRadar)) {
                continue;
            }
            RadarProjection mProj = projectPointStatic(ac, player, missile.posX, missile.posY, missile.posZ, partialTicks, elevationRef, followTurretYaw);
            if (mProj == null) {
                continue;
            }
            double mAgl = computeAgl(ac.worldObj, missile.posX, missile.posY, missile.posZ);
            if (!isProjectionInsideScanRange(mProj, mAgl, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType, null)) {
                continue;
            }
            RadarRenderPoint mp = projectToPanelPoint(mProj, cx, cy, radius, minRadius, axisDeg, minDistance, maxDistance);
            drawRadarContactPoint(null, null, mp.x, mp.y, 0xFF4040, 1, false, false, null);

            Entity target = missile.targetEntity;
            if (target == null || target.isDead
                || MCH_EntityInfoClientTracker.isRadarTerrainBlocked(ac.getEntityId(), target.getEntityId())) {
                continue;
            }
            RadarProjection tProj = projectPointStatic(ac, player, target.posX, target.posY + target.height * 0.5D, target.posZ, partialTicks, elevationRef, followTurretYaw);
            if (tProj == null) {
                continue;
            }
            MCH_EntityInfo tInfo = MCH_EntityInfoClientTracker.getEntityInfo(target.getEntityId());
            double tAgl = resolveTrackedAgl(ac.worldObj, tInfo, target.posX, target.posY, target.posZ);
            if (!isProjectionInsideScanRange(tProj, tAgl, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType, tInfo)) {
                continue;
            }
            RadarRenderPoint tp = projectToPanelPoint(tProj, cx, cy, radius, minRadius, axisDeg, minDistance, maxDistance);

            if (wi.passiveRadar || wi.semiActiveRadar) {
                // Passive/Semi-active relay line is valid only while aircraft radar keeps tracking the same target.
                if (state != null && state.trackingTargetId > 0 && target.getEntityId() == state.trackingTargetId) {
                    drawContactLink(ac.getEntityId(), target.getEntityId(), mp.x, mp.y, tp, true);
                }
            } else if (wi.activeRadar) {
                boolean relayPhase = missile.isDataLinkRelayMode() && !missile.isActiveRadarCaptured();
                if (relayPhase) {
                    boolean radarHasLink = state != null && (target.getEntityId() == state.trackingTargetId || target.getEntityId() == state.selectedTargetId);
                    if (radarHasLink) {
                        drawContactLink(ac.getEntityId(), target.getEntityId(), mp.x, mp.y, tp, true);
                    }
                } else {
                    boolean seekerJammed = false;
                    if (target instanceof MCH_EntityAircraft) {
                        MCH_EntityAircraft tac = (MCH_EntityAircraft)target;
                        seekerJammed = tac.isChaffUsing() || tac.isECMJammerUsing() || tac.jammingTick > 0;
                    }
                    if (!seekerJammed) {
                        drawContactLink(ac.getEntityId(), target.getEntityId(), mp.x, mp.y, tp, false);
                    }
                }
            }
        }
    }

    private RadarRenderPoint renderSingleContact(Minecraft mc, VehicleHudViewport sc, MCH_EntityAircraft ac, EntityPlayer player, int entityId,
                                                 double cx, double cy, double radius, int minRadius, double axisDeg, float partialTicks,
                                                 String elevationRef, boolean followTurretYaw, double minDistance, double maxDistance,
                                                 float scanAzClamp, float scanElClamp, String elevationCoverage, float minAltitude, float maxAltitude, String searchType,
                                                 boolean forceTrackingColor, int radarUiColor) {
        MCH_EntityInfo entity = MCH_EntityInfoClientTracker.getEntityInfo(entityId);
        if (entity == null || entity.destroyed || isRadarBlocked(ac, entity)) {
            return null;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        // Keep lock symbol and radar point in sync: while lock exists, do not suppress this target by normal scan filtering.
        boolean lockSyncedRender = forceTrackingColor && state != null && state.trackingTargetId == entityId;
        if (!lockSyncedRender && !isTrackableForSearchType(entity, searchType)) {
            return null;
        }
        RadarProjection projection = projectContact(ac, player, entity, partialTicks, elevationRef, followTurretYaw);
        if (projection == null) {
            return null;
        }
        double targetAgl = resolveTrackedAgl(ac.worldObj, entity, entity.posX, entity.posY, entity.posZ);
        if (!lockSyncedRender && !isProjectionInsideScanRange(projection, targetAgl, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType, entity)) {
            return null;
        }
        MCH_RWRResult rwrResult = getTargetTypeOnRadar(entity, ac);
        RadarRenderPoint panelPoint = projectToPanelPoint(projection, cx, cy, radius, minRadius, axisDeg, minDistance, maxDistance);
        double px = panelPoint.x;
        double py = panelPoint.y;
        boolean isTracking = state != null && state.trackingTargetId == entityId;
        boolean isSelected = state != null && state.selectedTargetId == entityId;
        boolean highlight = forceTrackingColor || isSelected || isTracking;
        int color = highlight ? 0xFF4040 : radarUiColor;
        int pointSize = isMissile(entity.entityClassName) ? 1 : (isVehicle(entity.entityClassName) ? 3 : 2);
        String radarName = rwrResult != null && rwrResult.name != null ? rwrResult.name : "";
        int query = MCH_DhMarkerOverlay.query(ac.getEntityId(), entityId);
        if (query < 0) return null;
        // Conditional drawing keeps the same-frame visibility decision on the GPU.
        if (query > 0) GL30.glBeginConditionalRender(query, GL30.GL_QUERY_WAIT);
        try {
            drawRadarContactPoint(mc, sc, px, py, color, pointSize, isSelected, isTracking, radarName);
            if (isVehicle(entity.entityClassName)) {
                drawVehicleVelocityVector(ac, player, entity, px, py, cx, cy, radius, minRadius, axisDeg, minDistance, maxDistance, elevationRef, followTurretYaw, color, partialTicks);
            }
        } finally {
            if (query > 0) GL30.glEndConditionalRender();
        }
        return panelPoint;
    }

    private void drawContactLink(int aircraftId, int targetId, double x, double y, RadarRenderPoint point, boolean dashed) {
        int query = MCH_DhMarkerOverlay.query(aircraftId, targetId);
        if (query < 0) return;
        if (query > 0) GL30.glBeginConditionalRender(query, GL30.GL_QUERY_WAIT);
        try {
            if (dashed) drawTrackingLinkDashed(x, y, point.x, point.y, 0xFF4040);
            else drawTrackingLink(x, y, point.x, point.y, 0xFF4040);
        } finally {
            if (query > 0) GL30.glEndConditionalRender();
        }
    }

    private RadarRenderPoint projectToPanelPoint(RadarProjection projection, double cx, double cy, double radius, int minRadius, double axisDeg, double minDistance, double maxDistance) {
        double panelAngle = axisDeg + projection.bearingDeg;
        double rr = (projection.distance - minDistance) / Math.max(1.0D, (maxDistance - minDistance));
        rr = Math.max(0.0D, Math.min(1.0D, rr));
        double displayRadius = minRadius + (radius - minRadius) * rr;
        double rad = Math.toRadians(panelAngle);
        RadarRenderPoint p = new RadarRenderPoint();
        p.x = cx + Math.cos(rad) * displayRadius;
        p.y = cy + Math.sin(rad) * displayRadius;
        return p;
    }

    private void drawVehicleVelocityVector(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo entity, double px, double py,
                                           double cx, double cy, double radius, int minRadius, double axisDeg, double minDistance, double maxDistance,
                                           String elevationRef, boolean followTurretYaw, int rgb, float partialTicks) {
        double vx = entity.posX - entity.lastTickPosX;
        double vy = entity.posY - entity.lastTickPosY;
        double vz = entity.posZ - entity.lastTickPosZ;
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speed <= 1.0E-4D) {
            return;
        }
        RadarProjection nextProj = projectPointStatic(ac, player, entity.posX + vx, entity.posY + vy, entity.posZ + vz, partialTicks, elevationRef, followTurretYaw);
        if (nextProj == null) {
            return;
        }
        RadarRenderPoint nextPoint = projectToPanelPoint(nextProj, cx, cy, radius, minRadius, axisDeg, minDistance, maxDistance);
        double dx = nextPoint.x - px;
        double dy = nextPoint.y - py;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len <= 1.0E-4D) {
            return;
        }
        double ux = dx / len;
        double uy = dy / len;
        double drawLen = Math.max(4.0D, Math.min(8.0D, 4.0D + speed * 4.0D));
        drawTrackingLink(px, py, px + ux * drawLen, py + uy * drawLen, rgb);
    }

    private static boolean isProjectionInsideScanRange(RadarProjection proj, double targetAgl, float scanAzClamp, float scanElClamp,
                                                String elevationCoverage, float minAltitude, float maxAltitude, double maxDistance, String searchType,
                                                MCH_EntityInfo targetInfo) {
        if (proj == null) {
            return false;
        }
        boolean missileTarget = targetInfo != null && isMissileClassName(targetInfo.entityClassName);
        if (!missileTarget) {
            if (isMultiMode(searchType)) {
                if (isGroundRadarTargetEntity(targetInfo)) {
                    if (targetAgl > maxAltitude) {
                        return false;
                    }
                } else if (targetAgl < minAltitude) {
                    return false;
                }
            } else if (isGmtiMode(searchType)) {
                if (targetAgl > maxAltitude) {
                    return false;
                }
            } else if (targetAgl < minAltitude) {
                return false;
            }
        }
        if (proj.distance <= 1.0E-4D || proj.distance > maxDistance) {
            return false;
        }
        if (scanAzClamp < 359.9F && Math.abs(proj.bearingDeg) > scanAzClamp * 0.5D) {
            return false;
        }
        return isElevationInCoverageStatic(proj.elevationDeg, scanElClamp, elevationCoverage);
    }

    private void drawTrackingLink(double cx, double cy, double tx, double ty, int color) {
        prepareShapeRenderState(color, 1.0F);
        GL11.glLineWidth(1.0F);
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINES);
        tess.addVertex(cx, cy, 0.0D);
        tess.addVertex(tx, ty, 0.0D);
        tess.draw();
        restoreShapeRenderState();
    }

    private void drawTrackingLinkDashed(double cx, double cy, double tx, double ty, int color) {
        double dx = tx - cx;
        double dy = ty - cy;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len <= 1.0E-4D) {
            return;
        }
        double ux = dx / len;
        double uy = dy / len;
        double dash = 6.0D;
        double gap = 4.0D;
        double pos = 0.0D;
        while (pos < len) {
            double s = pos;
            double e = Math.min(len, pos + dash);
            drawTrackingLink(cx + ux * s, cy + uy * s, cx + ux * e, cy + uy * e, color);
            pos += dash + gap;
        }
    }

    private void drawRadarContactPoint(Minecraft mc, VehicleHudViewport sc, double x, double y, int rgb, int pointSize, boolean isSelected, boolean isTracking, String radarName) {
        prepareShapeRenderState(rgb, 1.0F);
        double half = Math.max(0.5D, pointSize * 0.5D);
        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        tess.addVertex(x - half, y + half, 0.0D);
        tess.addVertex(x + half, y + half, 0.0D);
        tess.addVertex(x + half, y - half, 0.0D);
        tess.addVertex(x - half, y - half, 0.0D);
        tess.draw();
        if (isTracking) {
            GL11.glLineWidth(1.0F);
            tess.startDrawing(GL11.GL_LINE_LOOP);
            tess.addVertex(x - 2.5D, y + 2.5D, 0.0D);
            tess.addVertex(x + 2.5D, y + 2.5D, 0.0D);
            tess.addVertex(x + 2.5D, y - 2.5D, 0.0D);
            tess.addVertex(x - 2.5D, y - 2.5D, 0.0D);
            tess.draw();
        } else if (isSelected) {
            GL11.glLineWidth(1.0F);
            tess.startDrawing(GL11.GL_LINES);
            tess.addVertex(x - 2.5D, y + 2.5D, 0.0D);
            tess.addVertex(x - 2.5D, y - 2.5D, 0.0D);
            tess.addVertex(x + 2.5D, y + 2.5D, 0.0D);
            tess.addVertex(x + 2.5D, y - 2.5D, 0.0D);
            tess.draw();
        }
        restoreShapeRenderState();
        if (mc != null && sc != null && radarName != null && !radarName.isEmpty()) {
            drawRadarText(mc, sc, radarName, x, y + 6.0D, rgb, true, 0.90F);
        }
    }

    private void drawRadarText(Minecraft mc, VehicleHudViewport sc, String text, double x, double y, int rgb, boolean center, float baseScale) {
        if (mc == null || mc.fontRenderer == null || text == null || text.isEmpty()) {
            return;
        }
        float scale = Math.max(0.85F, Math.min(1.20F, baseScale));
        GL11.glPushMatrix();
        GL11.glTranslatef((float)x, (float)y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        int tx = 0;
        if (center) {
            tx = -mc.fontRenderer.getStringWidth(text) / 2;
        }
        mc.fontRenderer.drawString(text, tx, 0, rgb, false);
        GL11.glPopMatrix();
    }

    private static void decayRadarContactsStatic(int aircraftId, long worldTick) {
        Long last = radarLastDecayTick.get(aircraftId);
        if (last == null) {
            radarLastDecayTick.put(aircraftId, worldTick);
            return;
        }
        long elapsed = worldTick - last.longValue();
        if (elapsed <= 0L) {
            return;
        }
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache != null && !cache.isEmpty()) {
            Iterator<Map.Entry<Integer, RadarContact>> it = cache.entrySet().iterator();
            while (it.hasNext()) {
                RadarContact c = it.next().getValue();
                c.ttl -= (int)elapsed;
                if (c.ttl <= 0) {
                    it.remove();
                }
            }
        }
        radarLastDecayTick.put(aircraftId, worldTick);
    }

    private static void validateTrackingStateImmediate(MCH_EntityAircraft ac, EntityPlayer player, int aircraftId, float partialTicks,
                                                       String elevationRef, boolean followTurretYaw, String elevationCoverage,
                                                       float scanAzClamp, float scanElClamp, float minAltitude, float maxAltitude,
                                                       double maxDistance, String searchType) {
        if (ac == null || player == null) {
            return;
        }
        RadarTrackState state = radarTrackStateMap.get(aircraftId);
        if (state == null) return;
        // Keep surface returns on the scope, but drop a previous weapon's incompatible selection.
        if (state.selectedTargetId > 0 && !acceptsRadarTarget(ac, player, radarWeapon(ac, player),
            MCH_EntityInfoClientTracker.getEntityInfo(state.selectedTargetId), false)) {
            state.selectedTargetId = -1;
        }
        if (state.trackingTargetId <= 0) {
            return;
        }
        float trackAzClamp = Math.max(0.0F, Math.min(scanAzClamp, ac.getAcInfo() != null ? ac.getAcInfo().radarTrackAzimuthDeg : 90.0F));
        float trackElClamp = Math.max(0.0F, Math.min(scanElClamp, ac.getAcInfo() != null ? ac.getAcInfo().radarTrackElevationDeg : 45.0F));
        MCH_EntityInfo trackingInfo = MCH_EntityInfoClientTracker.getEntityInfo(state.trackingTargetId);
        RadarProjection trackProj = projectContactStatic(ac, player, trackingInfo, partialTicks, elevationRef, followTurretYaw);
        String invalidReason = getTrackingInvalidReason(ac, player, trackProj, trackingInfo, trackAzClamp, trackElClamp, elevationCoverage,
            minAltitude, maxAltitude, maxDistance, searchType);
        if (invalidReason != null) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track drop acId=%d target=%d reason=%s(immediate)", aircraftId, state.trackingTargetId, invalidReason);
            }
            int oldTrack = state.trackingTargetId;
            setTrackingTarget(ac, aircraftId, state, -1);
            if (state.selectedTargetId == oldTrack) {
                state.selectedTargetId = -1;
            }
        }
    }

    private static void pruneRadarContactsImmediate(MCH_EntityAircraft ac, EntityPlayer player, int aircraftId, float partialTicks,
                                                    String elevationRef, boolean followTurretYaw, String elevationCoverage,
                                                    float scanAzClamp, float scanElClamp, float minAltitude, float maxAltitude,
                                                    double maxDistance, String searchType) {
        if (ac == null || player == null) {
            return;
        }
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache == null || cache.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<Integer, RadarContact>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, RadarContact> entry = it.next();
            MCH_EntityInfo info = MCH_EntityInfoClientTracker.getEntityInfo(entry.getKey());
            if (info == null || info.destroyed) {
                it.remove();
                continue;
            }
            if (System.currentTimeMillis() - info.lastUpdateTime > 4000L) {
                it.remove();
                continue;
            }
            if (!isTrackableForSearchType(info, searchType)
                || isSelfTarget(ac, player, info)
                || isOwnLaunchedMissile(ac, player, info)
                || isSameTeamTarget(player, ac, info)
                || isTargetCountermeasureActive(ac, info)
                || isRadarBlocked(ac, info)
                || shouldFilterByAirSpeedGate(searchType, info)) {
                it.remove();
                continue;
            }
            RadarProjection proj = projectContactStatic(ac, player, info, partialTicks, elevationRef, followTurretYaw);
            if (proj == null) {
                it.remove();
                continue;
            }
            double targetAgl = resolveTrackedAgl(ac.worldObj, info, info.posX, info.posY, info.posZ);
            if (!isProjectionInsideScanRange(proj, targetAgl, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType, info)) {
                it.remove();
            }
        }
    }

    private void refreshRadarContacts(int aircraftId, MCH_EntityAircraft ac, EntityPlayer player, long worldTick, float partialTicks, int scanTick,
                                      float scanAngleDeg, float elevationDeg, String elevationRef, String elevationCoverage, boolean followTurretYaw,
                                      double minDistance, double maxDistance) {
        refreshRadarContactsStatic(aircraftId, ac, player, worldTick, partialTicks, scanTick, scanAngleDeg, elevationDeg, elevationRef, elevationCoverage, followTurretYaw, minDistance, maxDistance);
    }

    public static boolean isRadarContactVisible(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo entity, float partialTicks) {
        if (ac == null || player == null || entity == null || entity.destroyed) {
            return false;
        }
        if (isRadarBlocked(ac, entity)) {
            Map<Integer, RadarContact> contacts = radarContactCache.get(ac.getEntityId());
            if (contacts != null) contacts.remove(entity.entityId);
            return false;
        }
        if (ac.getAcInfo() == null || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return false;
        }
        int aircraftId = ac.getEntityId();
        long t = ac.worldObj.getTotalWorldTime();
        double minDistance = 15.0D;
        double maxDistance = 4096.0D;
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        if (maxDistance <= minDistance) {
            minDistance = Math.max(0.0D, maxDistance - 50.0D);
        }
        decayRadarContactsStatic(aircraftId, t);
        if (ac.jammingTick <= 0) {
            boolean followTurretYaw = (ac instanceof MCH_EntityTank) && ac.getAcInfo().radarFollowTurretYaw;
            refreshRadarContactsStatic(aircraftId, ac, player, t, partialTicks, Math.max(1, ac.getAcInfo().radarScanTick),
                ac.getAcInfo().radarScanAzimuthDeg, ac.getAcInfo().radarScanElevationDeg, ac.getAcInfo().radarElevationReference,
                ac.getAcInfo().radarElevationCoverage, followTurretYaw, minDistance, maxDistance);
        }
        return hasRadarReturn(ac, entity);
    }

    private static boolean hasRadarReturn(MCH_EntityAircraft ac, MCH_EntityInfo entity) {
        int aircraftId = ac.getEntityId();
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache != null && cache.containsKey(entity.entityId)) {
            return true;
        }
        RadarTrackState state = radarTrackStateMap.get(aircraftId);
        return state != null && state.trackingTargetId == entity.entityId && stealthAirframe(ac, entity) == null;
    }

    // The reticle reads the current radar state without running another sweep or waiting for a depth query.
    public static MCH_EntityInfo getRadarHudTarget(MCH_EntityAircraft ac, EntityPlayer player) {
        if (ac == null || player == null || ac.worldObj == null || ac.isDestroyed()
            || ac.getAcInfo() == null || !ac.getAcInfo().enableRadar
            || !ac.isRadarEnabledRuntime() || ac.jammingTick > 0) return null;
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        if (state == null) return null;
        int id = state.trackingTargetId > 0 ? state.trackingTargetId : state.selectedTargetId;
        if (id <= 0) return null;
        MCH_EntityInfo target = MCH_EntityInfoClientTracker.getEntityInfo(id);
        if (target == null || target.destroyed || !hasRadarReturn(ac, target) || isRadarBlocked(ac, target)
            || !acceptsRadarTarget(ac, player, radarWeapon(ac, player), target, false)
            || isSelfTarget(ac, player, target) || isSameTeamTarget(player, ac, target)
            || isTargetCountermeasureActive(ac, target)) return null;
        return target;
    }

    public static boolean isTankRadarContactVisible(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo entity, float partialTicks) {
        return isRadarContactVisible(ac, player, entity, partialTicks);
    }

    private static void refreshRadarContactsStatic(int aircraftId, MCH_EntityAircraft ac, EntityPlayer player, long worldTick, float partialTicks, int scanTick,
                                                   float scanAngleDeg, float elevationDeg, String elevationRef, String elevationCoverage, boolean followTurretYaw,
                                                   double minDistance, double maxDistance) {
        long slot = worldTick / Math.max(1, scanTick);
        Long lastSlot = radarLastScanSlot.get(aircraftId);
        if (lastSlot != null && lastSlot.longValue() == slot) {
            return;
        }
        radarLastScanSlot.put(aircraftId, slot);
        if (!isAircraftMannedForRadarEmission(ac)) {
            Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
            if (cache != null) {
                cache.clear();
            }
            RadarTrackState state = radarTrackStateMap.get(aircraftId);
            if (state != null && state.trackingTargetId > 0) {
                setTrackingTarget(ac, aircraftId, state, -1);
            }
            return;
        }
        float pBase = Math.max(0.0F, Math.min(1.0F, ac.getAcInfo().radarDetectChanceBase));
        float gainNear = ac.getAcInfo() != null ? ac.getAcInfo().radarGainNearFactor : 1.5F;
        float gainFar = ac.getAcInfo() != null ? ac.getAcInfo().radarGainFarFactor : 0.5F;
        gainNear = Math.max(0.01F, Math.min(10.0F, gainNear));
        gainFar = Math.max(0.01F, Math.min(10.0F, gainFar));
        int holdTick = Math.max(1, ac.getAcInfo().radarContactHoldTick);
        String searchType = normalizeRadarSearchType(ac.getAcInfo() != null ? ac.getAcInfo().radarSearchType : "SRC");
        float minAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMinScanAltitude : 10.0F;
        float maxAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMaxScanAltitude : 25.0F;
        float azClamp = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        float elClamp = Math.max(0.0F, Math.min(180.0F, elevationDeg));
        float trackAzClamp = Math.max(0.0F, Math.min(azClamp, ac.getAcInfo() != null ? ac.getAcInfo().radarTrackAzimuthDeg : 90.0F));
        float trackElClamp = Math.max(0.0F, Math.min(elClamp, ac.getAcInfo() != null ? ac.getAcInfo().radarTrackElevationDeg : 45.0F));
        int retargetCooldownCfg = Math.max(0, ac.getAcInfo() != null ? ac.getAcInfo().radarRetargetCooldownTick : 40);
        RadarTrackState trackState = getOrCreateRadarTrackState(aircraftId);
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache == null) {
            cache = new HashMap<Integer, RadarContact>();
            radarContactCache.put(aircraftId, cache);
        }
        int candidate = 0;
        int passAlt = 0;
        int passRange = 0;
        int passAz = 0;
        int passElev = 0;
        int passProb = 0;
        int hit = 0;
        for (MCH_EntityInfo info : getServerLoadedEntityStatic()) {
            boolean trackable = isTrackableForSearchType(info, searchType);
            if (!isValidEntity(info, player, minDistance, searchType) || !trackable) {
                continue;
            }
            if (isSelfTarget(ac, player, info) || isOwnLaunchedMissile(ac, player, info)
                || isSameTeamTarget(player, ac, info) || isTargetCountermeasureActive(ac, info)) {
                continue;
            }
            candidate++;
            boolean missileTarget = isMissileClassName(info.entityClassName);
            double targetAgl = resolveTrackedAgl(ac.worldObj, info, info.posX, info.posY, info.posZ);
            if (!missileTarget) {
                if (isMultiMode(searchType)) {
                    if (isGroundRadarTargetEntity(info)) {
                        if (targetAgl > maxAltitude) {
                            continue;
                        }
                    } else if (targetAgl < minAltitude) {
                        continue;
                    }
                } else if (isGmtiMode(searchType)) {
                    if (targetAgl > maxAltitude) {
                        continue;
                    }
                } else if (targetAgl < minAltitude) {
                    continue;
                }
            }
            passAlt++;
            if (shouldFilterByAirSpeedGate(searchType, info)) {
                continue;
            }
            RadarProjection proj = projectContactStatic(ac, player, info, partialTicks, elevationRef, followTurretYaw);
            if (proj == null || proj.distance <= 1.0E-4D || proj.distance > maxDistance) {
                continue;
            }
            passRange++;
            if (azClamp < 359.9F && Math.abs(proj.bearingDeg) > azClamp * 0.5D) {
                continue;
            }
            passAz++;
            if (!isElevationInCoverageStatic(proj.elevationDeg, elClamp, elevationCoverage)) {
                continue;
            }
            passElev++;
            if (isRadarBlocked(ac, info)) {
                cache.remove(info.entityId);
                continue;
            }
            RcsProfile rcsProfile = computeTargetRcsProfile(ac, info, partialTicks);
            boolean halfGround = isMultiMode(searchType) && isGroundRadarTargetEntity(info);
            boolean reliableAirframe = rcsProfile.reliableAirframe && !missileTarget
                && !isGmtiMode(searchType) && isAirRadarTargetEntity(info);
            if (reliableAirframe) {
                if (pBase <= 0.0F) continue;
            } else {
                float p = computeDetectProbabilityStatic(pBase, proj.bearingDeg, proj.elevationDeg, azClamp, elClamp, proj.distance, maxDistance,
                    elevationCoverage, gainNear, gainFar, rcsProfile.detectFactor);
                if (halfGround) p *= 0.5F;
                if (ac.worldObj.rand.nextFloat() > p) continue;
            }
            passProb++;
            RadarContact c = cache.get(info.entityId);
            if (c == null) {
                c = new RadarContact();
                cache.put(info.entityId, c);
            }
            float holdFactor = halfGround ? (rcsProfile.holdTimeFactor * 0.5F) : rcsProfile.holdTimeFactor;
            c.ttl = computeSearchContactHoldTick(holdTick, holdFactor, scanTick, reliableAirframe);
            hit++;
        }
        if (trackState.trackingTargetId > 0) {
            MCH_EntityInfo trackingInfo = MCH_EntityInfoClientTracker.getEntityInfo(trackState.trackingTargetId);
            RadarProjection trackProj = projectContactStatic(ac, player, trackingInfo, partialTicks, elevationRef, followTurretYaw);
            String invalidReason = getTrackingInvalidReason(ac, player, trackProj, trackingInfo, trackAzClamp, trackElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType);
            if (invalidReason != null) {
                if (MCH_RadarDebug.isEnabled()) {
                    MCH_RadarDebug.trace(ac.worldObj, ac, "track drop acId=%d target=%d reason=%s", aircraftId, trackState.trackingTargetId, invalidReason);
                }
                setTrackingTarget(ac, aircraftId, trackState, -1);
            }
        }
        if (trackState.selectedTargetId > 0) {
            MCH_EntityInfo selectedInfo = MCH_EntityInfoClientTracker.getEntityInfo(trackState.selectedTargetId);
            boolean invalidTargetType = !isTrackableForSearchType(selectedInfo, searchType);
            boolean selectedIsMaintainedTrack = trackState.trackingTargetId == trackState.selectedTargetId;
            boolean contactLost = !selectedIsMaintainedTrack && !cache.containsKey(trackState.selectedTargetId);
            if (invalidTargetType || contactLost || isSelfTarget(ac, player, selectedInfo) || isTargetCountermeasureActive(ac, selectedInfo) || isSameTeamTarget(player, ac, selectedInfo)) {
                if (MCH_RadarDebug.isEnabled()) {
                    String reason = invalidTargetType
                        ? "INVALID_TARGET_TYPE"
                        : (contactLost
                        ? "CONTACT_LOST"
                        : (isSelfTarget(ac, player, selectedInfo)
                        ? "SELF_TARGET"
                        : (isSameTeamTarget(player, ac, selectedInfo) ? "FRIENDLY_TARGET" : "COUNTERMEASURE_ACTIVE")));
                    MCH_RadarDebug.trace(ac.worldObj, ac, "select drop acId=%d target=%d reason=%s", aircraftId, trackState.selectedTargetId, reason);
                }
                if (selectedIsMaintainedTrack) {
                    setTrackingTarget(ac, aircraftId, trackState, -1);
                }
                trackState.selectedTargetId = -1;
            }
        }
        if (MCH_RadarDebug.isEnabled()) {
            MCH_RadarDebug.trace(ac.worldObj, ac,
                "scan slot=%d acId=%d name=%s cand=%d alt=%d range=%d azPass=%d elPass=%d prob=%d hit=%d cache=%d az=%.1f el=%.1f mode=%s/%s tick=%d hold=%d p=%.2f min=%.1f max=%.1f minAlt=%.1f search=%s trkAz=%.1f trkEl=%.1f sel=%d trk=%d drop=%d cd=%d cfgCd=%d",
                slot, aircraftId, ac.getEntityName(), candidate, passAlt, passRange, passAz, passElev, passProb, hit, cache.size(),
                azClamp, elClamp, elevationRef, elevationCoverage, scanTick, holdTick, pBase, minDistance, maxDistance, (double)minAltitude,
                searchType, trackAzClamp, trackElClamp, trackState.selectedTargetId, trackState.trackingTargetId, trackState.lastManualDroppedTargetId,
                trackState.manualDropCooldownTick, retargetCooldownCfg);
        }
    }

    private static void refreshRadarContactsAcm(int aircraftId, MCH_EntityAircraft ac, EntityPlayer player, long worldTick, float partialTicks, int scanTick,
                                                float acmFovDeg, float elevationDeg, String elevationRef, String elevationCoverage, boolean followTurretYaw,
                                                double minDistance, double maxDistance) {
        long slot = worldTick / Math.max(1, scanTick);
        Long lastSlot = radarLastAcmScanSlot.get(aircraftId);
        if (lastSlot != null && lastSlot.longValue() == slot) {
            return;
        }
        radarLastAcmScanSlot.put(aircraftId, slot);
        RadarTrackState trackState = getOrCreateRadarTrackState(aircraftId);
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache == null) {
            cache = new HashMap<Integer, RadarContact>();
            radarContactCache.put(aircraftId, cache);
        }
        String searchType = normalizeRadarSearchType(ac.getAcInfo() != null ? ac.getAcInfo().radarSearchType : "SRC");
        float minAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMinScanAltitude : 10.0F;
        float maxAltitude = ac.getAcInfo() != null ? ac.getAcInfo().radarMaxScanAltitude : 25.0F;
        float scanAzLimit = Math.max(0.0F, Math.min(360.0F, ac.getAcInfo().radarScanAzimuthDeg));
        float scanElLimit = Math.max(0.0F, Math.min(180.0F, ac.getAcInfo().radarScanElevationDeg));
        float acmHalf = acmFovDeg * 0.5F;
        double acmCenterBearing = 0.0D;
        double acmCenterElevation = 0.0D;
        double[] center = computeAcmCenterAnglesFromMouse(ac, player, partialTicks, elevationRef, followTurretYaw);
        if (center != null) {
            acmCenterBearing = center[0];
            acmCenterElevation = center[1];
        }
        if (!followTurretYaw) {
            float trackAzLimit = Math.max(0.0F, Math.min(360.0F, ac.getAcInfo().radarTrackAzimuthDeg));
            float trackElLimit = Math.max(0.0F, Math.min(180.0F, ac.getAcInfo().radarTrackElevationDeg));
            boolean outOfAz = trackAzLimit < 359.9F && Math.abs(acmCenterBearing) > trackAzLimit * 0.5D;
            boolean outOfEl = trackElLimit < 179.9F && Math.abs(acmCenterElevation) > trackElLimit * 0.5D;
            if (outOfAz || outOfEl) {
                trackState.acmMode = false;
                if (MCH_RadarDebug.isEnabled()) {
                    MCH_RadarDebug.trace(ac.worldObj, ac,
                        "acm toggle acId=%d mode=OFF reason=AIM_OUT_OF_TRACK_LIMIT az=%.1f/%.1f el=%.1f/%.1f",
                        aircraftId, acmCenterBearing, (double)trackAzLimit, acmCenterElevation, (double)trackElLimit);
                }
                return;
            }
        }
        int holdTick = Math.max(2, ac.getAcInfo().radarContactHoldTick / 2);
        MCH_WeaponInfo weapon = radarWeapon(ac, player);
        int bestId = -1;
        double bestScore = Double.MAX_VALUE;
        for (MCH_EntityInfo info : getServerLoadedEntityStatic()) {
            boolean trackable = isTrackableForSearchType(info, searchType);
            if (!trackable || !isValidEntity(info, player, minDistance, searchType)) {
                continue;
            }
            if (isSelfTarget(ac, player, info) || isOwnLaunchedMissile(ac, player, info) || isSameTeamTarget(player, ac, info) || isTargetCountermeasureActive(ac, info)) {
                continue;
            }
            RadarProjection proj = projectContactStatic(ac, player, info, partialTicks, elevationRef, followTurretYaw);
            if (proj == null || proj.distance <= 1.0E-4D || proj.distance > maxDistance) {
                continue;
            }
            if (scanAzLimit < 359.9F && Math.abs(proj.bearingDeg) > scanAzLimit * 0.5D) {
                continue;
            }
            if (!isElevationInCoverageStatic(proj.elevationDeg, scanElLimit, elevationCoverage)) {
                continue;
            }
            double targetAgl = resolveTrackedAgl(ac.worldObj, info, info.posX, info.posY, info.posZ);
            boolean missileTarget = isMissileClassName(info.entityClassName);
            if (!missileTarget) {
                if (isMultiMode(searchType)) {
                    if (isGroundRadarTargetEntity(info)) {
                        if (targetAgl > maxAltitude) {
                            continue;
                        }
                    } else if (targetAgl < minAltitude) {
                        continue;
                    }
                } else if (isGmtiMode(searchType)) {
                    if (targetAgl > maxAltitude) {
                        continue;
                    }
                } else if (targetAgl < minAltitude) {
                    continue;
                }
            }
            if (shouldFilterByAirSpeedGate(searchType, info)) {
                continue;
            }
            double relBearing = wrapDeg180(proj.bearingDeg - acmCenterBearing);
            double relElevation = proj.elevationDeg - acmCenterElevation;
            if (Math.abs(relBearing) > acmHalf || Math.abs(relElevation) > acmHalf) {
                continue;
            }
            if (isRadarBlocked(ac, info)) continue;
            RcsProfile rcsProfile = computeTargetRcsProfile(ac, info, partialTicks);
            RadarContact c = cache.get(info.entityId);
            if (c == null) {
                c = new RadarContact();
                cache.put(info.entityId, c);
            }
            boolean halfGround = isMultiMode(searchType) && isGroundRadarTargetEntity(info);
            float holdFactor = halfGround ? (rcsProfile.holdTimeFactor * 0.5F) : rcsProfile.holdTimeFactor;
            // ACM exits on capture. Bridge the first normal sweep even for a short stealth hold.
            c.ttl = computeSearchContactHoldTick(holdTick, holdFactor, ac.getAcInfo().radarScanTick,
                stealthAirframe(ac, info) != null);
            if (!acceptsRadarTarget(ac, player, weapon, info, false)) continue;
            double score = Math.abs(relBearing) + Math.abs(relElevation) + proj.distance * 0.001D;
            if (score < bestScore) {
                bestScore = score;
                bestId = info.entityId;
            }
        }
        if (bestId > 0) {
            trackState.selectedTargetId = bestId;
            setTrackingTarget(ac, aircraftId, trackState, bestId);
            trackState.acmMode = false;
            trackState.lastTrackToggleTick = worldTick;
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac,
                    "acm auto-lock acId=%d target=%d fov=%.1f range=%.1f modeExit=AUTO_CAPTURE",
                    aircraftId, bestId, acmFovDeg, maxDistance);
            }
        }
    }

    private static double[] computeAcmCenterAnglesFromMouse(MCH_EntityAircraft ac, EntityPlayer player, float partialTicks, String elevationRef, boolean followTurretYaw) {
        if (ac == null || player == null) {
            return null;
        }
        Vec3 lookVec = player.getLook(partialTicks);
        if (lookVec == null) {
            lookVec = getDirection(player, partialTicks);
        }
        if (lookVec == null) {
            return null;
        }
        double fx = lookVec.xCoord;
        double fy = lookVec.yCoord;
        double fz = lookVec.zCoord;
        double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl <= 1.0E-6D) {
            return null;
        }
        fx /= fl;
        fy /= fl;
        fz /= fl;
        double rayDist = 4096.0D;
        double pX = interpolate(player.posX, player.lastTickPosX, partialTicks);
        double pY = interpolate(player.posY, player.lastTickPosY, partialTicks);
        double pZ = interpolate(player.posZ, player.lastTickPosZ, partialTicks);
        double xPos = pX + fx * rayDist;
        double yPos = pY + fy * rayDist;
        double zPos = pZ + fz * rayDist;
        RadarProjection mouseProj = projectPointStatic(ac, player, xPos, yPos, zPos, partialTicks, elevationRef, followTurretYaw);
        if (mouseProj == null) {
            return null;
        }
        return new double[]{mouseProj.bearingDeg, mouseProj.elevationDeg};
    }

    private static double wrapDeg180(double deg) {
        double d = deg;
        while (d > 180.0D) {
            d -= 360.0D;
        }
        while (d < -180.0D) {
            d += 360.0D;
        }
        return d;
    }

    private static RadarProjection projectContact(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo info, float partialTicks, String elevationRef, boolean followTurretYaw) {
        return projectContactStatic(ac, player, info, partialTicks, elevationRef, followTurretYaw);
    }

    private static RadarProjection projectContactStatic(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo info, float partialTicks, String elevationRef, boolean followTurretYaw) {
        if (ac == null || player == null || info == null) {
            return null;
        }
        double xPos = interpolate(info.posX, info.lastTickPosX, partialTicks);
        double yPos = interpolate(info.posY, info.lastTickPosY, partialTicks);
        double zPos = interpolate(info.posZ, info.lastTickPosZ, partialTicks);
        double pX = interpolate(player.posX, player.lastTickPosX, partialTicks);
        double pY = interpolate(player.posY, player.lastTickPosY, partialTicks);
        double pZ = interpolate(player.posZ, player.lastTickPosZ, partialTicks);
        double dx = xPos - pX;
        double dy = yPos - pY;
        double dz = zPos - pZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 1.0E-6D) {
            return null;
        }
        double[] angles = computeRadarAnglesStatic(ac, partialTicks, elevationRef, followTurretYaw, dx, dy, dz, distance);
        RadarProjection p = new RadarProjection();
        p.distance = distance;
        p.bearingDeg = angles[0];
        p.elevationDeg = angles[1];
        return p;
    }

    private static RadarProjection projectPointStatic(MCH_EntityAircraft ac, EntityPlayer player, double xPos, double yPos, double zPos, float partialTicks, String elevationRef, boolean followTurretYaw) {
        if (ac == null || player == null) {
            return null;
        }
        double pX = interpolate(player.posX, player.lastTickPosX, partialTicks);
        double pY = interpolate(player.posY, player.lastTickPosY, partialTicks);
        double pZ = interpolate(player.posZ, player.lastTickPosZ, partialTicks);
        double dx = xPos - pX;
        double dy = yPos - pY;
        double dz = zPos - pZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 1.0E-6D) {
            return null;
        }
        double[] angles = computeRadarAnglesStatic(ac, partialTicks, elevationRef, followTurretYaw, dx, dy, dz, distance);
        RadarProjection p = new RadarProjection();
        p.distance = distance;
        p.bearingDeg = angles[0];
        p.elevationDeg = angles[1];
        return p;
    }

    private static double[] computeRadarAnglesStatic(MCH_EntityAircraft ac, float partialTicks, String elevationRef, boolean followTurretYaw, double dx, double dy, double dz, double distance) {
        double tx = dx / distance;
        double ty = dy / distance;
        double tz = dz / distance;
        double fx;
        double fy;
        double fz;
        if ("AIRCRAFT".equalsIgnoreCase(elevationRef)) {
            Vec3 fwd = getDirection(ac, partialTicks);
            double fl = Math.sqrt(fwd.xCoord * fwd.xCoord + fwd.yCoord * fwd.yCoord + fwd.zCoord * fwd.zCoord);
            if (fl < 1.0E-6D) {
                fx = 0.0D;
                fy = 0.0D;
                fz = 1.0D;
            } else {
                fx = fwd.xCoord / fl;
                fy = fwd.yCoord / fl;
                fz = fwd.zCoord / fl;
            }
        } else {
            double yawDeg = getRadarReferenceYawDeg(ac, partialTicks, followTurretYaw);
            double yaw = Math.toRadians(yawDeg);
            fx = -Math.sin(yaw);
            fy = 0.0D;
            fz = Math.cos(yaw);
        }
        // Right vector in MC coordinates should be forward x up = (-fz, 0, fx).
        // Previous sign mirrored left/right on radar projection.
        double rx = -fz;
        double ry = 0.0D;
        double rz = fx;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen < 1.0E-6D) {
            rx = 1.0D;
            ry = 0.0D;
            rz = 0.0D;
            rLen = 1.0D;
        }
        rx /= rLen;
        ry /= rLen;
        rz /= rLen;
        // With corrected right vector, use up = right x forward to keep elevation sign consistent.
        double ux = ry * fz - rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - ry * fx;
        double fComp = tx * fx + ty * fy + tz * fz;
        double rComp = tx * rx + ty * ry + tz * rz;
        double uComp = tx * ux + ty * uy + tz * uz;
        double bearing = Math.toDegrees(Math.atan2(rComp, fComp));
        double elev = Math.toDegrees(Math.atan2(uComp, Math.sqrt(fComp * fComp + rComp * rComp)));
        return new double[]{bearing, elev};
    }

    private static boolean isElevationInCoverageStatic(double elevDeg, float elevationDeg, String coverage) {
        float e = Math.max(0.0F, Math.min(180.0F, elevationDeg));
        if (e <= 0.0F) {
            return false;
        }
        if ("FULL".equalsIgnoreCase(coverage)) {
            double half = e * 0.5D;
            return elevDeg >= -half && elevDeg <= half;
        }
        if ("DOWN_ONLY".equalsIgnoreCase(coverage)) {
            return elevDeg <= 0.0D && elevDeg >= -e;
        }
        return elevDeg >= 0.0D && elevDeg <= e;
    }

    private static float computeDetectProbabilityStatic(float base, double bearingDeg, double elevDeg, float azDeg, float elDeg, double distance, double maxDistance,
                                                        String coverage, float gainNear, float gainFar, float rcsFactor) {
        double angleFactor;
        if (azDeg >= 359.9F) {
            angleFactor = 1.0D;
        } else {
            double half = Math.max(1.0D, azDeg * 0.5D);
            angleFactor = 1.0D - Math.min(1.0D, Math.abs(bearingDeg) / half);
        }
        double elevFactor;
        if ("FULL".equalsIgnoreCase(coverage)) {
            double half = Math.max(1.0D, elDeg * 0.5D);
            elevFactor = 1.0D - Math.min(1.0D, Math.abs(elevDeg) / half);
        } else if ("DOWN_ONLY".equalsIgnoreCase(coverage)) {
            double max = Math.max(1.0D, elDeg);
            elevFactor = 1.0D - Math.min(1.0D, Math.max(0.0D, -elevDeg) / max);
        } else {
            double max = Math.max(1.0D, elDeg);
            elevFactor = 1.0D - Math.min(1.0D, Math.max(0.0D, elevDeg) / max);
        }
        double rangeRatio = Math.min(1.0D, Math.max(0.0D, distance / Math.max(1.0D, maxDistance)));
        double gain = gainNear + (gainFar - gainNear) * rangeRatio;
        double rcs = Math.max(0.01D, Math.min(10.0D, rcsFactor));
        double p = base * angleFactor * elevFactor * gain * rcs;
        return (float)Math.max(0.0D, Math.min(1.0D, p));
    }

    private static RcsProfile computeTargetRcsProfile(MCH_EntityAircraft ac, MCH_EntityInfo info, float partialTicks) {
        RcsProfile profile = new RcsProfile();
        if (ac == null || info == null) {
            return profile;
        }
        float front = 1.0F;
        float side = 1.0F;
        float rear = 1.0F;
        float holdTimeFactor = 1.0F;
        Entity target = ac.worldObj != null ? ac.worldObj.getEntityByID(info.entityId) : null;
        if (target instanceof MCH_EntityAircraft) {
            MCH_AircraftInfo ai = ((MCH_EntityAircraft)target).getAcInfo();
            if (ai != null) {
                front = ai.radarRcsFrontFactor;
                side = ai.radarRcsSideFactor;
                rear = ai.radarRcsRearFactor;
                holdTimeFactor = ai.radarRcsTimeFactor;
                profile.reliableAirframe = usesReliableAirSearch(ai);
            }
        } else if (target instanceof MCH_EntityBaseBullet) {
            MCH_WeaponInfo weaponInfo = ((MCH_EntityBaseBullet)target).getInfo();
            if (weaponInfo != null) {
                front = weaponInfo.rcsFrontFactor;
                side = weaponInfo.rcsSideFactor;
                rear = weaponInfo.rcsRearFactor;
                holdTimeFactor = weaponInfo.rcsTimeFactor;
            }
        } else {
            String className = info.entityClassName != null ? info.entityClassName : "";
            if (isRadarVehicle(className)) {
                MCH_AircraftInfo ai = resolveAircraftInfo(info);
                if (ai != null) {
                    front = ai.radarRcsFrontFactor;
                    side = ai.radarRcsSideFactor;
                    rear = ai.radarRcsRearFactor;
                    holdTimeFactor = ai.radarRcsTimeFactor;
                    profile.reliableAirframe = usesReliableAirSearch(ai);
                }
            } else if (className.contains("MCH_EntityAAMissile") || className.contains("MCH_EntityASMissile")
                || className.contains("MCH_EntityATMissile") || className.contains("MCH_EntityTvMissile")) {
                MCH_WeaponInfo wi = MCH_WeaponInfoManager.get(info.entityName);
                if (wi != null) {
                    front = wi.rcsFrontFactor;
                    side = wi.rcsSideFactor;
                    rear = wi.rcsRearFactor;
                    holdTimeFactor = wi.rcsTimeFactor;
                }
            }
        }
        double targetX = interpolate(info.posX, info.lastTickPosX, partialTicks);
        double targetZ = interpolate(info.posZ, info.lastTickPosZ, partialTicks);
        double radarX = interpolate(ac.posX, ac.lastTickPosX, partialTicks);
        double radarZ = interpolate(ac.posZ, ac.lastTickPosZ, partialTicks);
        profile.detectFactor = MCH_RadarSignature.computeAspectRcsFactor(radarX - targetX, radarZ - targetZ,
            info.rotationYaw, front, side, rear);
        profile.holdTimeFactor = Math.max(0.01F, Math.min(10.0F, holdTimeFactor));
        return profile;
    }

    private static int computeContactHoldTick(int baseHoldTick, float holdTimeFactor) {
        float factor = Math.max(0.01F, Math.min(10.0F, holdTimeFactor));
        return Math.max(1, Math.round(baseHoldTick * factor));
    }

    static boolean hasFullAirframeRadarSignature(MCH_AircraftInfo info) {
        return info.radarRcsFrontFactor >= 1.0F && info.radarRcsSideFactor >= 1.0F
            && info.radarRcsRearFactor >= 1.0F && info.radarRcsTimeFactor >= 1.0F
            && info.stealth <= 0.0F && (info.stealthFactor <= 0.0F || info.stealthFactor >= 1.0F);
    }

    private static boolean usesReliableAirSearch(MCH_AircraftInfo info) {
        return hasFullAirframeRadarSignature(info) || MCH_RadarSignature.hasReducedAspect(info);
    }

    static int computeSearchContactHoldTick(int holdTick, float holdFactor, int scanTick, boolean reliableAirframe) {
        int ttl = computeContactHoldTick(holdTick, holdFactor);
        return reliableAirframe ? Math.max(ttl, scanTick + 1) : ttl;
    }

    private static MCH_AircraftInfo resolveAircraftInfo(MCH_EntityInfo snapshot) {
        String name = snapshot.entityName;
        if (name == null || name.isEmpty()) {
            return null;
        }
        if (snapshot.entityClassName.contains("MCP_EntityPlane")) return MCP_PlaneInfoManager.get(name);
        if (snapshot.entityClassName.contains("MCH_EntityHeli")) return MCH_HeliInfoManager.get(name);
        if (snapshot.entityClassName.contains("MCH_EntityTank")) return MCH_TankInfoManager.get(name);
        if (snapshot.entityClassName.contains("MCH_EntityShip")) return MCH_ShipInfoManager.get(name);
        return MCH_VehicleInfoManager.get(name);
    }

    private double computeRadarPanelCenterY(double baseCy, double radius, float scanAngleDeg, float elevationDeg, String reference, String coverage) {
        float az = Math.max(0.0F, Math.min(360.0F, scanAngleDeg));
        if (az <= 0.0F || az > 180.0F) {
            return baseCy;
        }
        boolean upOnly = "UP_ONLY".equalsIgnoreCase(coverage);
        boolean downOnly = "DOWN_ONLY".equalsIgnoreCase(coverage);
        if (!upOnly && !downOnly) {
            return baseCy;
        }
        double halfRad = Math.toRadians(az * 0.5D);
        double offset = radius * Math.cos(halfRad);
        float el = Math.max(0.0F, Math.min(180.0F, elevationDeg));
        double elevationScale = 0.5D + (180.0D - el) / 180.0D * 0.5D;
        double refScale = "AIRCRAFT".equalsIgnoreCase(reference) ? 0.85D : 1.0D;
        return downOnly ? (baseCy - offset * elevationScale * refScale) : (baseCy + offset * elevationScale * refScale);
    }

    private double computeRadarAxisDeg(MCH_EntityAircraft ac, float partialTicks, String reference) {
        double base = -90.0D;
        if (!"AIRCRAFT".equalsIgnoreCase(reference) || ac == null) {
            return base;
        }
        float pitch = ac.prevRotationPitch + (ac.rotationPitch - ac.prevRotationPitch) * partialTicks;
        double clampedPitch = Math.max(-45.0D, Math.min(45.0D, pitch));
        return base + clampedPitch * 0.35D;
    }

    private static boolean isRadarTrackableEntity(MCH_EntityInfo entity) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        return isAirRadarTargetEntity(entity)
            || isGroundRadarTargetEntity(entity);
    }

    private static boolean isGmtiTrackableEntity(MCH_EntityInfo entity) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        return isGroundRadarTargetEntity(entity) || isAirRadarTargetEntity(entity);
    }

    static boolean isTrackableForSearchType(MCH_EntityInfo entity, String searchType) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        // A ship stays a surface contact even when the client has only the server snapshot.
        if (entity.entityClassName.contains("MCH_EntityShip")) {
            return isMultiMode(searchType) || isGmtiMode(searchType);
        }
        if (isMultiMode(searchType)) {
            return isAirRadarTargetEntity(entity) || isGroundRadarTargetEntity(entity);
        }
        if (isGmtiMode(searchType)) {
            return isGmtiTrackableEntity(entity);
        }
        return isRadarTrackableEntity(entity);
    }

    private static MCH_WeaponInfo radarWeapon(MCH_EntityAircraft ac, EntityPlayer player) {
        MCH_WeaponSet weapon = ac.getCurrentWeapon(player);
        return weapon == null ? null : weapon.getInfo();
    }

    private static boolean acceptsRadarTarget(MCH_EntityAircraft ac, EntityPlayer player, MCH_WeaponInfo weapon,
                                              MCH_EntityInfo contact, boolean manualSelection) {
        if (contact == null || (weapon != null && weapon.airTargetsOnly && !isAirRadarTargetEntity(contact))) return false;
        if ((ac instanceof MCP_EntityPlane || ac.isRadarTank()) && (weapon == null || !weapon.interceptIncomingMissiles)) {
            if (MCH_EntityAircraft.isMissileMode(ac, player)) {
                return isFighterMissileContact(ac, player, contact);
            }
            if (isMissileClassName(contact.entityClassName)) return false;
        }
        if (!isMissileClassName(contact.entityClassName)) return true;
        // Other radars keep their existing warning contacts and ACM behavior.
        if (weapon == null || !weapon.interceptIncomingMissiles) return !manualSelection;
        return weapon.canLockMissile && isIncomingMissileContact(ac, player, contact);
    }

    public static boolean isFighterMissileContact(Entity ac, Entity player, MCH_EntityInfo contact) {
        // Escort fighters can also engage a crossing missile headed toward a ship.
        return isMissileContact(ac, player, contact, false);
    }

    public static boolean isIncomingMissileContact(Entity ac, Entity player, MCH_EntityInfo contact) {
        return isMissileContact(ac, player, contact, true);
    }

    private static boolean isMissileContact(Entity ac, Entity player, MCH_EntityInfo contact, boolean inboundOnly) {
        if (contact == null || contact.destroyed || !isMissileClassName(contact.entityClassName)) return false;
        Entity live = ac.worldObj.getEntityByID(contact.entityId);
        if (live instanceof MCH_EntityBaseBullet) {
            MCH_EntityBaseBullet missile = (MCH_EntityBaseBullet)live;
            if (missile.isDead) return false;
            if (missile.getInfo() != null) {
                if (!inboundOnly) return missile.isModeTargetFor(ac, player);
                if (!missile.isMissileTargetFor(ac, player)) return false;
                // The local entity can arrive before its velocity packet. Keep the
                // radar track through that handoff without accepting a receding missile.
                if (missile.motionX != 0 || missile.motionY != 0 || missile.motionZ != 0) {
                    return MCH_EntityBaseBullet.isApproaching(ac, missile.posX, missile.posY, missile.posZ,
                        missile.motionX, missile.motionY, missile.motionZ);
                }
            }
        }
        MCH_WeaponInfo ammo = MCH_WeaponInfoManager.get(contact.entityName);
        return ammo != null && ammo.canBeIntercepted && (inboundOnly || !(ac instanceof MCH_EntityTank) || ammo.cruiseMissile)
            && System.currentTimeMillis() - contact.lastUpdateTime <= 1500L
            && (!inboundOnly || MCH_EntityBaseBullet.isApproaching(ac, contact.posX, contact.posY, contact.posZ,
                contact.posX - contact.lastTickPosX, contact.posY - contact.lastTickPosY, contact.posZ - contact.lastTickPosZ));
    }

    public static boolean isAirRadarTargetEntity(MCH_EntityInfo entity) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        if (isFacGroundTargetEntity(entity)) {
            return false;
        }
        String className = entity.entityClassName;
        return className.contains("MCH_EntityHeli")
            || className.contains("MCP_EntityPlane")
            || isMissileClassName(className);
    }

    static boolean isMissileClassName(String className) {
        if (className == null) {
            return false;
        }
        return className.contains("MCH_EntityAAMissile")
            || className.contains("MCH_EntityASMissile")
            || className.contains("MCH_EntityATMissile")
            || className.contains("MCH_EntityTvMissile");
    }

    private static boolean isGroundRadarTargetEntity(MCH_EntityInfo entity) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        String className = entity.entityClassName;
        return isSurfaceVehicle(className) || isFacGroundTargetEntity(entity);
    }

    private static boolean isFacGroundTargetEntity(MCH_EntityInfo entity) {
        if (entity == null || entity.entityClassName == null) {
            return false;
        }
        String className = entity.entityClassName;
        if (className.toUpperCase(Locale.ROOT).contains("FAC")) {
            return true;
        }
        if (isFacAircraftProfile(entity)) {
            return true;
        }
        return className.contains("EntitySoldier")
            || className.contains("MCH_EntityGunner");
    }

    private static boolean isFacAircraftProfile(MCH_EntityInfo entity) {
        if (entity == null || entity.entityName == null) {
            return false;
        }
        String name = entity.entityName.toLowerCase(Locale.ROOT);
        if (name.contains("fac")) {
            return true;
        }
        mcheli.plane.MCP_PlaneInfo pi = MCP_PlaneInfoManager.get(entity.entityName);
        if (pi != null) {
            String category = pi.category != null ? pi.category.toLowerCase(Locale.ROOT) : "";
            if (category.contains("fac")) {
                return true;
            }
            if (pi.name != null && pi.name.toLowerCase(Locale.ROOT).contains("fac")) {
                return true;
            }
        }
        mcheli.vehicle.MCH_VehicleInfo vi = MCH_VehicleInfoManager.get(entity.entityName);
        if (vi != null) {
            String category = vi.category != null ? vi.category.toLowerCase(Locale.ROOT) : "";
            if (category.contains("fac")) {
                return true;
            }
            if (vi.name != null && vi.name.toLowerCase(Locale.ROOT).contains("fac")) {
                return true;
            }
        }
        return false;
    }

    private static boolean shouldFilterByAirSpeedGate(String searchType, MCH_EntityInfo info) {
        if (isGmtiMode(searchType)) {
            return false;
        }
        if (!isAirRadarTargetEntity(info)) {
            return false;
        }
        if (info != null && isMissileClassName(info.entityClassName)) {
            return false;
        }
        double vx = info.posX - info.lastTickPosX;
        double vy = info.posY - info.lastTickPosY;
        double vz = info.posZ - info.lastTickPosZ;
        double speedSq = vx * vx + vy * vy + vz * vz;
        return speedSq < AIR_SPEED_GATE_SQ;
    }

    private static double computeAgl(World world, double x, double y, double z) {
        if (world == null) {
            return y;
        }
        int bx = MathHelper.floor_double(x);
        int bz = MathHelper.floor_double(z);
        int groundY = world.getHeightValue(bx, bz);
        return y - (double)groundY;
    }

    static double resolveTrackedAgl(World world, MCH_EntityInfo info, double x, double y, double z) {
        if (info != null && Double.isFinite(info.altitudeAboveGround)) {
            return info.altitudeAboveGround;
        }
        return resolveClientAgl(world == null ? null : world.getChunkProvider(), x, y, z);
    }

    static double resolveClientAgl(IChunkProvider provider, double x, double y, double z) {
        if (!(provider instanceof ChunkProviderClient)) {
            return Double.NaN;
        }
        int blockX = MathHelper.floor_double(x);
        int blockZ = MathHelper.floor_double(z);
        // Forge 1.7.10 reports chunkExists even when provideChunk returns a blank placeholder.
        Chunk chunk = provider.provideChunk(blockX >> 4, blockZ >> 4);
        return chunk == null || chunk.isEmpty() ? Double.NaN : y - chunk.getHeightValue(blockX & 15, blockZ & 15);
    }

    private static String getTrackingInvalidReason(MCH_EntityAircraft ac, EntityPlayer player, RadarProjection proj, MCH_EntityInfo info, float trackAzClamp, float trackElClamp,
                                                   String coverage, float minAltitude, float maxAltitude, double maxDistance, String searchType) {
        if (info == null || info.destroyed) {
            return "TARGET_LOST";
        }
        if (MCH_EntityInfoClientTracker.isRadarTerrainBlocked(ac.getEntityId(), info.entityId)) return "TERRAIN_BLOCKED";
        if (lostStealthContact(ac, info)) return "STEALTH_CONTACT_LOST";
        if (!isTrackableForSearchType(info, searchType) || !acceptsRadarTarget(ac, player, radarWeapon(ac, player), info, false)) {
            return "INVALID_TARGET_TYPE";
        }
        if (isSelfTarget(ac, player, info)) {
            return "SELF_TARGET";
        }
        if (System.currentTimeMillis() - info.lastUpdateTime > 4000L) {
            return "TARGET_STALE";
        }
        if (isSameTeamTarget(player, ac, info)) {
            return "FRIENDLY_TARGET";
        }
        if (isTargetCountermeasureActive(ac, info)) {
            return "COUNTERMEASURE_ACTIVE";
        }
        if (proj == null || info == null) {
            return "NO_PROJECTION";
        }
        boolean missileTarget = isMissileClassName(info.entityClassName);
        double targetAgl = resolveTrackedAgl(ac != null ? ac.worldObj : null, info, info.posX, info.posY, info.posZ);
        if (!missileTarget) {
            if (isMultiMode(searchType)) {
                if (isGroundRadarTargetEntity(info)) {
                    if (targetAgl > maxAltitude) {
                        return "ABOVE_MAX_ALTITUDE";
                    }
                } else if (targetAgl < minAltitude) {
                    return "BELOW_MIN_ALTITUDE";
                }
            } else if (isGmtiMode(searchType)) {
                if (targetAgl > maxAltitude) {
                    return "ABOVE_MAX_ALTITUDE";
                }
            } else if (targetAgl < minAltitude) {
                return "BELOW_MIN_ALTITUDE";
            }
        }
        if (shouldFilterByAirSpeedGate(searchType, info)) {
            return "BELOW_AIR_SPEED_GATE";
        }
        if (proj.distance <= 1.0E-4D || proj.distance > maxDistance) {
            return "OUT_OF_RANGE";
        }
        if (trackAzClamp < 359.9F && Math.abs(proj.bearingDeg) > trackAzClamp * 0.5D) {
            return "AZIMUTH_EXCEEDED";
        }
        if (!isElevationInCoverageStatic(proj.elevationDeg, trackElClamp, coverage)) {
            return "ELEVATION_EXCEEDED";
        }
        return null;
    }

    private static boolean isTargetCountermeasureActive(MCH_EntityAircraft ac, MCH_EntityInfo info) {
        if (ac == null || ac.worldObj == null || info == null) {
            return false;
        }
        Entity e = ac.worldObj.getEntityByID(info.entityId);
        if (e instanceof MCH_EntityAircraft) {
            MCH_EntityAircraft tgt = (MCH_EntityAircraft)e;
            return tgt.isECMJammerUsing()
                || tgt.jammingTick > 0
                ;
        }
        long nowTick = ac.worldObj.getTotalWorldTime();
        return info.isElectronicCountermeasureActive(nowTick);
    }

    private static MCH_AircraftInfo stealthAirframe(MCH_EntityAircraft ac, MCH_EntityInfo info) {
        if (info == null || info.entityClassName == null) return null;
        if (!info.entityClassName.contains("MCP_EntityPlane") && !info.entityClassName.contains("MCH_EntityHeli")) return null;
        MCH_AircraftInfo type = resolveAircraftInfo(info);
        if (type == null && ac.worldObj != null) {
            Entity live = ac.worldObj.getEntityByID(info.entityId);
            if (live instanceof MCH_EntityAircraft) type = ((MCH_EntityAircraft)live).getAcInfo();
        }
        return MCH_RadarSignature.hasReducedAspect(type) ? type : null;
    }

    private static boolean isRadarBlocked(MCH_EntityAircraft ac, MCH_EntityInfo info) {
        return MCH_EntityInfoClientTracker.isRadarTerrainBlocked(ac.getEntityId(), info.entityId)
            || outsideStealthRange(ac, info, stealthAirframe(ac, info));
    }

    private static boolean outsideStealthRange(MCH_EntityAircraft ac, MCH_EntityInfo info, MCH_AircraftInfo type) {
        return type != null && !MCH_RadarSignature.inRange(ac.getAcInfo(), type,
            ac.posX - info.posX, ac.posY - info.posY, ac.posZ - info.posZ, info.rotationYaw);
    }

    private static boolean lostStealthContact(MCH_EntityAircraft ac, MCH_EntityInfo info) {
        MCH_AircraftInfo type = stealthAirframe(ac, info);
        if (type == null) return false;
        Map<Integer, RadarContact> cache = radarContactCache.get(ac.getEntityId());
        return cache == null || !cache.containsKey(info.entityId) || outsideStealthRange(ac, info, type);
    }

    private static void dropLostStealthContact(MCH_EntityAircraft ac, RadarTrackState state, int id) {
        if (id <= 0 || !lostStealthContact(ac, MCH_EntityInfoClientTracker.getEntityInfo(id))) return;
        Map<Integer, RadarContact> cache = radarContactCache.get(ac.getEntityId());
        if (cache != null) cache.remove(id);
        if (state.selectedTargetId == id) state.selectedTargetId = -1;
        if (state.trackingTargetId == id) setTrackingTarget(ac, ac.getEntityId(), state, -1);
    }

    private static boolean isOwnLaunchedMissile(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo info) {
        if (ac == null || ac.worldObj == null || info == null) {
            return false;
        }
        Entity e = ac.worldObj.getEntityByID(info.entityId);
        if (!(e instanceof MCH_EntityBaseBullet)) {
            return false;
        }
        return isOwnLaunchedMissile(ac, player, (MCH_EntityBaseBullet)e);
    }

    private static boolean isOwnLaunchedMissile(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityBaseBullet missile) {
        if (ac == null || missile == null) {
            return false;
        }
        if (missile.shootingAircraft != null && missile.shootingAircraft.getEntityId() == ac.getEntityId()) {
            return true;
        }
        if (missile.shootingEntity != null) {
            if (missile.shootingEntity.getEntityId() == ac.getEntityId()) {
                return true;
            }
            if (player != null && missile.shootingEntity.getEntityId() == player.getEntityId()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSelfTarget(MCH_EntityAircraft ac, EntityPlayer player, MCH_EntityInfo info) {
        if (ac == null || info == null) {
            return false;
        }
        if (info.entityId == ac.getEntityId()) {
            return true;
        }
        if (player != null && info.entityId == player.getEntityId()) {
            return true;
        }
        if (ac.worldObj == null) {
            return false;
        }
        Entity e = ac.worldObj.getEntityByID(info.entityId);
        if (e == null) {
            return false;
        }
        if (e == ac || (player != null && e == player)) {
            return true;
        }
        if (e instanceof MCH_EntitySeat) {
            MCH_EntityAircraft parent = ((MCH_EntitySeat)e).getParent();
            if (parent != null && parent.getEntityId() == ac.getEntityId()) {
                return true;
            }
        }
        Entity riding = e.ridingEntity;
        if (riding != null) {
            if (riding.getEntityId() == ac.getEntityId()) {
                return true;
            }
            if (riding instanceof MCH_EntitySeat) {
                MCH_EntityAircraft parent = ((MCH_EntitySeat)riding).getParent();
                if (parent != null && parent.getEntityId() == ac.getEntityId()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isSameTeamTarget(EntityPlayer player, MCH_EntityAircraft ac, MCH_EntityInfo info) {
        if (player == null || ac == null || ac.worldObj == null || info == null) {
            return false;
        }
        Entity e = ac.worldObj.getEntityByID(info.entityId);
        if (e == null) {
            return player.getTeam() != null && player.getTeam().getRegisteredName().equals(info.teamName);
        }
        if (e instanceof MCH_EntityAircraft) {
            return ((MCH_EntityAircraft)e).isMountedSameTeamEntity(player);
        }
        if (e instanceof EntityLivingBase && player.getTeam() != null && ((EntityLivingBase)e).getTeam() != null) {
            return player.isOnSameTeam((EntityLivingBase)e);
        }
        return false;
    }

    private static double getRadarReferenceYawDeg(MCH_EntityAircraft ac, float partialTicks, boolean followTurretYaw) {
        if (ac == null) {
            return 0.0D;
        }
        if (followTurretYaw && ac instanceof MCH_EntityTank) {
            float turretPrev = ac.prevLastRiderYaw;
            float turretNow = ac.getLastRiderYaw();
            return turretPrev + (turretNow - turretPrev) * partialTicks;
        }
        return ac.prevRotationYaw + (ac.rotationYaw - ac.prevRotationYaw) * partialTicks;
    }

    private static String normalizeRadarSearchType(String value) {
        if (value == null) {
            return "SRC";
        }
        String mode = value.trim().toUpperCase(Locale.ROOT);
        if (mode.equals("TWS") || mode.equals("GMTI_SRC") || mode.equals("GMTI_TWS")
            || mode.equals("MULTI_SRC") || mode.equals("MULTI_TWS")) {
            return mode;
        }
        return "SRC";
    }

    public static String getRadarSearchType(MCH_EntityAircraft ac) {
        if (ac == null || ac.getAcInfo() == null) {
            return "SRC";
        }
        return normalizeRadarSearchType(ac.getAcInfo().radarSearchType);
    }

    private static boolean isGmtiMode(String searchType) {
        return "GMTI_SRC".equals(searchType) || "GMTI_TWS".equals(searchType);
    }

    private static boolean isMultiMode(String searchType) {
        return "MULTI_SRC".equals(searchType) || "MULTI_TWS".equals(searchType);
    }

    private static boolean isSrcLikeMode(String searchType) {
        return "SRC".equals(searchType) || "GMTI_SRC".equals(searchType) || "MULTI_SRC".equals(searchType);
    }

    static boolean isTwsLikeMode(String searchType) {
        return "TWS".equals(searchType) || "GMTI_TWS".equals(searchType) || "MULTI_TWS".equals(searchType);
    }

    private static boolean isAircraftMannedForRadarEmission(MCH_EntityAircraft ac) {
        return ac != null && ac.isRadarEnabledRuntime() && (ac.getRiddenByEntity() != null || ac.getEntityBySeatId(1) != null);
    }

    private static void setTrackingTarget(MCH_EntityAircraft ac, int aircraftId, RadarTrackState state, int newTargetId) {
        if (state == null) {
            return;
        }
        if (ac != null && newTargetId > 0) {
            MCH_EntityInfo target = MCH_EntityInfoClientTracker.getEntityInfo(newTargetId);
            if (!ac.isRadarEnabledRuntime() || target == null || isRadarBlocked(ac, target)) return;
        }
        int oldTargetId = state.trackingTargetId;
        state.trackingTargetId = newTargetId;
        if (oldTargetId != newTargetId && ac != null && ac.worldObj != null && ac.worldObj.isRemote) {
            MCH_MOD.getPacketHandler().sendToServer(new PacketRadarLockState(aircraftId, newTargetId));
        }
    }

    private static void sendRadarLockHeartbeat(MCH_EntityAircraft ac, int aircraftId, RadarTrackState state, long nowTick) {
        if (ac == null || state == null || ac.worldObj == null || !ac.worldObj.isRemote) {
            return;
        }
        dropLostStealthContact(ac, state, state.trackingTargetId);
        if (!ac.isRadarEnabledRuntime()
            || MCH_EntityInfoClientTracker.isRadarTerrainBlocked(ac.getEntityId(), state.trackingTargetId)) {
            setTrackingTarget(ac, aircraftId, state, -1);
            radarLockHeartbeatLastSendTick.remove(aircraftId);
            return;
        }
        if (state.trackingTargetId <= 0) {
            radarLockHeartbeatLastSendTick.remove(aircraftId);
            return;
        }
        Long last = radarLockHeartbeatLastSendTick.get(aircraftId);
        if (last != null && nowTick - last.longValue() < RWR_LOCK_HEARTBEAT_INTERVAL) {
            return;
        }
        MCH_MOD.getPacketHandler().sendToServer(new PacketRadarLockState(aircraftId, state.trackingTargetId));
        radarLockHeartbeatLastSendTick.put(aircraftId, nowTick);
    }

    public static void handleRadarPowerStateChanged(MCH_EntityAircraft ac, boolean enabled) {
        if (ac == null) {
            return;
        }
        int aircraftId = ac.getEntityId();
        RadarTrackState state = getOrCreateRadarTrackState(aircraftId);
        if (!enabled) {
            state.acmMode = false;
            state.selectedTargetId = -1;
            setTrackingTarget(ac, aircraftId, state, -1);
            radarLockHeartbeatLastSendTick.remove(aircraftId);
            armTrackStateMap.remove(aircraftId);
            armBvrContactCache.remove(aircraftId);
        }
    }

    private static RadarTrackState getOrCreateRadarTrackState(int aircraftId) {
        RadarTrackState state = radarTrackStateMap.get(aircraftId);
        if (state == null) {
            state = new RadarTrackState();
            state.lastUpdateTick = -1L;
            radarTrackStateMap.put(aircraftId, state);
        }
        return state;
    }

    public static int handleRadarSelectKey(boolean keyDown, EntityPlayer player, MCH_EntityAircraft ac) {
        if (!keyDown) {
            radarSelectKeyPrevDown = false;
            return 0;
        }
        if (radarSelectKeyPrevDown) {
            return 0;
        }
        radarSelectKeyPrevDown = true;
        return cycleRadarSelection(player, ac, 1, false);
    }

    public static int cycleRadarSelection(EntityPlayer player, MCH_EntityAircraft ac, int steps, boolean wheel) {
        if (steps == 0) return 0;
        if (player == null || ac == null || ac.getAcInfo() == null || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return 2;
        }
        int aircraftId = ac.getEntityId();
        long t = ac.worldObj.getTotalWorldTime();
        RadarTrackState state = getOrCreateRadarTrackState(aircraftId);
        tickRadarTrackState(state, t);
        int selectionFrom = state.selectedTargetId;
        if (state.trackingTargetId > 0) {
            selectionFrom = state.trackingTargetId;
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "select acId=%d target=%d reason=MANUAL_UNLOCK_FOR_SELECTION", aircraftId, state.trackingTargetId);
            }
            setTrackingTarget(ac, aircraftId, state, -1);
            state.lastTrackToggleTick = wheel ? -1L : t;
            if (!wheel) return -1;
        }
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache == null || cache.isEmpty()) {
            state.selectedTargetId = -1;
            return 2;
        }
        List<ContactCandidate> candidates = getSelectableCandidates(ac, player, cache, wheel ? null : state);
        if (candidates.isEmpty()) {
            state.selectedTargetId = -1;
            return 2;
        }
        int nextId = candidates.get(Math.floorMod(steps > 0 ? steps - 1 : steps, candidates.size())).entityId;
        if (selectionFrom > 0) {
            int currentIdx = -1;
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).entityId == selectionFrom) {
                    currentIdx = i;
                    break;
                }
            }
            if (currentIdx >= 0) {
                nextId = candidates.get(Math.floorMod(currentIdx + steps, candidates.size())).entityId;
            }
        }
        if (!wheel && state.selectedTargetId > 0 && state.selectedTargetId != nextId) {
            state.lastManualDroppedTargetId = state.selectedTargetId;
            state.manualDropCooldownTick = Math.max(0, ac.getAcInfo().radarRetargetCooldownTick);
        }
        state.selectedTargetId = nextId;
        if (MCH_RadarDebug.isEnabled()) {
            MCH_RadarDebug.trace(ac.worldObj, ac,
                "select acId=%d selected=%d list=%d drop=%d cd=%d",
                aircraftId, state.selectedTargetId, candidates.size(), state.lastManualDroppedTargetId, state.manualDropCooldownTick);
        }
        return 1;
    }

    public static int acquireShipSamTrack(EntityPlayer player, MCH_EntityAircraft ac, MCH_WeaponInfo weapon) {
        if (!(ac instanceof MCH_EntityShip) || !weapon.semiActiveRadar || !weapon.onlyDataLink
            || !weapon.enableDataLink || getRadarTrackingTargetId(ac) > 0) return -1;
        String mode = getRadarSearchType(ac);
        if (!"MULTI_TWS".equals(mode) && !"TWS".equals(mode)) return -1;
        MCH_EntityInfo contact = getRadarHudTarget(ac, player);
        if (!isAirRadarTargetEntity(contact) || (!weapon.canLockMissile && isMissileClassName(contact.entityClassName))
            || contact.getDistanceSqToEntity(ac) > (double)weapon.maxLockOnRange * weapon.maxLockOnRange) return -1;

        // Use the normal lock path so the radar report precedes the fire request.
        // A semi-active missile still needs this track throughout flight.
        handleRadarTrackToggleKey(true, player, ac);
        return getRadarTrackingTargetId(ac);
    }

    public static int handleRadarTrackToggleKey(boolean keyPress, EntityPlayer player, MCH_EntityAircraft ac) {
        if (!keyPress) {
            return 0;
        }
        if (player == null || ac == null || ac.getAcInfo() == null || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return 2;
        }
        int aircraftId = ac.getEntityId();
        RadarTrackState state = getOrCreateRadarTrackState(aircraftId);
        long nowTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
        if (state.lastTrackToggleTick >= 0L && nowTick - state.lastTrackToggleTick < 10L) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d reason=TOGGLE_COOLDOWN remain=%d", aircraftId, 10L - (nowTick - state.lastTrackToggleTick));
            }
            return 0;
        }
        if (state.trackingTargetId > 0) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=MANUAL_CANCEL", aircraftId, state.trackingTargetId);
            }
            setTrackingTarget(ac, aircraftId, state, -1);
            state.lastTrackToggleTick = nowTick;
            return -1;
        }
        if (state.selectedTargetId <= 0) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d reason=NO_SELECTED_TARGET", aircraftId);
            }
            // No selected target: silently ignore right-click to avoid noisy NG sound.
            return 0;
        }
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache == null || !cache.containsKey(state.selectedTargetId)) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=NO_RADAR_CONTACT", aircraftId, state.selectedTargetId);
            }
            state.selectedTargetId = -1;
            return 2;
        }
        MCH_EntityInfo target = MCH_EntityInfoClientTracker.getEntityInfo(state.selectedTargetId);
        if (target == null) {
            state.selectedTargetId = -1;
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d reason=SELECTED_TARGET_LOST", aircraftId);
            }
            return 2;
        }
        if (isOwnLaunchedMissile(ac, player, target)) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=OWN_MISSILE", aircraftId, state.selectedTargetId);
            }
            state.selectedTargetId = -1;
            return 2;
        }
        if (isSameTeamTarget(player, ac, target)) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=FRIENDLY_TARGET", aircraftId, state.selectedTargetId);
            }
            state.selectedTargetId = -1;
            return 2;
        }
        double minDistance = 15.0D;
        double maxDistance = 4096.0D;
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        if (maxDistance <= minDistance) {
            minDistance = Math.max(0.0D, maxDistance - 50.0D);
        }
        String coverage = ac.getAcInfo().radarElevationCoverage;
        String searchType = normalizeRadarSearchType(ac.getAcInfo().radarSearchType);
        float scanAz = Math.max(0.0F, Math.min(360.0F, ac.getAcInfo().radarScanAzimuthDeg));
        float scanEl = Math.max(0.0F, Math.min(180.0F, ac.getAcInfo().radarScanElevationDeg));
        float trackAz = Math.max(0.0F, Math.min(scanAz, ac.getAcInfo().radarTrackAzimuthDeg));
        float trackEl = Math.max(0.0F, Math.min(scanEl, ac.getAcInfo().radarTrackElevationDeg));
        float maxAltitude = ac.getAcInfo().radarMaxScanAltitude;
        boolean followTurretYaw = (ac instanceof MCH_EntityTank) && ac.getAcInfo().radarFollowTurretYaw;
        RadarProjection proj = projectContactStatic(ac, player, target, 0.0F, ac.getAcInfo().radarElevationReference, followTurretYaw);
        String invalidReason = getTrackingInvalidReason(ac, player, proj, target, trackAz, trackEl, coverage, ac.getAcInfo().radarMinScanAltitude, maxAltitude, maxDistance, searchType);
        if (invalidReason != null) {
            if (MCH_RadarDebug.isEnabled()) {
                MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=%s", aircraftId, state.selectedTargetId, invalidReason);
            }
            return 2;
        }
        setTrackingTarget(ac, aircraftId, state, state.selectedTargetId);
        state.lastTrackToggleTick = nowTick;
        if (MCH_RadarDebug.isEnabled()) {
            MCH_RadarDebug.trace(ac.worldObj, ac, "track toggle acId=%d target=%d reason=LOCK_ON", aircraftId, state.trackingTargetId);
        }
        return 1;
    }

    public static int handleRadarAcmToggleKey(boolean keyDown, EntityPlayer player, MCH_EntityAircraft ac) {
        if (!keyDown) {
            radarAcmKeyPrevDown = false;
            return 0;
        }
        if (radarAcmKeyPrevDown) {
            return 0;
        }
        radarAcmKeyPrevDown = true;
        if (player == null || ac == null || ac.getAcInfo() == null || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return 2;
        }
        RadarTrackState state = getOrCreateRadarTrackState(ac.getEntityId());
        if (state.acmMode) {
            if (MCH_RadarDebug.isEnabled()) {
                String reason = state.trackingTargetId > 0 ? "MANUAL_EXIT_WITH_TRACK" : "MANUAL_EXIT_NO_CAPTURE";
                MCH_RadarDebug.trace(ac.worldObj, ac, "acm toggle acId=%d mode=OFF reason=%s sel=%d trk=%d",
                    ac.getEntityId(), reason, state.selectedTargetId, state.trackingTargetId);
            }
            state.acmMode = false;
            return -1;
        }
        state.acmMode = true;
        state.selectedTargetId = -1;
        setTrackingTarget(ac, ac.getEntityId(), state, -1);
        if (MCH_RadarDebug.isEnabled()) {
            float cfgRange = ac.getAcInfo().radarMaxTargetRange;
            float acmRange = cfgRange > 0.0F ? cfgRange * 0.5F : 0.0F;
            MCH_RadarDebug.trace(ac.worldObj, ac, "acm toggle acId=%d mode=ON fov=%.1f range=%.1f",
                ac.getEntityId(), 5.0D, (double)acmRange);
        }
        return 1;
    }

    public static boolean isArmNarrowBandCurrentWeapon(MCH_EntityAircraft ac, EntityPlayer player) {
        if (ac == null || player == null) {
            return false;
        }
        if (ac.getAcInfo() == null || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return false;
        }
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        if (ws == null || ws.getCurrentWeapon() == null || ws.getCurrentWeapon().getInfo() == null) {
            return false;
        }
        MCH_WeaponInfo info = ws.getCurrentWeapon().getInfo();
        return info.antiRadiationMissile && ws.getCurrentWeapon().getCurrentMode() == 1;
    }

    public static boolean isArmCurrentWeapon(MCH_EntityAircraft ac, EntityPlayer player) {
        if (ac == null || player == null) {
            return false;
        }
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        if (ws == null || ws.getCurrentWeapon() == null || ws.getCurrentWeapon().getInfo() == null) {
            return false;
        }
        return ws.getCurrentWeapon().getInfo().antiRadiationMissile;
    }

    public static void clearRadarTrackForArmMode(MCH_EntityAircraft ac) {
        if (ac == null) {
            return;
        }
        int aircraftId = ac.getEntityId();
        RadarTrackState state = getOrCreateRadarTrackState(aircraftId);
        if (state.selectedTargetId <= 0 && state.trackingTargetId <= 0) {
            return;
        }
        state.selectedTargetId = -1;
        setTrackingTarget(ac, aircraftId, state, -1);
        radarLockHeartbeatLastSendTick.remove(aircraftId);
    }

    private static ArmTrackState getOrCreateArmTrackState(int aircraftId) {
        ArmTrackState state = armTrackStateMap.get(aircraftId);
        if (state == null) {
            state = new ArmTrackState();
            armTrackStateMap.put(aircraftId, state);
        }
        return state;
    }

    private static void refreshArmBvrContacts(MCH_EntityAircraft ac, EntityPlayer player, long nowTick) {
        if (ac == null || ac.getAcInfo() == null) {
            return;
        }
        int aircraftId = ac.getEntityId();
        int baseTtl = Math.max(15, ac.getAcInfo().radarContactHoldTick / 2);
        Map<Integer, ArmBvrContact> cache = armBvrContactCache.get(aircraftId);
        if (cache == null) {
            cache = new HashMap<Integer, ArmBvrContact>();
            armBvrContactCache.put(aircraftId, cache);
        }
        Iterator<Map.Entry<Integer, ArmBvrContact>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ArmBvrContact> e = it.next();
            ArmBvrContact c = e.getValue();
            if (c == null || c.untilTick < nowTick) {
                it.remove();
            }
        }
        List<MCH_RWRThreatEvent> events = MCH_RWRThreatClientTracker.getEvents(aircraftId);
        for (MCH_RWRThreatEvent evt : events) {
            if (evt == null || evt.emitterId <= 0 || evt.emitterId == aircraftId) {
                continue;
            }
            if (evt.emitterKind == MCH_RWRThreatEvent.EMITTER_MISSILE) {
                continue;
            }
            MCH_EntityInfo emitterInfo = MCH_EntityInfoClientTracker.getEntityInfo(evt.emitterId);
            if (!isArmContactAllowedForCurrentWeapon(ac, player, evt.emitterId)
                || isSelfTarget(ac, player, emitterInfo) || isOwnLaunchedMissile(ac, player, emitterInfo) || isSameTeamTarget(player, ac, emitterInfo)) {
                continue;
            }
            String sourceName = normalizeRwrSourceName(evt.sourceName);
            if (sourceName.isEmpty() || "?".equals(sourceName)) {
                if (emitterInfo != null && emitterInfo.entityName != null && !emitterInfo.entityName.isEmpty()) {
                    sourceName = emitterInfo.entityName;
                } else {
                    sourceName = "UNKNOWN";
                }
            }
            ArmBvrContact contact = cache.get(evt.emitterId);
            boolean stt = evt.threatMode == MCH_RWRThreatEvent.MODE_STT;
            if (contact != null && !stt && nowTick - contact.lastRefreshTick < ARM_BVR_REFRESH_MIN_TICK) {
                continue;
            }
            if (contact == null) {
                contact = new ArmBvrContact();
                contact.emitterId = evt.emitterId;
                cache.put(evt.emitterId, contact);
            }
            contact.sourceName = sourceName;
            contact.threatMode = evt.threatMode;
            contact.untilTick = nowTick + baseTtl;
            contact.lastRefreshTick = nowTick;
            contact.color = stt ? ARM_BVR_STT_COLOR : ARM_BVR_BASE_COLOR;
        }
        // Warning pulses describe who is being illuminated, not whether a radar is on.
        // Refresh passive ARM contacts from the server's current emitter state instead.
        for (MCH_EntityInfo info : MCH_EntityInfoClientTracker.getAllTrackedEntities()) {
            if (!isArmContactAllowedForCurrentWeapon(ac, player, info.entityId)
                || isSelfTarget(ac, player, info) || isSameTeamTarget(player, ac, info)) continue;
            ArmBvrContact contact = cache.get(info.entityId);
            if (contact == null) {
                contact = new ArmBvrContact();
                contact.emitterId = info.entityId;
                contact.threatMode = MCH_RWRThreatEvent.MODE_SEARCH;
                contact.color = ARM_BVR_BASE_COLOR;
                cache.put(info.entityId, contact);
            }
            contact.sourceName = info.entityName;
            contact.untilTick = nowTick + baseTtl;
        }
        it = cache.entrySet().iterator();
        while (it.hasNext()) {
            if (!isArmContactAllowedForCurrentWeapon(ac, player, it.next().getKey())) it.remove();
        }
        ArmTrackState state = getOrCreateArmTrackState(aircraftId);
        if (state.trackingTargetId > 0) {
            if (cache.containsKey(state.trackingTargetId)) {
                state.trackingLostSinceTick = -1L;
            } else {
                state.trackingTargetId = -1;
                state.trackingLostSinceTick = -1L;
            }
        }
        if (state.selectedTargetId > 0 && !cache.containsKey(state.selectedTargetId)) {
            state.selectedTargetId = -1;
        }
    }

    public static List<ArmBvrDisplayContact> getArmBvrDisplayContacts(MCH_EntityAircraft ac, EntityPlayer player) {
        List<ArmBvrDisplayContact> result = new ArrayList<ArmBvrDisplayContact>();
        if (ac == null || ac.worldObj == null) {
            return result;
        }
        long nowTick = ac.worldObj.getTotalWorldTime();
        refreshArmBvrContacts(ac, player, nowTick);
        int aircraftId = ac.getEntityId();
        Map<Integer, ArmBvrContact> cache = armBvrContactCache.get(aircraftId);
        ArmTrackState state = getOrCreateArmTrackState(aircraftId);
        if (cache == null || cache.isEmpty()) {
            return result;
        }
        for (Map.Entry<Integer, ArmBvrContact> e : cache.entrySet()) {
            ArmBvrContact c = e.getValue();
            if (c == null) {
                continue;
            }
            MCH_EntityInfo emitterInfo = MCH_EntityInfoClientTracker.getEntityInfo(c.emitterId);
            if (isSelfTarget(ac, player, emitterInfo) || isOwnLaunchedMissile(ac, player, emitterInfo) || isSameTeamTarget(player, ac, emitterInfo)) {
                continue;
            }
            if (!isArmContactAllowedForCurrentWeapon(ac, player, c.emitterId)) {
                continue;
            }
            double distance = emitterInfo != null ? Math.sqrt(emitterInfo.getDistanceSqToEntity(ac)) : 99999.0D;
            ArmBvrDisplayContact dc = new ArmBvrDisplayContact();
            dc.emitterId = c.emitterId;
            dc.name = c.sourceName;
            dc.threatMode = c.threatMode;
            dc.color = c.color;
            dc.distanceMeters = distance;
            dc.selected = state.selectedTargetId == c.emitterId;
            dc.tracking = state.trackingTargetId == c.emitterId;
            result.add(dc);
        }
        Collections.sort(result, new Comparator<ArmBvrDisplayContact>() {
            @Override
            public int compare(ArmBvrDisplayContact a, ArmBvrDisplayContact b) {
                int pa = a.tracking ? 0 : (a.selected ? 1 : 2);
                int pb = b.tracking ? 0 : (b.selected ? 1 : 2);
                if (pa != pb) {
                    return pa - pb;
                }
                int ta = getArmThreatPriority(a.threatMode);
                int tb = getArmThreatPriority(b.threatMode);
                if (ta != tb) {
                    return tb - ta;
                }
                return Double.compare(a.distanceMeters, b.distanceMeters);
            }
        });
        return result;
    }

    private static boolean isArmContactAllowedForCurrentWeapon(MCH_EntityAircraft ac, EntityPlayer player, int emitterId) {
        if (ac == null || player == null || ac.worldObj == null || ac.getAcInfo() == null
            || !ac.getAcInfo().enableRadar || !ac.isRadarEnabledRuntime()) {
            return false;
        }
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        MCH_WeaponInfo wi = ws != null ? ws.getInfo() : null;
        if (wi == null || !wi.antiRadiationMissile) {
            return false;
        }
        MCH_EntityInfo info = MCH_EntityInfoClientTracker.getEntityInfo(emitterId);
        if (info == null || !info.isArmEmitterForWeapon(wi.type)
            || !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(emitterId)
            || System.currentTimeMillis() - info.lastUpdateTime > 1500L) {
            return false;
        }
        double range = Math.max(1.0D, wi.maxLockOnRange);
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            range = Math.min(range, ac.getAcInfo().radarMaxTargetRange);
        }
        return info.getDistanceSqToEntity(ac) <= range * range;
    }

    private static int getArmThreatPriority(byte threatMode) {
        if (threatMode == MCH_RWRThreatEvent.MODE_STT) {
            return 4;
        }
        if (threatMode == MCH_RWRThreatEvent.MODE_TRACK) {
            return 3;
        }
        if (threatMode == MCH_RWRThreatEvent.MODE_SEARCH) {
            return 2;
        }
        if (threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE || threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK) {
            return 1;
        }
        return 0;
    }

    public static int handleArmSelectKey(boolean keyDown, EntityPlayer player, MCH_EntityAircraft ac) {
        if (!keyDown) {
            armSelectKeyPrevDown = false;
            return 0;
        }
        if (armSelectKeyPrevDown) {
            return 0;
        }
        armSelectKeyPrevDown = true;
        return cycleArmEmitter(player, ac, 1);
    }

    public static int cycleArmEmitter(EntityPlayer player, MCH_EntityAircraft ac, int steps) {
        if (player == null || ac == null || !isArmNarrowBandCurrentWeapon(ac, player) || ac.worldObj == null) {
            return 2;
        }
        List<ArmBvrDisplayContact> candidates = getArmBvrDisplayContacts(ac, player);
        int aircraftId = ac.getEntityId();
        ArmTrackState state = getOrCreateArmTrackState(aircraftId);
        if (candidates.isEmpty()) {
            state.selectedTargetId = -1;
            return 2;
        }
        int nextId = candidates.get(0).emitterId;
        if (state.selectedTargetId > 0) {
            int cur = -1;
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).emitterId == state.selectedTargetId) {
                    cur = i;
                    break;
                }
            }
            if (cur >= 0) {
                nextId = candidates.get(Math.floorMod(cur + steps, candidates.size())).emitterId;
            }
        }
        state.selectedTargetId = nextId;
        return 1;
    }

    public static int handleArmTrackToggleKey(boolean keyDown, EntityPlayer player, MCH_EntityAircraft ac) {
        if (!keyDown) {
            armTrackKeyPrevDown = false;
            return 0;
        }
        if (armTrackKeyPrevDown) {
            return 0;
        }
        armTrackKeyPrevDown = true;
        if (player == null || ac == null || !isArmNarrowBandCurrentWeapon(ac, player) || ac.worldObj == null) {
            return 2;
        }
        long nowTick = ac.worldObj.getTotalWorldTime();
        int aircraftId = ac.getEntityId();
        ArmTrackState state = getOrCreateArmTrackState(aircraftId);
        refreshArmBvrContacts(ac, player, nowTick);
        Map<Integer, ArmBvrContact> cache = armBvrContactCache.get(aircraftId);
        if (state.trackingTargetId > 0) {
            if (nowTick - state.lastTrackAcquireTick < ARM_TRACK_UNLOCK_INPUT_GUARD_TICK) {
                return 0;
            }
            state.trackingTargetId = -1;
            state.trackingLostSinceTick = -1L;
            return -1;
        }
        if (state.selectedTargetId <= 0 || cache == null || !cache.containsKey(state.selectedTargetId)
            || !isArmContactAllowedForCurrentWeapon(ac, player, state.selectedTargetId)) {
            return 2;
        }
        state.trackingTargetId = state.selectedTargetId;
        state.lastTrackAcquireTick = nowTick;
        state.trackingLostSinceTick = -1L;
        return 1;
    }

    public static int getArmTrackingTargetId(MCH_EntityAircraft ac) {
        if (ac == null || ac.worldObj == null) {
            return -1;
        }
        refreshArmBvrContacts(ac, Minecraft.getMinecraft().thePlayer, ac.worldObj.getTotalWorldTime());
        ArmTrackState state = armTrackStateMap.get(ac.getEntityId());
        return state != null ? state.trackingTargetId : -1;
    }

    public static int getArmSelectedTargetId(MCH_EntityAircraft ac) {
        if (ac == null) {
            return -1;
        }
        ArmTrackState state = armTrackStateMap.get(ac.getEntityId());
        return state != null ? state.selectedTargetId : -1;
    }

    public static int getRadarTrackingTargetId(MCH_EntityAircraft ac) {
        if (ac == null) {
            return -1;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        return state != null ? state.trackingTargetId : -1;
    }

    public static int getRadarSelectedTargetId(MCH_EntityAircraft ac) {
        if (ac == null) {
            return -1;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        return state != null ? state.selectedTargetId : -1;
    }

    public static boolean isRadarTargetSelectedOrTracking(MCH_EntityAircraft ac, int entityId) {
        if (ac == null || entityId <= 0) {
            return false;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        return state != null && (state.selectedTargetId == entityId || state.trackingTargetId == entityId);
    }

    public static boolean isRadarTargetTracking(MCH_EntityAircraft ac, int entityId) {
        if (ac == null || entityId <= 0) {
            return false;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        return state != null && state.trackingTargetId == entityId;
    }

    public static boolean isRadarTargetSelected(MCH_EntityAircraft ac, int entityId) {
        if (ac == null || entityId <= 0) {
            return false;
        }
        RadarTrackState state = radarTrackStateMap.get(ac.getEntityId());
        return state != null && state.selectedTargetId == entityId;
    }

    public static RadarDisplayFrame buildRadarDisplayFrame(MCH_EntityAircraft ac, EntityPlayer player, float partialTicks) {
        RadarDisplayFrame frame = new RadarDisplayFrame();
        frame.aircraft = ac;
        if (ac == null || ac.getAcInfo() == null || !ac.getAcInfo().enableRadar) {
            return frame;
        }
        int aircraftId = ac.getEntityId();
        RadarTrackState state = radarTrackStateMap.get(aircraftId);
        if (state != null) {
            frame.acmMode = state.acmMode;
        }
        int scanTick = Math.max(1, ac.getAcInfo().radarScanTick);
        int usedScanTick = frame.acmMode ? Math.max(1, scanTick / 4) : scanTick;
        long worldTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;
        double phase = ((double)(worldTick % usedScanTick) + partialTicks) / (double)usedScanTick;
        if (phase > 1.0D) {
            phase = phase - Math.floor(phase);
        }
        frame.scanPhase = phase;

        double minDistance = _MIN_DISTANCE;
        double maxDistance = _MAX_DISTANCE;
        if (ac instanceof MCH_EntityTank || (ac instanceof MCP_EntityPlane && ac.getAcInfo().isFloat)) {
            minDistance = 15.0D;
            maxDistance = 4096.0D;
        }
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        if (maxDistance <= minDistance) {
            minDistance = Math.max(0.0D, maxDistance - 50.0D);
        }
        String elevationRef = ac.getAcInfo().radarElevationReference;
        String elevationCoverage = ac.getAcInfo().radarElevationCoverage;
        String searchType = normalizeRadarSearchType(ac.getAcInfo().radarSearchType);
        boolean srcLikeMode = isSrcLikeMode(searchType);
        boolean twsLikeMode = isTwsLikeMode(searchType);
        boolean followTurretYaw = (ac instanceof MCH_EntityTank) && ac.getAcInfo().radarFollowTurretYaw;
        float scanAzClamp = Math.max(0.0F, Math.min(360.0F, ac.getAcInfo().radarScanAzimuthDeg));
        float scanElClamp = Math.max(0.0F, Math.min(180.0F, ac.getAcInfo().radarScanElevationDeg));
        float minAltitude = ac.getAcInfo().radarMinScanAltitude;
        float maxAltitude = ac.getAcInfo().radarMaxScanAltitude;
        validateTrackingStateImmediate(ac, player, aircraftId, partialTicks, elevationRef, followTurretYaw, elevationCoverage,
            scanAzClamp, scanElClamp, minAltitude, maxAltitude, maxDistance, searchType);
        pruneRadarContactsImmediate(ac, player, aircraftId, partialTicks, elevationRef, followTurretYaw, elevationCoverage,
            scanAzClamp, scanElClamp, minAltitude, maxAltitude, maxDistance, searchType);
        double acmMaxDistance = Math.max(minDistance + 1.0D, (ac.getAcInfo().radarMaxTargetRange > 0.0F
            ? ac.getAcInfo().radarMaxTargetRange : maxDistance) * 0.5D);
        if (player != null && ac == MCH_EntityAircraft.getAircraft_RiddenOrControl(player)
            && ac.isRadarEnabledRuntime() && ac.jammingTick <= 0) {
            decayRadarContactsStatic(aircraftId, worldTick);
            if (frame.acmMode) {
                refreshRadarContactsAcm(aircraftId, ac, player, worldTick, partialTicks, usedScanTick, 5.0F, scanElClamp,
                    elevationRef, elevationCoverage, followTurretYaw, minDistance, acmMaxDistance);
            } else {
                refreshRadarContactsStatic(aircraftId, ac, player, worldTick, partialTicks, usedScanTick, scanAzClamp,
                    scanElClamp, elevationRef, elevationCoverage, followTurretYaw, minDistance, maxDistance);
            }
        }
        state = radarTrackStateMap.get(aircraftId);
        if (state != null) {
            frame.acmMode = state.acmMode;
            frame.selectedTargetId = state.selectedTargetId;
            frame.trackingTargetId = state.trackingTargetId;
        } else {
            frame.selectedTargetId = -1;
            frame.trackingTargetId = -1;
        }
        frame.scanAzimuthDeg = scanAzClamp;
        frame.trackAzimuthDeg = Math.max(0.0D, Math.min(frame.scanAzimuthDeg, ac.getAcInfo().radarTrackAzimuthDeg));
        frame.panelFillAlpha = Math.max(0.0D, Math.min(1.0D, ac.getAcInfo().radarPanelFillAlpha));
        frame.srcLikeMode = srcLikeMode;
        frame.twsLikeMode = twsLikeMode;
        frame.showMainSweep = !(srcLikeMode && frame.trackingTargetId > 0) && !frame.acmMode;
        frame.scanAxisDeg = -90.0D;
        frame.acmAxisDeg = -90.0D;
        frame.acmAzimuthDeg = frame.acmMode ? 5.0D : 0.0D;
        if (frame.acmMode) {
            double[] center = computeAcmCenterAnglesFromMouse(ac, player, partialTicks, elevationRef, followTurretYaw);
            if (center != null) {
                frame.acmAxisDeg += center[0];
            }
        }
        double renderMaxDistance = frame.acmMode ? acmMaxDistance : maxDistance;
        frame.maxDistanceMeters = (int)Math.round(renderMaxDistance);
        frame.halfAzimuthDeg = frame.scanAzimuthDeg >= 359.9D ? 180 : (int)Math.round(frame.scanAzimuthDeg * 0.5D);
        frame.modeLabel = searchType;
        if (frame.acmMode) {
            frame.modeLabel = "ACM";
        } else if (frame.trackingTargetId > 0) {
            if ("SRC".equals(searchType)) {
                frame.modeLabel = "STT";
            } else if ("TWS".equals(searchType)) {
                frame.modeLabel = "TWS*";
            } else if ("GMTI_SRC".equals(searchType)) {
                frame.modeLabel = "GMTI STT";
            } else if ("GMTI_TWS".equals(searchType)) {
                frame.modeLabel = "GMTI TWS*";
            } else if ("MULTI_SRC".equals(searchType)) {
                frame.modeLabel = "MULTI STT";
            } else if ("MULTI_TWS".equals(searchType)) {
                frame.modeLabel = "MULTI TWS*";
            }
        } else if ("GMTI_SRC".equals(searchType)) {
            frame.modeLabel = "GMTI SRC";
        } else if ("GMTI_TWS".equals(searchType)) {
            frame.modeLabel = "GMTI TWS";
        } else if ("MULTI_SRC".equals(searchType)) {
            frame.modeLabel = "MULTI SRC";
        } else if ("MULTI_TWS".equals(searchType)) {
            frame.modeLabel = "MULTI TWS";
        }

        boolean hasTrackingPoint = false;
        Map<Integer, RadarContact> cache = radarContactCache.get(aircraftId);
        if (cache != null && !cache.isEmpty()) {
            for (Integer id : cache.keySet()) {
                MCH_EntityInfo info = MCH_EntityInfoClientTracker.getEntityInfo(id);
                if (info == null) {
                    continue;
                }
                if (isSelfTarget(ac, player, info) || isOwnLaunchedMissile(ac, player, info)) {
                    continue;
                }
                if (isSameTeamTarget(player, ac, info) || isTargetCountermeasureActive(ac, info) || isRadarBlocked(ac, info)) {
                    continue;
                }
                RadarProjection proj = projectContactStatic(ac, player, info, partialTicks, elevationRef, followTurretYaw);
                if (proj == null) {
                    continue;
                }
                double targetAgl = resolveTrackedAgl(ac.worldObj, info, info.posX, info.posY, info.posZ);
                if (!isProjectionInsideScanRange(proj, targetAgl, scanAzClamp, scanElClamp, elevationCoverage, minAltitude, maxAltitude, maxDistance, searchType, info)) {
                    continue;
                }
                double rr = (proj.distance - minDistance) / Math.max(1.0D, maxDistance - minDistance);
                rr = Math.max(0.0D, Math.min(1.0D, rr));
                double angle = Math.toRadians(-90.0D + proj.bearingDeg);
                RadarDisplayPoint p = new RadarDisplayPoint();
                p.x = Math.cos(angle) * rr;
                p.y = Math.sin(angle) * rr;
                p.selected = frame.selectedTargetId == id;
                p.tracking = frame.trackingTargetId == id;
                if (p.tracking) {
                    hasTrackingPoint = true;
                }
                p.pointSize = info.entityClassName.contains("MCH_EntityAAMissile")
                    || info.entityClassName.contains("MCH_EntityASMissile")
                    || info.entityClassName.contains("MCH_EntityATMissile")
                    || info.entityClassName.contains("MCH_EntityTvMissile") ? 1
                    : isRadarVehicle(info.entityClassName) ? 3 : 2;
                if (p.pointSize == 3) {
                    double vx = info.posX - info.lastTickPosX;
                    double vy = info.posY - info.lastTickPosY;
                    double vz = info.posZ - info.lastTickPosZ;
                    double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
                    if (speed > 1.0E-4D) {
                        RadarProjection nextProj = projectPointStatic(ac, player, info.posX + vx, info.posY + vy, info.posZ + vz, partialTicks, elevationRef, followTurretYaw);
                        if (nextProj != null) {
                            double nrr = (nextProj.distance - minDistance) / Math.max(1.0D, maxDistance - minDistance);
                            nrr = Math.max(0.0D, Math.min(1.0D, nrr));
                            double na = Math.toRadians(-90.0D + nextProj.bearingDeg);
                            double nx = Math.cos(na) * nrr;
                            double ny = Math.sin(na) * nrr;
                            double dx = nx - p.x;
                            double dy = ny - p.y;
                            double len = Math.sqrt(dx * dx + dy * dy);
                            if (len > 1.0E-4D) {
                                p.velX = dx / len;
                                p.velY = dy / len;
                                p.velLen = Math.max(0.10D, Math.min(0.22D, 0.10D + speed * 0.06D));
                                p.hasVelocity = true;
                            }
                        }
                    }
                }
                frame.points.add(p);
            }
        }
        if (frame.trackingTargetId > 0 && !hasTrackingPoint) {
            MCH_EntityInfo tInfo = MCH_EntityInfoClientTracker.getEntityInfo(frame.trackingTargetId);
            if (tInfo != null && !isRadarBlocked(ac, tInfo) && !isSelfTarget(ac, player, tInfo) && !isOwnLaunchedMissile(ac, player, tInfo)) {
                RadarProjection tProj = projectContactStatic(ac, player, tInfo, partialTicks, elevationRef, followTurretYaw);
                if (tProj != null) {
                    double rr = (tProj.distance - minDistance) / Math.max(1.0D, maxDistance - minDistance);
                    rr = Math.max(0.0D, Math.min(1.0D, rr));
                    double angle = Math.toRadians(-90.0D + tProj.bearingDeg);
                    RadarDisplayPoint tp = new RadarDisplayPoint();
                    tp.x = Math.cos(angle) * rr;
                    tp.y = Math.sin(angle) * rr;
                    tp.selected = frame.selectedTargetId == frame.trackingTargetId;
                    tp.tracking = true;
                    tp.pointSize = 2;
                    frame.points.add(tp);
                }
            }
        }
        frame.valid = true;
        return frame;
    }

    public static RWRDisplayFrame buildRWRDisplayFrame(MCH_EntityAircraft ac, EntityPlayer player, float partialTicks) {
        RWRDisplayFrame frame = new RWRDisplayFrame();
        frame.aircraft = ac;

        if (ac == null || ac.getAcInfo() == null || !showsLegacyRwr(ac)) {
            return frame;
        }

        long nowTick = ac.worldObj != null ? ac.worldObj.getTotalWorldTime() : 0L;

        MCH_RWRThreatTable table = MCH_RWRThreatClientTracker.getTable(ac.getEntityId());
        RwrHudState hudState = updateRwrHudState(ac, nowTick);

        if (hudState != null) {
            if (hudState.missileUntilTick >= nowTick && !hudState.missileSourceName.isEmpty()) {
                frame.missileSourceName = hudState.missileSourceName;
                frame.missileUntilTick = hudState.missileUntilTick;
            }
            if (hudState.lockUntilTick >= nowTick && !hudState.lockSourceName.isEmpty()) {
                frame.lockSourceName = hudState.lockSourceName;
                frame.lockUntilTick = hudState.lockUntilTick;
            }
            for (Map.Entry<String, Long> e : hudState.scanEvents.entrySet()) {
                if (e.getValue() >= nowTick) {
                    frame.scanSources.add(e.getKey());
                }
            }
        }

        double minDistance = _MIN_DISTANCE;
        double maxDistance = _RWR_RING_MAX_DISTANCE;
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        if (maxDistance <= minDistance) {
            minDistance = Math.max(0.0D, maxDistance - 50.0D);
        }
        frame.maxDistanceMeters = (int) Math.round(maxDistance);

        if (table != null && table.events != null) {

            for (MCH_RWRThreatEvent evt : table.events) {
                if (evt == null || evt.emitterId == ac.getEntityId()) {
                    continue;
                }
                String name = normalizeRwrSourceName(evt.sourceName);
                if (name.isEmpty() || "?".equals(name)) {
                    if (evt.emitterKind == MCH_RWRThreatEvent.EMITTER_MISSILE) {
                        name = "MSL";
                    } else {
                        MCH_EntityInfo emitterInfo = MCH_EntityInfoClientTracker.getEntityInfo(evt.emitterId);
                        if (emitterInfo != null && emitterInfo.entityName != null && !emitterInfo.entityName.trim().isEmpty()) {
                            name = emitterInfo.entityName.trim();
                        } else {
                            name = "UNKNOWN";
                        }
                    }
                }

                double distance = evt.distanceMeters > 0.0F ? evt.distanceMeters
                    : (maxDistance - MCH_RWRThreatEvent.clamp01(evt.strength) * (maxDistance - minDistance));
                if (distance <= 1.0E-4D) {
                    continue;
                }
                distance = Math.max(minDistance, Math.min(maxDistance, distance));
                double rangeNorm = (distance - minDistance) / Math.max(1.0D, maxDistance - minDistance);
                rangeNorm = Math.max(0.0D, Math.min(1.0D, rangeNorm));
                double angleRad = Math.toRadians(evt.bearingDeg - 90.0D);

                boolean isMsl = evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_ACTIVE
                             || evt.threatMode == MCH_RWRThreatEvent.MODE_MSL_DATALINK;
                int color = resolveThreatColor(evt, nowTick);
                if (isMsl && hudState != null && hudState.missileUntilTick >= nowTick) {
                    boolean strong = ((nowTick / 3) & 1L) == 0L;
                    color = strong ? 0xFF2D2D : 0xCC3030;
                }

                RWRDisplayPoint point = new RWRDisplayPoint();
                point.rangeNorm = rangeNorm;
                point.angleRad = angleRad;
                point.color = color;
                point.label = name;
                point.threatMode = evt.threatMode;
                point.isMissile = isMsl;
                point.distanceMeters = distance;
                frame.points.add(point);
            }

            java.util.Collections.sort(frame.points, new java.util.Comparator<RWRDisplayPoint>() {
                @Override
                public int compare(RWRDisplayPoint a, RWRDisplayPoint b) {
                    return Double.compare(b.distanceMeters, a.distanceMeters);
                }
            });

            while (frame.points.size() > 12) {
                frame.points.remove(frame.points.size() - 1);
            }
        }

        frame.valid = true;
        return frame;
    }

    private static boolean showsLegacyRwr(MCH_EntityAircraft ac) {
        return ac.getAcInfo().hasRWR && !(ac instanceof MCH_EntityShip) && !VehicleHudProfile.usesMissileWarningOnly(ac)
            && !VehicleHudProfile.isMbtOrIfv(ac)
            && !"m142".equalsIgnoreCase(ac.getAcInfo().name);
    }

    private static List<ContactCandidate> getSelectableCandidates(MCH_EntityAircraft ac, EntityPlayer player, Map<Integer, RadarContact> cache, RadarTrackState state) {
        List<ContactCandidate> result = new ArrayList<ContactCandidate>();
        if (ac == null || player == null || ac.getAcInfo() == null || cache == null || cache.isEmpty()) {
            return result;
        }
        String elevationRef = ac.getAcInfo().radarElevationReference;
        MCH_WeaponInfo weapon = radarWeapon(ac, player);
        boolean followTurretYaw = (ac instanceof MCH_EntityTank) && ac.getAcInfo().radarFollowTurretYaw;
        double maxDistance = 4096.0D;
        if (ac.getAcInfo().radarMaxTargetRange > 0.0F) {
            maxDistance = Math.min(maxDistance, ac.getAcInfo().radarMaxTargetRange);
        }
        for (Integer id : cache.keySet()) {
            if (state != null && state.manualDropCooldownTick > 0 && state.lastManualDroppedTargetId == id) {
                continue;
            }
            MCH_EntityInfo info = MCH_EntityInfoClientTracker.getEntityInfo(id);
            if (info == null) {
                continue;
            }
            if (!acceptsRadarTarget(ac, player, weapon, info, true)) {
                if (MCH_RadarDebug.isEnabled() && isMissileClassName(info.entityClassName)) {
                    MCH_RadarDebug.trace(ac.worldObj, ac,
                        "select rejected missile=%d ammo=%s range=%.1f live=%s delta=%.2f,%.2f,%.2f",
                        id, info.entityName, info.getDistanceToEntity(ac), ac.worldObj.getEntityByID(id) != null,
                        info.posX - info.lastTickPosX, info.posY - info.lastTickPosY, info.posZ - info.lastTickPosZ);
                }
                continue;
            }
            if (isSelfTarget(ac, player, info) || isOwnLaunchedMissile(ac, player, info)) {
                continue;
            }
            if (isSameTeamTarget(player, ac, info) || isTargetCountermeasureActive(ac, info) || isRadarBlocked(ac, info)) {
                continue;
            }
            RadarProjection proj = projectContactStatic(ac, player, info, 0.0F, elevationRef, followTurretYaw);
            if (proj == null || proj.distance <= 1.0E-4D) {
                continue;
            }
            double angleNorm = Math.min(1.0D, Math.abs(proj.bearingDeg) / 180.0D);
            double distNorm = Math.min(1.0D, proj.distance / Math.max(1.0D, maxDistance));
            ContactCandidate c = new ContactCandidate();
            c.entityId = id;
            c.score = angleNorm * 0.7D + distNorm * 0.3D;
            result.add(c);
        }
        Collections.sort(result, new Comparator<ContactCandidate>() {
            @Override
            public int compare(ContactCandidate a, ContactCandidate b) {
                int rank = Double.compare(a.score, b.score);
                return rank != 0 ? rank : Integer.compare(a.entityId, b.entityId);
            }
        });
        return result;
    }

    private static void tickRadarTrackState(RadarTrackState state, long worldTick) {
        if (state == null) {
            return;
        }
        if (state.lastUpdateTick < 0L) {
            state.lastUpdateTick = worldTick;
            return;
        }
        long elapsed = worldTick - state.lastUpdateTick;
        if (elapsed > 0L && state.manualDropCooldownTick > 0) {
            state.manualDropCooldownTick -= (int)elapsed;
            if (state.manualDropCooldownTick < 0) {
                state.manualDropCooldownTick = 0;
            }
        }
        state.lastUpdateTick = worldTick;
    }

    private static class RadarProjection {
        public double bearingDeg;
        public double elevationDeg;
        public double distance;
    }

    private static class RcsProfile {
        public float detectFactor = 1.0F;
        public float holdTimeFactor = 1.0F;
        public boolean reliableAirframe;
    }

    public static class RadarDisplayPoint {
        public double x;
        public double y;
        public boolean selected;
        public boolean tracking;
        public int pointSize = 2;
        public boolean hasVelocity = false;
        public double velX = 0.0D;
        public double velY = 0.0D;
        public double velLen = 0.0D;
    }

    public static class RadarDisplayFrame {
        public MCH_EntityAircraft aircraft = null;
        public boolean valid = false;
        public boolean acmMode = false;
        public int selectedTargetId = -1;
        public int trackingTargetId = -1;
        public double scanPhase = 0.0D;
        public double scanAzimuthDeg = 360.0D;
        public double trackAzimuthDeg = 90.0D;
        public double panelFillAlpha = 0.075D;
        public boolean srcLikeMode = false;
        public boolean twsLikeMode = false;
        public boolean showMainSweep = true;
        public double scanAxisDeg = -90.0D;
        public double acmAxisDeg = -90.0D;
        public double acmAzimuthDeg = 0.0D;
        public int maxDistanceMeters = 0;
        public int halfAzimuthDeg = 180;
        public String modeLabel = "SRC";
        public final List<RadarDisplayPoint> points = new ArrayList<RadarDisplayPoint>();
    }

    public static class RWRDisplayPoint {
        public double rangeNorm;
        public double angleRad;
        public int color;
        public String label;
        public byte threatMode;
        public boolean isMissile;
        public double distanceMeters;
    }

    public static class RWRDisplayFrame {
        public MCH_EntityAircraft aircraft;
        public boolean valid = false;
        public String missileSourceName = "";
        public long missileUntilTick = -1L;
        public String lockSourceName = "";
        public long lockUntilTick = -1L;
        public final List<String> scanSources = new ArrayList<String>();
        public final List<RWRDisplayPoint> points = new ArrayList<RWRDisplayPoint>();
        public int maxDistanceMeters = 4096;
    }

    private static class RadarContact {
        public int ttl;
    }

    private static class RadarTrackState {
        public int selectedTargetId = -1;
        public int trackingTargetId = -1;
        public int lastManualDroppedTargetId = -1;
        public int manualDropCooldownTick = 0;
        public long lastUpdateTick = -1L;
        public long lastTrackToggleTick = -1L;
        public boolean acmMode = false;
    }

    private static class ArmTrackState {
        public int selectedTargetId = -1;
        public int trackingTargetId = -1;
        public long lastTrackAcquireTick = -1L;
        public long trackingLostSinceTick = -1L;
    }

    private static class ArmBvrContact {
        public int emitterId = -1;
        public String sourceName = "UNKNOWN";
        public byte threatMode = MCH_RWRThreatEvent.MODE_SEARCH;
        public int color = ARM_BVR_BASE_COLOR;
        public long untilTick = -1L;
        public long lastRefreshTick = -1L;
    }

    public static class ArmBvrDisplayContact {
        public int emitterId = -1;
        public String name = "UNKNOWN";
        public byte threatMode = MCH_RWRThreatEvent.MODE_SEARCH;
        public int color = ARM_BVR_BASE_COLOR;
        public boolean selected = false;
        public boolean tracking = false;
        public double distanceMeters = 0.0D;
    }

    private static class ContactCandidate {
        public int entityId;
        public double score;
    }

    private static class RadarRenderPoint {
        public double x;
        public double y;
    }

    private static class RwrHudState {
        boolean ownMissileTracking;
        public final Map<String, Long> scanEvents = new LinkedHashMap<String, Long>();
        public final Map<Integer, Integer> searchTtlByEmitter = new HashMap<Integer, Integer>();
        public String missileSourceName = "";
        public long missileUntilTick = -1L;
        public String lockSourceName = "";
        public long lockUntilTick = -1L;
    }

    private static class RwrHudLayout {
        public double offsetX;
        public double offsetY;
        public double width;
        public double height;
        public float fontScale;
        public double lineStep;
        public int scanColor;
        public int frameColor;
    }

    private static class ScissorState {
        public boolean wasEnabled;
    }
}
