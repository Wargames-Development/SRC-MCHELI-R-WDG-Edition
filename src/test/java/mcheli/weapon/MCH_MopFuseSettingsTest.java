package mcheli.weapon;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import mcheli.network.packets.PacketUseWeapon;
import mcheli.plane.MCP_EntityPlane;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import org.junit.Test;

import java.lang.reflect.Field;

import static org.junit.Assert.*;

public class MCH_MopFuseSettingsTest {
    @Test public void programmingUsesExistingPacketLayoutAndRejectsMalformedValues() {
        PacketUseWeapon source = PacketUseWeapon.mopFuseSettings(new MCH_MopFuseSettings(true, 35, 3));
        ByteBuf bytes = Unpooled.buffer();
        source.encodeInto(null, bytes);
        assertEquals(32, bytes.readableBytes());
        PacketUseWeapon decoded = new PacketUseWeapon();
        decoded.decodeInto(null, bytes);
        assertEquals(1, decoded.useWeaponOption1);
        assertEquals(source.useWeaponOption2, decoded.useWeaponOption2);
        assertEquals(35, decoded.useWeaponPosX, 0);
        assertEquals(3, decoded.useWeaponPosY, 0);
        assertTrue(MCH_MopFuseSettings.isValid(0, 1));
        assertTrue(MCH_MopFuseSettings.isValid(199, 200));
        assertFalse(MCH_MopFuseSettings.isValid(-1, 3));
        assertFalse(MCH_MopFuseSettings.isValid(200, 3));
        assertFalse(MCH_MopFuseSettings.isValid(35, 0));
        assertFalse(MCH_MopFuseSettings.isValid(35.5, 3));
        assertFalse(MCH_MopFuseSettings.isValid(Double.NaN, 3));
        assertFalse(MCH_MopFuseSettings.isValid(35, Double.POSITIVE_INFINITY));
    }

    @Test public void settingsAreRestrictedToTheB2MopAndSnapshotStoredValues() throws Exception {
        Plane plane = allocate(Plane.class);
        plane.type = "b2a";
        MCH_WeaponInfo mop = new MCH_WeaponInfo("bgps_b2a_gbu57");
        mop.isBunkerBuster = mop.useConcreteCrackerWarhead = true;
        assertTrue(MCH_MopFuseSettings.isMop(mop, plane));
        plane.type = "b52";
        assertFalse(MCH_MopFuseSettings.isMop(mop, plane));
        plane.type = "b2a";
        MCH_WeaponInfo other = new MCH_WeaponInfo("another_bunker_buster");
        other.isBunkerBuster = other.useConcreteCrackerWarhead = true;
        assertFalse(MCH_MopFuseSettings.isMop(other, plane));
        mop.useConcreteCrackerWarhead = false;
        assertFalse(MCH_MopFuseSettings.isMop(mop, plane));
        EntityPlayerMP player = allocate(EntityPlayerMP.class);
        assertFalse(MCH_MopFuseSettings.canConfigure(player));
        assertFalse(MCH_MopFuseSettings.get(player).enabled);
        new MCH_MopFuseSettings(true, 35, 3).store(player);
        MCH_MopFuseSettings shot = MCH_MopFuseSettings.get(player);
        new MCH_MopFuseSettings(false, 80, 5).store(player);
        assertTrue(shot.enabled);
        assertEquals(35, shot.depth);
        assertEquals(3, shot.height);
        assertEquals(80, MCH_MopFuseSettings.get(player).depth);
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe)field.get(null)).allocateInstance(type));
    }

    private static class Plane extends MCP_EntityPlane {
        String type;
        Plane() { super((World)null); }
        @Override public String getTypeName() { return type; }
    }
}
