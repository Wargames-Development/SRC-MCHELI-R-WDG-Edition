package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.plane.MCP_EntityPlane;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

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
        final boolean latched;

        Mode(String label, boolean paired, boolean latched) {
            this.label = label;
            this.paired = paired;
            this.latched = latched;
        }
    }

    private static final Mode[] MODES = Mode.values();
    private static Mode mode = Mode.SINGLE;
    private static Path preference;
    private static int automatic;

    private MCH_CountermeasureProgram() {}

    public static boolean supports(MCH_EntityAircraft aircraft) {
        return (aircraft instanceof MCP_EntityPlane || aircraft instanceof MCH_EntityHeli)
            && (aircraft.haveFlare() || aircraft.haveChaff());
    }

    static void reset() {
        preference = null;
        mode = Mode.SINGLE;
        automatic = 0;
    }

    static void onMountChange(Path configDir, UUID player) {
        // Only the program follows the pilot. Never resume a latched release on a new mount.
        automatic = 0;
        Path file = configDir.resolve("mcheli/countermeasures").resolve(player + ".txt");
        if (file.equals(preference)) return;
        preference = file;
        mode = Mode.SINGLE;
        if (!Files.isRegularFile(file)) return;
        try {
            String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).trim();
            mode = Mode.valueOf(saved);
        } catch (IllegalArgumentException error) {
            LogManager.getLogger().warn("Invalid countermeasure preference in " + file + ", using Single");
        } catch (IOException error) {
            LogManager.getLogger().warn("Cannot read countermeasure preference from " + file, error);
        }
    }

    private static void savePreference() {
        if (preference == null) return;
        try {
            Files.createDirectories(preference.getParent());
            Files.write(preference, mode.name().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            LogManager.getLogger().warn("Cannot save countermeasure preference to " + preference, error);
        }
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
            savePreference();
        }
        if (!mode.latched) {
            return (mode.paired && held != 0 ? FLARE | CHAFF : held) & stocked;
        }
        automatic &= stocked;
        if (pressed != 0) {
            if (mode.paired) automatic = automatic == 0 ? stocked : 0;
            else automatic ^= pressed & stocked;
        }
        return automatic;
    }
}
