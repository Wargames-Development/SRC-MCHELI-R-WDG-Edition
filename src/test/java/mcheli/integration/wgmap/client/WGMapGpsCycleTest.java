package mcheli.integration.wgmap.client;

import mcheli.integration.wgmap.WGMapGpsTarget;
import org.junit.Test;
import net.minecraft.util.Vec3;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WGMapGpsCycleTest {
    private final UUID first = new UUID(0, 1);
    private final UUID second = new UUID(0, 2);
    private final UUID third = new UUID(0, 3);

    @Test public void firstPressSelectsFirstAndEachPressAdvancesWithWraparound() {
        List<UUID> ids = Arrays.asList(first, second, third);
        assertEquals(0, WGMapGpsClientBridge.nextIndex(ids, null));
        assertEquals(1, WGMapGpsClientBridge.nextIndex(ids, first));
        assertEquals(2, WGMapGpsClientBridge.nextIndex(ids, second));
        assertEquals(0, WGMapGpsClientBridge.nextIndex(ids, third));
    }

    @Test public void wheelCanMoveInBothDirectionsAndWrapMultipleDetents() {
        List<UUID> ids = Arrays.asList(first, second, third);
        assertEquals(2, WGMapGpsClientBridge.nextIndex(ids, null, -1));
        assertEquals(2, WGMapGpsClientBridge.nextIndex(ids, first, -1));
        assertEquals(0, WGMapGpsClientBridge.nextIndex(ids, third, 1));
        assertEquals(1, WGMapGpsClientBridge.nextIndex(ids, first, -2));
        assertEquals(1, WGMapGpsClientBridge.nextIndex(ids, third, 5));
    }

    @Test public void emptySingleAndDeletedSelectionsAreSafe() {
        assertEquals(-1, WGMapGpsClientBridge.nextIndex(Collections.<UUID>emptyList(), first));
        assertEquals(0, WGMapGpsClientBridge.nextIndex(Collections.singletonList(first), first));
        assertEquals(0, WGMapGpsClientBridge.nextIndex(Arrays.asList(first, third), second));
    }

    @Test public void pinnedReleaseRotatesOnlyAfterFiringNextWaypoint() {
        WGMapGpsTarget alpha = new WGMapGpsTarget(1, 2, 3, true, "Alpha");
        WGMapGpsTarget bravo = new WGMapGpsTarget(4, 5, 6, true, "Bravo");
        LinkedHashMap<UUID, WGMapGpsTarget> pins = new LinkedHashMap<>();
        pins.put(first, alpha);
        pins.put(second, bravo);

        WGMapGpsClientBridge.advancePinnedTarget(pins, bravo);
        assertEquals(alpha, pins.values().iterator().next());
        WGMapGpsClientBridge.advancePinnedTarget(pins, alpha);
        assertEquals(bravo, pins.values().iterator().next());
        WGMapGpsClientBridge.advancePinnedTarget(pins, bravo);
        assertEquals(alpha, pins.values().iterator().next());

        pins.remove(first);
        WGMapGpsClientBridge.advancePinnedTarget(pins, alpha);
        assertEquals(Collections.singletonList(second), Arrays.asList(pins.keySet().toArray()));
    }
    @Test public void waypointDeletionUsesAForwardAimToleranceThatNarrowsWithZoom() {
        Vec3 eye = Vec3.createVectorHelper(0, 10, 0);
        Vec3 look = Vec3.createVectorHelper(0, 0, 1);
        assertEquals(0.0D, WGMapGpsClientBridge.waypointAimScore(eye, look, 0, 10, 100, 1), 0.0D);
        assertTrue(Double.isFinite(WGMapGpsClientBridge.waypointAimScore(eye, look, 2, 10, 100, 1)));
        assertTrue(Double.isInfinite(WGMapGpsClientBridge.waypointAimScore(eye, look, 2, 10, 100, 4)));
        assertTrue(Double.isInfinite(WGMapGpsClientBridge.waypointAimScore(eye, look, 0, 10, -100, 1)));
    }
}
