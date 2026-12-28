package mcheli.tool;

import com.google.common.io.ByteArrayDataInput;
import mcheli.MCH_Config;
import mcheli.MCH_Math;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.multiplay.MCH_Multiplay;
import mcheli.multiplay.MCH_PacketIndSpotEntity;
import mcheli.multiplay.MCH_TargetType;
import mcheli.integration.dh.DhLaserTerrainBridge;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.weapon.MCH_LaserTargeting;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

public class MCH_ToolPacketHandler {
    private static final Map<EntityPlayerMP, Request> pending = new LinkedHashMap<>();
    private static final Map<EntityPlayerMP, Integer> lastUse = new WeakHashMap<>();
    private static final int MAX_TARGETS = 32;
    private static final double CONE = Math.cos(Math.toRadians(40));

    private static final class Request {
        final int filter;
        final World world;
        Vec3 eye, look, end;
        int started, nextAttempt;
        boolean spotted;
        ArrayList<Entity> targets;

        Request(EntityPlayer player, int filter) {
            this.world = player.worldObj;
            this.filter = filter;
        }
    }

    public static void onPacket_IndSpotEntity(EntityPlayer player, ByteArrayDataInput data) {
        if (!(player instanceof EntityPlayerMP)) return;
        MCH_PacketIndSpotEntity pc = new MCH_PacketIndSpotEntity();
        pc.readData(data);
        if (pc.targetFilter != 0 && pc.targetFilter != 3 && pc.targetFilter != 60) return;
        synchronized (pending) {
            if (pending.size() < 128 && !pending.containsKey(player))
                pending.put((EntityPlayerMP) player, new Request(player, pc.targetFilter));
        }
    }

    // Live blocks and the distant terrain cache must be queried on the server tick.
    public static void drainRangeFinderRequests() {
        int budget;
        synchronized (pending) {
            budget = Math.min(16, pending.size());
        }
        for (int i = 0; i < budget; i++) {
            EntityPlayerMP player;
            Request request;
            synchronized (pending) {
                if (pending.isEmpty()) return;
                player = pending.keySet().iterator().next();
                request = pending.remove(player);
            }
            if (player.worldObj != request.world || !player.isEntityAlive()
                    || !player.isUsingItem() || !MCH_ItemRangeFinder.canUse(player)
                    || !player.worldObj.playerEntities.contains(player)) continue;
            if (request.eye == null) {
                Integer last = lastUse.get(player);
                if (last != null && player.ticksExisted - last < MCH_ItemRangeFinder.USE_COOLDOWN) continue;
                lastUse.put(player, player.ticksExisted);
                request.started = player.ticksExisted;
                request.eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
                if (request.filter == 0) {
                    request.end = MCH_ItemRangeFinder.laserEnd(request.eye, player.rotationYaw, player.rotationPitch);
                } else {
                    request.look = MCH_Math.aimDirection(player.rotationYaw, player.rotationPitch);
                    ItemStack stack = player.getHeldItem();
                    if (stack.getItemDamage() >= stack.getMaxDamage()) continue;
                    if (MCH_Config.RangeFinderConsume.prmBool) stack.damageItem(1, player);
                    request.targets = candidates(player, request);
                }
            }
            // DH reads are asynchronous. Retry only unresolved rays from the original server aim.
            int age = player.ticksExisted - request.started;
            if (age > 20) continue;
            boolean finished = age >= request.nextAttempt && resolve(player, request);
            if (!finished && age < 20) {
                if (age >= request.nextAttempt) request.nextAttempt = age + 4;
                synchronized (pending) {
                    if (pending.size() < 128) pending.put(player, request);
                }
                continue;
            }
            W_WorldFunc.MOD_playSoundAtEntity(player, request.spotted ? "pi" : "ng", 1.0F, 1.0F);
        }
    }

    private static boolean resolve(EntityPlayerMP player, Request request) {
        Vec3 eye = request.eye;
        if (request.filter == 0) {
            Vec3 end = request.end;
            Vec3 hit = MCH_LaserTargeting.traceServer(player.worldObj, eye, end, true);
            if (hit == null) {
                warmTerrain(request, end);
                return false;
            }
            if (hit == end) {
                MCH_Multiplay.sendMarkPointToSameTeam(player, 0, 1000, 0);
                return true;
            }
            // Step just inside the hit face before flooring to the marked block.
            Vec3 inside = hit.addVector((end.xCoord - eye.xCoord) * 1.0E-8D,
                    (end.yCoord - eye.yCoord) * 1.0E-8D, (end.zCoord - eye.zCoord) * 1.0E-8D);
            MCH_Multiplay.sendMarkPointToSameTeam(player, MathHelper.floor_double(inside.xCoord),
                    MathHelper.floor_double(inside.yCoord) + 2, MathHelper.floor_double(inside.zCoord));
            request.spotted = true;
            return true;
        }
        int[] ids = new int[request.targets.size()];
        int count = 0;
        for (Iterator<Entity> it = request.targets.iterator(); it.hasNext();) {
            Entity entity = it.next();
            if (!entity.isDead && request.world.getEntityByID(entity.getEntityId()) == entity
                    && alignment(request, entity) >= CONE) {
                Vec3 target = Vec3.createVectorHelper(entity.posX, targetY(entity), entity.posZ);
                Vec3 hit = MCH_LaserTargeting.traceServer(request.world, eye, target, false);
                if (hit == null) {
                    warmTerrain(request, target);
                    continue;
                }
                if (hit == target) ids[count++] = entity.getEntityId();
            }
            it.remove();
        }
        if (count > 0) {
            int time = request.filter == 3 ? 60 : MCH_Config.RangeFinderSpotTime.prmInt;
            MCH_Multiplay.sendSpotedEntityListToSameTeam(player, time, java.util.Arrays.copyOf(ids, count));
            request.spotted = true;
        }
        return request.targets.isEmpty();
    }

    private static void warmTerrain(Request request, Vec3 target) {
        // Warm the entire missing corridor, never use a cached result in place of live collision.
        if (DhLaserTerrainBridge.isPresent()) DhLaserTerrainBridge.trace(request.world, request.eye, target);
    }

    private static ArrayList<Entity> candidates(EntityPlayerMP player, Request request) {
        ArrayList<Entity> targets = new ArrayList<>();
        // A 1500 m box would probe over 35,000 chunks. Scan resident entities once per click.
        for (Object value : request.world.loadedEntityList) {
            Entity entity = (Entity) value;
            if (!(entity instanceof MCH_EntityAircraft || entity instanceof net.minecraft.entity.EntityLivingBase)) continue;
            if (entity == player || entity.isDead || alignment(request, entity) < CONE) continue;
            if (!(request.filter == 60 && entity instanceof MCH_EntityAircraft)
                    && !MCH_Multiplay.canSpotEntityWithFilter(request.filter, entity)) continue;
            MCH_TargetType type = MCH_Multiplay.rangeFinderType(player, entity);
            if (type != MCH_TargetType.NONE && type != MCH_TargetType.SAME_TEAM_PLAYER) targets.add(entity);
        }
        targets.sort((a, b) -> Double.compare(alignment(request, b), alignment(request, a)));
        if (targets.size() > MAX_TARGETS) targets.subList(MAX_TARGETS, targets.size()).clear();
        return targets;
    }

    private static double targetY(Entity entity) {
        return entity.posY + (entity instanceof MCH_EntityAircraft ? entity.height * 0.5D : entity.getEyeHeight());
    }

    private static double alignment(Request request, Entity entity) {
        return alignment(request.look, entity.posX - request.eye.xCoord, targetY(entity) - request.eye.yCoord,
                entity.posZ - request.eye.zCoord, MCH_Config.RangeFinderSpotDist.prmInt);
    }

    static double alignment(Vec3 look, double x, double y, double z, int configuredRange) {
        double distance = Math.sqrt(x * x + y * y + z * z);
        if (!(distance > 1 && distance <= Math.min(MCH_ItemRangeFinder.LASER_RANGE, configuredRange))) return -1;
        double dot = (x * look.xCoord + y * look.yCoord + z * look.zCoord) / distance;
        return Double.isFinite(dot) ? dot : -1;
    }
}
