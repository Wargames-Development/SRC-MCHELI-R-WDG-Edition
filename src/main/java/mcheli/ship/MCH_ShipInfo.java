package mcheli.ship;

import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_AircraftInfo;
import net.minecraft.item.Item;

public class MCH_ShipInfo extends MCH_AircraftInfo {
    public MCH_ItemShip item;
    public boolean breakLilyPads;

    @Override
    public void loadItemData(String item, String data) {
        if ("BreakLilyPads".equalsIgnoreCase(item)) {
            breakLilyPads = toBool(data);
        } else {
            super.loadItemData(item, data);
        }
    }

    @Override
    public void preReload() {
        super.preReload();
        breakLilyPads = false;
    }

    public MCH_ShipInfo(String name) {
        super(name);
        isFloat = true;
        enableBack = true;
    }

    @Override
    public Item getItem() {
        return item;
    }

    @Override
    public String getDirectoryName() {
        return "ships";
    }

    @Override
    public String getKindName() {
        return "ship";
    }

    @Override
    public float getMaxSpeed() {
        return 2.0F;
    }

    @Override
    public float toFloat(String value) {
        float number = super.toFloat(value);
        if (!Float.isFinite(number)) throw new IllegalArgumentException("Invalid ship value " + value);
        return number;
    }

    @Override
    public float toFloat(String value, float min, float max) {
        return Math.max(min, Math.min(max, toFloat(value)));
    }

    @Override
    public double toDouble(String value) {
        double number = super.toDouble(value);
        if (!Double.isFinite(number)) throw new IllegalArgumentException("Invalid ship value " + value);
        return number;
    }

    @Override
    public boolean isValidData() throws Exception {
        if (!super.isValidData()) return false;
        allAircraftInfo.put(name, this);
        return true;
    }

    @Override
    public void postReload() {
        MCH_MOD.proxy.registerModelsShip(name, true);
    }
}
