package mcheli.ship;

import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_AircraftInfo;
import net.minecraft.item.Item;

import java.util.ArrayList;
import java.util.List;

public class MCH_ShipInfo extends MCH_AircraftInfo {
    public MCH_ItemShip item;
    public boolean breakLilyPads;
    public boolean useGunnerCameras;
    public int radarIlluminationChannels;
    final MCH_ShipDeck deck = new MCH_ShipDeck();
    final List<Double> bays = new ArrayList<>();
    final List<Lift> lifts = new ArrayList<>();
    double floor, halfWidth, aft, forward;

    static final class Lift {
        final double x, z, platform, hatchX, hatchZ;

        Lift(double x, double z, double platform, double hatchX, double hatchZ) {
            this.x = x;
            this.z = z;
            this.platform = platform;
            this.hatchX = hatchX;
            this.hatchZ = hatchZ;
        }
    }

    boolean inside(double x, double z) {
        return halfWidth > 0 && Math.abs(x) <= halfWidth && z >= aft && z <= forward;
    }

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
        } else if ("HangarDeck".equalsIgnoreCase(item)) {
            String[] v = data.split(",", -1);
            if (v.length != 4) throw new IllegalArgumentException("Expected floor Y, half width, aft Z, forward Z");
            floor = toDouble(v[0]);
            halfWidth = toDouble(v[1]);
            aft = toDouble(v[2]);
            forward = toDouble(v[3]);
            if (floor <= 0 || halfWidth < 11 || aft >= forward) throw new IllegalArgumentException("Invalid hangar");
        } else if ("AddHangarLift".equalsIgnoreCase(item)) {
            String[] v = data.split(",", -1);
            if (v.length != 5 || lifts.size() >= 4) throw new IllegalArgumentException("Expected parking X/Z, lift X, hatch X/Z");
            lifts.add(new Lift(toDouble(v[0]), toDouble(v[1]), toDouble(v[2]), toDouble(v[3]), toDouble(v[4])));
        } else if ("AddHangarBay".equalsIgnoreCase(item)) {
            double z = toDouble(data);
            if (bays.size() >= MCH_ShipHangar.CAPACITY || (!bays.isEmpty() && z - bays.get(bays.size() - 1) < 29))
                throw new IllegalArgumentException("Hangar bays need 29 blocks of clearance, aft to forward");
            bays.add(z);
        } else if ("BreakLilyPads".equalsIgnoreCase(item)) {
            breakLilyPads = toBool(data);
        } else if ("UseGunnerCameras".equalsIgnoreCase(item)) {
            useGunnerCameras = toBool(data);
        } else if ("RadarIlluminationChannels".equalsIgnoreCase(item)) {
            radarIlluminationChannels = toInt(data, 0, 16);
        } else {
            super.loadItemData(item, data);
        }
    }

    @Override
    public void preReload() {
        super.preReload();
        breakLilyPads = false;
        useGunnerCameras = false;
        radarIlluminationChannels = 0;
        deck.clear();
        lifts.clear();
        bays.clear();
        floor = halfWidth = aft = forward = 0;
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
        if (halfWidth > 0 || !bays.isEmpty() || !lifts.isEmpty()) {
            if (bays.isEmpty() || lifts.isEmpty() || !(halfWidth <= Math.min(deck.width(aft), deck.width(forward)))
                    || bays.get(0) - 18 < aft || bays.get(bays.size() - 1) + 10 > forward)
                throw new IllegalArgumentException("Hangar must fit below the deck and contain bays and lifts");
            for (Lift lift : lifts) {
                if (!inside(lift.hatchX, lift.hatchZ) || !(Math.abs(lift.hatchX) < deck.width(lift.hatchZ))
                        || !deck.onPad(lift.x, lift.z) || !deck.onRunway(lift.x, lift.z)
                        || deck.height(lift.z) - floor < 9 || Math.abs(lift.platform) > 64)
                    throw new IllegalArgumentException("Invalid aircraft lift or hatch");
            }
        }
        if (!super.isValidData()) return false;
        allAircraftInfo.put(name, this);
        return true;
    }

    @Override
    public void postReload() {
        MCH_MOD.proxy.registerModelsShip(name, true);
    }
}
