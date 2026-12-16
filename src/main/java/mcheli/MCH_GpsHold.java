package mcheli;

/** A shared binding must produce either a tap or one hold action, never both. */
final class MCH_GpsHold {
    enum Action { NONE, START, TAP, CLEAR_ALL, DELETE_AIMED }

    private static final long SECOND = 1_000_000_000L;
    private static final int HOLD_SECONDS = 3;
    private int clearBinding, aimedBinding;
    private boolean latched;
    private long start;
    private int activeKey;
    private boolean aimed;

    Action update(int clear, int single, boolean clearDown, boolean singleDown, boolean valid, long now) {
        if (clear != clearBinding || single != aimedBinding) {
            clearBinding = clear;
            aimedBinding = single;
            valid = false;
        }
        if (!valid || (clear != single && clearDown && singleDown)) {
            activeKey = 0;
            latched = clearDown || singleDown;
            return Action.NONE;
        }
        if (!clearDown && !singleDown) {
            latched = false;
            // Releasing during the countdown cancels without placing another marker.
            boolean tap = activeKey != 0 && now - start < SECOND / 2;
            activeKey = 0;
            return tap ? Action.TAP : Action.NONE;
        }
        if (!latched) {
            latched = true;
            aimed = singleDown;
            activeKey = aimed ? single : clear;
            start = now;
            return Action.START;
        }
        if (activeKey == 0) return Action.NONE;
        if (aimed ? !singleDown : !clearDown) {
            activeKey = 0;
            return Action.NONE;
        }
        if (now - start < HOLD_SECONDS * SECOND) return Action.NONE;
        activeKey = 0;
        return aimed ? Action.DELETE_AIMED : Action.CLEAR_ALL;
    }

    int activeKey() { return activeKey; }

    String countdown(long now) {
        long elapsed = now - start;
        if (activeKey == 0 || elapsed < SECOND / 2) return null;
        return (aimed ? "Delete aimed GPS" : "Clear all GPS") + " in " + Math.max(1, HOLD_SECONDS - elapsed / SECOND) + "s";
    }
}
