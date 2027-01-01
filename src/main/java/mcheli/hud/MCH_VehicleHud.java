package mcheli.hud;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import cpw.mods.fml.common.Loader;
import mcheli.MCH_Camera;
import mcheli.MCH_ClientCommonTickHandler;
import mcheli.MCH_Config;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_ViewEntityDummy;
import mcheli.MCH_VehicleControls;
import mcheli.MCH_CountermeasureProgram;
import mcheli.MCH_KeyName;
import mcheli.MCH_Key;
import mcheli.MCH_ConfigPrm;
import mcheli.MCH_ServerSettings;
import mcheli.aircraft.MCH_AircraftClientTickHandler;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_AircraftCommonGui;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_RenderAircraft;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.integration.wgmap.WGMapGpsTarget;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge.HudWaypoint;
import mcheli.plane.MCP_EntityPlane;
import mcheli.render.MCH_RenderCCIP;
import mcheli.render.MCH_RenderGPSPosition;
import mcheli.render.MCH_RenderMortarRadar;
import mcheli.render.MCH_RenderRWR;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_WeaponAAMissile;
import mcheli.weapon.MCH_WeaponATMissile;
import mcheli.weapon.MCH_GPSPosition;
import mcheli.weapon.MCH_IGuidanceSystem;
import mcheli.weapon.MCH_LaserGuidanceSystem;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.wrapper.W_Reflection;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

@SideOnly(Side.CLIENT)
public final class MCH_VehicleHud extends MCH_AircraftCommonGui {
    private static final int TEXT_HINT = 0xffe2f8df;
    private static final int GREEN = 0xff00ff00;
    private static final int GPS_PINNED = 0xffff5555;
    private static final int WARNING = 0xffffcf75;
    private static final int UNREADY = 0xffff827b;
    private static final int INACTIVE_APS = 0xffff5048;
    private static final int PANEL = 0xb419272e;
    private static final int MARGIN = 8;
    private static final int TURRET_AIM_LENGTH = 18;
    private static final int TURRET_OFFSET_FROM_HEALTH = 29 + TURRET_AIM_LENGTH;
    private static final int ROW = 11;
    private static final int CREW_TOP = 58;
    private static final int RING_STEPS = 48;
    private static final float IR_SEEKER_RADIUS = 11.0F;
    private static final float IR_LOCK_TICK = 4.0F;
    private static final float[] RING_X = new float[RING_STEPS + 1];
    private static final float[] RING_Y = new float[RING_STEPS + 1];
    private static final String[] HEADINGS = new String[360];
    private static final String[] PERCENTAGES = new String[101];

    static {
        for (int i = 0; i <= RING_STEPS; i++) {
            double angle = i * 2.0 * Math.PI / RING_STEPS;
            RING_X[i] = (float) Math.sin(angle);
            RING_Y[i] = (float) -Math.cos(angle);
        }
        for (int i = 0; i < HEADINGS.length; i++) {
            HEADINGS[i] = (i < 10 ? "00" : i < 100 ? "0" : "") + i;
        }
        for (int i = 0; i < PERCENTAGES.length; i++) PERCENTAGES[i] = i + "%";
    }

    private static final String[] PITCH_LABELS = {"0", "10", "20", "30", "40", "50", "60", "70", "80", "90"};
    private String speedReadout, altitudeReadout;
    private String climbReadout = "V/S 0";
    private final int[] weaponSlots = new int[9];
    private final int[] slotKeyIndices = new int[9];
    private final String[] slotNumbers = {"1", "2", "3", "4", "5", "6", "7", "8", "9"};
    private final String[] slotAmmo = new String[9];
    private List<HudWaypoint> gpsWaypoints = Collections.emptyList();
    private Vec3[] gpsProjected = new Vec3[0];
    private VehicleHudViewport viewport;
    private String[] crew = new String[0];
    private int seat, percent, crewFirst, crewCount, slotCount, slotWidth;
    private int dataTick = Integer.MIN_VALUE;
    private MCH_EntityAircraft lastAircraft;
    private EntityPlayer lastPlayer;
    private boolean lastGunner;
    private int lastWeaponId;
    private String weaponName, weaponStatus, instruments, flightState;
    private int throttle, signedThrottle, fuel;
    private boolean bidirectional;
    private boolean flying, stationary, hasFuel, hasGear, hasTurret;
    private boolean thermalPalette;
    private String contextHint, exitHint, reloadHint;
    private final String[] systems = new String[12];
    private final int[] systemBindings = new int[systems.length];
    private final int[] systemColors = new int[systems.length];
    private int systemCount, countermeasureCount;
    private int playerListLeft, playerListRight, playerListTop, playerListBottom, nextDisplacedTipY;
    private final Tessellator mesh = Tessellator.instance;
    private final VehicleHintLayout hints = new VehicleHintLayout();
    private boolean hintsReady, hintsThirdPerson;

    public MCH_VehicleHud(Minecraft mc) {
        super(mc);
    }

    @Override
    public boolean isDrawGui(EntityPlayer player) {
        return MCH_EntityAircraft.getAircraft_RiddenOrControl(player) != null;
    }

    @Override
    public void drawGui(EntityPlayer player, boolean thirdPerson) {
        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        if (aircraft == null || aircraft.getAcInfo() == null) return;
        long total = HudProfiler.begin("mchr.hud.vehicle");
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
        try {
            viewport = new VehicleHudViewport(mc.displayWidth, mc.displayHeight, scaleFactor);
            viewport.applyScale();
            width = viewport.layoutWidth;
            height = viewport.layoutHeight;
            centerX = width / 2;
            centerY = height / 2;
            GL11.glLineWidth((float) viewport.pixelsPerUnit);
            boolean missileView = !thirdPerson && aircraft.isMissileCameraMode(player) && aircraft.getTVMissile() != null;
            if (!thirdPerson && aircraft.getCameraMode(player) == 1) drawNightVisionNoise();
            if (missileView) drawTvMissileNoise(aircraft, aircraft.getTVMissile());
            boolean showHints = showControlHints();
            boolean hideHud = thirdPerson && !MCH_Config.DisplayHUDThirdPerson.prmBool;
            if (hideHud && !showHints) {
                drawHitBullet(aircraft, 0, aircraft.getSeatIdByEntity(player));
                return;
            }

            VehicleHudProfile vehicleProfile = aircraft.getAcInfo().hudProfile;
            boolean helicopter = aircraft instanceof MCH_EntityHeli || vehicleProfile == VehicleHudProfile.HELICOPTER;
            boolean gunner = aircraft.getIsGunnerMode(player);
            int activeId = aircraft.getCurrentWeaponID(player);
            if (aircraft != lastAircraft || player != lastPlayer || player.ticksExisted != dataTick
                || gunner != lastGunner || activeId != lastWeaponId || seat != aircraft.getSeatIdByEntity(player)) {
                hintsReady = false;
                long data = HudProfiler.begin("mchr.hud.data");
                try {
                    sample(aircraft, player, helicopter, gunner);
                } finally {
                    HudProfiler.end(data);
                }
            }
            boolean flightHud = flying && !gunner && seat == 0 && !missileView;
            boolean gunnerCompass = gunner && !missileView;
            boolean sightCompass = !flightHud;
            thermalPalette = !thirdPerson && MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION;
            updatePlayerListBounds();
            boolean thermalGunner = thermalPalette && gunner && !missileView;
            MCH_WeaponInfo weapon = activeId >= 0 ? aircraft.getWeaponInfoById(activeId) : null;
            if (!aircraft.isWeaponAvailableInMode(player, weapon)) weapon = null;
            boolean hornSelected = isHorn(weapon);
            if (hornSelected) weapon = null;
            MCH_WeaponSet activeSet = weapon == null ? null : aircraft.getWeapon(activeId);
            MCH_WeaponBase activeWeapon = activeSet == null ? null : activeSet.getCurrentWeapon();
            boolean dummy = weapon != null && "dummy".equalsIgnoreCase(weapon.type);
            boolean reticle = !hornSelected && !aircraft.isDestroyed() && (missileView || gunnerCompass || weapon != null && !dummy)
                && mc.gameSettings.thirdPersonView != 2;
            WeaponHudProfile profile = WeaponHudProfile.reticleFor(weapon, flightHud && !helicopter,
                helicopter ? VehicleHudProfile.HELICOPTER : vehicleProfile, !flying);
            boolean radarCue = reticle && !missileView && !dummy && profile == WeaponHudProfile.RADAR;
            if (profile == WeaponHudProfile.RADAR && (aircraft.isAirToGroundGunnerMode(player) || thermalPalette)) profile = WeaponHudProfile.AUTO;
            if (missileView || dummy) profile = WeaponHudProfile.AUTO;
            if (profile == WeaponHudProfile.HELICOPTER_LASER && weapon.hudProfile == WeaponHudProfile.AUTO
                && "tvmissile".equalsIgnoreCase(weapon.type) && activeWeapon != null && activeWeapon.getCurrentMode() == 0) {
                profile = flying ? WeaponHudProfile.HELICOPTER_GUIDED : WeaponHudProfile.TANK_ATGM;
            }
            boolean tankCue = reticle && profile.isTankSight();
            boolean tankTurretSight = reticle && !missileView && MCH_WeaponSet.usesGroundTurretAim(aircraft, activeWeapon);
            boolean mbtOptic = tankTurretSight && !thirdPerson && aircraft.camera.getCameraZoom() > 1.001F
                && MCH_VehicleControls.hasMbtOptic(aircraft, activeId, profile);
            boolean helicopterCue = reticle && profile.isHelicopterSight();
            boolean gunCue = reticle && flightHud && profile == WeaponHudProfile.GUN;
            boolean groundIr = weapon != null && weapon.isInfraredGroundSeeker() && activeWeapon instanceof MCH_WeaponATMissile;
            boolean irCue = reticle && profile == WeaponHudProfile.INFRARED
                && (activeWeapon instanceof MCH_WeaponAAMissile || groundIr);
            boolean unguidedCcip = reticle && !missileView && WeaponHudProfile.usesUnguidedCcip(weapon);
            boolean gpsCue = reticle && !missileView && weapon != null && weapon.isGPSMissile && profile == WeaponHudProfile.GPS;
            MCH_WeaponAAMissile seeker = irCue && activeWeapon instanceof MCH_WeaponAAMissile ? (MCH_WeaponAAMissile) activeWeapon : null;
            boolean laserMarker = profile == WeaponHudProfile.HELICOPTER_LASER && hasLaserMarker(activeWeapon, player);
            if (showHints && (!hintsReady || thirdPerson != hintsThirdPerson)) {
                collectHints(aircraft, player, dummy ? null : activeWeapon, profile, thirdPerson, missileView, hornSelected);
                hintsThirdPerson = thirdPerson;
                hintsReady = true;
            }
            if (hideHud) {
                drawHitBullet(aircraft, 0, seat);
                return;
            }
            slotWidth = Math.min(27, Math.max(17, (width - 16) / Math.max(1, slotCount)));
            if (VehicleHudProfile.usesSimpleGunSight(aircraft.getAcInfo().name)) {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                mesh.startDrawingQuads();
                if (reticle) {
                    float cx = (float) viewport.width * 0.5F;
                    float cy = (float) viewport.height * 0.5F;
                    quad(cx - 1, cy - 1, cx + 1, cy + 1, 0xcc101010);
                    quad(cx - 0.65F, cy - 0.65F, cx + 0.65F, cy + 0.65F, GREEN);
                }
                drawWeaponBar(activeId);
                mesh.draw();
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                drawWeaponLabels();
                return;
            }
            boolean aim9x = irCue && weapon.name.toLowerCase(Locale.ROOT).replace("-", "").contains("aim9x");
            float irBracketOffset = aim9x ? irBracketOffset(showHints) : 0.0F;
            Vec3 irBoundary = irCue && !aim9x ? MCH_RenderGPSPosition.projectHudCone(aircraft.worldObj,
                Math.min(weapon.maxLockOnAngle, weapon.getEffectiveMaxDegreeOfMissile(0))) : null;
            float irRadius = 0.0F;
            if (irBoundary != null) {
                float halfWidth = (float) viewport.width * 0.5F;
                float halfHeight = (float) viewport.height * 0.5F;
                double projectedRadius = Math.min(irBoundary.xCoord * halfWidth, irBoundary.yCoord * halfHeight);
                // Leave room around wide-angle sights for the other HUD symbology.
                irRadius = (float) Math.min(projectedRadius, Math.min(halfWidth, halfHeight) * 0.82F);
            }
            Vec3 seekerPoint = seeker == null ? null : seeker.getClientHeatSeekerHudPoint(smoothCamPartialTicks);
            boolean seekerLocked = seekerPoint != null && seeker.isClientHeatSeekerLocked();
            if (irCue && groundIr) {
                MCH_WeaponATMissile groundSeeker = (MCH_WeaponATMissile) activeWeapon;
                Entity target = groundSeeker.getClientGroundSeekerTarget();
                if (target != null) {
                    float tick = smoothCamPartialTicks;
                    seekerPoint = Vec3.createVectorHelper(target.lastTickPosX + (target.posX - target.lastTickPosX) * tick,
                        target.lastTickPosY + (target.posY - target.lastTickPosY) * tick + target.height * 0.5D,
                        target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * tick);
                    seekerLocked = groundSeeker.isClientGroundSeekerLocked();
                }
            }
            MCH_ClientCommonTickHandler cameraHandler = MCH_ClientCommonTickHandler.instance;
            boolean freelookHeading = seat == 0 && !missileView && (aircraft.isFreeLookMode()
                || (cameraHandler != null && cameraHandler.isReturningFromFreelook(aircraft, player)));
            boolean viewHeading = freelookHeading || (sightCompass && !missileView);
            Entity headingView = viewHeading && mc.renderViewEntity instanceof MCH_ViewEntityDummy
                ? mc.renderViewEntity : player;
            float heading = (viewHeading
                ? headingView.prevRotationYaw + MathHelper.wrapAngleTo180_float(headingView.rotationYaw - headingView.prevRotationYaw) * smoothCamPartialTicks
                : aircraft.calcRotYaw(smoothCamPartialTicks)) + 180.0F;
            heading = (heading % 360 + 360) % 360;
            int crewX = MARGIN;
            if (crewCount > 0) {
                int crewBottom = Math.min(crewRowsEnd(statusBottom(aircraft)), CREW_TOP + (crewCount - 1) * ROW + mc.fontRenderer.FONT_HEIGHT);
                // Include the text shadow and a small gap above the panel rim.
                crewX += panelRightEdge(aircraft, player, CREW_TOP, crewBottom + 4);
            }
            long geometry = HudProfiler.begin("mchr.hud.geometry");
            try {
                drawGeometry(aircraft, heading, reticle && !gpsCue && !unguidedCcip, weapon, profile, flightHud,
                    sightCompass, thermalGunner && !hornSelected && !unguidedCcip
                        && !tankCue && !tankTurretSight && !helicopterCue && !irCue,
                    gunner || missileView, thirdPerson, activeId, irCue, irRadius, irBracketOffset, seekerPoint, seekerLocked,
                    laserMarker, player, tankTurretSight ? activeSet : null, mbtOptic, crewX);
            } finally {
                HudProfiler.end(geometry);
            }
            long labels = HudProfiler.begin("mchr.hud.labels");
            try {
                drawLabels(aircraft, heading, thirdPerson, missileView, flightHud, helicopter, sightCompass, showHints, crewX);
                if (unguidedCcip && activeSet != null) {
                    drawUnguidedCcip(aircraft, player, activeId, activeSet.getAmmoNum(), WeaponHudProfile.isUnguidedRocket(weapon));
                } else if (gunCue && activeSet != null) {
                    centered("GUN " + activeSet.getAmmoNum(), centerX, centerY + 44, GREEN);
                } else if (irCue) {
                    String state = seekerLocked ? "LOCKED" : seekerPoint == null ? "SEARCH" : "ACQUIRING";
                    int belowBoundary = centerY + Math.round(irRadius) + 7;
                    int belowSeeker = centerY + Math.round(IR_SEEKER_RADIUS + IR_LOCK_TICK) + 7;
                    centered(state, centerX, Math.max(belowSeeker, Math.min(belowBoundary, height - (showHints ? 86 : 62))), GREEN);
                } else if (radarCue) {
                    MCH_EntityInfo target = MCH_RenderRWR.getRadarHudTarget(aircraft, player);
                    int y = centerY + Math.round(lockCircleRadius(weapon.maxLockOnAngle)) + 7;
                    if (target != null) {
                        boolean tracking = MCH_RenderRWR.isRadarTargetTracking(aircraft, target.entityId);
                        int bearing = Math.floorMod((int)Math.round(Math.toDegrees(
                            Math.atan2(target.posX - aircraft.posX, aircraft.posZ - target.posZ))), 360);
                        long range = Math.round(Math.sqrt(target.getDistanceSqToEntity(aircraft)));
                        String label = (tracking ? "TRACK " : "SELECT ") + MCH_RenderRWR.radarContactName(aircraft, target)
                            + "   BRG " + HEADINGS[bearing] + "   " + range + " m";
                        centered(label, centerX, y, tracking ? GREEN : WARNING);
                    } else if (profile == WeaponHudProfile.RADAR) {
                        centered("SEARCH", centerX, y, GREEN);
                    }
                } else if (gpsCue && activeSet != null) {
                    drawGpsHud(aircraft, activeSet.getAmmoNum(), gunnerCompass && !thermalPalette);
                } else if (tankCue && !mbtOptic && activeSet != null) {
                    centered(MCH_TankSight.ammoLabel(profile, activeSet.getAmmoNum()), centerX, centerY + 33, GREEN);
                } else if (helicopterCue && activeSet != null && !laserMarker && !(gunnerCompass && showHints)) {
                    String name = profile == WeaponHudProfile.HELICOPTER_GUN ? "GUN"
                        : profile == WeaponHudProfile.HELICOPTER_LASER ? "LASER" : "MSL";
                    centered(name + " " + activeSet.getAmmoNum(), centerX, centerY + 25, GREEN);
                }
                if (reticle && !missileView && activeSet != null && weapon.maxHeatCount > 0
                    && ("machinegun1".equalsIgnoreCase(weapon.type) || "machinegun2".equalsIgnoreCase(weapon.type))) {
                    int labelY = centerY + (gunCue ? 44 : helicopterCue ? 25 : 33);
                    drawWeaponHeat(activeSet.getCurrentHeat(), weapon.maxHeatCount, labelY + mc.fontRenderer.FONT_HEIGHT + 3);
                }
                if (!thirdPerson && cameraHandler != null) {
                    String countdown = cameraHandler.gpsHoldCountdown();
                    if (countdown != null) centeredTip(countdown, centerX, centerY - 42, TEXT_HINT);
                }
            } finally {
                HudProfiler.end(labels);
            }
            drawHitBullet(aircraft, 0, seat);
        } finally {
            GL11.glPopAttrib();
            HudProfiler.end(total);
        }
    }

    private void sample(MCH_EntityAircraft ac, EntityPlayer player, boolean helicopter, boolean gunner) {
        lastAircraft = ac;
        lastPlayer = player;
        lastGunner = gunner;
        lastWeaponId = ac.getCurrentWeaponID(player);
        dataTick = player.ticksExisted;
        seat = ac.getSeatIdByEntity(player);
        percent = MathHelper.clamp_int(Math.round(100.0F * ac.getHP() / Math.max(1, ac.getMaxHP())), 0, 100);
        int seats = ac.getAcInfo().getNumSeat();
        crewCount = seats > 1 ? Math.min(Math.max(1, (height - 120) / ROW), seats) : 0;
        if (crew.length < crewCount) crew = new String[crewCount];
        crewFirst = MathHelper.clamp_int(seat - crewCount + 1, 0, Math.max(0, seats - crewCount));
        for (int i = 0; i < crewCount; i++) {
            int seatIndex = crewFirst + i;
            Entity occupant = ac.getEntityBySeatId(seatIndex);
            String name = occupant == null ? "Empty" : occupant.getCommandSenderName();
            crew[i] = seatIndex == 0 ? name : (seatIndex + 1) + "  " + name;
        }

        int availableSlots = ac.getWeaponBarSlots(player, weaponSlots);
        slotCount = 0;
        for (int i = 0; i < availableSlots; i++) {
            int weaponId = weaponSlots[i];
            MCH_WeaponSet set = ac.getWeapon(weaponId);
            if (isHorn(set.getInfo())) continue;
            // Compact the HUD bar while keeping each weapon's original hotbar binding.
            weaponSlots[slotCount] = weaponId;
            slotKeyIndices[slotCount] = i;
            slotAmmo[slotCount] = set.getAllAmmoNum() <= 0 ? "-" : Integer.toString(set.getAmmoNum());
            slotCount++;
        }
        MCH_WeaponSet selected = ac.getCurrentWeapon(player);
        MCH_WeaponInfo selectedInfo = ac.getCurrentWeaponID(player) >= 0 && selected != null ? selected.getInfo() : null;
        boolean hornSelected = isHorn(selectedInfo);
        if (hornSelected) selectedInfo = null;
        if (!ac.isWeaponAvailableInMode(player, selectedInfo)) selectedInfo = null;
        weaponName = null;
        if (selectedInfo != null) {
            MCH_WeaponInfo currentInfo = selected.getCurrentWeapon().getInfo();
            weaponName = currentInfo.displayName + currentInfo.getRangeDisplaySuffix();
        }
        weaponStatus = selectedInfo == null ? null : weaponStatus(ac, player, selected, selectedInfo);
        if (MCH_EntityAircraft.isMissileMode(ac, player)) {
            weaponStatus = "MSL INTERCEPT  " + (weaponStatus == null ? "" : weaponStatus);
        }
        gpsWaypoints = selectedInfo != null && selectedInfo.isGPSMissile ? sampleGpsWaypoints(player) : Collections.emptyList();
        if (gpsProjected.length < gpsWaypoints.size()) gpsProjected = new Vec3[gpsWaypoints.size()];

        flying = MCH_VehicleControls.isFlyingVehicle(ac);
        bidirectional = ac instanceof MCH_EntityTank || ac instanceof MCH_EntityShip;
        stationary = ac instanceof MCH_EntityVehicle && !((MCH_EntityVehicle) ac).getVehicleInfo().isEnableMove;
        hasTurret = false;
        if (!flying && !stationary) {
            for (int i = 0; i < ac.getAcInfo().getWeaponNum(); i++) {
                MCH_AircraftInfo.Weapon mount = ac.getAcInfo().getWeaponById(i);
                if (mount != null && mount.turret) {
                    hasTurret = true;
                    break;
                }
            }
        }
        int speed = (int) Math.round(Math.hypot(ac.posX - ac.prevPosX, ac.posZ - ac.prevPosZ) * 20.0);
        speedReadout = Integer.toString(speed);
        altitudeReadout = Long.toString(Math.round(ac.posY));
        if (helicopter || ac.getVtolMode() != 0) {
            long climb = Math.round((ac.posY - ac.prevPosY) * 20.0D);
            climbReadout = "V/S " + (climb > 0 ? "+" : "") + climb;
        }
        instruments = flying ? speed + " m/s   ALT " + Math.round(ac.posY) + " m" : speed + " m/s";
        throttle = MathHelper.clamp_int((int) Math.round(ac.getCurrentThrottle() * 100.0), 0, 100);
        if (ac instanceof MCH_EntityTank) signedThrottle = signedTankThrottle((MCH_EntityTank) ac, throttle);
        if (ac instanceof MCH_EntityShip) {
            signedThrottle = ((MCH_EntityShip) ac).isReversing() ? -throttle : throttle;
            int bow = Math.floorMod(Math.round(ac.getRotYaw()) + 180, 360);
            instruments = ((MCH_EntityShip) ac).getSpeedKnots() + " kn   HDG " + HEADINGS[bow];
        }
        fuel = MathHelper.clamp_int(Math.round(ac.getFuelP() * 100.0F), 0, 100);
        hasFuel = ac.getMaxFuel() > 0;
        hasGear = ac.getAcInfo().haveLandingGear();
        flightState = "THR " + PERCENTAGES[throttle] + (hasFuel ? "   FUEL " + PERCENTAGES[fuel] : "");

        systemCount = 0;
        if (MCH_CountermeasureProgram.supports(ac)) {
            system("Program", MCH_Config.KeyCountermeasureProgram.prmInt, true, MCH_CountermeasureProgram.label());
        }
        if (ac.haveFlare()) {
            String label = ac instanceof MCH_EntityTank && ac.getCurrentFlareType() == 10 ? "Smoke" : "Flare";
            system(label, MCH_Config.KeyFlare.prmInt, ac.canUseFlare(),
                count(ac.getRemainingFlarePairs(), ac.getFlareCapacity()) + autoSuffix(MCH_CountermeasureProgram.FLARE));
        }
        if (ac.haveChaff()) system("Chaff", MCH_Config.KeyChaff.prmInt, ac.canUseChaff(),
            count(ac.getRemainingChaffPairs(), ac.getChaffCapacity()) + autoSuffix(MCH_CountermeasureProgram.CHAFF));
        if (ac.hasJammerControl() && MCH_VehicleControls.hasEcmBinding(ac)) {
            String label = ac.getAcInfo().hasDIRCM ? (ac.haveECMJammer() ? "ECM/DIRCM" : "DIRCM") : "ECM";
            system(label, MCH_Config.KeyECMJammer.prmInt, ac.canUseECMJammer(), cooldown(ac.ecmJammer.tick));
        }
        if (ac.haveMaintenance()) system("Maintenance", MCH_Config.KeyMaintenance.prmInt, ac.canUseMaintenance(), cooldown(ac.maintenance.tick));
        if (ac.haveAPS()) {
            String rounds = ac.getAPSShotCapacity() > 0 ? count(ac.aps.remainingShots, ac.getAPSShotCapacity()) : null;
            int apsKey = MCH_AircraftClientTickHandler.sharesCountermeasureBinding(ac, MCH_Config.KeyAPS.prmInt)
                ? 0 : MCH_Config.KeyAPS.prmInt;
            system("APS", apsKey, ac.aps.isUsing() ? GREEN : INACTIVE_APS, rounds);
        }
        countermeasureCount = systemCount;
        if (seat < 0 || seat > 1 || ac.isDestroyed()) {
            for (int i = 0; i < countermeasureCount; i++) systemBindings[i] = 0;
        }
        sampleVehicleSystems(ac);
        exitHint = MCH_VehicleControls.dismountHint();
        reloadHint = MCH_Config.KeyGUI.prmInt == 0 ? null
            : key(MCH_Config.KeyGUI) + (slotCount > 0 && !hornSelected ? " Reload" : " Inventory");
        String gpsSelectionHint = MCH_Config.CycleRadarWithMouseWheel.prmBool && selectedInfo != null && selectedInfo.isGPSMissile
            ? "Wheel GPS / " + key(MCH_Config.KeyFireControlLock) + " Pin" : null;
        if (MCH_Config.KeyMarkGunnerGPS.prmInt != 0 && ac.canCreateGpsWaypoint(player)) {
            String markKey = key(MCH_Config.KeyMarkGunnerGPS);
            contextHint = gpsSelectionHint == null ? markKey + " GPS / " + key(MCH_Config.KeyGpsControl)
                + " + " + key(MCH_Config.KeyGpsShift) + " + " + markKey + " Team GPS"
                : gpsSelectionHint + " / " + markKey + " Mark GPS";
        } else {
            contextHint = gpsSelectionHint != null ? gpsSelectionHint : ac.getAcInfo().enableRadar
                ? (MCH_Config.CycleRadarWithMouseWheel.prmBool ? "Wheel Tracks / " : "") + key(MCH_Config.KeyFireControlLock) + " Lock"
                : null;
        }
    }

    private static boolean isHorn(MCH_WeaponInfo weapon) {
        return weapon != null && "horn".equalsIgnoreCase(weapon.name);
    }

    private void sampleVehicleSystems(MCH_EntityAircraft ac) {
        boolean pilot = seat == 0;
        if (ac.isUAV()) system("Remote control", 0, true, null);
        if (ac.hasBrake() && ac.getBrake()) system("Brake", 0, true, "ON");
        if (ac.haveSearchLight() && !VehicleHudProfile.isLightUtilityTruck(ac.getAcInfo().name)) {
            system("Searchlight", seat <= 1 ? MCH_Config.KeyCameraMode.prmInt : 0,
                true, ac.isSearchLightON() ? "ON" : "OFF");
        }
        if (ac.getAcInfo().haveHatch() && ac.getAcInfo().hudProfile != VehicleHudProfile.TRUCK) {
            system("Hatch", pilot && !lastGunner ? hatchKey(ac).prmInt : 0,
                true, partAngle(ac.getHatchRotation()));
        }
        if (ac instanceof MCP_EntityPlane) {
            MCP_EntityPlane plane = (MCP_EntityPlane) ac;
            if (plane.getPlaneInfo().isEnableVtol) {
                int vtol = plane.getVtolMode();
                system("Flight mode", pilot ? MCH_Config.KeyExtra.prmInt : 0, true,
                    vtol == 2 ? "VTOL" : vtol == 1 ? "TRANSITION" : "FORWARD");
            }
        } else if (ac.getTowChainEntity() != null && (ac instanceof MCH_EntityHeli || ac instanceof MCH_EntityVehicle)) {
            system("Detach tow", pilot ? MCH_Config.KeyExtra.prmInt : 0, true, "ATTACHED");
        } else if (ac instanceof MCH_EntityHeli && ((MCH_EntityHeli) ac).getHeliInfo().isEnableFoldBlade) {
            system("Rotor blades", pilot ? MCH_Config.KeyExtra.prmInt : 0, true,
                ((MCH_EntityHeli) ac).isFoldBlades() ? "FOLDED" : "EXTENDED");
        }
    }

    private static String partAngle(float angle) {
        return Math.round(angle) + "\u00b0";
    }

    private static String weaponStatus(MCH_EntityAircraft ac, EntityPlayer player, MCH_WeaponSet set, MCH_WeaponInfo info) {
        if ("dummy".equalsIgnoreCase(info.type)) return null;
        String ammo = set.getAllAmmoNum() > 0 ? set.getAmmoNum() + "/" + set.getRestAllAmmoNum() : "";
        if (set.countReloadWait > 0) return "RELOADING  " + cooldown(set.countReloadWait);
        if (info.antiRadiationMissile) return (MCH_RenderRWR.isArmNarrowBandCurrentWeapon(ac, player) ? "NARROW" : "WIDE") + "  " + ammo;
        if ("tvmissile".equalsIgnoreCase(info.type)) {
            return (info.laserGuidance && set.getCurrentWeapon().getCurrentMode() != 0 ? "LASER" : "TV") + "  " + ammo;
        }
        if (info.enableDataLink && (info.onlyDataLink || set.isDataLinkMode())) return "DATALINK  " + ammo;
        if (info.canAirburst) {
            int range = set.getCurrentWeapon().airburstDist;
            return "AIRBURST " + (range > 0 ? range + " m" : "UNSET") + "  " + ammo;
        }
        String utility = utilityAction(info);
        if (utility != null) return utility + (ammo.isEmpty() ? "" : "  " + ammo);
        if (set.getCurrentWeapon().numMode > 1) return "MODE " + (set.getCurrentWeapon().getCurrentMode() + 1) + "  " + ammo;
        return ammo.isEmpty() ? null : "AMMO  " + ammo;
    }

    private static String count(int remaining, int capacity) {
        return Math.max(0, remaining) + "/" + capacity;
    }

    private static boolean hasLaserMarker(MCH_WeaponBase weapon, EntityPlayer player) {
        MCH_IGuidanceSystem guidance = weapon == null ? null : weapon.getGuidanceSystem();
        return guidance instanceof MCH_LaserGuidanceSystem && ((MCH_LaserGuidanceSystem) guidance).shouldDrawMarker(player);
    }

    private static String cooldown(int ticks) {
        return ticks > 0 ? (ticks + 19) / 20 + "s" : null;
    }

    private static String autoSuffix(int channel) {
        return MCH_CountermeasureProgram.isAutomatic(channel) ? " AUTO" : "";
    }

    private void system(String name, int key, boolean ready, String detail) {
        system(name, key, ready ? GREEN : UNREADY, detail);
    }

    private void system(String name, int key, int color, String detail) {
        systemBindings[systemCount] = key;
        systems[systemCount] = name + (detail == null ? "" : "  " + detail);
        systemColors[systemCount++] = color;
    }
    private int healthColor() {
        return percent > 60 ? GREEN : percent > 25 ? WARNING : UNREADY;
    }

    private void drawGeometry(MCH_EntityAircraft ac, float heading, boolean reticle, MCH_WeaponInfo weapon, WeaponHudProfile profile,
                              boolean flightLadder, boolean sightCompass, boolean thermalGunner,
                              boolean optic, boolean third, int active, boolean irCue, float irRadius, float irBracketOffset, Vec3 seekerPoint,
                              boolean seekerLocked, boolean laserMarker, EntityPlayer player, MCH_WeaponSet tankSight, boolean mbtOptic,
                              int crewX) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        mesh.startDrawingQuads();
        if (flying || bidirectional) {
            int top = gaugesTop();
            if (bidirectional) bidirectionalThrottleGauge(MARGIN, top, signedThrottle);
            else gauge(MARGIN, top, throttle, false);
            if (hasFuel) gauge(MARGIN + 29, top, fuel, true);
            if (flying && hasGear) {
                float gear = gearExtension(ac);
                gauge(MARGIN + (hasFuel ? 58 : 29), top, Math.round(100 * gear), false);
                quad(MARGIN + (hasFuel ? 67 : 38), top + 44, MARGIN + (hasFuel ? 72 : 43), top + 49,
                    gear >= 0.99F ? GREEN : gear <= 0.01F ? 0xff546067 : WARNING);
            }
        } else if (!stationary) {
            quad(MARGIN, instrumentTop(), MARGIN + 126, instrumentTop() + 26, PANEL);
        }
        gauge(healthX(ac), healthY(ac), percent, false, healthColor());
        drawWeaponBar(active);
        if (thermalGunner) {
            float cx = (float) viewport.width * 0.5F;
            float cy = (float) viewport.height * 0.5F;
            thermalCrosshair(cx, cy, 1.5F, 0xff141414);
            thermalCrosshair(cx, cy, 0.5F, 0xfff5f5f5);
        }
        mesh.draw();
        mesh.startDrawing(GL11.GL_LINES);
        if (crewCount > 0 && crewFirst == 0 && CREW_TOP + mc.fontRenderer.FONT_HEIGHT <= crewRowsEnd(statusBottom(ac))) {
            // The font's width includes the trailing pixel between glyphs.
            float seatNumberCenter = crewX + (mc.fontRenderer.getStringWidth("2") - 1) / 2.0F;
            drawSteeringWheel(seatNumberCenter, CREW_TOP + 4.5F);
        }
        if (hasTurret) drawTurretOrientation(ac, healthX(ac) + TURRET_OFFSET_FROM_HEALTH, healthY(ac) + 22);
        int headingY = headingY(sightCompass);
        float scale = headingScale(sightCompass);
        int span = sightCompass ? 60 : 40;
        for (int degrees = -span; degrees <= span; degrees += 5) {
            int tick = MathHelper.floor_float(heading / 5.0F) * 5 + degrees;
            float tickX = centerX + (tick - heading) * scale;
            line(tickX, headingY, tickX, headingY - (tick % 15 == 0 ? 7 : 3), GREEN);
        }
        line(centerX - 3, headingY + 5, centerX, headingY + 1, GREEN);
        line(centerX, headingY + 1, centerX + 3, headingY + 5, GREEN);
        if (flightLadder) {
            float cx = (float) viewport.width * 0.5F;
            float cy = (float) viewport.height * 0.5F;
            flightBox(cx - flightReadoutOffset(), cy - 14);
            flightBox(cx + flightReadoutOffset(), cy - 14);
            pitchLadder(ac, cx, cy, false);
        }
        if (reticle && !thermalGunner) {
            // Half-pixel coordinates keep opposite strokes symmetric in the scaled viewport.
            float cx = (float) viewport.width * 0.5F;
            float cy = (float) viewport.height * 0.5F;
            if (tankSight != null) {
                MCH_TankSight.drawTurretAim(mesh, ac, player, tankSight, cx, cy, smoothCamPartialTicks, mbtOptic, hudColor(GREEN));
            } else if (flightLadder && profile == WeaponHudProfile.GUN) {
                drawGunFunnel(ac, cx, cy);
            } else if (irCue) {
                drawIrSeeker(cx, cy, irRadius, irBracketOffset, cy - headingY, seekerPoint,
                    MCH_RenderGPSPosition.projectHudOffset(ac.worldObj, seekerPoint), seekerLocked);
            } else if (profile.isHelicopterSight()) {
                drawHelicopterSight(profile, cx, cy, laserMarker);
            } else {
                drawReticle(cx, cy, profile, weapon, flightLadder, optic, third);
            }
        }
        mesh.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private void drawReticle(float x, float y, WeaponHudProfile profile, MCH_WeaponInfo weapon,
                             boolean flightLadder, boolean optic, boolean thirdPerson) {
        if (profile.isTankSight()) {
            MCH_TankSight.draw(mesh, profile, x, y, hudColor(GREEN));
            return;
        }
        if (profile == WeaponHudProfile.RADAR) {
            reticleCircle(x, y, lockCircleRadius(weapon.maxLockOnAngle), true);
            line(x - 4, y, x + 4, y, GREEN);
            line(x, y - 4, x, y + 4, GREEN);
            return;
        }
        if (profile == WeaponHudProfile.HARM) {
            float radius = 4.5F;
            reticleCircle(x, y, radius, false);
            line(x - 16, y, x - radius, y, GREEN);
            line(x + radius, y, x + 16, y, GREEN);
            line(x, y - 13, x, y - radius, GREEN);
            return;
        }
        if (profile == WeaponHudProfile.BOMB) {
            line(x - 10, y, x + 10, y, GREEN);
            line(x, y, x, y + 20, GREEN);
            line(x - 4, y + 20, x + 4, y + 20, GREEN);
            return;
        }

        boolean scoped = profile == WeaponHudProfile.OPTIC || profile == WeaponHudProfile.UTILITY
            || profile == WeaponHudProfile.AUTO && optic;
        boolean guided = profile == WeaponHudProfile.GUIDED || profile == WeaponHudProfile.AUTO && weapon != null
            && (weapon.type.endsWith("missile") || weapon.isGPSMissile);
        int gap = thirdPerson && !flightLadder ? 4 : guided || scoped ? 9 : 5;
        line(x - gap - 5, y, x - gap, y, GREEN);
        line(x + gap, y, x + gap + 5, y, GREEN);
        line(x, y + gap, x, y + gap + 5, GREEN);
        if (!flightLadder || scoped) line(x, y - gap - 5, x, y - gap, GREEN);
        line(x - 1, y, x + 1, y, GREEN);
    }

    private void drawHelicopterSight(WeaponHudProfile profile, float x, float y, boolean laserMarker) {
        if (profile == WeaponHudProfile.HELICOPTER_GUN) {
            reticleCircle(x, y, 7.0F, false);
            line(x - 15, y, x - 10, y, GREEN);
            line(x + 10, y, x + 15, y, GREEN);
            line(x, y + 10, x, y + 14, GREEN);
            line(x - 1, y, x + 1, y, GREEN);
            return;
        }
        if (profile == WeaponHudProfile.HELICOPTER_LASER) {
            if (!laserMarker) diamond(x, y, 11.0F, GREEN);
        } else {
            for (int side = -1; side <= 1; side += 2) {
                for (int vertical = -1; vertical <= 1; vertical += 2) {
                    float cornerX = x + side * 16;
                    float cornerY = y + vertical * 11;
                    line(cornerX, cornerY, cornerX - side * 6, cornerY, GREEN);
                    line(cornerX, cornerY, cornerX, cornerY - vertical * 5, GREEN);
                }
            }
        }
        line(x - 3, y, x + 3, y, GREEN);
        line(x, y - 3, x, y + 3, GREEN);
    }

    private void drawGunFunnel(MCH_EntityAircraft aircraft, float x, float y) {
        line(x - 3, y, x + 3, y, GREEN);
        line(x, y - 3, x, y + 3, GREEN);
        float lean = MathHelper.sin(aircraft.calcRotRoll(smoothCamPartialTicks) * (float) (Math.PI / 180.0D)) * 10.0F;
        float length = 30.0F + MathHelper.clamp_float(-aircraft.calcRotPitch(smoothCamPartialTicks) * 0.1F, -4.0F, 4.0F);
        float top = y + 6.0F;
        for (int side = -1; side <= 1; side += 2) {
            float lastX = x + side * 18.0F;
            float lastY = top;
            for (int step = 1; step <= 8; step++) {
                float t = step / 8.0F;
                float remaining = 1.0F - t;
                float nextX = x + side * (7.0F + 11.0F * remaining * remaining) + lean * t * t;
                float nextY = top + length * t;
                line(lastX, lastY, nextX, nextY, GREEN);
                if (step == 2 || step == 4 || step == 6) {
                    line(nextX - 2.0F, nextY, nextX + 2.0F, nextY, GREEN);
                }
                lastX = nextX;
                lastY = nextY;
            }
        }
        float dotX = x + lean * 0.25F;
        float dotY = top + length * 0.5F;
        line(dotX - 0.75F, dotY, dotX + 0.75F, dotY, GREEN);
    }

    private float lockCircleRadius(double angle) {
        double lockCone = Math.max(0.0D, angle);
        // Scale the symbol with the game's cone while leaving room for the compass and weapon readout.
        float maxRadius = Math.max(20.0F, Math.min(57.0F, centerY - 78.0F));
        return 15.0F + (maxRadius - 15.0F) * (float) (lockCone / (lockCone + 30.0D));
    }

    private float irBracketOffset(boolean showHints) {
        int rightWidth = 0;
        for (int i = 0; i < countermeasureCount; i++) {
            int textWidth = mc.fontRenderer.getStringWidth(systems[i]);
            if (!showHints && !MCH_Config.HideKeybind.prmBool && systemBindings[i] != 0) {
                textWidth += mc.fontRenderer.getStringWidth("[" + MCH_KeyName.getDescOrName(systemBindings[i]) + "] ");
            }
            rightWidth = Math.max(rightWidth, textWidth);
        }
        // The fighter's left RWR scales with viewport height. Mirror the larger side inset.
        float sideInset = Math.max(height * 0.36F + 8.0F, MARGIN + rightWidth + 12.0F);
        return width - centerX - sideInset;
    }

    private void drawIrSeeker(float x, float y, float radius, float bracketOffset, float bracketHalfHeight,
                              Vec3 point, Vec3 screenOffset, boolean locked) {
        if (radius > 0.0F) reticleCircle(x, y, radius, true);
        if (bracketOffset >= 22.0F && bracketHalfHeight > 0.0F) {
            float capLength = Math.min(20.0F, bracketOffset / 5.0F);
            float top = y - bracketHalfHeight;
            float bottom = y + bracketHalfHeight;
            for (int side = -1; side <= 1; side += 2) {
                float edge = x + side * bracketOffset;
                line(edge, top, edge, bottom, GREEN);
                line(edge, top, edge - side * capLength, top, GREEN);
                line(edge, bottom, edge - side * capLength, bottom, GREEN);
            }
        }
        if (screenOffset != null) {
            double dx = screenOffset.xCoord * x;
            double dy = screenOffset.yCoord * y;
            float padding = IR_SEEKER_RADIUS + IR_LOCK_TICK + 1.0F;
            double scale = Math.min(1.0D, Math.min((x - padding) / Math.abs(dx), (y - padding) / Math.abs(dy)));
            x += (float) (dx * scale);
            y += (float) (dy * scale);
        }
        reticleCircle(x, y, IR_SEEKER_RADIUS, point != null && !locked);
        if (locked) {
            for (int side = -1; side <= 1; side += 2) {
                float inner = side * IR_SEEKER_RADIUS;
                float outer = side * (IR_SEEKER_RADIUS + IR_LOCK_TICK);
                line(x + inner, y, x + outer, y, GREEN);
                line(x, y + inner, x, y + outer, GREEN);
            }
        }
    }

    private void reticleCircle(float x, float y, float radius, boolean dashed) {
        for (int i = 0; i < RING_STEPS; i++) {
            if (dashed && i % 4 >= 2) continue;
            line(x + RING_X[i] * radius, y + RING_Y[i] * radius,
                x + RING_X[i + 1] * radius, y + RING_Y[i + 1] * radius, GREEN);
        }
    }

    private static List<HudWaypoint> sampleGpsWaypoints(EntityPlayer player) {
        if (Loader.isModLoaded("wgmap")) {
            try {
                List<HudWaypoint> points = WGMapGpsClientBridge.hudWaypoints(player);
                if (!points.isEmpty()) return points;
            } catch (LinkageError incompatible) {
                // An older WGMap can still supply a single GPS position.
            }
        }
        MCH_GPSPosition gps = MCH_GPSPosition.currentClientGPSPosition;
        if (gps == null || !gps.isActive()) return Collections.emptyList();
        return Collections.singletonList(new HudWaypoint(new WGMapGpsTarget(gps.x, gps.y, gps.z, false), "W1", true, false));
    }

    private void drawGpsHud(MCH_EntityAircraft aircraft, int ammo, boolean gunnerCrosshair) {
        float cx = (float) viewport.width * 0.5F;
        float cy = (float) viewport.height * 0.5F;
        int count = 0;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        mesh.startDrawing(GL11.GL_LINES);
        for (int side = -1; side <= 1; side += 2) {
            for (int step = 0; step < 5; step++) {
                float y = cy + side * (14 + step * 8);
                line(cx, y, cx, y + side * 5.0F, GREEN);
            }
            if (gunnerCrosshair) {
                for (int step = 0; step < 2; step++) {
                    float x = cx + side * (8 + step * 8);
                    line(x, cy, x + side * 5.0F, cy, GREEN);
                }
            }
        }
        for (int i = 0; i < gpsWaypoints.size(); i++) {
            HudWaypoint waypoint = gpsWaypoints.get(i);
            if (waypoint.pinned) count++;
            WGMapGpsTarget target = waypoint.target;
            Vec3 offset = MCH_RenderGPSPosition.projectHudOffset(aircraft.worldObj, Vec3.createVectorHelper(target.x, target.y + 0.2D, target.z));
            gpsProjected[i] = null;
            if (offset == null) continue;
            float x = cx + (float) offset.xCoord * cx;
            float y = cy + (float) offset.yCoord * cy;
            float radius = waypoint.focused ? 9.0F : 5.0F;
            if (x < radius || x > width - radius || y < radius || y > height - radius) continue;
            gpsProjected[i] = Vec3.createVectorHelper(x, y, 0.0D);
            int color = waypoint.pinned && !thermalPalette ? GPS_PINNED : GREEN;
            diamond(x, y, radius, color);
            if (waypoint.pinned && thermalPalette) diamond(x, y, radius - 2.0F, color);
            if (waypoint.focused) line(x - 1.0F, y, x + 1.0F, y, color);
        }
        mesh.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        for (int i = 0; i < gpsWaypoints.size(); i++) {
            Vec3 position = gpsProjected[i];
            if (position == null) continue;
            HudWaypoint waypoint = gpsWaypoints.get(i);
            int padding = waypoint.focused ? 12 : 8;
            int labelWidth = mc.fontRenderer.getStringWidth(waypoint.label);
            int x = (int) position.xCoord;
            x += x + padding + labelWidth < width ? padding : -padding - labelWidth;
            text(waypoint.label, x, (int) position.yCoord - 4, waypoint.pinned && !thermalPalette ? GPS_PINNED : GREEN);
        }
        if (!(aircraft instanceof MCP_EntityPlane)) {
            centered("GPS", centerX - 46, centerY - 42, GREEN);
            centered(ammo + " LEFT", centerX + 46, centerY - 42, GREEN);
        }
        centered(count + " SELECTED", centerX, centerY + 55, GREEN);
    }

    private void diamond(float x, float y, float radius, int color) {
        line(x, y - radius, x + radius, y, color);
        line(x + radius, y, x, y + radius, color);
        line(x, y + radius, x - radius, y, color);
        line(x - radius, y, x, y - radius, color);
    }

    private void drawUnguidedCcip(MCH_EntityAircraft aircraft, EntityPlayer player, int weaponId, int ammo, boolean rocket) {
        float cx = (float) viewport.width * 0.5F;
        float cy = (float) viewport.height * 0.5F;
        Vec3 impact = MCH_RenderCCIP.getHudImpactPoint(aircraft, weaponId, player);
        Vec3 offset = MCH_RenderGPSPosition.projectHudOffset(aircraft.worldObj, impact);
        float x = cx + (offset == null ? 0.0F : (float) offset.xCoord * cx);
        float y = cy + (offset == null ? 0.0F : (float) offset.yCoord * cy);
        String ammoLabel = (rocket ? "RKT " : "BOMB ") + ammo;
        float scale = 0.75F;
        float radius = 17.0F * scale;
        float tickEnd = 21.0F * scale;
        float margin = tickEnd + 1.0F;
        if (x >= margin && x <= width - margin && y >= margin && y <= height - margin) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            mesh.startDrawing(GL11.GL_LINES);
            reticleCircle(x, y, radius, false);
            for (int side = -1; side <= 1; side += 2) {
                line(x + side * radius, y, x + side * tickEnd, y, GREEN);
                line(x, y + side * radius, x, y + side * tickEnd, GREEN);
                float innerTickX = x + side * 12.5F * scale;
                line(innerTickX, y - 2.0F * scale, innerTickX, y + 2.0F * scale, GREEN);
            }
            line(x - 0.75F * scale, y, x + 0.75F * scale, y, GREEN);
            mesh.draw();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            centered(ammoLabel, Math.round(x), Math.round(y) + (y <= height - 66.0F ? 24 : -31), GREEN);
        } else {
            centered(ammoLabel, centerX, centerY + 24, GREEN);
        }
    }

    private void thermalCrosshair(float x, float y, float halfWidth, int color) {
        quad(x - 21, y - halfWidth, x - 5, y + halfWidth, color);
        quad(x + 5, y - halfWidth, x + 21, y + halfWidth, color);
        quad(x - halfWidth, y - 13, x + halfWidth, y - 5, color);
        quad(x - halfWidth, y + 5, x + halfWidth, y + 13, color);
        quad(x - halfWidth, y - halfWidth, x + halfWidth, y + halfWidth, color);
    }

    private int headingY(boolean sightCompass) {
        if (sightCompass) return thermalPalette ? 45 : 32;
        return centerY - Math.min(65, height / 4);
    }

    private float headingScale(boolean sightCompass) {
        if (sightCompass) return Math.min(2.35F, (width / 2.0F - 20.0F) / 65.0F);
        return 1.7F;
    }

    private int flightReadoutOffset() {
        return Math.min(84, width / 5);
    }

    private void flightBox(float x, float y) {
        line(x - 13, y - 6, x + 13, y - 6, GREEN);
        line(x + 13, y - 6, x + 13, y + 6, GREEN);
        line(x + 13, y + 6, x - 13, y + 6, GREEN);
        line(x - 13, y + 6, x - 13, y - 6, GREEN);
    }

    private void pitchLadder(MCH_EntityAircraft ac, float cx, float cy, boolean labels) {
        float pitch = -ac.calcRotPitch(smoothCamPartialTicks);
        float roll = -W_Reflection.getPrevCameraRoll() * (float) (Math.PI / 180);
        float cos = MathHelper.cos(roll), sin = MathHelper.sin(roll);
        int base = Math.round(pitch / 10.0F) * 10;
        for (int angle = base - 10; angle <= base + 10; angle += 10) {
            if (Math.abs(angle) > 90) continue;
            float y = (pitch - angle) * 3.5F;
            if (Math.abs(y) > 49.0F) continue;
            for (int side = -1; side <= 1; side += 2) {
                float inner = side * (angle == 0 ? 12 : 10);
                float outer = side * (angle == 0 ? 59 : 38);
                if (labels) {
                    if (angle != 0) {
                        float x = outer + side * 7;
                        String label = (angle < 0 ? "-" : "") + PITCH_LABELS[Math.abs(angle) / 10];
                        centered(label, Math.round(cx + x * cos - y * sin), Math.round(cy + x * sin + y * cos) - 4, GREEN);
                    }
                } else if (angle < 0) {
                    for (int dash = 0; dash < 4; dash++) {
                        float start = inner + side * dash * 8;
                        pitchLine(cx, cy, cos, sin, start, y, start + side * 4, y);
                    }
                    pitchLine(cx, cy, cos, sin, outer, y, outer, y + 4);
                } else {
                    pitchLine(cx, cy, cos, sin, inner, y, outer, y);
                    if (angle > 0) pitchLine(cx, cy, cos, sin, outer, y, outer, y - 4);
                }
            }
        }
    }

    private void pitchLine(float cx, float cy, float cos, float sin, float x1, float y1, float x2, float y2) {
        line(cx + x1 * cos - y1 * sin, cy + x1 * sin + y1 * cos,
            cx + x2 * cos - y2 * sin, cy + x2 * sin + y2 * cos, GREEN);
    }
    private void drawLabels(MCH_EntityAircraft ac, float heading, boolean thirdPerson, boolean missileView,
                            boolean flightHud, boolean helicopter, boolean sightCompass, boolean showHints,
                            int crewX) {
        centered(PERCENTAGES[percent], healthX(ac) + 12, healthY(ac) - 10, healthColor());
        if (hasTurret) centered("TURRET", healthX(ac) + TURRET_OFFSET_FROM_HEALTH, healthY(ac) - 10, GREEN);
        int headingY = headingY(sightCompass);
        centered(HEADINGS[Math.round(heading) % 360], centerX, headingY - 17, GREEN);
        int span = sightCompass ? 60 : 40;
        float scale = headingScale(sightCompass);
        float gap = sightCompass ? Math.max(10.0F, 22.0F / scale) : 10.0F;
        for (int tick = MathHelper.ceiling_float_int((heading - span) / 15.0F) * 15; tick <= heading + span; tick += 15) {
            if (Math.abs(tick - heading) < gap) continue;
            movingCompassLabel(HEADINGS[(tick + 360) % 360], centerX + (tick - heading) * scale, headingY - 17);
        }
        if (flightHud) {
            centered(showHints ? speedReadout + " m/s" : speedReadout, centerX - flightReadoutOffset(), centerY - 18, GREEN);
            centered(showHints ? altitudeReadout + " m" : altitudeReadout, centerX + flightReadoutOffset(), centerY - 18, GREEN);
            pitchLadder(ac, (float) viewport.width * 0.5F, (float) viewport.height * 0.5F, true);
            int vtol = ac.getVtolMode();
            if (helicopter || vtol != 0) {
                centered(climbReadout, centerX + flightReadoutOffset(), centerY + 1, GREEN);
                if (vtol != 0 && ac instanceof MCP_EntityPlane) {
                    String mode = "VTOL";
                    if (vtol == 1) mode = ((MCP_EntityPlane) ac).getNozzleStat() ? "TO VTOL" : "TO FWD";
                    centered(mode, centerX - flightReadoutOffset(), centerY + 1, GREEN);
                } else if (ac.isHoveringMode()) centered("HOVER", centerX - flightReadoutOffset(), centerY + 1, GREEN);
            }
        }
        int statusBottom = statusBottom(ac);
        int statusTop = statusBottom - (systemCount - countermeasureCount) * ROW;
        int crewEnd = crewRowsEnd(statusBottom);
        for (int i = 0; i < crewCount && CREW_TOP + i * ROW + mc.fontRenderer.FONT_HEIGHT <= crewEnd; i++) {
            int iconSpace = crewFirst + i == 0 ? mc.fontRenderer.getStringWidth("1  ") : 0;
            int textWidth = Math.max(0, Math.min(110, width / 4) - iconSpace);
            text(mc.fontRenderer.trimStringToWidth(crew[i], textWidth), crewX + iconSpace, CREW_TOP + i * ROW, GREEN);
        }
        // Leave the minimap and the existing RWR/radar panel their screen space.
        for (int i = 0; i < countermeasureCount; i++) {
            String binding = !showHints && !MCH_Config.HideKeybind.prmBool && systemBindings[i] != 0
                ? "[" + MCH_KeyName.getDescOrName(systemBindings[i]) + "] " : "";
            int x = width - MARGIN;
            int y = centerY + i * ROW;
            right(systems[i], x, y, systemColors[i]);
            if (!binding.isEmpty()) {
                int bindingX = x - mc.fontRenderer.getStringWidth(systems[i]) - mc.fontRenderer.getStringWidth(binding);
                if (!intersectsPlayerList(bindingX, y, mc.fontRenderer.getStringWidth(binding))) {
                    text(binding, bindingX, y, systemColors[i]);
                }
            }
        }
        int statusX = MARGIN;
        if (countermeasureCount < systemCount) {
            statusX += panelRightEdge(ac, mc.thePlayer, Math.max(55, statusTop), statusBottom);
        }
        for (int i = countermeasureCount; i < systemCount; i++) {
            int y = statusTop + (i - countermeasureCount) * ROW;
            if (y < 55) continue;
            String label = systemBindings[i] != 0 && !showHints && !MCH_Config.HideKeybind.prmBool
                ? "[" + MCH_KeyName.getDescOrName(systemBindings[i]) + "] " + systems[i] : systems[i];
            if (label == systems[i]) text(label, statusX, y, systemColors[i]);
            else tip(label, statusX, y, systemColors[i]);
        }
        String zoomReadout = thirdPerson ? null : MCH_VehicleControls.getZoomReadout();
        if (zoomReadout != null) right(zoomReadout, width - MARGIN, centerY - 4 * ROW, GREEN);
        if (flying || bidirectional) {
            String throttleValue = bidirectional ? signedThrottleLabel(signedThrottle) : PERCENTAGES[throttle];
            gaugeLabels(ac instanceof MCH_EntityHeli ? "COLL" : "THR", throttleValue, MARGIN);
            if (hasFuel) gaugeLabels("FUEL", PERCENTAGES[fuel], MARGIN + 29);
            if (flying && hasGear) {
                float gear = gearExtension(ac);
                gaugeLabels("GEAR", gear >= 0.99F ? "DOWN" : gear <= 0.01F ? "UP" : "MOV",
                    MARGIN + (hasFuel ? 58 : 29));
            }
            if (!flightHud) text(instruments, MARGIN, gaugesTop() - 21, GREEN);
        } else if (!stationary) {
            text(instruments, MARGIN + 4, instrumentTop() + 3, GREEN);
            text(flightState, MARGIN + 4, instrumentTop() + 14, GREEN);
        }
        if (missileView) centered("MISSILE VIEW", centerX, 39, WARNING);

        drawWeaponLabels();
        int hintY = centerX + slotCount * slotWidth / 2 > width - 138 ? height - 94 : height - 50;
        if (!showHints && !MCH_Config.HideKeybind.prmBool) {
            rightTip(exitHint, width - MARGIN, hintY, GREEN);
            rightTip(zoomWheelHint(thirdPerson), width - MARGIN, hintY + ROW, GREEN);
            if (contextHint != null) rightTip(contextHint, width - MARGIN, hintY + 2 * ROW, GREEN);
            if (reloadHint != null) rightTip(reloadHint, width - MARGIN, hintY + 3 * ROW, GREEN);
        }
    }

    private void drawWeaponBar(int active) {
        int x = barLeft();
        for (int i = 0; i < slotCount; i++, x += slotWidth) {
            quad(x, height - 27, x + slotWidth - 2, height - 6, weaponSlots[i] == active ? 0xd82b4c28 : PANEL);
            if (weaponSlots[i] == active) quad(x, height - 8, x + slotWidth - 2, height - 6, GREEN);
        }
    }

    private void drawWeaponLabels() {
        int x = barLeft();
        for (int i = 0; i < slotCount; i++, x += slotWidth) {
            int hotbarIndex = slotKeyIndices[i];
            int keyCode = mc.gameSettings.keyBindsHotbar[hotbarIndex].getKeyCode();
            String binding = keyCode == hotbarIndex + 2
                ? slotNumbers[hotbarIndex] : MCH_KeyName.getDescOrName(keyCode);
            text(mc.fontRenderer.trimStringToWidth(binding, slotWidth - 5), x + 3, height - 25, GREEN);
            centered(slotAmmo[i], x + (slotWidth - 2) / 2, height - 16, GREEN);
        }
        if (weaponName != null) centered(weaponName, centerX, height - (weaponStatus == null ? 36 : 47), GREEN);
        if (weaponStatus != null) centered(weaponStatus, centerX, height - 36, GREEN);
    }

    private static MCH_ConfigPrm hatchKey(MCH_EntityAircraft ac) {
        return ac instanceof MCP_EntityPlane && ((MCP_EntityPlane) ac).usesCargoHatchControl()
            ? MCH_Config.KeyC5mCargoHatch : MCH_Config.KeyVehicleHatch;
    }

    private static String binding(int code) {
        if (code == 0) return "Unbound";
        String name = MCH_KeyName.getDescOrName(code);
        if (name.isEmpty()) return "Key " + code;
        return name.trim().replace("Menu/Alt", "Alt").replace("Control", "Ctrl");
    }

    private static String bind(MCH_ConfigPrm key) {
        return binding(key.prmInt);
    }

    private static String pair(MCH_ConfigPrm first, MCH_ConfigPrm second) {
        return bind(first) + " / " + bind(second);
    }

    private void addHotbarHints(int count, boolean seats) {
        VehicleHintLayout.Section panel = seats ? hints.crew : hints.weapon;
        String prefix = seats ? bind(MCH_Config.KeyVehicleModifier) + " + " : "";
        String action = seats ? "Select seat" : "Select slot";
        boolean standard = true;
        String keys = "";
        int first = 1;
        for (int i = 0; i < count; i++) {
            int code = mc.gameSettings.keyBindsHotbar[seats ? i : slotKeyIndices[i]].getKeyCode();
            if (seats && (code == MCH_Config.KeyModifiedPreviousSeat.prmInt || code == MCH_Config.KeyModifiedNextSeat.prmInt)) {
                code = 0;
            }
            if (code != i + 2) standard = false;
            String key = binding(code);
            String next = keys.isEmpty() ? key : keys + ", " + key;
            if (!standard && !keys.isEmpty() && mc.fontRenderer.getStringWidth(next) > 120) {
                panel.add(action + " " + first + "-" + i, prefix + keys);
                first = i + 1;
                next = key;
            }
            keys = next;
        }
        if (first > 1) action += " " + first + "-" + count;
        panel.add(action, prefix + (standard && count > 1 ? "1-" + count : keys));
    }

    private static String key(MCH_ConfigPrm binding) {
        return MCH_KeyName.getDescOrName(binding.prmInt);
    }

    private static String zoomWheelHint(boolean thirdPerson) {
        if (MCH_Config.KeyVehicleZoom.prmInt == 0) return "Bind vehicle zoom";
        return "Hold " + key(MCH_Config.KeyVehicleZoom) + " + Wheel  " + (thirdPerson ? "Camera distance" : "Zoom 1x-12x");
    }

    private void updatePlayerListBounds() {
        playerListBottom = 0;
        NetHandlerPlayClient connection = mc.thePlayer.sendQueue;
        if (!mc.gameSettings.keyBindPlayerList.getIsKeyPressed() || connection == null
            || (mc.isIntegratedServerRunning() && connection.playerInfoList.size() <= 1
                && mc.theWorld.getScoreboard().func_96539_a(0) == null)) return;

        // Match Forge 1.7.10's roster, which sizes its rows from the server capacity.
        int maxPlayers = connection.currentServerMaxPlayers;
        int columns = Math.max(1, (maxPlayers + 19) / 20);
        int rows = (maxPlayers + columns - 1) / columns;
        int listWidth = Math.min(150, 300 / columns) * columns;
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int left = (resolution.getScaledWidth() - listWidth) / 2 - 1;
        playerListLeft = (int) Math.floor(left / viewport.guiUnitsPerUnit);
        playerListRight = (int) Math.ceil((left + listWidth + 1) / viewport.guiUnitsPerUnit);
        playerListTop = (int) Math.floor(9 / viewport.guiUnitsPerUnit);
        playerListBottom = (int) Math.ceil((10 + 9 * rows) / viewport.guiUnitsPerUnit);
        nextDisplacedTipY = playerListBottom + 4;
    }

    private boolean intersectsPlayerList(int x, int y, int textWidth) {
        return playerListBottom > 0 && y < playerListBottom && y + mc.fontRenderer.FONT_HEIGHT + 1 > playerListTop
            && x < playerListRight && x + textWidth + 1 > playerListLeft;
    }

    private void tip(String label, int x, int y, int color) {
        int textWidth = mc.fontRenderer.getStringWidth(hudLabel(label));
        if (intersectsPlayerList(x, y, textWidth)) {
            int left = playerListLeft - 4 - textWidth;
            int right = playerListRight + 4;
            boolean preferLeft = x + textWidth / 2 < centerX;
            if (preferLeft && left >= MARGIN) {
                x = left;
            } else if (!preferLeft && right + textWidth <= width - MARGIN) {
                x = right;
            } else if (nextDisplacedTipY + ROW <= height - 85) {
                x = (width - textWidth) / 2;
                y = nextDisplacedTipY;
                nextDisplacedTipY += ROW;
            } else {
                return;
            }
        }
        text(label, x, y, color);
    }

    private void rightTip(String label, int x, int y, int color) {
        tip(label, x - mc.fontRenderer.getStringWidth(hudLabel(label)), y, color);
    }

    private void centeredTip(String label, int x, int y, int color) {
        tip(label, x - mc.fontRenderer.getStringWidth(hudLabel(label)) / 2, y, color);
    }

    private void collectHints(MCH_EntityAircraft ac, EntityPlayer player, MCH_WeaponBase active,
                              WeaponHudProfile profile, boolean thirdPerson, boolean missileView, boolean horn) {
        boolean pilot = seat == 0;
        boolean operator = seat >= 0 && seat <= 1;
        boolean airburst = ac.getManualAirburstWeapon(player) != null;
        boolean radar = operator && ac.getAcInfo().enableRadar && !ac.isAirToGroundGunnerMode(player);
        String role = lastGunner ? "Gunner" : !pilot ? "Seat " + (seat + 1)
            : flying ? "Pilot" : stationary ? "Operator" : ac instanceof MCH_EntityShip ? "Helm" : "Driver";
        VehicleHintLayout.Section view = hints.vehicle;
        view.start(role + "  /  " + ac.getAcInfo().displayName);
        hints.weapon.start(active != null && weaponName != null ? weaponName : horn ? "Horn" : "Equipment");
        hints.systems.start("Vehicle systems");
        hints.crew.start("Crew & navigation");
        if (ac.isDestroyed()) {
            view.add("Dismount", "Hold " + bind(MCH_Config.KeyVehicleDismount));
            return;
        }

        if (pilot && !stationary && !ac.isRepelling()) {
            if (flying) {
                view.add(ac instanceof MCH_EntityHeli ? "Collective + / -" : "Throttle + / -",
                    pair(MCH_Config.KeyAircraftThrottleUp, MCH_Config.KeyAircraftThrottleDown));
            } else {
                view.add("Forward / reverse", pair(MCH_Config.KeyUp, MCH_Config.KeyDown));
            }
            view.add(flying ? "Turn left / right" : "Steer left / right", pair(MCH_Config.KeyLeft, MCH_Config.KeyRight));
            if (ac.hasBrake()) view.add("Brake", "Hold " + bind(MCH_Config.KeyVehicleBrake));
        }
        if (!missileView && (!thirdPerson || MCH_ServerSettings.enableCamDistChange)) {
            view.add(thirdPerson ? "Camera distance" : "Zoom 1x-12x", "Hold " + bind(MCH_Config.KeyVehicleZoom) + " + Wheel");
        }
        view.add("Change view", binding(mc.gameSettings.keyBindTogglePerspective.getKeyCode()));
        if (flying && lastGunner && !thirdPerson && !missileView && mc.renderViewEntity instanceof MCH_ViewEntityDummy) {
            view.add("Hold aim", "Keep mouse still");
        }
        if (active != null && MCH_VehicleControls.hasMbtOptic(ac, lastWeaponId, profile)
                && mc.gameSettings.thirdPersonView != 2) {
            view.add("Sight / chase view", "Tap " + bind(MCH_Config.KeyVehicleZoom));
        }
        if (pilot && ac.canSwitchFreeLook() && !(airburst && MCH_Config.KeyFreeLook.prmInt == MCH_Config.KeyAlternateAirburst.prmInt)
                && !(lastGunner && MCH_Config.KeyFreeLook.prmInt == MCH_Config.KeyMarkGunnerGPS.prmInt)) {
            view.add("Freelook", bind(MCH_Config.KeyFreeLook));
        }
        if (flying || ac instanceof MCH_EntityTank) {
            boolean gunner = pilot ? flying && ac.getAcInfo().isEnableGunnerMode : ac.canSwitchGunnerModeOtherSeat(player);
            boolean camera = pilot && !(ac instanceof MCH_EntityHeli) && ac.canSwitchCameraPos();
            if (gunner || camera) view.add(gunner && camera ? "Gunner / cameras" : gunner ? "Gunner mode" : "Next camera",
                bind(MCH_Config.KeySwitchMode));
        }
        if (!ac.haveSearchLight() && !thirdPerson && ac.isCameraView(player) && ac.canSwitchCameraMode(seat)
                && !MCH_AircraftClientTickHandler.sharesCountermeasureBinding(ac, MCH_Config.KeyCameraMode.prmInt)) {
            view.add("Vision mode", bind(MCH_Config.KeyCameraMode));
        }
        if (pilot && hasGear && (flying || ac instanceof MCH_EntityTank)) view.add("Landing gear", bind(MCH_Config.KeyGearUpDown));
        if (pilot && ac instanceof MCH_EntityHeli && !lastGunner) {
            view.add("Hover", (MCH_Config.KeySwitchMode.prmInt == MCH_Config.KeySwitchHovering.prmInt
                ? bind(MCH_Config.KeyVehicleModifier) + " + " : "") + bind(MCH_Config.KeySwitchHovering));
        }
        if (flying && ac.canEjectSeat(player)) view.add("Eject", bind(MCH_Config.KeyEjectHeli));
        view.add("Dismount", "Hold " + bind(MCH_Config.KeyVehicleDismount));

        collectWeaponHints(ac, player, active, horn, radar, missileView);
        collectSystemHints(ac, player, pilot, operator, radar);
        collectCrewHints(ac, player, pilot, thirdPerson, airburst);
    }

    private void collectSystemHints(MCH_EntityAircraft ac, EntityPlayer player, boolean pilot, boolean operator, boolean radar) {
        VehicleHintLayout.Section systemsPanel = hints.systems;
        if (operator) {
            boolean program = MCH_CountermeasureProgram.supports(ac);
            for (int i = program ? 1 : 0; i < countermeasureCount; i++) {
                systemsPanel.add(systems[i], binding(systemBindings[i]));
            }
            if (program) systemsPanel.add(systems[0], binding(systemBindings[0]));
        }
        if (radar) {
            systemsPanel.add("Toggle radar", bind(flying ? MCH_Config.KeyAircraftRadarSwitch : MCH_Config.KeyRadarSwitch));
            if (!lastGunner && ac.isRadarEnabledRuntime()) systemsPanel.add("Toggle ACM", bind(MCH_Config.KeyVehicleAcm));
        }
        if (ac.canSwitchSearchLight(player)
                && !MCH_AircraftClientTickHandler.sharesCountermeasureBinding(ac, MCH_Config.KeyCameraMode.prmInt)) {
            systemsPanel.add("Searchlight", bind(MCH_Config.KeyCameraMode));
        }
        if (pilot) {
            if (ac instanceof MCP_EntityPlane) {
                MCP_EntityPlane plane = (MCP_EntityPlane) ac;
                if (plane.getPlaneInfo().isEnableVtol) systemsPanel.add("VTOL", bind(MCH_Config.KeyExtra));
                if (!lastGunner && !ac.getAcInfo().haveHatch() && plane.getPlaneInfo().haveWing()
                        && (plane.usesCargoHatchControl() || plane.getPlaneInfo().isEnableManualWingControl)) {
                    systemsPanel.add(plane.usesCargoHatchControl() ? "Cargo hatch" : "Fold wings", bind(hatchKey(ac)));
                }
            } else if (ac.getTowChainEntity() != null && !(ac instanceof MCH_EntityTank)) {
                systemsPanel.add("Detach tow", bind(MCH_Config.KeyExtra));
            } else if (ac instanceof MCH_EntityHeli && ((MCH_EntityHeli) ac).getHeliInfo().isEnableFoldBlade) {
                systemsPanel.add("Fold blades", bind(MCH_Config.KeyExtra));
            }
            if (ac.getAcInfo().haveHatch() && (!lastGunner || ac instanceof MCH_EntityVehicle || ac instanceof MCH_EntityShip)) {
                systemsPanel.add("Hatch", bind(hatchKey(ac)));
            }
            if ((flying || ac instanceof MCH_EntityTank) && (ac.getAcInfo().getNumRack() > 0 || ac.ridingEntity != null)) {
                systemsPanel.add("Load / unload rack", pair(MCH_Config.KeyPutToRack, MCH_Config.KeyDownFromRack));
            }
        }
    }

    private void collectCrewHints(MCH_EntityAircraft ac, EntityPlayer player, boolean pilot, boolean thirdPerson, boolean airburst) {
        VehicleHintLayout.Section crewPanel = hints.crew;
        int seats = ac.getAcInfo().getNumSeat();
        if (seats > 1) {
            crewPanel.add("Prev / next seat", pair(MCH_Config.KeyVehiclePreviousSeat, MCH_Config.KeyVehicleNextSeat));
            if (MCH_Config.KeyVehicleModifier.prmInt != 0) {
                String modifier = bind(MCH_Config.KeyVehicleModifier) + " + ";
                addHotbarHints(Math.min(8, seats), true);
                crewPanel.add("Prev / next seat", modifier + "(" + pair(MCH_Config.KeyModifiedPreviousSeat, MCH_Config.KeyModifiedNextSeat) + ")");
            }
            if (pilot) crewPanel.add("Dismount mobs", bind(MCH_Config.KeyUnmount));
        }
        crewPanel.add("GPS panel", bind(MCH_Config.KeyOpenGPSPanel));
        if (!thirdPerson && Loader.isModLoaded("wgmap") && (ac.canCreateGpsWaypoint(player) || lastGunner)) {
            String mark = bind(MCH_Config.KeyMarkGunnerGPS);
            String ctrl = bind(MCH_Config.KeyGpsControl) + " + ";
            // The click is consumed by range adjustment before WGMap sees it.
            if (!airburst || MCH_Config.KeyAlternateAirburst.prmInt != MCH_Config.KeyMarkGunnerGPS.prmInt) {
                if (ac.canCreateGpsWaypoint(player)) {
                    crewPanel.add("Mark GPS", "Tap " + mark);
                    crewPanel.add("Team GPS", ctrl + bind(MCH_Config.KeyGpsShift) + " + " + mark);
                }
                crewPanel.add("Delete aimed GPS", ctrl + mark);
            }
            int single = MCH_Config.KeyHoldDeleteAimedGps.prmInt;
            int clear = MCH_Config.KeyHoldClearAllGps.prmInt;
            if (single != 0) crewPanel.add("Delete aimed GPS", "Hold " + binding(single) + " 3s");
            if (clear != 0 && clear != single) crewPanel.add("Clear all GPS", "Hold " + binding(clear) + " 3s");
        }
    }

    static boolean showWeaponLockHint(MCH_WeaponInfo info, MCH_AircraftInfo vehicle, boolean radarOn, boolean dataLinkMode) {
        // Only the legacy semi-active seeker can use a held lock outside radar or data-link tracking.
        if (!info.isSemiActiveLikePassive() || info.isGPSMissile || info.antiRadiationMissile) return false;
        if (info.enableDataLink && (info.onlyDataLink || dataLinkMode)) return false;
        if ("atmissile".equalsIgnoreCase(info.type)) return !vehicle.enableRadar;
        return "aamissile".equalsIgnoreCase(info.type) && !(vehicle.enableRadar && (vehicle.enableBVR || radarOn));
    }

    private void collectWeaponHints(MCH_EntityAircraft ac, EntityPlayer player, MCH_WeaponBase active,
                                    boolean horn, boolean radar, boolean missileView) {
        VehicleHintLayout.Section panel = hints.weapon;
        MCH_WeaponInfo info = active == null ? null : active.getInfo();
        boolean gps = info != null && info.isGPSMissile;
        boolean arm = info != null && info.antiRadiationMissile;
        boolean tracks = radar && ac.isRadarEnabledRuntime();
        boolean wheel = MCH_Config.CycleRadarWithMouseWheel.prmBool;
        if (horn) panel.add("Sound horn", bind(MCH_Config.KeyUseWeapon));
        if (info != null) {
            String action = utilityAction(info);
            if (action == null) action = info.isGun() ? "Fire" : gps || "bomb".equals(info.type) ? "Release" : "Fire / launch";
            panel.add(action, bind(MCH_Config.KeyUseWeapon));
            if (gps && Loader.isModLoaded("wgmap")) {
                panel.add("Browse GPS", wheel ? "Wheel" : bind(MCH_Config.KeyCurrentWeaponLock));
                panel.add("Pin / unpin GPS", bind(MCH_Config.KeyFireControlLock));
            } else if (arm && MCH_RenderRWR.isArmNarrowBandCurrentWeapon(ac, player)) {
                if (seat <= 1 && !ac.isAirToGroundGunnerMode(player)) panel.add("Next emitter", wheel ? "Wheel" : bind(MCH_Config.KeyCycleRadarTarget));
                panel.add("Emitter lock", bind(MCH_Config.KeyFireControlLock.prmInt != 0
                    ? MCH_Config.KeyFireControlLock : MCH_Config.KeyCurrentWeaponLock));
            } else if (!gps && !arm && active.getGuidanceSystem() instanceof MCH_LaserGuidanceSystem) {
                panel.add("Laser designation", bind(MCH_Config.KeyLaserDesignation));
            } else if (active.getGuidanceSystem() != null && showWeaponLockHint(info, ac.getAcInfo(),
                    ac.isRadarEnabledRuntime(), ac.getCurrentWeapon(player).isDataLinkMode())) {
                panel.add("Weapon lock", "Hold " + bind(MCH_Config.KeyCurrentWeaponLock));
            }
            if (info.usesGpsLaserGuidance()) panel.add("Laser designation", bind(MCH_Config.KeyLaserDesignation));
            if (missileView) panel.add("Camera steering", "Mouse");
            if (ac.getManualAirburstWeapon(player) != null) {
                panel.add("Airburst range", bind(MCH_Config.KeyAlternateAirburst) + " (hold 1s to reset)");
            }
            if (!MCH_AircraftClientTickHandler.sharesCountermeasureBinding(ac, MCH_Config.KeySwWeaponMode.prmInt)) {
                if (ac.supportsMissileMode(player, info)) {
                    panel.add("Missile intercept", bind(MCH_Config.KeyVehicleModifier) + " + " + bind(MCH_Config.KeySwWeaponMode));
                }
                if (MCH_AircraftClientTickHandler.canToggleDataLink(info)) panel.add("Toggle data link", bind(MCH_Config.KeySwWeaponMode));
                else if (active.numMode > 1 && info.fixMode <= 0) panel.add("Change mode", bind(MCH_Config.KeySwWeaponMode));
            }
        }
        if (tracks && !arm) {
            panel.add("Next radar track", wheel && !gps && MCH_Config.KeyCycleRadarTarget.prmInt == 0
                ? "Wheel" : (wheel && !gps ? "Wheel / " : "") + bind(MCH_Config.KeyCycleRadarTarget));
            if (!gps) panel.add("Radar lock", bind(MCH_Config.KeyFireControlLock));
        } else if (info != null && info.isGun() && ac.getAcInfo().enableBVR && seat <= 1 && !ac.isAirToGroundGunnerMode(player)) {
            panel.add("Target lock", bind(MCH_Config.KeyFireControlLock));
        }
        panel.add(slotCount > 0 && !horn ? "Reload / inventory" : "Inventory", bind(MCH_Config.KeyGUI));
        if (slotCount > 0) addHotbarHints(slotCount, false);
        for (int id = 0; id < ac.getWeaponNum(); id++) {
            if (id != lastWeaponId && ac.canSelectWeapon(player, id)) {
                panel.add("Prev / next weapon", pair(MCH_Config.KeySwitchWeapon1, MCH_Config.KeySwitchWeapon2));
                break;
            }
        }
    }

    public boolean showControlHints() {
        return mc.currentScreen == null && MCH_Key.isKeyDown(MCH_Config.KeyVehicleHints.prmInt);
    }

    public void drawControlHints() {
        if (!hintsReady || lastPlayer != mc.thePlayer || lastAircraft != MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer)
                || lastAircraft.getAcInfo() == null || dataTick != mc.thePlayer.ticksExisted) return;
        hints.fit(width, height, playerListLeft, playerListRight, playerListBottom,
            mc.fontRenderer.FONT_HEIGHT, mc.fontRenderer::getStringWidth);
        int pad = VehicleHintLayout.GAP;
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (VehicleHintLayout.Section section : hints.sections) {
            if (section.height == 0) continue;
            GL11.glPushMatrix();
            try {
                viewport.applyScale();
                GL11.glTranslated(section.x, section.y, 0);
                GL11.glScaled(hints.scale, hints.scale, 1);
                int w = section.width;
                drawRect(0, 0, w, section.height, 0xed0c171b);
                drawRect(0, 0, w, hints.row + 3, 0xff20383c);
                drawRect(0, 0, 2, hints.row + 3, hudColor(GREEN));
                text(mc.fontRenderer.trimStringToWidth(hudLabel(section.title), w - 2 * pad), pad, 4, TEXT_HINT);
                int y = hints.row + pad + 1;
                for (int i = 0; i < section.actions.size(); i++, y += hints.row) {
                    if ((i & 1) != 0) drawRect(0, y - 2, w, y + hints.row - 2, 0x0effffff);
                    text(section.actions.get(i), pad, y, TEXT_HINT);
                    String keys = section.keys.get(i);
                    right(keys, w - pad, y, keys.contains("Unbound") ? WARNING : 0xff92f9af);
                }
            } finally {
                GL11.glPopMatrix();
            }
        }
    }

    private static String utilityAction(MCH_WeaponInfo weapon) {
        if (weapon.isEwJammer()) return "Activate jammer";
        switch (weapon.type) {
            case "targetingpod": return (weapon.target & 64) != 0 ? "Mark aimed point" : "Spot targets";
            case "dispenser": return "Deploy equipment";
            case "smoke": return "Deploy smoke";
            case "mkrocket": return "Launch marker rocket";
            case "cas": return "Call support at the aimed point";
            default: return null;
        }
    }

    private int statusBottom(MCH_EntityAircraft aircraft) {
        if (stationary) return gaugesTop() - 15;
        return flying || bidirectional ? gaugesTop() - 43 : instrumentTop() - (hasTurret ? 48 : 3);
    }

    private int panelRightEdge(MCH_EntityAircraft ac, EntityPlayer player, int top, int bottom) {
        return Math.max(MCH_RenderRWR.legacyRwrRightEdge(ac, player, viewport, top, bottom),
            MCH_RenderMortarRadar.rightEdge(ac, player, viewport, top, bottom));
    }

    private int crewRowsEnd(int statusBottom) {
        return Math.min(height - 50, statusBottom - (systemCount - countermeasureCount) * ROW);
    }

    private int gaugesTop() {
        return height - (barLeft() < gaugeHealthX() + healthAndTurretWidth() ? 92 : 71);
    }

    private int gaugeHealthX() {
        if (stationary) return MARGIN;
        return MARGIN + 29 * (1 + (hasFuel ? 1 : 0) + (flying && hasGear ? 1 : 0));
    }

    private int healthAndTurretWidth() {
        return hasTurret ? TURRET_OFFSET_FROM_HEALTH + TURRET_AIM_LENGTH + 5 : 29;
    }

    private int healthX(MCH_EntityAircraft ac) {
        return flying || stationary || bidirectional ? gaugeHealthX() : MARGIN + 130;
    }

    private int healthY(MCH_EntityAircraft ac) {
        return flying || stationary || bidirectional ? gaugesTop() : instrumentTop() - 8;
    }

    private void drawSteeringWheel(float x, float y) {
        reticleCircle(x, y, 4.0F, false);
        line(x - 3.5F, y - 1.0F, x, y, GREEN);
        line(x, y, x + 3.5F, y - 1.0F, GREEN);
        line(x, y, x, y + 3.5F, GREEN);
    }

    private void drawTurretOrientation(MCH_EntityAircraft tank, float x, float y) {
        int hullColor = 0xff679467;
        line(x - 9, y + 13, x + 9, y + 13, hullColor);
        line(x - 9, y + 13, x - 9, y - 7, hullColor);
        line(x + 9, y + 13, x + 9, y - 7, hullColor);
        line(x - 9, y - 7, x, y - 14, hullColor);
        line(x + 9, y - 7, x, y - 14, hullColor);
        reticleCircle(x, y, 4.0F, false);

        float yaw = (float) Math.toRadians(MCH_RenderAircraft.getTurretRenderYaw(tank, smoothCamPartialTicks));
        float right = MathHelper.sin(yaw);
        float up = -MathHelper.cos(yaw);
        line(x + right * 4, y + up * 4, x + right * TURRET_AIM_LENGTH, y + up * TURRET_AIM_LENGTH, GREEN);
    }

    private float gearExtension(MCH_EntityAircraft ac) {
        float start = ac.getPrevLandingGearRotation();
        float angle = start + (ac.getLandingGearRotation() - start) * smoothCamPartialTicks;
        return 1.0F - MathHelper.clamp_float(angle / 90.0F, 0.0F, 1.0F);
    }

    private void gauge(int x, int y, int percent, boolean fuelGauge) {
        gauge(x, y, percent, fuelGauge, GREEN);
    }

    private void gauge(int x, int y, int percent, boolean fuelGauge, int color) {
        gaugeFrame(x, y);
        for (int i = 0; i < 8; i++) {
            int bottom = y + 41 - i * 5;
            int activeColor = fuelGauge && i < 3 ? (i == 0 ? UNREADY : WARNING) : color;
            quad(x + 8, bottom - 4, x + 17, bottom,
                percent > i * 100 / 8 ? activeColor : 0xff364044);
        }
        float marker = y + 40 - percent * 0.38F;
        quad(x + 4, marker, x + 16, marker + 1, 0xfff4f4f4);
    }

    private static int signedTankThrottle(MCH_EntityTank tank, int throttle) {
        if (!tank.getAcInfo().enableBack) return throttle;
        if (!tank.isWheeledHandling()) {
            if (tank.throttleBack <= 0.0F) return throttle;
            // Tracked reverse input settles at the per-tick increase divided by the 20% decay.
            double reverseLimit = 0.0125D * tank.getAcInfo().throttleUpDown * tank.getAcInfo().throttleDownFactor;
            return reverseLimit > 0.0D ? -(int) Math.round(100.0D * Math.min(1.0D, tank.throttleBack / reverseLimit)) : 0;
        }
        if (tank.throttleUp != tank.throttleDown) return tank.throttleDown ? -throttle : throttle;
        double yaw = Math.toRadians(tank.getRotYaw());
        double forward = -(tank.posX - tank.prevPosX) * Math.sin(yaw) + (tank.posZ - tank.prevPosZ) * Math.cos(yaw);
        return forward < -0.005D ? -throttle : throttle;
    }

    private static String signedThrottleLabel(int value) {
        String sign = value < 0 ? "-" : value > 0 ? "+" : "";
        return sign + PERCENTAGES[Math.abs(value)];
    }

    private void gaugeFrame(int x, int y) {
        quad(x + 3, y, x + 21, y + 43, 0xb05f6b6e);
        quad(x + 4, y + 1, x + 20, y + 42, PANEL);
    }

    private void bidirectionalThrottleGauge(int x, int y, int throttle) {
        gaugeFrame(x, y);
        int center = y + 21;
        for (int i = 0; i < 4; i++) {
            int row = 2 + i * 4;
            quad(x + 8, center - row - 4, x + 17, center - row, throttle > i * 25 ? GREEN : 0xff364044);
            quad(x + 8, center + row + 1, x + 17, center + row + 5, -throttle > i * 25 ? WARNING : 0xff364044);
        }
        quad(x + 4, center, x + 20, center + 1, 0xfff4f4f4);
    }

    private void gaugeLabels(String title, String value, int x) {
        centered(title, x + 12, gaugesTop() - 10, GREEN);
        centered(value, x + 12, gaugesTop() + 51, GREEN);
    }

    private int instrumentTop() {
        return barLeft() < MARGIN + 130 + healthAndTurretWidth() ? height - 86 : height - 42;
    }

    private int barLeft() {
        return centerX - slotCount * slotWidth / 2;
    }

    private void text(String label, int x, int y, int color) {
        mc.fontRenderer.drawStringWithShadow(hudLabel(label), x, y, hudColor(color));
    }

    private void movingCompassLabel(String label, float x, int y) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, 0.0F, 0.0F);
        centered(label, 0, y, GREEN);
        GL11.glPopMatrix();
    }

    private void drawWeaponHeat(int heat, int maxHeat, int y) {
        int left = centerX - 24;
        float fraction = MathHelper.clamp_float((float) heat / maxHeat, 0.0F, 1.0F);
        int filled = Math.round(48 * fraction);
        drawRect(left - 1, y - 1, left + 49, y + 4, 0xa0181818);
        drawRect(left, y, left + 48, y + 3, 0x803e453e);
        if (filled > 0) {
            int color = fraction >= 0.75F ? 0xffff5048 : fraction >= 0.50F ? 0xffffb440 : hudColor(GREEN);
            drawRect(left, y, left + filled, y + 3, color);
        }
    }

    private void centered(String label, int x, int y, int color) {
        text(label, x - mc.fontRenderer.getStringWidth(hudLabel(label)) / 2, y, color);
    }

    private void right(String label, int x, int y, int color) {
        text(label, x - mc.fontRenderer.getStringWidth(hudLabel(label)), y, color);
    }

    private String hudLabel(String label) {
        return thermalPalette ? EnumChatFormatting.getTextWithoutFormattingCodes(label) : label;
    }

    private int hudColor(int color) {
        if (!thermalPalette || color == INACTIVE_APS) return color;
        int gray = color == GREEN ? 245 : color == WARNING ? 205 : color == UNREADY ? 164
            : (54 * (color >> 16 & 255) + 183 * (color >> 8 & 255) + 19 * (color & 255)) >> 8;
        return color & 0xff000000 | gray * 0x010101;
    }

    private void quad(float l, float t, float r, float b, int color) {
        color = hudColor(color);
        mesh.setColorRGBA_I(color & 0xffffff, color >>> 24);
        mesh.addVertex(l, b, 0);
        mesh.addVertex(r, b, 0);
        mesh.addVertex(r, t, 0);
        mesh.addVertex(l, t, 0);
    }

    private void line(float x1, float y1, float x2, float y2, int color) {
        color = hudColor(color);
        mesh.setColorRGBA_I(color & 0xffffff, color >>> 24);
        mesh.addVertex(x1, y1, 0);
        mesh.addVertex(x2, y2, 0);
    }
}
