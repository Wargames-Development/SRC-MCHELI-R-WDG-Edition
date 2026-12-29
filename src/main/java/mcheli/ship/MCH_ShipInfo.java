package mcheli.ship;

import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_AircraftInfo;
import net.minecraft.item.Item;

public class MCH_ShipInfo extends MCH_AircraftInfo {
    public MCH_ItemShip item;
    public boolean breakLilyPads;
    public boolean useGunnerCameras;
    final MCH_ShipDeck deck = new MCH_ShipDeck();

    @Override
    public void loadItemData(String item, String data) {
        if ("AddDeckSection".equalsIgnoreCase(item)) {
            String[] values = data.split(",", -1);
            if (values.length != 3) throw new IllegalArgumentException("Expected deck Z, half width, height");
            deck.add(toDouble(values[0]), toDouble(values[1]), toDouble(values[2]));
        } else if ("Helipad".equalsIgnoreCase(item)) {
            String[] values = data.split(",", -1);
            if (values.length != 2) throw new IllegalArgumentException("Expected helipad aft Z, forward Z");
            deck.setHelipad(toDouble(values[0]), toDouble(values[1]));
        } else if ("PlaneRunway".equalsIgnoreCase(item)) {
            String[] values = data.split(",", -1);
            if (values.length != 2) throw new IllegalArgumentException("Expected runway aft Z, forward Z");
            deck.setRunway(toDouble(values[0]), toDouble(values[1]));
        } else if ("BreakLilyPads".equalsIgnoreCase(item)) {
            breakLilyPads = toBool(data);
        } else if ("UseGunnerCameras".equalsIgnoreCase(item)) {
            useGunnerCameras = toBool(data);
        } else {
            super.loadItemData(item, data);
        }
    }

    @Override
    public void preReload() {
        super.preReload();
        breakLilyPads = false;
        useGunnerCameras = false;
        deck.clear();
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
        deck.validate();
        if (!super.isValidData()) return false;
        allAircraftInfo.put(name, this);
        return true;
    }

    @Override
    public void postReload() {
        MCH_MOD.proxy.registerModelsShip(name, true);
    }
}
