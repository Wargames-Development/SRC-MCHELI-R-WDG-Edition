package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.plane.MCP_EntityPlane;

/** Local pilot input state. Deployments still go through the existing vehicle control packet. */
public final class MCH_CountermeasureProgram {
    public static final int FLARE = 1;
    public static final int CHAFF = 2;

    private enum Mode {
        SINGLE("Single", false, false),
        BOTH("Both", true, false),
        AUTO("Auto", false, true),
        AUTO_BOTH("Auto Both", true, true);

        final String label;
        final boolean paired;
        final boolean repeating;

        Mode(String label, boolean paired, boolean repeating) {
            this.label = label;
            this.paired = paired;
            this.repeating = repeating;
        }
    }

    private static final Mode[] MODES = Mode.values();
    private static Mode mode = Mode.SINGLE;
    private static int automatic;

    private MCH_CountermeasureProgram() {}

    public static boolean supports(MCH_EntityAircraft aircraft) {
        return (aircraft instanceof MCP_EntityPlane || aircraft instanceof MCH_EntityHeli)
            && (aircraft.haveFlare() || aircraft.haveChaff());
    }

    static void reset() {
        mode = Mode.SINGLE;
        automatic = 0;
    }

    public static String label() {
        return mode.label;
    }

    public static boolean isAutomatic(int channel) {
        return (automatic & channel) != 0;
    }

    public static int poll(MCH_EntityAircraft aircraft, boolean cycle, MCH_Key flare, MCH_Key chaff) {
        int stocked = (aircraft.haveFlare() && aircraft.getRemainingFlarePairs() > 0 ? FLARE : 0)
            | (aircraft.haveChaff() && aircraft.getRemainingChaffPairs() > 0 ? CHAFF : 0);
        int pressed = (flare.isKeyDown() ? FLARE : 0) | (chaff.isKeyDown() ? CHAFF : 0);
        int held = (flare.isKeyPress() ? FLARE : 0) | (chaff.isKeyPress() ? CHAFF : 0);
        return poll(cycle, pressed, held, stocked);
    }

    static int poll(boolean cycle, int pressed, int held, int stocked) {
        if (cycle) {
            mode = MODES[(mode.ordinal() + 1) % MODES.length];
            automatic = 0;
        }
        if (mode == Mode.SINGLE) return held & stocked;
        automatic &= stocked;
        int requested = pressed != 0 && mode.paired ? FLARE | CHAFF : pressed;
        if (!mode.repeating) return requested & stocked;
        if (requested != 0) {
            if (mode.paired) automatic = automatic == 0 ? stocked : 0;
            else automatic ^= requested & stocked;
        }
        return automatic;
    }
}
