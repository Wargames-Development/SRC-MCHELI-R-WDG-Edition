package mcheli;

/** Consume one press on the original weapon, even if it is held past the reset. */
final class MCH_AirburstHold {
    enum Action { NONE, SET, RESET }
    private Object target;
    private long start;

    Action update(Object weapon, boolean pressed, boolean held, long now) {
        if (pressed) {
            target = weapon;
            start = now;
        }
        if (target != weapon) target = null;
        if (target == null) return Action.NONE;
        boolean reset = now - start >= 1_000_000_000L;
        if (!reset && held) return Action.NONE;
        target = null;
        return reset ? Action.RESET : Action.SET;
    }
}
