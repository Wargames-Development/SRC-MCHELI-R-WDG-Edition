package mcheli.ship;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import mcheli.network.PacketBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Vanilla use-entity checks distance to the ship origin, which may be 100 blocks from the rail. */
public final class MCH_PacketBoardShip extends PacketBase {
    private static final ConcurrentMap<EntityPlayerMP, Integer> pending = new ConcurrentHashMap<>();
    private static int clientShip = -1, clientTick;
    private int shipId = -1;

    public MCH_PacketBoardShip() {}

    static void offer(MCH_EntityShip ship, EntityPlayer player) {
        clientShip = ship.getEntityId();
        clientTick = player.ticksExisted;
    }

    @SideOnly(Side.CLIENT)
    public static MCH_PacketBoardShip request(EntityPlayer player) {
        return request(player, false);
    }

    @SideOnly(Side.CLIENT)
    public static MCH_PacketBoardShip request(EntityPlayer player, boolean parking) {
        if (clientShip < 0 || Math.abs(player.ticksExisted - clientTick) > 1) return null;
        Entity target = player.worldObj.getEntityByID(clientShip);
        if (!(target instanceof MCH_EntityShip) || !((MCH_EntityShip) target).canReachDeck(player)) return null;
        if (parking && !((MCH_EntityShip) target).hangar.atControl(player)) return null;
        MCH_PacketBoardShip packet = new MCH_PacketBoardShip();
        packet.shipId = clientShip;
        return packet;
    }

    @Override public void encodeInto(ChannelHandlerContext ctx, ByteBuf data) { data.writeInt(shipId); }
    @Override public void decodeInto(ChannelHandlerContext ctx, ByteBuf data) {
        shipId = data.readableBytes() == 4 ? data.readInt() : -1;
    }

    @Override public void handleServerSide(EntityPlayerMP player) {
        if (shipId >= 0) pending.putIfAbsent(player, shipId);
    }

    @Override @SideOnly(Side.CLIENT) public void handleClientSide(EntityPlayer player) {}

    public static void drain() {
        if (pending.isEmpty()) return;
        for (EntityPlayerMP player : pending.keySet()) {
            Integer id = pending.remove(player);
            if (id == null || player.worldObj == null || !player.worldObj.playerEntities.contains(player)) continue;
            Entity ship = player.worldObj.getEntityByID(id);
            if (ship instanceof MCH_EntityShip) ((MCH_EntityShip) ship).board(player);
        }
    }
}
