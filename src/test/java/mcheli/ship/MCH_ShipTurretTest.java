package mcheli.ship;

import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.weapon.MCH_WeaponASMissile;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponDummy;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponMachineGun2;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.junit.Test;

import static org.junit.Assert.*;

public class MCH_ShipTurretTest {
    @Test public void bridgeCanMarkOnlyWithAGpsMissileSelected() throws Exception {
        Ship ship = allocate(Ship.class);
        ship.info = new MCH_ShipInfo("test_destroyer");
        ship.info.loadItemData("addseat", "0, 17, -5");
        ship.worldObj = allocate(WorldServer.class);
        EntityPlayerMP pilot = allocate(EntityPlayerMP.class);
        pilot.setEntityId(1);
        ship.riddenByEntity = pilot;
        Vec3 origin = Vec3.createVectorHelper(0, 0, 0);
        MCH_WeaponInfo gps = new MCH_WeaponInfo("gps_ddg51_ugm109");
        gps.loadItemData("IsGPSMissile", "true");
        ship.weapons = new MCH_WeaponSet[]{
            new MCH_WeaponSet(new MCH_WeaponDummy(ship.worldObj, origin, 0, -90, "radar_ddg51_ugm109", null)),
            new MCH_WeaponSet(new MCH_WeaponASMissile(ship.worldObj, origin, 0, -90, gps.name, gps))
        };

        assertFalse(ship.getIsGunnerMode(pilot));
        ship.selectBridgeWeapon(-1);
        assertFalse(ship.canCreateGpsWaypoint(pilot));
        ship.selectBridgeWeapon(1);
        assertTrue(ship.canCreateGpsWaypoint(pilot));
        assertFalse(ship.canCreateGpsWaypoint(allocate(EntityPlayerMP.class)));
        ship.selectBridgeWeapon(0);
        assertFalse(ship.canCreateGpsWaypoint(pilot));
        ship.selectBridgeWeapon(1);
        ship.setDespawnCount(1);
        assertFalse(ship.canCreateGpsWaypoint(pilot));
    }

    @Test public void gunFollowsOperatorAtTankRateAndFiresAlongTheBarrel() throws Exception {
        Ship ship = allocate(Ship.class);
        ship.info = new MCH_ShipInfo("ship");
        ship.worldObj = allocate(WorldServer.class);
        ship.rotationYaw = 30;
        ship.lastRiderYaw = -105;
        EntityPlayerMP operator = allocate(EntityPlayerMP.class);
        operator.rotationYaw = 120;
        operator.rotationPitch = -40;
        MCH_WeaponInfo info = new MCH_WeaponInfo("gun");
        info.type = "machinegun2";
        info.shipBarrelLength = 3;
        MCH_WeaponBase gun = new MCH_WeaponMachineGun2(ship.worldObj,
            Vec3.createVectorHelper(0, 0, 0), 0, 0, "gun", info);
        ship.set = new MCH_WeaponSet(gun);
        assertTrue(MCH_WeaponSet.usesGroundTurretAim(ship, gun));
        MCH_AircraftInfo.Weapon mount = ship.info.new Weapon(0, 0, 0, 0, 0, 0, 0, 0,
            false, 1, 0, -360, 360, -35, 10, false);
        ship.set.updateGroundTurretAim(ship, mount, operator);
        assertEquals(3F, ship.set.rotationYaw, 0.001F);
        assertEquals(-2.01F, ship.set.rotationPitch, 0.001F);
        for (int tick = 0; tick < 40; tick++) ship.set.updateGroundTurretAim(ship, mount, operator);
        assertEquals(90F, ship.set.rotationYaw, 0.01F);
        assertEquals(-35F, ship.set.rotationPitch, 0.01F);
        Vec3 dir = ship.set.getTurretDirection(ship, gun, 1);
        Vec3 muzzle = gun.getShotPos(ship);
        assertEquals(dir.xCoord * 3, muzzle.xCoord, 0.001);
        assertEquals(dir.yCoord * 3, muzzle.yCoord, 0.001);
        assertEquals(dir.zCoord * 3, muzzle.zCoord, 0.001);
        info.type = "torpedo";
        assertFalse(MCH_WeaponSet.usesGroundTurretAim(ship, gun));
    }

    @Test public void sideGunsStayOnTheirOwnSideAcrossTheStern() throws Exception {
        Ship ship = allocate(Ship.class);
        ship.info = new MCH_ShipInfo("ship");
        ship.lastRiderYaw = 95;
        EntityPlayerMP operator = allocate(EntityPlayerMP.class);
        for (int side : new int[]{-1, 1}) {
            MCH_AircraftInfo.Weapon mount = ship.info.new Weapon(0, 0, 0, 0, 0, 0, 0, 0,
                false, 1, 0, side < 0 ? -180 : 0, side < 0 ? 0 : 180, -50, 20, false);
            MCH_WeaponSet set = allocate(MCH_WeaponSet.class);
            set.rotationYaw = side * 179;
            operator.rotationYaw = -side * 175;
            for (int tick = 0; tick < 4; tick++) set.updateGroundTurretAim(ship, mount, operator);
            assertEquals(180F, Math.abs(set.rotationYaw), 0.01F);
            operator.rotationYaw = side * 90;
            set.updateGroundTurretAim(ship, mount, operator);
            assertEquals(side * 177F, set.rotationYaw, 0.01F);
        }
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe)field.get(null)).allocateInstance(type));
    }

    private static class Ship extends MCH_EntityShip {
        MCH_ShipInfo info;
        MCH_WeaponSet set;
        Ship(World world) { super(world); }
        void selectBridgeWeapon(int id) { currentWeaponID = new int[]{id}; }
        @Override public MCH_ShipInfo getAcInfo() { return info; }
        @Override public MCH_WeaponSet getWeaponByName(String name) { return set; }
    }
}
