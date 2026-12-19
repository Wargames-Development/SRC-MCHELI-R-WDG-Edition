package mcheli.tool;

import com.google.common.io.ByteArrayDataInput;
import mcheli.MCH_Config;
import mcheli.multiplay.MCH_Multiplay;
import mcheli.multiplay.MCH_PacketIndSpotEntity;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.weapon.MCH_LaserTargeting;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

public class MCH_ToolPacketHandler {
    private static final Map<EntityPlayerMP, Integer> pending = new LinkedHashMap<>();
    private static final Map<EntityPlayerMP, Integer> lastUse = new WeakHashMap<>();

    public static void onPacket_IndSpotEntity(EntityPlayer player, ByteArrayDataInput data) {
        if (!(player instanceof EntityPlayerMP)) return;
        MCH_PacketIndSpotEntity pc = new MCH_PacketIndSpotEntity();
        pc.readData(data);
        if (pc.targetFilter != 0 && pc.targetFilter != 3 && pc.targetFilter != 60) return;
        synchronized (pending) {
            if (pending.size() < 128) pending.put((EntityPlayerMP) player, pc.targetFilter);
        }
    }

    // Live blocks and the distant terrain cache must be queried on the server tick.
    public static void drainRangeFinderRequests() {
        for (int i = 0; i < 16; i++) {
            EntityPlayerMP player;
            int filter;
            synchronized (pending) {
                if (pending.isEmpty()) return;
                player = pending.keySet().iterator().next();
                filter = pending.remove(player);
            }
            if (!player.isEntityAlive() || !player.isUsingItem() || !MCH_ItemRangeFinder.canUse(player)
                    || !player.worldObj.playerEntities.contains(player)) continue;
            Integer last = lastUse.get(player);
            if (last != null && player.ticksExisted - last < MCH_ItemRangeFinder.USE_COOLDOWN) continue;
            lastUse.put(player, player.ticksExisted);
            boolean success = useRangeFinder(player, filter);
            W_WorldFunc.MOD_playSoundAtEntity(player, success ? "pi" : "ng", 1.0F, 1.0F);
        }
    }

    private static boolean useRangeFinder(EntityPlayerMP player, int filter) {
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        if (filter == 0) {
            Vec3 end = MCH_ItemRangeFinder.laserEnd(eye, player.rotationYaw, player.rotationPitch);
            Vec3 hit = MCH_LaserTargeting.traceServer(player.worldObj, eye, end, true);
            if (hit == null || hit == end) {
                MCH_Multiplay.sendMarkPointToSameTeam(player, 0, 1000, 0);
                return false;
            }
            // Step just inside the hit face before flooring to the marked block.
            Vec3 inside = hit.addVector((end.xCoord - eye.xCoord) * 1.0E-8D,
                    (end.yCoord - eye.yCoord) * 1.0E-8D, (end.zCoord - eye.zCoord) * 1.0E-8D);
            MCH_Multiplay.sendMarkPointToSameTeam(player, MathHelper.floor_double(inside.xCoord),
                    MathHelper.floor_double(inside.yCoord) + 2, MathHelper.floor_double(inside.zCoord));
            return true;
        }
        ItemStack stack = player.getHeldItem();
        if (stack.getItemDamage() >= stack.getMaxDamage()) return false;
        if (MCH_Config.RangeFinderConsume.prmBool) stack.damageItem(1, player);
        int time = filter == 3 ? 60 : MCH_Config.RangeFinderSpotTime.prmInt;
        return MCH_Multiplay.spotEntity(player, null, eye.xCoord, eye.yCoord, eye.zCoord,
                filter, MCH_Config.RangeFinderSpotDist.prmInt, time, 20.0F);
    }
}
