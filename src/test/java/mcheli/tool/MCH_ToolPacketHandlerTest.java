package mcheli.tool;

import mcheli.MCH_Math;
import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MCH_ToolPacketHandlerTest {
    @Test public void spottingUsesActualAimAndRespectsServerAndLaserLimits() {
        Vec3 forward = MCH_Math.aimDirection(0, 0);
        for (int range : new int[]{181, 401, 750, 1499, 1500}) {
            assertEquals(1, MCH_ToolPacketHandler.alignment(forward, 0, 0, range, 1500), 0);
        }
        assertEquals(-1, MCH_ToolPacketHandler.alignment(forward, 0, 0, 1501, 5000), 0);
        assertEquals(-1, MCH_ToolPacketHandler.alignment(forward, 0, 0, 501, 500), 0);
        assertEquals(-1, MCH_ToolPacketHandler.alignment(forward, 0, 0, -500, 1500), 0);
        assertEquals(-1, MCH_ToolPacketHandler.alignment(forward, 0, 0, Double.NaN, 1500), 0);
        assertEquals(1, MCH_ToolPacketHandler.alignment(MCH_Math.aimDirection(0, -90), 0, 900, 0, 1500), 1E-6);
        assertTrue(MCH_ToolPacketHandler.alignment(forward, 1, 0, 500, 1500)
                > MCH_ToolPacketHandler.alignment(forward, 5, 0, 500, 1500));
    }
}
