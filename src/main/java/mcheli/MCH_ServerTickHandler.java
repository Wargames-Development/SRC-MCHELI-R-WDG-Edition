package mcheli;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.mob.MCH_TechNpcVillageSpawner;
import mcheli.ship.MCH_EntityShip;
import mcheli.structure.MCH_StructureDebugLogger;
import mcheli.network.packets.PacketUseWeapon;
import mcheli.wrapper.W_Reflection;
import net.minecraft.entity.Entity;
import net.minecraft.network.NetworkManager;

import java.util.*;

public class MCH_ServerTickHandler {

    Map<String, Integer> rcvMap = new HashMap<>();
    Map<String, Integer> sndMap = new HashMap<>();
    int sndPacketNum = 0;
    int rcvPacketNum = 0;
    int tick;

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // 1.7.10 removes the player's mount immediately after this event.
        Entity mount = event.player.ridingEntity;
        Entity parent = mount instanceof MCH_EntitySeat ? ((MCH_EntitySeat) mount).getParent() : mount;
        if (!event.player.worldObj.isRemote && parent instanceof MCH_EntityShip && ((MCH_EntityShip) parent).hasCrewDeck()) {
            // The connection is closing. Vanilla dismount would search blocks at the hull origin
            // and send a teleport there. Keep the player's last position above their station.
            if (mount.riddenByEntity == event.player) mount.riddenByEntity = null;
            event.player.ridingEntity = null;
        }
    }

    @SubscribeEvent
    public void onServerTickEvent(TickEvent.ServerTickEvent event) {
        if (event.phase == Phase.START) {
            this.onServerTickPre();
        }
        if (event.phase == Phase.END) {
            mcheli.network.packets.PacketLaserStateSync.drainServerIntents();
            mcheli.tool.MCH_ToolPacketHandler.drainRangeFinderRequests();
            PacketUseWeapon.drainWaypointShots();
            mcheli.aircraft.MCH_AircraftPacketHandler.drainShipSeats();
            mcheli.ship.MCH_PacketBoardShip.drain();
            MCH_TerrainExplosion.tick();
            MCH_StructureDebugLogger.onServerTick();
            this.onServerTickPost();
        }
    }

    private void onServerTickPre() {
        ++this.tick;
        List list = W_Reflection.getNetworkManagers();
        if (list != null) {
            for (Object o : list) {
                Queue queue = W_Reflection.getReceivedPacketsQueue((NetworkManager) o);
                if (queue != null) {
                    this.putMap(this.rcvMap, queue.iterator());
                    this.rcvPacketNum += queue.size();
                }
                queue = W_Reflection.getSendPacketsQueue((NetworkManager) o);
                if (queue != null) {
                    this.putMap(this.sndMap, queue.iterator());
                    this.sndPacketNum += queue.size();
                }
            }
        }

        if (this.tick >= 20) {
            this.tick = 0;
            this.rcvPacketNum = this.sndPacketNum = 0;
            this.rcvMap.clear();
            this.sndMap.clear();
        }

    }

    public void putMap(Map<String, Integer> map, Iterator iterator) {
        while (iterator.hasNext()) {
            Object o = iterator.next();
            String key = o.getClass().getName();
            if (key.startsWith("net.minecraft.")) {
                key = "Minecraft";
            } else if (o instanceof FMLProxyPacket) {
                FMLProxyPacket p = (FMLProxyPacket) o;
                key = p.channel();
            } else {
                key = "Unknown!";
            }
            if (map.containsKey(key)) {
                map.put(key, 1 + map.get(key));
            } else {
                map.put(key, 1);
            }
        }

    }

    private void onServerTickPost() {
        MCH_TechNpcVillageSpawner.getInstance().serverTick();
        if (MCH_MOD.rwrThreatManager != null) {
            MCH_MOD.rwrThreatManager.serverTick();
        }
    }
}
