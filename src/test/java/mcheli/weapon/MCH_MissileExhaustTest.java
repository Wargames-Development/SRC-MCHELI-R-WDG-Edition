package mcheli.weapon;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MCH_MissileExhaustTest {
    @Test public void existingMissilesKeepTheirExhaustAtAnyAngleOrAge() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("legacy");
        info.loadItemData("EnableExhaustFlare", "true");
        info.loadItemData("TrajectoryParticleEndTick", "300");
        assertEquals(1F, info.getExhaustScale(400, 2, -1, 0), 0F);
    }

    @Test public void verticalBoostFadesBeforeBurnoutForBothGuidanceTypes() {
        for (String type : new String[]{"ASMissile", "ATMissile"}) {
            MCH_WeaponInfo info = new MCH_WeaponInfo("vertical");
            info.loadItemData("Type", type);
            info.loadItemData("VerticalLaunchExhaustTicks", "30");
            info.checkData();
            assertEquals(1F, info.getExhaustScale(1, 0, 1, 0), 0F);
            assertEquals(1F, info.getExhaustScale(20, 0, 2, 0), 0F);
            assertEquals(0.5F, info.getExhaustScale(25, 0, 2, 0), 0.001F);
            assertEquals(0F, info.getExhaustScale(30, 0, 2, 0), 0F);
            assertEquals(0F, info.getExhaustScale(100, 0, 2, 0), 0F);
        }
    }

    @Test public void seeingTheMissileInCruiseDoesNotReplayIgnition() {
        MCH_WeaponInfo info = new MCH_WeaponInfo("vertical");
        info.loadItemData("VerticalLaunchExhaustTicks", "30");
        assertEquals(0F, info.getExhaustScale(0, 0, 0, 0), 0F);
        assertEquals(0F, info.getExhaustScale(1, 0, 0.1, 4), 0F);
        assertEquals(0F, info.getExhaustScale(1, 1, -3, 0), 0F);
        assertEquals(0.8F, info.getExhaustScale(1, 1, 1, 0), 0.001F);
    }
}
