package mcheli.ship;

import mcheli.MCH_CommonProxy;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_AircraftGuiContainer;
import mcheli.aircraft.MCH_ItemFuel;
import mcheli.mob.MCH_GunnerEngagementTest;
import mcheli.weapon.MCH_WeaponDummy;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.lang.reflect.InvocationTargetException;

import static org.junit.Assert.*;

public class MCH_ShipInventoryTest {
    @Test public void bridgeCanServiceStationaryShip() throws Throwable {
        ClassLoader loader = MCH_GunnerEngagementTest.newAircraftTestLoader();
        try {
            loader.loadClass(getClass().getName()).getMethod("runScenario").invoke(null);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    public static void runScenario() throws Exception {
        MCH_MOD.proxy = new MCH_CommonProxy();
        new MCH_Config(".", "unused.cfg");
        World world = new WaterWorld();
        MCH_EntityShip ship = new MCH_EntityShip(world);
        MCH_ShipInfo info = new MCH_ShipInfo("test_destroyer");
        info.loadItemData("addseat", "0, 17.3, -5.6");
        info.loadItemData("floatoffset", "-0.4");
        ship.setAcInfo(info);
        ship.onAcInfoReloaded();
        ship.setPosition(50, 63.7, -100);
        ship.setRotYaw(135);
        MCH_WeaponInfo ammo = new MCH_WeaponInfo("test_sam");
        ammo.round = ammo.maxAmmo = 32;
        ammo.suppliedNum = 4;
        ship.weapons = new MCH_WeaponSet[]{new MCH_WeaponSet(new MCH_WeaponDummy(world,
            Vec3.createVectorHelper(0, 0, 0), 0, 0, ammo.name, ammo))};
        EntityPlayer pilot = MCH_GunnerEngagementTest.newAircraftTestPilot(world);
        pilot.inventory = new InventoryPlayer(pilot);
        MCH_WeaponInfo.RoundItem cost = ammo.new RoundItem(4, "test_supply", 0);
        cost.itemStack = new ItemStack(new Item());
        ammo.roundItems.add(cost);
        pilot.inventory.mainInventory[0] = new ItemStack(cost.itemStack.getItem(), 8);
        ship.riddenByEntity = pilot;
        pilot.ridingEntity = ship;
        Vec3 helm = ship.getTransformedPosition(0, 16.8, -5.6);
        pilot.posX = helm.xCoord;
        pilot.posY = helm.yCoord;
        pilot.posZ = helm.zCoord;
        MCH_AircraftGuiContainer menu = new MCH_AircraftGuiContainer(pilot, ship);
        pilot.openContainer = menu;
        assertTrue(pilot.getDistanceSqToEntity(ship) > 144);
        assertTrue(menu.canInteractWith(pilot));
        ItemStack fuel = new ItemStack(new MCH_ItemFuel(0));
        pilot.inventory.mainInventory[9] = fuel;
        menu.transferStackInSlot(pilot, menu.getInventoryStartIndex());
        assertSame(fuel, ship.getGuiInventory().getFuelSlotItemStack(0));
        assertNull(pilot.inventory.mainInventory[9]);
        assertFalse(ship.isInWater());
        assertEquals(0.6, ship.getWaterDepth(), 0.001);
        assertTrue(ship.canPlayerSupplyAmmo(pilot, 0));
        ship.requestWeaponReload(pilot, 0);
        ship.updateSupplyAmmo();
        MCH_WeaponSet sam = ship.getWeapon(0);
        assertEquals(4, sam.getAmmoNum() + sam.getRestAllAmmoNum());
        assertEquals(4, pilot.inventory.mainInventory[0].stackSize);
        ship.motionZ = 0.2;
        assertFalse(ship.canPlayerSupplyAmmo(pilot, 0));
        ship.motionZ = 0;
        pilot.posX += 13;
        assertFalse(menu.canInteractWith(pilot));
        assertFalse(ship.canPlayerSupplyAmmo(pilot, 0));
        pilot.posX = helm.xCoord;
        pilot.ridingEntity = null;
        assertFalse(menu.canInteractWith(pilot));
        assertFalse(ship.canPlayerSupplyAmmo(pilot, 0));
    }

    private static final class WaterWorld extends World {
        WaterWorld() {
            super(null, "test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() {}
                @Override public void calculateInitialWeather() {}
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }

        @Override public boolean isAABBInMaterial(AxisAlignedBB box, Material material) {
            return material == Material.water && box.minY < 64;
        }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public void calculateInitialSkylight() {}
    }
}
