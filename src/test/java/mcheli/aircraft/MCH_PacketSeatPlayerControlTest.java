package mcheli.aircraft;

import com.google.common.io.ByteStreams;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class MCH_PacketSeatPlayerControlTest {
    @Test
    public void numberedSeatsUseOnlyPreviouslyUnusedBits() {
        for (int seat = 0; seat < 10; seat++) {
            MCH_PacketSeatPlayerControl sent = new MCH_PacketSeatPlayerControl();
            sent.requestedSeat = seat;
            byte[] wire = encode(sent);
            assertArrayEquals(new byte[]{(byte) ((seat + 1) << 4)}, wire);
            MCH_PacketSeatPlayerControl received = decode(wire);
            assertEquals(seat, received.requestedSeat);
            assertEquals(0, received.switchSeat);
            assertFalse(received.isUnmount);
            assertFalse(received.parachuting);
        }
    }

    @Test
    public void legacyCommandsKeepTheirByteEncoding() {
        for (int command = 0; command <= 15; command++) {
            byte[] wire = {(byte) command};
            MCH_PacketSeatPlayerControl packet = decode(wire);
            assertEquals(-1, packet.requestedSeat);
            assertArrayEquals(wire, encode(packet));
        }
    }

    @Test
    public void rejectsOutOfRangeAndMixedCommands() {
        for (int command : new int[]{0xb0, 0xf0, 0xa1, 0x18, 0x21, 0x34}) {
            MCH_PacketSeatPlayerControl packet = decode(new byte[]{(byte) command});
            assertEquals(-1, packet.requestedSeat);
            assertArrayEquals(new byte[]{0}, encode(packet));
        }
    }

    private static MCH_PacketSeatPlayerControl decode(byte[] wire) {
        MCH_PacketSeatPlayerControl packet = new MCH_PacketSeatPlayerControl();
        packet.readData(ByteStreams.newDataInput(wire));
        return packet;
    }

    private static byte[] encode(MCH_PacketSeatPlayerControl packet) {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        packet.writeData(new DataOutputStream(wire));
        return wire.toByteArray();
    }
}
