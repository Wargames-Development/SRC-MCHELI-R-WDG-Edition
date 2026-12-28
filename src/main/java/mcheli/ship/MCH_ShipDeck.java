package mcheli.ship;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.wrapper.W_Lib;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Cross sections run from stern to bow in model coordinates. Damage boxes are independent. */
final class MCH_ShipDeck {
    private final List<Vec3> sections = new ArrayList<>();
    private double aft, forward, maxWidth;

    void clear() {
        sections.clear();
        aft = forward = maxWidth = 0;
    }

    void add(double z, double halfWidth, double height) {
        if (Math.abs(z) > 256 || halfWidth <= 0 || halfWidth > 64 || height < 0 || height > 64
            || (!sections.isEmpty() && z <= lastZ())) {
            throw new IllegalArgumentException("Invalid deck section or out of order Z");
        }
        sections.add(Vec3.createVectorHelper(halfWidth, height, z));
        maxWidth = Math.max(maxWidth, halfWidth);
    }

    void setHelipad(double start, double end) {
        if (start >= end) throw new IllegalArgumentException("Invalid helipad limits");
        aft = start;
        forward = end;
    }

    void validate() {
        if (sections.size() == 1 || (aft < forward && (!enabled() || aft < firstZ() || forward > lastZ()))) {
            throw new IllegalArgumentException("Deck needs two or more sections covering the helipad");
        }
    }

    boolean enabled() { return sections.size() >= 2; }
    private double firstZ() { return sections.get(0).zCoord; }
    private double lastZ() { return sections.get(sections.size() - 1).zCoord; }

    double width(double z) { return interpolate(z, false); }
    double height(double z) { return interpolate(z, true); }

    private double interpolate(double z, boolean vertical) {
        if (enabled() && z >= firstZ()) {
            for (int i = 1; i < sections.size(); ++i) {
                Vec3 b = sections.get(i);
                if (z <= b.zCoord) {
                    Vec3 a = sections.get(i - 1);
                    double t = (z - a.zCoord) / (b.zCoord - a.zCoord);
                    return vertical ? a.yCoord + t * (b.yCoord - a.yCoord) : a.xCoord + t * (b.xCoord - a.xCoord);
                }
            }
        }
        return Double.NaN;
    }

    boolean onPad(double x, double z) {
        return aft < forward && z >= aft && z <= forward && Math.abs(x) <= width(z) - 1.0D;
    }

    Vec3 rail(Vec3 p) {
        if (!enabled() || Math.abs(p.yCoord) > 3) return null;
        double z = Math.max(firstZ(), Math.min(lastZ(), p.zCoord));
        double edge = Math.abs(p.xCoord) - width(z);
        if (Math.hypot(Math.max(0, edge), z - p.zCoord) > 3) return null;
        boolean end = p.zCoord <= firstZ() + 1 || p.zCoord >= lastZ() - 1;
        if (!end && edge < -2.5D) return null;
        double limit = Math.max(0, width(z) - 1);
        double x = end ? Math.min(Math.abs(p.xCoord), limit) : limit;
        return Vec3.createVectorHelper(Math.copySign(x, p.xCoord), height(z), z);
    }

    // Y is measured at the feet/skids. The local player's posY includes eye height in 1.7.10.
    static Vec3 local(Entity entity, double x, double y, double z, float yaw) {
        double angle = Math.toRadians(yaw);
        double c = Math.cos(angle), s = Math.sin(angle);
        double dx = entity.posX - x, dz = entity.posZ - z;
        return Vec3.createVectorHelper(dx * c + dz * s, entity.boundingBox.minY - y, dz * c - dx * s);
    }

    static boolean touches(double gap, double previousGap, double motionY, boolean helicopter) {
        if (motionY > (helicopter ? 0.0D : 0.08D)) return false;
        double tolerance = helicopter ? 0.08D : 0.32D;
        return gap <= tolerance && (gap >= -tolerance || previousGap >= 0.0D);
    }

    void update(MCH_EntityShip ship, float oldYaw) {
        // The stern may be many chunks from the entity origin. Only inspect players and the landing area.
        double reach = Math.max(-firstZ(), lastZ()) + maxWidth + 4;
        for (Object entry : ship.worldObj.playerEntities) {
            EntityPlayer player = (EntityPlayer) entry;
            if (player.isDead || player.capabilities.isFlying || player.noClip
                || (ship.worldObj.isRemote && !W_Lib.isClientPlayer(player))
                || player.getDistanceSqToEntity(ship) > reach * reach) continue;
            if (player.ridingEntity != null) {
                if (ship.worldObj.isRemote) {
                    MCH_EntityAircraft mount = MCH_EntityAircraft.getAircraft_RiddenOrControl(player);
                    if (mount instanceof MCH_EntityHeli) {
                        Vec3 pos = local(mount, ship.posX, ship.posY, ship.posZ, ship.rotationYaw);
                        if (onPad(pos.xCoord, pos.zCoord) && Math.abs(pos.yCoord - height(pos.zCoord)) < 0.5D) {
                            ((MCH_EntityHeli) mount).landedOn(ship);
                        }
                    }
                }
                continue;
            }
            Vec3 p = local(player, ship.prevPosX, ship.prevPosY, ship.prevPosZ, oldYaw);
            double h = height(p.zCoord);
            if (Math.abs(p.xCoord) <= width(p.zCoord)
                && touches(p.yCoord - h, p.yCoord - h + player.prevPosY - player.posY, player.motionY, false)) {
                carry(ship, player, p, h);
            }
            if (ship.worldObj.isRemote && ship.canReachDeck(player)) {
                MCH_PacketBoardShip.offer(ship, player);
            }
        }
        if (ship.worldObj.isRemote || aft >= forward) return;
        Vec3 center = ship.getTransformedPosition(0, 0, (aft + forward) * 0.5D);
        double radius = (forward - aft) * 0.5D + maxWidth + 2;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(center.xCoord - radius, center.yCoord - 1,
            center.zCoord - radius, center.xCoord + radius, center.yCoord + Math.max(height(aft), height(forward)) + 3,
            center.zCoord + radius);
        for (Object entry : ship.worldObj.getEntitiesWithinAABB(MCH_EntityHeli.class, area)) {
            MCH_EntityHeli heli = (MCH_EntityHeli) entry;
            if (heli.isDead || heli.ridingEntity != null || heli.isDestroyed() || heli.getAcInfo() == null) continue;
            Vec3 p = local(heli, ship.prevPosX, ship.prevPosY, ship.prevPosZ, oldYaw);
            if (!onPad(p.xCoord, p.zCoord)) continue;
            double h = height(p.zCoord);
            double gap = p.yCoord - h;
            if (!touches(gap, gap + heli.prevPosY - heli.posY, heli.motionY, true)) continue;
            if (!carry(ship, heli, p, h)) continue;
            heli.motionX = heli.motionZ = 0;
            heli.setRotYaw(heli.getRotYaw() + MathHelper.wrapAngleTo180_float(ship.rotationYaw - oldYaw));
            heli.landedOn(ship);
        }
    }

    private static boolean carry(MCH_EntityShip ship, Entity entity, Vec3 p, double height) {
        // Match local() precision. A lookup-table rotation each tick lets a parked aircraft drift aft.
        double angle = Math.toRadians(ship.rotationYaw);
        double c = Math.cos(angle), s = Math.sin(angle);
        double x = ship.posX + p.xCoord * c - p.zCoord * s;
        double z = ship.posZ + p.xCoord * s + p.zCoord * c;
        double dy = ship.posY + height - entity.boundingBox.minY;
        // A moving ship must not push people through docks or force a receiving chunk to load.
        if (!ship.worldObj.blockExists(MathHelper.floor_double(x), MathHelper.floor_double(ship.posY + height),
            MathHelper.floor_double(z))) return false;
        if ((Math.abs(x - entity.posX) + Math.abs(dy) + Math.abs(z - entity.posZ) > 0.00001D)
            && !ship.worldObj.func_147461_a(entity.boundingBox.getOffsetBoundingBox(x - entity.posX, dy, z - entity.posZ)).isEmpty()) {
            return false;
        }
        entity.setPosition(x, entity.posY + dy, z);
        entity.motionY = 0;
        entity.fallDistance = 0;
        entity.onGround = true;
        return true;
    }
}
