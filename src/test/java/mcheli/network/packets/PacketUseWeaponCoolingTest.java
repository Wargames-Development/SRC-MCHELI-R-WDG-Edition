package mcheli.network.packets;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PacketUseWeaponCoolingTest {
    @Test public void coolingKeepsIntegerReloadTicksIntact() {
        for (int reload : new int[]{0, 30, 100000}) {
            assertEquals(1, PacketUseWeapon.unpackCoolingSpeed(reload));
            for (int speed : new int[]{1, 19, 20, 201, 2048}) {
                double packed = PacketUseWeapon.packReloadState(reload, speed);
                assertEquals(reload, (int)packed);
                assertEquals(speed, PacketUseWeapon.unpackCoolingSpeed(packed));
            }
        }
    }
}