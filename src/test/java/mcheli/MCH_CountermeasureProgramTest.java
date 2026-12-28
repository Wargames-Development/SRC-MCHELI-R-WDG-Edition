package mcheli;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static mcheli.MCH_CountermeasureProgram.CHAFF;
import static mcheli.MCH_CountermeasureProgram.FLARE;
import static org.junit.Assert.assertEquals;

public class MCH_CountermeasureProgramTest {
    @Rule public TemporaryFolder config = new TemporaryFolder();

    @After public void clearProgram() {
        MCH_CountermeasureProgram.reset();
    }

    @Test
    public void keepsEachPilotsProgramWithoutResumingAutomaticRelease() throws Exception {
        Path dir = config.getRoot().toPath();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        MCH_CountermeasureProgram.onMountChange(dir, first);
        assertEquals("Single", MCH_CountermeasureProgram.label());
        for (int i = 0; i < 3; i++) MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        assertEquals(FLARE | CHAFF, MCH_CountermeasureProgram.poll(false, FLARE, FLARE, FLARE | CHAFF));
        MCH_CountermeasureProgram.onMountChange(dir, first);
        assertEquals("Auto Both", MCH_CountermeasureProgram.label());
        assertEquals(0, MCH_CountermeasureProgram.poll(false, 0, 0, FLARE | CHAFF));
        MCH_CountermeasureProgram.onMountChange(dir, second);
        assertEquals("Single", MCH_CountermeasureProgram.label());
        MCH_CountermeasureProgram.poll(true, 0, 0, FLARE | CHAFF);
        MCH_CountermeasureProgram.reset();
        MCH_CountermeasureProgram.onMountChange(dir, first);
        assertEquals("Auto Both", MCH_CountermeasureProgram.label());
        MCH_CountermeasureProgram.onMountChange(dir, second);
        assertEquals("Both", MCH_CountermeasureProgram.label());
        Files.write(dir.resolve("mcheli/countermeasures/" + first + ".txt"), new byte[0]);
        MCH_CountermeasureProgram.onMountChange(dir, first);
        assertEquals("Single", MCH_CountermeasureProgram.label());
    }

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
