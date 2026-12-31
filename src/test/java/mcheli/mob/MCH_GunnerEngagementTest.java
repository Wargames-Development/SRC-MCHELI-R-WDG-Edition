package mcheli.mob;

import com.mojang.authlib.GameProfile;
import cpw.mods.fml.common.event.FMLMissingMappingsEvent;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.weapon.MCH_WeaponParam;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;
import org.objectweb.asm.*;

import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.*;

/** Runs the real constructors, NBT and AA update with only Forge bootstrap/transport replaced. */
public class MCH_GunnerEngagementTest {
    @Test public void highRateCiwsUsesRealRoundsAmmoHeatAndCollisionCheckedLaunchPhases() throws Exception {
        for (int rounds : new int[]{4, 8}) {
            String name = rounds == 4 ? "ac_cram_m61a1" : "ac_hpj1130_30mm";
            Fixture f = new Fixture(name, "0,3,0.5,0,0,true,1,0,-360,360,-80,25");
            Object oldSet = f.call(f.turret, "getCurrentWeapon", new Class[]{Entity.class}, f.gunner);
            Object info = f.call(oldSet, "getInfo", new Class[0]);
            for (String[] setting : new String[][]{{"delay", "1"}, {"RoundsPerShot", String.valueOf(rounds)},
                {"round", "1000"}, {"maxammo", "1000"}, {"heatcount", "1"}, {"maxheatcount", "4000"},
                {"gravity", "0"}, {"accuracy", "0"}, {"FMURTracerGlow", "true"}}) f.load(info, setting[0], setting[1]);
            f.call(info, "checkData", new Class[0]);
            Object gun = f.type("mcheli.weapon.MCH_WeaponCreator").getMethod("createWeapon", World.class, String.class,
                Vec3.class, float.class, float.class, f.type("mcheli.weapon.MCH_IEntityLockChecker"), boolean.class)
                .invoke(null, f.world, name, Vec3.createVectorHelper(0, 0, 0), 0F, 0F, null, true);
            f.field(f.world, "isRemote").setBoolean(f.world, true);
            Object clientGun = f.type("mcheli.weapon.MCH_WeaponCreator").getMethod("createWeapon", World.class, String.class,
                Vec3.class, float.class, float.class, f.type("mcheli.weapon.MCH_IEntityLockChecker"), boolean.class)
                .invoke(null, f.world, name, Vec3.createVectorHelper(0, 0, 0), 0F, 0F, null, true);
            assertEquals("Player prediction must request one trigger per tick", 1, f.integer(clientGun, "interval"));
            f.field(f.world, "isRemote").setBoolean(f.world, false);
            f.field(gun, "canPlaySound").setBoolean(gun, false);
            Object ws = f.type("mcheli.weapon.MCH_WeaponSet").getConstructor(f.type("mcheli.weapon.MCH_WeaponBase")).newInstance(gun);
            f.call(ws, "setAmmoNum", new Class[]{int.class}, 1000);
            Object sets = java.lang.reflect.Array.newInstance(ws.getClass(), 1);
            java.lang.reflect.Array.set(sets, 0, ws);
            f.field(f.turret, "weapons").set(f.turret, sets);
            for (int tick = 0; tick < 20; ++tick) {
                if (tick > 0) f.call(ws, "update", new Class[]{Entity.class, boolean.class, boolean.class}, f.turret, true, false);
                Object intent = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
                f.field(intent, "user").set(intent, f.gunner);
                f.field(intent, "entity").set(intent, f.turret);
                f.call(intent, "setPosition", new Class[]{double.class, double.class, double.class}, 0D, 64D, 0D);
                assertTrue((Boolean) f.call(ws, "canUse", new Class[0]));
                assertTrue((Boolean) f.call(ws, "use", new Class[]{intent.getClass()}, intent));
                assertEquals(rounds, f.integer(intent, "roundsFired"));
                assertFalse("Server cooldown still blocks another trigger", (Boolean) f.call(ws, "canUse", new Class[0]));
            }
            assertEquals("Real rounds per second", rounds * 20, f.world.spawned.size());
            assertEquals(1000 - rounds * 20, f.call(ws, "getAmmoNum", new Class[0]));
            assertEquals(rounds * 20 * 2 - 19, f.integer(ws, "currentHeat"));
            for (int i = 0; i < rounds; ++i) {
                Entity bullet = f.world.spawned.get(i);
                assertEquals("mcheli.weapon.MCH_EntityBullet", bullet.getClass().getName());
                double z = bullet.posZ;
                double factor = ((Number) f.value(bullet, "accelerationFactor")).doubleValue();
                double speed = bullet.motionZ * factor;
                double fraction = (Math.floorMod(bullet.getEntityId(), rounds) + 1) / (double) rounds;
                f.call(bullet, "onUpdate", new Class[0]);
                assertEquals("First movement is phased without skipping collision", speed * fraction, bullet.posZ - z, 0.00001D);
                assertEquals(factor, ((Number) f.value(bullet, "accelerationFactor")).doubleValue(), 0D);
                z = bullet.posZ;
                f.call(bullet, "onUpdate", new Class[0]);
                assertEquals("Later movement retains full projectile speed", speed, bullet.posZ - z, 0.00001D);
            }
            f.call(ws, "update", new Class[]{Entity.class, boolean.class, boolean.class}, f.turret, true, false);
            f.call(ws, "setAmmoNum", new Class[]{int.class}, 2);
            f.call(ws, "setRestAllAmmoNum", new Class[]{int.class}, 50);
            Object last = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
            f.field(last, "user").set(last, f.gunner); f.field(last, "entity").set(last, f.turret);
            int before = f.world.spawned.size();
            assertTrue((Boolean) f.call(ws, "use", new Class[]{last.getClass()}, last));
            assertEquals("A partial belt cannot spawn free rounds", before + 2, f.world.spawned.size());
            assertEquals(0, f.call(ws, "getAmmoNum", new Class[0]));
            int reloadTicks = f.integer(ws, "countReloadWait");
            assertEquals(f.integer(info, "reloadTime"), reloadTicks);
            for (int tick = 0; tick < reloadTicks; ++tick) {
                assertFalse((Boolean) f.call(ws, "canUse", new Class[0]));
                f.call(ws, "update", new Class[]{Entity.class, boolean.class, boolean.class}, f.turret, true, false);
            }
            assertEquals(50, f.call(ws, "getAmmoNum", new Class[0]));
            assertEquals(0, f.call(ws, "getRestAllAmmoNum", new Class[0]));
            f.call(ws, "setAmmoNum", new Class[]{int.class}, 100);
            f.world.rejectProjectileSpawns = true;
            last = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
            f.field(last, "user").set(last, f.gunner); f.field(last, "entity").set(last, f.turret);
            assertFalse((Boolean) f.call(ws, "use", new Class[]{last.getClass()}, last));
            assertEquals(100, f.call(ws, "getAmmoNum", new Class[0]));
        }
    }

    @Test public void installedFmurMountedGunMappingsLoadThroughTheWeaponManager() throws Exception {
        String root = System.getProperty("mcheli.test.minecraftRoot");
        org.junit.Assume.assumeNotNull(root);
        Fixture f = new Fixture(0);
        Class<?> manager = f.type("mcheli.weapon.MCH_WeaponInfoManager");
        java.nio.file.Path weapons = java.nio.file.Paths.get(root,
            "mods/MCHELI-R-WDG-Edition-1.1.8_X194/assets/mcheli/weapons");
        assertTrue((Boolean) manager.getMethod("load", String.class).invoke(null, weapons.toString()));
        int count = 0;
        int ciwsGlow = 0;
        for (Object info : (java.util.Collection) manager.getMethod("getValues").invoke(null)) {
            if ((Boolean) f.value(info, "fmurTracerGlow")) {
                String name = (String) f.value(info, "name");
                assertTrue(name.equals("ac_cram_m61a1") || name.equals("ac_hpj1130_30mm"));
                assertEquals("", f.value(info, "fmurBullet"));
                assertEquals(name.equals("ac_cram_m61a1") ? 4 : 8, f.integer(info, "roundsPerShot"));
                assertEquals(1, f.integer(info, "delay"));
                assertEquals(name.equals("ac_cram_m61a1") ? 22 : 28, f.integer(info, "timeFuse"));
                assertEquals(name.equals("ac_cram_m61a1") ? 1.0F : 1.25F,
                    ((Number) f.value(info, "fmurTracerScale")).floatValue(), 0F);
                ++ciwsGlow;
            }
            String bullet = (String) f.value(info, "fmurBullet");
            if (bullet.isEmpty()) continue;
            assertTrue(bullet.equals("50calammo") || bullet.equals("762x51100rdbox"));
            assertEquals(bullet + "Tracer", f.value(info, "fmurTracerBullet"));
            assertEquals(1, f.integer(info, "fmurTracerInterval"));
            assertEquals(bullet.equals("50calammo") ? 1F : ((Number) f.value(info, "power")).floatValue(),
                ((Number) f.value(info, "fmurBulletDamage")).floatValue(), 0F);
            ++count;
        }
        assertEquals(16, count);
        assertEquals("Only the two requested CIWS weapons opt in", 2, ciwsGlow);
        for (String nativeGun : new String[]{"ac_cram_m61a1", "ac_hpj1130_30mm", "ac_a10_gau8"}) {
            assertEquals("", f.value(manager.getMethod("get", String.class).invoke(null, nativeGun), "fmurBullet"));
        }
    }

    @Test public void fmurMountedGunsSpawnOneRealBulletAtTheMuzzleAndFailWithoutAmmo() throws Exception {
        org.junit.Assume.assumeNotNull(System.getProperty("mcheli.test.fmurClasses"));
        Fixture f = new Fixture(0);
        Class<?> bulletType = f.type("com.flansmod.common.guns.type.BulletType");
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        Object ammo = ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(bulletType);
        f.field(ammo, "shortName").set(ammo, "mounted_test_ammo");
        f.field(ammo, "hitBoxSize").setFloat(ammo, 0.1F);
        ((List) bulletType.getField("bullets").get(null)).add(ammo);
        Object tracerAmmo = ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(bulletType);
        f.field(tracerAmmo, "shortName").set(tracerAmmo, "mounted_red_tracer");
        f.field(tracerAmmo, "hitBoxSize").setFloat(tracerAmmo, 0.1F);
        f.field(tracerAmmo, "tracer").setBoolean(tracerAmmo, true);
        ((List) bulletType.getField("bullets").get(null)).add(tracerAmmo);
        for (String kind : new String[]{"machinegun1", "machinegun2"}) {
            Object info = f.type("mcheli.weapon.MCH_WeaponInfo").getConstructor(String.class).newInstance("mounted_test");
            f.load(info, "type", kind);
            f.load(info, "fmurbullet", "mounted_test_ammo");
            f.load(info, "fmurbulletdamage", "5");
            f.load(info, "acceleration", "15");
            Object gun = f.type("mcheli.weapon.MCH_Weapon" + (kind.endsWith("1") ? "MachineGun1" : "MachineGun2"))
                .getConstructor(World.class, Vec3.class, float.class, float.class, String.class, info.getClass())
                .newInstance(f.world, Vec3.createVectorHelper(0, 0, 0), 0F, 0F, "mounted_test", info);
            f.field(gun, "acceleration").setFloat(gun, 15);
            f.field(gun, "canPlaySound").setBoolean(gun, false);
            Object intent = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
            f.field(intent, "entity").set(intent, f.turret);
            f.field(intent, "user").set(intent, f.gunner);
            f.call(intent, "setPosAndRot", new Class[]{double.class, double.class, double.class, float.class, float.class},
                3D, 66D, 7D, 90F, 0F);
            int before = f.world.spawned.size();
            assertTrue((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
            assertEquals(before + 1, f.world.spawned.size());
            Entity bullet = f.world.spawned.get(before);
            assertEquals("com.flansmod.common.guns.EntityBullet", bullet.getClass().getName());
            assertSame(ammo, f.value(bullet, "type"));
            assertSame(f.gunner, f.value(bullet, "owner"));
            assertEquals(5F, ((Number) f.value(bullet, "damage")).floatValue(), 0F);
            assertEquals(3D, bullet.posX, 0D);
            assertEquals(66D, bullet.posY, 0D);
            assertEquals(7D, bullet.posZ, 0D);
            assertEquals(-15D, bullet.motionX, 0.001D);
            Object handler = f.type("mcheli.MCH_FMURUtil$MountedBulletHandler").newInstance();
            Class<?> eventType = f.type("com.flansmod.common.eventhandlers.BulletHitEvent");
            Class<?> hitType = f.type("com.flansmod.common.guns.raytracing.BulletHit");
            for (Entity hit : new Entity[]{(Entity) f.turret, (Entity) f.gunner, f.aircraft("wge_t2", 30, 64, 0)}) {
                Object intersection = f.type("com.flansmod.common.guns.raytracing.EntityHit")
                    .getConstructor(Entity.class, float.class).newInstance(hit, 0.1F);
                Object event = eventType.getConstructor(bullet.getClass(), hitType).newInstance(bullet, intersection);
                f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                assertEquals(hit == f.turret || hit == f.gunner,
                    f.call(event, "isCanceled", new Class[0]));
            }
            bullet.getEntityData().removeTag("MCHRMountedAircraft");
            Object ownHit = f.type("com.flansmod.common.guns.raytracing.EntityHit")
                .getConstructor(Entity.class, float.class).newInstance(f.turret, 0.1F);
            Object ordinaryEvent = eventType.getConstructor(bullet.getClass(), hitType).newInstance(bullet, ownHit);
            f.call(handler, "onBulletHit", new Class[]{eventType}, ordinaryEvent);
            assertFalse("Unmarked FMUR bullets keep server behavior", (Boolean) f.call(ordinaryEvent, "isCanceled", new Class[0]));
            Field remote = World.class.getField("isRemote");
            remote.setAccessible(true);
            remote.setBoolean(f.world, true);
            Object clientEvent = eventType.getConstructor(bullet.getClass(), hitType).newInstance(bullet, ownHit);
            f.call(handler, "onBulletHit", new Class[]{eventType}, clientEvent);
            assertTrue("Client prediction must not consume the shot against its own hull",
                (Boolean) f.call(clientEvent, "isCanceled", new Class[0]));
            Field proxy = f.type("mcheli.MCH_MOD").getField("proxy");
            Object commonProxy = proxy.get(null);
            proxy.set(null, f.type("mcheli.MCH_ClientProxy").newInstance());
            sun.misc.Unsafe allocator = (sun.misc.Unsafe) singleton.get(null);
            Object camera = allocator.allocateInstance(f.type("mcheli.MCH_ViewEntityDummy"));
            Class<?> boxType = f.type("com.flansmod.common.guns.raytracing.PlayerHitbox");
            Class<?> playerHit = f.type("com.flansmod.common.guns.raytracing.PlayerBulletHit");
            f.field(bullet, "owner").set(bullet, null);
            for (Object player : new Object[]{camera, TestPlayer.create(f.world)}) {
                Object box = allocator.allocateInstance(boxType);
                boxType.getField("player").set(box, player);
                Object hit = playerHit.getConstructor(boxType, float.class).newInstance(box, 0.01F);
                Object event = eventType.getConstructor(bullet.getClass(), hitType).newInstance(bullet, hit);
                f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                assertEquals("Only the camera is ignored before owner sync", player == camera,
                    f.call(event, "isCanceled", new Class[0]));
                remote.setBoolean(f.world, false);
                Object serverEvent = eventType.getConstructor(bullet.getClass(), hitType).newInstance(bullet, hit);
                f.call(handler, "onBulletHit", new Class[]{eventType}, serverEvent);
                assertFalse("Integrated server must bypass the camera filter",
                    (Boolean) f.call(serverEvent, "isCanceled", new Class[0]));
                remote.setBoolean(f.world, true);
            }
            proxy.set(null, commonProxy);
            f.field(bullet, "owner").set(bullet, f.gunner);
            remote.setBoolean(f.world, false);
            f.load(info, "fmurbullet", "missing_ammo");
            assertFalse((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
            assertEquals(before + 1, f.world.spawned.size());
            f.load(info, "fmurbullet", "mounted_test_ammo");
            f.load(info, "fmurtracerbullet", "mounted_red_tracer");
            f.load(info, "fmurtracerinterval", "5");
            for (int shot = 1; shot <= 10; ++shot) {
                int spawned = f.world.spawned.size();
                if (shot == 5) {
                    f.load(info, "fmurtracerbullet", "missing_tracer");
                    assertFalse((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
                    assertEquals(4, f.integer(gun, "fmurShotsSinceTracer"));
                    f.load(info, "fmurtracerbullet", "mounted_red_tracer");
                    f.world.rejectProjectileSpawns = true;
                    assertFalse((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
                    assertEquals(4, f.integer(gun, "fmurShotsSinceTracer"));
                    f.world.rejectProjectileSpawns = false;
                }
                assertTrue((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
                assertEquals(spawned + 1, f.world.spawned.size());
                Entity round = f.world.spawned.get(spawned);
                assertSame("Only shots 5 and 10 are tracers", shot % 5 == 0 ? tracerAmmo : ammo, f.value(round, "type"));
                assertEquals(5F, ((Number) f.value(round, "damage")).floatValue(), 0F);
            }
            assertFalse("Do not mutate the shared ordinary ammo definition", (Boolean) f.value(ammo, "tracer"));
            f.load(info, "fmurtracerinterval", "1");
            for (int shot = 0; shot < 6; ++shot) {
                int beforeTracer = f.world.spawned.size();
                assertTrue((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
                assertSame("Interval 1 makes every round a tracer", tracerAmmo, f.value(f.world.spawned.get(beforeTracer), "type"));
            }
            f.load(info, "bulletdecay", "Segmented, 125, 0.9, 290, 0.05, 325, 0");
            Field registry = f.type("mcheli.weapon.MCH_WeaponInfoManager").getDeclaredField("map");
            registry.setAccessible(true);
            ((Map) registry.get(null)).put("mounted_test", info);
            Entity helicopter = f.aircraft("wge_t1", 0, 64, 0);
            Object intersection = f.type("com.flansmod.common.guns.raytracing.EntityHit")
                .getConstructor(Entity.class, float.class).newInstance(f.aircraft("wge_t2", 0, 64, 0), 0.5F);
            Entity ship = (Entity) f.type("mcheli.ship.MCH_EntityShip").getConstructor(World.class).newInstance(f.world);
            for (Object mount : new Object[]{f.turret, helicopter, ship}) {
                f.field(intent, "entity").set(intent, mount);
                for (String interval : new String[]{"0", "1"}) {
                    f.load(info, "fmurtracerinterval", interval);
                    assertTrue((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
                    Entity round = f.world.spawned.get(f.world.spawned.size() - 1);
                    Object event = eventType.getConstructor(round.getClass(), hitType).newInstance(round, intersection);
                    Field damage = f.field(round, "damage");
                    round.motionX = -10;
                    round.posX = 3 - 100;
                    f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                    assertEquals(5F, damage.getFloat(round), 0F);
                    round.posX = 3 - 290;
                    f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                    assertEquals(mount == f.turret ? 5F : 0.25F, damage.getFloat(round), 0.0001F);
                    damage.setFloat(round, damage.getFloat(round) * 0.5F);
                    f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                    assertEquals(mount == f.turret ? 2.5F : 0.125F, damage.getFloat(round), 0.0001F);
                    round.posX = 3 - 330;
                    f.call(handler, "onBulletHit", new Class[]{eventType}, event);
                    assertEquals(mount == f.turret ? 2.5F : 0F, damage.getFloat(round), 0F);
                }
            }
        }
    }

    @Test public void vehicleRejectsBareAndHeldMeleeBeforeDamageOrAttribution() throws Exception {
        Fixture f = new Fixture(0);
        Entity vehicle = (Entity) f.turret;
        Object info = f.call(vehicle, "getAcInfo", new Class[0]);
        f.load(info, "survivalpickup", "false");
        TestPlayer player = TestPlayer.create(f.world);
        Object before = f.call(vehicle, "getDamageTaken", new Class[0]);
        assertFalse(vehicle.attackEntityFrom(DamageSource.causePlayerDamage(player), 1));
        player.held = new ItemStack(new Item());
        assertFalse(vehicle.attackEntityFrom(DamageSource.causePlayerDamage(player), 1000));
        assertFalse(vehicle.attackEntityFrom(new net.minecraft.util.EntityDamageSource("melee", player), 1000));
        assertEquals(before, f.call(vehicle, "getDamageTaken", new Class[0]));
        assertFalse(vehicle.isDead);
        assertNull(f.value(vehicle, "lastAttackedEntity"));
    }

    @Test public void playerProjectilesAndExplosionsAreNotMelee() throws Exception {
        Fixture f = new Fixture(0);
        TestPlayer player = TestPlayer.create(f.world);
        Method direct = f.type("mcheli.aircraft.MCH_EntityAircraft").getDeclaredMethod("isDirectPlayerStrike", DamageSource.class);
        direct.setAccessible(true);
        assertEquals(false, direct.invoke(null, DamageSource.causeThrownDamage((Entity) f.gunner, player)));
        assertEquals(false, direct.invoke(null, new net.minecraft.util.EntityDamageSource("explosion.player", player).setExplosion()));
        assertEquals(false, direct.invoke(null, new net.minecraft.util.EntityDamageSource("bullet", player).setProjectile()));
    }

    @Test public void staleServerFlagDoesNotDelayTheFourthTickFlareRelease() throws Exception {
        Fixture f = new Fixture(0);
        Object ac = f.turret;
        Class[] none = new Class[0];
        Object info = f.call(ac, "getAcInfo", none);
        f.load(info, "flaretype", "1");
        f.load(info, "haschaff", "true");
        f.load(info, "flarereleasecooldown", "4");
        f.load(info, "chaffreleasecooldown", "4");
        f.call(ac, "setCountermeasureStateClient", new Class[]{int.class, int.class}, 5, 5);
        f.world.isRemote = true;
        f.call(ac, "setCommonStatus", new Class[]{int.class, boolean.class, boolean.class}, 0, true, true);
        Object flare = f.value(ac, "flareDv");
        Object chaff = f.value(ac, "chaff");
        f.field(flare, "flareType").setInt(flare, 1);
        f.field(flare, "tick").setInt(flare, f.integer(info, "flareReleaseCooldown"));
        f.field(chaff, "tick").setInt(chaff, f.integer(info, "chaffReleaseCooldown"));
        for (int tick = 1; tick <= 4; tick++) {
            f.call(flare, "update", none);
            f.call(chaff, "onUpdate", none);
            assertEquals(tick == 4, f.call(ac, "canUseChaff", none));
            assertEquals(tick == 4, f.call(ac, "canUseFlare", none));
        }
        assertEquals(true, f.call(ac, "getCommonStatus", new Class[]{int.class}, 0));
    }

    @Test public void mountedFiftyCalUsesHeliFactorOnlyOnDirectHelicopterHits() throws Exception {
        org.junit.Assume.assumeNotNull(System.getProperty("mcheli.test.fmurClasses"));
        Fixture f = new Fixture(0);
        Class<?> bulletType = f.type("com.flansmod.common.guns.type.BulletType");
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        for (String name : new String[]{"50calammo", "50calammoTracer", "762x51100rdbox"}) {
            Object ammo = ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(bulletType);
            f.field(ammo, "shortName").set(ammo, name);
            ((List) bulletType.getField("bullets").get(null)).add(ammo);
        }
        Object info = f.type("mcheli.weapon.MCH_WeaponInfo").getConstructor(String.class).newInstance("mounted_50");
        f.load(info, "type", "machinegun1");
        f.load(info, "fmurbullet", "50calammo");
        f.load(info, "fmurtracerbullet", "50calammoTracer");
        f.load(info, "fmurbulletdamage", "1");
        Object gun = f.type("mcheli.weapon.MCH_WeaponMachineGun1")
            .getConstructor(World.class, Vec3.class, float.class, float.class, String.class, info.getClass())
            .newInstance(f.world, Vec3.createVectorHelper(0, 0, 0), 0F, 0F, "mounted_50", info);
        f.field(gun, "canPlaySound").setBoolean(gun, false);
        Object intent = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
        f.field(intent, "entity").set(intent, f.turret);
        f.field(intent, "user").set(intent, f.gunner);
        Entity heli = f.aircraft("wge_t2", 30, 64, 0);
        Method apply = f.type("mcheli.MCH_FMURUtil").getMethod("applyMountedHeliDamage",
            Entity.class, DamageSource.class, float.class);
        assertMountedDamage(f, gun, intent, heli, apply, 6.5F);
        f.load(info, "damagefactor", "helicopter,2");
        assertMountedDamage(f, gun, intent, heli, apply, 13F);
        f.load(info, "fmurtracerinterval", "1");
        assertMountedDamage(f, gun, intent, heli, apply, 13F);
        f.load(info, "damagefactor", "helicopter,2.5");
        for (String interval : new String[]{"1", "0"}) {
            f.load(info, "fmurtracerinterval", interval);
            assertMountedDamage(f, gun, intent, heli, apply, 16.25F);
        }
        f.load(info, "damagefactor", "heli,1.9");
        assertMountedDamage(f, gun, intent, heli, apply, 12.35F);
        f.load(info, "fmurtracerinterval", "0");
        f.load(info, "fmurbullet", "762x51100rdbox");
        assertMountedDamage(f, gun, intent, heli, apply, 6.5F);
    }

    private void assertMountedDamage(Fixture f, Object gun, Object intent, Entity heli, Method apply,
                                     float expected) throws Exception {
        assertTrue((Boolean) f.call(gun, "shot", new Class[]{intent.getClass()}, intent));
        Entity bullet = f.world.spawned.get(f.world.spawned.size() - 1);
        DamageSource source = (DamageSource) f.call(bullet, "getBulletDamage", new Class[]{boolean.class}, false);
        float scaled = (Float) apply.invoke(null, heli, source, 6.5F);
        assertEquals(expected, scaled, 0.0001F);
        assertEquals(6.5F, (Float) apply.invoke(null, f.turret, source, 6.5F), 0F);
        assertEquals(1F, f.field(bullet, "damage").getFloat(bullet), 0F);
    }

    @Test public void harmRecognizesRadarAaWithEmptyPlayerOrGunnerCrew() throws Exception {
        Fixture f = new Fixture(0);
        Object guidance = f.type("mcheli.weapon.MCH_WeaponGuidanceSystem").newInstance();
        f.field(guidance, "antiRadiationMissile").setBoolean(guidance, true);
        Object missile = f.type("mcheli.weapon.MCH_EntityATMissile").getConstructor(World.class).newInstance(f.world);
        Method radiating = missile.getClass().getDeclaredMethod("isArmEmitterRadiating", Entity.class);
        radiating.setAccessible(true);
        for (String kind : new String[]{"vehicle.MCH_EntityVehicle", "tank.MCH_EntityTank"}) {
            Entity target = (Entity) f.type("mcheli." + kind).getConstructor(World.class).newInstance(f.world);
            Object info = f.type("mcheli." + (kind.startsWith("vehicle") ? "vehicle.MCH_VehicleInfo" : "tank.MCH_TankInfo"))
                .getConstructor(String.class).newInstance("radar_aa");
            f.load(info, "enableradar", "true");
            f.call(target, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, info);
            assertFalse("Loaded radar capability must not require the unused legacy flag", (Boolean) f.value(info, "hasAARadar"));
            for (Entity crew : new Entity[]{null, TestPlayer.create(f.world), (Entity) f.gunner}) {
                target.riddenByEntity = crew;
                assertTrue((Boolean) f.call(target, "isArmEmitterRadiating", new Class[0]));
                assertTrue((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, target));
                assertTrue("In-flight ARM homing must use the same emitter state", (Boolean) radiating.invoke(missile, target));
                f.call(target, "setRadarEnabledRuntime", new Class[]{boolean.class}, false);
                assertFalse((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, target));
                assertFalse((Boolean) radiating.invoke(missile, target));
                f.call(target, "setRadarEnabledRuntime", new Class[]{boolean.class}, true);
            }
            f.call(target, "setDespawnCount", new Class[]{int.class}, 1);
            assertFalse((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, target));
            f.call(target, "setDespawnCount", new Class[]{int.class}, 0);
            target.isDead = true;
            assertFalse((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, target));
        }
    }

    @Test public void harmRejectsReceiveOnlyGroundVehiclesAndAirborneTargets() throws Exception {
        Fixture f = new Fixture(0);
        Object guidance = f.type("mcheli.weapon.MCH_WeaponGuidanceSystem").newInstance();
        f.field(guidance, "antiRadiationMissile").setBoolean(guidance, true);
        Object info = f.call(f.turret, "getAcInfo", new Class[0]);
        f.load(info, "enablerwr", "true");
        assertFalse((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, f.turret));
        Entity plane = (Entity) f.type("mcheli.plane.MCP_EntityPlane").getConstructor(World.class).newInstance(f.world);
        Object planeInfo = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("radar_plane");
        f.load(planeInfo, "enableradar", "true");
        f.call(plane, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, planeInfo);
        assertFalse("The ground-radar crew exception must not change aircraft emission rules",
            (Boolean) f.call(plane, "isArmEmitterRadiating", new Class[0]));
        plane.riddenByEntity = (Entity) f.gunner;
        assertTrue((Boolean) f.call(plane, "isArmEmitterRadiating", new Class[0]));
        assertFalse("Ground HARM must still reject aircraft", (Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, plane));
        assertFalse((Boolean) f.call(guidance, "canLockEntity", new Class[]{Entity.class}, TestPlayer.create(f.world)));
    }

    @Test public void pilotedPlanePassesThroughAirborneEffects() throws Exception {
        Fixture f = new Fixture(0);
        Entity plane = (Entity) f.type("mcheli.plane.MCP_EntityPlane").getConstructor(World.class).newInstance(f.world);
        Object info = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("flight_test");
        f.call(plane, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, info);
        f.field(plane, "planeInfo").set(plane, info);
        plane.riddenByEntity = TestPlayer.create(f.world);
        for (String name : new String[]{"MCH_EntityFlare", "MCH_EntityChaff"}) {
            Entity effect = (Entity) f.type("mcheli.flare." + name).getConstructor(World.class).newInstance(f.world);
            plane.setPosition(100, 150, 100);
            effect.setPosition(100, plane.boundingBox.maxY + 0.75D + effect.yOffset, 100);
            f.world.loadedEntityList().add(effect);
            plane.motionY = 2.0D;
            plane.moveEntity(0, plane.motionY, 0);
            assertEquals(name, 152.0D, plane.posY, 0.00001D);
            assertEquals(name, 2.0D, plane.motionY, 0.00001D);
            plane.riddenByEntity = null;
            assertSame(effect.boundingBox, plane.getCollisionBox(effect));
            plane.riddenByEntity = TestPlayer.create(f.world);
            f.world.loadedEntityList().remove(effect);
        }
    }

    @Test public void pilotedPlanePassesThroughOnlyItsOwnOrdnance() throws Exception {
        Fixture f = new Fixture(0);
        Entity plane = (Entity) f.type("mcheli.plane.MCP_EntityPlane").getConstructor(World.class).newInstance(f.world);
        Object info = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("flight_test");
        f.call(plane, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, info);
        f.field(plane, "planeInfo").set(plane, info);
        plane.riddenByEntity = TestPlayer.create(f.world);

        for (String name : new String[]{"MCH_EntityBomb", "MCH_EntityAAMissile"}) {
            Entity projectile = (Entity) f.type("mcheli.weapon." + name).getConstructor(World.class).newInstance(f.world);
            f.field(projectile, "shootingAircraft").set(projectile, plane);
            plane.setPosition(100, 150, 100);
            projectile.setPosition(100, plane.boundingBox.maxY + 0.75D + projectile.yOffset, 100);
            f.world.loadedEntityList().add(projectile);
            plane.motionY = 2.0D;
            plane.moveEntity(0, plane.motionY, 0);
            assertEquals(name, 152.0D, plane.posY, 0.00001D);
            assertEquals(name, 2.0D, plane.motionY, 0.00001D);

            f.field(projectile, "shootingAircraft").set(projectile, f.turret);
            assertSame(projectile.boundingBox, plane.getCollisionBox(projectile));
            f.world.loadedEntityList().remove(projectile);
        }
    }

    @Test public void pilotedPlaneTakesOffAcrossMixedDirtPathsButStopsAtLedges() throws Exception {
        Fixture f = new Fixture(0);
        f.world.floorY = 63;
        Object info = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("path_test");
        f.load(info, "speed", "1.5");
        Method update = f.type("mcheli.plane.MCP_EntityPlane").getDeclaredMethod("onUpdate_Server");
        update.setAccessible(true);
        Random random = new Random(1710);
        for (int run = 0; run < 32; ++run) {
            // Cross a seam in either direction, then vary the density of 15/16-height paths.
            boolean startOnPath = run % 2 == 0;
            f.world.paths = new boolean[4][32];
            for (boolean[] row : f.world.paths) {
                for (int z = 0; z < 4; ++z) row[z] = startOnPath;
                row[4] = !startOnPath;
                for (int z = 5; z < row.length; ++z) {
                    row[z] = random.nextInt(10) <= run % 10;
                }
            }
            boolean ledge = run >= 30;
            f.world.riseZ = ledge ? 7 : Integer.MAX_VALUE;
            f.world.rise = TestWorld.WALL;
            f.world.wallZ = run == 31 ? 7 : Integer.MIN_VALUE;
            Entity plane = (Entity) update.getDeclaringClass().getConstructor(World.class).newInstance(f.world);
            f.call(plane, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, info);
            f.field(plane, "planeInfo").set(plane, info);
            plane.riddenByEntity = TestPlayer.create(f.world);
            plane.setPosition(2, (startOnPath ? 63.9375D : 64.0D) + plane.yOffset, 1);
            plane.onGround = true;
            f.call(plane, "setCurrentThrottle", new Class[]{double.class}, 1.0D);
            for (int tick = 0; tick < 40; ++tick) {
                update.invoke(plane);
                if (!ledge) {
                    assertTrue("Premature lift at z=" + plane.posZ, plane.posZ >= 9 || plane.boundingBox.minY <= 64);
                    assertTrue("Roll restarted on runway " + run, plane.posZ < 14 || plane.boundingBox.minY > 64);
                    assertTrue("Lost speed on runway " + run + " at z=" + plane.posZ, plane.motionZ > 0);
                    assertFalse(plane.isCollidedHorizontally);
                }
                if (plane.boundingBox.minY > 65.0D) break;
            }
            if (ledge) {
                assertTrue(plane.posZ > 3 && plane.boundingBox.maxZ <= 7);
                assertTrue(plane.boundingBox.minY <= 64);
                assertEquals(0.0D, (Double) f.call(plane, "getCurrentThrottle", new Class[0]), 0.0D);
            } else {
                assertTrue("Grounded on mixed runway " + run, plane.boundingBox.minY > 65);
                assertFalse(plane.onGround);
            }
        }
    }

    @Test public void planeTaxisAcrossSlabsAndStopsAtFullBlockLedges() throws Exception {
        Fixture f = new Fixture(0);
        Entity plane = (Entity) f.type("mcheli.plane.MCP_EntityPlane").getConstructor(World.class).newInstance(f.world);
        Object info = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("taxi_test");
        Class<?>[] infoParameter = {f.type("mcheli.aircraft.MCH_AircraftInfo")};
        f.call(plane, "setAcInfo", infoParameter, info);
        assertEquals(0.5F, plane.stepHeight, 0.0F);

        f.world.floorY = 63;
        f.world.riseZ = 2;
        f.world.rise = TestWorld.SLAB;
        plane.setPosition(100, 64.0D + plane.yOffset, 1);
        plane.onGround = true;
        Method frontBlocked = plane.getClass().getDeclaredMethod("hasBlockImmediatelyInFrontOfEntityBox");
        frontBlocked.setAccessible(true);
        assertFalse((Boolean) frontBlocked.invoke(plane));
        plane.moveEntity(0, -0.1, 1);
        assertEquals(2.0D, plane.posZ, 0.00001D);
        assertEquals(64.5D, plane.boundingBox.minY, 0.00001D);

        f.load(info, "StepHeight", "2");
        f.call(plane, "setAcInfo", infoParameter, info);
        f.world.rise = TestWorld.WALL;
        plane.setPosition(100, 64.0D + plane.yOffset, 1);
        plane.onGround = true;
        assertTrue((Boolean) frontBlocked.invoke(plane));
        plane.moveEntity(0, -0.1, 1);
        assertEquals(1.0D, plane.posZ, 0.00001D);
        assertEquals(64.0D, plane.boundingBox.minY, 0.00001D);

        // Taxi back off the edge with either a slab or a full block under the plane.
        for (boolean halfBlock : new boolean[]{true, false}) {
            f.world.rise = halfBlock ? TestWorld.SLAB : TestWorld.WALL;
            double upperSurface = halfBlock ? 64.5D : 65.0D;
            plane.setPosition(100, upperSurface + plane.yOffset, 3);
            plane.onGround = true;
            plane.moveEntity(0, -0.1, -2.25);
            plane.moveEntity(0, -0.6, 0);
            assertEquals(halfBlock ? 0.75D : 3.0D, plane.posZ, 0.00001D);
            assertEquals(halfBlock ? 64.0D : 65.0D, plane.boundingBox.minY, 0.00001D);
        }

        plane.moveEntity(0, 0.2, -2.25);
        assertEquals("A plane already lifting off can leave the runway", 0.75D, plane.posZ, 0.00001D);
        assertEquals(65.2D, plane.boundingBox.minY, 0.00001D);
    }

    @Test public void spawnedPlaneUsesPreciseSnapshotPitchWhileVanillaPitchHasNotChanged() throws Exception {
        // Reuse the existing headless aircraft bootstrap to exercise spawn and rendering together.
        Fixture f = new Fixture(0);
        Entity server = (Entity) f.type("mcheli.plane.MCP_EntityPlane").getConstructor(World.class).newInstance(f.world);
        Entity client = (Entity) server.getClass().getConstructor(World.class).newInstance(f.world);
        Object info = f.type("mcheli.plane.MCP_PlaneInfo").getConstructor(String.class).newInstance("test_plane");
        Class<?> aircraftType = f.type("mcheli.aircraft.MCH_EntityAircraft");
        Class<?> infoType = f.type("mcheli.aircraft.MCH_AircraftInfo");
        ((Map) f.type("mcheli.plane.MCP_PlaneInfoManager").getField("map").get(null)).put("test_plane", info);
        f.call(server, "setAcInfo", new Class[]{infoType}, info);
        f.call(server, "setTypeName", new Class[]{String.class}, "test_plane");
        assertNotEquals(server.getUniqueID(), client.getUniqueID());
        ByteBuf spawn = Unpooled.buffer();
        try {
            f.call(server, "writeSpawnData", new Class[]{ByteBuf.class}, spawn);
            f.call(client, "readSpawnData", new Class[]{ByteBuf.class}, spawn);
            assertEquals("The precise-angle guard requires the server's identity", server.getUniqueID(), client.getUniqueID());
        } finally {
            spawn.release();
        }
        assertSame(info, f.call(client, "getAcInfo", new Class[0]));
        client.setEntityId(server.getEntityId());
        Class<?> poseType = f.type("mcheli.render.MCH_RenderFarVehicle$SmoothedPose");
        java.lang.reflect.Constructor<?> poseConstructor = poseType.getDeclaredConstructor();
        poseConstructor.setAccessible(true);
        Object pose = poseConstructor.newInstance();
        Class<?> definitionType = f.type("mcheli.render.MCH_RenderFarVehicle$RenderDefinition");
        java.lang.reflect.Constructor<?> definitionConstructor = definitionType.getDeclaredConstructor(infoType);
        definitionConstructor.setAccessible(true);
        Object definition = definitionConstructor.newInstance(info);
        Class<?> snapshotType = f.type("mcheli.MCH_EntityInfo");
        Method observe = poseType.getDeclaredMethod("observe", snapshotType, long.class);
        observe.setAccessible(true);
        Method update = poseType.getDeclaredMethod("updateFromAircraft", aircraftType, definitionType,
            long.class, long.class, int.class, float.class);
        update.setAccessible(true);
        Object first = f.rotationSnapshot(server, 0, 1000);
        observe.invoke(pose, first, 1000L);
        update.invoke(pose, client, definition, 1000L, 0L, 1, 0.5F);
        Object next = f.rotationSnapshot(server, 1, 1100);
        observe.invoke(pose, next, 1100L);
        update.invoke(pose, client, definition, 1100L, 100_000_000L, 2, 0.5F);
        update.invoke(pose, client, definition, 1150L, 150_000_000L, 3, 0.5F);
        assertEquals(0.0F, client.rotationPitch, 0.0F);
        assertEquals("Render pitch advances even below the vanilla look threshold", 0.5F,
            ((Number) f.value(pose, "pitch")).floatValue(), 0.0001F);
    }

    @Test public void legacyOrIncompleteAircraftSpawnIdentityKeepsTheLocalUuid() throws Exception {
        Fixture f = new Fixture(0);
        for (int trailerBytes : new int[]{0, 4, 12, 19}) {
            Entity client = (Entity) f.type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(f.world);
            UUID localUuid = client.getUniqueID();
            ByteBuf legacy = Unpooled.buffer();
            try {
                legacy.writeFloat(2).writeFloat(3).writeFloat(4).writeShort(0);
                if (trailerBytes > 0) legacy.writeInt(0x41494431).writeZero(trailerBytes - 4);
                f.call(client, "readSpawnData", new Class[]{ByteBuf.class}, legacy);
                assertEquals(localUuid, client.getUniqueID());
                assertEquals(2, client.height, 0);
                assertEquals(3, client.width, 0);
            } finally {
                legacy.release();
            }
        }
    }

    @Test public void shiftRightClickOnTurretReturnsOneEggAndFreesItForReloading() throws Exception {
        Fixture f = new Fixture(0);
        TestPlayer player = TestPlayer.create(f.world);
        f.field(f.gunner, "ownerUUID").set(f.gunner, player.getUniqueID().toString());
        f.type("mcheli.MCH_MOD").getField("itemSpawnGunnerAA").set(null,
            f.type("mcheli.mob.MCH_ItemSpawnGunner").newInstance());
        Object weapon = f.call(f.turret, "getCurrentWeapon", new Class[]{Entity.class}, f.gunner);
        int ammo = ((Number) f.call(weapon, "getAmmoNum", new Class[0])).intValue();
        player.setSneaking(true);
        assertTrue((Boolean) f.call(f.turret, "interactFirst", new Class[]{EntityPlayer.class}, player));
        assertTrue(((Entity) f.gunner).isDead);
        assertNull(((Entity) f.gunner).ridingEntity);
        assertNull(((Entity) f.turret).riddenByEntity);
        assertFalse(((Entity) f.turret).isDead);
        assertEquals(ammo, ((Number) f.call(weapon, "getAmmoNum", new Class[0])).intValue());
        assertEquals(1, f.world.droppedEggs);
        assertFalse((Boolean) f.call(f.gunner, "interactFirst", new Class[]{EntityPlayer.class}, player));
        assertEquals("Repeated interaction must not duplicate the egg", 1, f.world.droppedEggs);
        f.load(f.call(f.turret, "getAcInfo", new Class[0]), "inventorysize", "1");
        f.call(f.turret, "interactFirst", new Class[]{EntityPlayer.class}, player);
        assertEquals("An empty turret keeps its ordinary inventory interaction", 1, player.inventoriesOpened);
    }

    @Test public void removalRequiresSneakingAndOwnerTeamOrCreativePermission() throws Exception {
        for (String access : new String[]{"owner", "team", "enemy", "creative", "creativePlaced"}) {
            Fixture f = new Fixture(0);
            TestPlayer player = TestPlayer.create(f.world);
            if (access.equals("owner") || access.equals("creativePlaced"))
                f.field(f.gunner, "ownerUUID").set(f.gunner, player.getUniqueID().toString());
            if (access.equals("team")) f.world.getScoreboard().func_151392_a(player.getCommandSenderName(), "wge_t1");
            if (access.equals("enemy")) f.world.getScoreboard().func_151392_a(player.getCommandSenderName(), "wge_t2");
            player.capabilities.isCreativeMode = access.equals("creative");
            f.field(f.gunner, "isCreative").setBoolean(f.gunner, access.equals("creativePlaced"));
            assertFalse((Boolean) f.call(f.gunner, "interactFirst", new Class[]{EntityPlayer.class}, player));
            assertFalse(((Entity) f.gunner).isDead);
            player.setSneaking(true);
            assertTrue((Boolean) f.call(f.turret, "interactFirst", new Class[]{EntityPlayer.class}, player));
            boolean allowed = !access.equals("enemy") && !access.equals("creativePlaced");
            assertEquals(access, allowed, ((Entity) f.gunner).isDead);
            assertEquals("Occupied turret must not open its inventory on the removal click", 0, player.inventoriesOpened);
        }
    }

    @Test public void deniedBoardingOnlyNotifiesThePlayerTryingToBoard() throws Exception {
        Fixture f = new Fixture(0);
        Entity vehicle = (Entity) f.turret;
        TestPlayer driver = TestPlayer.create(f.world);
        TestPlayer visitor = TestPlayer.create(f.world);
        driver.name = "driver";
        f.world.getScoreboard().func_151392_a(driver.getCommandSenderName(), "wge_t1");
        f.world.getScoreboard().func_151392_a(visitor.getCommandSenderName(), "wge_t2");
        driver.mountEntity(vehicle);

        visitor.setSneaking(true);
        assertFalse(vehicle.interactFirst(visitor));
        assertNull(f.value(vehicle, "boardingMessage"));
        visitor.setSneaking(false);
        assertFalse(vehicle.interactFirst(visitor));
        assertSame(visitor, f.value(vehicle, "boardingRecipient"));
        assertEquals("Boarding denied. You must be in the same faction or team.", f.value(vehicle, "boardingMessage"));
        assertNull(visitor.ridingEntity);
        assertSame(driver, vehicle.riddenByEntity);
    }

    @Test public void boardingUsesLowestFreePassengerEvenWhenClickingAnOccupiedSeat() throws Exception {
        Fixture f = new Fixture(0);
        Entity vehicle = (Entity) f.turret;
        Object info = f.call(vehicle, "getAcInfo", new Class[0]);
        for (int i = 0; i < 3; i++) f.load(info, "addseat", "0,1,0");
        f.field(info, "mobSeatNum").setInt(info, 3);
        Class<?> seatType = f.type("mcheli.aircraft.MCH_EntitySeat");
        Entity[] seats = (Entity[]) java.lang.reflect.Array.newInstance(seatType, 3);
        for (int i = 0; i < seats.length; i++) {
            seats[i] = (Entity) seatType.getConstructor(World.class).newInstance(f.world);
            f.field(seats[i], "seatID").setInt(seats[i], i);
            f.call(seats[i], "setParent", new Class[]{f.type("mcheli.aircraft.MCH_EntityAircraft")}, vehicle);
        }
        f.field(vehicle, "seats").set(vehicle, seats);
        TestPlayer driver = TestPlayer.create(f.world);
        driver.ridingEntity = vehicle;
        vehicle.riddenByEntity = driver;
        TestPlayer first = TestPlayer.create(f.world);
        TestPlayer second = TestPlayer.create(f.world);
        TestPlayer waiting = TestPlayer.create(f.world);
        assertTrue(seats[1].interactFirst(first));
        assertSame(seats[0], first.ridingEntity);
        assertTrue(seats[0].interactFirst(second));
        assertSame(seats[1], second.ridingEntity);
        assertTrue(vehicle.interactFirst(waiting));
        assertNull(waiting.ridingEntity);
        assertEquals("Vehicle is full", f.value(vehicle, "boardingMessage"));
        assertSame(waiting, f.value(vehicle, "boardingRecipient"));
        assertNull("rack space cannot take players", seats[2].riddenByEntity);
        first.ridingEntity = null;
        seats[0].riddenByEntity = null;
        // The invisible driver's hitbox can receive the click instead of the hull.
        net.minecraftforge.event.entity.player.EntityInteractEvent click =
            new net.minecraftforge.event.entity.player.EntityInteractEvent(waiting, driver) {
                @Override public boolean isCancelable() { return true; }
            };
        f.call(f.type("mcheli.MCH_EventHook").newInstance(), "entityInteractEvent",
            new Class[]{net.minecraftforge.event.entity.player.EntityInteractEvent.class}, click);
        assertTrue(click.isCanceled());
        assertSame(seats[0], waiting.ridingEntity);
        assertSame(second, seats[1].riddenByEntity);
        assertSame(driver, vehicle.riddenByEntity);
    }

    @Test public void shiftRightClickAlsoRemovesAnOccupiedPassengerSeatGunner() throws Exception {
        Fixture f = new Fixture(0);
        Object seat = f.type("mcheli.aircraft.MCH_EntitySeat").getConstructor(World.class).newInstance(f.world);
        f.call(seat, "setParent", new Class[]{f.type("mcheli.aircraft.MCH_EntityAircraft")}, f.turret);
        ((Entity) f.turret).riddenByEntity = null;
        ((Entity) seat).riddenByEntity = (Entity) f.gunner;
        ((Entity) f.gunner).ridingEntity = (Entity) seat;
        TestPlayer player = TestPlayer.create(f.world);
        player.capabilities.isCreativeMode = true;
        player.setSneaking(true);
        assertTrue((Boolean) f.call(seat, "interactFirst", new Class[]{EntityPlayer.class}, player));
        assertNull(((Entity) seat).riddenByEntity);
        assertNull(((Entity) f.gunner).ridingEntity);
        assertTrue(((Entity) f.gunner).isDead);
    }

    @Test public void missileBeyondTheRoundsLifetimeDoesNotStarveAReachableAircraft() throws Exception {
        Fixture f = new Fixture(0);
        Object weapon = f.call(f.turret, "getCurrentWeapon", new Class[]{Entity.class}, f.gunner);
        Object info = f.call(weapon, "getInfo", new Class[0]);
        f.load(info, "timefuse", "22");
        Entity aircraft = f.aircraft("wge_t2", 0, 80, 100);
        Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 80, 180);
        missile.motionZ = 16;
        f.weaponTick();
        assertSame(aircraft, f.target());
        assertEquals(1, f.integer(f.gunner, "rejectedIntercept"));
        assertTrue(f.shots() > 0);
    }

    @Test public void oneEggUsesTheMountedWeaponsBalancedProfileAndItsRangeAndReaction() throws Exception {
        for (String weaponName : new String[]{"ac_cram_m61a1", "ac_hpj1130_30mm"}) {
            Fixture f = new Fixture(weaponName, "0,3,0.5,0,0,true,1,0,-360,360,-80,25");
            Object base = f.loadProfile("gunner_aa_default");
            f.loadProfile("gunner_aa_cram");
            f.loadProfile("gunner_aa_hpj1130");
            f.call(f.gunner, "applyProfile", new Class[]{f.type("mcheli.mob.MCH_GunnerInfo")}, base);
            String model = weaponName.equals("ac_cram_m61a1") ? "gunner_aa_cram" : "gunner_aa_hpj1130";
            float range = model.equals("gunner_aa_cram") ? 320 : 420;
            int reaction = model.equals("gunner_aa_cram") ? 4 : 3;
            assertEquals(model, f.value(f.resolvedProfile(), "name"));
            assertEquals(range, ((Number) f.value(f.resolvedProfile(), "detectionRange")).floatValue(), 0);
            assertEquals("wge_t1", f.call(f.gunner, "getTeamName", new Class[0]));
            Entity outside = f.aircraft("wge_t2", 0, 67.5, range + 30);
            for (int tick = 0; tick < 20; ++tick) f.weaponTick();
            assertNull(f.target());
            assertEquals(0, f.shots());
            outside.isDead = true;
            Entity inside = f.aircraft("wge_t2", 0, 67.5, range - 20);
            for (int tick = 0; tick < reaction; ++tick) f.weaponTick();
            assertEquals("Balanced profiles must not fire immediately", 0, f.shots());
            for (int tick = 0; tick < 40; ++tick) f.weaponTick();
            assertSame(inside, f.target());
            assertTrue("Balanced profile must still acquire and fire", f.shots() > 0);
            assertTrue("Burst pauses must leave gaps in firing", f.shots() < 40);
            // Legacy saves without a named profile also pick up the model binding.
            f.call(f.gunner, "applyProfile", new Class[]{f.type("mcheli.mob.MCH_GunnerInfo")}, new Object[]{null});
            assertEquals(model, f.value(f.resolvedProfile(), "name"));
        }
    }

    @Test public void balancedGunsFireAtFastIncomingMissilesBeforeTheFormerRangeBoundary() throws Exception {
        for (String weaponName : new String[]{"ac_cram_m61a1", "ac_hpj1130_30mm"}) {
            Fixture f = new Fixture(weaponName, "0,3,0.5,0,0,true,1,0,-360,360,-80,25");
            Object base = f.loadProfile("gunner_aa_default");
            f.loadProfile("gunner_aa_cram");
            f.loadProfile("gunner_aa_hpj1130");
            f.call(f.gunner, "applyProfile", new Class[]{f.type("mcheli.mob.MCH_GunnerInfo")}, base);
            boolean cram = weaponName.equals("ac_cram_m61a1");
            double range = cram ? 320 : 420;
            Object weapon = f.call(f.turret, "getCurrentWeapon", new Class[]{Entity.class}, f.gunner);
            f.load(f.call(weapon, "getInfo", new Class[0]), "timefuse", cram ? "22" : "28");
            Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 67.5, range + 20);
            missile.motionZ = -12;
            int shots = f.shots();
            for (int tick = 0; tick < 30 && f.shots() == shots; ++tick) {
                f.weaponTick();
                if (f.shots() == shots) missile.setPosition(missile.posX, missile.posY, missile.posZ + missile.motionZ);
            }
            assertSame(weaponName, missile, f.target());
            assertTrue(weaponName + " must fire before impact: " + f.status(), f.shots() > shots);
            assertTrue(weaponName + " must fire while still beyond its previous range", missile.posZ > (cram ? 180 : 240));
        }
    }

    @Test public void deckGunnersUseOnlyProfiledShipStationsAndFireAtHostileMissiles() throws Exception {
        for (String name : new String[]{"ac_ddg51_mk15_f", "ac_ddg51_mk15_a", "ac_type052d_hpj12", "ac_ddg51_m242_l"}) {
            Fixture f = new Fixture(name, "0,3,0,0,0,true,1,0,-360,360,-85,10");
            boolean aft = name.endsWith("_a");
            int station = aft ? 5 : 8;
            double z = aft ? -58.5 : 0;
            Object weapon = f.call(f.turret, "getWeaponInfoById", new Class[]{int.class}, 0);
            f.load(weapon, "shipbarrellength", "2.74");
            f.load(weapon, "power", "7");
            f.load(weapon, "accuracy", "0");
            f.load(weapon, "timefuse", "22");
            f.load(weapon, "roundspershot", "4");
            f.loadProfile("gunner_aa_default");
            f.loadProfile("gunner_aa_cram");
            f.loadProfile("gunner_aa_hpj1130");
            Object info = f.type("mcheli.ship.MCH_ShipInfo").getConstructor(String.class).newInstance("test_ship");
            f.load(info, "adddecksection", "-80,9,6.7");
            f.load(info, "adddecksection", "40,9,6.7");
            for (int i = 1; i < station; ++i) f.load(info, "addseat", "0,17,-5");
            f.load(info, "addgunnerseat", "0,15," + z + ",0,18," + z + ",false,-85,10,false");
            f.field(info, "mobSeatNum").setInt(info, station);
            f.load(info, "addweapon", name + ",0,15," + z + ",0,0,false," + station + ",0,-360,360,-85,10");
            Entity ship = (Entity) f.type("mcheli.ship.MCH_EntityShip").getConstructor(World.class).newInstance(f.world);
            ship.setPosition(0, 64, 0);
            Class<?> aircraft = f.type("mcheli.aircraft.MCH_EntityAircraft");
            f.call(ship, "setAcInfo", new Class[]{f.type("mcheli.aircraft.MCH_AircraftInfo")}, info);
            f.field(ship, "weapons").set(ship, f.call(ship, "createWeapon", new Class[]{int.class}, station));
            Class<?> seatType = f.type("mcheli.aircraft.MCH_EntitySeat");
            Entity[] seats = (Entity[]) java.lang.reflect.Array.newInstance(seatType, station - 1);
            Entity seat = seats[station - 2] = (Entity) seatType.getConstructor(World.class).newInstance(f.world);
            f.field(seat, "seatID").setInt(seat, station - 2);
            f.call(seat, "setParent", new Class[]{aircraft}, ship);
            f.field(ship, "seats").set(ship, seats);
            seat.setPosition(0, 79, z);
            f.world.loadedEntityList.add(seat);
            Method canMount = f.gunner.getClass().getMethod("canMount", Entity.class);
            assertFalse("Never take the helm", (Boolean) canMount.invoke(null, ship));
            if (name.contains("m242")) {
                assertFalse("An unprofiled machine gun must stay manual", (Boolean) canMount.invoke(null, seat));
                continue;
            }
            assertTrue(name, (Boolean) canMount.invoke(null, seat));
            TestPlayer player = TestPlayer.create(f.world);
            f.field(player, "boundingBox").set(player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
            f.field(player, "dataWatcher").set(player, new net.minecraft.entity.DataWatcher(player));
            player.getDataWatcher().addObject(6, 20F);
            f.world.getScoreboard().func_151392_a(player.getCommandSenderName(), "wge_t1");
            Item egg = (Item) f.type("mcheli.mob.MCH_ItemSpawnGunner").newInstance();
            f.field(egg, "gunnerProfileName").set(egg, "gunner_aa_default");
            player.held = new ItemStack(egg);
            player.setPosition(4, 64, z);
            egg.onItemRightClick(player.held, f.world, player);
            assertNull("No placement from below deck", seat.riddenByEntity);
            player.setPosition(4, 70.7, z);
            assertFalse(ship.interactFirst(player));
            seat.riddenByEntity = TestPlayer.create(f.world);
            egg.onItemRightClick(player.held, f.world, player);
            assertEquals(1, player.held.stackSize);
            assertTrue(seat.riddenByEntity instanceof EntityPlayer);
            seat.riddenByEntity = null;
            ship.riddenByEntity = (Entity) f.newGunner("wge_t2");
            egg.onItemRightClick(player.held, f.world, player);
            assertNull("An enemy crew blocks placement", seat.riddenByEntity);
            assertEquals(1, player.held.stackSize);
            ship.riddenByEntity = null;
            egg.onItemRightClick(player.held, f.world, player);
            Entity operator = seat.riddenByEntity;
            assertNotNull(name, operator);
            ((Random) f.value(operator, "rand")).setSeed(51L);
            assertEquals(0, player.held.stackSize);
            assertNull(ship.riddenByEntity);
            f.call(ship, "onMountPlayerSeat", new Class[]{seatType, Entity.class}, seat, operator);
            Object ws = f.call(ship, "getCurrentWeapon", new Class[]{Entity.class}, operator);
            f.call(ws, "setAmmoNum", new Class[]{int.class}, 100);
            Object gun = f.call(ws, "getFirstWeapon", new Class[0]);
            f.field(gun, "canPlaySound").setBoolean(gun, false);
            Method profile = operator.getClass().getDeclaredMethod("profile");
            profile.setAccessible(true);
            assertEquals(name.contains("hpj") ? "gunner_aa_hpj1130" : "gunner_aa_cram", f.value(profile.invoke(operator), "name"));
            Entity friendly = f.projectile("mcheli.weapon.MCH_EntityASMissile", "wge_t1", 0, 80, z + 40);
            Entity incoming = f.projectile("mcheli.weapon.MCH_EntityASMissile", "wge_t2", 0, 80, z + (aft ? -300 : 300));
            incoming.motionZ = aft ? 12 : -12;
            Method update = operator.getClass().getDeclaredMethod("updateAAGunner");
            update.setAccessible(true);
            f.world.spawned.clear();
            for (int t = 0; t < 15 && f.world.spawned.isEmpty(); ++t) {
                f.call(ship, "updateWeapons", new Class[0]);
                update.invoke(operator);
                assertSame(name, incoming, f.value(operator, "targetEntity"));
                incoming.setPosition(0, 80, incoming.posZ + incoming.motionZ);
            }
            assertEquals(name + " " + f.value(operator, "status"), 4, f.world.spawned.size());
            assertEquals(96, f.call(ws, "getAmmoNum", new Class[0]));
            for (Entity bullet : f.world.spawned) assertTrue(aft ? bullet.motionZ < 0 : bullet.motionZ > 0);
            Entity round = f.world.spawned.get(0);
            assertTrue((Boolean) f.call(round, "canBeCollidedEntity", new Class[]{Entity.class}, incoming));
            assertFalse((Boolean) f.call(round, "canBeCollidedEntity", new Class[]{Entity.class}, friendly));
            // Fly the real rounds through the collision solver against a straight inbound missile.
            while (!incoming.isDead && Math.abs(incoming.posZ - z) > 12) {
                for (Entity bullet : new ArrayList<>(f.world.spawned)) {
                    if (!bullet.isDead) bullet.onUpdate();
                    if (incoming.isDead) break;
                }
                incoming.setPosition(0, 80, incoming.posZ + incoming.motionZ);
                f.call(ship, "updateWeapons", new Class[0]);
                update.invoke(operator);
            }
            assertTrue(name + " failed to intercept before impact", incoming.isDead);
            assertFalse(friendly.isDead);
            player.held = null;
            player.setSneaking(true);
            Method board = ship.getClass().getDeclaredMethod("board", EntityPlayer.class);
            board.setAccessible(true);
            board.invoke(ship, player);
            assertNull(seat.riddenByEntity);
        }
    }

    @Test public void explicitCustomProfileAndMissingModelProfilesKeepTheirOwnTuning() throws Exception {
        Fixture f = new Fixture("ac_cram_m61a1", "0,3,0.5,0,0,true,1,0,-360,360,-80,25");
        Object base = f.loadProfile("gunner_aa_default");
        f.call(f.gunner, "applyProfile", new Class[]{f.type("mcheli.mob.MCH_GunnerInfo")}, base);
        assertSame("Missing mapped profile safely falls back to base", base, f.resolvedProfile());
        f.loadProfile("gunner_aa_cram");
        Object custom = f.type("mcheli.mob.MCH_GunnerInfo").getConstructor(String.class).newInstance("test_custom");
        f.load(custom, "detectionrange", "90");
        f.registerProfile(custom);
        f.call(f.gunner, "applyProfile", new Class[]{f.type("mcheli.mob.MCH_GunnerInfo")}, custom);
        assertSame(custom, f.resolvedProfile());
    }

    @Test public void vanillaVisibilityTraceMutatesItsStartVector() {
        TestWorld world = new TestWorld();
        Vec3 start = Vec3.createVectorHelper(0.25, 65.5, 0.25);
        assertNull(world.rayTraceBlocks(start, Vec3.createVectorHelper(80.5, 100.5, 120.5)));
        assertTrue("The fixture must exercise vanilla's in-place start-vector mutation", start.xCoord > 1);
    }

    @Test public void actualVisibilityTraceAllowsSustainedFireAtANearbyHoveringHelicopter() throws Exception {
        Fixture f = new Fixture(0);
        Entity aircraft = f.aircraft("wge_t2", -50, 110, 80);
        for (int tick = 0; tick < 60; ++tick) f.weaponTick();
        assertSame(aircraft, f.target());
        assertTrue("Native visibility traces must not move the aiming origin toward the target: " + f.status(), f.shots() > 50);
        assertTrue(Math.abs(((Number) f.value(f.gunner, "fireYawError")).floatValue()) <= 1.5F);
        assertTrue(Math.abs(((Number) f.value(f.gunner, "firePitchError")).floatValue()) <= 1.5F);
    }

    @Test public void actualTerrainBeyondVanillaRayStepLimitStillBlocksAcquisition() throws Exception {
        Fixture f = new Fixture(0);
        f.world.wallZ = 250;
        f.aircraft("wge_t2", 0, 100, 350);
        for (int tick = 0; tick < 20; ++tick) f.weaponTick();
        assertNull("A wall beyond vanilla's single-ray step budget must still block the target", f.target());
        assertEquals(0, f.shots());
        assertTrue(f.integer(f.gunner, "rejectedSight") > 0);
    }

    @Test public void visibilityDoesNotReadTerrainWhenItsChunksAreMissing() throws Exception {
        Fixture f = new Fixture(0);
        f.aircraft("wge_t2", 0, 100, 350);
        f.world.chunksLoaded = false;
        int before = f.world.blockQueries;
        f.weaponTick();
        assertNull(f.target());
        assertEquals(0, f.shots());
        assertEquals("No ray or chunk load should be attempted across missing terrain", before, f.world.blockQueries);
    }

    @Test public void onlyRemovedSpawnEggMappingsAreDiscardedWhenLoadingAnOldWorld() throws Exception {
        Fixture f = new Fixture(0);
        final List<FMLMissingMappingsEvent.MissingMapping> mappings = new ArrayList<FMLMissingMappingsEvent.MissingMapping>();
        for (String name : new String[]{"spawn_gunner_vs_monster", "spawn_gunner_vs_player", "gunner_enemy",
            "gunner_friendly_stupid", "gunner_enemy_stupid", "spawn_npc", "gunner_aa", "unrelated_item"}) {
            mappings.add(new FMLMissingMappingsEvent.MissingMapping("\u0002mcheli:" + name, 1000 + mappings.size()));
        }
        mappings.add(new FMLMissingMappingsEvent.MissingMapping("\u0001mcheli:gunner_enemy", 1007));
        mappings.add(new FMLMissingMappingsEvent.MissingMapping("\u0002othermod:gunner_enemy", 1008));
        mappings.add(new FMLMissingMappingsEvent.MissingMapping("\u0001mcheli:spawn_npc", 1009));
        mappings.add(new FMLMissingMappingsEvent.MissingMapping("\u0002othermod:spawn_npc", 1010));
        FMLMissingMappingsEvent event = new FMLMissingMappingsEvent(null) {
            @Override public List<MissingMapping> get() { return mappings; }
        };
        Object mod = f.type("mcheli.MCH_MOD").newInstance();
        f.call(mod, "onMissingMappings", new Class[]{FMLMissingMappingsEvent.class}, event);
        for (int index = 0; index < mappings.size(); ++index) {
            assertEquals(index < 6 ? FMLMissingMappingsEvent.Action.IGNORE : FMLMissingMappingsEvent.Action.DEFAULT,
                mappings.get(index).getAction());
        }
    }

    @Test public void freshTurretEngagesApproachingEnemyBeforeItPasses() throws Exception {
        Fixture f = new Fixture(0);
        Entity aircraft = f.aircraft("wge_t2", 0, 80, 400);
        aircraft.motionZ = -3;
        for (int tick = 0; tick < 30; ++tick) {
            f.update();
            aircraft.setPosition(0, 80, 400 - tick * 3);
        }
        assertTrue(f.enabled());
        assertTrue("Fresh gunner must fire during approach without an autosave", f.shots() > 0);
        assertSame(aircraft, f.target());
    }

    @Test public void nativeMountTracksAcrossCompassDirectionsOnARotatedTurret() throws Exception {
        Fixture f = new Fixture(0);
        ((Entity) f.turret).rotationYaw = ((Entity) f.turret).prevRotationYaw = 73;
        Entity aircraft = f.aircraft("wge_t2", 0, 100, 350);
        for (int direction = 0; direction < 8; ++direction) {
            double bearing = direction * Math.PI / 4;
            aircraft.setPosition(Math.sin(bearing) * 350, 100, Math.cos(bearing) * 350);
            int before = f.shots();
            for (int tick = 0; tick < 30; ++tick) {
                f.call(f.turret, "updateWeaponsRotation", new Class[0]);
                f.update();
            }
            assertTrue("Mounted gunner must fire at bearing " + direction + ": " + f.status(), f.shots() > before);
        }
    }

    @Test public void weaponBarOrderPreservesStoredIdsAndCyclesThroughVisibleSlots() throws Exception {
        Fixture f = new Fixture(0);
        Object info = f.call(f.turret, "getAcInfo", new Class[0]);
        f.load(info, "addseat", "0,0,0");
        ((List) f.value(info, "textureNameList")).add("test");
        Field map = f.type("mcheli.weapon.MCH_WeaponInfoManager").getDeclaredField("map");
        map.setAccessible(true);
        f.load(info, "weaponbarorder", "aa, sea");
        for (String name : new String[]{"sea", "aa"}) {
            Object weapon = f.type("mcheli.weapon.MCH_WeaponInfo").getConstructor(String.class).newInstance(name);
            f.load(weapon, "type", "machinegun2");
            ((Map) map.get(null)).put(name, weapon);
            f.load(info, "addweapon", name + ",0,0,0");
        }
        assertEquals(true, f.call(info, "isValidData", new Class[0]));
        f.field(f.turret, "weapons").set(f.turret, f.call(f.turret, "createWeapon", new Class[]{int.class}, 1));
        int[] active = (int[]) f.value(f.turret, "currentWeaponID");
        int[] slots = new int[9];
        Class[] cycle = {Entity.class, int.class};
        Class[] bar = {Entity.class, int[].class};
        active[0] = -1;
        assertEquals(2, f.call(f.turret, "getNextWeaponID", cycle, f.gunner, 1));
        active[0] = 2;
        assertEquals(3, f.call(f.turret, "getWeaponBarSlots", bar, f.gunner, slots));
        assertArrayEquals(new int[]{2, 1, 0}, java.util.Arrays.copyOf(slots, 3));
        assertEquals(1, f.call(f.turret, "getNextWeaponID", cycle, f.gunner, 1));
        assertEquals(0, f.call(f.turret, "getNextWeaponID", cycle, f.gunner, -1));
        active[0] = 0;
        assertEquals(1, f.call(f.turret, "getWeaponBarSlots", bar, f.gunner, new int[2]));
        assertEquals(0, f.call(info, "getWeaponIdByName", new Class[]{String.class}, "test_cannon"));
    }

    @Test public void alliedCiwsSplitSalvosAndHandOffUnavailableGuns() throws Exception {
        String mount = "0,3,0.5,0,0,true,1,0,-360,360,-80,15";
        Fixture first = new Fixture(mount);
        Fixture second = new Fixture(first, "test_cannon", mount);
        Fixture third = new Fixture(first, "test_cannon", mount);
        for (Fixture gun : new Fixture[]{first, second, third}) first.world.loadedEntityList.add(gun.gunner);
        Entity near = first.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 85, 180);
        Entity far = first.projectile("mcheli.weapon.MCH_EntityAAMissile", "wge_t2", 12, 85, 220);
        near.motionZ = far.motionZ = -2;
        first.update();
        second.update();
        third.update();
        assertSame(near, first.target());
        assertSame(far, second.target());
        assertNull(third.target());
        // Reverse tick order and make the first contact more attractive.
        near.setPosition(0, 85, 100);
        third.update();
        second.update();
        first.update();
        assertSame(far, second.target());
        assertNull(third.target());

        Object weapon = ((Object[])first.value(first.turret, "weapons"))[0];
        first.call(weapon, "setAmmoNum", new Class[]{int.class}, 0);
        first.update();
        third.update();
        assertNull(first.target());
        assertSame(near, third.target());
        first.world.loadedEntityList.remove(third.gunner);
        first.call(weapon, "setAmmoNum", new Class[]{int.class}, 100);
        first.update();
        assertSame(near, first.target());

        first.world.getScoreboard().createTeam("wge_t3");
        first.world.loadedEntityList.add(third.gunner);
        third.call(third.gunner, "setTeamName", new Class[]{String.class}, "wge_t3");
        third.update();
        assertSame(near, third.target());
        assertSame(near, first.target());
        near.setDead();
        first.update();
        assertNull(first.target());
        second.call(second.turret, "setGunnerStatus", new Class[]{boolean.class}, false);
        second.update();
        first.update();
        assertSame(far, first.target());
    }

    @Test public void bothCiwsMountsEngageHoveringAircraftAndSwitchToAnIncomingMissile() throws Exception {
        // Native mount geometry and limits from the supplied C-RAM and HPJ 1130 definitions.
        for (String mount : new String[]{"0,3.134,0.54,0,0,true,1,0,-360,360,-80,25",
            "0.008515,2.774,0.278,0,0,true,1,0,-360,360,-88,12"}) {
            Fixture f = new Fixture(mount);
            ((Entity) f.turret).rotationYaw = ((Entity) f.turret).prevRotationYaw = 73;
            Object info = f.call(f.turret, "getAcInfo", new Class[0]);
            f.field(info, "minRotationPitch").setFloat(info, -85);
            f.field(info, "maxRotationPitch").setFloat(info, 10);
            Entity aircraft = f.aircraft("wge_t2", 0, 100, 350);
            for (int direction = 0; direction < 8; ++direction) {
                double bearing = direction * Math.PI / 4;
                aircraft.setPosition(Math.sin(bearing) * 350, 100, Math.cos(bearing) * 350);
                int before = f.shots();
                for (int tick = 0; tick < 40; ++tick) f.weaponTick();
                assertSame(aircraft, f.target());
                assertTrue("Hover must produce sustained fire for mount " + mount + ", bearing " + direction,
                    f.shots() - before >= 25);
            }
            Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 100, 100, 350);
            missile.motionZ = -3;
            int before = f.shots();
            for (int tick = 0; tick < 40; ++tick) {
                missile.setPosition(100, 100, 350 - tick * 3);
                f.weaponTick();
                assertSame(missile, f.target());
            }
            assertTrue("Missile must receive sustained firing intent for mount " + mount, f.shots() - before >= 25);
        }
    }

    @Test public void nativeMountSustainsFireAcrossAMovingAircraftApproach() throws Exception {
        Fixture f = new Fixture(0);
        Entity aircraft = f.aircraft("wge_t2", -300, 100, 350);
        Field movementTick = f.type("mcheli.aircraft.MCH_EntityAircraft").getDeclaredField("lastPhysicsWorldTick");
        movementTick.setAccessible(true);
        for (int tick = 0; tick < 200; ++tick) {
            aircraft.prevPosX = aircraft.posX;
            aircraft.prevPosY = aircraft.posY;
            aircraft.prevPosZ = aircraft.posZ;
            aircraft.motionX = 3;
            aircraft.setPosition(aircraft.posX + 3, 100, 350);
            movementTick.setLong(aircraft, f.world.getTotalWorldTime());
            f.call(f.turret, "updateWeaponsRotation", new Class[0]);
            f.update();
            assertSame(aircraft, f.target());
        }
        assertTrue("Tracking should sustain aligned firing intent, not just produce one chance shot", f.shots() > 190);
    }

    @Test public void barrelFeedbackConvergesEvenWhenLookAndBarrelDisagree() throws Exception {
        Fixture f = new Fixture(0);
        f.aircraft("wge_t2", -350, 140, 100);
        Object weapon = f.call(f.turret, "getCurrentWeapon", new Class[]{Entity.class}, f.gunner);
        for (int tick = 0; tick < 25; ++tick) {
            // Reproduce a look/barrel disagreement between controller calls.
            ((Entity) f.gunner).rotationYaw = 0;
            ((Entity) f.gunner).rotationPitch = 0;
            float beforeYaw = ((Number) f.value(weapon, "rotationYaw")).floatValue();
            float beforePitch = ((Number) f.value(weapon, "rotationPitch")).floatValue();
            f.update();
            float afterYaw = ((Number) f.value(weapon, "rotationYaw")).floatValue();
            float afterPitch = ((Number) f.value(weapon, "rotationPitch")).floatValue();
            assertTrue(Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(afterYaw - beforeYaw)) <= 15.001F);
            assertTrue(Math.abs(afterPitch - beforePitch) <= 15.001F);
        }
        assertTrue("Actual barrel must converge instead of repeating the first look step: " + f.status(), f.shots() > 0);
    }

    @Test public void gunPitchLimitsApplyIndependentlyOfVehicleBodyPitchLimits() throws Exception {
        Fixture f = new Fixture(0);
        Object info = f.call(f.turret, "getAcInfo", new Class[0]);
        f.field(info, "minRotationPitch").setFloat(info, -5);
        f.field(info, "maxRotationPitch").setFloat(info, 5);
        Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 140, 300);
        for (int tick = 0; tick < 20; ++tick) f.update();
        assertSame("The gun's -80 degree elevation limit admits this target", missile, f.target());
        assertTrue(f.shots() > 0);
    }

    @Test public void cramCanDepressToItsGunLimitForAnIncomingMissile() throws Exception {
        Fixture f = new Fixture(0, -360, 360, 25);
        Object info = f.call(f.turret, "getAcInfo", new Class[0]);
        f.field(info, "minRotationPitch").setFloat(info, -85);
        f.field(info, "maxRotationPitch").setFloat(info, 10);
        Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 10, 200);
        missile.motionZ = -3;
        for (int tick = 0; tick < 10; ++tick) f.update();
        assertSame(missile, f.target());
        assertTrue("C-RAM's gun permits +25 degrees despite its +10 body limit", f.shots() > 0);
    }

    @Test public void explicitDisableSurvivesSavingAndLegacyMissingKeyDefaultsEnabled() throws Exception {
        Fixture f = new Fixture(0);
        f.call(f.turret, "setGunnerStatus", new Class[]{boolean.class}, false);
        NBTTagCompound saved = new NBTTagCompound();
        f.call(f.turret, "saveAircraft", new Class[]{NBTTagCompound.class}, saved);
        assertFalse(f.enabled());
        assertFalse(saved.getBoolean("AcGunnerStatus"));
        f.call(f.turret, "loadAircraft", new Class[]{NBTTagCompound.class}, saved);
        assertFalse(f.enabled());
        f.aircraft("wge_t2", 0, 80, 400);
        f.update();
        assertEquals("inactive: GunnerStatus disabled", f.status());
        assertEquals(0, f.shots());
        saved.removeTag("AcGunnerStatus");
        f.call(f.turret, "loadAircraft", new Class[]{NBTTagCompound.class}, saved);
        assertTrue(f.enabled());
        f.update();
        assertTrue(f.shots() > 0);
    }

    @Test public void unreachableMissileCannotStarveReachableAircraft() throws Exception {
        Fixture f = new Fixture(0);
        Entity aircraft = f.aircraft("wge_t2", 0, 80, 400);
        Entity missile = f.projectile("mcheli.weapon.MCH_EntityRocket", "wge_t2", 0, 80, 300);
        missile.motionZ = 30;
        f.update();
        assertSame(aircraft, f.target());
        assertTrue(f.shots() > 0);
        assertEquals(1, f.integer(f.gunner, "rejectedIntercept"));
    }

    @Test public void nearestCandidateIsIndependentOfIterationOrderAndTeamChangesStopFire() throws Exception {
        Fixture f = new Fixture(0);
        f.aircraft("wge_t2", 0, 80, 600);
        Entity near = f.aircraft("wge_t2", 0, 80, 560);
        f.update();
        assertSame(near, f.target());
        for (Entity entity : f.world.loadedEntityList())
            if (entity != f.turret && entity.riddenByEntity != null)
                f.call(entity.riddenByEntity, "setTeamName", new Class[]{String.class}, "wge_t1");
        int before = f.shots();
        f.update();
        assertNull(f.target());
        assertEquals(before, f.shots());
    }

    @Test public void optedInBombAcquiresAndFullCircleDefaultYawIsCompensated() throws Exception {
        Fixture f = new Fixture(90);
        Entity bomb = f.projectile("mcheli.weapon.MCH_EntityBomb", "wge_t2", 0, 90, 350);
        for (int tick = 0; tick < 10; ++tick) f.update();
        assertSame(bomb, f.target());
        assertTrue(f.shots() > 0);
        assertTrue(Math.abs(((Number) f.value(f.gunner, "fireYawError")).floatValue()) <= 1.5F);
    }

    @Test public void terrainAndPitchLimitsRejectTargetsAndLogTheActualReason() throws Exception {
        Fixture f = new Fixture(0);
        f.aircraft("wge_t2", 0, 200, 1);
        f.update();
        assertNull(f.target());
        assertEquals(1, f.integer(f.gunner, "rejectedTraverse"));
        Entity aircraft = f.aircraft("wge_t2", 0, 80, 400);
        f.world.blocked = true;
        f.update();
        assertNull(f.target());
        assertEquals(0, f.shots());
        assertTrue(f.integer(f.gunner, "rejectedSight") > 0);
        f.world.blocked = false;
        f.update();
        assertSame(aircraft, f.target());
        assertTrue(f.shots() > 0);
    }

    @Test public void finiteYawSectorSelectsTheReachableAircraft() throws Exception {
        Fixture f = new Fixture(15, -45, 45);
        f.aircraft("wge_t2", -300, 80, 50);
        Entity reachable = f.aircraft("wge_t2", 200, 80, 400);
        for (int tick = 0; tick < 5; ++tick) f.update();
        assertSame(reachable, f.target());
        assertTrue(f.shots() > 0);
        assertEquals(1, f.integer(f.gunner, "rejectedTraverse"));
    }

    @Test public void constructorAlsoPreservesConfiguredInfiniteAmmoAndFuelBits() throws Exception {
        Fixture f = new Fixture(0);
        Class<?> config = f.type("mcheli.MCH_Config");
        for (String key : new String[]{"InfinityAmmo", "InfinityFuel"}) {
            Object parameter = config.getField(key).get(null);
            parameter.getClass().getField("prmBool").setBoolean(parameter, true);
        }
        Object fresh = f.type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(f.world);
        assertTrue((Boolean) f.call(fresh, "getCommonStatus", new Class[]{int.class}, 3));
        assertTrue((Boolean) f.call(fresh, "getCommonStatus", new Class[]{int.class}, 4));
        assertTrue((Boolean) f.call(fresh, "getGunnerStatus", new Class[0]));
    }

    @Test public void secondHydraSupplyFillsTheMagazineAfterTheFirstReload() throws Exception {
        Fixture f = new Fixture(0);
        Object weapon = f.call(f.turret, "getFirstSeatWeapon", new Class[0]);
        Object info = f.call(weapon, "getInfo", new Class[0]);
        f.call(weapon, "setAmmoNum", new Class[]{int.class}, 0);
        f.load(info, "round", "38");
        f.load(info, "MaxAmmo", "38");
        f.load(info, "SuppliedNum", "19");
        f.load(info, "reloadtime", "10");
        f.call(info, "checkData", new Class[0]);

        f.call(weapon, "supplyRestAllAmmo", new Class[0]);
        f.call(weapon, "reload", new Class[0]);
        assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(10, f.integer(weapon, "countReloadWait"));
        for (int tick = 0; tick < 10; ++tick) f.call(f.turret, "updateWeapons", new Class[0]);
        assertEquals(19, f.call(weapon, "getAmmoNum", new Class[0]));

        f.call(weapon, "supplyRestAllAmmo", new Class[0]);
        f.call(weapon, "reload", new Class[0]);
        assertEquals(38, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(0, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        assertEquals(0, f.integer(weapon, "countReloadWait"));
    }

    @Test public void onlyIncomingRoundsTopUpAndExcessGoesToReserveWithinCapacity() throws Exception {
        Fixture f = new Fixture(0);
        Object weapon = f.call(f.turret, "getFirstSeatWeapon", new Class[0]);
        Object info = f.call(weapon, "getInfo", new Class[0]);
        f.load(info, "round", "10");
        f.load(info, "MaxAmmo", "15");
        f.call(info, "checkData", new Class[0]);
        f.call(weapon, "restoreAmmoState", new Class[]{int.class, int.class, int.class}, 6, 3, 0);

        f.call(weapon, "supplyAmmo", new Class[]{int.class}, 2);
        assertEquals(8, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(3, f.call(weapon, "getRestAllAmmoNum", new Class[0]));

        f.call(weapon, "supplyAmmo", new Class[]{int.class}, 6);
        assertEquals(10, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(5, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
    }

    @Test public void singleRoundWeaponCanResupplyDuringChamberingAndKeepsAmmoAcrossSaves() throws Exception {
        Fixture f = new Fixture(0);
        Object originalWeapon = f.call(f.turret, "getFirstSeatWeapon", new Class[0]);
        Object info = f.call(originalWeapon, "getInfo", new Class[0]);
        f.call(info, "checkData", new Class[0]);
        assertEquals(100, f.integer(info, "maxAmmo"));
        f.load(info, "round", "1");
        f.load(info, "MaxAmmo", "12");
        f.load(info, "SuppliedNum", "4");
        f.load(info, "delay", "1");
        f.load(info, "reloadtime", "3");
        f.load(info, "Item", "1, iron_ingot");
        f.load(info, "Item", "1, iron_ingot");
        Item material = new Item();
        for (Object cost : (List) f.value(info, "roundItems")) {
            f.field(cost, "itemStack").set(cost, new ItemStack(material));
        }
        f.call(info, "checkData", new Class[0]);
        Object aircraftInfo = f.call(f.turret, "getAcInfo", new Class[0]);
        f.load(aircraftInfo, "FlareType", "1");
        f.load(aircraftInfo, "FlareCapacity", "10");
        f.load(aircraftInfo, "HasChaff", "true");
        f.load(aircraftInfo, "ChaffCapacity", "20");

        Entity turret = (Entity) f.type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(f.world);
        f.call(turret, "setTypeName", new Class[]{String.class}, "test_vehicle");
        turret.setPosition(0, 64 + turret.yOffset, 0);
        Object weapon = f.call(turret, "getFirstSeatWeapon", new Class[0]);
        assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(0, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        assertEquals(10, f.call(turret, "getRemainingFlarePairs", new Class[0]));
        assertEquals(20, f.call(turret, "getRemainingChaffPairs", new Class[0]));
        f.call(turret, "setCountermeasureStateClient", new Class[]{int.class, int.class}, 8, 14);

        TestPlayer pilot = TestPlayer.create(f.world);
        pilot.posY = 64;
        pilot.inventory = new InventoryPlayer(pilot);
        pilot.inventory.mainInventory[0] = new ItemStack(material);
        turret.riddenByEntity = pilot;
        pilot.ridingEntity = turret;
        f.call(turret, "setCommonStatus", new Class[]{int.class, boolean.class}, 3, true);
        assertFalse((Boolean) f.call(turret, "isInfinityAmmo", new Class[]{Entity.class}, pilot));
        f.call(turret, "initCurrentWeapon", new Class[]{Entity.class}, pilot);
        assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));

        net.minecraft.inventory.Container resupply = (net.minecraft.inventory.Container) f.type("mcheli.aircraft.MCH_AircraftGuiContainer")
            .getConstructor(EntityPlayer.class, f.type("mcheli.aircraft.MCH_EntityAircraft")).newInstance(pilot, turret);
        pilot.openContainer = resupply;
        Class<?>[] requestArgs = {EntityPlayer.class, int.class};
        turret.onGround = true;
        f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        assertEquals("One item cannot satisfy both recipe entries", 1, pilot.inventory.mainInventory[0].stackSize);
        pilot.inventory.mainInventory[0].stackSize = 2;
        turret.onGround = false;
        assertFalse((Boolean) f.call(turret, "canPlayerSupplyAmmo", requestArgs, pilot, 0));
        Field remote = World.class.getField("isRemote");
        remote.setBoolean(f.world, true);
        try {
            assertTrue("The reload button can be used before client ground contact settles",
                (Boolean) f.call(turret, "canPlayerSupplyAmmo", requestArgs, pilot, 0));
        } finally {
            remote.setBoolean(f.world, false);
        }
        f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        assertEquals(2, pilot.inventory.mainInventory[0].stackSize);

        f.world.floorY = 63;
        pilot.inventory.mainInventory[0].stackSize = 8;
        turret.onGround = true;
        for (double[] motion : new double[][]{{0.1D, 0.0D, 0.0D}, {0.0D, 0.01D, 0.0D}, {0.0D, 0.0D, -0.01D}}) {
            turret.motionX = motion[0];
            turret.motionY = motion[1];
            turret.motionZ = motion[2];
            f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
            f.call(turret, "updateSupplyAmmo", new Class[0]);
            assertEquals("Moving vehicles cannot spend reload items", 8, pilot.inventory.mainInventory[0].stackSize);
            assertEquals(0, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        }
        turret.motionZ = -0.001D; // Residual drift after stopping must allow reloads.
        turret.onGround = false;
        f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        assertEquals(3, f.integer(weapon, "countReloadWait"));
        assertEquals(4, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        f.call(turret, "updateWeapons", new Class[0]);
        for (int click = 0; click < 3; ++click) {
            f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
            f.call(turret, "updateSupplyAmmo", new Class[0]);
        }
        assertEquals("A full weapon cannot consume a pack", 2, pilot.inventory.mainInventory[0].stackSize);
        assertEquals("Resupply leaves the running timer intact", 2, f.integer(weapon, "countReloadWait"));
        assertEquals(12, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        turret.motionX = 0.125D;
        for (int tick = 0; tick < 3; ++tick) f.call(turret, "updateWeapons", new Class[0]);
        assertEquals("A moving vehicle cannot make reload progress", 2, f.integer(weapon, "countReloadWait"));
        assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));
        turret.motionX = 0.0D;
        f.world.floorY = Integer.MIN_VALUE;
        f.call(turret, "updateWeapons", new Class[0]);
        assertEquals("Chambering can continue off the ground", 1, f.integer(weapon, "countReloadWait"));

        ItemStack packed = new ItemStack(new Item());
        f.call(turret, "setAcDataToItem", new Class[]{ItemStack.class}, packed);
        NBTTagCompound saved = new NBTTagCompound();
        f.call(turret, "saveAircraft", new Class[]{NBTTagCompound.class}, saved);
        for (boolean loadItem : new boolean[]{true, false}) {
            Entity restored = (Entity) f.type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(f.world);
            if (loadItem) {
                f.call(restored, "setTypeName", new Class[]{String.class}, "test_vehicle");
                f.call(restored, "getAcDataFromItem", new Class[]{ItemStack.class}, packed);
            } else {
                f.call(restored, "loadAircraft", new Class[]{NBTTagCompound.class}, saved);
                assertEquals(8, f.call(restored, "getRemainingFlarePairs", new Class[0]));
                assertEquals(14, f.call(restored, "getRemainingChaffPairs", new Class[0]));
            }
            Object restoredWeapon = f.call(restored, "getFirstSeatWeapon", new Class[0]);
            assertEquals(0, f.call(restoredWeapon, "getAmmoNum", new Class[0]));
            assertEquals(12, f.call(restoredWeapon, "getRestAllAmmoNum", new Class[0]));
            assertEquals(1, f.integer(restoredWeapon, "countReloadWait"));
            f.call(restored, "updateWeapons", new Class[0]);
            assertEquals(1, f.call(restoredWeapon, "getAmmoNum", new Class[0]));
            assertEquals(11, f.call(restoredWeapon, "getRestAllAmmoNum", new Class[0]));
        }

        pilot.openContainer = null;
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        assertFalse((Boolean) f.call(turret, "isPilotReloading", new Class[0]));
        f.call(turret, "updateWeapons", new Class[0]);
        Object shot = f.type("mcheli.weapon.MCH_WeaponParam").newInstance();
        f.field(shot, "user").set(shot, pilot);
        f.field(shot, "entity").set(shot, turret);
        turret.motionX = 0.125D;
        assertTrue((Boolean) f.call(weapon, "use", new Class[]{shot.getClass()}, shot));
        assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));
        f.call(turret, "updateWeapons", new Class[0]);
        assertEquals("A moving vehicle cannot start loading from reserve", 0, f.integer(weapon, "countReloadWait"));
        turret.motionX = 0.0D;
        f.call(turret, "updateWeapons", new Class[0]);
        assertEquals(3, f.integer(weapon, "countReloadWait"));
        for (int tick = 0; tick < 3; ++tick) f.call(turret, "updateWeapons", new Class[0]);
        assertEquals(1, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(10, f.call(weapon, "getRestAllAmmoNum", new Class[0]));

        turret.onGround = true;
        pilot.openContainer = resupply;
        f.call(turret, "requestWeaponReload", requestArgs, pilot, 0);
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        assertNull(pilot.inventory.mainInventory[0]);
        assertEquals(1, f.call(weapon, "getAmmoNum", new Class[0]));
        assertEquals(11, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        assertEquals(0, f.integer(weapon, "countReloadWait"));

        f.call(turret, "saveAircraft", new Class[]{NBTTagCompound.class}, saved);
        saved.setIntArray("AcWeaponsReloadWait", new int[]{3});
        Entity restored = (Entity) f.type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(f.world);
        f.call(restored, "loadAircraft", new Class[]{NBTTagCompound.class}, saved);
        Object restoredWeapon = f.call(restored, "getFirstSeatWeapon", new Class[0]);
        assertEquals(1, f.call(restoredWeapon, "getAmmoNum", new Class[0]));
        assertEquals(11, f.call(restoredWeapon, "getRestAllAmmoNum", new Class[0]));
        assertEquals("An old top-off timer must not block a chambered round", 0, f.integer(restoredWeapon, "countReloadWait"));

        pilot.openContainer = null;
        f.call(turret, "updateSupplyAmmo", new Class[0]);
        for (int shells = 12; shells > 0; --shells) {
            assertTrue((Boolean) f.call(weapon, "canUse", new Class[0]));
            f.field(shot, "result").setBoolean(shot, false);
            assertTrue((Boolean) f.call(weapon, "use", new Class[]{shot.getClass()}, shot));
            assertEquals(0, f.call(weapon, "getAmmoNum", new Class[0]));
            assertEquals(shells > 1 ? 3 : 0, f.integer(weapon, "countReloadWait"));
            for (int tick = 0; tick < 3; ++tick) f.call(turret, "updateWeapons", new Class[0]);
        }
        assertEquals(0, f.call(weapon, "getRestAllAmmoNum", new Class[0]));
        f.field(shot, "result").setBoolean(shot, false);
        assertFalse((Boolean) f.call(weapon, "use", new Class[]{shot.getClass()}, shot));
    }

    private static final class Fixture {
        final HeadlessLoader loader;
        final TestWorld world;
        final Object turret;
        final Object gunner;
        Fixture(float defaultYaw) throws Exception {
            this(defaultYaw, -360, 360);
        }
        Fixture(float defaultYaw, float minYaw, float maxYaw) throws Exception {
            this(defaultYaw, minYaw, maxYaw, 10);
        }
        Fixture(float defaultYaw, float minYaw, float maxYaw, float maxPitch) throws Exception {
            this("0,3,0.5,0,0,true,1," + defaultYaw + "," + minYaw + "," + maxYaw + ",-80," + maxPitch);
        }
        Fixture(String mount) throws Exception {
            this("test_cannon", mount);
        }
        Fixture(String weaponName, String mount) throws Exception {
            this(null, weaponName, mount);
        }
        Fixture(Fixture other, String weaponName, String mount) throws Exception {
            loader = other == null ? new HeadlessLoader() : other.loader;
            world = other == null ? new TestWorld() : other.world;
            Class<?> mod = type("mcheli.MCH_MOD");
            mod.getField("proxy").set(null, type("mcheli.MCH_CommonProxy").newInstance());
            type("mcheli.MCH_Config").getConstructor(String.class, String.class).newInstance(".", "unused.cfg");
            if (other == null) {
                world.getScoreboard().createTeam("wge_t1");
                world.getScoreboard().createTeam("wge_t2");
            }
            Object weapon = type("mcheli.weapon.MCH_WeaponInfo").getConstructor(String.class).newInstance(weaponName);
            load(weapon, "type", "machinegun2");
            load(weapon, "acceleration", "18");
            load(weapon, "round", "100");
            Field map = type("mcheli.weapon.MCH_WeaponInfoManager").getDeclaredField("map");
            map.setAccessible(true);
            ((Map) map.get(null)).put(weaponName, weapon);
            Object info = type("mcheli.vehicle.MCH_VehicleInfo").getConstructor(String.class).newInstance("test_vehicle");
            load(info, "addturretweapon", weaponName + "," + mount);
            ((Map) type("mcheli.vehicle.MCH_VehicleInfoManager").getField("map").get(null)).put("test_vehicle", info);
            turret = type(TestVehicle.class.getName()).getConstructor(World.class).newInstance(world);
            call(turret, "setAcInfo", new Class[]{type("mcheli.aircraft.MCH_AircraftInfo")}, info);
            call(turret, "setTypeName", new Class[]{String.class}, "test_vehicle");
            Object weapons = call(turret, "createWeapon", new Class[]{int.class}, 1);
            field(turret, "weapons").set(turret, weapons);
            call(((Object[]) weapons)[0], "setAmmoNum", new Class[]{int.class}, 100);
            field(turret, "currentWeaponID").set(turret, new int[]{0});
            ((Entity) turret).setPosition(0, 64, 0);
            gunner = newGunner("wge_t1");
            Object fast = type("mcheli.mob.MCH_GunnerInfo").getConstructor(String.class).newInstance("test_max_response");
            for (String setting : new String[]{"detectionrange=1000", "scaninterval=1", "reactionticks=0", "lookspeed=15",
                "trackingresponse=1", "aimerror=0", "firetolerance=1.5", "enableshortburst=false"}) {
                int equals = setting.indexOf('=');
                load(fast, setting.substring(0, equals), setting.substring(equals + 1));
            }
            registerProfile(fast);
            call(gunner, "applyProfile", new Class[]{type("mcheli.mob.MCH_GunnerInfo")}, fast);
            ((Entity) gunner).ridingEntity = (Entity) turret;
            ((Entity) turret).riddenByEntity = (Entity) gunner;
            world.loadedEntityList.add(turret);
        }
        Class<?> type(String name) throws Exception { return Class.forName(name, true, loader); }
        Object rotationSnapshot(Entity aircraft, float pitch, long millis) throws Exception {
            Object snapshot = type("mcheli.MCH_EntityInfo").getConstructor(int.class, String.class, String.class,
                String.class, double.class, double.class, double.class, double.class, double.class, double.class)
                .newInstance(aircraft.getEntityId(), "gunner_test", "test_plane", aircraft.getClass().getName(),
                    0D, 0D, 0D, 0D, 0D, 0D);
            field(snapshot, "aircraftUuid").set(snapshot, aircraft.getUniqueID());
            field(snapshot, "rotationPitch").setFloat(snapshot, pitch);
            field(snapshot, "lastUpdateTime").setLong(snapshot, millis);
            return snapshot;
        }
        void registerProfile(Object profile) throws Exception {
            Field map = type("mcheli.mob.MCH_GunnerInfoManager").getDeclaredField("map");
            map.setAccessible(true);
            ((Map) map.get(null)).put(value(profile, "name"), profile);
        }
        Object loadProfile(String name) throws Exception {
            Object profile = type("mcheli.mob.MCH_GunnerInfo").getConstructor(String.class).newInstance(name);
            try (InputStream input = getClass().getResourceAsStream("/assets/mcheli/gunners/" + name + ".txt")) {
                assertNotNull(input);
                BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.trim().startsWith(";")) continue;
                    int equals = line.indexOf('=');
                    if (equals > 0) load(profile, line.substring(0, equals).trim(), line.substring(equals + 1).trim());
                }
            }
            registerProfile(profile);
            return profile;
        }
        Object resolvedProfile() throws Exception {
            Method profile = gunner.getClass().getDeclaredMethod("profile");
            profile.setAccessible(true);
            return profile.invoke(gunner);
        }
        Object newGunner(String team) throws Exception {
            Object entity = type("mcheli.mob.MCH_EntityGunner").getConstructor(World.class).newInstance(world);
            call(entity, "setTeamName", new Class[]{String.class}, team);
            call(entity, "setTargetType", new Class[]{int.class}, 2);
            return entity;
        }
        Entity aircraft(String team, double x, double y, double z) throws Exception {
            Entity entity = (Entity) type("mcheli.helicopter.MCH_EntityHeli").getConstructor(World.class).newInstance(world);
            entity.setPosition(x, y, z);
            entity.riddenByEntity = (Entity) newGunner(team);
            world.loadedEntityList.add(entity);
            return entity;
        }
        Entity projectile(String type, String team, double x, double y, double z) throws Exception {
            Entity entity = (Entity) type(type).getConstructor(World.class).newInstance(world);
            Object info = type("mcheli.weapon.MCH_WeaponInfo").getConstructor(String.class).newInstance("projectile_test");
            load(info, "canbeintercepted", "true");
            call(entity, "setInfo", new Class[]{String.class, type("mcheli.weapon.MCH_WeaponInfo")}, "projectile_test", info);
            entity.setPosition(x, y, z);
            field(entity, "shootingEntity").set(entity, newGunner(team));
            world.loadedEntityList.add(entity);
            return entity;
        }
        void load(Object info, String key, String data) throws Exception { call(info, "loadItemData", new Class[]{String.class, String.class}, key, data); }
        Object call(Object target, String name, Class[] parameters, Object... args) throws Exception { return target.getClass().getMethod(name, parameters).invoke(target, args); }
        Field field(Object target, String name) throws Exception {
            for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
                try { Field f = type.getDeclaredField(name); f.setAccessible(true); return f; }
                catch (NoSuchFieldException ignored) { }
            }
            throw new NoSuchFieldException(name);
        }
        Object value(Object target, String name) throws Exception { return field(target, name).get(target); }
        int integer(Object target, String name) throws Exception { return ((Number) value(target, name)).intValue(); }
        void update() throws Exception {
            Method update = gunner.getClass().getDeclaredMethod("updateAAGunner");
            update.setAccessible(true);
            update.invoke(gunner);
        }
        void weaponTick() throws Exception {
            // Same rider capture then weapon-update ordering as the aircraft's server tick.
            Class<?> aircraft = type("mcheli.aircraft.MCH_EntityAircraft");
            aircraft.getField("lastRiderYaw").setFloat(turret, ((Entity) gunner).rotationYaw);
            aircraft.getField("lastRiderPitch").setFloat(turret, ((Entity) gunner).rotationPitch);
            call(turret, "updateWeapons", new Class[0]);
            update();
        }
        boolean enabled() throws Exception { return (Boolean) call(turret, "getGunnerStatus", new Class[0]); }
        int shots() throws Exception { return integer(turret, "shots"); }
        Object target() throws Exception { return value(gunner, "targetEntity"); }
        String status() throws Exception { return (String) value(gunner, "status"); }
    }

    public static class TestVehicle extends MCH_EntityVehicle {
        public int shots;
        EntityPlayer boardingRecipient;
        String boardingMessage;
        @Override protected void showBoardingMessage(EntityPlayer player, String message) {
            boardingRecipient = player;
            boardingMessage = message;
        }
        public TestVehicle(World world) { super(world); }
        @Override public boolean useCurrentWeapon(MCH_WeaponParam intent) {
            ++shots; return true;
        }
        public void saveAircraft(NBTTagCompound nbt) { super.writeEntityToNBT(nbt); }
        public void loadAircraft(NBTTagCompound nbt) { super.readEntityFromNBT(nbt); }
    }

    private static final class TestPlayer extends EntityPlayer {
        private String name;
        int inventoriesOpened;
        ItemStack held;
        private boolean sneaking;
        private UUID identity;
        TestPlayer(World world) { super(world, new GameProfile(UUID.randomUUID(), "test_player")); }
        static TestPlayer create(World world) throws Exception {
            // Player construction initializes Forge's full recipe registry, unavailable in this
            // headless fixture. Only interaction-facing state is needed by these tests.
            Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            singleton.setAccessible(true);
            TestPlayer player = (TestPlayer) ((sun.misc.Unsafe) singleton.get(null)).allocateInstance(TestPlayer.class);
            player.worldObj = world;
            player.identity = UUID.randomUUID();
            player.capabilities = new net.minecraft.entity.player.PlayerCapabilities();
            return player;
        }
        @Override public UUID getUniqueID() { return identity; }
        @Override public String getCommandSenderName() { return name == null ? "test_player" : name; }
        @Override public boolean isSneaking() { return sneaking; }
        @Override public void setSneaking(boolean value) { sneaking = value; }
        @Override public net.minecraft.item.ItemStack getCurrentEquippedItem() { return held; }
        @Override public net.minecraft.item.ItemStack getHeldItem() { return held; }
        @Override public void addChatMessage(IChatComponent message) { }
        @Override public boolean canCommandSenderUseCommand(int level, String command) { return false; }
        @Override public ChunkCoordinates getPlayerCoordinates() { return new ChunkCoordinates(0, 64, 0); }
        @Override public void displayGUIChest(net.minecraft.inventory.IInventory inventory) { ++inventoriesOpened; }
    }

    private static final class TestWorld extends World {
        private static final Block AIR = new Block(Material.air) {
            @Override public boolean canCollideCheck(int metadata, boolean stopOnLiquid) { return false; }
            @Override public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) { return null; }
        };
        private static final Block WALL = new Block(Material.rock) { };
        private static final Block PATH = new Block(Material.grass) {
            { this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.9375F, 1.0F); }
        };
        private static final Block SLAB = new Block(Material.rock) {
            { this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F); }
        };
        boolean[][] paths;
        int wallZ = Integer.MIN_VALUE;
        int floorY = Integer.MIN_VALUE;
        int riseZ = Integer.MAX_VALUE;
        Block rise = AIR;
        int blockQueries;
        boolean chunksLoaded = true;
        boolean blocked;
        int droppedEggs;
        final List<Entity> spawned = new ArrayList<Entity>();
        boolean rejectProjectileSpawns;
        TestWorld() {
            super(null, "gunner_test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() { }
                @Override public void calculateInitialWeather() { }
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() { }
        @Override public Block getBlock(int x, int y, int z) {
            ++blockQueries;
            if (y == floorY && paths != null && x >= 0 && x < paths.length
                    && z >= 0 && z < paths[x].length && paths[x][z]) return PATH;
            if (z == wallZ || y == floorY) return WALL;
            return z >= riseZ && y == floorY + 1 ? rise : AIR;
        }
        @Override public int getBlockMetadata(int x, int y, int z) { return 0; }
        @Override public boolean spawnEntityInWorld(Entity entity) {
            if (rejectProjectileSpawns) return false;
            spawned.add(entity);
            if (entity instanceof EntityItem) ++droppedEggs;
            return true;
        }
        @Override public boolean checkChunksExist(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) { return chunksLoaded; }
        @Override public boolean blockExists(int x, int y, int z) { return chunksLoaded; }
        List<Entity> loadedEntityList() { return loadedEntityList; }
        @Override public Entity getEntityByID(int id) {
            for (Entity entity : loadedEntityList()) if (entity.getEntityId() == id) return entity;
            return null;
        }
        @Override public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB bounds) {
            List<Entity> result = new ArrayList<Entity>();
            for (Entity entity : loadedEntityList()) if (entity != except && entity.boundingBox.intersectsWith(bounds)) result.add(entity);
            return result;
        }
        @Override public List getEntitiesWithinAABB(Class type, AxisAlignedBB bounds) {
            List<Entity> result = new ArrayList<>();
            for (Entity e : loadedEntityList()) if (type.isInstance(e) && e.boundingBox.intersectsWith(bounds)) result.add(e);
            return result;
        }
        @Override public MovingObjectPosition rayTraceBlocks(Vec3 from, Vec3 to) {
            return blocked ? new MovingObjectPosition(0, 0, 0, 0, from) : super.rayTraceBlocks(from, to);
        }
    }

    public static ClassLoader newAircraftTestLoader() {
        return new HeadlessLoader();
    }

    public static EntityPlayer newAircraftTestPilot(World world) throws Exception {
        return TestPlayer.create(world);
    }

    /** Isolates Forge's event-bus startup and substitutes mod discovery; production methods stay intact. */
    private static final class HeadlessLoader extends ClassLoader {
        HeadlessLoader() { super(MCH_GunnerEngagementTest.class.getClassLoader()); }
        @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            boolean fmur = name.startsWith("com.flansmod.") && System.getProperty("mcheli.test.fmurClasses") != null;
            if (!fmur && !name.startsWith("mcheli.") && !name.equals("cpw.mods.fml.common.Loader")) return super.loadClass(name, resolve);
            Class<?> existing = findLoadedClass(name);
            if (existing == null) {
                try {
                    byte[] bytes;
                    if (name.equals("cpw.mods.fml.common.Loader")) {
                        ClassWriter writer = new ClassWriter(0);
                        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
                        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "isModLoaded", "(Ljava/lang/String;)Z", null, null);
                        method.visitCode(); method.visitLdcInsn("wgevents"); method.visitVarInsn(Opcodes.ALOAD, 0);
                        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
                        method.visitInsn(Opcodes.IRETURN); method.visitMaxs(2, 1); method.visitEnd(); writer.visitEnd();
                        bytes = writer.toByteArray();
                    } else {
                        try (InputStream input = fmur ? java.nio.file.Files.newInputStream(java.nio.file.Paths.get(
                                System.getProperty("mcheli.test.fmurClasses"), name.replace('.', '/') + ".class"))
                                : getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (input == null) throw new ClassNotFoundException(name);
                            ClassReader reader = new ClassReader(input);
                            ClassWriter writer = new ClassWriter(0);
                            reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
                                @Override public void visitEnd() {
                                    // Forge's event transformer supplies this override in-game.
                                    if (name.equals("com.flansmod.common.eventhandlers.BulletHitEvent")) {
                                        MethodVisitor method = super.visitMethod(Opcodes.ACC_PUBLIC, "isCancelable", "()Z", null, null);
                                        method.visitCode(); method.visitInsn(Opcodes.ICONST_1); method.visitInsn(Opcodes.IRETURN);
                                        method.visitMaxs(1, 1); method.visitEnd();
                                    }
                                    super.visitEnd();
                                }
                                @Override public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions) {
                                    if (name.equals("mcheli.wrapper.W_Network")) {
                                        if (method.equals("<clinit>")) return null;
                                        if (method.equals("sendToAllAround")) {
                                            MethodVisitor stub = super.visitMethod(access, method, descriptor, signature, exceptions);
                                            stub.visitCode();
                                            stub.visitInsn(Opcodes.RETURN);
                                            stub.visitMaxs(0, 4);
                                            stub.visitEnd();
                                            return null;
                                        }
                                    }
                                    return (name.equals("mcheli.MCH_MOD") || name.equals("com.flansmod.common.FlansMod")) && method.equals("<clinit>") ? null
                                        : super.visitMethod(access, method, descriptor, signature, exceptions);
                                }
                            }, 0);
                            bytes = writer.toByteArray();
                        }
                    }
                    existing = defineClass(name, bytes, 0, bytes.length);
                } catch (Exception failure) { throw new ClassNotFoundException(name, failure); }
            }
            if (resolve) resolveClass(existing);
            return existing;
        }
    }
}
