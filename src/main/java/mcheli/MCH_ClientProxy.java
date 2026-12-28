package mcheli;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import mcheli.aircraft.*;
import mcheli.block.MCH_DraftingTableItemRender;
import mcheli.block.MCH_DraftingTableRenderer;
import mcheli.block.MCH_DraftingTableTileEntity;
import mcheli.block.MCH_ConfigSpawnerTileEntity;
import mcheli.block.MCH_ConfigSpawnerWaypointRenderer;
import mcheli.chain.MCH_EntityChain;
import mcheli.chain.MCH_RenderChain;
import mcheli.command.MCH_GuiTitle;
import mcheli.container.MCH_EntityContainer;
import mcheli.container.MCH_RenderContainer;
import mcheli.debug.MCH_RenderTest;
import mcheli.flare.*;
import mcheli.gltd.MCH_EntityGLTD;
import mcheli.gltd.MCH_ItemGLTDRender;
import mcheli.gltd.MCH_RenderGLTD;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_RenderHeli;
import mcheli.lweapon.MCH_ItemLightWeaponRender;
import mcheli.lweapon.MCH_LightWeaponInfo;
import mcheli.lweapon.MCH_LightWeaponInfoManager;
import mcheli.mob.MCH_EntityGunner;
import mcheli.mob.MCH_EntityNPC;
import mcheli.mob.MCH_RenderGunner;
import mcheli.mob.MCH_RenderNPC;
import mcheli.multiplay.MCH_MultiplayClient;
import mcheli.multithread.MultiThreadModelManager;
import mcheli.parachute.MCH_EntityParachute;
import mcheli.parachute.MCH_RenderParachute;
import mcheli.particles.MCH_ParticleParam;
import mcheli.particles.MCH_ParticlesUtil;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_RenderPlane;
import mcheli.render.*;
import mcheli.ship.MCH_EntityShip;
import mcheli.ship.MCH_RenderShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_RenderTank;
import mcheli.tank.MCH_TankInfo;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.throwable.MCH_EntityThrowable;
import mcheli.throwable.MCH_RenderThrowable;
import mcheli.throwable.MCH_ThrowableInfo;
import mcheli.throwable.MCH_ThrowableInfoManager;
import mcheli.tool.MCH_ItemRenderWrench;
import mcheli.tool.rangefinder.MCH_ItemRenderRangeFinder;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.uav.MCH_RenderUavStation;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.vehicle.MCH_RenderVehicle;
import mcheli.vehicle.MCH_VehicleInfo;
import mcheli.vehicle.MCH_VehicleInfoManager;
import mcheli.weapon.*;
import mcheli.wrapper.*;
import mcheli.wrapper.modelloader.W_ModelCustom;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.Entity;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.model.IModelCustom;
import net.minecraftforge.common.MinecraftForge;

import java.util.Iterator;

public class MCH_ClientProxy extends MCH_CommonProxy {


    @Override
    public boolean isViewEntityDummy(Entity entity) {
        return entity instanceof MCH_ViewEntityDummy;
    }

    @Override
    public boolean isShiftKeyDown() {
        return useTooltipShift() ? GuiScreen.isShiftKeyDown() : MCH_Key.isKeyDown(MCH_Config.KeyVehicleDetails.prmInt);
    }

    private static boolean useTooltipShift() {
        // WGQOL can unbind vehicle controls while browsing items in the Building and PvP profiles.
        int key = MCH_Config.KeyVehicleDetails.prmInt;
        return key == 0 || key == org.lwjgl.input.Keyboard.KEY_LSHIFT || key == org.lwjgl.input.Keyboard.KEY_RSHIFT;
    }

    @Override
    public boolean useLocalExplosionEffects(net.minecraft.entity.player.EntityPlayer player,
                                            MCH_PacketEffectExplosion.ExplosionParam effect) {
        return mcheli.particles.MCH_ParticlesUtil.useLocalExplosionEffects(player, effect);
    }

    @Override
    public String vehicleDetailsKeyName() {
        return useTooltipShift() ? "Shift" : MCH_KeyName.getDescOrName(MCH_Config.KeyVehicleDetails.prmInt);
    }

    public static void registerModels_Throwable() {
        System.out.println("Loading throwable");

        for (Object obj : MCH_ThrowableInfoManager.getValues()) {
            if (obj instanceof MCH_ThrowableInfo) { // Ensure the object is of type MCH_ThrowableInfo
                MCH_ThrowableInfo throwableInfo = (MCH_ThrowableInfo) obj;
                IModelCustom modelCustom = MCH_ModelManager.load("throwable", throwableInfo.name);
                if (modelCustom != null) {
                    System.out.println("Adding model for " + throwableInfo.name);
                    throwableInfo.model = modelCustom;
                } else {
                    System.out.println("ERROR: No model found for throwable " + throwableInfo.name);
                }
            } else {
                System.out.println("ERROR: Invalid object type in throwable info manager");
            }
        }
    }

    public static void registerModels_Bullet() {
        for (Object o : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo wi = (MCH_WeaponInfo) o;
            IModelCustom m = null;
            if (!wi.bulletModelName.isEmpty()) {
                m = MCH_ModelManager.load("bullets", wi.bulletModelName);
                if (m != null) {
                    wi.bulletModel = new MCH_BulletModel(wi.bulletModelName, m);
                }
            }
            if (!wi.bulletModelNameEnd.isEmpty()) {
                m = MCH_ModelManager.load("bullets", wi.bulletModelNameEnd);
                if (m != null) {
                    wi.bulletModelEnd = new MCH_BulletModel(wi.bulletModelNameEnd, m);
                }
            }

            if (!wi.bombletModelName.isEmpty()) {
                m = MCH_ModelManager.load("bullets", wi.bombletModelName);
                if (m != null) {
                    wi.bombletModel = new MCH_BulletModel(wi.bombletModelName, m);
                }
            }

            if (wi.cartridge != null && !wi.cartridge.name.isEmpty()) {
                wi.cartridge.model = MCH_ModelManager.load("bullets", wi.cartridge.name);
                if (wi.cartridge.model == null) {
                    wi.cartridge = null;
                }
            }
        }

    }

    public String getDataDir() {
        return Minecraft.getMinecraft().mcDataDir.getPath();
    }

    public void registerRenderer() {
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntitySeat.class, new MCH_RenderTest(0.0F, 0.0F, 0.0F, "seat"));
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityHeli.class, new MCH_RenderHeli());
        RenderingRegistry.registerEntityRenderingHandler(MCP_EntityPlane.class, new MCP_RenderPlane());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTank.class, new MCH_RenderTank());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityGLTD.class, new MCH_RenderGLTD());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityChain.class, new MCH_RenderChain());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityParachute.class, new MCH_RenderParachute());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityContainer.class, new MCH_RenderContainer());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityVehicle.class, new MCH_RenderVehicle());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityShip.class, new MCH_RenderShip());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityUavStation.class, new MCH_RenderUavStation());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityCartridge.class, new MCH_RenderCartridge());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityHide.class, new MCH_RenderNull());
        RenderingRegistry.registerEntityRenderingHandler(MCH_ViewEntityDummy.class, new MCH_RenderNull());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityRocket.class, new MCH_RenderBullet());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTvMissile.class, new MCH_RenderTvMissile());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityBullet.class, new MCH_RenderBullet());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityA10.class, new MCH_RenderA10());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityAAMissile.class, new MCH_RenderAAMissile());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityASMissile.class, new MCH_RenderASMissile());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityATMissile.class, new MCH_RenderATMissile());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityTorpedo.class, new MCH_RenderBullet());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityBomb.class, new MCH_RenderBomb());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityMarkerRocket.class, new MCH_RenderMarkerRocket());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityDispensedItem.class, new MCH_RenderBullet());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityFlare.class, new MCH_RenderFlare());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityThrowable.class, new MCH_RenderThrowable());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityGunner.class, new MCH_RenderGunner());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityNPC.class, new MCH_RenderNPC());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityLockBox.class, new MCH_RenderLockBox());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityChaff.class, new MCH_RenderChaff());
        RenderingRegistry.registerEntityRenderingHandler(MCH_EntityDecoy.class, new MCH_RenderDecoy());
        RenderingRegistry.registerEntityRenderingHandler(EntityNukeTorex.class, new RenderTorex());
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemJavelin, new MCH_ItemLightWeaponRender());
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemStinger, new MCH_ItemLightWeaponRender());
        for (MCH_LightWeaponInfo info : MCH_LightWeaponInfoManager.getValues()) {
            if (info.item != null) {
                W_MinecraftForgeClient.registerItemRenderer(info.item, new MCH_ItemLightWeaponRender());
            }
        }
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.invisibleItem, new MCH_InvisibleItemRender());
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemGLTD, new MCH_ItemGLTDRender());
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemWrench, new MCH_ItemRenderWrench());
        W_MinecraftForgeClient.registerItemRenderer(MCH_MOD.itemRangeFinder, new MCH_ItemRenderRangeFinder());
    }

    public void registerBlockRenderer() {
        ClientRegistry.bindTileEntitySpecialRenderer(MCH_DraftingTableTileEntity.class, new MCH_DraftingTableRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(MCH_ConfigSpawnerTileEntity.class, new MCH_ConfigSpawnerWaypointRenderer());
        W_MinecraftForgeClient.registerItemRenderer(W_Item.getItemFromBlock(MCH_MOD.blockDraftingTable), new MCH_DraftingTableItemRender());
    }

    public void registerModels() {
        MCH_RenderAircraft.clearModelDisplayListCache();
        MCH_ModelManager.setForceReloadMode(true);
        MCH_RenderAircraft.debugModel = MCH_ModelManager.load("box");
        MCH_ModelManager.load("a-10");
        MCH_RenderGLTD.model = MCH_ModelManager.load("gltd");
        MCH_ModelManager.load("chain");
        MCH_ModelManager.load("container");
        MCH_ModelManager.load("parachute1");
        MCH_ModelManager.load("parachute2");
        MCH_ModelManager.load("lweapons", "fim92");
        MCH_ModelManager.load("lweapons", "fgm148");
        MCH_ModelManager.load("lweapons", "rpg7");
        for (MCH_LightWeaponInfo info : MCH_LightWeaponInfoManager.getValues()) {
            if (info.modelName != null && !info.modelName.isEmpty()) {
                MCH_ModelManager.load("lweapons", info.modelName);
            }
        }
        String[] i$ = MCH_RenderUavStation.MODEL_NAME;
        int wi = i$.length;

        for (int i$1 = 0; i$1 < wi; ++i$1) {
            String s = i$[i$1];
            MCH_ModelManager.load(s);
        }

        MCH_ModelManager.load("wrench");
        MCH_ModelManager.load("rangefinder");
        MCH_HeliInfoManager.getInstance();

        for (String name : MCH_ShipInfoManager.map.keySet()) {
            registerModelsShip(name, false);
        }

        if (MCH_Config.MultiThreadedModelLoading.prmBool) {
            System.out.println("Starting multithreaded model loading");
            MultiThreadModelManager.start(this);
            return;
        }

        Iterator var5 = MCH_HeliInfoManager.map.keySet().iterator();

        String var6;
        while (var5.hasNext()) {
            var6 = (String) var5.next();
            this.registerModelsHeli(var6, false);
        }

        var5 = MCP_PlaneInfoManager.map.keySet().iterator();

        while (var5.hasNext()) {
            var6 = (String) var5.next();
            this.registerModelsPlane(var6, false);
        }

        MCH_TankInfoManager.getInstance();
        var5 = MCH_TankInfoManager.map.keySet().iterator();

        while (var5.hasNext()) {
            var6 = (String) var5.next();
            this.registerModelsTank(var6, false);
        }

        var5 = MCH_VehicleInfoManager.map.keySet().iterator();

        while (var5.hasNext()) {
            var6 = (String) var5.next();
            this.registerModelsVehicle(var6, false);
        }

        registerModels_Bullet();
        MCH_DefaultBulletModels.Bullet = this.loadBulletModel("bullet");
        MCH_DefaultBulletModels.AAMissile = this.loadBulletModel("aamissile");
        MCH_DefaultBulletModels.ATMissile = this.loadBulletModel("asmissile");
        MCH_DefaultBulletModels.ASMissile = this.loadBulletModel("asmissile");
        MCH_DefaultBulletModels.Bomb = this.loadBulletModel("bomb");
        MCH_DefaultBulletModels.Rocket = this.loadBulletModel("rocket");
        MCH_DefaultBulletModels.Torpedo = this.loadBulletModel("torpedo");

        MCH_ThrowableInfo var7;
        for (var5 = MCH_ThrowableInfoManager.getValues().iterator(); var5.hasNext(); var7.model = MCH_ModelManager.load("throwable", var7.name)) {
            var7 = (MCH_ThrowableInfo) var5.next();
        }

        MCH_ModelManager.load("blocks", "drafting_table");
    }

    public void registerModelsHeli(String name, boolean reload) {
        if (reload) {
            MCH_RenderAircraft.clearModelDisplayListCache();
        }
        MCH_ModelManager.setForceReloadMode(reload);
        MCH_HeliInfo info = (MCH_HeliInfo) MCH_HeliInfoManager.map.get(name);
        info.model = MCH_ModelManager.load("helicopters", info.name);

        MCH_HeliInfo.Rotor rotor;
        for (Iterator i$ = info.rotorList.iterator(); i$.hasNext(); rotor.model = this.loadPartModel("helicopters", info.name, info.model, rotor.modelName)) {
            rotor = (MCH_HeliInfo.Rotor) i$.next();
        }

        this.registerCommonPart("helicopters", info);
        MCH_ModelManager.setForceReloadMode(false);
    }

    private boolean resourceExists(String texturePath) {
        try {
            ResourceLocation resource = new ResourceLocation("mcheli", texturePath);
            Minecraft.getMinecraft().getResourceManager().getResource(resource);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void registerModelsPlane(String name, boolean reload) {
        if (reload) {
            MCH_RenderAircraft.clearModelDisplayListCache();
        }
        MCH_ModelManager.setForceReloadMode(reload);
        MCP_PlaneInfo info = (MCP_PlaneInfo) MCP_PlaneInfoManager.map.get(name);
        info.model = MCH_ModelManager.load("planes", info.name);

        for (MCP_PlaneInfo.ExhaustFlame exhaustFlame : info.exhaustFlames) {
            MCH_ModelManager.load("exhaustflames", exhaustFlame.modelName);
            if(!MCP_PlaneInfo.exhaustFlameTextureMap.containsKey(exhaustFlame.texturePrefix)) {
                String texturePrefix = exhaustFlame.texturePrefix;
                int count = 0;
                try {
                    for (int i = 0; i < 100; i++) {
                        String texturePath = "textures/exhaustflames/" + texturePrefix + i + ".png";
                        if (resourceExists(texturePath)) {
                            count++;
                        } else {
                            break;
                        }
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
                MCP_PlaneInfo.exhaustFlameTextureMap.put(texturePrefix, count);
            }
        }

        Iterator i$;
        MCH_AircraftInfo.DrawnPart w;
        for (i$ = info.nozzles.iterator(); i$.hasNext(); w.model = this.loadPartModel("planes", info.name, info.model, w.modelName)) {
            w = (MCH_AircraftInfo.DrawnPart) i$.next();
        }

        i$ = info.rotorList.iterator();

        Iterator i$1;
        while (i$.hasNext()) {
            MCP_PlaneInfo.Rotor w1 = (MCP_PlaneInfo.Rotor) i$.next();
            w1.model = this.loadPartModel("planes", info.name, info.model, w1.modelName);

            MCP_PlaneInfo.Blade p;
            for (i$1 = w1.blades.iterator(); i$1.hasNext(); p.model = this.loadPartModel("planes", info.name, info.model, p.modelName)) {
                p = (MCP_PlaneInfo.Blade) i$1.next();
            }
        }

        i$ = info.wingList.iterator();

        while (i$.hasNext()) {
            MCP_PlaneInfo.Wing w2 = (MCP_PlaneInfo.Wing) i$.next();
            w2.model = this.loadPartModel("planes", info.name, info.model, w2.modelName);
            MCP_PlaneInfo.Pylon p1;
            if (w2.pylonList != null) {
                for (i$1 = w2.pylonList.iterator(); i$1.hasNext(); p1.model = this.loadPartModel("planes", info.name, info.model, p1.modelName)) {
                    p1 = (MCP_PlaneInfo.Pylon) i$1.next();
                }
            }
        }

        this.registerCommonPart("planes", info);
        MCH_ModelManager.setForceReloadMode(false);
    }

    public void registerModelsVehicle(String name, boolean reload) {
        if (reload) {
            MCH_RenderAircraft.clearModelDisplayListCache();
        }
        MCH_ModelManager.setForceReloadMode(reload);
        MCH_VehicleInfo info = (MCH_VehicleInfo) MCH_VehicleInfoManager.map.get(name);
        info.model = MCH_ModelManager.load("vehicles", info.name);
        Iterator i$ = info.partList.iterator();

        while (i$.hasNext()) {
            MCH_VehicleInfo.VPart vp = (MCH_VehicleInfo.VPart) i$.next();
            vp.model = this.loadPartModel("vehicles", info.name, info.model, vp.modelName);
            if (vp.child != null) {
                this.registerVCPModels(info, vp);
            }
        }

        this.registerCommonPart("vehicles", info);
        MCH_ModelManager.setForceReloadMode(false);
    }

    @Override
    public void spawnShipWake(MCH_EntityShip ship) {
        double dx = ship.posX - ship.prevPosX;
        double dz = ship.posZ - ship.prevPosZ;
        // At low speeds tracker position packets can skip ticks while velocity is still current.
        if (dx == 0.0D && dz == 0.0D && ship.getSpeedKnots() > 0) {
            dx = ship.motionX;
            dz = ship.motionZ;
        }
        double speedSq = dx * dx + dz * dz;
        Entity viewer = Minecraft.getMinecraft().renderViewEntity;
        if (speedSq <= 0.0D || speedSq > 4.0D || viewer == null || viewer.getDistanceSqToEntity(ship) > 96.0D * 96.0D) return;
        for (Object entry : ship.getAcInfo().particleSplashs) {
            MCH_AircraftInfo.ParticleSplash splash = (MCH_AircraftInfo.ParticleSplash) entry;
            Vec3 p = ship.getTransformedPosition(splash.pos);
            // Splash points can bob above the surface. Follow the waterline, including flowing water.
            int x = MathHelper.floor_double(p.xCoord);
            int z = MathHelper.floor_double(p.zCoord);
            int base = MathHelper.floor_double(p.yCoord + ship.getAcInfo().floatOffset);
            if (!ship.worldObj.blockExists(x, base, z)) continue;
            int y = base + 1;
            while (y >= base - 1 && ship.worldObj.getBlock(x, y, z).getMaterial() == Material.air) y--;
            if (y < base - 1 || ship.worldObj.getBlock(x, y, z).getMaterial() != Material.water) continue;
            for (int i = 0; i < splash.num; i++) {
                MCH_ParticleParam foam = new MCH_ParticleParam(ship.worldObj, "smoke",
                    p.xCoord + (ship.worldObj.rand.nextFloat() - 0.5D) * 0.35D, y + 1.02D,
                    p.zCoord + (ship.worldObj.rand.nextFloat() - 0.5D) * 0.35D,
                    -dx * splash.acceleration, splash.motionY, -dz * splash.acceleration,
                    splash.size * (float) Math.min(1.0D, 0.3D + speedSq));
                foam.setColor(0.72F, 0.85F, 0.95F, 1.0F);
                foam.age = splash.age;
                foam.gravity = splash.gravity;
                MCH_ParticlesUtil.spawnParticle(foam);
            }
        }
    }

    @Override
    public void registerModelsShip(String name, boolean reload) {
        if (reload) MCH_RenderAircraft.clearModelDisplayListCache();
        MCH_ModelManager.setForceReloadMode(reload);
        try {
            MCH_ShipInfo info = MCH_ShipInfoManager.get(name);
            info.model = MCH_ModelManager.load(info.getDirectoryName(), info.name);
            registerCommonPart(info.getDirectoryName(), info);
        } finally {
            MCH_ModelManager.setForceReloadMode(false);
        }
    }

    public void registerModelsTank(String name, boolean reload) {
        if (reload) {
            MCH_RenderAircraft.clearModelDisplayListCache();
        }
        MCH_ModelManager.setForceReloadMode(reload);
        MCH_TankInfo info = (MCH_TankInfo) MCH_TankInfoManager.map.get(name);
        info.model = MCH_ModelManager.load("tanks", info.name);
        this.registerCommonPart("tanks", info);
        MCH_ModelManager.setForceReloadMode(false);
    }

    public MCH_BulletModel loadBulletModel(String name) {
        IModelCustom m = MCH_ModelManager.load("bullets", name);
        return m != null ? new MCH_BulletModel(name, m) : null;
    }

    private IModelCustom loadPartModel(String path, String name, IModelCustom body, String part) {
        return body instanceof W_ModelCustom && ((W_ModelCustom) body).containsPart("$" + part) ? null : MCH_ModelManager.load(path, name + "_" + part);
    }

    private void registerCommonPart(String path, MCH_AircraftInfo info) {
        Iterator i$;
        MCH_AircraftInfo.Hatch c;
        for (i$ = info.hatchList.iterator(); i$.hasNext(); c.model = this.loadPartModel(path, info.name, info.model, c.modelName)) {
            c = (MCH_AircraftInfo.Hatch) i$.next();
        }

        MCH_AircraftInfo.Camera c1;
        for (i$ = info.cameraList.iterator(); i$.hasNext(); c1.model = this.loadPartModel(path, info.name, info.model, c1.modelName)) {
            c1 = (MCH_AircraftInfo.Camera) i$.next();
        }

        MCH_AircraftInfo.Throttle c2;
        for (i$ = info.partThrottle.iterator(); i$.hasNext(); c2.model = this.loadPartModel(path, info.name, info.model, c2.modelName)) {
            c2 = (MCH_AircraftInfo.Throttle) i$.next();
        }

        MCH_AircraftInfo.RotPart c3;
        for (i$ = info.partRotPart.iterator(); i$.hasNext(); c3.model = this.loadPartModel(path, info.name, info.model, c3.modelName)) {
            c3 = (MCH_AircraftInfo.RotPart) i$.next();
        }

        i$ = info.partWeapon.iterator();

        while (i$.hasNext()) {
            MCH_AircraftInfo.PartWeapon c4 = (MCH_AircraftInfo.PartWeapon) i$.next();
            c4.model = this.loadPartModel(path, info.name, info.model, c4.modelName);

            MCH_AircraftInfo.PartWeaponChild wc;
            for (Iterator i$1 = c4.child.iterator(); i$1.hasNext(); wc.model = this.loadPartModel(path, info.name, info.model, wc.modelName)) {
                wc = (MCH_AircraftInfo.PartWeaponChild) i$1.next();
            }
        }

        MCH_AircraftInfo.Canopy c5;
        for (i$ = info.canopyList.iterator(); i$.hasNext(); c5.model = this.loadPartModel(path, info.name, info.model, c5.modelName)) {
            c5 = (MCH_AircraftInfo.Canopy) i$.next();
        }

        MCH_AircraftInfo.LandingGear c6;
        for (i$ = info.landingGear.iterator(); i$.hasNext(); c6.model = this.loadPartModel(path, info.name, info.model, c6.modelName)) {
            c6 = (MCH_AircraftInfo.LandingGear) i$.next();
        }

        MCH_AircraftInfo.WeaponBay c7;
        for (i$ = info.partWeaponBay.iterator(); i$.hasNext(); c7.model = this.loadPartModel(path, info.name, info.model, c7.modelName)) {
            c7 = (MCH_AircraftInfo.WeaponBay) i$.next();
        }

        for (i$ = info.partTurretWeaponBay.iterator(); i$.hasNext(); c7.model = this.loadPartModel(path, info.name, info.model, c7.modelName)) {
            c7 = (MCH_AircraftInfo.WeaponBay) i$.next();
        }

        MCH_AircraftInfo.CrawlerTrack c8;
        for (i$ = info.partCrawlerTrack.iterator(); i$.hasNext(); c8.model = this.loadPartModel(path, info.name, info.model, c8.modelName)) {
            c8 = (MCH_AircraftInfo.CrawlerTrack) i$.next();
        }

        MCH_AircraftInfo.TrackRoller c9;
        for (i$ = info.partTrackRoller.iterator(); i$.hasNext(); c9.model = this.loadPartModel(path, info.name, info.model, c9.modelName)) {
            c9 = (MCH_AircraftInfo.TrackRoller) i$.next();
        }

        MCH_AircraftInfo.PartWheel c10;
        for (i$ = info.partWheel.iterator(); i$.hasNext(); c10.model = this.loadPartModel(path, info.name, info.model, c10.modelName)) {
            c10 = (MCH_AircraftInfo.PartWheel) i$.next();
        }

        for (i$ = info.partSteeringWheel.iterator(); i$.hasNext(); c10.model = this.loadPartModel(path, info.name, info.model, c10.modelName)) {
            c10 = (MCH_AircraftInfo.PartWheel) i$.next();
        }

    }

    private void registerVCPModels(MCH_VehicleInfo info, MCH_VehicleInfo.VPart vp) {
        Iterator i$ = vp.child.iterator();

        while (i$.hasNext()) {
            MCH_VehicleInfo.VPart vcp = (MCH_VehicleInfo.VPart) i$.next();
            vcp.model = this.loadPartModel("vehicles", info.name, info.model, vcp.modelName);
            if (vcp.child != null) {
                this.registerVCPModels(info, vcp);
            }
        }

    }

    public void registerClientTick() {
        Minecraft mc = Minecraft.getMinecraft();
        MCH_ClientCommonTickHandler.instance = new MCH_ClientCommonTickHandler(mc, MCH_MOD.config);
        W_TickRegistry.registerTickHandler(MCH_ClientCommonTickHandler.instance, Side.CLIENT);
    }

    public boolean isRemote() {
        return true;
    }

    public String side() {
        return "Client";
    }

    public MCH_SoundUpdater CreateSoundUpdater(MCH_EntityAircraft aircraft) {
        return aircraft != null && aircraft.worldObj.isRemote ? new MCH_SoundUpdater(Minecraft.getMinecraft(), aircraft, Minecraft.getMinecraft().thePlayer) : null;
    }

    public void registerSounds() {
        W_McClient.addSound("alert.ogg");
        W_McClient.addSound("irlock.ogg");
        W_McClient.addSound("locked.ogg");
        W_McClient.addSound("gltd.ogg");
        W_McClient.addSound("zoom.ogg");
        W_McClient.addSound("ng.ogg");
        W_McClient.addSound("a-10_snd.ogg");
        W_McClient.addSound("gau-8_snd.ogg");
        W_McClient.addSound("hit.ogg");
        W_McClient.addSound("helidmg.ogg");
        W_McClient.addSound("heli.ogg");
        W_McClient.addSound("plane.ogg");
        W_McClient.addSound("plane_cc.ogg");
        W_McClient.addSound("plane_cv.ogg");
        W_McClient.addSound("chain.ogg");
        W_McClient.addSound("chain_ct.ogg");
        W_McClient.addSound("eject_seat.ogg");
        W_McClient.addSound("fim92_snd.ogg");
        W_McClient.addSound("fim92_reload.ogg");
        W_McClient.addSound("lockon.ogg");
        for (Object obj : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo info = (MCH_WeaponInfo) obj;
            W_McClient.addSound(info.soundFileName + ".ogg");
        }
        for (Object obj : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo info = (MCH_WeaponInfo) obj;
            W_McClient.addSound(info.weaponSwitchSound + ".ogg");
        }
        for (Object obj : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo info = (MCH_WeaponInfo) obj;
            W_McClient.addSound(info.hitSound + ".ogg");
        }
        for (Object obj : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo info = (MCH_WeaponInfo) obj;
            W_McClient.addSound(info.railgunSound + ".ogg");
        }
        for (Object obj : MCH_WeaponInfoManager.getValues()) {
            MCH_WeaponInfo info = (MCH_WeaponInfo) obj;
            W_McClient.addSound(info.hitSoundIron + ".ogg");
        }
        for (MCH_LightWeaponInfo info : MCH_LightWeaponInfoManager.getValues()) {
            if (info.soundReload != null && !info.soundReload.isEmpty()) {
                W_McClient.addSound(info.soundReload + ".ogg");
            }
            if (info.soundFire != null && !info.soundFire.isEmpty()) {
                W_McClient.addSound(info.soundFire + ".ogg");
            }
        }

        Iterator i$ = MCP_PlaneInfoManager.map.values().iterator();

        while (i$.hasNext()) {
            MCP_PlaneInfo info1 = (MCP_PlaneInfo) i$.next();
            if (!info1.soundMove.isEmpty()) {
                W_McClient.addSound(info1.soundMove + ".ogg");
            }
        }

        i$ = MCH_HeliInfoManager.map.values().iterator();

        while (i$.hasNext()) {
            MCH_HeliInfo info2 = (MCH_HeliInfo) i$.next();
            if (!info2.soundMove.isEmpty()) {
                W_McClient.addSound(info2.soundMove + ".ogg");
            }
        }

        i$ = MCH_TankInfoManager.map.values().iterator();

        while (i$.hasNext()) {
            MCH_TankInfo info3 = (MCH_TankInfo) i$.next();
            if (!info3.soundMove.isEmpty()) {
                W_McClient.addSound(info3.soundMove + ".ogg");
            }
        }

        i$ = MCH_VehicleInfoManager.map.values().iterator();

        while (i$.hasNext()) {
            MCH_VehicleInfo info4 = (MCH_VehicleInfo) i$.next();
            if (!info4.soundMove.isEmpty()) {
                W_McClient.addSound(info4.soundMove + ".ogg");
            }
        }

        for (MCH_ShipInfo ship : MCH_ShipInfoManager.map.values()) {
            if (!ship.soundMove.isEmpty()) W_McClient.addSound(ship.soundMove + ".ogg");
        }
    }

    public MCH_Config loadConfig(String fileName) {
        super.lastConfigFileName = fileName;
        MCH_Config config = new MCH_Config(Minecraft.getMinecraft().mcDataDir.getPath(), "/" + fileName);
        config.load();
        config.write();
        return config;
    }

    public MCH_Config reconfig() {
        MCH_Lib.DbgLog(false, "MCH_ClientProxy.reconfig()");
        MCH_Config config = this.loadConfig(super.lastConfigFileName);
        MCH_ClientCommonTickHandler.instance.updatekeybind(config);
        return config;
    }

    public Entity getClientPlayer() {
        return Minecraft.getMinecraft().thePlayer;
    }

    public void init() {
        // Run LaunchWrapper's sound class transformations during client loading.
        preloadSoundClass(MCH_SoundUpdater.class);
        preloadSoundClass(W_Sound.class);
        MinecraftForge.EVENT_BUS.register(new MCH_ParticlesUtil());
        MinecraftForge.EVENT_BUS.register(new MCH_ClientEventHook());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderBVRLockBox());
        MCH_RenderFarVehicle farVehicles = new MCH_RenderFarVehicle();
        MinecraftForge.EVENT_BUS.register(farVehicles);
        FMLCommonHandler.instance().bus().register(farVehicles);
        MinecraftForge.EVENT_BUS.register(new MCH_RenderRWR());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderMortarRadar());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderLaser());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderDamageIndicator());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderGPSPosition());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderCCIP());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderLeadCircle());
        MinecraftForge.EVENT_BUS.register(new MCH_RenderIRSeeker());
    }

    private static void preloadSoundClass(Class<?> type) {
        try {
            Class.forName(type.getName(), true, type.getClassLoader());
        } catch (ClassNotFoundException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public void setCreativeDigDelay(int n) {
        W_Reflection.setCreativeDigSpeed(n);
    }

    public boolean isFirstPerson() {
        return Minecraft.getMinecraft().gameSettings.thirdPersonView == 0;
    }

    public int getNewRenderType() {
        return RenderingRegistry.getNextAvailableRenderId();
    }

    public boolean isSinglePlayer() {
        return Minecraft.getMinecraft().isSingleplayer();
    }

    public void readClientModList() {
        try {
            Minecraft e = Minecraft.getMinecraft();
            MCH_MultiplayClient.readModList(e.getSession().getPlayerID());
        } catch (Exception var2) {
            var2.printStackTrace();
        }

    }

    public void printChatMessage(IChatComponent chat, int showTime, int pos) {
        ((MCH_GuiTitle) MCH_ClientCommonTickHandler.instance.gui_Title).setupTitle(chat, showTime, pos);
    }

    public void hitBullet() {
        MCH_ClientCommonTickHandler.instance.gui_Common.hitBullet();
    }

    public void clientLocked() {
        MCH_ClientCommonTickHandler.isLocked = true;
    }
}
