package mcheli;

import mcheli.network.packets.PacketEntityInfoSync;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.*;

public class MCH_ContactIndexTest {
    private static MCH_EntityInfo contact(int id, double x, double z) {
        return new MCH_EntityInfo(id, "world", "aircraft " + id, "type", x, 80, z, x - 1, 80, z);
    }

    @Test public void spatialFilterMatchesOrderedBruteForceIncludingBoundaries() {
        List<MCH_EntityInfo> all = new ArrayList<>();
        Random rng = new Random(44100);
        for (int i = 0; i < 1000; i++) {
            all.add(contact(i, rng.nextInt(60000) - 30000, rng.nextInt(60000) - 30000));
        }
        for (double x : new double[] {-8193, -4097, -4096, -1e-14, 0, 4096, 4097, 8193}) {
            all.add(contact(all.size(), x, 0));
        }
        MCH_ContactIndex grid = new MCH_ContactIndex(all);
        for (int i = 0; i < all.size(); i++) {
            MCH_EntityInfo viewer = all.get(i);
            BitSet subset = grid.candidates(viewer.posX, viewer.posZ);
            BitSet expected = new BitSet();
            for (int j = 0; j < all.size(); j++) {
                double dx = viewer.posX - all.get(j).posX, dz = viewer.posZ - all.get(j).posZ;
                if (dx * dx + dz * dz <= 4096.0 * 4096.0) expected.set(j);
            }
            BitSet actual = (BitSet)subset.clone();
            actual.and(expected);
            assertEquals(expected, actual);
        }
        assertTrue(grid.candidates(1000000, 1000000).isEmpty());
    }

    @Test public void sharingKeepsPerViewerBytesAndTrailerIndices() {
        MCH_EntityInfo a = contact(3, 5, 7), b = contact(4, 7, 9), c = contact(5, 9, 10);
        a.teamName = "blue-\u03b1";
        a.aircraftUuid = new UUID(43L, 26L);
        a.countermeasureFlags = 4;
        a.wingRotation = 36;
        a.planeThrottle = 0.6F;
        b.teamName = null;
        b.tankWeaponAim = new MCH_EntityInfo.WeaponAim[] {new MCH_EntityInfo.WeaponAim(1, 2, 3, 4)};
        b.destroyed = true;
        b.cargoCanopyOffset = 1.5F;
        c.armEmitter = true;
        c.entityName = String.join("", Collections.nCopies(300, "z"));
        PacketEntityInfoSync.SharedRecords cache = new PacketEntityInfoSync.SharedRecords();
        compare(cache, Arrays.asList(a, b), 41, 3, Collections.singletonList(4));
        compare(cache, Arrays.asList(c, b), 41, 0, Collections.emptyList());
        compare(cache, Arrays.asList(b, a, c), 41, 5, Arrays.asList(3, 4));
        compare(cache, Collections.singletonList(a), 41, 0, Collections.emptyList());
        compare(cache, Collections.emptyList(), 41, 0, Collections.emptyList());
        a.posY = 91;
        a.teamName = "red";
        compare(new PacketEntityInfoSync.SharedRecords(), Arrays.asList(a, b), 42, 0, Collections.emptyList());
    }

    private static void compare(PacketEntityInfoSync.SharedRecords cache, List<MCH_EntityInfo> visible,
                                long seq, int radar, List<Integer> blocked) {
        ByteBuf expected = Unpooled.buffer(), actual = Unpooled.buffer();
        try {
            new PacketEntityInfoSync(visible, seq, radar, blocked).encodeInto(null, expected);
            PacketEntityInfoSync packet = new PacketEntityInfoSync(visible, seq, radar, blocked);
            cache.prepare(packet);
            packet.encodeInto(null, actual);
            assertEquals(expected, actual);
        } finally {
            expected.release();
            actual.release();
        }
    }
}
