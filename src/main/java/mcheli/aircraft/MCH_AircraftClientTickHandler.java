package mcheli.aircraft;

import mcheli.*;
import mcheli.gui.MCH_GuiGPSInput;
import mcheli.integration.wgmap.WGMapGpsTarget;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge;
import mcheli.network.packets.PacketAirburstDistReset;
import mcheli.network.packets.PacketRadarSwitchState;
import mcheli.network.packets.PacketUseWeapon;
import mcheli.render.MCH_RenderLeadCircle;
import mcheli.render.MCH_RenderRWR;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.weapon.MCH_GPSPosition;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponBomb;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponParam;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_EntityPlayer;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_PacketBase;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import cpw.mods.fml.common.Loader;

public abstract class MCH_AircraftClientTickHandler extends MCH_ClientTickHandlerBase {
    public MCH_Key KeyUp;
    public MCH_Key KeyDown;
    public MCH_Key KeyRight;
    public MCH_Key KeyLeft;
    public MCH_Key KeyUseWeapon;
    public MCH_Key KeySwitchWeapon1;
    public MCH_Key KeySwitchWeapon2;
    public MCH_Key KeySwWeaponMode;
    public MCH_Key KeyUnmount;
    public MCH_Key KeyExtra;
    public MCH_Key KeyFlare;
    public MCH_Key KeyCameraMode;
    public MCH_Key KeyFreeLook;
    public MCH_Key KeyGUI;
    public MCH_Key KeyGearUpDown;
    private MCH_Key laserDesignation;
    public MCH_Key KeyPutToRack;
    public MCH_Key KeyDownFromRack;
    public MCH_Key KeyBrake;
    public MCH_Key KeyCurrentWeaponLock;
    /**
     * 箔条按键
     */
    public MCH_Key KeyChaff;
    /**
     * 维修按键
     */
    public MCH_Key KeyMaintenance;
    /**
     * APS按键
     */
    public MCH_Key KeyAPS;
    /**
     * 电子战干扰按键
     */
    public MCH_Key KeyECMJammer;
    public MCH_Key KeyOpenGPSPanel;
    public MCH_Key KeyFireControlLock;
    public MCH_Key KeyRadarSwitch;
    private final int[] weaponSlots = new int[9];
    private MCH_Key acm;
    private MCH_Key cycleRadarTarget;
    private MCH_Key countermeasureProgram;
    protected boolean isRiding = false;
    protected boolean isBeforeRiding = false;

    public MCH_AircraftClientTickHandler(Minecraft minecraft, MCH_Config config) {
        super(minecraft);
        updateKeybind(config);
    }

    public void updateKeybind(MCH_Config config) {
        boolean aircraft = this instanceof mcheli.plane.MCP_ClientPlaneTickHandler
            || this instanceof mcheli.helicopter.MCH_ClientHeliTickHandler;
        this.KeyUp = new MCH_Key((aircraft ? MCH_Config.KeyAircraftThrottleUp : MCH_Config.KeyUp).prmInt);
        this.KeyDown = new MCH_Key((aircraft ? MCH_Config.KeyAircraftThrottleDown : MCH_Config.KeyDown).prmInt);
        this.KeyRight = new MCH_Key(MCH_Config.KeyRight.prmInt);
        this.KeyLeft = new MCH_Key(MCH_Config.KeyLeft.prmInt);
        this.KeyUseWeapon = new MCH_Key(MCH_Config.KeyUseWeapon.prmInt);
        this.KeySwitchWeapon1 = new MCH_Key(MCH_Config.KeySwitchWeapon1.prmInt);
        this.KeySwitchWeapon2 = new MCH_Key(MCH_Config.KeySwitchWeapon2.prmInt);
        this.KeySwWeaponMode = new MCH_Key(MCH_Config.KeySwWeaponMode.prmInt);
        this.KeyUnmount = new MCH_Key(MCH_Config.KeyUnmount.prmInt);
        this.KeyExtra = new MCH_Key(MCH_Config.KeyExtra.prmInt);
        this.KeyFlare = new MCH_Key(MCH_Config.KeyFlare.prmInt);
        this.KeyCameraMode = new MCH_Key(MCH_Config.KeyCameraMode.prmInt);
        this.KeyFreeLook = new MCH_Key(MCH_Config.KeyFreeLook.prmInt);
        this.KeyGUI = new MCH_Key(MCH_Config.KeyGUI.prmInt);
        this.KeyGearUpDown = new MCH_Key(MCH_Config.KeyGearUpDown.prmInt);
        this.laserDesignation = new MCH_Key(MCH_Config.KeyLaserDesignation.prmInt);
        this.KeyPutToRack = new MCH_Key(MCH_Config.KeyPutToRack.prmInt);
        this.KeyDownFromRack = new MCH_Key(MCH_Config.KeyDownFromRack.prmInt);
        this.KeyBrake = new MCH_Key(MCH_Config.KeyVehicleBrake.prmInt);
        this.KeyCurrentWeaponLock = new MCH_Key(MCH_Config.KeyCurrentWeaponLock.prmInt);
        this.KeyChaff = new MCH_Key(MCH_Config.KeyChaff.prmInt);
        this.KeyMaintenance = new MCH_Key(MCH_Config.KeyMaintenance.prmInt);
        this.KeyAPS = new MCH_Key(MCH_Config.KeyAPS.prmInt);
        this.KeyECMJammer = new MCH_Key(MCH_Config.KeyECMJammer.prmInt);
        this.KeyOpenGPSPanel = new MCH_Key(MCH_Config.KeyOpenGPSPanel.prmInt);
        this.KeyFireControlLock = new MCH_Key(MCH_Config.KeyFireControlLock.prmInt);
        this.KeyRadarSwitch = new MCH_Key((aircraft ? MCH_Config.KeyAircraftRadarSwitch : MCH_Config.KeyRadarSwitch).prmInt);
        this.acm = new MCH_Key(MCH_Config.KeyVehicleAcm.prmInt);
        this.cycleRadarTarget = new MCH_Key(MCH_Config.KeyCycleRadarTarget.prmInt);
        this.countermeasureProgram = new MCH_Key(MCH_Config.KeyCountermeasureProgram.prmInt);
    }

    protected void commonPlayerControlInGUI(EntityPlayer player, MCH_EntityAircraft ac, boolean isPilot, MCH_PacketPlayerControlBase pc) {
    }

    public boolean commonPlayerControl(EntityPlayer player, MCH_EntityAircraft ac, boolean isPilot, MCH_PacketPlayerControlBase pc) {
        this.syncTVMissileGuidance(player, ac);
        acm.update();
        cycleRadarTarget.update();
        countermeasureProgram.update();
        laserDesignation.update();
        // Shared zoom input resolves on release, after any wheel events have been handled.
        boolean toggleLaser = MCH_Config.KeyLaserDesignation.prmInt == MCH_Config.KeyVehicleZoom.prmInt
            ? mcheli.MCH_VehicleControls.consumeLaserTap(ac, player) : laserDesignation.isKeyDown();
        boolean send = false;
        if (this.KeyGUI.isKeyDown() && !ac.isDestroyed()) {
            pc.openGui = true;
            send = true;
        }
        if (this.KeyCameraMode.isKeyDown() && !sharesCountermeasureBinding(ac, MCH_Config.KeyCameraMode.prmInt))
            if (ac.haveSearchLight()) {
                if (ac.canSwitchSearchLight((Entity) player)) {
                    pc.switchSearchLight = true;
                    playSoundOK();
                    send = true;
                }
            } else if (ac.canSwitchCameraMode(ac.getSeatIdByEntity(player)) && ac.isCameraView(player)
                    && this.mc.gameSettings.thirdPersonView == 0) {
                int beforeMode = ac.getCameraMode(player);
                ac.switchCameraMode(player);
                int mode = ac.getCameraMode(player);
                if (mode != beforeMode) {
                    pc.switchCameraMode = (byte) (mode + 1);
                    playSoundOK();
                    send = true;
                }
            } else {
                playSoundNG();
            }
        if (isPilot) {
            if (this.KeyUnmount.isKeyDown()) {
                pc.isUnmount = 2;
                send = true;
            }
            if (this.KeyPutToRack.isKeyDown()) {
                ac.checkRideRack();
                if (ac.canRideRack()) {
                    pc.putDownRack = 3;
                    send = true;
                } else if (ac.canPutToRack()) {
                    pc.putDownRack = 1;
                    send = true;
                }
            } else if (this.KeyDownFromRack.isKeyDown()) {
                if (ac.ridingEntity != null) {
                    pc.isUnmount = 3;
                    send = true;
                } else if (ac.canDownFromRack()) {
                    pc.putDownRack = 2;
                    send = true;
                }
            }
            if (this.KeyGearUpDown.isKeyDown() && ac.getAcInfo().haveLandingGear()) {
                if (ac.canFoldLandingGear()) {
                    pc.switchGear = 1;
                    send = true;
                } else if (ac.canUnfoldLandingGear()) {
                    pc.switchGear = 2;
                    send = true;
                }
            }
            if (this.KeyFreeLook.isKeyDown()
                && (this.KeyFreeLook.key != MCH_Config.KeyAlternateAirburst.prmInt || ac.getManualAirburstWeapon(player) == null)
                && (!ac.getIsGunnerMode(player)
                    || MCH_Config.KeyFreeLook.prmInt != MCH_Config.KeyMarkGunnerGPS.prmInt))
                if (ac.canSwitchFreeLook()) {
                    pc.switchFreeLook = (byte) (ac.isFreeLookMode() ? 2 : 1);
                    send = true;
                }
            if (ac.isRepelling()) {
                pc.throttleDown = ac.throttleDown = false;
                pc.throttleUp = ac.throttleUp = false;
                pc.moveRight = ac.moveRight = false;
                pc.moveLeft = ac.moveLeft = false;
            } else if (ac.hasBrake() && this.KeyBrake.isKeyPress()) {
                send |= this.KeyBrake.isKeyDown();
                pc.throttleDown = ac.throttleDown = false;
                pc.throttleUp = ac.throttleUp = false;
                double dx = ac.posX - ac.prevPosX;
                double dz = ac.posZ - ac.prevPosZ;
                double dist = dx * dx + dz * dz;
                if (ac.getCurrentThrottle() <= 0.03D && dist < 0.01D) {
                    pc.moveRight = ac.moveRight = false;
                    pc.moveLeft = ac.moveLeft = false;
                }
                pc.useBrake = true;
            } else {
                send |= this.KeyBrake.isKeyUp();
                MCH_Key[] dKey = {this.KeyUp, this.KeyDown, this.KeyRight, this.KeyLeft};
                for (MCH_Key k : dKey) {
                    if (k.isKeyDown() || k.isKeyUp()) {
                        send = true;
                        break;
                    }
                }
                pc.throttleDown = ac.throttleDown = this.KeyDown.isKeyPress();
                pc.throttleUp = ac.throttleUp = this.KeyUp.isKeyPress();
                pc.moveRight = ac.moveRight = this.KeyRight.isKeyPress();
                pc.moveLeft = ac.moveLeft = this.KeyLeft.isKeyPress();
            }
        }
        int cmSeat = ac.getSeatIdByEntity(player);
        if (cmSeat >= 0 && cmSeat <= 1 && !ac.isDestroyed()) {
            boolean programs = MCH_CountermeasureProgram.supports(ac);
            int requests = programs ? MCH_CountermeasureProgram.poll(ac, countermeasureProgram.isKeyDown(),
                KeyFlare, KeyChaff) : 0;
            boolean flare = programs ? (requests & MCH_CountermeasureProgram.FLARE) != 0
                : KeyFlare.isKeyDown() || KeyFlare.isKeyPress() && ac.canUseFlare();
            boolean chaff = programs ? (requests & MCH_CountermeasureProgram.CHAFF) != 0
                : KeyChaff.isKeyDown() || KeyChaff.isKeyPress() && ac.canUseChaff();
            if (flare && ac.canUseFlare() && ac.useFlare(ac.getCurrentFlareType())) {
                pc.useFlareType = (byte) ac.getCurrentFlareType();
                ac.nextFlareType();
                send = true;
            }
            if (chaff && ac.canUseChaff() && ac.useChaff()) {
                pc.useChaff = true;
                send = true;
            }
        }        if (!ac.isDestroyed() && this.KeyMaintenance.isKeyDown()) {
            if (ac.getSeatIdByEntity(player) <= 1) {
                if (ac.canUseMaintenance() && ac.useMaintenance()) {
                    pc.useMaintenance = true;
                    send = true;
                } else {
                    playSoundNG();
                }
            }
        }
        if (!ac.isDestroyed() && this.KeyAPS.isKeyDown() && !sharesCountermeasureBinding(ac, MCH_Config.KeyAPS.prmInt)) {
            if (ac.getSeatIdByEntity(player) <= 1) {
                if (ac.canUseAPS() && ac.useAPS(player)) {
                    pc.useAPS = true;
                    send = true;
                } else {
                    playSoundNG();
                }
            }
        }
        if (!ac.isDestroyed() && this.KeyECMJammer.isKeyDown() && ac.hasJammerControl()
            && MCH_VehicleControls.hasEcmBinding(ac)) {
            if (ac.getSeatIdByEntity(player) <= 1) {
                if (ac.canUseECMJammer() && ac.useECMJammer(player)) {
                    pc.useECMJammer = true;
                    send = true;
                } else {
                    playSoundNG();
                }
            }
        }
        if (!ac.isDestroyed() && !ac.isPilotReloading()) {
            boolean airToGround = ac.isAirToGroundGunnerMode(player);
            if (!airToGround && ac.getSeatIdByEntity(player) <= 1) {
                if (ac.getAcInfo() != null && ac.getAcInfo().enableRadar && this.KeyRadarSwitch.isKeyDown()) {
                    boolean newRadarEnabled = !ac.isRadarEnabledRuntime();
                    ac.setRadarEnabledRuntime(newRadarEnabled, true);
                    MCH_RenderRWR.handleRadarPowerStateChanged(ac, newRadarEnabled);
                    MCH_MOD.getPacketHandler().sendToServer(new PacketRadarSwitchState(ac.getEntityId(), newRadarEnabled));
                    playSoundOK();
                }
                boolean armCurrentWeapon = MCH_RenderRWR.isArmCurrentWeapon(ac, player);
                boolean armNarrowBandMode = MCH_RenderRWR.isArmNarrowBandCurrentWeapon(ac, player);
                int fireControlToggle;
                if (armNarrowBandMode) {
                    fireControlToggle = MCH_RenderRWR.handleArmSelectKey(this.cycleRadarTarget.isKeyPress(), player, ac);
                } else if (armCurrentWeapon) {
                    fireControlToggle = 0;
                } else if (ac.getAcInfo() != null && ac.getAcInfo().enableRadar && ac.isRadarEnabledRuntime()) {
                    fireControlToggle = MCH_RenderRWR.handleRadarSelectKey(this.cycleRadarTarget.isKeyPress(), player, ac);
                } else {
                    fireControlToggle = MCH_RenderLeadCircle.handleFireControlLockKey(this.KeyFireControlLock.isKeyDown()
                        && !mcheli.MCH_VehicleControls.usesGpsWaypoints(ac.getCurrentWeapon(player)), player, ac);
                }
                if (fireControlToggle == 1 || fireControlToggle == -1) {
                    playSoundOK();
                } else if (fireControlToggle == 2) {
                    playSoundNG();
                }
            }
            if (this.KeyOpenGPSPanel.isKeyDown()) {
                this.mc.displayGuiScreen(new MCH_GuiGPSInput(player));
            }

            boolean lockKeyPress = this.KeyCurrentWeaponLock.isKeyPress();
            boolean armCurrentWeapon = MCH_RenderRWR.isArmCurrentWeapon(ac, player);
            boolean armNarrowBandMode = MCH_RenderRWR.isArmNarrowBandCurrentWeapon(ac, player);
            boolean automaticIrSeeker = isPureHeatSeeker(ac, player);
            MCH_WeaponSet gpsWeapon = ac.getCurrentWeapon(player);
            boolean gpsWaypointMode = mcheli.MCH_VehicleControls.usesGpsWaypoints(gpsWeapon);
            if (gpsWaypointMode) {
                if (!gpsWeapon.getInfo().usesGpsLaserGuidance()) ac.currentWeaponUnlock(player);
                if (this.KeyFireControlLock.isKeyDown()) {
                    if (mcheli.MCH_VehicleControls.toggleGpsWaypoint(player)) playSoundOK();
                    else playSoundNG();
                }
                if (this.KeyCurrentWeaponLock.isKeyDown()) {
                    mcheli.MCH_VehicleControls.selectGpsWaypoint(player, 1);
                } else if (Loader.isModLoaded("wgmap")) {
                    try {
                        WGMapGpsClientBridge.refreshSelection(player);
                    } catch (LinkageError incompatible) {
                        MCH_GPSPosition.clientSet(0, 0, 0, false, player);
                    }
                }
            }
            if (!gpsWaypointMode && armCurrentWeapon) {
                // ARM窄频使用RWR目标层锁定，不走常规武器锁定与雷达STT上报
                ac.currentWeaponUnlock(player);
                MCH_RenderRWR.clearRadarTrackForArmMode(ac);
                if (armNarrowBandMode) {
                    int armTrackToggle = MCH_RenderRWR.handleArmTrackToggleKey(lockKeyPress || this.KeyFireControlLock.isKeyPress(), player, ac);
                    if (armTrackToggle == 1 || armTrackToggle == -1) {
                        playSoundOK();
                    } else if (armTrackToggle == 2) {
                        playSoundNG();
                    }
                }
            } else if (gpsWeapon != null && gpsWeapon.getCurrentWeapon() != null
                && gpsWeapon.getCurrentWeapon().getGuidanceSystem() instanceof mcheli.weapon.MCH_LaserGuidanceSystem) {
                mcheli.weapon.MCH_LaserGuidanceSystem laser =
                    (mcheli.weapon.MCH_LaserGuidanceSystem) gpsWeapon.getCurrentWeapon().getGuidanceSystem();
                if (toggleLaser) {
                    if (laser.targeting) {
                        ac.currentWeaponUnlock(player);
                        laser.clearTrackedVehicle();
                    } else {
                        ac.currentWeaponLock(player);
                    }
                } else if (laser.targeting) {
                    ac.currentWeaponLock(player);
                }
            } else if (!gpsWaypointMode) {
                if (lockKeyPress || automaticIrSeeker) {
                    ac.currentWeaponLock(player);
                    if (lockKeyPress) {
                        send = true;
                    }
                } else {
                    ac.currentWeaponUnlock(player);
                }
            }
            boolean radarEnabled = !airToGround && ac.getAcInfo() != null && ac.getAcInfo().enableRadar && ac.isRadarEnabledRuntime();
            if (radarEnabled) {
                int acmToggle = MCH_RenderRWR.handleRadarAcmToggleKey(this.acm.isKeyPress() && !ac.getIsGunnerMode(player), player, ac);
                if (acmToggle == 1 || acmToggle == -1) {
                    playSoundOK();
                } else if (acmToggle == 2) {
                    playSoundNG();
                }
                if (gpsWeapon != null && gpsWeapon.getInfo() != null
                    && gpsWeapon.getInfo().enableDataLink && gpsWeapon.getInfo().onlyDataLink) {
                    gpsWeapon.setDataLinkMode(true);
                }
                if (!gpsWaypointMode && !armCurrentWeapon && ac.getSeatIdByEntity(player) >= 0 && ac.getSeatIdByEntity(player) <= 1) {
                    int trackToggle = MCH_RenderRWR.handleRadarTrackToggleKey(this.KeyFireControlLock.isKeyDown(), player, ac);
                    if (trackToggle == 1 || trackToggle == -1) {
                        playSoundOK();
                    } else if (trackToggle == 2) {
                        playSoundNG();
                    }
                }
            }

            updateAheadPreSolve(player, ac);

            int direct = mcheli.MCH_VehicleControls.takeWeaponSlot();
            int next = -1;
            if (direct >= 0) {
                int count = ac.getWeaponBarSlots(player, weaponSlots);
                if (direct < count) next = weaponSlots[direct];
            } else if (this.KeySwitchWeapon1.isKeyDown() || this.KeySwitchWeapon2.isKeyDown()) {
                next = ac.getNextWeaponID(player, this.KeySwitchWeapon1.isKeyDown() ? -1 : 1);
            }
            if (next >= 0 && next <= Byte.MAX_VALUE && next != ac.getCurrentWeaponID(player)) {
                pc.switchWeapon = (byte) next;
                ac.currentWeaponUnlock(player);
                boolean intercepting = MCH_EntityAircraft.isMissileMode(ac, player);
                ac.switchWeapon(player, next);
                if (intercepting && !MCH_EntityAircraft.isMissileMode(ac, player)) {
                    ac.toggleMissileMode(player);
                    MCH_RenderRWR.clearRadarTrackForArmMode(ac);
                    MCH_RenderLeadCircle.clearFireControlLock();
                }
                send = true;
            } else if (this.KeySwWeaponMode.isKeyDown() && !sharesCountermeasureBinding(ac, MCH_Config.KeySwWeaponMode.prmInt)) {
                MCH_WeaponSet ws = ac.getCurrentWeapon(player);
                MCH_WeaponInfo info = ws != null ? ws.getInfo() : null;
                if (MCH_VehicleControls.isVehicleModifierHeld() && ac.supportsMissileMode(player, info)) {
                    ac.toggleMissileMode(player);
                    MCH_RenderRWR.clearRadarTrackForArmMode(ac);
                    MCH_RenderLeadCircle.clearFireControlLock();
                    ac.currentWeaponUnlock(player);
                    playSoundOK();
                } else if (canToggleDataLink(info)) {
                    ws.toggleDataLinkMode();
                    playSoundOK();
                } else {
                    ac.switchCurrentWeaponMode(player);
                }
            } else if (this.KeyUseWeapon.isKeyPress()) {
                MCH_WeaponSet weapon = ac.getCurrentWeapon(player);
                MCH_WeaponInfo info = weapon != null ? weapon.getInfo() : null;
                if (!ac.isWeaponAvailableInMode(player, info)) return send || player.ticksExisted % 100 == 0;
                boolean gpsBomb = MCH_WeaponBomb.requiresSelectedGpsTarget(info);
                MCH_GPSPosition previousGps = MCH_GPSPosition.currentClientGPSPosition;
                double previousX = previousGps.x, previousY = previousGps.y, previousZ = previousGps.z;
                boolean previousActive = previousGps.isActive;
                Entity previousOwner = previousGps.owner;
                WGMapGpsTarget waypointTarget = prepareGpsWaypointTarget(player, ac, info, gpsBomb);
                MCH_GPSPosition bombTarget = null;
                if (gpsBomb && waypointTarget != null) {
                    bombTarget = new MCH_GPSPosition(waypointTarget.x, waypointTarget.y, waypointTarget.z);
                    bombTarget.isActive = true;
                }
                if (gpsBomb && !MCH_GPSPosition.isUsableTarget(bombTarget)) {
                    if (this.KeyUseWeapon.isKeyDown()) {
                        W_EntityPlayer.addChatMessage(player, MCH_WeaponBomb.SELECT_GPS_TARGET_MESSAGE);
                    }
                    return send || player.ticksExisted % 100 == 0;
                }
                int gpsRadarTargetId = waypointTarget == null && !airToGround ? prepareGpsRadarTarget(player, ac) : -1;
                boolean used;
                try {
                    if (gpsBomb) {
                        MCH_WeaponParam prm = new MCH_WeaponParam();
                        prm.entity = ac;
                        prm.user = player;
                        prm.setPosition(ac.posX, ac.posY, ac.posZ);
                        prm.gpsTarget = bombTarget;
                        used = ac.useCurrentWeapon(prm);
                    } else {
                        if (waypointTarget != null) {
                            MCH_GPSPosition.clientSet(waypointTarget.x, waypointTarget.y, waypointTarget.z, true, player);
                        }
                        used = ac.useCurrentWeapon(player);
                    }
                } finally {
                    if (waypointTarget != null && !gpsBomb) MCH_GPSPosition.clientSet(previousX, previousY, previousZ,
                            previousActive, previousOwner);
                }
                if (used) {
                    int option2 = ac.getCurrentWeapon(player).getLastUsedOptionParameter2();
                    if (waypointTarget != null) {
                        option2 = waypointTarget.shared
                                ? PacketUseWeapon.WGM_SHARED_GPS : PacketUseWeapon.WGM_LOCAL_GPS;
                    } else if (gpsRadarTargetId > 0) {
                        // Negative values tag this as a GPS ground-track request without
                        // changing the existing weapon packet layout or positive option values.
                        option2 = -gpsRadarTargetId;
                    }
                    if (gpsBomb && waypointTarget != null) {
                        // The existing server validator authorizes one waypoint at a time.
                        MCH_MOD.getPacketHandler().sendToServer(PacketUseWeapon.selectGpsBombTarget(waypointTarget));
                    }
                    MCH_MOD.getPacketHandler().sendToServer(new PacketUseWeapon(
                        ac.getCurrentWeapon(player).getLastUsedOptionParameter1(),
                        option2,
                        waypointTarget == null ? ac.prevPosX : waypointTarget.x,
                        waypointTarget == null ? ac.prevPosY : waypointTarget.y,
                        waypointTarget == null ? ac.prevPosZ : waypointTarget.z
                    ));
                    if (waypointTarget != null) WGMapGpsClientBridge.advancePinnedTarget(waypointTarget);
                }
            }

        }
        return (send || player.ticksExisted % 100 == 0);
    }

    private WGMapGpsTarget prepareGpsWaypointTarget(EntityPlayer player, MCH_EntityAircraft ac,
                                                    MCH_WeaponInfo info, boolean gpsBomb) {
        if (info == null || !info.isGPSMissile || !Loader.isModLoaded("wgmap")) return null;
        try {
            WGMapGpsTarget pinned = WGMapGpsClientBridge.peekPinnedTarget(player);
            return pinned != null || gpsBomb ? pinned : WGMapGpsClientBridge.peek(player, ac.posX, ac.posZ);
        }
        catch (LinkageError incompatible) { return null; }
    }

    private int prepareGpsRadarTarget(EntityPlayer player, MCH_EntityAircraft ac) {
        MCH_WeaponSet ws = ac != null && player != null ? ac.getCurrentWeapon(player) : null;
        MCH_WeaponInfo info = ws != null ? ws.getInfo() : null;
        if (info == null || !info.isGPSMissile) {
            return -1;
        }

        int targetId = MCH_RenderRWR.getRadarTrackingTargetId(ac);
        MCH_EntityInfo target = targetId > 0 ? MCH_EntityInfoClientTracker.getEntityInfo(targetId) : null;
        if (target == null || target.destroyed
            || !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(targetId)
            || target.entityClassName == null
            || (!target.entityClassName.contains("MCH_EntityTank")
                && !target.entityClassName.contains("MCH_EntityVehicle"))) {
            return -1;
        }

        MCH_GPSPosition.clientSet(target.posX, target.posY, target.posZ, true, player);
        return targetId;
    }

    public static boolean canToggleDataLink(MCH_WeaponInfo info) {
        return info != null && info.enableDataLink && !info.onlyDataLink && !info.antiRadiationMissile
            && (info.activeRadar || info.passiveRadar || info.semiActiveRadar
                || (("aamissile".equals(info.type) || "atmissile".equals(info.type)) && info.isHeatSeekerMissile));
    }

    public static boolean sharesCountermeasureBinding(MCH_EntityAircraft ac, int key) {
        return MCH_CountermeasureProgram.supports(ac)
            && (key == MCH_Config.KeyFlare.prmInt || key == MCH_Config.KeyChaff.prmInt);
    }

    private void syncTVMissileGuidance(EntityPlayer player, MCH_EntityAircraft ac) {
        if (player == null || ac == null || this.mc.gameSettings.thirdPersonView != 0 || !ac.isMissileCameraMode(player)) {
            return;
        }
        MCH_EntityTvMissile missile = ac.getTVMissile();
        if (missile == null || !missile.isTVMissile
            || !W_Entity.isEqual(missile.shootingEntity, player)) {
            return;
        }
        MCH_PacketTVMissileGuidance.send(missile.getEntityId(), player.rotationYaw, player.rotationPitch);
    }

    private boolean isPureHeatSeeker(MCH_EntityAircraft ac, EntityPlayer player) {
        MCH_WeaponSet ws = ac != null && player != null ? ac.getCurrentWeapon(player) : null;
        return ws != null && isPureHeatSeeker(ws.getInfo());
    }

    public static boolean isPureHeatSeeker(MCH_WeaponInfo info) {
        return info != null && (info.isInfraredGroundSeeker()
            || ("aamissile".equalsIgnoreCase(info.type) && info.isHeatSeekerMissile
                && !info.activeRadar && !info.passiveRadar && !info.semiActiveRadar && !info.antiRadiationMissile));
    }

    private void updateAheadPreSolve(EntityPlayer player, MCH_EntityAircraft ac) {
        if (ac.getSeatIdByEntity(player) > 1) {
            return;
        }
        MCH_WeaponSet ws = ac.getCurrentWeapon(player);
        if (ws == null || ws.getInfo() == null || ws.getCurrentWeapon() == null) {
            return;
        }
        MCH_WeaponInfo info = ws.getInfo();
        MCH_WeaponBase wb = ws.getCurrentWeapon();
        if (!info.ahead) {
            return;
        }
        if (info.spawnBulletInAir) {
            syncAirburstDistance(ac, wb, 0);
            return;
        }
        int lockTargetId = MCH_RenderLeadCircle.getLeadLockedTargetId(ac);
        if (lockTargetId <= 0) {
            syncAirburstDistance(ac, wb, 0);
            return;
        }
        int interval = Math.max(1, info.aheadSolveIntervalTick);
        if (player.ticksExisted % interval != 0) {
            return;
        }
        MCH_EntityInfo target = MCH_EntityInfoClientTracker.getEntityInfo(lockTargetId);
        if (target == null) {
            syncAirburstDistance(ac, wb, 0);
            return;
        }
        Vec3 shotPos = wb.getShotPos(ac);
        double sx = ac.posX + shotPos.xCoord;
        double sy = ac.posY + shotPos.yCoord;
        double sz = ac.posZ + shotPos.zCoord;
        double tx = target.posX;
        double ty = target.posY + 1.0D;
        double tz = target.posZ;
        double tvx = target.posX - target.lastTickPosX;
        double tvy = target.posY - target.lastTickPosY;
        double tvz = target.posZ - target.lastTickPosZ;
        double speed = wb.acceleration;
        if (info.speedDependsAircraft) {
            speed += Math.sqrt(ac.motionX * ac.motionX + ac.motionY * ac.motionY + ac.motionZ * ac.motionZ);
        }
        if (speed <= 1.0E-6D) {
            syncAirburstDistance(ac, wb, 0);
            return;
        }
        double rx = tx - sx;
        double ry = ty - sy;
        double rz = tz - sz;
        double a = tvx * tvx + tvy * tvy + tvz * tvz - speed * speed;
        double b = 2.0D * (rx * tvx + ry * tvy + rz * tvz);
        double c = rx * rx + ry * ry + rz * rz;
        double t = -1.0D;
        if (Math.abs(a) < 1.0E-6D) {
            if (Math.abs(b) > 1.0E-6D) {
                t = -c / b;
            }
        } else {
            double d = b * b - 4.0D * a * c;
            if (d < 0.0D) {
                syncAirburstDistance(ac, wb, 0);
                return;
            }
            double sqrtD = Math.sqrt(d);
            double t1 = (-b - sqrtD) / (2.0D * a);
            double t2 = (-b + sqrtD) / (2.0D * a);
            if (t1 > 0.0D && t2 > 0.0D) {
                t = Math.min(t1, t2);
            } else if (t1 > 0.0D) {
                t = t1;
            } else if (t2 > 0.0D) {
                t = t2;
            }
        }
        if (t <= 0.0D || t > 600.0D) {
            syncAirburstDistance(ac, wb, 0);
            return;
        }
        double px = tx + tvx * t;
        double py = ty + tvy * t;
        double pz = tz + tvz * t;
        double impactDist = Math.sqrt((px - sx) * (px - sx) + (py - sy) * (py - sy) + (pz - sz) * (pz - sz));
        int triggerDist = (int) Math.floor(impactDist - info.proximityFuseDist);
        if (triggerDist <= 5 || triggerDist >= 3000) {
            triggerDist = 0;
        }
        syncAirburstDistance(ac, wb, triggerDist);
    }

    private void syncAirburstDistance(MCH_EntityAircraft ac, MCH_WeaponBase wb, int dist) {
        if (wb.airburstDist == dist) {
            return;
        }
        wb.setAirburstDist(dist);
        MCH_MOD.getPacketHandler().sendToServer(new PacketAirburstDistReset(ac.getEntityId(), dist));
    }
}
