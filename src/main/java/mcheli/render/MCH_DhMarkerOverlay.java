package mcheli.render;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;
import mcheli.MCH_EntityInfo;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_VisualModelBounds;
import net.minecraft.client.Minecraft;

/** Optional visual-only DH handoff; radar/lock state stays in the existing renderer. */
final class MCH_DhMarkerOverlay {
    private static boolean resolved;
    private static Method enqueue;
    private static Method enqueueWithVisibility;
    private static final Map<Integer, Integer> queries = new HashMap<>();
    private static int twsAircraft = -1;

    static void beginFrame(int aircraftId) {
        queries.clear();
        twsAircraft = aircraftId;
    }

    // Query handles belong to DH for this world frame only. Never use them for tracking.
    static int query(int aircraftId, int targetId) {
        return aircraftId == twsAircraft ? queries.getOrDefault(targetId, 0) : 0;
    }

    private MCH_DhMarkerOverlay() { }
    static boolean enqueue(int targetId,double x,double y,double z,double radius,int left,int bottom,int right,int top,Runnable draw) {
        if(!resolved) {
            resolved=true;
            try {
                Class<?> api=Class.forName("com.seibel.distanthorizons.forge17.effects.MarkerOverlayApi",false,MCH_DhMarkerOverlay.class.getClassLoader());
                if(api.getField("API_VERSION").getInt(null)==1) {
                    enqueue=api.getMethod("enqueue",Object.class,double.class,double.class,double.class,double.class,int.class,int.class,int.class,int.class,Runnable.class);
                    try {
                        enqueueWithVisibility=api.getMethod("enqueueWithVisibility",Object.class,double.class,double.class,
                            double.class,double.class,int.class,int.class,int.class,int.class,Runnable.class,IntConsumer.class);
                    } catch (NoSuchMethodException legacy) {
                        // Older DH builds support boxes without sharing their visibility.
                    }
                }
            } catch(ClassNotFoundException absent) { }
            catch(ReflectiveOperationException | LinkageError unsupported) { mcheli.MCH_Lib.Log("[BVR] DH marker API unavailable: %s",unsupported.toString()); }
        }
        if(enqueue==null) return false;
        try {
            if (enqueueWithVisibility != null && twsAircraft >= 0 && targetId >= 0) {
                IntConsumer visibility = query -> queries.put(targetId, query);
                return Boolean.TRUE.equals(enqueueWithVisibility.invoke(null,Minecraft.getMinecraft().theWorld,
                    x,y,z,radius,left,bottom,right,top,draw,visibility));
            }
            return Boolean.TRUE.equals(enqueue.invoke(null,Minecraft.getMinecraft().theWorld,x,y,z,radius,left,bottom,right,top,draw));
        }
        catch(ReflectiveOperationException | RuntimeException | LinkageError failure) {
            queries.remove(targetId);
            enqueue=null;mcheli.MCH_Lib.Log("[BVR] DH marker handoff failed: %s",failure.toString());return false;
        }
    }
    static double radius(MCH_EntityInfo target) {
        MCH_AircraftInfo info=null;String type=target.entityClassName,name=target.entityName;
        if(type==null || name==null) return 1;
        if(type.contains("MCH_EntityHeli")) info=mcheli.helicopter.MCH_HeliInfoManager.get(name);
        else if(type.contains("MCP_EntityPlane")) info=mcheli.plane.MCP_PlaneInfoManager.get(name);
        else if(type.contains("MCH_EntityTank")) info=mcheli.tank.MCH_TankInfoManager.get(name);
        else if(type.contains("MCH_EntityShip")) info=mcheli.ship.MCH_ShipInfoManager.get(name);
        else if(type.contains("MCH_EntityVehicle")) info=mcheli.vehicle.MCH_VehicleInfoManager.get(name);
        return info==null?1:MCH_VisualModelBounds.markerRadius(info);
    }
}
