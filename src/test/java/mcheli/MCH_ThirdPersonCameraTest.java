package mcheli;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MCH_ThirdPersonCameraTest {
    @Test
    public void planePullbackStartsInTheCockpitAndEasesIntoChaseView() {
        assertEquals(0.0F, MCH_3rdCamera.cockpitExitBlend(0L), 0.0F);
        assertEquals(0.5F, MCH_3rdCamera.cockpitExitBlend(190_000_000L), 0.00001F);
        assertEquals(1.0F, MCH_3rdCamera.cockpitExitBlend(380_000_000L), 0.0F);
        assertEquals(1.0F, MCH_3rdCamera.cockpitExitBlend(500_000_000L), 0.0F);

        float firstFrame = MCH_3rdCamera.cockpitExitBlend(16_000_000L);
        assertTrue(firstFrame > 0.0F && firstFrame < 0.01F);
    }
}
