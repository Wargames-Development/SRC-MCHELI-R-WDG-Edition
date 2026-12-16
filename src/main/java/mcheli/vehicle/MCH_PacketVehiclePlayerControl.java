package mcheli.vehicle;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;
import mcheli.aircraft.MCH_PacketPlayerControlBase;

import java.io.DataOutputStream;
import java.io.IOException;

public class MCH_PacketVehiclePlayerControl extends MCH_PacketPlayerControlBase {

    public byte switchFold = -1;
    public int unhitchChainId = -1;
    public boolean valid;


    public int getMessageID() {
        return 537002000;
    }

    public void readData(ByteArrayDataInput data) {
        valid = false;
        try {
            // The base reader catches short reads, so check the entire payload first.
            byte[] payload = new byte[11];
            data.readFully(payload);
            ByteArrayDataInput input = ByteStreams.newDataInput(payload);
            super.readData(input);
            switchFold = input.readByte();
            unhitchChainId = input.readInt();
            valid = true;
        } catch (IllegalStateException truncated) {
            valid = false;
        }

    }

    public void writeData(DataOutputStream dos) {
        super.writeData(dos);

        try {
            dos.writeByte(this.switchFold);
            dos.writeInt(this.unhitchChainId);
        } catch (IOException var3) {
            var3.printStackTrace();
        }

    }
}
