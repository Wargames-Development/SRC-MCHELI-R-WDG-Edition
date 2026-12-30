package mcheli.ship;

import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.aircraft.MCH_PacketStatusRequest;
import mcheli.aircraft.MCH_PacketSeatListResponse;
import mcheli.aircraft.MCH_SeatInfo;
import mcheli.mob.MCH_EntityGunner;
import mcheli.mob.MCH_ItemSpawnGunner;
import mcheli.vehicle.MCH_PacketVehiclePlayerControl;
import mcheli.weapon.MCH_EntityAAMissile;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S1BPacketEntityAttach;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public class MCH_EntityShip extends MCH_EntityAircraft {
    private static final int ENGINE_RUNNING = 16;
    private static final int REVERSE = 17;
    private volatile HelmInput helm;
    private boolean helmActive;
    private boolean neutralHold;
    private float rudder;
    private double enginePower;
    private double speedKnots;
    // Server-only missile ID -> illuminated target ID. Prune on launch, so an
    // unloaded missile cannot hold a channel or keep an entity or chunk alive.
    private Map<Integer, Integer> illuminations;
    private float soundLoad;
    final MCH_ShipHangar hangar = new MCH_ShipHangar(this);

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataWatcher().addObject(17, 0.0F);
        getDataWatcher().addObject(MCH_ShipHangar.DISPLAY, "");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        hangar.write(tag);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (!worldObj.isRemote && !isDestroyed()) hangar.read(tag);
    }

    @Override
    public void onChunkLoad() {
        super.onChunkLoad();
        // Forge may reactivate a dormant chunk without reading the ship NBT again.
        if (!worldObj.isRemote && !hangar.empty()) hangar.cancelTravel();
    }

    @Override
    protected boolean canPickUpByAttack(EntityPlayer player) {
        return hangar.empty() && super.canPickUpByAttack(player);
    }

    public boolean hasCrewDeck() {
        return getShipInfo() != null && getShipInfo().deck.enabled();
    }

    // Vanilla otherwise saves the entire occupied ship in the pilot's Riding tag instead of the chunk.
    @Override
    public boolean writeMountToNBT(NBTTagCompound tag) {
        return !(hasCrewDeck() && riddenByEntity instanceof EntityPlayer) && super.writeMountToNBT(tag);
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return hasCrewDeck() && riddenByEntity instanceof EntityPlayer
                ? super.writeMountToNBT(tag) : super.writeToNBTOptional(tag);
    }

    public int getSpeedKnots() {
        return (int) Math.round(speedKnots);
    }

    static final class HelmInput {
        final int pilotId, tick;
        final boolean forward, reverse, left, right, brake;

        HelmInput(int pilotId, int tick, MCH_PacketVehiclePlayerControl input) {
            this.pilotId = pilotId;
            this.tick = tick;
            brake = input.useBrake;
            forward = !brake && input.throttleUp;
            reverse = !brake && input.throttleDown;
            left = input.moveLeft;
            right = input.moveRight;
        }

        boolean active(int currentPilot, int now) {
            return pilotId == currentPilot && now - tick >= 0 && now - tick <= 20;
        }
    }

    public MCH_EntityShip(World world) {
        super(world);
        preventEntitySpawning = true;
        weapons = createWeapon(0);
    }

    @Override
    public String getKindName() {
        return "ships";
    }

    @Override
    public String getEntityType() {
        return "Ship";
    }

    public MCH_ShipInfo getShipInfo() {
        return (MCH_ShipInfo) getAcInfo();
    }

    public boolean hasIlluminationChannel(Entity target) {
        if (illuminations == null) return getShipInfo().radarIlluminationChannels > 0;
        illuminations.entrySet().removeIf(entry -> {
            Entity round = worldObj.getEntityByID(entry.getKey());
            if (!(round instanceof MCH_EntityAAMissile) || round.isDead) return true;
            MCH_EntityAAMissile missile = (MCH_EntityAAMissile)round;
            return missile.shootingAircraft != this || missile.targetEntity == null || missile.targetEntity.isDead
                || missile.targetEntity != worldObj.getEntityByID(entry.getValue());
        });
        return illuminations.containsValue(target.getEntityId())
            || new HashSet<>(illuminations.values()).size() < getShipInfo().radarIlluminationChannels;
    }

    public void registerIllumination(MCH_EntityAAMissile missile, Entity target) {
        if (illuminations == null) illuminations = new HashMap<>();
        illuminations.put(missile.getEntityId(), target.getEntityId());
    }

    @Override
    protected boolean isWithinInventoryReach(EntityPlayer player) {
        // Large ships place the helm well outside the hull origin's interaction radius.
        if (player == null || player.isDead || isDead || isDestroyed() || player.worldObj != worldObj
            || riddenByEntity != player || player.ridingEntity != this) return false;
        MCH_SeatInfo helm = getSeatInfo(0);
        if (helm == null || helm.pos == null) return false;
        Vec3 pos = getTransformedPosition(helm.pos.xCoord, helm.pos.yCoord + player.yOffset - 0.5D,
            helm.pos.zCoord, posX, posY, posZ, helm.rotSeat);
        return player.getDistanceSq(pos.xCoord, pos.yCoord, pos.zCoord) <= 144.0D;
    }

    @Override
    protected boolean hasReloadSupport() {
        // Use the same waterline as the helm if vanilla hasn't flagged the hull as wet.
        if (!onGround && !isInWater() && canFloatWater() && MCH_ShipMotion.afloat(getWaterDepth(), onGround)) {
            return true;
        }
        return super.hasReloadSupport();
    }

    @Override
    public Item getItem() {
        return getShipInfo() == null ? null : getShipInfo().item;
    }

    @Override
    public void changeType(String type) {
        MCH_ShipInfo info = MCH_ShipInfoManager.get(type);
        if (info == null) {
            if (shouldDiscardForMissingAircraftInfo(type)) setDead();
            return;
        }
        markAircraftInfoResolved();
        setAcInfo(info);
        onAcInfoReloaded();
        newSeats(info.getNumSeatAndRack());
        weapons = createWeapon(1 + getSeatNum());
        initPartRotation(rotationYaw, rotationPitch);
    }

    @Override
    public void onAcInfoReloaded() {
        super.onAcInfoReloaded();
        yOffset = height / 2.0F;
        setPosition(posX, posY, posZ);
    }

    @Override
    public boolean canMountWithNearEmptyMinecart() {
        return false;
    }

    @Override
    public boolean canSwitchFreeLook() {
        return false;
    }

    @Override
    public String getDefaultSoundName() {
        return "";
    }

    @Override
    public float getSoundVolume() {
        return MCH_ShipMotion.engineVolume(getCommonStatus(ENGINE_RUNNING) && !isDestroyed(), soundLoad);
    }

    public boolean isReversing() {
        return getCommonStatus(REVERSE);
    }

    @Override
    public float getSoundPitch() {
        return 0.8F + 0.4F * soundLoad;
    }

    @Override
    public void onUpdateAngles(float partialTicks) {
        // The helm controls the hull. Mouse movement only changes the view.
    }

    @Override
    public boolean hasBrake() {
        return true;
    }

    public void receiveHelmInput(EntityPlayer pilot, MCH_PacketVehiclePlayerControl input) {
        if (!worldObj.isRemote && input.valid && riddenByEntity == pilot && pilot.ridingEntity == this) {
            // Netty publishes a single immutable sample. Only the server tick applies it.
            helm = new HelmInput(pilot.getEntityId(), ticksExisted, input);
        }
    }

    @Override
    public void updateControl() {
        if (!worldObj.isRemote) {
            HelmInput input = helm;
            Entity pilot = riddenByEntity;
            helmActive = input != null && pilot != null && !pilot.isDead && pilot.ridingEntity == this
                && input.active(pilot.getEntityId(), ticksExisted);
            throttleUp = helmActive && input.forward;
            throttleDown = helmActive && input.reverse;
            moveLeft = helmActive && input.left;
            moveRight = helmActive && input.right;
            setBrake(helmActive && input.brake && !isDestroyed());
        }
        super.updateControl();
    }

    @Override
    public void unmountEntity() {
        helm = null;
        helmActive = false;
        setBrake(false);
        enginePower = 0;
        neutralHold = false;
        super.unmountEntity();
    }

    @Override
    public void onUpdate() {
        if (!worldObj.isRemote && getAcInfo() == null) {
            changeType(getTypeName());
            if (getAcInfo() == null) return;
        }
        super.onUpdate();
    }

    @Override
    public void onUpdateAircraft() {
        if (worldObj.isRemote && !isRequestedSyncStatus) {
            isRequestedSyncStatus = true;
            MCH_PacketStatusRequest.requestStatus(this);
        }
        if (lastRiddenByEntity == null && getRiddenByEntity() != null) initCurrentWeapon(getRiddenByEntity());
        updateWeapons();
        onUpdate_Seats();
        updateCameraViewers();
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        float oldYaw = rotationYaw;
        if (worldObj.isRemote) {
            setCurrentThrottle(getThrottle());
            // Tracker yaw is quantized and may arrive separately from position updates.
            float heading = rotationYaw;
            if (aircraftPosRotInc > 0) applyServerPositionAndRotation();
            float delta = MathHelper.wrapAngleTo180_float(getDataWatcher().getWatchableObjectFloat(17) - heading);
            rotationYaw = (heading + (Math.abs(delta) < 0.02F ? delta : delta / 3.0F)) % 360.0F;
            double knots = Math.hypot(posX - prevPosX, posZ - prevPosZ) * 20.0D * 3600.0D / 1852.0D;
            speedKnots += (knots - speedKnots) * 0.25D;
            soundLoad = MCH_ShipMotion.soundLoad(getCurrentThrottle(), speedKnots, getShipInfo().speed);
            updateCamera(posX, posY, posZ);
            if (!isDestroyed() && !getAcInfo().particleSplashs.isEmpty()) MCH_MOD.proxy.spawnShipWake(this);
        } else {
            updateHull(getShipInfo());
        }
        if (hasDeck()) {
            getShipInfo().deck.update(this, oldYaw);
            if (!worldObj.isRemote) hangar.tick();
        }
    }

    private boolean hasDeck() {
        return !isDead && !isDestroyed() && hasCrewDeck();
    }

    @Override
    public void onUpdate_Seats() {
        if (hasCrewDeck()) {
            // Unloading a chunk unregisters the seat without setting isDead.
            MCH_EntitySeat[] seats = getSeats();
            for (int i = 0; i < seats.length; i++) {
                MCH_EntitySeat seat = seats[i];
                if (seat == null || worldObj.getEntityByID(seat.getEntityId()) == seat) continue;
                seats[i] = null;
                if (!worldObj.isRemote && seat.riddenByEntity instanceof EntityPlayer && seat.riddenByEntity.ridingEntity == seat) {
                    EntityPlayer player = (EntityPlayer) seat.riddenByEntity;
                    player.mountEntity(null);
                    MCH_SeatInfo station = getSeatInfo(i + 1);
                    if (station != null && station.pos != null) setUnmountPosition(player, station.pos);
                }
                seat.setParent(null);
            }
        }
        super.onUpdate_Seats();
    }

    @Override
    public void searchSeat() {
        if (!hasCrewDeck()) {
            super.searchSeat();
            return;
        }
        // Search at each missing station. The outer guns can be over 100 blocks from the hull origin.
        for (int i = 0; i < getSeats().length; i++) {
            if (getSeat(i) != null) continue;
            Vec3 p = stationPosition(i);
            if (p == null) continue;
            AxisAlignedBB area = AxisAlignedBB.getBoundingBox(p.xCoord - 5, p.yCoord - 4, p.zCoord - 5,
                    p.xCoord + 5, p.yCoord + 4, p.zCoord + 5);
            for (Object entry : worldObj.getEntitiesWithinAABB(MCH_EntitySeat.class, area)) {
                MCH_EntitySeat seat = (MCH_EntitySeat) entry;
                if (seat.isDead || seat.seatID != i || !getCommonUniqueId().equals(seat.parentUniqueID)
                        || worldObj.getEntityByID(seat.getEntityId()) != seat) continue;
                setSeat(i, seat);
                seat.setParent(this);
                break;
            }
        }
    }

    private Vec3 stationPosition(int index) {
        MCH_SeatInfo station = getSeatInfo(index + 1);
        if (station == null || station.pos == null) return null;
        Vec3 p = getTransformedPosition(station.pos.xCoord, station.pos.yCoord, station.pos.zCoord,
                posX, posY, posZ, station.rotSeat);
        return worldObj.blockExists(MathHelper.floor_double(p.xCoord), MathHelper.floor_double(p.yCoord),
                MathHelper.floor_double(p.zCoord)) ? p : null;
    }

    @Override
    protected boolean spawnSeat(int index) {
        if (!hasCrewDeck()) return super.spawnSeat(index);
        Vec3 p = stationPosition(index);
        return p != null && spawnSeatAt(index, p.xCoord, p.yCoord, p.zCoord);
    }

    private boolean tracking(EntityPlayer player, Entity target) {
        return worldObj.getEntityByID(target.getEntityId()) == target
                && (!(worldObj instanceof WorldServer)
                || ((WorldServer) worldObj).getEntityTracker().getTrackingPlayers(target).contains(player));
    }

    @Override
    protected boolean mountPassenger(EntityPlayer player, MCH_EntitySeat seat) {
        if (!hasCrewDeck()) return super.mountPassenger(player, seat);
        Vec3 station = stationPosition(seat.seatID);
        if (station == null || seat.getDistanceSq(station.xCoord, station.yCoord, station.zCoord) > 25
                || !tracking(player, seat) || !tracking(player, this)) {
            showBoardingMessage(player, "Station out of view. Move closer and try again.");
            return false;
        }
        if (player instanceof EntityPlayerMP) {
            MCH_PacketSeatListResponse.sendSeatList(this, player);
            // EntityPlayerMP sends its current position immediately after the attach packet.
            player.setPosition(seat.posX, seat.posY, seat.posZ);
        }
        if (!super.mountPassenger(player, seat)) return false;
        seat.updateRiderPosition();
        return true;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        // A hull or seat click must leave the gunner item free to handle placement.
        if (player.getHeldItem() != null && player.getHeldItem().getItem() instanceof MCH_ItemSpawnGunner) return false;
        return super.interactFirst(player);
    }

    private boolean withinBoardingReach(EntityPlayer player) {
        if (!hasDeck() || player.worldObj != worldObj || !player.isEntityAlive() || player.ridingEntity != null
            || !getShipInfo().canRide) return false;
        Vec3 p = MCH_ShipDeck.local(player, posX, posY, posZ, rotationYaw);
        MCH_ShipDeck deck = getShipInfo().deck;
        if (player.isInWater()) return deck.rail(p) != null;
        return Math.abs(p.xCoord) <= deck.width(p.zCoord) && Math.abs(p.yCoord - deck.height(p.zCoord)) <= 0.6D;
    }

    public static final double DECK_GUNNER_REACH = 11.0D;

    static boolean besideElevatedStation(Vec3 player, Vec3 seat, double range) {
        // The deckhouse can occupy the whole space below a centerline mount.
        // Allow access from either side walkway, still abreast of the station.
        double dx = seat.xCoord - player.xCoord, dz = seat.zCoord - player.zCoord;
        double height = seat.yCoord - player.yCoord;
        return height > 5 && height <= 12 && Math.abs(dz) < range
            && dx * dx + dz * dz <= DECK_GUNNER_REACH * DECK_GUNNER_REACH;
    }

    public MCH_EntitySeat nearbyDeckStation(EntityPlayer player, double range) {
        if (!withinBoardingReach(player) || player.isInWater()) return null;
        return getSeat(nearestStation(player, Math.min(5.0D, range), true) - 1);
    }

    boolean canReachDeck(EntityPlayer player) {
        if (player.getHeldItem() != null) return false;
        if (hasDeck() && hangar.atControl(player)) return true;
        if (!player.isSneaking()) return withinBoardingReach(player);
        MCH_EntitySeat seat = nearbyDeckStation(player, 5.0D);
        return seat != null && seat.riddenByEntity instanceof MCH_EntityGunner;
    }

    void board(EntityPlayer player) {
        if (worldObj.isRemote || player.getHeldItem() != null) return;
        // A client that missed the original attach can still click from the old station.
        if (player instanceof EntityPlayerMP && player.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat) player.ridingEntity;
            if (hasDeck() && seat.getParent() == this && seat.riddenByEntity == player
                    && getSeat(seat.seatID) == seat && tracking(player, seat) && tracking(player, this)) {
                MCH_PacketSeatListResponse.sendSeatList(this, player);
                ((EntityPlayerMP) player).playerNetServerHandler.sendPacket(new S1BPacketEntityAttach(0, player, seat));
            }
            return;
        }
        if (hasDeck() && hangar.atControl(player)) {
            showBoardingMessage(player, hangar.use(player));
            return;
        }
        if (player.isSneaking()) {
            // The operator may be several blocks above the walkable deck.
            MCH_EntitySeat seat = nearbyDeckStation(player, 5.0D);
            if (seat != null && seat.riddenByEntity instanceof MCH_EntityGunner) seat.riddenByEntity.interactFirst(player);
            return;
        }
        if (!withinBoardingReach(player)) return;
        if (!checkTeam(player)) {
            showBoardingMessage(player, "Boarding denied. You must be in the same faction or team.");
            return;
        }
        if (player.isInWater()) {
            Vec3 p = MCH_ShipDeck.local(player, posX, posY, posZ, rotationYaw);
            Vec3 rail = getShipInfo().deck.rail(p);
            if (rail != null && placeOnDeck(player, rail.xCoord, rail.zCoord)) {
                showBoardingMessage(player, getShipInfo().lifts.isEmpty()
                        ? "Right-click with an empty hand\nNear a weapon to crew it   |   Elsewhere for the helm"
                        : "Empty hand + right-click for helm or nearby gun\nSneak + right-click on striped H for hangar or beside a parked aircraft to store");
            }
            return;
        }
        int station = nearestStation(player, 5.0D, false);
        if (station == 0) super.interactFirst(player);
        else if (!tryMountSeat(player, station)) showBoardingMessage(player, "Weapon station unavailable");
    }

    private int nearestStation(EntityPlayer player, double range, boolean aiGunner) {
        Vec3 p = MCH_ShipDeck.local(player, posX, posY, posZ, rotationYaw);
        int station = 0;
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 1; i < getShipInfo().getNumSeat(); i++) {
            MCH_SeatInfo seat = getSeatInfo(i);
            if (seat == null || !seat.gunner) continue;
            double dx = seat.pos.xCoord - p.xCoord, dz = seat.pos.zCoord - p.zCoord;
            double distance = dx * dx + dz * dz;
            if (distance >= range * range && !(aiGunner && besideElevatedStation(p, seat.pos, range))) continue;
            if (distance < nearest && (!aiGunner || MCH_EntityGunner.canMount(getSeat(i - 1)))) {
                station = i;
                nearest = distance;
            }
        }
        return station;
    }

    private boolean placeOnDeck(EntityPlayer player, double x, double z) {
        MCH_ShipDeck deck = getShipInfo().deck;
        if (!(Math.abs(x) <= deck.width(z) - 0.35D)) return false;
        return placeAtLevel(player, x, deck.height(z), z);
    }

    boolean placeAtLevel(EntityPlayer player, double x, double height, double z) {
        Vec3 point = getTransformedPosition(x, height + 0.02D, z);
        AxisAlignedBB box = player.boundingBox.getOffsetBoundingBox(point.xCoord - player.posX,
            point.yCoord - player.boundingBox.minY, point.zCoord - player.posZ);
        if (!worldObj.blockExists(MathHelper.floor_double(point.xCoord), MathHelper.floor_double(point.yCoord),
            MathHelper.floor_double(point.zCoord)) || !worldObj.func_147461_a(box).isEmpty()) return false;
        player.motionX = player.motionY = player.motionZ = 0;
        player.fallDistance = 0;
        player.setPositionAndUpdate(point.xCoord, point.yCoord, point.zCoord);
        return true;
    }

    @Override
    public void setUnmountPosition(Entity rider, Vec3 seat) {
        if (hasDeck() && rider instanceof EntityPlayer) {
            if (worldObj.isRemote || rider.isDead || rider.ridingEntity != null) return;
            double side = Math.copySign(Math.max(0, getShipInfo().deck.width(seat.zCoord) - 1.2D), seat.xCoord);
            if (placeOnDeck((EntityPlayer) rider, side, seat.zCoord)
                || placeOnDeck((EntityPlayer) rider, -side, seat.zCoord)) return;
        }
        super.setUnmountPosition(rider, seat);
    }

    public boolean supportsPlane(Entity plane, double dx, double dz) {
        if (!hasDeck() || plane.worldObj != worldObj || plane.ridingEntity != null) return false;
        double angle = Math.toRadians(rotationYaw), c = Math.cos(angle), s = Math.sin(angle);
        double x = plane.posX + dx - posX, z = plane.posZ + dz - posZ;
        double localZ = z * c - x * s;
        MCH_ShipDeck deck = getShipInfo().deck;
        return deck.onRunway(x * c + z * s, localZ)
            && Math.abs(plane.boundingBox.minY - posY - deck.height(localZ)) <= (worldObj.isRemote ? 0.5D : 0.08D);
    }

    public boolean dismountHelicopter(Entity heli, Entity rider) {
        return dismountAircraft(heli, rider);
    }

    public boolean dismountAircraft(Entity aircraft, Entity rider) {
        if (!hasDeck() || worldObj.isRemote || !(rider instanceof EntityPlayer) || rider.ridingEntity != null
            || aircraft.worldObj != worldObj || rider.worldObj != worldObj) return false;
        Vec3 p = MCH_ShipDeck.local(aircraft, posX, posY, posZ, rotationYaw);
        MCH_ShipDeck deck = getShipInfo().deck;
        boolean supported = aircraft instanceof mcheli.plane.MCP_EntityPlane
            ? deck.onRunway(p.xCoord, p.zCoord) : deck.onPad(p.xCoord, p.zCoord);
        if (!supported || Math.abs(p.yCoord - deck.height(p.zCoord)) > 0.25D) return false;
        double side = p.xCoord > 0 ? -3.5D : 3.5D;
        return placeOnDeck((EntityPlayer) rider, p.xCoord + side, p.zCoord)
            || placeOnDeck((EntityPlayer) rider, p.xCoord - side, p.zCoord);
    }

    // Clear the swept hull before collision resolution can stop the boat. Include pads
    // supporting an already grounded hull, even when it has lost all forward motion.
    void clearLilyPads(AxisAlignedBB hull) {
        int minY = MathHelper.floor_double(hull.minY - 0.125D);
        int maxY = MathHelper.floor_double(hull.maxY);
        for (int x = MathHelper.floor_double(hull.minX); x < hull.maxX; x++) {
            for (int z = MathHelper.floor_double(hull.minZ); z < hull.maxZ; z++) {
                if (!worldObj.blockExists(x, 64, z)) continue;
                for (int y = minY; y <= maxY; y++) {
                    if (worldObj.getBlock(x, y, z) == Blocks.waterlily) clearCollisionBlock(x, y, z);
                }
            }
        }
    }

    @Override
    public void destroyAircraft(DamageSource source) {
        if (!worldObj.isRemote && !hangar.empty()) hangar.destroy();
        super.destroyAircraft(source);
        MCH_ShipInfo info = getShipInfo();
        if (!worldObj.isRemote && info != null && info.isFloat && !onGround && getWaterDepth() > 0.0D) {
            setDespawnCount(MCH_ShipMotion.wreckLifetime(getDespawnCount(), info.markerHeight));
        }
    }

    private void updateHull(MCH_ShipInfo info) {
        // canFloatWater() deliberately goes false on destruction. Wrecks still need water drag.
        double depth = info.isFloat ? getWaterDepth() : 0.0D;
        boolean wreck = isDestroyed();
        boolean powered = helmActive && !wreck && MCH_ShipMotion.afloat(depth, onGround)
            && ridingEntity == null && riddenByEntity != null
            && canUseFuel() && getHP() * 100.0D / getMaxHP() >= info.engineShutdownThreshold;
        if (lastRiddenByEntity != riddenByEntity) {
            enginePower = 0;
            neutralHold = false;
        }
        // Require a fresh press to cross neutral so the pilot can stop without selecting reverse.
        if (!powered || (!throttleUp && !throttleDown)) neutralHold = false;
        double previous = enginePower;
        boolean braking = getBrake();
        enginePower = MCH_ShipMotion.throttle(previous, powered && !neutralHold && !braking, throttleUp, throttleDown, info);
        if (powered && !braking && previous != 0 && enginePower == 0) neutralHold = true;
        setCommonStatus(ENGINE_RUNNING, powered);
        setCommonStatus(REVERSE, enginePower < 0);
        setCurrentThrottle(Math.abs(enginePower));
        setThrottle(getCurrentThrottle());
        int steer = moveLeft == moveRight ? 0 : moveRight ? 1 : -1;
        rudder = powered ? MCH_ShipMotion.rudder(rudder, steer) : 0.0F;
        motionY = wreck && depth > 0.0D
            ? MCH_ShipMotion.sinkingSpeed(motionY, info.markerHeight)
            : MCH_ShipMotion.vertical(motionY, depth, isInWater() ? info.gravityInWater : info.gravity);
        if (depth > 0.0D && !onGround) {
            double yaw = Math.toRadians(rotationYaw);
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            double forward = MCH_ShipMotion.forwardSpeed(motionZ * cos - motionX * sin, enginePower, info);
            if (braking || wreck) forward = MCH_ShipMotion.brake(forward);
            double sideways = (motionX * cos + motionZ * sin) * 0.72D;
            rotationYaw = (rotationYaw + MCH_ShipMotion.turn(forward, rudder, info)) % 360.0F;
            yaw = Math.toRadians(rotationYaw);
            sin = Math.sin(yaw);
            cos = Math.cos(yaw);
            motionX = sideways * cos - forward * sin;
            motionZ = sideways * sin + forward * cos;
            double speed = Math.sqrt(motionX * motionX + motionZ * motionZ);
            if (speed > info.speed) {
                motionX *= info.speed / speed;
                motionZ *= info.speed / speed;
            }
        } else if (onGround || isInWater()) {
            motionX *= 0.5D;
            motionZ *= 0.5D;
        }
        getDataWatcher().updateObject(17, rotationYaw);
        if (info.breakLilyPads && MCH_Config.Collision_DestroyBlock.prmBool
            && (onGround || motionX != 0.0D || motionZ != 0.0D || motionY < 0.0D)) {
            clearLilyPads(boundingBox.addCoord(motionX, motionY, motionZ));
        }
        moveEntity(motionX, motionY, motionZ);
        onUpdate_updateBlock();
        if (riddenByEntity != null && riddenByEntity.isDead) unmountEntity();
    }
}
