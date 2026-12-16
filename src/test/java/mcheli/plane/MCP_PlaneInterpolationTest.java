package mcheli.plane;

import org.junit.Test;
import static org.junit.Assert.*;

public class MCP_PlaneInterpolationTest {
    @Test public void runwayCanBeAtAnyAltitudeButStepsBreakTheRoll() {
        assertTrue(MCP_EntityPlane.isLevelRunway(128.5, 128.5));
        assertTrue(MCP_EntityPlane.isLevelRunway(64.01, 64));
        assertFalse(MCP_EntityPlane.isLevelRunway(64.5, 64));
        assertFalse(MCP_EntityPlane.isLevelRunway(63.5, 64));
    }

    @Test public void deckExitRequiresForwardSpeedAndCompletedRoll() {
        double yaw = Math.toRadians(90);
        double forward = MCP_EntityPlane.forwardComponent(-0.25, 0, yaw);
        double sideways = MCP_EntityPlane.forwardComponent(0, 1, yaw);
        assertFalse(MCP_EntityPlane.readyForTakeoff(7.99, forward, 0, false));
        assertFalse(MCP_EntityPlane.readyForTakeoff(8, sideways, 0, false));
        assertFalse(MCP_EntityPlane.readyForTakeoff(8, -forward, 0, false));
        assertTrue(MCP_EntityPlane.readyForTakeoff(8, forward, 0, false));
    }

    @Test public void takeoffNeedsClearForwardRollAndAllowsHeadingWrap() {
        assertFalse(MCP_EntityPlane.readyForTakeoff(0, 1, 0, false));
        assertFalse(MCP_EntityPlane.readyForTakeoff(8, 0, 0, false));
        assertFalse(MCP_EntityPlane.readyForTakeoff(8, 1, 25, false));
        assertFalse(MCP_EntityPlane.readyForTakeoff(8, 1, 0, true));
        assertTrue(MCP_EntityPlane.readyForTakeoff(8, 0.2, 358, false));
    }

    @Test public void irregularUpdatesReduceSpeedChangesAndRecoverSteadyFlight() {
        MCP_PlaneInterpolation flight = new MCP_PlaneInterpolation();
        double x = 0, target = 10, largestChange = 0;
        int remaining = 0;
        for (int tick = 0; tick < 30; ++tick) {
            int packets = tick == 2 ? 0 : tick == 4 ? 2 : 1;
            if (packets > 0) {
                target += 5 * packets;
                remaining = 3;
            }
            assertTrue(flight.step(target - x, 0, 0, remaining--, 6));
            largestChange = Math.max(largestChange, Math.abs(flight.x - 5));
            x += flight.x;
        }
        // Plain interpolation drops from 5 to 3.33 blocks/tick on the late packet.
        assertTrue(largestChange < 0.8D);
        assertEquals(target - 10, x, 0.01D);
    }

    @Test public void packetGapsAreBoundedAndCorrectionsRemainAuthoritative() {
        MCP_PlaneInterpolation flight = new MCP_PlaneInterpolation();
        for (int left = 3; left >= 0; --left) {
            assertTrue(flight.step(0, 0, 5 * left, left, 6));
            assertEquals(5, flight.z, 0);
        }
        assertTrue(flight.step(0, 0, -5, 0, 6));
        assertEquals(5, flight.z, 0);
        assertTrue(flight.step(0, 0, -10, 0, 6));
        assertEquals(0, flight.z, 0);
        assertTrue(flight.step(0, 0, -15, 3, 6));
        assertEquals(-5, flight.z, 0);
        assertFalse(flight.step(800, 0, 0, 3, 6));
        assertFalse(flight.step(0.1, 0, 0, 3, 6));
    }
}
