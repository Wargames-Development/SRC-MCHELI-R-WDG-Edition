package mcheli.ship;

import mcheli.aircraft.MCH_ItemAircraft;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class MCH_ItemShip extends MCH_ItemAircraft {
    private final MCH_ShipInfo info;

    public MCH_ItemShip(MCH_ShipInfo info) {
        super(info.itemID);
        this.info = info;
        setMaxStackSize(1);
        setMaxDamage(info.maxHp);
    }

    @Override
    public MCH_ShipInfo getAircraftInfo() {
        return info;
    }

    @Override
    public MCH_EntityShip createAircraft(World world, double x, double y, double z, ItemStack stack) {
        MCH_EntityShip ship = new MCH_EntityShip(world);
        ship.setTypeName(info.name);
        ship.setPosition(x, y + ship.yOffset, z);
        ship.prevPosX = x;
        ship.prevPosY = ship.posY;
        ship.prevPosZ = z;
        ship.camera.setPosition(x, ship.posY, z);
        if (!world.isRemote) ship.setTextureName(info.getTextureName());
        return ship;
    }
}
