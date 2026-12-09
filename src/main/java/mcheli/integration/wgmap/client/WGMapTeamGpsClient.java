package mcheli.integration.wgmap.client;

import com.wdg.wgmap.WGMap;
import com.wdg.wgmap.network.WGMapNetwork;
import com.wdg.wgmap.network.message.waypoint.WaypointShareSelectionMessage;
import com.wdg.wgmap.waypoint.client.WaypointClientController;
import com.wdg.wgmap.waypoint.model.Waypoint;
import com.wdg.wgmap.waypoint.model.WaypointSnapshot;
import com.wdg.wgmap.waypoint.model.WaypointType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** WGMap v1 exposes personal LOS marks; use its team-share flow for the exact LOS hit. */
final class WGMapTeamGpsClient {
    private static final Map<String, Long> pending = new LinkedHashMap<>();
    private static World pendingWorld;
    private static EntityPlayer pendingPlayer;
    private static WaypointSnapshot previousSnapshot;

    private WGMapTeamGpsClient() {}

    static boolean create(EntityPlayer player, Vec3 hit) {
        try {
            WaypointClientController controller = Binding.controller();
            if (controller == null || Binding.AUDIENCE == null) return false;
            int team = (Integer) Binding.AUDIENCE.invoke(controller);
            if (team < 0) return false;
            long now = System.currentTimeMillis();
            UUID source = UUID.randomUUID();
            String name = I18n.format("wgmap.waypoint.quick.gps_name", (int) Math.floor(hit.xCoord),
                (int) Math.floor(hit.zCoord));
            Waypoint point = Waypoint.local(source, player.getUniqueID(), name,
                hit.xCoord, hit.yCoord, hit.zCoord, player.dimension, 0x61d8cd, WaypointType.NORMAL, now);
            WGMapNetwork.sendToServer(new WaypointShareSelectionMessage(point.withGps(true, now),
                team, Collections.<UUID>emptyList()));
            if (pending.size() >= 16) pending.remove(pending.keySet().iterator().next());
            pending.put(source.toString(), player.worldObj.getTotalWorldTime() + 200);
            pendingWorld = player.worldObj;
            pendingPlayer = player;
            previousSnapshot = null;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static void tick(Minecraft mc) {
        if (pending.isEmpty()) return;
        if (mc.theWorld != pendingWorld || mc.thePlayer != pendingPlayer) {
            clear();
            return;
        }
        long now = pendingWorld.getTotalWorldTime();
        pending.values().removeIf(expiry -> now >= expiry);
        if (pending.isEmpty()) {
            clear();
            return;
        }
        try {
            WaypointClientController controller = Binding.controller();
            if (controller == null) {
                clear();
                return;
            }
            WaypointSnapshot snapshot = controller.getSnapshot();
            if (snapshot == previousSnapshot) return;
            previousSnapshot = snapshot;
            for (Waypoint point : snapshot.getWaypoints()) {
                if (point.isGps() && pendingPlayer.getUniqueID().equals(point.getOwnerUuid())
                    && pending.remove(point.getSourceId()) != null && !controller.isGpsArmed(point.getId())) {
                    controller.toggleGpsArmed(point.getId());
                }
            }
            if (pending.isEmpty()) clear();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            clear();
        }
    }

    private static void clear() {
        pending.clear();
        pendingWorld = null;
        pendingPlayer = null;
        previousSnapshot = null;
    }

    static WaypointClientController controller() throws IllegalAccessException {
        return Binding.controller();
    }

    private static final class Binding {
        static final Field CONTROLLER;
        static final Method AUDIENCE;

        static {
            Field controller = null;
            Method audience = null;
            try {
                Class<?> proxy = Class.forName("com.wdg.wgmap.proxy.ClientProxy");
                controller = proxy.getDeclaredField("waypointController");
                controller.setAccessible(true);
                audience = WaypointClientController.class.getMethod("teamAudienceKind");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                controller = null;
            }
            CONTROLLER = controller;
            AUDIENCE = audience;
        }

        static WaypointClientController controller() throws IllegalAccessException {
            return CONTROLLER == null || WGMap.proxy == null ? null
                : (WaypointClientController) CONTROLLER.get(WGMap.proxy);
        }
    }
}
