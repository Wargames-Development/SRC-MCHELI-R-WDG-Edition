package mcheli.aircraft;

import mcheli.wrapper.W_Item;

public class MCH_ItemFuel extends W_Item {

    public MCH_ItemFuel(int itemID) {
        super(itemID);
        this.setMaxDamage(600);
        this.setMaxStackSize(1);
        this.setNoRepair();
        this.setFull3D();
    }

}
