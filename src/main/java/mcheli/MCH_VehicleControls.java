package mcheli;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.ReflectionHelper;
import mcheli.aircraft.MCH_PacketSeatPlayerControl;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.hud.VehicleHudProfile;
import mcheli.integration.wgmap.WGMapGpsTarget;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge;
import mcheli.plane.MCP_EntityPlane;
import mcheli.weapon.MCH_GPSPosition;
import mcheli.weapon.MCH_WeaponInfo;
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
import java.util.Arrays;
import java.util.Locale;

public final class MCH_VehicleControls {
    private static final double ZOOM_RESPONSE = 12.0D;
    private static final double CHASE_RESPONSE = 10.0D;
    private static MCH_EntityAircraft aircraft;
    private static Entity mount;
    private static final float MIN_ZOOM = 1.5F;
    private static final int ZOOM_PRESETS = 3;
    private static final float[] adjustedZoom = new float[ZOOM_PRESETS];
    private static final ZoomPresetInput zoomPreset = new ZoomPresetInput();
    private static boolean zoomEnabled;
    private static float lastOpticalZoom = 1.0F;
    private static float vanillaDistance;
    private static float chaseDistance;
    private static float targetChaseDistance;
    private static long lastCameraFrame;
    private static float lastZoomPreset = Float.NaN;
    private static long zoomReadoutUntil;
    private static String zoomReadout;
    private static int requestedSlot = -1;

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
                int currentSeat = current.getSeatIdByEntity(mc.thePlayer);
                if (currentSeat >= 0 && slot != currentSeat && current.getAcInfo() != null
                    && slot < current.getAcInfo().getNumSeat()) {
                    MCH_PacketSeatPlayerControl packet = new MCH_PacketSeatPlayerControl();
                    packet.requestedSeat = slot;
                    W_Network.sendToServer(packet);
                }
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
    }

    static void updateMount(Minecraft mc) {
        MCH_EntityAircraft current = occupied(mc);
        Entity currentMount = mc.thePlayer == null ? null : mc.thePlayer.ridingEntity;
        changeMount(current, currentMount);
    }

    private static void changeMount(MCH_EntityAircraft current, Entity currentMount) {
        if (current == aircraft && (current == null || currentMount == mount)) return;
        if (aircraft != null) {
            aircraft.camera.setCameraZoom(1.0F);
            if (lastOpticalZoom != 1.0F) W_Reflection.restoreCameraZoom();
            lastOpticalZoom = 1.0F;
        }
        if (aircraft == null && current != null) vanillaDistance = W_Reflection.getThirdPersonDistance();
        if (current == null) W_Reflection.setThirdPersonDistance(vanillaDistance);
        else {
            chaseDistance = targetChaseDistance = MCH_3rdCamera.defaultDistance(current);
            W_Reflection.setThirdPersonDistance(chaseDistance);
        }
        lastCameraFrame = 0L;
        lastZoomPreset = Float.NaN;
        zoomReadoutUntil = 0L;
        zoomReadout = null;
        MCH_CountermeasureProgram.reset();
        aircraft = current;
        mount = currentMount;
        Arrays.fill(adjustedZoom, 0.0F);
        zoomPreset.reset();
        zoomEnabled = false;
        requestedSlot = -1;
    }

    static void handleZoomKey(Minecraft mc) {
        int key = Keyboard.getEventKey();
        if (key > 0 && !Keyboard.isRepeatEvent()) {
            handleZoomInput(mc, key, Keyboard.getEventKeyState());
        }
    }

    private static boolean handleZoomInput(Minecraft mc, int key, boolean pressed) {
        boolean focused = aircraft != null && mc.currentScreen == null && mc.inGameHasFocus;
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;
        if (key == MCH_Config.KeyVehicleZoomToggle.prmInt) {
            if (focused && firstPerson && pressed) zoomEnabled = !zoomEnabled;
            return true;
        }
        if (key != getZoomPresetBinding()) return false;
        zoomPreset.update(pressed && focused, focused && firstPerson);
        return true;
    }

    private static boolean isZoomPresetHeld() {
        int key = getZoomPresetBinding();
        return key != MCH_Config.KeyVehicleZoomToggle.prmInt && MCH_Key.isKeyDown(key);
    }

    public static int getZoomPresetBinding() {
        return resolveZoomPresetBinding(MCH_Config.KeyVehicleZoom.prmInt, MCH_Config.KeyVehicleZoomToggle.prmInt);
    }

    static int resolveZoomPresetBinding(int preset, int toggle) {
        // WGQOL can reapply the old right-click zoom binding after the config has loaded.
        return preset == -99 && toggle == -99 ? Keyboard.KEY_Z : preset;
    }

    static boolean handleMouse(Minecraft mc, MouseEvent event) {
        MCH_EntityAircraft current = occupied(mc);
        if (current == null || mc.currentScreen != null) return false;
        updateMount(mc);
        int button = event.button - 100;
        boolean zoomButton = event.button >= 0 && handleZoomInput(mc, button, event.buttonstate);
        if (event.dwheel == 0) {
            return zoomButton || (event.button >= 0 && (button == mc.gameSettings.keyBindAttack.getKeyCode()
                || button == mc.gameSettings.keyBindUseItem.getKeyCode()));
        }
        int steps = event.dwheel / 120;
        if (steps == 0) steps = Integer.signum(event.dwheel);
        if (zoomPreset.consumeWheel(mc.inGameHasFocus && isZoomPresetHeld())) {
            if (mc.gameSettings.thirdPersonView == 0) {
                adjustZoom(current, steps);
            } else if (MCH_ServerSettings.enableCamDistChange) {
                targetChaseDistance = MathHelper.clamp_float(targetChaseDistance - steps * 1.5F, 3.0F, 80.0F);
            }
        } else if (MCH_Config.CycleRadarWithMouseWheel.prmBool && !current.isDestroyed()
                && !current.isPilotReloading() && usesGpsWaypoints(current.getCurrentWeapon(mc.thePlayer))) {
            selectGpsWaypoint(mc.thePlayer, -steps);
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
        boolean focused = mc.currentScreen == null && mc.inGameHasFocus;
        zoomPreset.update(focused && isZoomPresetHeld(), focused && !thirdPerson);
        if (thirdPerson && MCH_ServerSettings.enableCamDistChange && chaseDistance != targetChaseDistance) {
            chaseDistance = approach(chaseDistance, targetChaseDistance, seconds, CHASE_RESPONSE);
            W_Reflection.setThirdPersonDistance(chaseDistance);
        }
        float selectedZoom = zoomAtStage(aircraft);
        if (focused && !thirdPerson && !Float.isNaN(lastZoomPreset) && lastZoomPreset != selectedZoom) {
            zoomReadout = String.format(Locale.ROOT, "ZOOM %.1fx", selectedZoom);
            zoomReadoutUntil = now + 1_500_000_000L;
        }
        lastZoomPreset = selectedZoom;
        float targetZoom = focused && !thirdPerson && zoomEnabled && MCH_Config.KeyVehicleZoomToggle.prmInt != 0
            ? selectedZoom : 1.0F;
        float zoom = thirdPerson ? 1.0F : approach(lastOpticalZoom, targetZoom, seconds, ZOOM_RESPONSE);
        if (aircraft.camera.getCameraZoom() != zoom) aircraft.camera.setCameraZoom(zoom);
        if (zoom != 1.0F || lastOpticalZoom != zoom) W_Reflection.setCameraZoom(zoom);
        lastOpticalZoom = zoom;
    }

    private static float approach(float current, float target, double seconds, double response) {
        if (Math.abs(target - current) < 0.001F) return target;
        return (float) (target + (current - target) * Math.exp(-seconds * response));
    }

    private static float maxZoom(MCH_EntityAircraft aircraft) {
        float configured = Math.max(2.0F, aircraft.getZoomMax());
        return hasFighterOptics(aircraft) ? configured * 1.5F : configured;
    }

    private static float firstPreset(MCH_EntityAircraft aircraft) {
        return hasFighterOptics(aircraft) ? 2.0F : MIN_ZOOM;
    }

    private static boolean hasFighterOptics(MCH_EntityAircraft aircraft) {
        return aircraft.getAcInfo() != null && aircraft.getAcInfo().hudProfile == VehicleHudProfile.MODERN_FIGHTER;
    }

    private static float zoomSpacing(MCH_EntityAircraft aircraft) {
        return (maxZoom(aircraft) - firstPreset(aircraft)) / (ZOOM_PRESETS - 1);
    }

    private static float zoomAtStage(MCH_EntityAircraft aircraft) {
        int stage = zoomPreset.stage;
        float adjusted = adjustedZoom[stage];
        return adjusted > 0.0F ? adjusted : firstPreset(aircraft) + stage * zoomSpacing(aircraft);
    }

    public static int getSelectedZoomPreset() {
        return zoomPreset.stage + 1;
    }

    public static String getZoomReadout() {
        return System.nanoTime() < zoomReadoutUntil ? zoomReadout : null;
    }

    private static void adjustZoom(MCH_EntityAircraft aircraft, int steps) {
        float spacing = zoomSpacing(aircraft);
        int stage = zoomPreset.stage;
        float preset = firstPreset(aircraft) + stage * spacing;
        // Keep each preset's fine adjustment inside its own range.
        adjustedZoom[stage] = MathHelper.clamp_float(zoomAtStage(aircraft) + steps * spacing * 0.04F,
            Math.max(MIN_ZOOM, preset - spacing * 0.45F), Math.min(maxZoom(aircraft), preset + spacing * 0.45F));
    }

    static final class ZoomPresetInput {
        int stage;
        private boolean pressed;
        private boolean scrolled;

        void update(boolean held, boolean cyclingAllowed) {
            if (!held) {
                if (pressed && !scrolled && cyclingAllowed) stage = (stage + 1) % ZOOM_PRESETS;
                scrolled = false;
            }
            pressed = held;
        }

        boolean consumeWheel(boolean held) {
            if (!held) return false;
            // Forge can deliver the wheel event before the keyboard press event.
            pressed = true;
            scrolled = true;
            return true;
        }

        void reset() {
            stage = 0;
            update(false, false);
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
