package mcheli.aircraft;

import com.google.common.io.ByteArrayDataInput;
import mcheli.MCH_Packet;

import java.io.DataOutputStream;
import java.io.IOException;

public class MCH_PacketSeatPlayerControl extends MCH_Packet {

    public boolean isUnmount = false;
    public byte switchSeat = 0;
    public boolean parachuting;
    public int requestedSeat = -1;
    public static final int NUMBERED_SEATS = 10;


    public int getMessageID() {
        return 536875040;
    }

    public void readData(ByteArrayDataInput data) {
        try {
            int e = data.readUnsignedByte();
            int numberedSeat = e >>> 4;
            if (numberedSeat != 0) {
                // Older readers ignore the upper nibble. Leave the legacy flags clear.
                if (numberedSeat <= NUMBERED_SEATS && (e & 15) == 0) {
                    this.requestedSeat = numberedSeat - 1;
                }
                return;
            }
            this.isUnmount = (e >> 3 & 1) != 0;
            this.switchSeat = (byte) (e >> 1 & 3);
            this.parachuting = (e >> 0 & 1) != 0;
        } catch (Exception var3) {
            var3.printStackTrace();
        }

    }

    public void writeData(DataOutputStream dos) {
        try {
            int e = this.requestedSeat >= 0 && this.requestedSeat < NUMBERED_SEATS
                ? (this.requestedSeat + 1) << 4
                : (this.isUnmount ? 8 : 0) | (this.switchSeat & 3) << 1 | (this.parachuting ? 1 : 0);
            dos.writeByte(e);
        } catch (IOException var3) {
            var3.printStackTrace();
        }

    }
}
