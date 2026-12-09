package mcheli;

import org.junit.Test;

import static mcheli.MCH_CountermeasureProgram.CHAFF;
import static mcheli.MCH_CountermeasureProgram.FLARE;
import static org.junit.Assert.assertEquals;

public class MCH_CountermeasureProgramTest {
    @Test
    public void singleRequestsOnlyTheHeldChannels() {
        MCH_CountermeasureProgram.reset();
        assertEquals(FLARE, MCH_CountermeasureProgram.poll(false, FLARE, FLARE, FLARE | CHAFF));
        assertEquals(FLARE, MCH_CountermeasureProgram.poll(false, 0, FLARE, FLARE | CHAFF));
        assertEquals(CHAFF, MCH_CountermeasureProgram.poll(false, 0, CHAFF, FLARE | CHAFF));
        assertEquals(0, MCH_CountermeasureProgram.poll(false, 0, 0, FLARE | CHAFF));
    }

    @Test
    public void bothKeepsRequestingEveryStockedChannelWhileEitherKeyIsHeld() {
        MCH_CountermeasureProgram.reset();
        MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, CHAFF, CHAFF, FLARE | CHAFF));
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, 0, CHAFF, FLARE | CHAFF));
        assertEquals(FLARE, MCH_CountermeasureProgram.poll(false, 0, CHAFF, FLARE));
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, 0, FLARE, FLARE | CHAFF));
        assertEquals(0, MCH_CountermeasureProgram.poll(false, 0, 0, FLARE | CHAFF));
    }

    @Test
    public void autoChannelsToggleIndependentlyAndStopWhenEmpty() {
        MCH_CountermeasureProgram.reset();
        MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        assertEquals(FLARE, MCH_CountermeasureProgram.poll(false, FLARE, FLARE, FLARE | CHAFF));
        assertEquals(FLARE, MCH_CountermeasureProgram.poll(false, 0, FLARE, FLARE | CHAFF));
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, CHAFF, CHAFF, FLARE | CHAFF));
        assertEquals(CHAFF, MCH_CountermeasureProgram.poll(false, 0, 0, CHAFF));
        assertEquals(0, MCH_CountermeasureProgram.poll(false, CHAFF, CHAFF, CHAFF));
    }

    @Test
    public void eitherButtonCanStopAutoBothAndChangingProgramClearsIt() {
        MCH_CountermeasureProgram.reset();
        for (int i = 0; i < 3; i++) MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, FLARE, FLARE, FLARE | CHAFF));
        assertEquals(0, MCH_CountermeasureProgram.poll(false, CHAFF, CHAFF, FLARE | CHAFF));
        assertEquals(CHAFF, MCH_CountermeasureProgram.poll(false, FLARE, FLARE, CHAFF));
        assertEquals(0, MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF));
        assertEquals("Single", MCH_CountermeasureProgram.label());
    }
}
