package mcheli;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.*;
import mcheli.command.MCH_GuiTitle;
import mcheli.economy.MCH_EconomyClientData;
import mcheli.gltd.MCH_ClientGLTDTickHandler;
import mcheli.gltd.MCH_EntityGLTD;
import mcheli.gltd.MCH_GuiGLTD;
import mcheli.gui.MCH_Gui;
import mcheli.helicopter.MCH_ClientHeliTickHandler;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.hud.VehicleHudProfile;
import mcheli.hud.MCH_VehicleHud;
import mcheli.integration.wgmap.client.WGMapGpsClientBridge;
import mcheli.lweapon.MCH_ClientLightWeaponTickHandler;
import mcheli.lweapon.MCH_GuiLightWeapon;
import mcheli.lweapon.MCH_ItemLightWeaponBase;
import mcheli.mob.MCH_GuiSpawnGunner;
import mcheli.multiplay.MCH_GuiScoreboard;
import mcheli.multiplay.MCH_GuiTargetMarker;
import mcheli.multiplay.MCH_MultiplayClient;
import mcheli.plane.MCP_ClientPlaneTickHandler;
import mcheli.plane.MCP_EntityPlane;
import mcheli.render.MCH_RenderGPSPosition;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_ClientTankTickHandler;
import mcheli.tank.MCH_EntityTank;
import mcheli.tool.MCH_ClientToolTickHandler;
import mcheli.tool.MCH_GuiWrench;
import mcheli.tool.MCH_ItemWrench;
import mcheli.tool.rangefinder.MCH_GuiRangeFinder;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.vehicle.MCH_ClientVehicleTickHandler;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_EntityTvMissile;
import mcheli.weapon.MCH_GPSPosition;
import mcheli.weapon.MCH_LaserStateStore;
import mcheli.weapon.MCH_RenderLaser;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import mcheli.network.packets.PacketLockTargetBVR;
import mcheli.render.MCH_RenderRWR;
import mcheli.render.MCH_RWRDisplayTextureManager;
import mcheli.render.MCH_RadarDisplayTextureManager;
import mcheli.weapon.MCH_EntityAAMissile;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.MCH_MOD;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class MCH_ClientCommonTickHandler extends W_TickHandler {

    public static final float hitTotalDamageScaleOrigin = 2.0f;
    private static final int DISPLAY_TEXTURE_CLEANUP_INTERVAL_TICKS = 20;
    private static final int VEHICLE_DISMOUNT_HOLD_TICKS = 20;
    private static final ResourceLocation TEX_ICON_SL = new ResourceLocation("mcheli", "textures/gui/economy/coin_sl.png");
    private static final ResourceLocation TEX_ICON_GE = new ResourceLocation("mcheli", "textures/gui/economy/coin_ge.png");
    private static final ResourceLocation TEX_ICON_RP = new ResourceLocation("mcheli", "textures/gui/economy/coin_rp.png");
    public static MCH_ClientCommonTickHandler instance;
    public static int cameraMode = 0;
    public static MCH_EntityAircraft ridingAircraft = null;
    public static boolean isDrawScoreboard = false;
    public static int sendLDCount = 0;
    public static boolean isLocked = false;
    public static int hitDisplayCountdown;
    public static float hitTotalDamage;
    private float formattedHitTotalDamage;
    private Locale hitTotalDamageLocale;
    private String hitTotalDamageLabel;
    private static int hitTargetID = -1;
    public static int hitTotalDamageClearCountdown;
    public static float hitTotalDamageScale = 2.0f;
    public static List<HitMessage> hitList = new ArrayList<>();
    public static int nukeFlashElapsedTick = -1;
    public static int nukeFlashDurationTick = 0;
    public static float nukeFlashPeakAlpha = 0.0F;
    public static float nukeFlashPow01 = 0.0F;
    public static boolean enableNew3rdCamera = true;
    @SideOnly(Side.CLIENT)
    public static EntityLivingBase camera;
    private static Entity cameraPlayer;
    private static Entity cameraMount;
    private static World cameraWorld;
    private static MCH_EntityAircraft cockpitAircraft;
    private static Entity cockpitMount;
    private static EntityLivingBase cockpitView;
    private static EntityLivingBase beforeTvView;
    private static MCH_ViewEntityDummy tvView;
    private static Vec3 beforeTvPosition;
    private static float beforeTvRoll;
    private static final Map<Entity, RenderPositionSnapshot> riderRenderPositionSnapshots =
        new IdentityHashMap<Entity, RenderPositionSnapshot>();
    private static double prevMouseDeltaX;
    private static double prevMouseDeltaY;
    private static final long FREELOOK_RETURN_NANOS = 220_000_000L;
    private final MCH_GunnerBlockLock gunnerBlockLock = new MCH_GunnerBlockLock();
    private final float[] freelookAngles = new float[2];
    private MCH_EntityAircraft freelookReturnAircraft;
    private EntityPlayer freelookReturnPilot;
    private boolean viewedInFreelook;
    private long freelookReturnStart;
    private float returnYaw, returnPitch, returnRoll;
    private static double mouseDeltaX = 0.0D;
    private static double mouseDeltaY = 0.0D;
    private static double mouseRollDeltaX = 0.0D;
    private static double mouseRollDeltaY = 0.0D;
    private static boolean isRideAircraft = false;
    private static float prevTick = 0.0F;
    private long lastAircraftControlNanos = 0L;
    private boolean textureReloadListenerRegistered;
    private MCH_EntityAircraft lastControlledAircraft;
    private static MCH_RenderMouseHelper renderMouseHelper;
    private static boolean ownsRenderMouse;
    private static boolean savedSmoothCamera;
    private static boolean zoomMouseSensitivityApplied;
    private static boolean rangeFinderZoomApplied;
    private static float savedZoomMouseSensitivity;
    private final RenderItem economyHudItemRenderer = new RenderItem();
    public MCH_GuiCommon gui_Common;
    public MCH_Gui gui_GLTD;
    public MCH_Gui gui_LWeapon;
    public MCH_Gui gui_Wrench;
    public MCH_Gui gui_SwnGnr;
    public MCH_Gui gui_EMarker;
    public MCH_Gui gui_RngFndr;
    public MCH_Gui gui_Title;
    private final MCH_VehicleHud vehicleHud;
    public MCH_Gui[] guis;
    public MCH_Gui[] guiTicks;
    public MCH_ClientTickHandlerBase[] ticks;
    public MCH_Key[] Keys;
    public MCH_Key KeyScoreboard;
    public MCH_Key KeyMultiplayManager;
    private MCH_Key keyMarkGunnerGps;
    private int planeFreelookKey;
    private MCH_Key alternateAirburst;
    private final MCH_GpsHold gpsHold = new MCH_GpsHold();
    private EntityPlayer gpsPlayer;
    private Entity gpsMount;
    private MCH_EntityAircraft gpsAircraft;
    private Vec3[] gpsTapAim;
    private boolean gpsTapMark;
    private final MCH_AirburstHold airburstHold = new MCH_AirburstHold();

    public String gpsHoldCountdown() {
        return gpsHold.countdown(System.nanoTime());
    }
    // Client-side cache of missile IDs we should keep sending BVR lock packets to
    private static final java.util.HashMap<Integer, Long> BVR_MISSILE_ID_CACHE = new java.util.HashMap<Integer, Long>();
    private static final long BVR_MISSILE_ID_TTL_MS = 30_000L; // keep for 30 seconds

    //Tracks the last camera mode like normal, thermal, nigth vision
    private int lastAppliedCameraMode = -1;
    private World displayTextureCleanupWorld;
    private long lastDisplayTextureCleanupTick = -1L;
    private int vehicleDismountHoldTicks = 0;
    private boolean vehicleDismountKeyGateActive = false;

    private void updateVehicleDismountHoldGate(EntityPlayer player) {
        int sneakKey = W_KeyBinding.getKeyCode(mc.gameSettings.keyBindSneak);
        boolean occupied = MCH_VehicleControls.occupied(mc) != null;
        if (!occupied) {
            if (vehicleDismountKeyGateActive && sneakKey != 0) {
                net.minecraft.client.settings.KeyBinding.setKeyBindState(sneakKey, MCH_Key.isKeyDown(sneakKey));
            }
            vehicleDismountHoldTicks = 0;
            vehicleDismountKeyGateActive = false;
            return;
        }

        vehicleDismountKeyGateActive = true;
        boolean holding = mc.currentScreen == null && mc.inGameHasFocus
            && MCH_Key.isKeyDown(MCH_Config.KeyVehicleDismount.prmInt);
        vehicleDismountHoldTicks = holding ? Math.min(VEHICLE_DISMOUNT_HOLD_TICKS, vehicleDismountHoldTicks + 1) : 0;
        if (sneakKey != 0) {
            net.minecraft.client.settings.KeyBinding.setKeyBindState(sneakKey,
                vehicleDismountHoldTicks >= VEHICLE_DISMOUNT_HOLD_TICKS && player.ridingEntity != null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onVehicleKeyInput(InputEvent.KeyInputEvent event) {
        // Forge fires this after Minecraft advances the perspective for the bound key.
        if (mc.gameSettings.thirdPersonView == 2 && MCH_VehicleControls.occupied(mc) != null) {
            mc.gameSettings.thirdPersonView = 0;
        }
        MCH_VehicleControls.updateMount(mc);
        int zoomKey = MCH_Config.KeyVehicleZoom.prmInt;
        if (zoomKey > 0 && org.lwjgl.input.Keyboard.getEventKey() == zoomKey && !org.lwjgl.input.Keyboard.isRepeatEvent()) {
            MCH_VehicleControls.handleZoomButton(mc, org.lwjgl.input.Keyboard.getEventKeyState());
        }
        if (org.lwjgl.input.Keyboard.getEventKeyState() && !org.lwjgl.input.Keyboard.isRepeatEvent())
            MCH_VehicleControls.handleSeatCycleKey(mc, org.lwjgl.input.Keyboard.getEventKey());
        MCH_VehicleControls.suppressVanilla(mc);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onVehicleMouseInput(InputEvent.MouseInputEvent event) {
        if (org.lwjgl.input.Mouse.getEventButtonState() && org.lwjgl.input.Mouse.getEventButton() >= 0)
            MCH_VehicleControls.handleSeatCycleKey(mc, org.lwjgl.input.Mouse.getEventButton() - 100);
        MCH_VehicleControls.suppressVanilla(mc);
    }
    private int[] getAndUpdateTrackedBvrMissileIds(MCH_EntityAircraft ac) {
        long now = System.currentTimeMillis();

        // 1) Add newly seen missiles from the loaded entity list (only ones near us / our aircraft)
        if (mc != null && mc.theWorld != null && mc.thePlayer != null) {
            for (Object o : mc.theWorld.loadedEntityList) {
                if (!(o instanceof mcheli.weapon.MCH_EntityAAMissile)) continue;
                mcheli.weapon.MCH_EntityAAMissile msl = (mcheli.weapon.MCH_EntityAAMissile) o;

                mcheli.weapon.MCH_WeaponInfo info = msl.getInfo();
                if (info == null) continue;
                if (!info.enableBVR || !(info.passiveRadar || info.semiActiveRadar)) continue;

                // Heuristic ownership: only cache missiles that are close to our controlled aircraft or player shortly after launch.
                // This avoids depending on shootingEntity/shootingAircraft which are often null on client.
                double dSq = (ac != null) ? msl.getDistanceSqToEntity(ac) : msl.getDistanceSqToEntity(mc.thePlayer);

                // Within 300 blocks of our aircraft/player OR just spawned recently (so we likely fired it)
                if (dSq < (300.0 * 300.0) || msl.ticksExisted < 40) {
                    int id = msl.getEntityId();
                    if (!BVR_MISSILE_ID_CACHE.containsKey(id)) {
                        BVR_MISSILE_ID_CACHE.put(id, now);
                    }

                }
            }
        }

        // 2) Cull expired entries
        java.util.Iterator<java.util.Map.Entry<Integer, Long>> it = BVR_MISSILE_ID_CACHE.entrySet().iterator();

        while (it.hasNext()) {
            java.util.Map.Entry<Integer, Long> e = it.next();
            if (now - e.getValue() > BVR_MISSILE_ID_TTL_MS) {
                it.remove();
            }
        }
        // 2b) Cull entries whose entity no longer exists (exploded / despawned)
        java.util.Iterator<java.util.Map.Entry<Integer, Long>> it2 = BVR_MISSILE_ID_CACHE.entrySet().iterator();
        while (it2.hasNext()) {
            java.util.Map.Entry<Integer, Long> e = it2.next();
            Entity ent = mc.theWorld.getEntityByID(e.getKey());
            if (ent == null || ent.isDead) {
                it2.remove();
            }
        }

        // 3) Return as int[]
        int[] out = new int[BVR_MISSILE_ID_CACHE.size()];
        int i = 0;
        for (Integer id : BVR_MISSILE_ID_CACHE.keySet()) out[i++] = id;
        return out;
    }

    public MCH_ClientCommonTickHandler(Minecraft minecraft, MCH_Config config) {
        super(minecraft);
        this.gui_Common = new MCH_GuiCommon(minecraft);
        this.gui_GLTD = new MCH_GuiGLTD(minecraft);
        this.gui_LWeapon = new MCH_GuiLightWeapon(minecraft);
        this.gui_Wrench = new MCH_GuiWrench(minecraft);
        this.gui_SwnGnr = new MCH_GuiSpawnGunner(minecraft);
        this.gui_RngFndr = new MCH_GuiRangeFinder(minecraft);
        this.gui_EMarker = new MCH_GuiTargetMarker(minecraft);
        this.gui_Title = new MCH_GuiTitle(minecraft);
        this.vehicleHud = new MCH_VehicleHud(minecraft);
        this.guis = new MCH_Gui[]{this.vehicleHud, this.gui_RngFndr, this.gui_LWeapon, this.gui_GLTD};
        this.guiTicks = new MCH_Gui[]{this.gui_Common, this.gui_GLTD, this.gui_LWeapon, this.gui_Wrench, this.gui_SwnGnr, this.gui_RngFndr, this.gui_EMarker, this.gui_Title};
        this.ticks = new MCH_ClientTickHandlerBase[]{new MCH_ClientHeliTickHandler(minecraft, config), new MCP_ClientPlaneTickHandler(minecraft, config), new MCH_ClientTankTickHandler(minecraft, config), new MCH_ClientGLTDTickHandler(minecraft, config), new MCH_ClientVehicleTickHandler(minecraft, config), new MCH_ClientLightWeaponTickHandler(minecraft, config), new MCH_ClientSeatTickHandler(minecraft, config), new MCH_ClientToolTickHandler(minecraft, config)};
        this.updatekeybind(config);
        FMLCommonHandler.instance().bus().register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    public static double getCurrentStickX() {
        return mouseRollDeltaX;
    }

    public static double getCurrentStickY() {
        double inv = 1.0D;
        if (Minecraft.getMinecraft().gameSettings.invertMouse) {
            inv = -inv;
        }

        if (MCH_Config.InvertMouse.prmBool) {
            inv = -inv;
        }

        return mouseRollDeltaY * inv;
    }

    public static double getMaxStickLength() {
        return 40.0D;
    }

    public static void beginHitReport(int targetID) {
        // Percentages from different vehicles cannot meaningfully be added together.
        if (hitTargetID != targetID || hitDisplayCountdown <= 0) {
            hitList.clear();
            hitTotalDamage = 0.0F;
            hitTotalDamageScale = hitTotalDamageScaleOrigin;
        }
        hitTargetID = targetID;
    }

    public static void addHitMessage(HitMessage message) {
        int maxMessage = 5;
        if (hitList.size() >= maxMessage) {
            hitList.remove(0);
        }
        hitList.add(message);
    }

    public static void addTotalDamage(float damage) {
        if (damage < 5) {
        } else if (damage < 12) {
            hitTotalDamageScale = 2.2f;
        } else if (damage < 35) {
            hitTotalDamageScale = 2.4f;
        } else if (damage < 60) {
            hitTotalDamageScale = 2.6f;
        } else {
            hitTotalDamageScale = 2.8f;
        }
        hitTotalDamage += damage;
    }

    public void updatekeybind(MCH_Config config) {
        this.KeyScoreboard = new MCH_Key(MCH_Config.KeyScoreboard.prmInt);
        this.KeyMultiplayManager = new MCH_Key(MCH_Config.KeyMultiplayManager.prmInt);
        this.Keys = new MCH_Key[]{this.KeyScoreboard, this.KeyMultiplayManager};
        MCH_ClientTickHandlerBase[] arr$ = this.ticks;

        for (MCH_ClientTickHandlerBase t : arr$) {
            t.updateKeybind(config);
        }

    }

    private void sendBvrSarhGuidancePackets() {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) return;

        // Only when player is in an aircraft/seat/UAV control and has a weapon selected that supports BVR SARH
        mcheli.aircraft.MCH_EntityAircraft ac = null;
        if (mc.thePlayer.ridingEntity instanceof mcheli.aircraft.MCH_EntityAircraft) {
            ac = (mcheli.aircraft.MCH_EntityAircraft) mc.thePlayer.ridingEntity;
        } else if (mc.thePlayer.ridingEntity instanceof mcheli.aircraft.MCH_EntitySeat) {
            ac = ((mcheli.aircraft.MCH_EntitySeat) mc.thePlayer.ridingEntity).getParent();
        } else if (mc.thePlayer.ridingEntity instanceof mcheli.uav.MCH_EntityUavStation) {
            ac = ((mcheli.uav.MCH_EntityUavStation) mc.thePlayer.ridingEntity).getControlAircract();
        }
        if (ac == null || ac.getCurrentWeapon(mc.thePlayer) == null || ac.getCurrentWeapon(mc.thePlayer).getCurrentWeapon() == null) return;

        MCH_WeaponInfo wi = ac.getCurrentWeapon(mc.thePlayer).getCurrentWeapon().getInfo();

        if (wi == null) return;

        // We only care about passive radar + BVR
        if (!wi.enableBVR || !wi.passiveRadar) return;

        // Throttle traffic a bit
        if ((mc.thePlayer.ticksExisted % 5) != 0) return;

        int[] missileIds = getAndUpdateTrackedBvrMissileIds(ac);

        if (missileIds.length == 0) return;

        // SARH guidance must follow the integrated radar's current STT target.
        // The old renderer-owned bestLockedEntity field is never populated by the new radar system.
        int targetId = MCH_RenderRWR.getRadarTrackingTargetId(ac);
        if (targetId > 0) {
            Entity target = mc.theWorld.getEntityByID(targetId);
            MCH_EntityInfo snapshot = target == null ? MCH_EntityInfoClientTracker.getEntityInfo(targetId) : null;
            double targetX = target != null ? target.posX : (snapshot != null ? snapshot.posX : ac.posX);
            double targetY = target != null ? target.posY : (snapshot != null ? snapshot.posY : ac.posY);
            double targetZ = target != null ? target.posZ : (snapshot != null ? snapshot.posZ : ac.posZ);
            int px = (int) Math.floor(targetX);
            int py = Math.max(1, (int) Math.floor(targetY));
            int pz = (int) Math.floor(targetZ);

            for (int mslId : missileIds) {
                MCH_MOD.getPacketHandler().sendToServer(
                        new PacketLockTargetBVR(mslId, targetId, px, py, pz)
                );
            }
        } else {
            // No maintained radar track means a passive/SARH missile must lose illumination.
            for (int mslId : missileIds) {
                MCH_MOD.getPacketHandler().sendToServer(new PacketLockTargetBVR(mslId, 0, 0, -1, 0));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onVehicleAttackInput(InputEvent event) {
        if (this.mc.currentScreen == null) {
            discardInvalidCameraAttacks(this.mc.renderViewEntity, this.mc.thePlayer,
                this.mc.objectMouseOver, this.mc.gameSettings.keyBindAttack);
        }
    }

    private static void discardInvalidCameraAttacks(EntityLivingBase view, EntityPlayer player,
            MovingObjectPosition hit, KeyBinding attack) {
        if (player == null || (!(view instanceof MCH_3rdCamera) && !(view instanceof MCH_ViewEntityDummy))
                || hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY) {
            return;
        }

        Entity target = hit.entityHit;
        if (target == player || target instanceof EntityItem || target instanceof EntityXPOrb
                || target instanceof EntityArrow) {
            // Vanilla excludes the view entity from picking. With a camera dummy, that can leave
            // the local player in the pick list. AttackEntityEvent fires after the packet is sent.
            while (attack.isPressed()) {
                // Consume only queued vanilla attack clicks. Vehicle controls poll physical input.
            }
        }
    }

    public void onTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        MCH_ClientTickHandlerBase.initRotLimit();
        MCH_VehicleControls.updateMount(mc);
        updateTvCameraLink();
        MCH_VehicleControls.suppressVanilla(mc);
        MCH_Key[] player = this.Keys;
        int inOtherGui = player.length;

        for (int ac = 0; ac < inOtherGui; ++ac) {
            MCH_Key len$ = player[ac];
            len$.update();
        }

        EntityClientPlayerMP var7 = super.mc.thePlayer;
        if (var7 != null && super.mc.currentScreen == null) {
            if (super.mc.currentScreen == null) {
                label85:
                {
                    if (super.mc.isSingleplayer()) {
                        if (!MCH_Config.DebugLog) {
                            break label85;
                        }
                    }

                    isDrawScoreboard = this.KeyScoreboard.isKeyPress();
                    if (!isDrawScoreboard && this.KeyMultiplayManager.isKeyDown()) {
                        MCH_PacketIndOpenScreen.send(5);
                    }
                }
            }
        }

        if (sendLDCount < 10) {
            ++sendLDCount;
        } else {
            MCH_MultiplayClient.sendImageData();
            sendLDCount = 0;
        }

        boolean var12 = super.mc.currentScreen != null;
        MCH_EntityAircraft occupied = MCH_VehicleControls.occupied(mc);
        // Plane controls process freelook before switching modes. GPS runs later in the same tick.
        planeFreelookKey = cockpitFreelookKey(occupied, var7, MCH_Config.KeyFreeLook.prmInt);
        MCH_EntityAircraft chaseAircraft = !var12 && mc.gameSettings.thirdPersonView != 0 ? occupied : null;
        boolean canEnterGunnerView = MCH_VehicleControls.isFlyingVehicle(chaseAircraft)
            && !chaseAircraft.getIsGunnerMode(var7);
        MCH_ClientTickHandlerBase[] var8 = this.ticks;
        int var10 = var8.length;

        int i$;
        for (i$ = 0; i$ < var10; ++i$) {
            MCH_ClientTickHandlerBase g = var8[i$];
            g.onTick(var12);
        }
        if (canEnterGunnerView && chaseAircraft.getIsGunnerMode(var7)) {
            mc.gameSettings.thirdPersonView = 0;
        }

        MCH_Gui[] var9 = this.guiTicks;
        var10 = var9.length;

        for (i$ = 0; i$ < var10; ++i$) {
            MCH_Gui var13 = var9[i$];
            var13.onTick();
        }

        MCH_RenderRWR.tickWarnings(MCH_EntityAircraft.getAircraft_RiddenOrControl(var7), isLocked);
        isLocked = false;

        if (hitDisplayCountdown > 0) {
            hitDisplayCountdown--;
            if (hitDisplayCountdown == 0) {
                hitList.clear();
            }
        }

        if (hitTotalDamageClearCountdown > 0) {
            hitTotalDamageClearCountdown--;
            if (hitTotalDamageClearCountdown == 0) {
                hitTotalDamage = 0;
            }
        }
        if (hitTotalDamageScale > hitTotalDamageScaleOrigin) {
            hitTotalDamageScale *= 0.95f;
            hitTotalDamageScale = Math.max(hitTotalDamageScale, hitTotalDamageScaleOrigin);
        }
        tickNukeFlashEffect();

        if (var7 != null) {
            this.ensureCameraShaderState(var7);
        } else {
            cameraMode = 0;
            MCH_Camera.currentCameraMode = 0;
            if (W_EntityRenderer.hasActiveShader()) {
                W_EntityRenderer.deactivateShader();
            }
        }

        // GPS cleanup: avoid one-tick flicker around shot/reload transitions for handheld laser guidance.
        boolean holdingLightWeapon = minecraft.thePlayer.getHeldItem() != null
            && minecraft.thePlayer.getHeldItem().getItem() instanceof MCH_ItemLightWeaponBase;
        boolean usingLightWeapon = MCH_ItemLightWeaponBase.isHeld(minecraft.thePlayer);
        boolean ownGpsActive = MCH_GPSPosition.currentClientGPSPosition != null
            && MCH_GPSPosition.currentClientGPSPosition.isActive
            && MCH_GPSPosition.currentClientGPSPosition.owner != null
            && MCH_GPSPosition.currentClientGPSPosition.owner.getEntityId() == minecraft.thePlayer.getEntityId();
        if (minecraft.thePlayer.ridingEntity == null && !usingLightWeapon && !(holdingLightWeapon && ownGpsActive)) {
            MCH_GPSPosition.currentClientGPSPosition.isActive = false;
        }

        MCH_LaserStateStore.expireClientStates(minecraft.theWorld.getTotalWorldTime(), MCH_LaserStateStore.DEFAULT_TTL_TICKS);
        MCH_RenderLaser.tickBeams();
    }

    public void onTickPre() {
        registerTextureReloadListener();
        restoreRenderMouse();
        if (super.mc.thePlayer != null && super.mc.theWorld != null) {
            this.onTick();
        } else {
            cleanupClientState("client_tick_invalid");
        }

    }

    private void registerTextureReloadListener() {
        Minecraft mc = super.mc;
        if (textureReloadListenerRegistered || mc.getTextureManager() == null
                || !(mc.getResourceManager() instanceof IReloadableResourceManager)) return;

        // Append after Minecraft's texture listener so the HUD reads dimensions after reload.
        textureReloadListenerRegistered = true;
        ((IReloadableResourceManager) mc.getResourceManager()).registerReloadListener(resources -> {
            TextureManager textures = mc.getTextureManager();
            if (textures == null) return;
            W_TextureUtil.clearTextureInfo();
            MCH_RenderRWR.preloadCircleTextures(textures);
            MCH_RWRDisplayTextureManager.reloadBackgrounds(resources);
        });
    }

    private static void updateThirdPersonCamera(Minecraft minecraft, float partialTicks) {
        EntityClientPlayerMP player = minecraft != null ? minecraft.thePlayer : null;
        WorldClient world = minecraft != null ? minecraft.theWorld : null;
        if (!enableNew3rdCamera || player == null || world == null || player.isDead
            || player.worldObj != world
            || minecraft.gameSettings.debugCamEnable) {
            clearCockpitView();
            teardownThirdPersonCamera("view_invalid");
            return;
        }

        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        if (aircraft == null || aircraft.isDead || aircraft.worldObj != world) {
            clearCockpitView();
            teardownThirdPersonCamera("target_invalid");
            return;
        }

        Entity mount = player.ridingEntity;
        int perspective = minecraft.gameSettings.thirdPersonView;
        MCH_3rdCamera chase = camera instanceof MCH_3rdCamera ? (MCH_3rdCamera) camera : null;
        boolean sameRide = chase != null && !chase.isDead && chase.entity == aircraft
            && cameraWorld == world && cameraPlayer == player && cameraMount == mount;
        if (perspective == 0) {
            EntityLivingBase view = minecraft.renderViewEntity;
            if (view != player && !(view instanceof MCH_ViewEntityDummy)) {
                view = sameRide ? chase.getCockpitView() : player;
            }
            if (view == null || view.isDead || view.worldObj != world) view = player;
            if (sameRide && !aircraft.isMissileCameraMode(player) && chase.returnToCockpit(view)) {
                minecraft.renderViewEntity = chase;
                return;
            }
            teardownThirdPersonCamera("first_person");
            minecraft.renderViewEntity = view;
            cockpitAircraft = aircraft;
            cockpitMount = mount;
            cockpitView = view;
            return;
        }

        Entity resolved = world.getEntityByID(aircraft.getEntityId());
        if (resolved != aircraft) {
            if (!(resolved instanceof MCH_EntityAircraft) || resolved.isDead) {
                clearCockpitView();
                teardownThirdPersonCamera("target_not_in_world");
                return;
            }
            MCH_Lib.DbgTrace(world,
                "event=third_camera_target_replacement old=%s replacement=%s player=%s riding=%s",
                describeCameraEntity(aircraft), describeCameraEntity(resolved), describeCameraEntity(player),
                describeCameraEntity(player.ridingEntity));
            aircraft = (MCH_EntityAircraft)resolved;
        }

        boolean replaced = !sameRide || chase.entity != aircraft || chase.isReturningToCockpit();
        if (replaced) {
            EntityLivingBase entryView = perspective == 1 && cockpitAircraft == aircraft && cockpitMount == mount
                && cockpitView != null && !cockpitView.isDead && cockpitView.worldObj == world ? cockpitView : null;
            teardownThirdPersonCamera("target_or_mount_replaced");
            camera = new MCH_3rdCamera(world, aircraft, player, entryView, partialTicks);
            cameraWorld = world;
            cameraPlayer = player;
            cameraMount = mount;
            MCH_Lib.DbgTrace(world,
                "event=third_camera_transition action=create camera=%s player=%s riding=%s aircraft=%s",
                describeCameraEntity(camera), describeCameraEntity(player), describeCameraEntity(mount),
                describeCameraEntity(aircraft));
        }

        clearCockpitView();
        minecraft.renderViewEntity = camera;
    }

    private static void clearCockpitView() {
        cockpitAircraft = null;
        cockpitMount = null;
        cockpitView = null;
    }

    public static void cleanupClientState(String reason) {
        isLocked = false;
        MCH_RenderRWR.tickWarnings(null, false);
        endTvView();
        restoreRenderMouse();
        restoreRiderRenderPositions(reason);
        clearCockpitView();
        teardownThirdPersonCamera(reason);
    }

    private static void teardownThirdPersonCamera(String reason) {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityLivingBase oldCamera = camera;
        if (oldCamera != null) {
            if (oldCamera instanceof MCH_3rdCamera) {
                ((MCH_3rdCamera) oldCamera).endRenderFrame();
            }
            MCH_Lib.DbgTrace(oldCamera.worldObj,
                "event=third_camera_transition action=destroy reason=%s camera=%s player=%s riding=%s aircraft=%s",
                reason, describeCameraEntity(oldCamera), describeCameraEntity(cameraPlayer),
                describeCameraEntity(cameraMount),
                describeCameraEntity(oldCamera instanceof MCH_3rdCamera ? ((MCH_3rdCamera)oldCamera).entity : null));
            oldCamera.setDead();
        }
        if (minecraft != null && minecraft.renderViewEntity == oldCamera) {
            minecraft.renderViewEntity = minecraft.thePlayer;
        }
        camera = null;
        cameraPlayer = null;
        cameraMount = null;
        cameraWorld = null;
    }

    private static String describeCameraEntity(Entity entity) {
        return entity == null ? "null" : entity.getClass().getSimpleName() + "#" + entity.getEntityId()
            + "@" + System.identityHashCode(entity);
    }

    private int getExpectedCameraMode(EntityPlayer player) {
        if (player == null) {
            return 0;
        }
        ridingAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        if (ridingAircraft != null) {
            if (this.mc.gameSettings.thirdPersonView != 0) {
                ridingAircraft.camera.setMode(ridingAircraft.getSeatIdByEntity(player), MCH_Camera.MODE_NORMAL);
                return MCH_Camera.MODE_NORMAL;
            }
            return ridingAircraft.getCameraMode(player);
        }
        if (player.ridingEntity instanceof MCH_EntityGLTD) {
            MCH_EntityGLTD gltd = (MCH_EntityGLTD) player.ridingEntity;
            return gltd.camera.getMode(0);
        }
        return 0;
    }

    private void ensureCameraShaderState(EntityPlayer player) {
        int expectedMode = this.getExpectedCameraMode(player);
        cameraMode = expectedMode;
        MCH_Camera.currentCameraMode = expectedMode;

        if (!W_EntityRenderer.isShaderSupport()) {
            if (W_EntityRenderer.hasActiveShader()) {
                W_EntityRenderer.deactivateShader();
            }
            return;
        }

        String expectedShader = "";
        if (expectedMode == MCH_Camera.MODE_NIGHTVISION) {
            expectedShader = "nightvision";
        }

        if (expectedShader.isEmpty()) {
            if (W_EntityRenderer.hasActiveShader()) {
                W_EntityRenderer.deactivateShader();
            }
            return;
        }

        if (!W_EntityRenderer.isShaderActive(expectedShader)) {
            W_EntityRenderer.activateShader(expectedShader);
        }
    }

    private void applyLocalCameraMode(int mode) {
        cameraMode = mode;
        MCH_Camera.currentCameraMode = mode;
        this.lastAppliedCameraMode = mode;
    }

    private boolean updateAirburst(boolean changed) {
        if (!changed && !alternateAirburst.isKeyPress() && !alternateAirburst.isKeyUp()) return false;
        EntityPlayer player = mc.thePlayer;
        boolean valid = !changed && player != null && !player.isDead && mc.currentScreen == null && mc.inGameHasFocus
            && !MCH_Key.isKeyDown(MCH_Config.KeyGpsControl.prmInt);
        MCH_EntityAircraft aircraft = valid ? MCH_EntityAircraft.getAircraft_RiddenOrControl(player) : null;
        MCH_WeaponBase weapon = aircraft == null || aircraft.isDead ? null : aircraft.getManualAirburstWeapon(player);
        MCH_AirburstHold.Action action = airburstHold.update(weapon, alternateAirburst.isKeyDown(),
            alternateAirburst.isKeyPress(), System.nanoTime());
        if (action == MCH_AirburstHold.Action.SET) {
            aircraft.resetAirburstDistance(player, weapon);
            MCH_ClientTickHandlerBase.playSoundOK();
        } else if (action == MCH_AirburstHold.Action.RESET) {
            weapon.setAirburstDist(0);
            MCH_MOD.getPacketHandler().sendToServer(new mcheli.network.packets.PacketAirburstDistReset(aircraft.getEntityId(), 0));
            MCH_ClientTickHandlerBase.playSoundOK();
        }
        return weapon != null && alternateAirburst.isKeyPress();
    }

    static int cockpitFreelookKey(MCH_EntityAircraft aircraft, EntityPlayer player, int key) {
        return aircraft instanceof MCP_EntityPlane && aircraft.isPilot(player) && !aircraft.getIsGunnerMode(player)
            ? key : 0;
    }

    private void updateGpsInput(boolean mark, boolean airburst, boolean rebound) {
        int clear = MCH_Config.KeyHoldClearAllGps.prmInt;
        int single = MCH_Config.KeyHoldDeleteAimedGps.prmInt;
        boolean control = MCH_Key.isKeyDown(MCH_Config.KeyGpsControl.prmInt);
        EntityPlayer player = mc.thePlayer;
        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
        boolean clearDown = MCH_Key.isKeyDown(clear);
        boolean singleDown = MCH_Key.isKeyDown(single);
        if (planeFreelookKey == keyMarkGunnerGps.key || (airburst && alternateAirburst.key == keyMarkGunnerGps.key)) {
            mark = false;
        }
        boolean sharedHold = (airburst && (alternateAirburst.key == clear || alternateAirburst.key == single))
            || (clearDown && planeFreelookKey == clear) || (singleDown && planeFreelookKey == single);
        boolean valid = !sharedHold && !rebound && !control && player != null && !player.isDead && player.worldObj == mc.theWorld
            && mc.currentScreen == null && mc.inGameHasFocus && mc.gameSettings.thirdPersonView == 0
            && aircraft != null && !aircraft.isDead && !aircraft.isDestroyed()
            && (aircraft.canCreateGpsWaypoint(player) || aircraft.getIsGunnerMode(player))
            && (gpsHold.activeKey() == 0 || (gpsPlayer == player && gpsMount == player.ridingEntity && gpsAircraft == aircraft));
        MCH_GpsHold.Action action = gpsHold.update(clear, single, clearDown, singleDown, valid, System.nanoTime());
        Vec3[] tapAim = null;
        if (action == MCH_GpsHold.Action.START) {
            gpsPlayer = player;
            gpsMount = player.ridingEntity;
            gpsAircraft = aircraft;
            gpsTapMark = mark && keyMarkGunnerGps.key == gpsHold.activeKey();
            if (gpsTapMark) gpsTapAim = mcheli.render.MCH_RenderGPSPosition.getRenderedGunnerAim(player);
            mark &= !gpsTapMark;
        } else if (action == MCH_GpsHold.Action.TAP) {
            mark |= gpsTapMark;
            tapAim = gpsTapAim;
        }
        if (gpsHold.activeKey() == 0) {
            gpsPlayer = null;
            gpsMount = null;
            gpsAircraft = null;
            gpsTapAim = null;
        }
        WGMapGpsClientBridge.tickGunnerWaypoint(mc, keyMarkGunnerGps.key != 0, mark, control,
            MCH_Key.isKeyDown(MCH_Config.KeyGpsShift.prmInt), tapAim,
            action == MCH_GpsHold.Action.CLEAR_ALL, action == MCH_GpsHold.Action.DELETE_AIMED);
    }

    public void onTickPost() {
        mcheli.particles.MCH_ParticlesUtil.distantTrails(this.mc);
        int markKey = MCH_Config.KeyMarkGunnerGPS.prmInt;
        boolean bindingChanged = this.keyMarkGunnerGps == null || this.keyMarkGunnerGps.key != markKey;
        if (bindingChanged) this.keyMarkGunnerGps = new MCH_Key(markKey);
        this.keyMarkGunnerGps.update();
        int alternate = MCH_Config.KeyAlternateAirburst.prmInt;
        boolean changed = alternateAirburst == null || alternateAirburst.key != alternate;
        if (changed) alternateAirburst = new MCH_Key(alternate);
        alternateAirburst.update();
        boolean airburst = updateAirburst(changed);
        if (Loader.isModLoaded("wgmap")) {
            updateGpsInput(!bindingChanged && keyMarkGunnerGps.isKeyDown(), airburst, bindingChanged || changed);
        }
        World world = super.mc.theWorld;
        if (world != null) {
            long worldTick = world.getTotalWorldTime();
            if (world != this.displayTextureCleanupWorld
                || this.lastDisplayTextureCleanupTick < 0L
                || worldTick < this.lastDisplayTextureCleanupTick
                || worldTick - this.lastDisplayTextureCleanupTick >= DISPLAY_TEXTURE_CLEANUP_INTERVAL_TICKS) {
                MCH_RadarDisplayTextureManager.cleanup(world);
                MCH_RWRDisplayTextureManager.cleanup(world);
                this.displayTextureCleanupWorld = world;
                this.lastDisplayTextureCleanupTick = worldTick;
            }
        } else {
            this.displayTextureCleanupWorld = null;
            this.lastDisplayTextureCleanupTick = -1L;
        }
        if (super.mc.thePlayer != null && super.mc.theWorld != null) {
            MCH_GuiTargetMarker.onClientTick();
            sendBvrSarhGuidancePackets(); // <-- NEW: BVR SARH guidance does NOT require RMB
        }
        MCH_PlayerViewHandler.onUpdate();

    }

    public void updateMouseDelta(boolean stickMode, float partialTicks) {
        prevMouseDeltaX = mouseDeltaX;
        prevMouseDeltaY = mouseDeltaY;
        mouseDeltaX = 0.0D;
        mouseDeltaY = 0.0D;
        if (super.mc.inGameHasFocus && Display.isActive() && super.mc.currentScreen == null) {
            if (stickMode) {
                if (Math.abs(mouseRollDeltaX) < getMaxStickLength() * 0.2D) {
                    mouseRollDeltaX *= MCH_AircraftControlMath.retention(0.85F, partialTicks);
                }

                if (Math.abs(mouseRollDeltaY) < getMaxStickLength() * 0.2D) {
                    mouseRollDeltaY *= MCH_AircraftControlMath.retention(0.85F, partialTicks);
                }
            }

            super.mc.mouseHelper.mouseXYChange();
            float f1 = super.mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
            float f2 = f1 * f1 * f1 * 8.0F;
            double ms = MCH_Config.MouseSensitivity.prmDouble * 0.1D;
            mouseDeltaX = ms * (double) super.mc.mouseHelper.deltaX * (double) f2;
            mouseDeltaY = ms * (double) super.mc.mouseHelper.deltaY * (double) f2;
            this.claimRenderMouse();
            byte inv = 1;
            if (super.mc.gameSettings.invertMouse) {
                inv = -1;
            }

            if (MCH_Config.InvertMouse.prmBool) {
                inv *= -1;
            }

            mouseRollDeltaX += mouseDeltaX;
            mouseRollDeltaY += mouseDeltaY * (double) inv;
            double dist = mouseRollDeltaX * mouseRollDeltaX + mouseRollDeltaY * mouseRollDeltaY;
            if (dist > 1.0D) {
                dist = MathHelper.sqrt_double(dist);
                double d = dist;
                if (dist > getMaxStickLength()) {
                    d = getMaxStickLength();
                }

                mouseRollDeltaX /= dist;
                mouseRollDeltaY /= dist;
                mouseRollDeltaX *= d;
                mouseRollDeltaY *= d;
            }
        }

    }

    private void claimRenderMouse() {
        if (ownsRenderMouse) {
            return;
        }
        if (renderMouseHelper == null || renderMouseHelper.delegate != this.mc.mouseHelper) {
            renderMouseHelper = new MCH_RenderMouseHelper(this.mc.mouseHelper);
        }
        this.mc.mouseHelper = renderMouseHelper;
        savedSmoothCamera = this.mc.gameSettings.smoothCamera;
        // Vanilla's cinematic filter can rotate the player even with a zero mouse sample.
        this.mc.gameSettings.smoothCamera = false;
        ownsRenderMouse = true;
    }

    private void applyZoomMouseSensitivity(MCH_EntityAircraft aircraft) {
        if (this.mc.gameSettings.thirdPersonView != 0 || this.mc.currentScreen != null
                || !this.mc.inGameHasFocus || !Display.isActive()) {
            return;
        }
        float zoom;
        if (aircraft != null) {
            // Seats can use either the player or the dummy camera. Both use the vehicle optic.
            zoom = aircraft.camera.getCameraZoom();
            if (zoom <= 1.0F || aircraft.isMissileCameraMode(this.mc.thePlayer)) return;
            zoom *= MCH_RenderGPSPosition.vehicleFovMagnification(aircraft);
        } else if (MCH_ItemRangeFinder.isUsingScope(this.mc.thePlayer)) {
            zoom = MCH_ItemRangeFinder.zoom;
        } else if (this.mc.renderViewEntity instanceof MCH_ViewEntityDummy) {
            zoom = ((MCH_ViewEntityDummy) this.mc.renderViewEntity).getCameraZoom();
        } else {
            return;
        }
        float sensitivity = this.mc.gameSettings.mouseSensitivity;
        float adjusted = MCH_RenderMouseHelper.getZoomSensitivity(sensitivity, zoom);
        if (adjusted != sensitivity) {
            savedZoomMouseSensitivity = sensitivity;
            zoomMouseSensitivityApplied = true;
            // Both MCHR's input above and vanilla mouse-look must use the same zoom gain.
            this.mc.gameSettings.mouseSensitivity = adjusted;
        }
    }

    private static void restoreRenderMouse() {
        if (rangeFinderZoomApplied) {
            W_Reflection.restoreCameraZoom();
            rangeFinderZoomApplied = false;
        }
        if (zoomMouseSensitivityApplied) {
            Minecraft.getMinecraft().gameSettings.mouseSensitivity = savedZoomMouseSensitivity;
            zoomMouseSensitivityApplied = false;
        }
        if (!ownsRenderMouse) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.mouseHelper == renderMouseHelper) {
            minecraft.mouseHelper = renderMouseHelper.delegate;
        }
        minecraft.gameSettings.smoothCamera = savedSmoothCamera;
        ownsRenderMouse = false;
    }

    private float getAircraftControlTickDelta(MCH_EntityAircraft aircraft) {
        long now = System.nanoTime();
        if (this.lastAircraftControlNanos == 0L || this.lastControlledAircraft != aircraft) {
            this.lastAircraftControlNanos = now;
            this.lastControlledAircraft = aircraft;
            return 0.0F;
        }

        float tickDelta = (float) (now - this.lastAircraftControlNanos) / 50000000.0F;
        this.lastAircraftControlNanos = now;
        return MathHelper.clamp_float(tickDelta, 0.0F, 1.0F);
    }

    private void endThirdPersonRenderFrame() {
        if (camera instanceof MCH_3rdCamera) {
            MCH_3rdCamera chase = (MCH_3rdCamera) camera;
            chase.endRenderFrame();
            if (chase.isReturningToCockpit() && mc.renderViewEntity == chase) {
                mc.renderViewEntity = chase.getCockpitView();
            }
        }
    }

    public void onRenderTickPre(float partialTicks) {
        if (super.mc != null) W_TextureUtil.uploadReady(super.mc);
        endThirdPersonRenderFrame();
        MCH_RenderAircraft.beginRenderFrame();
        restoreRenderMouse();
        restoreRiderRenderPositions("next_render_start");
        MCH_GuiTargetMarker.clearMarkEntityPos();
        if (!MCH_ServerSettings.enableDebugBoundingBox) {
            RenderManager.debugBoundingBox = false;
        }

        MCH_ClientEventHook.haveSearchLightAircraft.clear();
        if (super.mc != null && super.mc.theWorld != null) {
            for (Object currentItemstack : Minecraft.getMinecraft().theWorld.loadedEntityList) {
                if (currentItemstack instanceof MCH_EntityAircraft && ((MCH_EntityAircraft) currentItemstack).haveSearchLight()) {
                    MCH_ClientEventHook.haveSearchLightAircraft.add(currentItemstack);
                }
            }
        }

        if (super.mc == null || super.mc.thePlayer == null || super.mc.theWorld == null) {
            this.lastAircraftControlNanos = 0L;
            this.lastControlledAircraft = null;
            applyLocalCameraMode(0);
            resetFreelookReturn();
            gunnerBlockLock.reset();
            clearCockpitView();
            teardownThirdPersonCamera("render_view_invalid");
            return;
        }

        updateTvCameraLink();
        MCH_VehicleControls.updateOptics(this.mc);
        // Apply the optic to the world projection even when dynamic FOV is disabled.
        if (mc.gameSettings.thirdPersonView == 0 && MCH_ItemRangeFinder.isUsingScope(mc.thePlayer)) {
            W_Reflection.setCameraZoom(MCH_ItemRangeFinder.zoom);
            rangeFinderZoomApplied = true;
        }
        if (!W_McClient.isGamePaused()) {
            EntityClientPlayerMP var17 = super.mc.thePlayer;
            if (var17 != null) {
                MCH_EntityAircraft controlledAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(var17);
                this.applyZoomMouseSensitivity(controlledAircraft);
                if (controlledAircraft != null && !controlledAircraft.isDead
                    && controlledAircraft.worldObj == super.mc.theWorld) {
                    captureRiderRenderPositions(controlledAircraft);
                }
                ItemStack var18 = var17.getCurrentEquippedItem();
                if (var18 != null && var18.getItem() instanceof MCH_ItemWrench && var17.getItemInUseCount() > 0) {
                    W_Reflection.setItemRendererProgress(1.0F);
                }

                this.ensureCameraShaderState(var17);

                int localMode = this.getExpectedCameraMode(var17);
                applyLocalCameraMode(localMode);

                MCH_EntityAircraft var19 = null;
                if (!(var17.ridingEntity instanceof MCH_EntityHeli) && !(var17.ridingEntity instanceof MCP_EntityPlane) && !(var17.ridingEntity instanceof MCH_EntityTank)) {
                    if (var17.ridingEntity instanceof MCH_EntityUavStation) {
                        var19 = ((MCH_EntityUavStation) var17.ridingEntity).getControlAircract();
                    } else if (var17.ridingEntity instanceof MCH_EntityVehicle || var17.ridingEntity instanceof MCH_EntityShip) {
                        MCH_EntityAircraft stickMode = (MCH_EntityAircraft) var17.ridingEntity;
                        refreshRiderRenderRotations(stickMode);
                        if (stickMode instanceof MCH_EntityShip) {
                            float heading = stickMode.getRotYaw();
                            try {
                                stickMode.setRotYaw(stickMode.calcRotYaw(partialTicks));
                                stickMode.setupAllRiderRenderPosition(partialTicks, var17);
                            } finally {
                                stickMode.setRotYaw(heading);
                            }
                        } else {
                            stickMode.setupAllRiderRenderPosition(partialTicks, var17);
                        }
                    }
                } else {
                    var19 = (MCH_EntityAircraft) var17.ridingEntity;
                }

                boolean var20 = false;
                if (var19 instanceof MCH_EntityHeli) {
                    var20 = MCH_Config.MouseControlStickModeHeli.prmBool;
                }

                if (var19 instanceof MCP_EntityPlane) {
                    var20 = MCH_Config.MouseControlStickModePlane.prmBool;
                }

                for (int de = 0; de < 10 && prevTick > partialTicks; ++de) {
                    --prevTick;
                }

                float p;
                boolean blendFreelookReturn = false;
                boolean gunnerSlew = false;
                Vec3 planeLaserPoint = controlledAircraft instanceof MCP_EntityPlane
                    && isGunnerPointFollowView(controlledAircraft, var17)
                    ? getGunnerLaserPoint(controlledAircraft, var17, partialTicks) : null;
                boolean flightControl = var19 instanceof MCP_EntityPlane || var19 instanceof MCH_EntityHeli;
                boolean missileControl = mc.gameSettings.thirdPersonView == 0 && controlledAircraft != null
                    && controlledAircraft.isMissileCameraMode(var17);
                if (missileControl) var20 = false;
                float controlTickDelta = partialTicks - prevTick;
                if ((flightControl || var19 instanceof MCH_EntityTank) && var19.canMouseRot()) {
                    controlTickDelta = this.getAircraftControlTickDelta(var19);
                } else {
                    this.lastAircraftControlNanos = 0L;
                    this.lastControlledAircraft = null;
                }
                if (var19 != null && var19.canMouseRot()) {
                    if (!isRideAircraft) {
                        var19.onInteractFirst(var17);
                    }

                    isRideAircraft = true;
                    this.updateMouseDelta(var20, flightControl ? controlTickDelta : partialTicks);
                    gunnerSlew = planeLaserPoint == null
                        && resumeGunnerSlew(var19, var17, mouseDeltaX + prevMouseDeltaX, mouseDeltaY + prevMouseDeltaY);
                    boolean var22 = false;
                    float var23 = 0.0F;
                    float var25 = 0.0F;
                    MCH_SeatInfo var26 = var19.getSeatInfo(var17);
                    if (!missileControl && var26 != null && var26.fixRot
                        && var19.getIsGunnerMode(var17) && !var19.isGunnerLookMode(var17)) {
                        var22 = true;
                        var23 = var26.fixYaw;
                        var25 = var26.fixPitch;
                        mouseRollDeltaX *= 0.0D;
                        mouseRollDeltaY *= 0.0D;
                        mouseDeltaX *= 0.0D;
                        mouseDeltaY *= 0.0D;
                    } else if (var19.isPilot(var17)) {
                        MCH_AircraftInfo.CameraPosition var28 = var19.getCameraPosInfo();
                        if (var28 != null) {
                            var23 = var28.yaw;
                            var25 = var28.pitch;
                        }
                    }

                    if (missileControl) {
                        var17.setAngles((float) mouseDeltaX, (float) mouseDeltaY);
                        mouseRollDeltaX = mouseRollDeltaY = 0.0D;
                    } else if (var19.getAcInfo() == null) {
                        var17.setAngles((float) mouseDeltaX, (float) mouseDeltaY);
                    } else {
                        if (var19 instanceof MCH_EntityTank) {
                            // Frame duration controls mouse response; render fraction
                            // interpolates the server-controlled wheeled hull/camera.
                            ((MCH_EntityTank) var19).setAngles(var17, var22, var23, var25, (float) (mouseDeltaX + prevMouseDeltaX) / 2.0F, (float) (mouseDeltaY + prevMouseDeltaY) / 2.0F, (float) mouseRollDeltaX, (float) mouseRollDeltaY, controlTickDelta, partialTicks);
                        } else {
                            float yawInput = (float) (mouseDeltaX + prevMouseDeltaX) / 2.0F;
                            float pitchInput = (float) (mouseDeltaY + prevMouseDeltaY) / 2.0F;
                            if (var19 instanceof MCP_EntityPlane && var19.isPilot(var17) && var19.isFreeLookMode()
                                && !var22 && !var19.isMissileCameraMode(var17)) {
                                MCH_RenderMouseHelper.unrollFreelook(yawInput, pitchInput,
                                    getPilotCameraRoll(var19, var17), mc.gameSettings.thirdPersonView == 2, freelookAngles);
                                yawInput = freelookAngles[0];
                                pitchInput = freelookAngles[1];
                            }
                            var19.setAngles(var17, var22, var23, var25, yawInput, pitchInput,
                                (float) mouseRollDeltaX, (float) mouseRollDeltaY, controlTickDelta);
                        }
                        if (flightControl) {
                            // Both aircraft use per-frame controls. Render their final yaw,
                            // matching pitch/roll, rather than interpolating it a second time.
                            var19.prevRotationYaw = var19.getRotYaw();
                        }
                    }

                    refreshRiderRenderRotations(var19);
                    if (var19 instanceof MCH_EntityTank && ((MCH_EntityTank) var19).isWheeledHandling()) {
                        float hullYaw = var19.getRotYaw();
                        try {
                            // Camera offsets must rotate with the rendered hull too.
                            var19.setRotYaw(var19.calcRotYaw(partialTicks));
                            var19.setupAllRiderRenderPosition(partialTicks, var17);
                        } finally {
                            var19.setRotYaw(hullYaw);
                        }
                    } else {
                        var19.setupAllRiderRenderPosition(partialTicks, var17);
                    }
                    double var29 = MathHelper.sqrt_double(mouseRollDeltaX * mouseRollDeltaX + mouseRollDeltaY * mouseRollDeltaY);
                    if (!var20 || var29 < getMaxStickLength() * 0.1D) {
                        // Keep the 60 FPS centering feel without making it stronger at high FPS.
                        double retention = flightControl ? Math.pow(0.95D, controlTickDelta * 3.0D) : 0.95D;
                        mouseRollDeltaX *= retention;
                        mouseRollDeltaY *= retention;
                    }

                    boolean missileCamera = var19.isMissileCameraMode(var17);
                    p = missileCamera ? 0.0F : getPilotCameraRoll(var19, var17);
                    blendFreelookReturn = flightControl && var19.isPilot(var17) && !var22 && !missileCamera;
                    if (!blendFreelookReturn) W_Reflection.setCameraRoll(p);
                    this.correctViewEntityDummy(var17);
                } else {
                    MCH_EntitySeat var21 = var17.ridingEntity instanceof MCH_EntitySeat ? (MCH_EntitySeat) var17.ridingEntity : null;
                    if (var21 != null && var21.getParent() != null) {
                        this.updateMouseDelta(var20, partialTicks);
                        var19 = var21.getParent();
                        gunnerSlew = planeLaserPoint == null && resumeGunnerSlew(var19, var17, mouseDeltaX, mouseDeltaY);
                        boolean wi = false;
                        MCH_SeatInfo seatInfo = var19.getSeatInfo(var17);
                        if (!missileControl && seatInfo != null && seatInfo.fixRot
                            && var19.getIsGunnerMode(var17) && !var19.isGunnerLookMode(var17)) {
                            wi = true;
                            mouseRollDeltaX *= 0.0D;
                            mouseRollDeltaY *= 0.0D;
                            mouseDeltaX *= 0.0D;
                            mouseDeltaY *= 0.0D;
                        }

                        Vec3 v = Vec3.createVectorHelper(mouseDeltaX, mouseRollDeltaY, 0.0D);
                        W_Vec3.rotateAroundZ((float) ((double) (var19.calcRotRoll(partialTicks) / 180.0F) * 3.141592653589793D), v);
                        MCH_WeaponSet ws = var19.getCurrentWeapon(var17);
                        mouseDeltaY *= ws != null && ws.getInfo() != null ? (double) ws.getInfo().cameraRotationSpeedPitch : 1.0D;
                        var17.setAngles((float) mouseDeltaX, (float) mouseDeltaY);
                        float y = var19.getRotYaw();
                        p = var19.getRotPitch();
                        float r = var19.getRotRoll();
                        var19.setRotYaw(var19.calcRotYaw(partialTicks));
                        var19.setRotPitch(var19.calcRotPitch(partialTicks));
                        var19.setRotRoll(var19.calcRotRoll(partialTicks));
                        float revRoll = 0.0F;
                        if (wi) {
                            var17.rotationYaw = var19.getRotYaw() + seatInfo.fixYaw;
                            //System.out.println("yaw6");
                            var17.rotationPitch = var19.getRotPitch() + seatInfo.fixPitch;
                            if (var17.rotationPitch > 90.0F) {
                                var17.prevRotationPitch -= (var17.rotationPitch - 90.0F) * 2.0F;
                                var17.rotationPitch -= (var17.rotationPitch - 90.0F) * 2.0F;
                                var17.prevRotationYaw += 180.0F;
                                var17.rotationYaw += 180.0F;
                                //System.out.println("yaw7");
                                revRoll = 180.0F;
                            } else if (var17.rotationPitch < -90.0F) {
                                var17.prevRotationPitch -= (var17.rotationPitch - 90.0F) * 2.0F;
                                var17.rotationPitch -= (var17.rotationPitch - 90.0F) * 2.0F;
                                var17.prevRotationYaw += 180.0F;
                                var17.rotationYaw += 180.0F;
                                //System.out.println("yaw8");
                                revRoll = 180.0F;
                            }
                        }

                        refreshRiderRenderRotations(var19);
                        var19.setupAllRiderRenderPosition(partialTicks, var17);
                        var19.setRotYaw(y);
                        //System.out.println("yaw9");
                        var19.setRotPitch(p);
                        var19.setRotRoll(r);
                        mouseRollDeltaX *= 0.9D;
                        mouseRollDeltaY *= 0.9D;
                        float roll = MathHelper.wrapAngleTo180_float(var19.getRotRoll());
                        float yaw = MathHelper.wrapAngleTo180_float(var19.getRotYaw() - var17.rotationYaw);
                        //System.out.println("yaw10");
                        roll *= MathHelper.cos((float) ((double) yaw * 3.141592653589793D / 180.0D));
                        //System.out.println("yaw11");
                        if (var19.isMissileCameraMode(var17)) {
                            roll = 0.0F;
                        }

                        W_Reflection.setCameraRoll(roll + revRoll);
                        this.correctViewEntityDummy(var17);
                    } else {
                        if (isRideAircraft) {
                            W_Reflection.setCameraRoll(0.0F);
                            isRideAircraft = false;
                        }

                        mouseRollDeltaX = 0.0D;
                        mouseRollDeltaY = 0.0D;
                    }
                }

                MCH_ViewEntityDummy var24 = MCH_ViewEntityDummy.getInstance(var17.worldObj);
                if (controlledAircraft != null && controlledAircraft.isPilot(var17)
                    && usesTruckCamera(controlledAircraft) && !missileControl) {
                    if (viewedInFreelook && controlledAircraft == freelookReturnAircraft && var17 == freelookReturnPilot
                        && !controlledAircraft.isFreeLookMode()) {
                        MCH_AircraftInfo.CameraPosition cab = controlledAircraft.getCameraPosInfo();
                        var17.rotationYaw = var17.prevRotationYaw = controlledAircraft.calcRotYaw(partialTicks)
                            + (cab == null ? 0.0F : cab.yaw);
                        var17.rotationPitch = var17.prevRotationPitch = controlledAircraft.calcRotPitch(partialTicks)
                            + (cab == null ? 0.0F : cab.pitch);
                        refreshRiderRenderRotation(var17);
                    }
                    blendFreelookReturn = true;
                }
                boolean followPoint = var24 == mc.renderViewEntity && isGunnerPointFollowView(var19, var17);
                boolean useStabilizedRiderAim = followPoint && (var19 instanceof MCH_EntityHeli || planeLaserPoint != null);
                if (var19 != null && !useStabilizedRiderAim) updateWeaponRenderAim(var19, var17, partialTicks);

                // Apply the transition after saving the actual rider orientation for controls and weapons.
                if (blendFreelookReturn) {
                    MCH_EntityAircraft returnAircraft = controlledAircraft == null ? var19 : controlledAircraft;
                    W_Reflection.setCameraRoll(updateFreelookReturn(returnAircraft, var17, getPilotCameraRoll(returnAircraft, var17)));
                } else {
                    resetFreelookReturn();
                }

                if (var24 != null) {
                    // The cockpit uses mouse-look from this frame. Only the turret and its mount need tick interpolation.
                    boolean groundCockpit = mc.gameSettings.thirdPersonView == 0 && mc.renderViewEntity == var24
                        && controlledAircraft != null && controlledAircraft.hasGroundTurret();
                    var24.rotationYaw = var17.rotationYaw;
                    var24.prevRotationYaw = groundCockpit ? var24.rotationYaw : var17.prevRotationYaw;
                    var24.rotationPitch = var17.rotationPitch;
                    var24.prevRotationPitch = groundCockpit ? var24.rotationPitch : var17.prevRotationPitch;
                    if (var19 != null) {
                        MCH_WeaponSet var27 = var19.getCurrentWeapon(var17);
                        if (var27 != null && var27.getInfo() != null && var27.getInfo().fixCameraPitch) {
                            var24.rotationPitch = var24.prevRotationPitch = 0.0F;
                        }
                    }
                }

                if (followPoint) {
                    Vec3 vehiclePoint = var19 instanceof MCP_EntityPlane ? planeLaserPoint
                        : getGunnerLaserPoint(var19, var17, partialTicks);
                    gunnerBlockLock.update(var19, var17, var24, gunnerSlew, partialTicks, vehiclePoint);
                    if (useStabilizedRiderAim) {
                        gunnerBlockLock.applyRiderAim(var17);
                        updateWeaponRenderAim(var19, var17, partialTicks);
                    }
                } else {
                    gunnerBlockLock.reset();
                }

                prevTick = partialTicks;
            }
        } else {
            this.lastAircraftControlNanos = 0L;
            this.lastControlledAircraft = null;
        }

        // Older FMUR clients install their MCHeli camera at client tick END.
        // Select the chase camera after tick handlers finish and before vanilla picks and draws the world.
        updateThirdPersonCamera(this.mc, partialTicks);
        if (camera instanceof MCH_3rdCamera) {
            ((MCH_3rdCamera) camera).beginRenderFrame();
        }
        beginTvView(partialTicks);
    }

    private void updateTvCameraLink() {
        MCH_EntityAircraft aircraft = MCH_VehicleControls.occupied(mc);
        if (aircraft != null) aircraft.updateTvCameraLink(mc.thePlayer);
    }

    private void beginTvView(float partialTicks) {
        EntityPlayer operator = mc.thePlayer;
        if (mc.gameSettings.thirdPersonView != 0 || operator == null) return;
        MCH_EntityAircraft aircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(operator);
        if (aircraft == null || !aircraft.isMissileCameraMode(operator)) return;
        MCH_EntityTvMissile missile = aircraft.getTVMissile();
        if (missile == null) return;
        tvView = MCH_ViewEntityDummy.getInstance(operator.worldObj);
        if (tvView == null) return;
        beforeTvView = mc.renderViewEntity;
        beforeTvPosition = Vec3.createVectorHelper(tvView.posX, tvView.posY, tvView.posZ);
        beforeTvRoll = W_Reflection.getPrevCameraRoll();
        MCH_EntityInfo snapshot = aircraft.getTvCameraSnapshot();
        double x, y, z;
        float heading, elevation;
        if (snapshot == null) {
            x = missile.lastTickPosX + (missile.posX - missile.lastTickPosX) * partialTicks;
            y = missile.lastTickPosY + (missile.posY - missile.lastTickPosY) * partialTicks;
            z = missile.lastTickPosZ + (missile.posZ - missile.lastTickPosZ) * partialTicks;
            heading = MCH_Lib.smoothRot(missile.rotationYaw, missile.prevRotationYaw, partialTicks);
            elevation = MCH_Lib.smooth(missile.rotationPitch, missile.prevRotationPitch, partialTicks);
        } else {
            double ticks = MCH_EntityTvMissile.cameraSnapshotTicks(snapshot, System.currentTimeMillis());
            x = snapshot.lastTickPosX + (snapshot.posX - snapshot.lastTickPosX) * ticks;
            y = snapshot.lastTickPosY + (snapshot.posY - snapshot.lastTickPosY) * ticks;
            z = snapshot.lastTickPosZ + (snapshot.posZ - snapshot.lastTickPosZ) * ticks;
            heading = snapshot.rotationYaw;
            elevation = snapshot.rotationPitch;
        }
        tvView.rotationYaw = tvView.prevRotationYaw = heading
            + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(operator.rotationYaw - heading), -35.0F, 35.0F);
        tvView.rotationPitch = tvView.prevRotationPitch = MCH_EntityTvMissile.clampManualPitch(
            elevation + MathHelper.clamp_float(operator.rotationPitch - elevation, -35.0F, 35.0F));
        // Advance the camera along the missile body, independently of the operator's look angle.
        Vec3 nose = MCH_Lib._Rot2Vec3(heading, elevation, 0.0F);
        double noseOffset = 1.25D;
        MCH_ViewEntityDummy.setCameraPosition(
            x + nose.xCoord * noseOffset,
            y + nose.yCoord * noseOffset - (1.62F - tvView.yOffset),
            z + nose.zCoord * noseOffset);
        mc.renderViewEntity = tvView;
        W_Reflection.setCameraRoll(0.0F);
    }

    private static void endTvView() {
        if (tvView == null) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.renderViewEntity == tvView) {
            minecraft.renderViewEntity = beforeTvView;
            W_Reflection.setCameraRoll(beforeTvRoll);
        }
        MCH_ViewEntityDummy.setCameraPosition(beforeTvPosition.xCoord, beforeTvPosition.yCoord, beforeTvPosition.zCoord);
        beforeTvView = null;
        beforeTvPosition = null;
        tvView = null;
    }

    private boolean isGunnerPointFollowView(MCH_EntityAircraft aircraft, EntityPlayer player) {
        return mc.gameSettings.thirdPersonView == 0 && mc.renderViewEntity instanceof MCH_ViewEntityDummy
            && MCH_VehicleControls.isFlyingVehicle(aircraft) && !aircraft.isDestroyed() && aircraft.getIsGunnerMode(player)
            && !aircraft.isMissileCameraMode(player);
    }

    private static void updateWeaponRenderAim(MCH_EntityAircraft aircraft, EntityPlayer player, float partialTicks) {
        if (aircraft.getSeatIdByEntity(player) == 0 && !aircraft.isDestroyed()) {
            if (!aircraft.hasGroundTurret()) {
                aircraft.lastRiderYaw = player.rotationYaw;
                aircraft.prevLastRiderYaw = player.prevRotationYaw;
            }
            aircraft.lastRiderPitch = player.rotationPitch;
            aircraft.prevLastRiderPitch = player.prevRotationPitch;
        }
        aircraft.updateWeaponsRotationForRender(partialTicks);
    }

    private boolean resumeGunnerSlew(MCH_EntityAircraft aircraft, EntityPlayer player, double yawInput, double pitchInput) {
        if ((yawInput == 0.0D && pitchInput == 0.0D) || !isGunnerPointFollowView(aircraft, player)) {
            return false;
        }
        mcheli.weapon.MCH_LaserGuidanceSystem laser = currentGunnerLaser(aircraft, player);
        if (laser != null) laser.clearTrackedVehicle();
        gunnerBlockLock.resumeManualAim(aircraft, player);
        return true;
    }

    private static Vec3 getGunnerLaserPoint(MCH_EntityAircraft aircraft, EntityPlayer player, float partialTicks) {
        mcheli.weapon.MCH_LaserGuidanceSystem laser = currentGunnerLaser(aircraft, player);
        return laser == null ? null : laser.getGunnerTrackedPoint(player, partialTicks);
    }

    private static mcheli.weapon.MCH_LaserGuidanceSystem currentGunnerLaser(MCH_EntityAircraft aircraft, EntityPlayer player) {
        MCH_WeaponSet set = aircraft.getCurrentWeapon(player);
        if (set == null || set.getCurrentWeapon() == null) return null;
        mcheli.weapon.MCH_IGuidanceSystem guidance = set.getCurrentWeapon().getGuidanceSystem();
        return guidance instanceof mcheli.weapon.MCH_LaserGuidanceSystem
            ? (mcheli.weapon.MCH_LaserGuidanceSystem) guidance : null;
    }

    public boolean isReturningFromFreelook(MCH_EntityAircraft aircraft, EntityPlayer player) {
        return freelookReturnStart != 0L && freelookReturnAircraft == aircraft && freelookReturnPilot == player;
    }

    private static boolean usesTruckCamera(MCH_EntityAircraft aircraft) {
        return aircraft.getAcInfo() != null && aircraft.getAcInfo().hudProfile == VehicleHudProfile.TRUCK;
    }

    private void resetFreelookReturn() {
        freelookReturnAircraft = null;
        freelookReturnPilot = null;
        viewedInFreelook = false;
        freelookReturnStart = 0L;
    }

    private float updateFreelookReturn(MCH_EntityAircraft aircraft, EntityPlayer pilot, float cameraRoll) {
        if (aircraft != freelookReturnAircraft || pilot != freelookReturnPilot) {
            resetFreelookReturn();
            freelookReturnAircraft = aircraft;
            freelookReturnPilot = pilot;
        }
        if (aircraft.isFreeLookMode()) {
            viewedInFreelook = true;
            freelookReturnStart = 0L;
            returnYaw = pilot.rotationYaw;
            returnPitch = pilot.rotationPitch;
            returnRoll = cameraRoll;
            return cameraRoll;
        }
        long now = System.nanoTime();
        if (viewedInFreelook) {
            viewedInFreelook = false;
            freelookReturnStart = now;
        }
        if (freelookReturnStart == 0L) return cameraRoll;
        float elapsed = (now - freelookReturnStart) / (float) FREELOOK_RETURN_NANOS;
        if (elapsed >= 1.0F) {
            freelookReturnStart = 0L;
            return cameraRoll;
        }
        float fraction = elapsed * elapsed * (3.0F - 2.0F * elapsed);
        pilot.rotationYaw += MathHelper.wrapAngleTo180_float(returnYaw - pilot.rotationYaw) * (1.0F - fraction);
        pilot.rotationPitch += (returnPitch - pilot.rotationPitch) * (1.0F - fraction);
        pilot.prevRotationYaw = pilot.rotationYaw;
        pilot.prevRotationPitch = pilot.rotationPitch;
        return cameraRoll + MathHelper.wrapAngleTo180_float(returnRoll - cameraRoll) * (1.0F - fraction);
    }

    private static float getPilotCameraRoll(MCH_EntityAircraft aircraft, EntityPlayer player) {
        float bank = MathHelper.wrapAngleTo180_float(aircraft.getRotRoll());
        float relativeYaw = MathHelper.wrapAngleTo180_float(aircraft.getRotYaw() - player.rotationYaw);
        return bank * MathHelper.cos((float) (relativeYaw * Math.PI / 180.0D));
    }

    public void correctViewEntityDummy(Entity entity) {
        MCH_ViewEntityDummy de = MCH_ViewEntityDummy.getInstance(entity.worldObj);
        if (de != null) {
            if (de.rotationYaw - de.prevRotationYaw > 180.0F) {
                //System.out.println("yaw16");
                de.prevRotationYaw += 360.0F;
            } else if (de.rotationYaw - de.prevRotationYaw < -180.0F) {
                de.prevRotationYaw -= 360.0F;
                //System.out.println("yaw17");
            }
        }

    }

    public void onPlayerTickPre(EntityPlayer player) {
        if (player == super.mc.thePlayer) {
            this.updateVehicleDismountHoldGate(super.mc.thePlayer);
        }

        if (player.worldObj.isRemote) {
            ItemStack currentItemstack = player.getCurrentEquippedItem();
            if (currentItemstack != null && currentItemstack.getItem() instanceof MCH_ItemWrench && player.getItemInUseCount() > 0 && player.getItemInUse() != currentItemstack) {
                int maxdm = currentItemstack.getMaxDamage();
                int dm = currentItemstack.getItemDamage();
                if (dm <= maxdm && dm > 0) {
                    player.setItemInUse(currentItemstack, player.getItemInUseCount());
                }
            }
        }

    }

    public void onPlayerTickPost(EntityPlayer player) {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onRenderGameOverlayEvent(RenderGameOverlayEvent event) {
        if (event.isCancelable()) {
            if (event.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS && gui_GLTD.isDrawGui(mc.thePlayer)
                && canDrawHud() && (mc.gameSettings.thirdPersonView == 0 || MCH_Config.DisplayHUDThirdPerson.prmBool)) {
                event.setCanceled(true);
                return;
            }
            if ((event.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS
                || event.type == RenderGameOverlayEvent.ElementType.HEALTH
                || event.type == RenderGameOverlayEvent.ElementType.ARMOR
                || event.type == RenderGameOverlayEvent.ElementType.FOOD
                || event.type == RenderGameOverlayEvent.ElementType.EXPERIENCE
                || event.type == RenderGameOverlayEvent.ElementType.HOTBAR)
                && MCH_VehicleControls.occupied(mc) != null) {
                if (event.type == RenderGameOverlayEvent.ElementType.HOTBAR) {
                    // Cancelling Forge's hotbar skips the lighting cleanup that keeps chat unlit.
                    RenderHelper.disableStandardItemLighting();
                }
                event.setCanceled(true);
            }
            return;
        }
        if (event.type == RenderGameOverlayEvent.ElementType.HELMET
            || event.type == RenderGameOverlayEvent.ElementType.HOTBAR) {
            renderHud(event);
        }
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void renderFinalVehicleOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || mc.thePlayer == null
            || mc.gameSettings.hideGUI || !canDrawHud()) {
            return;
        }
        MCH_Gui thermalHud = null;
        if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION) {
            if (vehicleHud.isDrawGui(mc.thePlayer)) thermalHud = vehicleHud;
            else if (gui_GLTD.isDrawGui(mc.thePlayer)) thermalHud = gui_GLTD;
        }
        boolean hints = vehicleHud.isDrawGui(mc.thePlayer) && vehicleHud.showControlHints();
        if (thermalHud == null && !hints && this.vehicleDismountHoldTicks <= 0) return;
        // Keep the vehicle symbology above the thermal scene, including older FMUR clients.
        mc.entityRenderer.setupOverlayRendering();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            if (thermalHud != null) thermalHud.drawOverlay(event.partialTicks, event.resolution.getScaleFactor());
            // Radar and other vehicle overlays also draw at ALL. Keep the held key guide readable above them.
            if (hints) vehicleHud.drawControlHints();
            this.renderVehicleDismountHoldIndicator(event.resolution.getScaledWidth(), event.resolution.getScaledHeight(), event.partialTicks);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private boolean canDrawHud() {
        return mc.currentScreen == null || mc.currentScreen instanceof GuiChat
            || mc.currentScreen.getClass().toString().contains("GuiDriveableController");
    }

    private void renderHud(RenderGameOverlayEvent event) {
        float partialTicks = event.partialTicks;
        EntityPlayer player = this.mc.thePlayer;
        ScaledResolution scaledresolution = event.resolution;
        int i = scaledresolution.getScaledWidth();
        int j = scaledresolution.getScaledHeight();

        if (event.type == RenderGameOverlayEvent.ElementType.HELMET) {
            MCH_VehicleControls.suppressMountedOverlays(mc);
            this.mc.entityRenderer.setupOverlayRendering();
            // World-space markers can leave lighting enabled; HUD colors must be unlit.
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_CURRENT_BIT
                    | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            try {
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                renderNukeFlashOverlay(i, j, partialTicks);

                //渲染失明效果
                if (player != null && player.isPotionActive(Potion.blindness)
                    && (player.ridingEntity instanceof MCH_EntityAircraft || player.ridingEntity instanceof MCH_EntitySeat || player.ridingEntity instanceof MCH_EntityUavStation)) {
                    int amp = player.getActivePotionEffect(Potion.blindness).getAmplifier();
                    int dur = player.getActivePotionEffect(Potion.blindness).getDuration();
                    float alpha = 0.85f + Math.min(0.06f * (amp + 1), 0.17f);
                    if (dur < 40) alpha *= (dur / 40.0f);
                    GL11.glPushMatrix();
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthMask(false);
                    GL11.glEnable(GL11.GL_BLEND);
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                    Tessellator t = Tessellator.instance;
                    t.startDrawingQuads();
                    t.setColorRGBA(0, 0, 0, (int) (Math.max(0.0f, Math.min(0.98f, alpha)) * 255));
                    t.addVertex(0, j, 0);
                    t.addVertex(i, j, 0);
                    t.addVertex(i, 0, 0);
                    t.addVertex(0, 0, 0);
                    t.draw();
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glDepthMask(true);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glPopMatrix();
                }

                if (canDrawHud()) {
                    int scaleFactor = scaledresolution.getScaleFactor();
                    for (MCH_Gui gui : this.guis) {
                        if ((gui == vehicleHud || gui == gui_GLTD) && MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION
                            && gui.isDrawGui(player)) {
                            break;
                        }
                        if (drawGui(gui, partialTicks, scaleFactor))
                            break;
                    }
                    drawGui(this.gui_Common, partialTicks, scaleFactor);
                    drawGui(this.gui_Wrench, partialTicks, scaleFactor);
                    drawGui(this.gui_EMarker, partialTicks, scaleFactor);
                    if (isDrawScoreboard)
                        MCH_GuiScoreboard.drawList(this.mc, this.mc.fontRenderer, false);
                    drawGui(this.gui_Title, partialTicks, scaleFactor);
                }

            } finally {
                GL11.glPopAttrib();
            }
        }

        //渲染命中信息
        if (event.type == RenderGameOverlayEvent.ElementType.HOTBAR
            || (event.type == RenderGameOverlayEvent.ElementType.HELMET
                && MCH_VehicleControls.occupied(this.mc) != null)) {
            drawEconomyGainToast(i, j);
            Locale formatLocale = Locale.getDefault(Locale.Category.FORMAT);
            if (!hitList.isEmpty() && hitTotalDamage > 0) {
                int x = (int) (i * 0.6f);
                int y = (int) (j * 0.4f);
                mc.fontRenderer.drawString("Recent damage dealt", x, y - 12, 0xffffff, true);
                GL11.glPushMatrix();
                float totalDamage = hitTotalDamage;
                if (totalDamage != formattedHitTotalDamage || !formatLocale.equals(hitTotalDamageLocale)) {
                    formattedHitTotalDamage = totalDamage;
                    hitTotalDamageLocale = formatLocale;
                    hitTotalDamageLabel = String.format(formatLocale, "-%.1f%% HP", totalDamage);
                }
                float scale = Math.min(hitTotalDamageScale,
                    (i - x - 4.0F) / Math.max(1, mc.fontRenderer.getStringWidth(hitTotalDamageLabel)));
                GL11.glScalef(scale, scale, scale);
                mc.fontRenderer.drawString(hitTotalDamageLabel, (int) (x / scale), (int) (y / scale), 0xffffff, true);
                GL11.glPopMatrix();
            }
            int baseX = (int) (i * 0.6f);
            for (int idx = hitList.size() - 1, pos = 0; idx >= 0; idx--, pos++) {
                HitMessage message = hitList.get(idx);
                if (message.hitDisplay != null && (message.hitDamage > 0 || message.hitDamageType == 2)) {
                    int y = (int) (j * 0.4f) + 28 + pos * (mc.fontRenderer.FONT_HEIGHT + 3);
                    float alpha = Math.max(0.0f, 1.0f - pos * 0.15f);
                    int a = ((int) (alpha * 255)) << 24;
                    int color = a | 0x00FFFFFF;
                    String display = message.getFormattedDisplay(formatLocale);
                    mc.fontRenderer.drawString(
                        display,
                        baseX,
                        y,
                        color,
                        true
                    );
                }
            }
        }
    }

    private void renderVehicleDismountHoldIndicator(int screenW, int screenH, float partialTicks) {
        if (!this.vehicleDismountKeyGateActive || this.vehicleDismountHoldTicks <= 0
                || this.mc == null || this.mc.thePlayer == null || this.mc.currentScreen != null) {
            return;
        }

        float progress = ((float) this.vehicleDismountHoldTicks + partialTicks) / (float) VEHICLE_DISMOUNT_HOLD_TICKS;
        progress = MathHelper.clamp_float(progress, 0.0F, 1.0F);

        String text = MCH_VehicleControls.dismountHint();
        int centerX = screenW / 2;
        int textY = Math.min(screenH - 58, Math.max(screenH / 2 + 42, screenH * 3 / 4 - 24));
        int barWidth = 84;
        int barHeight = 5;
        int barLeft = centerX - barWidth / 2;
        int barTop = textY + 11;
        int fillWidth = Math.round((barWidth - 2) * progress);

        this.mc.fontRenderer.drawStringWithShadow(
                text,
                centerX - this.mc.fontRenderer.getStringWidth(text) / 2,
                textY,
                0xFFFFFF
        );

        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        Tessellator tess = Tessellator.instance;
        this.drawDismountIndicatorRect(tess, barLeft, barTop, barLeft + barWidth, barTop + barHeight, 0, 0, 0, 150);
        if (fillWidth > 0) {
            this.drawDismountIndicatorRect(tess, barLeft + 1, barTop + 1, barLeft + 1 + fillWidth, barTop + barHeight - 1, 255, 255, 255, 220);
        }

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glPopMatrix();
    }

    private void drawDismountIndicatorRect(Tessellator tess, int left, int top, int right, int bottom,
                                            int red, int green, int blue, int alpha) {
        tess.startDrawingQuads();
        tess.setColorRGBA(red, green, blue, alpha);
        tess.addVertex(left, bottom, 0.0D);
        tess.addVertex(right, bottom, 0.0D);
        tess.addVertex(right, top, 0.0D);
        tess.addVertex(left, top, 0.0D);
        tess.draw();
    }

    private void drawEconomyGainToast(int screenW, int screenH) {
        if (!MCH_EconomyClientData.hasGainToast()) {
            return;
        }
        byte type = MCH_EconomyClientData.getGainToastType();
        int sl = MCH_EconomyClientData.getGainToastSL();
        int ge = MCH_EconomyClientData.getGainToastGE();
        int rp = MCH_EconomyClientData.getGainToastRP();
        if (sl <= 0 && ge <= 0 && rp <= 0) {
            return;
        }

        String title = type == 2 ? "摧毁载具" : "击杀目标";
        int gap = 18;
        int iconSize = 10;
        int xCursor = 0;
        int titleWidth = this.mc.fontRenderer.getStringWidth(title);
        xCursor += titleWidth;

        int slWidth = rewardPieceWidth("+" + sl, sl > 0, iconSize, gap);
        int geWidth = rewardPieceWidth("+" + ge, ge > 0, iconSize, gap);
        int rpWidth = rewardPieceWidth("+" + rp, rp > 0, iconSize, gap);
        int totalWidth = xCursor + slWidth + geWidth + rpWidth;

        int x = (screenW - totalWidth) / 2;
        int y = Math.max(18, (int) (screenH * 0.12f));

        int drawX = x;
        this.mc.fontRenderer.drawStringWithShadow(title, drawX, y, 0xFF5050);
        drawX += titleWidth;
        if (sl > 0) {
            drawX += gap;
            drawGainPiece(drawX, y, TEX_ICON_SL, new ItemStack(Items.gold_ingot), "+" + sl, iconSize);
            drawX += iconSize + 4 + this.mc.fontRenderer.getStringWidth("+" + sl);
        }
        if (ge > 0) {
            drawX += gap;
            drawGainPiece(drawX, y, TEX_ICON_GE, new ItemStack(Items.emerald), "+" + ge, iconSize);
            drawX += iconSize + 4 + this.mc.fontRenderer.getStringWidth("+" + ge);
        }
        if (rp > 0) {
            drawX += gap;
            drawGainPiece(drawX, y, TEX_ICON_RP, new ItemStack(Items.enchanted_book), "+" + rp, iconSize);
        }
    }

    private int rewardPieceWidth(String text, boolean draw, int iconSize, int gap) {
        if (!draw) {
            return 0;
        }
        return gap + iconSize + 4 + this.mc.fontRenderer.getStringWidth(text);
    }

    private void drawGainPiece(int x, int y, ResourceLocation iconTex, ItemStack fallback, String text, int iconSize) {
        drawEconomyInlineIcon(x, y, iconTex, fallback, iconSize);
        this.mc.fontRenderer.drawStringWithShadow(text, x + iconSize + 4, y + 1, 0xFFFFFF);
    }

    private void drawEconomyInlineIcon(int x, int y, ResourceLocation iconTex, ItemStack fallback, int iconSize) {
        if (bindTextureSafely(iconTex)) {
            GL11.glColor4f(1, 1, 1, 1);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertexWithUV((double) x, (double) (y + iconSize), 0.0D, 0.0D, 1.0D);
            t.addVertexWithUV((double) (x + iconSize), (double) (y + iconSize), 0.0D, 1.0D, 1.0D);
            t.addVertexWithUV((double) (x + iconSize), (double) y, 0.0D, 1.0D, 0.0D);
            t.addVertexWithUV((double) x, (double) y, 0.0D, 0.0D, 0.0D);
            t.draw();
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        this.economyHudItemRenderer.renderItemAndEffectIntoGUI(this.mc.fontRenderer, this.mc.getTextureManager(), fallback, x - 3, y - 3);
        RenderHelper.disableStandardItemLighting();
    }

    private boolean bindTextureSafely(ResourceLocation texture) {
        if (texture == null) {
            return false;
        }
        try {
            this.mc.getResourceManager().getResource(texture);
            this.mc.getTextureManager().bindTexture(texture);
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    public void onRenderTickPost(float partialTicks) {
        endTvView();
        endThirdPersonRenderFrame();
        restoreRenderMouse();
        // Generic vehicles intentionally use vanilla mouse-look instead of the aircraft mouse handler.
        // RenderTick START snapshots pre-input rotation, so keep the vanilla rotation applied later in the frame.
        if (this.mc.thePlayer != null && (this.mc.thePlayer.ridingEntity instanceof MCH_EntityVehicle
            || this.mc.thePlayer.ridingEntity instanceof MCH_EntityShip)) {
            refreshRiderRenderRotation(this.mc.thePlayer);
        }
        restoreRiderRenderPositions("render_end");
        if (this.mc.thePlayer != null) {
            gunnerBlockLock.applyRiderAim(this.mc.thePlayer);
            MCH_ClientTickHandlerBase.applyRotLimit(this.mc.thePlayer);
            MCH_ViewEntityDummy mCH_ViewEntityDummy = MCH_ViewEntityDummy.getInstance(this.mc.thePlayer.worldObj);
            if (mCH_ViewEntityDummy != null) {
                ((Entity) mCH_ViewEntityDummy).rotationPitch = this.mc.thePlayer.rotationPitch;
                ((Entity) mCH_ViewEntityDummy).rotationYaw = this.mc.thePlayer.rotationYaw;
                ((Entity) mCH_ViewEntityDummy).prevRotationPitch = this.mc.thePlayer.prevRotationPitch;
                ((Entity) mCH_ViewEntityDummy).prevRotationYaw = this.mc.thePlayer.prevRotationYaw;
            }
        }
//      if (this.mc.currentScreen == null || this.mc.currentScreen instanceof GuiChat || this.mc.currentScreen.getClass().toString().indexOf("GuiDriveableController") >= 0) {
//         for (MCH_Gui gui : this.guis) {
//            if (drawGui(gui, partialTicks))
//               break;
//         }
//         drawGui((MCH_Gui)this.gui_Common, partialTicks);
//         drawGui(this.gui_Wrench, partialTicks);
//         drawGui(this.gui_EMarker, partialTicks);
//         if (isDrawScoreboard)
//            MCH_GuiScoreboard.drawList(this.mc, this.mc.fontRenderer, false);
//         drawGui(this.gui_Title, partialTicks);
//      }
    }

    private static void captureRiderRenderPositions(MCH_EntityAircraft aircraft) {
        captureRiderRenderPosition(aircraft.getDirectRiddenByEntity());
        for (Entity part : aircraft.getParts()) {
            captureRiderRenderPosition(part);
        }
        for (MCH_EntitySeat seat : aircraft.getSeats()) {
            if (seat == null || seat.isDead || seat.getParent() != aircraft) {
                continue;
            }
            captureRiderRenderPosition(seat);
            captureRiderRenderPosition(seat.riddenByEntity);
        }
    }

    private static void refreshRiderRenderRotations(MCH_EntityAircraft aircraft) {
        refreshRiderRenderRotation(aircraft.getDirectRiddenByEntity());
        for (Entity part : aircraft.getParts()) {
            refreshRiderRenderRotation(part);
        }
        for (MCH_EntitySeat seat : aircraft.getSeats()) {
            if (seat == null || seat.isDead || seat.getParent() != aircraft) {
                continue;
            }
            refreshRiderRenderRotation(seat);
            refreshRiderRenderRotation(seat.riddenByEntity);
        }
    }

    private static void refreshRiderRenderRotation(Entity entity) {
        RenderPositionSnapshot snapshot = riderRenderPositionSnapshots.get(entity);
        if (snapshot != null && entity != null && !entity.isDead && entity.worldObj == snapshot.world) {
            snapshot.captureRotation(entity);
        }
    }

    private static void captureRiderRenderPosition(Entity entity) {
        if (entity != null && !entity.isDead && entity.worldObj != null
            && !riderRenderPositionSnapshots.containsKey(entity)) {
            riderRenderPositionSnapshots.put(entity, new RenderPositionSnapshot(entity));
        }
    }

    private static void restoreRiderRenderPositions(String reason) {
        if (riderRenderPositionSnapshots.isEmpty()) {
            return;
        }
        for (Map.Entry<Entity, RenderPositionSnapshot> entry : riderRenderPositionSnapshots.entrySet()) {
            Entity entity = entry.getKey();
            RenderPositionSnapshot snapshot = entry.getValue();
            if (entity == null || entity.isDead || entity.worldObj != snapshot.world) {
                continue;
            }
            entity.setPosition(snapshot.posX, snapshot.posY, snapshot.posZ);
            entity.prevPosX = snapshot.prevPosX;
            entity.prevPosY = snapshot.prevPosY;
            entity.prevPosZ = snapshot.prevPosZ;
            entity.lastTickPosX = snapshot.lastTickPosX;
            entity.lastTickPosY = snapshot.lastTickPosY;
            entity.lastTickPosZ = snapshot.lastTickPosZ;
            entity.motionX = snapshot.motionX;
            entity.motionY = snapshot.motionY;
            entity.motionZ = snapshot.motionZ;
            entity.rotationYaw = snapshot.rotationYaw;
            entity.rotationPitch = snapshot.rotationPitch;
            entity.prevRotationYaw = snapshot.prevRotationYaw;
            entity.prevRotationPitch = snapshot.prevRotationPitch;
        }
        riderRenderPositionSnapshots.clear();
    }

    private static final class RenderPositionSnapshot {
        private final World world;
        private final double posX;
        private final double posY;
        private final double posZ;
        private final double prevPosX;
        private final double prevPosY;
        private final double prevPosZ;
        private final double lastTickPosX;
        private final double lastTickPosY;
        private final double lastTickPosZ;
        private final double motionX;
        private final double motionY;
        private final double motionZ;
        private float rotationYaw;
        private float rotationPitch;
        private float prevRotationYaw;
        private float prevRotationPitch;

        private RenderPositionSnapshot(Entity entity) {
            this.world = entity.worldObj;
            this.posX = entity.posX;
            this.posY = entity.posY;
            this.posZ = entity.posZ;
            this.prevPosX = entity.prevPosX;
            this.prevPosY = entity.prevPosY;
            this.prevPosZ = entity.prevPosZ;
            this.lastTickPosX = entity.lastTickPosX;
            this.lastTickPosY = entity.lastTickPosY;
            this.lastTickPosZ = entity.lastTickPosZ;
            this.motionX = entity.motionX;
            this.motionY = entity.motionY;
            this.motionZ = entity.motionZ;
            this.captureRotation(entity);
        }

        private void captureRotation(Entity entity) {
            this.rotationYaw = entity.rotationYaw;
            this.rotationPitch = entity.rotationPitch;
            this.prevRotationYaw = entity.prevRotationYaw;
            this.prevRotationPitch = entity.prevRotationPitch;
        }
    }

    public boolean drawGui(MCH_Gui gui, float partialTicks) {
        if (gui.isDrawGui(super.mc.thePlayer)) {
            gui.drawScreen(0, 0, partialTicks);
            return true;
        } else {
            return false;
        }
    }

    private boolean drawGui(MCH_Gui gui, float partialTicks, int scaleFactor) {
        if (!gui.isDrawGui(this.mc.thePlayer)) {
            return false;
        }
        gui.drawOverlay(partialTicks, scaleFactor);
        return true;
    }

    public static class HitMessage {
        public String hitDisplay;
        public float hitDamage;
        public byte hitDamageType;
        private float formattedDamage;
        private String formattedHitDisplay;
        private String label;
        private Locale labelLocale;

        private String getFormattedDisplay(Locale locale) {
            if (hitDamageType == 2) {
                return hitDisplay;
            }
            if (hitDamage != formattedDamage || !hitDisplay.equals(formattedHitDisplay) || !locale.equals(labelLocale)) {
                formattedDamage = hitDamage;
                formattedHitDisplay = hitDisplay;
                labelLocale = locale;
                label = String.format(locale, "-%.1f%% HP  %s", hitDamage, hitDisplay);
            }
            return label;
        }
    }

    public static void startNukeFlashEffect(double x, double y, double z, float explosion, float radiusFactor, int minDurationTick, int maxDurationTick) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        float flashRadius = Math.max(1.0F, explosion * radiusFactor);
        double dist = mc.thePlayer.getDistance(x, y, z);
        if ((float) dist > flashRadius) {
            return;
        }

        float dist01 = MathHelper.clamp_float((float) dist / flashRadius, 0.0F, 1.0F);
        float pow01 = MathHelper.clamp_float(explosion / 40.0F, 0.0F, 1.0F);
        int minTick = Math.max(1, minDurationTick);
        int maxTick = Math.max(minTick, maxDurationTick);
        int duration = Math.round(minTick + (maxTick - minTick) * (0.65F * pow01 + 0.35F * (1.0F - dist01) * (1.0F - dist01)));
        duration = MathHelper.clamp_int(duration, minTick, maxTick);

        float peakAlpha = MathHelper.clamp_float(0.55F + 0.40F * (0.70F * pow01 + 0.30F * (1.0F - dist01)), 0.55F, 0.95F);
        int currentRemain = nukeFlashDurationTick - nukeFlashElapsedTick;
        if (nukeFlashDurationTick <= 0 || duration > currentRemain || peakAlpha > nukeFlashPeakAlpha) {
            nukeFlashDurationTick = duration;
            nukeFlashElapsedTick = 0;
            nukeFlashPeakAlpha = peakAlpha;
            nukeFlashPow01 = pow01;
        }
    }

    private static void tickNukeFlashEffect() {
        if (nukeFlashDurationTick <= 0) {
            return;
        }
        ++nukeFlashElapsedTick;
        if (nukeFlashElapsedTick >= nukeFlashDurationTick) {
            nukeFlashElapsedTick = -1;
            nukeFlashDurationTick = 0;
            nukeFlashPeakAlpha = 0.0F;
            nukeFlashPow01 = 0.0F;
        }
    }

    private static void renderNukeFlashOverlay(int screenW, int screenH, float partialTicks) {
        if (nukeFlashDurationTick <= 0 || nukeFlashElapsedTick < 0) {
            return;
        }
        float t = ((float) nukeFlashElapsedTick + partialTicks) / (float) nukeFlashDurationTick;
        t = MathHelper.clamp_float(t, 0.0F, 1.0F);
        float pulse = MathHelper.clamp_float((float) Math.sin(Math.PI * t), 0.0F, 1.0F);

        float baseAlpha = 0.22F;
        float alpha = baseAlpha + (nukeFlashPeakAlpha - baseAlpha) * pulse;

        float startR = 1.00F;
        float startG = 0.98F;
        float startB = 0.86F;
        float peakR = 1.00F;
        float peakG = 1.00F;
        float peakB = 0.94F;
        float colorBoost = 0.08F * nukeFlashPow01;

        float r = MathHelper.clamp_float(startR + (peakR - startR) * pulse + colorBoost, 0.0F, 1.0F);
        float g = MathHelper.clamp_float(startG + (peakG - startG) * pulse + colorBoost, 0.0F, 1.0F);
        float b = MathHelper.clamp_float(startB + (peakB - startB) * pulse, 0.0F, 1.0F);

        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        Tessellator tess = Tessellator.instance;
        tess.startDrawingQuads();
        tess.setColorRGBA((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (MathHelper.clamp_float(alpha, 0.0F, 1.0F) * 255.0F));
        tess.addVertex(0, screenH, 0);
        tess.addVertex(screenW, screenH, 0);
        tess.addVertex(screenW, 0, 0);
        tess.addVertex(0, 0, 0);
        tess.draw();

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glPopMatrix();
    }
}
