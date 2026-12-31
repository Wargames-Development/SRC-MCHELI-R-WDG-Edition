package mcheli;

import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.weapon.MCH_WeaponASMissile;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.junit.Test;
import static mcheli.MCH_GpsHold.Action.*;
import static org.junit.Assert.*;

public class MCH_GpsHoldTest {
    private final MCH_GpsHold hold = new MCH_GpsHold();
    private static final int MIDDLE = -98;

    private static class Jet extends MCP_EntityPlane {
        MCP_PlaneInfo info;
        Jet(World world) { super(world); }
        @Override public MCP_PlaneInfo getAcInfo() { return info; }
        void gunner(boolean enabled) { isGunnerMode = enabled; }
        void select(MCH_WeaponSet weapon) {
            weapons = new MCH_WeaponSet[]{weapon};
            currentWeaponID = new int[]{0};
        }
    }

    @Test public void jetFreelookPressCannotBecomeGpsWhenEnteringGunnerMode() throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        sun.misc.Unsafe allocator = (sun.misc.Unsafe) field.get(null);
        Jet jet = (Jet) allocator.allocateInstance(Jet.class);
        jet.worldObj = (WorldServer) allocator.allocateInstance(WorldServer.class);
        EntityPlayerMP pilot = (EntityPlayerMP) allocator.allocateInstance(EntityPlayerMP.class);
        jet.riddenByEntity = pilot;
        jet.info = new MCP_PlaneInfo("test_jet");
        jet.info.isEnableGunnerMode = true;
        MCH_WeaponInfo gps = new MCH_WeaponInfo("test_gps");
        gps.isGPSMissile = true;
        jet.select(new MCH_WeaponSet(new MCH_WeaponASMissile(jet.worldObj, Vec3.createVectorHelper(0, 0, 0),
            0, 0, gps.name, gps)));

        assertFalse(jet.canCreateGpsWaypoint(pilot));
        int reserved = MCH_ClientCommonTickHandler.cockpitFreelookKey(jet, pilot, MIDDLE);
        assertEquals(MIDDLE, reserved);
        poll(MIDDLE, 0, 0, false, 0);
        jet.gunner(true);
        assertTrue(jet.canCreateGpsWaypoint(pilot));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, reserved != MIDDLE, 50));
        assertEquals(0, MCH_ClientCommonTickHandler.cockpitFreelookKey(jet, pilot, MIDDLE));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 3200));
        assertEquals(NONE, poll(MIDDLE, 0, 0, true, 3250));
        assertEquals(START, poll(MIDDLE, 0, MIDDLE, true, 3300));
        assertEquals(TAP, poll(MIDDLE, 0, 0, true, 3400));
        jet.gunner(false);
        assertFalse(jet.canCreateGpsWaypoint(pilot));
        assertEquals(47, MCH_ClientCommonTickHandler.cockpitFreelookKey(jet, pilot, 47));
    }

    private MCH_GpsHold.Action poll(int clear, int single, int pressed, boolean valid, long ms) {
        return hold.update(clear, single, clear != 0 && clear == pressed, single != 0 && single == pressed,
            valid, ms * 1_000_000L);
    }

    @Test public void clearFiresOnceAtThreeSecondsAndDoesNotTapOnRelease() {
        poll(MIDDLE, 0, 0, true, 0);
        assertEquals(START, poll(MIDDLE, 0, MIDDLE, true, 100));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 3099));
        assertEquals("Clear all GPS in 1s", hold.countdown(3_099_000_000L));
        assertEquals(CLEAR_ALL, poll(MIDDLE, 0, MIDDLE, true, 3100));
        assertNull(hold.countdown(3_100_000_000L));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 12000));
        assertEquals(NONE, poll(MIDDLE, 0, 0, true, 12100));
    }

    @Test public void tapAndInterruptedCountdownAreDistinct() {
        poll(MIDDLE, 0, 0, true, 0);
        poll(MIDDLE, 0, MIDDLE, true, 50);
        assertEquals(TAP, poll(MIDDLE, 0, 0, true, 200));
        poll(MIDDLE, 0, MIDDLE, true, 300);
        assertEquals(NONE, poll(MIDDLE, 0, 0, true, 3200));
    }

    @Test public void aimWinsSharedBindingAndAlsoWorksAlone() {
        for (int clear : new int[] {MIDDLE, 0, 42}) {
            poll(clear, MIDDLE, 0, true, 0);
            assertEquals(START, poll(clear, MIDDLE, MIDDLE, true, 50));
            assertEquals(DELETE_AIMED, poll(clear, MIDDLE, MIDDLE, true, 3050));
        }
    }

    @Test public void contextChangeAndRebindingRequireFreshPress() {
        poll(MIDDLE, 0, 0, true, 0);
        poll(MIDDLE, 0, MIDDLE, true, 50);
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, false, 5000));
        assertEquals(NONE, poll(MIDDLE, 0, MIDDLE, true, 11000));
        poll(MIDDLE, 0, 0, true, 12000);
        poll(MIDDLE, 0, MIDDLE, true, 13000);
        assertEquals(NONE, poll(0, MIDDLE, MIDDLE, true, 18000));
        assertEquals(NONE, poll(0, MIDDLE, MIDDLE, true, 24000));
    }
}
