package mcheli.aircraft;

import com.google.common.io.ByteStreams;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

public class MCH_AircraftServerSafetyTest {
    @Test
    public void aircraftDoesNotLinkDispenserPlayerForHitFeedback() throws Exception {
        try (InputStream aircraft = getClass().getResourceAsStream("MCH_EntityAircraft.class")) {
            assertNotNull(aircraft);
            // Even instanceof can trigger class resolution when an ordinary bullet hits.
            String bytecode = new String(ByteStreams.toByteArray(aircraft), StandardCharsets.ISO_8859_1);
            assertFalse(bytecode.contains("mcheli/weapon/MCH_DummyEntityPlayer"));
        }
    }
}
