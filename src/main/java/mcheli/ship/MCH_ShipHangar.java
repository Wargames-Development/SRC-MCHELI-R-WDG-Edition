package mcheli.ship;

import mcheli.MCH_Lib;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.wgc.Integrations;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;

/** A bay owns its aircraft throughout both lift cycles, including a save during travel. */
final class MCH_ShipHangar {
    static final int CAPACITY = 8, DISPLAY = 30, TRAVEL = 180;
    private final MCH_EntityShip ship;
    private final NBTTagCompound[] bays = new NBTTagCompound[CAPACITY];
    private int moving = -1, liftIndex;
    private long start;
    private UUID requester;

    MCH_ShipHangar(MCH_EntityShip ship) {
        this.ship = ship;
    }

    boolean empty() {
        for (NBTTagCompound bay : bays) if (bay != null) return false;
        return true;
    }

    void cancelTravel() {
        moving = -1;
        requester = null;
        sync();
    }

    void destroy() {
        for (NBTTagCompound bay : bays)
            if (bay != null) MCH_HangarTransfers.get(ship.worldObj).complete(bay);
        Arrays.fill(bays, null);
        cancelTravel();
        dirty(ship);
    }

    private static boolean registered(Entity entity) {
        return !(entity.worldObj instanceof WorldServer) || (entity.addedToChunk
                && entity.worldObj.getEntityByID(entity.getEntityId()) == entity
                && entity.worldObj.getChunkProvider().chunkExists(entity.chunkCoordX, entity.chunkCoordZ));
    }

    private static void dirty(Entity entity) {
        if (entity.addedToChunk && entity.worldObj.getChunkProvider().chunkExists(entity.chunkCoordX, entity.chunkCoordZ))
            entity.worldObj.getChunkFromChunkCoords(entity.chunkCoordX, entity.chunkCoordZ).setChunkModified();
    }

    void write(NBTTagCompound tag) {
        if (empty()) return;
        NBTTagList contents = new NBTTagList();
        for (NBTTagCompound bay : bays) if (bay != null) contents.appendTag(bay.copy());
        tag.setTag("ShipHangar", contents);
    }

    void read(NBTTagCompound tag) {
        Arrays.fill(bays, null);
        NBTTagList contents = tag.getTagList("ShipHangar", 10);
        for (int i = 0; i < contents.tagCount() && i < CAPACITY; i++) {
            NBTTagCompound bay = contents.getCompoundTagAt(i);
            int slot = bay.getInteger("Bay");
            if (slot >= 0 && slot < CAPACITY && bays[slot] == null && bay.hasKey("Aircraft", 10)
                    && bay.hasKey("OwnerMost") && bay.hasKey("OwnerLeast")) bays[slot] = (NBTTagCompound) bay.copy();
        }
        cancelTravel();
    }

    private void sync() {
        // Only model identifiers and an animation clock leave the server.
        StringBuilder display = new StringBuilder();
        if (moving >= 0) display.append(moving).append(',').append(liftIndex).append(',').append(start)
                .append(',').append(requester != null);
        for (int i = 0; i < CAPACITY; i++) {
            if (bays[i] == null) continue;
            NBTTagCompound data = bays[i].getCompoundTag("Aircraft");
            String name = data.getString("TypeName"), skin = data.getString("TextureName");
            if (name.matches("[a-zA-Z0-9_.-]{1,80}"))
                display.append(';').append(i).append(',').append(bays[i].getBoolean("Plane")).append(',')
                        .append(name).append(',').append(skin.matches("[a-zA-Z0-9_.-]{1,80}") ? skin : name);
        }
        ship.getDataWatcher().updateObject(DISPLAY, display.toString());
    }

    private Vec3 local(Entity entity) {
        return MCH_ShipDeck.local(entity, ship.posX, ship.posY, ship.posZ, ship.rotationYaw);
    }

    private static boolean near(Vec3 p, double x, double z, double range) {
        return Math.abs(p.xCoord - x) <= range && Math.abs(p.zCoord - z) <= range;
    }

    private boolean inside(Vec3 p) {
        MCH_ShipInfo info = ship.getShipInfo();
        return info.inside(p.xCoord, p.zCoord) && Math.abs(p.yCoord - info.floor) < 0.65;
    }

    private static boolean flyingCreative(EntityPlayer player) {
        return player.capabilities.isCreativeMode && player.capabilities.isFlying;
    }

    private boolean canFinishDelivery(EntityPlayer player) {
        if (player.worldObj != ship.worldObj || !player.isEntityAlive() || player.ridingEntity != null) return false;
        Vec3 p = local(player);
        MCH_ShipDeck deck = ship.getShipInfo().deck;
        // The order still has to start at the bay. Allow the caller to fly out to watch the lift.
        if (flyingCreative(player)) return deck.nearDeck(p, 64);
        return inside(p) || (Math.abs(p.xCoord) <= deck.width(p.zCoord)
                && Math.abs(p.yCoord - deck.height(p.zCoord)) < 0.65);
    }

    boolean atControl(EntityPlayer player) {
        MCH_ShipInfo info = ship.getShipInfo();
        if (info.lifts.isEmpty() || player.worldObj != ship.worldObj || !player.isEntityAlive()
                || player.ridingEntity != null || !info.canRide || player.isInWater()) return false;
        Vec3 p = local(player);
        if (inside(p)) return true;
        if (player.isSneaking() && Math.abs(p.yCoord - info.deck.height(p.zCoord)) < 0.65) {
            for (MCH_ShipInfo.Lift lift : info.lifts)
                if (near(p, lift.hatchX, lift.hatchZ, 2) || near(p, lift.x, lift.z, 6)) return true;
        }
        return false;
    }

    String use(EntityPlayer player) {
        MCH_ShipInfo info = ship.getShipInfo();
        Vec3 p = local(player);
        boolean below = inside(p);
        if (!player.isSneaking()) return "Sneak + right-click at a numbered bay to deploy, or at a hatch to exit";
        for (MCH_ShipInfo.Lift lift : info.lifts) {
            if (near(p, lift.hatchX, lift.hatchZ, 2)) {
                if (!below && !ship.checkTeam(player)) return "Hangar access denied";
                double y = below ? info.deck.height(lift.hatchZ) : info.floor;
                if (!ship.placeAtLevel(player, lift.hatchX, y, lift.hatchZ)) return "Hatch obstructed";
                return below ? "Flight deck" : "Hangar deck\nSneak + right-click beside an aircraft to call a lift";
            }
        }
        if (!ship.checkTeam(player)) return "Hangar access denied";
        if (!registered(ship)) return "Wait for the carrier to finish loading";
        if (moving >= 0) return "Aircraft transfer in progress";
        if (below) {
            for (int i = 0; i < info.bays.size(); i++) {
                if (!near(p, 0, info.bays.get(i), 6)) continue;
                if (bays[i] == null) return "Bay " + (i + 1) + " is empty";
                if (!allowed(bays[i], player)) return "Aircraft access denied";
                if (MCH_HangarTransfers.get(ship.worldObj).used(bays[i]))
                    return "This aircraft was already released. Bay retained for review";
                int best = -1;
                for (int j = 0; j < info.lifts.size(); j++) {
                    MCH_ShipInfo.Lift lift = info.lifts.get(j);
                    if (clearDeck(lift, player, bays[i]) && (best < 0 || p.xCoord * lift.x > 0)) best = j;
                }
                if (best < 0) return "Clear the lift parking area on the flight deck";
                begin(i, best, player.getUniqueID());
                return "Bay " + (i + 1) + " to lift " + (best + 1);
            }
            return "Stand beside a numbered bay or on the striped hatch";
        }
        for (int i = 0; i < info.lifts.size(); i++) {
            MCH_ShipInfo.Lift lift = info.lifts.get(i);
            if (near(p, lift.x, lift.z, 6)) return store(player, i, lift);
        }
        return "Stand by a lift";
    }

    private boolean allowed(NBTTagCompound bay, EntityPlayer player) {
        // checkTeam only considers current riders. Retain the depositing crew's access while unoccupied.
        UUID owner = new UUID(bay.getLong("OwnerMost"), bay.getLong("OwnerLeast"));
        return owner.equals(player.getUniqueID())
                || Integrations.arePlayersInSameFactionWGC(ship.worldObj, owner, player.getUniqueID())
                || (player.getTeam() != null && player.getTeam().getRegisteredName().equals(bay.getString("Team")));
    }

    private static boolean fits(MCH_AircraftInfo info) {
        if (info == null || info.isUAV || info.isTargetDrone) return false;
        for (Object part : info.extraBoundingBox) {
            MCH_BoundingBox b = (MCH_BoundingBox) part;
            if (Math.abs(b.offsetX) + b.halfWidth > 10 || b.offsetY + b.halfHeight > 8.5
                    || b.offsetZ - b.halfDepth < -18 || b.offsetZ + b.halfDepth > 10) return false;
        }
        return true;
    }

    private String store(EntityPlayer player, int index, MCH_ShipInfo.Lift lift) {
        int slot = 0;
        while (slot < ship.getShipInfo().bays.size() && bays[slot] != null) slot++;
        if (slot == ship.getShipInfo().bays.size()) return "Hangar full";
        double h = ship.getShipInfo().deck.height(lift.z);
        Vec3 pos = ship.getTransformedPosition(lift.x, h, lift.z);
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(pos.xCoord - 6, pos.yCoord - 1, pos.zCoord - 6,
                pos.xCoord + 6, pos.yCoord + 4, pos.zCoord + 6);
        MCH_EntityAircraft ac = null;
        for (Object e : ship.worldObj.getEntitiesWithinAABB(MCH_EntityAircraft.class, area)) {
            if (!(e instanceof MCP_EntityPlane || e instanceof MCH_EntityHeli)) continue;
            MCH_EntityAircraft candidate = (MCH_EntityAircraft) e;
            Vec3 p = local(candidate);
            if (candidate.isDead || !near(p, lift.x, lift.z, 4) || Math.abs(p.yCoord - h) > 0.2) continue;
            if (ac != null) return "Park only one aircraft on the lift mark";
            ac = candidate;
        }
        if (ac == null) return "Park an aircraft on the lift cross";
        if (!registered(ac)) return "Wait for the aircraft to finish loading";
        for (NBTTagCompound stored : bays)
            if (stored != null && MCH_HangarTransfers.id(stored).equals(ac.getUniqueID())) return "Aircraft already in hangar";
        long cycle = ac.getEntityData().getLong(MCH_HangarTransfers.CYCLE);
        if (cycle < MCH_HangarTransfers.get(ship.worldObj).completedCycles(ac.getUniqueID())) return "Aircraft save conflict";
        if (!ac.checkTeam(player) || player.getDistanceSqToEntity(ac) > 64) return "Move beside an accessible aircraft";
        // Only restrict new deposits so old saves can still release their aircraft.
        MCH_AircraftInfo info = ac.getAcInfo();
        if (!(info instanceof MCP_PlaneInfo) || !((MCP_PlaneInfo) info).carrierStorage)
            return "Hangar reserved for naval jets. Park this aircraft on deck";
        if (!fits(info) || !ac.getTypeName().matches("[a-zA-Z0-9_.-]{1,80}")) return "Aircraft does not fit";
        if (!ac.onGround || ac.isDestroyed() || ac.isBurning() || ac.getCurrentThrottle() > 0.01
                || ac.motionX * ac.motionX + ac.motionZ * ac.motionZ > 0.0025 || Math.abs(ac.motionY) > 0.08
                || ac.ridingEntity != null || ac.riddenByEntity != null || ac.isRepelling()
                || ac.getTowChainEntity() != null || ac.getTowedChainEntity() != null
                || ac.getSeats().length != ac.getSeatNum()) return "Stop, shut down and empty the aircraft first";
        for (MCH_EntitySeat seat : ac.getSeats()) {
            if (seat == null || seat.isDead || !registered(seat) || seat.getParent() != ac || seat.riddenByEntity != null)
                return "Empty all seats and racks first";
        }
        // Closing a still-open menu can return items to a player after the snapshot was taken.
        for (Object entry : ship.worldObj.playerEntities) {
            EntityPlayer viewer = (EntityPlayer) entry;
            Container menu = viewer.openContainer;
            if (menu != null && menu != viewer.inventoryContainer && (menu.getSlotFromInventory(ac, 0) != null
                    || menu.getSlotFromInventory(ac.getGuiInventory(), 0) != null)) return "Close the aircraft inventories first";
        }
        NBTTagCompound bay = new NBTTagCompound(), data = new NBTTagCompound();
        ac.writeToNBT(data);
        // Bound the carrier's chunk payload even if modded cargo contains large nested inventories.
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CompressedStreamTools.write(data, new DataOutputStream(bytes));
            if (bytes.size() > 96 * 1024) return "Aircraft data too large. Remove cargo first";
        } catch (IOException invalid) {
            return "Could not save aircraft";
        }
        bay.setInteger("Bay", slot);
        bay.setLong(MCH_HangarTransfers.CYCLE, cycle);
        bay.setBoolean("Plane", ac instanceof MCP_EntityPlane);
        bay.setLong("OwnerMost", player.getUniqueID().getMostSignificantBits());
        bay.setLong("OwnerLeast", player.getUniqueID().getLeastSignificantBits());
        if (player.getTeam() != null) bay.setString("Team", player.getTeam().getRegisteredName());
        bay.setTag("Aircraft", data);
        bays[slot] = bay;
        dirty(ship);
        dirty(ac);
        ac.setDead(false);
        begin(slot, index, null);
        return "Lift " + (index + 1) + " to bay " + (slot + 1);
    }

    private boolean clearDeck(MCH_ShipInfo.Lift lift, EntityPlayer caller, NBTTagCompound bay) {
        double h = ship.getShipInfo().deck.height(lift.z);
        Vec3 pos = ship.getTransformedPosition(lift.x, h, lift.z - 4);
        double angle = Math.toRadians(ship.rotationYaw);
        double c = Math.abs(Math.cos(angle)), s = Math.abs(Math.sin(angle));
        double rx = 10 * c + 14 * s, rz = 14 * c + 10 * s;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(pos.xCoord - rx, pos.yCoord, pos.zCoord - rz,
                pos.xCoord + rx, pos.yCoord + 9, pos.zCoord + rz);
        if (!ship.worldObj.checkChunksExist(MathHelper.floor_double(area.minX), MathHelper.floor_double(area.minY),
                MathHelper.floor_double(area.minZ), MathHelper.floor_double(area.maxX),
                MathHelper.floor_double(area.maxY), MathHelper.floor_double(area.maxZ))
                || !ship.worldObj.func_147461_a(area).isEmpty()) return false;
        for (Object entry : ship.worldObj.getEntitiesWithinAABBExcludingEntity(ship, area.expand(10, 1, 10))) {
            Entity e = (Entity) entry;
            if (e.isDead || e == ship || e.boundingBox.maxY < area.minY || e.boundingBox.minY > area.maxY) continue;
            Vec3 p = local(e);
            if (e instanceof MCH_EntityAircraft && near(p, lift.x, lift.z - 4, 21)) return false;
            // A flying caller above a plane need only clear its highest box plus room for the tail.
            // Keep the full exclusion zone for rotors, unknown geometry and everyone else.
            if (e == caller && flyingCreative(caller) && bay.getBoolean("Plane")) {
                MCH_AircraftInfo info = MCP_PlaneInfoManager.get(bay.getCompoundTag("Aircraft").getString("TypeName"));
                if (info != null && !info.extraBoundingBox.isEmpty()
                        && p.yCoord - h > Math.max(6, info.markerHeight + 2)) continue;
            }
            if ((e instanceof EntityLivingBase || e.canBePushed()) && Math.abs(p.xCoord - lift.x) < 10.5
                    && Math.abs(p.zCoord - lift.z + 4) < 14.5) return false;
        }
        return true;
    }

    private void begin(int slot, int lift, UUID player) {
        moving = slot;
        liftIndex = lift;
        requester = player;
        start = ship.worldObj.getTotalWorldTime();
        sync();
    }

    void tick() {
        if (moving < 0 || ship.worldObj.getTotalWorldTime() - start < TRAVEL) return;
        if (requester != null && !ship.isDead && !ship.isDestroyed() && registered(ship)
                && liftIndex < ship.getShipInfo().lifts.size() && moving < ship.getShipInfo().bays.size()) {
            EntityPlayer player = ship.worldObj.func_152378_a(requester);
            if (player != null && !canFinishDelivery(player)) {
                player.addChatMessage(new ChatComponentText("Lift cancelled. Aircraft kept in bay " + (moving + 1)
                        + ". Stay on foot aboard the carrier or fly nearby in creative."));
            } else if (player != null && ship.checkTeam(player) && allowed(bays[moving], player)) {
                if (deploy(player, ship.getShipInfo().lifts.get(liftIndex))) {
                    MCH_HangarTransfers.get(ship.worldObj).complete(bays[moving]);
                    bays[moving] = null;
                    dirty(ship);
                    player.addChatMessage(new ChatComponentText("Aircraft ready at lift " + (liftIndex + 1)));
                } else {
                    player.addChatMessage(new ChatComponentText("Lift " + (liftIndex + 1)
                            + " blocked or aircraft unavailable. Aircraft kept in bay " + (moving + 1)));
                }
            }
        }
        cancelTravel();
    }

    private boolean deploy(EntityPlayer player, MCH_ShipInfo.Lift lift) {
        NBTTagCompound bay = bays[moving], data = bay.getCompoundTag("Aircraft");
        if (!clearDeck(lift, player, bay)) return false;
        if (MCH_HangarTransfers.get(ship.worldObj).used(bay)) return false;
        String name = data.getString("TypeName");
        boolean plane = bay.getBoolean("Plane");
        if (!data.hasKey("UUIDMost") || !data.hasKey("UUIDLeast") || data.hasKey("Riding")
                || data.getTagList("Pos", 6).tagCount() != 3 || data.getTagList("Motion", 6).tagCount() != 3
                || data.getTagList("Rotation", 5).tagCount() != 2
                || !fits(plane ? MCP_PlaneInfoManager.get(name) : MCH_HeliInfoManager.get(name))) return false;
        // An interrupted world save can leave the same aircraft in another loaded chunk.
        UUID id = MCH_HangarTransfers.id(bay);
        for (Object entry : ship.worldObj.loadedEntityList)
            if (entry instanceof MCH_EntityAircraft && !((Entity) entry).isDead && id.equals(((Entity) entry).getUniqueID())) return false;
        MCH_EntityAircraft ac = plane ? new MCP_EntityPlane(ship.worldObj) : new MCH_EntityHeli(ship.worldObj);
        try {
            ac.readFromNBT((NBTTagCompound) data.copy());
        } catch (RuntimeException invalid) {
            MCH_Lib.Log(ship, "Cannot restore hangar aircraft %s at bay %d: %s", id, moving + 1, invalid.toString());
            return false;
        }
        if (ac.isDead || ac.isDestroyed() || !id.equals(ac.getUniqueID()) || !ac.checkTeam(player)) return false;
        ac.getEntityData().setLong(MCH_HangarTransfers.CYCLE, bay.getLong(MCH_HangarTransfers.CYCLE) + 1);
        ac.setCommonUniqueId(""); // Rebuild seats on join instead of looking for the old seat entities.
        Vec3 pos = ship.getTransformedPosition(lift.x, ship.getShipInfo().deck.height(lift.z), lift.z);
        ac.setPositionAndRotation(pos.xCoord, pos.yCoord + ac.yOffset, pos.zCoord, ship.rotationYaw, 0);
        ac.setRotRoll(0);
        ac.setCurrentThrottle(0);
        ac.motionX = ac.motionY = ac.motionZ = 0;
        ac.fallDistance = 0;
        ac.onGround = true;
        if (!ship.worldObj.spawnEntityInWorld(ac)) return false;
        if (ac.isDead || !registered(ac) || !ac.finishSeatCreationAfterSpawn()) {
            ac.setDead(false);
            return false;
        }
        dirty(ac);
        return true;
    }
}
