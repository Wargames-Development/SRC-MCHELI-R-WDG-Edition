package mcheli.weapon;

import mcheli.MCH_Config;
import mcheli.mob.MCH_EntityGunner;
import mcheli.ship.MCH_EntityShip;
import net.minecraft.entity.Entity;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.util.ArrayList;

import static org.junit.Assert.*;

public class MCH_ProjectileCollisionTest {
    @Test public void catchesMissileCrossingBetweenStaticEndpointBoxes() {
        Vec3 from = Vec3.createVectorHelper(0, 0, 0);
        Vec3 to = Vec3.createVectorHelper(10, 0, 0);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(4.5, -0.5, -5.5, 5.5, 0.5, -4.5);
        assertNull(box.calculateIntercept(from, to));
        assertNull(box.getOffsetBoundingBox(0, 0, 10).calculateIntercept(from, to));
        MovingObjectPosition hit = MCH_ProjectileCollision.sweep(box, from, to, 0, 0, 10);
        assertNotNull(hit);
        assertTrue(hit.hitVec.xCoord >= 4.5D && hit.hitVec.xCoord <= 5.5D);
        assertEquals(0.0D, hit.hitVec.zCoord, 0.0D);
    }

    @Test public void catchesHeadOnAndInsideBoxButRejectsParallelMiss() {
        Vec3 from = Vec3.createVectorHelper(0, 0, 0);
        Vec3 to = Vec3.createVectorHelper(10, 0, 0);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(9.5, -0.5, -0.5, 10.5, 0.5, 0.5);
        assertEquals(4.75D, MCH_ProjectileCollision.sweep(box, from, to, -10, 0, 0).hitVec.xCoord, 1.0E-8D);
        assertNull(MCH_ProjectileCollision.sweep(box.getOffsetBoundingBox(0, 3, 0), from, to, 10, 0, 0));
        AxisAlignedBB surrounding = AxisAlignedBB.getBoundingBox(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
        assertEquals(0.0D, MCH_ProjectileCollision.sweep(surrounding, from, to, 10, 0, 0).hitVec.xCoord, 0.0D);
    }

    @Test public void missileBoxIsCenteredOnItsRealPositionAndRepairedAfterRawSpawnOffset() {
        TestWorld world = new TestWorld();
        MCH_EntityRocket missile = new MCH_EntityRocket(world);
        missile.setPosition(10, 20, 30);
        assertEquals(20.0D, (missile.boundingBox.minY + missile.boundingBox.maxY) * 0.5D, 0.0D);
        missile.posX += 5.0D;
        MCH_EntityBullet round = new MCH_EntityBullet(world);
        round.getProjectileCollision(missile, Vec3.createVectorHelper(14, 20, 30), Vec3.createVectorHelper(16, 20, 30));
        assertEquals(15.0D, (missile.boundingBox.minX + missile.boundingBox.maxX) * 0.5D, 0.0D);
        assertEquals(20.0D, (missile.boundingBox.minY + missile.boundingBox.maxY) * 0.5D, 0.0D);
    }

    @Test public void collisionResultDoesNotDependOnWhichProjectileUpdatedFirst() throws Exception {
        TestWorld world = new TestWorld();
        MCH_EntityRocket missile = new MCH_EntityRocket(world);
        MCH_EntityBullet round = new MCH_EntityBullet(world);
        Vec3 from = Vec3.createVectorHelper(0, 20, 0);
        Vec3 to = Vec3.createVectorHelper(10, 20, 0);
        missile.setPosition(5, 20, -5);
        missile.motionZ = 10;
        MovingObjectPosition before = round.getProjectileCollision(missile, from, to);
        missile.prevPosX = 5;
        missile.prevPosY = 20;
        missile.prevPosZ = -5;
        missile.setPosition(5, 20, 5);
        java.lang.reflect.Field tick = MCH_EntityBaseBullet.class.getDeclaredField("lastMovementWorldTick");
        tick.setAccessible(true);
        tick.setLong(missile, world.getTotalWorldTime());
        MovingObjectPosition after = round.getProjectileCollision(missile, from, to);
        assertNotNull(before);
        assertNotNull(after);
        assertEquals(before.hitVec.xCoord, after.hitVec.xCoord, 1.0E-8D);
        assertEquals(before.hitVec.zCoord, after.hitVec.zCoord, 1.0E-8D);
    }

    @Test public void thrownRoundOnlyImpactsEnabledMissileAtItsActualPosition() {
        TestWorld world = new TestWorld();
        TestRocket missile = new TestRocket(world);
        missile.setPosition(10.25, 20.5, 30.75);
        MCH_WeaponInfo info = new MCH_WeaponInfo("damage_test");
        missile.setInfo("damage_test", info);
        MCH_EntityBullet round = new MCH_EntityBullet(world);
        DamageSource damage = DamageSource.causeThrownDamage(round, new MCH_EntityGunner(world));
        assertFalse(missile.attackEntityFrom(damage, 1));
        assertNull(missile.impact);
        info.canBeIntercepted = true;
        assertTrue(missile.attackEntityFrom(damage, 1));
        assertEquals(10.25D, missile.impact.hitVec.xCoord, 0.0D);
        assertEquals(20.5D, missile.impact.hitVec.yCoord, 0.0D);
        assertEquals(30.75D, missile.impact.hitVec.zCoord, 0.0D);
    }

    @Test public void navalRoundKeepsMissileHitsBeyondOrdinaryDamageCutoff() throws Throwable {
        ClassLoader loader = mcheli.mob.MCH_GunnerEngagementTest.newAircraftTestLoader();
        try {
            loader.loadClass(getClass().getName()).getMethod("checkNavalRounds").invoke(null);
        } catch (java.lang.reflect.InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    public static void checkNavalRounds() {
        mcheli.MCH_MOD.proxy = new mcheli.MCH_CommonProxy();
        new MCH_Config(".", "unused.cfg");
        TestWorld world = new TestWorld();
        MCH_EntityShip ship = new MCH_EntityShip(world);
        MCH_WeaponInfo gun = new MCH_WeaponInfo("ship_gun");
        gun.loadItemData("type", "MachineGun2");
        gun.loadItemData("bulletdecay", "Segmented, 290, 0.05, 325, 0");
        MCH_WeaponInfo ammo = new MCH_WeaponInfo("incoming");
        TestRocket missile = new TestRocket(world);
        missile.setInfo(ammo.name, ammo);
        Entity ordinary = new MCH_EntityGunner(world);
        for (int range : new int[]{100, 300, 350}) {
            Vec3 hit = Vec3.createVectorHelper(0, 64, range);
            missile.setPosition(0, 64, range);
            ordinary.setPosition(0, 64, range);
            TestRound round = new TestRound(world, ship, gun);
            round.onImpact(new MovingObjectPosition(ordinary, hit), 1F);
            float expected = range == 100 ? 1F : range == 300 ? 0.05F : 0F;
            assertEquals(expected, round.direct, 0F);

            round = new TestRound(world, ship, gun);
            round.setPosition(0, 64, range);
            round.explosionPower = 1;
            round.onUpdateTimeout();
            assertEquals(expected, round.blast, 0F);

            round = new TestRound(world, ship, gun);
            ammo.canBeIntercepted = false;
            missile.impact = null;
            round.onImpact(new MovingObjectPosition(missile, hit), 1F);
            assertNull(missile.impact);
            ammo.canBeIntercepted = true;
            round.onImpact(new MovingObjectPosition(missile, hit), 1F);
            assertNotNull(missile.impact);
            assertEquals(1F, round.direct, 0F);
        }
    }

    @Test public void terrainClippedRayDoesNotAdvanceTargetThroughTheRestOfTheTick() {
        TestWorld world = new TestWorld();
        MCH_EntityRocket missile = new MCH_EntityRocket(world);
        MCH_EntityBullet round = new MCH_EntityBullet(world);
        round.motionX = 10;
        missile.setPosition(4, 20, -8);
        missile.motionZ = 10;
        Vec3 from = Vec3.createVectorHelper(0, 20, 0);
        Vec3 clippedEnd = Vec3.createVectorHelper(5, 20, 0);
        assertNotNull(MCH_ProjectileCollision.sweep(missile.boundingBox.expand(0.3, 0.3, 0.3), from, clippedEnd, 0, 0, 10));
        assertNull(round.getProjectileCollision(missile, from, clippedEnd));
    }

    @Test public void interceptionRequiresTargetFlagAndRejectsFriendlyOrUnknownMissiles() {
        TestWorld world = new TestWorld();
        MCH_EntityGunner gunner = new MCH_EntityGunner(world);
        gunner.setTeamName("wge_t1");
        gunner.setTargetType(MCH_EntityGunner.TARGET_AA_AMMO);
        MCH_EntityGunner enemy = new MCH_EntityGunner(world);
        enemy.setTeamName("wge_t2");
        MCH_EntityRocket missile = new MCH_EntityRocket(world);
        MCH_WeaponInfo missileInfo = new MCH_WeaponInfo("missile_test");
        missile.setInfo("missile_test", missileInfo);
        missile.shootingEntity = enemy;
        missile.shootingAircraft = enemy;
        MCH_EntityBullet round = new MCH_EntityBullet(world);
        MCH_WeaponInfo roundInfo = new MCH_WeaponInfo("round_test");
        round.setInfo("round_test", roundInfo);
        round.shootingEntity = gunner;
        round.shootingAircraft = gunner;
        MCH_Config.IgnoreBulletHitList = new ArrayList();
        assertFalse(gunner.isHostileMissile(missile, null));
        assertFalse(round.canBeCollidedEntity(missile));
        missileInfo.canBeIntercepted = true;
        assertTrue(gunner.isHostileMissile(missile, null));
        assertTrue(round.canBeCollidedEntity(missile));
        assertFalse("Interception must not require the attacking round flag", roundInfo.canBeIntercepted);
        enemy.setTeamName("wge_t1");
        assertFalse(round.canBeCollidedEntity(missile));
        enemy.setTeamName("");
        assertFalse(round.canBeCollidedEntity(missile));
    }

    @Test public void interceptorRequiresInboundOptedInMissilesInBothCollisionOrders() {
        TestWorld world = new TestWorld();
        MCH_Config.IgnoreBulletHitList = new ArrayList();
        MCH_EntityAAMissile interceptor = new MCH_EntityAAMissile(world);
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("interceptor");
        weapon.loadItemData("CanLockMissile", "true");
        weapon.loadItemData("InterceptIncomingMissiles", "true");
        weapon.loadItemData("AirTargetsOnly", "true");
        weapon.canBeIntercepted = true;
        assertTrue(weapon.interceptIncomingMissiles);
        interceptor.setInfo("interceptor", weapon);
        interceptor.shootingAircraft = new MCH_EntityGunner(world);
        interceptor.shootingEntity = interceptor.shootingAircraft;
        MCH_EntityASMissile incoming = new MCH_EntityASMissile(world);
        MCH_WeaponInfo ammo = new MCH_WeaponInfo("missile");
        incoming.setInfo("missile", ammo);
        incoming.setPosition(100, 0, 0);
        incoming.motionX = -4;
        interceptor.setTargetEntity(incoming);
        assertNull(interceptor.targetEntity);
        assertFalse(interceptor.canBeCollidedEntity(incoming));
        assertFalse(incoming.canBeCollidedEntity(interceptor));
        ammo.canBeIntercepted = true;
        incoming.motionX = 4;
        interceptor.setTargetEntity(incoming);
        assertNull(interceptor.targetEntity);
        incoming.motionX = -4;
        incoming.isBomblet = 1;
        interceptor.setTargetEntity(incoming);
        assertNull(interceptor.targetEntity);
        incoming.isBomblet = 0;
        incoming.shootingAircraft = interceptor.shootingAircraft;
        interceptor.setTargetEntity(incoming);
        assertNull(interceptor.targetEntity);
        incoming.shootingAircraft = null;
        interceptor.setTargetEntity(incoming);
        assertSame(incoming, interceptor.targetEntity);
        assertTrue(interceptor.canBeCollidedEntity(incoming));
        ammo.canBeIntercepted = false;
        assertFalse(interceptor.canBeCollidedEntity(incoming));
        interceptor.guidanceToTarget(100, 0, 0);
        assertNull(interceptor.targetEntity);
    }

    @Test public void interceptorLeadsCrossingTargetAndKeepsRealContactInCone() {
        TestWorld world = new TestWorld();
        MCH_EntityAAMissile interceptor = new MCH_EntityAAMissile(world);
        MCH_WeaponInfo weapon = new MCH_WeaponInfo("interceptor");
        weapon.interceptIncomingMissiles = weapon.canLockMissile = true;
        weapon.loadItemData("PredictTargetPos", "true");
        weapon.turningFactor = 1;
        weapon.maxDegreeOfMissile = 30;
        interceptor.setInfo("interceptor", weapon);
        interceptor.shootingAircraft = new MCH_EntityGunner(world);
        interceptor.motionX = interceptor.acceleration = 5;
        MCH_EntityATMissile target = new MCH_EntityATMissile(world);
        MCH_WeaponInfo ammo = new MCH_WeaponInfo("incoming");
        ammo.canBeIntercepted = true;
        target.setInfo("incoming", ammo);
        target.setPosition(100, 0, 0);
        target.motionX = -1;
        target.motionZ = 1.5;
        target.accelerationFactor = 2;
        interceptor.setTargetEntity(target);
        interceptor.guidanceToTarget(100, 0, 0);
        assertSame(target, interceptor.targetEntity);
        // Both paths meet at (66.67, 0, 50) after 16.67 ticks.
        assertEquals(4, interceptor.motionX, 1E-5);
        assertEquals(3, interceptor.motionZ, 1E-5);
        interceptor.motionX = 5;
        interceptor.motionZ = 0;
        weapon.predictTargetPos = false;
        interceptor.guidanceToTarget(100, 0, 0);
        assertEquals(0, interceptor.motionZ, 1E-5);
    }

    @Test public void missileFuseUsesOnlyThisTicksClosestApproach() {
        TestWorld world = new TestWorld();
        MCH_EntityAAMissile interceptor = new MCH_EntityAAMissile(world);
        interceptor.motionX = 5;
        MCH_EntityASMissile target = new MCH_EntityASMissile(world);
        target.motionX = -10;
        target.setPosition(100, 0, 0);
        assertEquals(-1, interceptor.missileFuseTime(target, 18), 0);
        target.setPosition(12, 0, 3);
        assertEquals(0.8D, interceptor.missileFuseTime(target, 4), 1E-6);
        assertEquals(-1, interceptor.missileFuseTime(target, 2), 0);
    }

    @Test public void cancelledMissileSpawnRunsDeathCleanup() {
        TestWorld world = new TestWorld();
        MCH_EntityATMissile missile = new MCH_EntityATMissile(world);
        assertFalse(missile.spawnProjectile());
        assertTrue(missile.isDead);
        world.allowSpawn = true;
        MCH_EntityASMissile accepted = new MCH_EntityASMissile(world);
        assertTrue(accepted.spawnProjectile());
        assertFalse(accepted.isDead);
    }

    private static final class TestWorld extends World {
        boolean allowSpawn;
        @Override public boolean spawnEntityInWorld(Entity entity) { return allowSpawn; }
        TestWorld() {
            super(null, "projectile_test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() { }
                @Override public void calculateInitialWeather() { }
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override public void calculateInitialSkylight() { }
        @Override public boolean handleMaterialAcceleration(AxisAlignedBB box, net.minecraft.block.material.Material material, Entity entity) { return false; }
    }

    private static final class TestRound extends MCH_EntityBullet {
        float direct = -1F;
        float blast;
        TestRound(World world, Entity ship, MCH_WeaponInfo info) {
            super(world, 0, 64, 0, 0, 0, 1, 0, 0, 18);
            setInfo(info.name, info);
            setPower(7);
            shootingAircraft = ship;
        }
        @Override public void onImpactEntity(Entity target, float factor, Vec3 hit) {
            direct = factor;
            if (target instanceof TestRocket) super.onImpactEntity(target, factor, hit);
        }
        @Override public mcheli.MCH_Explosion.ExplosionResult newExplosion(double x, double y, double z,
                float strength, float terrain, boolean water) {
            blast = strength;
            return null;
        }
    }

    private static final class TestRocket extends MCH_EntityRocket {
        MovingObjectPosition impact;
        TestRocket(World world) { super(world); }
        @Override protected void onImpact(MovingObjectPosition hit, float damage) { impact = hit; }
    }
}
