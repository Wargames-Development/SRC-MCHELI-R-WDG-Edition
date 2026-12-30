package mcheli;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.ReflectionHelper;
import mcheli.aircraft.MCH_PacketSeatPlayerControl;
import mcheli.aircraft.MCH_PacketSeatListRequest;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.ship.MCH_EntityShip;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.hud.VehicleHudProfile;
import mcheli.hud.WeaponHudProfile;
import mcheli.integration.wgmap.WGMapGpsTarget;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge;
import mcheli.plane.MCP_EntityPlane;
import mcheli.weapon.MCH_GPSPosition;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_LaserGuidanceSystem;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.player.EntityPlayer;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.render.MCH_RenderRWR;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.resources.I18n;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.MouseEvent;
import org.lwjgl.input.Keyboard;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Locale;

public final class MCH_VehicleControls {
    private static final double ZOOM_RESPONSE = 12.0D;
    private static final double CHASE_RESPONSE = 10.0D;
    private static MCH_EntityAircraft aircraft;
    private static Entity mount;
    private static final ZoomInput zoomInput = new ZoomInput();
    private static boolean returnToChaseAfterOptic;
    private static float lastOpticalZoom = 1.0F;
    private static float vanillaDistance;
    private static float chaseDistance;
    private static float targetChaseDistance;
    private static long lastCameraFrame;
    private static long zoomReadoutUntil;
    private static String zoomReadout;
    private static int requestedSlot = -1;
    private static final int[] weaponSlots = new int[9];

    private MCH_VehicleControls() {}

    static MCH_EntityAircraft occupied(Minecraft mc) {
        return MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer);
    }

    static void suppressMountedOverlays(Minecraft mc) {
        if (occupied(mc) == null || mc.ingameGUI == null) return;
        FmurVehicleReticle.hide();
        try {
            if (MountMessage.TICKS.getInt(mc.ingameGUI) <= 0) return;
            String vanillaMessage = I18n.format("mount.onboard",
                GameSettings.getKeyDisplayString(mc.gameSettings.keyBindSneak.getKeyCode()));
            if (vanillaMessage.equals(MountMessage.TEXT.get(mc.ingameGUI))) {
                MountMessage.TICKS.setInt(mc.ingameGUI, 0);
            }
        } catch (IllegalAccessException ignored) {
            // Leave other overlay messages under vanilla's control.
        }
    }

    /** FMUR draws its third-person vehicle sight during the helmet overlay. */
    private static final class FmurVehicleReticle {
        private static final java.lang.reflect.Field VISIBLE = findVisibleFlag();

        private static java.lang.reflect.Field findVisibleFlag() {
            try {
                return Class.forName("com.flansmod.client.TickHandlerClient", false,
                    MCH_VehicleControls.class.getClassLoader()).getField("showVehicleCrossHair");
            } catch (ReflectiveOperationException | LinkageError incompatible) {
                return null;
            }
        }

        static void hide() {
            if (VISIBLE == null) return;
            try {
                VISIBLE.setBoolean(null, false);
            } catch (IllegalAccessException ignored) {
                // FMUR is optional.
            }
        }
    }

    private static final class MountMessage {
        private static final java.lang.reflect.Field TEXT = ReflectionHelper.findField(
            GuiIngame.class, "recordPlaying", "field_73838_g");
        private static final java.lang.reflect.Field TICKS = ReflectionHelper.findField(
            GuiIngame.class, "recordPlayingUpFor", "field_73845_h");
    }

    static void suppressVanilla(Minecraft mc) {
        MCH_EntityAircraft current = occupied(mc);
        if (mc.currentScreen != null || current == null) return;
        GameSettings keys = mc.gameSettings;
        boolean selectSeat = isVehicleModifierHeld();
        for (int slot = 0; slot < keys.keyBindsHotbar.length; slot++) {
            if (!keys.keyBindsHotbar[slot].isPressed()) continue;
            clearPresses(keys.keyBindsHotbar[slot]);
            if (selectSeat) {
                int key = keys.keyBindsHotbar[slot].getKeyCode();
                if (slot < 8 && key != MCH_Config.KeyModifiedPreviousSeat.prmInt && key != MCH_Config.KeyModifiedNextSeat.prmInt) requestSeat(current, mc.thePlayer, slot);
            } else {
                requestedSlot = slot;
            }
        }
        clearPresses(keys.keyBindInventory);
        clearPresses(keys.keyBindDrop);
        clearPresses(keys.keyBindPickBlock);
        clearPresses(keys.keyBindAttack);
        clearPresses(keys.keyBindUseItem);
        KeyBinding.setKeyBindState(keys.keyBindAttack.getKeyCode(), false);
        KeyBinding.setKeyBindState(keys.keyBindUseItem.getKeyCode(), false);
    }

    static void handleSeatCycleKey(Minecraft mc, int key) {
        if (mc.currentScreen != null || key == 0) return;
        boolean modified = isVehicleModifierHeld();
        int previous = modified ? MCH_Config.KeyModifiedPreviousSeat.prmInt : MCH_Config.KeyVehiclePreviousSeat.prmInt;
        int next = modified ? MCH_Config.KeyModifiedNextSeat.prmInt : MCH_Config.KeyVehicleNextSeat.prmInt;
        if (key != previous && key != next) return;
        MCH_EntityAircraft current = occupied(mc);
        if (current == null || current.getSeatIdByEntity(mc.thePlayer) < 0 || current.getAcInfo() == null
            || current.getAcInfo().getNumSeat() < 2) return;
        // A populated hotbar slot owns the unmodified number. Alt can always cycle seats.
        if (!modified) {
            int count = current.getWeaponBarSlots(mc.thePlayer, weaponSlots);
            for (int i = 0; i < count; i++) {
                if (mc.gameSettings.keyBindsHotbar[i].getKeyCode() == key) return;
            }
        }
        MCH_PacketSeatPlayerControl packet = new MCH_PacketSeatPlayerControl();
        packet.switchSeat = (byte) (key == previous ? 2 : 1);
        W_Network.sendToServer(packet);
    }

    private static void requestSeat(MCH_EntityAircraft current, EntityPlayer player, int slot) {
        int currentSeat = current.getSeatIdByEntity(player);
        if (currentSeat < 0 || slot == currentSeat || current.getAcInfo() == null || slot >= current.getAcInfo().getNumSeat()) return;
        // Vanilla treats an attach to a missing client entity as a dismount.
        if (slot > 0 && current instanceof MCH_EntityShip && ((MCH_EntityShip) current).hasCrewDeck()) {
            MCH_EntitySeat seat = current.getSeat(slot - 1);
            if (seat == null || seat.isDead || seat.getParent() != current
                    || player.worldObj.getEntityByID(seat.getEntityId()) != seat) {
                MCH_PacketSeatListRequest.requestSeatList(current);
                player.addChatMessage(new net.minecraft.util.ChatComponentText("Station not in view yet. Refreshing seats, try again."));
                return;
            }
        }
        MCH_PacketSeatPlayerControl packet = new MCH_PacketSeatPlayerControl();
        packet.requestedSeat = slot;
        W_Network.sendToServer(packet);
    }

    private static void clearPresses(KeyBinding key) {
        while (key.isPressed()) {
            // Polling MCHR's controls still reads the physical keys.
        }
    }

    public static String dismountHint() {
        int key = MCH_Config.KeyVehicleDismount.prmInt;
        if (key == 0) return "Bind dismount in MCHR controls";
        return "Hold " + bindingName(key) + " to dismount";
    }

    public static boolean isVehicleModifierHeld() {
        return MCH_Key.isKeyDown(MCH_Config.KeyVehicleModifier.prmInt);
    }

    public static String vehicleModifierName() {
        return bindingName(MCH_Config.KeyVehicleModifier.prmInt);
    }

    private static String bindingName(int key) {
        return key == Keyboard.KEY_SPACE ? "Space" : key == Keyboard.KEY_LMENU ? "Left Alt"
            : key == Keyboard.KEY_RMENU ? "Right Alt" : MCH_KeyName.getDescOrName(key);
    }

    public static boolean hasEcmBinding(MCH_EntityAircraft aircraft) {
        int key = MCH_Config.KeyECMJammer.prmInt;
        return key != 0 && (isFlyingVehicle(aircraft) || key != MCH_Config.KeyUp.prmInt);
    }

    public static boolean isFlyingVehicle(MCH_EntityAircraft aircraft) {
        return aircraft instanceof MCP_EntityPlane || aircraft instanceof MCH_EntityHeli;
    }

    public static int takeWeaponSlot() {
        int slot = requestedSlot;
        requestedSlot = -1;
        return slot;
    }

    static void clear() {
        changeMount(null, null);
        MCH_CountermeasureProgram.reset();
    }

    static void updateMount(Minecraft mc) {
        MCH_EntityAircraft current = occupied(mc);
        Entity currentMount = mc.thePlayer == null ? null : mc.thePlayer.ridingEntity;
        changeMount(current, currentMount);
    }

    private static void changeMount(MCH_EntityAircraft current, Entity currentMount) {
        if (current == aircraft && (current == null || currentMount == mount)) return;
        restoreChaseAfterOptic(Minecraft.getMinecraft());
        if (aircraft != null) {
            aircraft.camera.setCameraZoom(1.0F);
            if (lastOpticalZoom != 1.0F) W_Reflection.restoreCameraZoom();
            lastOpticalZoom = 1.0F;
        }
        if (aircraft == null && current != null) vanillaDistance = W_Reflection.getThirdPersonDistance();
        if (current == null) {
            Minecraft.getMinecraft().gameSettings.thirdPersonView = 0;
            W_Reflection.setThirdPersonDistance(vanillaDistance);
        } else {
            chaseDistance = targetChaseDistance = MCH_3rdCamera.defaultDistance(current);
            W_Reflection.setThirdPersonDistance(chaseDistance);
        }
        lastCameraFrame = 0L;
        zoomReadoutUntil = 0L;
        zoomReadout = null;
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player != null) {
            MCH_CountermeasureProgram.onMountChange(Loader.instance().getConfigDir().toPath(), player.getUniqueID());
        } else {
            MCH_CountermeasureProgram.reset();
        }
        aircraft = current;
        mount = currentMount;
        zoomInput.reset();
        requestedSlot = -1;
    }

    private static boolean scrollHandheld(Minecraft mc, int wheel) {
        if (wheel == 0 || mc.thePlayer == null || mc.currentScreen != null || !mc.inGameHasFocus) return false;
        int steps = wheel / 120;
        if (steps == 0) steps = Integer.signum(wheel);
        if (mc.gameSettings.thirdPersonView == 0 && mcheli.tool.rangefinder.MCH_ItemRangeFinder.isUsingScope(mc.thePlayer)) {
            mcheli.tool.MCH_ClientToolTickHandler.scrollZoom(steps);
            return true;
        }
        if (!MCH_Key.isKeyDown(mc.thePlayer.ridingEntity instanceof mcheli.gltd.MCH_EntityGLTD
                ? MCH_Config.KeyVehicleZoom.prmInt : MCH_Config.KeyZoom.prmInt)) return false;
        if (mc.thePlayer.ridingEntity instanceof mcheli.gltd.MCH_EntityGLTD) {
            mcheli.gltd.MCH_EntityGLTD gltd = (mcheli.gltd.MCH_EntityGLTD) mc.thePlayer.ridingEntity;
            gltd.zoomCamera(0.1F * steps * gltd.camera.getCameraZoom());
            return true;
        }
        net.minecraft.item.ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack == null || mc.thePlayer.ridingEntity != null) return false;
        if (stack.getItem() instanceof mcheli.lweapon.MCH_ItemLightWeaponBase) {
            mcheli.lweapon.MCH_ClientLightWeaponTickHandler.scrollZoom(
                (mcheli.lweapon.MCH_ItemLightWeaponBase) stack.getItem(), steps);
        } else return false;
        return true;
    }

    static boolean handleMouse(Minecraft mc, MouseEvent event) {
        MCH_EntityAircraft current = occupied(mc);
        if (current == null || mc.currentScreen != null || !mc.inGameHasFocus) {
            zoomInput.cancel();
            return scrollHandheld(mc, event.dwheel);
        }
        updateMount(mc);
        int button = event.button - 100;
        int binding = MCH_Config.KeyVehicleZoom.prmInt;
        boolean zoomButton = event.button >= 0 && button == binding;
        if (zoomButton) handleZoomButton(mc, event.buttonstate);
        if (event.dwheel == 0) {
            return zoomButton || (event.button >= 0 && (button == mc.gameSettings.keyBindAttack.getKeyCode()
                || button == mc.gameSettings.keyBindUseItem.getKeyCode()));
        }
        int steps = event.dwheel / 120;
        if (steps == 0) steps = Integer.signum(event.dwheel);
        // A mount or seat change can reset the gesture while the zoom button is still down.
        if (zoomInput.consumeWheel(MCH_Key.isKeyDown(binding))) {
            if (mc.gameSettings.thirdPersonView == 0) {
                String name = current.getAcInfo() == null ? null : current.getAcInfo().name;
                zoomReadout = String.format(Locale.ROOT, "ZOOM %.1fx", zoomInput.adjust(steps, name));
                zoomReadoutUntil = System.nanoTime() + 1_500_000_000L;
            } else if (MCH_ServerSettings.enableCamDistChange) {
                targetChaseDistance = MathHelper.clamp_float(targetChaseDistance - steps * 1.5F, 3.0F, 80.0F);
            }
        } else if (MCH_Config.CycleRadarWithMouseWheel.prmBool && !current.isDestroyed()
                && !current.isPilotReloading() && usesGpsWaypoints(current.getCurrentWeapon(mc.thePlayer))) {
            selectGpsWaypoint(mc.thePlayer, -steps);
        } else if (MCH_Config.CycleRadarWithMouseWheel.prmBool && !current.isDestroyed()
                && !current.isPilotReloading() && !current.isAirToGroundGunnerMode(mc.thePlayer)
                && current.getSeatIdByEntity(mc.thePlayer) >= 0 && current.getSeatIdByEntity(mc.thePlayer) <= 1
                && MCH_RenderRWR.isArmNarrowBandCurrentWeapon(current, mc.thePlayer)) {
            if (MCH_RenderRWR.cycleArmEmitter(mc.thePlayer, current, -steps) == 1) MCH_ClientTickHandlerBase.playSoundOK();
        } else if (MCH_Config.CycleRadarWithMouseWheel.prmBool && current.getAcInfo() != null
                && !current.isDestroyed() && !current.isPilotReloading() && current.getAcInfo().enableRadar
                && current.isRadarEnabledRuntime() && !current.isAirToGroundGunnerMode(mc.thePlayer)
                && !MCH_RenderRWR.isArmCurrentWeapon(current, mc.thePlayer)) {
            int seat = current.getSeatIdByEntity(mc.thePlayer);
            if (seat >= 0 && seat <= 1) {
                if (MCH_RenderRWR.cycleRadarSelection(mc.thePlayer, current, -steps, true) == 1) {
                    MCH_ClientTickHandlerBase.playSoundOK();
                }
            }
        }
        return true;
    }

    static void handleZoomButton(Minecraft mc, boolean held) {
        if (aircraft == null || mc.currentScreen != null || !mc.inGameHasFocus) {
            zoomInput.cancel();
            return;
        }
        if (!zoomInput.update(held)) return;
        MCH_WeaponSet weapon = aircraft.getCurrentWeapon(mc.thePlayer);
        if (MCH_Config.KeyLaserDesignation.prmInt == MCH_Config.KeyVehicleZoom.prmInt
                && weapon != null && weapon.getCurrentWeapon() != null
                && weapon.getCurrentWeapon().getGuidanceSystem() instanceof MCH_LaserGuidanceSystem) {
            zoomInput.laserTap = weapon;
            return;
        }
        if (mc.gameSettings.thirdPersonView == 0) {
            restoreChaseAfterOptic(mc);
        } else if (mc.gameSettings.thirdPersonView == 1 && hasSelectedMbtOptic(aircraft, mc.thePlayer)) {
            mc.gameSettings.thirdPersonView = 0;
            returnToChaseAfterOptic = true;
        }
    }

    public static boolean consumeLaserTap(MCH_EntityAircraft current, EntityPlayer player) {
        MCH_WeaponSet tapped = zoomInput.laserTap;
        zoomInput.laserTap = null;
        return tapped != null && current == aircraft && tapped == current.getCurrentWeapon(player);
    }

    public static boolean usesGpsWaypoints(MCH_WeaponSet weapon) {
        MCH_WeaponInfo info = weapon == null ? null : weapon.getInfo();
        return info != null && info.isGPSMissile;
    }

    public static void selectGpsWaypoint(EntityPlayer player, int steps) {
        if (Loader.isModLoaded("wgmap")) {
            try {
                WGMapGpsTarget target = WGMapGpsClientBridge.cycle(player, steps);
                if (target != null) MCH_ClientTickHandlerBase.playSound("mark");
                else MCH_ClientTickHandlerBase.playSoundNG();
                return;
            } catch (LinkageError incompatible) {
                // Clear any stale selection when the installed waypoint API is incompatible.
            }
        }
        MCH_GPSPosition.clientSet(0, 0, 0, false, player);
        MCH_ClientTickHandlerBase.playSoundNG();
    }

    public static boolean toggleGpsWaypoint(EntityPlayer player) {
        if (Loader.isModLoaded("wgmap")) {
            try {
                return WGMapGpsClientBridge.togglePinnedTarget(player) != 0;
            } catch (LinkageError incompatible) {
                return false;
            }
        }
        return false;
    }

    static void updateOptics(Minecraft mc) {
        updateMount(mc);
        if (aircraft == null) return;
        AngelicaZoom.suppress();
        long now = System.nanoTime();
        double seconds = lastCameraFrame == 0L ? 0.0D : Math.min((now - lastCameraFrame) * 1.0e-9D, 0.05D);
        lastCameraFrame = now;
        boolean thirdPerson = mc.gameSettings.thirdPersonView != 0;
        if (thirdPerson && returnToChaseAfterOptic) {
            // F5 can also leave the optic. The player has already chosen a different view.
            returnToChaseAfterOptic = false;
        }
        boolean focused = mc.currentScreen == null && mc.inGameHasFocus;
        if (!focused) zoomInput.cancel();
        if (thirdPerson && MCH_ServerSettings.enableCamDistChange && chaseDistance != targetChaseDistance) {
            chaseDistance = approach(chaseDistance, targetChaseDistance, seconds, CHASE_RESPONSE);
            W_Reflection.setThirdPersonDistance(chaseDistance);
        }
        float targetZoom = focused && !thirdPerson && !aircraft.isMissileCameraMode(mc.thePlayer)
            ? zoomInput.selected : 1.0F;
        float zoom = thirdPerson ? 1.0F : approach(lastOpticalZoom, targetZoom, seconds, ZOOM_RESPONSE);
        if (aircraft.camera.getCameraZoom() != zoom) aircraft.camera.setCameraZoom(zoom);
        if (zoom != 1.0F || lastOpticalZoom != zoom) W_Reflection.setCameraZoom(zoom);
        lastOpticalZoom = zoom;
    }

    private static float approach(float current, float target, double seconds, double response) {
        if (Math.abs(target - current) < 0.001F) return target;
        return (float) (target + (current - target) * Math.exp(-seconds * response));
    }

    private static void restoreChaseAfterOptic(Minecraft mc) {
        if (!returnToChaseAfterOptic) return;
        returnToChaseAfterOptic = false;
        if (mc != null && mc.gameSettings.thirdPersonView == 0) mc.gameSettings.thirdPersonView = 1;
    }

    private static boolean hasSelectedMbtOptic(MCH_EntityAircraft aircraft, EntityPlayer player) {
        int weaponId = aircraft.getCurrentWeaponID(player);
        if (aircraft.isDestroyed() || aircraft.getAcInfo() == null || weaponId < 0) return false;
        MCH_WeaponSet set = aircraft.getCurrentWeapon(player);
        if (set == null || set.getCurrentWeapon() == null || !set.getCurrentWeapon().onTurret) return false;
        VehicleHudProfile vehicle = aircraft.getAcInfo().hudProfile;
        return hasMbtOptic(aircraft, weaponId, WeaponHudProfile.reticleFor(set.getInfo(), false, vehicle, true));
    }

    public static boolean hasMbtOptic(MCH_EntityAircraft aircraft, int weaponId, WeaponHudProfile profile) {
        MCH_AircraftInfo info = aircraft.getAcInfo();
        if (profile != WeaponHudProfile.TANK_CANNON || info == null
            || (info.hudProfile != VehicleHudProfile.ABRAMS && !"MBT".equalsIgnoreCase(info.nameOnAdvancedAARadar))) return false;
        MCH_AircraftInfo.Weapon mount = info.getWeaponById(weaponId);
        return mount != null && mount.turret && (mount.seatID == 0 || mount.canUsePilot);
    }

    public static String getZoomReadout() {
        return System.nanoTime() < zoomReadoutUntil ? zoomReadout : null;
    }

    static final class ZoomInput {
        private MCH_WeaponSet laserTap;
        private boolean pressed;
        private boolean scrolled;
        private float selected = 1.0F;

        float adjust(int steps, String vehicleName) {
            float maximum = VehicleHudProfile.usesSimpleGunSight(vehicleName) ? 2.0F : 12.0F;
            selected = MathHelper.clamp_float(selected + steps * 0.5F, 1.0F, maximum);
            return selected;
        }

        void reset() {
            cancel();
            selected = 1.0F;
        }

        boolean update(boolean held) {
            boolean tap = !held && pressed && !scrolled;
            pressed = held;
            if (!held) scrolled = false;
            return tap;
        }

        boolean consumeWheel(boolean held) {
            pressed = held;
            scrolled = held;
            return held;
        }

        void cancel() {
            laserTap = null;
            pressed = false;
            scrolled = false;
        }
    }

    private static final class AngelicaZoom {
        static final MethodHandle ACTIVE;
        static final MethodHandle RESET;
        static final MethodHandle CURRENT;
        static final MethodHandle SET_CURRENT;
        static {
            MethodHandle active = null, reset = null, current = null, setCurrent = null;
            try {
                Class<?> zoom = Class.forName("com.gtnewhorizons.angelica.zoom.Zoom", false,
                    AngelicaZoom.class.getClassLoader());
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                reset = lookup.findStatic(zoom, "resetZoom", MethodType.methodType(void.class));
                active = lookup.findStatic(zoom, "isZoomedIn", MethodType.methodType(boolean.class));
                current = lookup.findStatic(zoom, "getCurrentZoom", MethodType.methodType(float.class));
                java.lang.reflect.Field field = zoom.getDeclaredField("currentZoom");
                field.setAccessible(true);
                setCurrent = lookup.unreflectSetter(field);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                // Other Angelica versions may only expose the zoom toggle and reset.
            }
            ACTIVE = active;
            RESET = reset;
            CURRENT = current;
            SET_CURRENT = setCurrent;
        }

        static void suppress() {
            if (ACTIVE == null || RESET == null) return;
            try {
                if ((boolean) ACTIVE.invokeExact()) RESET.invokeExact();
                if (CURRENT != null && SET_CURRENT != null && (float) CURRENT.invokeExact() != 1.0F) {
                    SET_CURRENT.invokeExact(1.0F);
                }
            } catch (Throwable incompatible) {
                // Angelica is optional.
            }
        }
    }
}
