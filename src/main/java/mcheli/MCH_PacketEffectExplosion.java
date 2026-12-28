package mcheli;

import com.google.common.io.ByteArrayDataInput;
import mcheli.wrapper.W_Network;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerManager;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.io.DataOutputStream;
import java.io.IOException;

public class MCH_PacketEffectExplosion extends MCH_Packet {

    MCH_PacketEffectExplosion.ExplosionParam prm = new MCH_PacketEffectExplosion.ExplosionParam();

    public static MCH_PacketEffectExplosion.ExplosionParam create() {
        return (new MCH_PacketEffectExplosion()).aaa();
    }

    public static void send(World world, ExplosionParam param) {
        if (world.isRemote || param == null) return;
        MCH_PacketEffectExplosion packet = new MCH_PacketEffectExplosion();
        packet.prm = param;
        // The viewer's camera determines local vs distant rendering, independently of chunk tickets.
        W_Network.sendToDimension(packet, world.provider.dimensionId);
    }

    public static void sendOutsideTracking(World world, double x, double y, double z, float size, int exploderID,
                                           double nativeRange) {
        if (!(world instanceof WorldServer)) return;
        PlayerManager manager = ((WorldServer) world).getPlayerManager();
        int chunkX = MathHelper.floor_double(x) >> 4;
        int chunkZ = MathHelper.floor_double(z) >> 4;
        MCH_PacketEffectExplosion packet = new MCH_PacketEffectExplosion();
        packet.prm.posX = x;
        packet.prm.posY = y;
        packet.prm.posZ = z;
        packet.prm.size = size;
        packet.prm.exploderID = exploderID;
        packet.prm.isSmoking = true;
        for (Object entry : world.playerEntities) {
            if (!(entry instanceof EntityPlayerMP)) continue;
            EntityPlayerMP viewer = (EntityPlayerMP) entry;
            // A distant observer can still watch the same chunk, especially above the target.
            if (viewer.getDistanceSq(x, y, z) >= nativeRange * nativeRange
                    || !manager.isPlayerWatchingChunk(viewer, chunkX, chunkZ)) {
                W_Network.sendToPlayer(packet, viewer);
            }
        }
    }

    public int getMessageID() {
        return 268437520;
    }

    public void readData(ByteArrayDataInput data) {
        try {
            this.prm.posX = data.readDouble();
            this.prm.posY = data.readDouble();
            this.prm.posZ = data.readDouble();
            this.prm.size = data.readFloat();
            this.prm.exploderID = data.readInt();
            this.prm.inWater = data.readByte() != 0;
            this.prm.isSmoking = data.readByte() != 0;
        } catch (Exception var3) {
            var3.printStackTrace();
        }

    }

    public void writeData(DataOutputStream dos) {
        try {
            dos.writeDouble(this.prm.posX);
            dos.writeDouble(this.prm.posY);
            dos.writeDouble(this.prm.posZ);
            dos.writeFloat(this.prm.size);
            dos.writeInt(this.prm.exploderID);
            dos.writeByte(this.prm.inWater ? 1 : 0);
            dos.writeByte(this.prm.isSmoking ? 1 : 0);
        } catch (IOException var3) {
            var3.printStackTrace();
        }

    }

    private MCH_PacketEffectExplosion.ExplosionParam aaa() {
        return new MCH_PacketEffectExplosion.ExplosionParam();
    }

    public class ExplosionParam {

        public double posX;
        public double posY;
        public double posZ;
        public float size;
        public int exploderID;
        public boolean inWater;
        public boolean isSmoking;


    }
}
