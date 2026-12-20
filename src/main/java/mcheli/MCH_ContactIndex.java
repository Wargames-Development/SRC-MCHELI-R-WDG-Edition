package mcheli;

import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One world's contact snapshot. Only the exact distance and team checks authorize delivery. */
final class MCH_ContactIndex {
    private static final double RANGE = MCH_EntityInfoManager.ENTITY_INFO_SYNC_RANGE;
    private final Map<Long, Cell> cells = new HashMap<>();
    private final int[] next;
    private final BitSet matches;

    MCH_ContactIndex(List<MCH_EntityInfo> contacts) {
        next = new int[contacts.size()];
        matches = new BitSet(contacts.size());
        for (int i = 0; i < contacts.size(); i++) {
            MCH_EntityInfo info = contacts.get(i);
            long key = key(cell(info.posX), cell(info.posZ));
            Cell bucket = cells.get(key);
            if (bucket == null) {
                bucket = new Cell();
                cells.put(key, bucket);
            }
            next[i] = bucket.head;
            bucket.head = i;
        }
    }

    // Reused on the server thread. Iterating set bits preserves the original packet order.
    BitSet candidates(double x, double z) {
        matches.clear();
        int cx = cell(x), cz = cell(z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Cell bucket = cells.get(key(cx + dx, cz + dz));
                if (bucket == null) continue;
                for (int i = bucket.head; i >= 0; i = next[i]) matches.set(i);
            }
        }
        return matches;
    }

    private static int cell(double coordinate) {
        // A small margin keeps an exactly-in-range pair on opposite sides of zero in adjacent cells.
        return (int)Math.floor(coordinate / (RANGE + 1.0D));
    }

    private static long key(int x, int z) {
        return ((long)x << 32) | (z & 0xffffffffL);
    }

    private static final class Cell {
        int head = -1;
    }
}
