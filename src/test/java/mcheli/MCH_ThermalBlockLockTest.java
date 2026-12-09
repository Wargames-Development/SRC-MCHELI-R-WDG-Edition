package mcheli;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MCH_ThermalBlockLockTest {
    @Test
    public void aimingTracksTheSamePointFromEitherSide() {
        assertEquals(-45.0F, MCH_ThermalBlockLock.yawTo(10, 10, 0), 0.001F);
        assertEquals(45.0F, MCH_ThermalBlockLock.yawTo(-10, 10, 0), 0.001F);
        assertEquals(45.0F, MCH_ThermalBlockLock.pitchTo(0, -10, 10), 0.001F);
        assertEquals(90.0F, MCH_ThermalBlockLock.pitchTo(0, -10, 0), 0.001F);
    }

    @Test
    public void yawUsesTheNearestAngleAndPreservesHeadingDirectlyOverhead() {
        assertEquals(181.0F, MCH_ThermalBlockLock.yawTo(0.0174524, -0.9998477, 179), 0.001F);
        assertEquals(61.0F, MCH_ThermalBlockLock.yawTo(0, 0, 61), 0.001F);
    }
}
