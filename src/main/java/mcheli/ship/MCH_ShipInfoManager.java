package mcheli.ship;

import mcheli.aircraft.MCH_AircraftInfoManager;
import net.minecraft.item.Item;

import java.util.LinkedHashMap;
import java.util.Map;

public class MCH_ShipInfoManager extends MCH_AircraftInfoManager {
    public static final Map<String, MCH_ShipInfo> map = new LinkedHashMap<>();
    private static final MCH_ShipInfoManager INSTANCE = new MCH_ShipInfoManager();

    public static MCH_ShipInfoManager getInstance() {
        return INSTANCE;
    }

    public static MCH_ShipInfo get(String name) {
        return map.get(name);
    }

    @Override
    public MCH_ShipInfo newInfo(String name) {
        return new MCH_ShipInfo(name);
    }

    @Override
    public Map<String, MCH_ShipInfo> getMap() {
        return map;
    }

    @Override
    public MCH_ShipInfo getAcInfoFromItem(Item item) {
        return item instanceof MCH_ItemShip ? ((MCH_ItemShip) item).getAircraftInfo() : null;
    }
}
