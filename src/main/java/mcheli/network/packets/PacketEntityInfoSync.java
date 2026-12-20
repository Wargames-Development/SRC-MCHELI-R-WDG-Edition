package mcheli.network.packets;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfo.WeaponAim;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.network.PacketBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;

/**
 * 仅包含：快照序号 + 本帧全量实体信息。
 * 不再使用 OPERATION_REMOVE；服务器从不下发删除。
 */
public class PacketEntityInfoSync extends PacketBase {

    private static final int AGL_EXTENSION_MAGIC = 0x41474C31; // "AGL1"
    private static final int TEAM_EXTENSION_MAGIC = 0x5445414D; // "TEAM"
    private static final int LIGHT_EXTENSION_MAGIC = 0x4C495431; // "LIT1"
    private static final int VEHICLE_ID_EXTENSION_MAGIC = 0x56494431; // "VID1"
    private static final int RADAR_TERRAIN_EXTENSION_MAGIC = 0x52414431; // "RAD1"
    private static final int ARM_EXTENSION_MAGIC = 0x41524D31; // "ARM1"
    private static final int LANDING_GEAR_EXTENSION_MAGIC = 0x47454152; // "GEAR"
    private static final int TANK_AIM_EXTENSION_MAGIC = 0x41494D31; // "AIM1"
    private static final int WING_EXTENSION_MAGIC = 0x574E4731; // "WNG1"
    private static final int THROTTLE_EXTENSION_MAGIC = 0x54485231; // "THR1"
    private static final int CARGO_CANOPY_EXTENSION_MAGIC = 0x434E5031; // "CNP1"
    private static final int WEAPON_AIM_BYTES = 4 * Float.BYTES;

    private List<MCH_EntityInfo> entities;
    private EncodedRecord[] encoded;
    private long snapshotSeq; // 新增：包级快照序号
    private int radarEmitterId;
    private List<Integer> terrainBlockedIds = Collections.emptyList();

    public PacketEntityInfoSync() {
    }

    public PacketEntityInfoSync(List<MCH_EntityInfo> entities, long snapshotSeq) {
        this.entities = entities;
        this.snapshotSeq = snapshotSeq;
    }

    public PacketEntityInfoSync(List<MCH_EntityInfo> entities, long snapshotSeq, int radarEmitterId, List<Integer> terrainBlockedIds) {
        this(entities, snapshotSeq);
        this.radarEmitterId = radarEmitterId;
        this.terrainBlockedIds = terrainBlockedIds;
    }

    /** One per world and snapshot, used only on the server thread before handing packets to FML. */
    public static final class SharedRecords {
        private final IdentityHashMap<MCH_EntityInfo, EncodedRecord> seen = new IdentityHashMap<>();

        public void prepare(PacketEntityInfoSync packet) {
            // Cache only the second time a contact is needed. A unique viewer uses the normal encoder.
            for (int i = 0; i < packet.entities.size(); i++) {
                MCH_EntityInfo info = packet.entities.get(i);
                EncodedRecord record = seen.get(info);
                if (record == null) {
                    seen.put(info, EncodedRecord.FIRST_VIEW);
                    continue;
                }
                if (record == EncodedRecord.FIRST_VIEW) {
                    record = new EncodedRecord(packet, info);
                    seen.put(info, record);
                }
                if (packet.encoded == null) packet.encoded = new EncodedRecord[packet.entities.size()];
                packet.encoded[i] = record;
            }
        }
    }

    // No live world, mutable cache or reference-counted buffer crosses the channel boundary.
    private static final class EncodedRecord {
        static final EncodedRecord FIRST_VIEW = new EncodedRecord();
        final byte[] bytes;
        final int teamOffset;

        private EncodedRecord() {
            bytes = null;
            teamOffset = 0;
        }

        EncodedRecord(PacketEntityInfoSync packet, MCH_EntityInfo info) {
            ByteBuf scratch = Unpooled.buffer(192);
            try {
                packet.writeBase(scratch, info);
                teamOffset = scratch.writerIndex();
                packet.writeTeam(scratch, info);
                bytes = new byte[scratch.writerIndex()];
                scratch.getBytes(0, bytes);
            } finally {
                scratch.release();
            }
        }
    }

    private void writeBase(ByteBuf buf, MCH_EntityInfo info) {
        buf.writeInt(info.entityId);
        writeUTF(buf, info.worldName);
        writeUTF(buf, info.entityName);
        writeUTF(buf, info.entityClassName);
        buf.writeDouble(info.posX);
        buf.writeDouble(info.posY);
        buf.writeDouble(info.posZ);
        buf.writeDouble(info.lastTickPosX);
        buf.writeDouble(info.lastTickPosY);
        buf.writeDouble(info.lastTickPosZ);
        buf.writeFloat(info.rotationYaw);
        buf.writeFloat(info.rotationPitch);
        buf.writeByte(info.countermeasureFlags);
        buf.writeLong(info.countermeasureUntilTick);
        // Appended to preserve the existing packet field prefix.
        buf.writeFloat(info.rotationRoll);
        buf.writeBoolean(info.destroyed);
        buf.writeFloat(info.turretYaw);
        buf.writeFloat(info.turretPitch);
    }

    private void writeTeam(ByteBuf buf, MCH_EntityInfo info) {
        writeUTF(buf, info.teamName != null ? info.teamName : "");
    }

    @Override
    public void encodeInto(ChannelHandlerContext ctx, ByteBuf buf) {
        buf.writeLong(snapshotSeq);
        buf.writeInt(entities.size());
        for (int i = 0; i < entities.size(); i++) {
            EncodedRecord record = encoded == null ? null : encoded[i];
            if (record == null) writeBase(buf, entities.get(i));
            else buf.writeBytes(record.bytes, 0, record.teamOffset);
        }
        // Keep the existing entity-record layout intact for mixed-version clients.
        buf.writeInt(AGL_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (MCH_EntityInfo info : entities) {
            buf.writeDouble(info.altitudeAboveGround);
        }
        buf.writeInt(TEAM_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (int i = 0; i < entities.size(); i++) {
            EncodedRecord record = encoded == null ? null : encoded[i];
            if (record == null) writeTeam(buf, entities.get(i));
            else buf.writeBytes(record.bytes, record.teamOffset, record.bytes.length - record.teamOffset);
        }
        buf.writeInt(LIGHT_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (MCH_EntityInfo info : entities) {
            buf.writeInt(info.packedLight);
        }
        buf.writeInt(VEHICLE_ID_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (MCH_EntityInfo info : entities) {
            UUID uuid = info.aircraftUuid;
            buf.writeLong(uuid != null ? uuid.getMostSignificantBits() : 0L);
            buf.writeLong(uuid != null ? uuid.getLeastSignificantBits() : 0L);
        }
        if (radarEmitterId > 0) {
            buf.writeInt(RADAR_TERRAIN_EXTENSION_MAGIC);
            buf.writeInt(radarEmitterId);
            buf.writeInt(terrainBlockedIds.size());
            for (Integer id : terrainBlockedIds) buf.writeInt(id);
        }
        // Append after all existing trailers so older clients can stop decoding unchanged.
        buf.writeInt(ARM_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (MCH_EntityInfo info : entities) buf.writeBoolean(info.armEmitter);
        buf.writeInt(LANDING_GEAR_EXTENSION_MAGIC);
        buf.writeInt(entities.size());
        for (MCH_EntityInfo info : entities) buf.writeFloat(info.landingGearRotation);
        writeTankAimExtension(buf);
        writePartExtension(buf, CARGO_CANOPY_EXTENSION_MAGIC);
        writePartExtension(buf, WING_EXTENSION_MAGIC);
        writePartExtension(buf, THROTTLE_EXTENSION_MAGIC);
    }

    @Override
    public void decodeInto(ChannelHandlerContext ctx, ByteBuf buf) {
        encoded = null;
        snapshotSeq = buf.readLong();
        int count = buf.readInt();
        entities = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entities.add(new MCH_EntityInfo(
                buf.readInt(),
                readUTF(buf),
                readUTF(buf),
                readUTF(buf),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readLong(),
                buf.readFloat(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat()
            ));
        }
        readAglExtension(buf);
        readTeamExtension(buf);
        readLightExtension(buf);
        readVehicleIdExtension(buf);
        readRadarTerrainExtension(buf);
        readArmExtension(buf);
        readLandingGearExtension(buf);
        readTankAimExtension(buf);
        readPartExtension(buf, CARGO_CANOPY_EXTENSION_MAGIC);
        readPartExtension(buf, WING_EXTENSION_MAGIC);
        readPartExtension(buf, THROTTLE_EXTENSION_MAGIC);
    }

    private void writePartExtension(ByteBuf buf, int magic) {
        int countIndex = -1;
        int records = 0;
        for (int i = 0; i < entities.size(); ++i) {
            MCH_EntityInfo info = entities.get(i);
            float value = magic == WING_EXTENSION_MAGIC ? info.wingRotation
                    : magic == THROTTLE_EXTENSION_MAGIC ? info.planeThrottle : info.cargoCanopyOffset;
            if (!validPartValue(magic, value)) continue;
            if (countIndex < 0) {
                buf.writeInt(magic);
                countIndex = buf.writerIndex();
                buf.writeInt(0);
            }
            buf.writeInt(i).writeFloat(value);
            ++records;
        }
        if (countIndex >= 0) buf.setInt(countIndex, records);
    }

    private void readPartExtension(ByteBuf buf, int magic) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != magic) return;
        buf.readInt();
        int records = buf.readInt();
        if (records < 0 || records > entities.size() || records > buf.readableBytes() / 8) return;
        int previousIndex = -1;
        for (int i = 0; i < records; ++i) {
            int index = buf.readInt();
            float value = buf.readFloat();
            if (index <= previousIndex || index >= entities.size()) return;
            previousIndex = index;
            if (!validPartValue(magic, value)) continue;
            if (magic == WING_EXTENSION_MAGIC) entities.get(index).wingRotation = value;
            else if (magic == THROTTLE_EXTENSION_MAGIC) entities.get(index).planeThrottle = value;
            else entities.get(index).cargoCanopyOffset = value;
        }
    }

    private static boolean validPartValue(int magic, float value) {
        if (magic == THROTTLE_EXTENSION_MAGIC) return value >= 0 && value <= 1;
        return magic == WING_EXTENSION_MAGIC ? value >= 0 && value <= 90 : Math.abs(value) <= 16;
    }

    private void writeTankAimExtension(ByteBuf buf) {
        int records = 0;
        for (MCH_EntityInfo info : entities) {
            if (info.tankWeaponAim != null) ++records;
        }
        if (records == 0) return;
        buf.writeInt(TANK_AIM_EXTENSION_MAGIC).writeInt(records);
        for (int i = 0; i < entities.size(); ++i) {
            WeaponAim[] aims = entities.get(i).tankWeaponAim;
            if (aims == null) continue;
            buf.writeInt(i).writeByte(aims.length);
            for (WeaponAim aim : aims) {
                buf.writeFloat(aim.yaw).writeFloat(aim.pitch).writeFloat(aim.turretYaw).writeFloat(aim.defaultYaw);
            }
        }
    }

    private void readTankAimExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != TANK_AIM_EXTENSION_MAGIC) return;
        buf.readInt();
        int records = buf.readInt();
        if (records < 0 || records > entities.size() || records > buf.readableBytes() / (5 + WEAPON_AIM_BYTES)) return;
        int previousIndex = -1;
        for (int i = 0; i < records; ++i) {
            if (buf.readableBytes() < 5) return;
            int index = buf.readInt();
            int count = buf.readUnsignedByte();
            if (index <= previousIndex || index >= entities.size() || count == 0
                    || count > WeaponAim.MAX_SETS || count * WEAPON_AIM_BYTES > buf.readableBytes()) return;
            previousIndex = index;
            WeaponAim[] aims = new WeaponAim[count];
            boolean valid = true;
            for (int w = 0; w < count; ++w) {
                WeaponAim aim = new WeaponAim(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
                valid &= aim.isFinite();
                aims[w] = aim;
            }
            if (valid) entities.get(index).tankWeaponAim = aims;
        }
    }

    private void readLandingGearExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != LANDING_GEAR_EXTENSION_MAGIC) return;
        buf.readInt();
        int count = buf.readInt();
        if (count != entities.size() || count < 0 || count > buf.readableBytes() / 4) return;
        for (int i = 0; i < count; ++i) {
            float rotation = buf.readFloat();
            if (Float.isFinite(rotation) && rotation >= 0.0F && rotation <= 90.0F) {
                entities.get(i).landingGearRotation = rotation;
            }
        }
    }

    private void readArmExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != ARM_EXTENSION_MAGIC) return;
        buf.readInt();
        int count = buf.readInt();
        if (count != entities.size() || count < 0 || count > buf.readableBytes()) return;
        for (int i = 0; i < count; ++i) entities.get(i).armEmitter = buf.readBoolean();
    }

    private void readRadarTerrainExtension(ByteBuf buf) {
        radarEmitterId = 0;
        terrainBlockedIds = Collections.emptyList();
        if (buf.readableBytes() < 12 || buf.getInt(buf.readerIndex()) != RADAR_TERRAIN_EXTENSION_MAGIC) return;
        buf.readInt();
        int emitterId = buf.readInt();
        int count = buf.readInt();
        if (emitterId <= 0 || count < 0 || count > entities.size() || count > buf.readableBytes() / 4) return;
        List<Integer> blocked = new ArrayList<>(count);
        for (int i = 0; i < count; i++) blocked.add(buf.readInt());
        radarEmitterId = emitterId;
        terrainBlockedIds = blocked;
    }

    private void readAglExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != AGL_EXTENSION_MAGIC) {
            return;
        }
        buf.readInt();
        int aglCount = buf.readInt();
        if (aglCount != entities.size() || buf.readableBytes() < aglCount * 8) {
            return;
        }
        for (int i = 0; i < aglCount; ++i) {
            entities.get(i).altitudeAboveGround = buf.readDouble();
        }
    }

    private void readTeamExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != TEAM_EXTENSION_MAGIC) {
            return;
        }
        buf.readInt();
        int teamCount = buf.readInt();
        if (teamCount != entities.size()) {
            return;
        }
        for (int i = 0; i < teamCount; ++i) {
            entities.get(i).teamName = readUTF(buf);
        }
    }

    private void readLightExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != LIGHT_EXTENSION_MAGIC) {
            return;
        }
        buf.readInt();
        int count = buf.readInt();
        if (count != entities.size() || count < 0 || count > buf.readableBytes() / 4) {
            return;
        }
        for (int i = 0; i < count; ++i) {
            entities.get(i).packedLight = buf.readInt();
        }
    }

    private void readVehicleIdExtension(ByteBuf buf) {
        if (buf.readableBytes() < 8 || buf.getInt(buf.readerIndex()) != VEHICLE_ID_EXTENSION_MAGIC) {
            return;
        }
        buf.readInt();
        int count = buf.readInt();
        if (count != entities.size() || count < 0 || count > buf.readableBytes() / 16) {
            return;
        }
        for (int i = 0; i < count; ++i) {
            long most = buf.readLong();
            long least = buf.readLong();
            if (most != 0L || least != 0L) {
                entities.get(i).aircraftUuid = new UUID(most, least);
            }
        }
    }

    @Override
    public void handleServerSide(EntityPlayerMP playerEntity) {
        // 仅服务器下发；无服务端处理逻辑
    }

    @Override
    public void handleClientSide(EntityPlayer player) {
        // 仅当该包的快照序号不小于客户端已知最新序号时才应用（乱序保护）
        MCH_EntityInfoClientTracker.updateEntities(entities, snapshotSeq, radarEmitterId, terrainBlockedIds);
    }
}
