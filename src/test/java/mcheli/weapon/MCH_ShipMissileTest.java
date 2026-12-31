package mcheli.weapon;

import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;

import static org.junit.Assert.*;

public class MCH_ShipMissileTest {
    private final World world = new MCH_RadarNotchTest.TestWorld();

    private MCH_WeaponInfo load(String name) throws Exception {
        MCH_WeaponInfo info = new MCH_WeaponInfo(name);
        for (String line : Files.readAllLines(Paths.get("content/weapons", name + ".txt"))) {
            String[] pair = line.split("=", 2);
            if (pair.length == 2) info.loadItemData(pair[0].trim().toLowerCase(Locale.ROOT), pair[1].trim());
        }
        info.checkData();
        info.enableChunkLoader = false;
        return info;
    }

    @Test public void cj10CruisesThenDescendsToTheGpsPoint() throws Exception {
        for (int range : new int[]{300, 1200, 1800}) checkCruise(range);
    }

    private void checkCruise(int range) throws Exception {
        MCH_WeaponInfo info = load("gps_type052d_yj20");
        assertTrue(info.displayName.startsWith("CJ-10"));
        assertTrue(info.isGPSMissile && info.cruiseMissile && !info.ballisticMissile);
        assertEquals(8, info.maxAmmo);
        MCH_WeaponASMissile launcher = new MCH_WeaponASMissile(world, Vec3.createVectorHelper(0, 0, 0),
            0, -90, info.name, info);
        MCH_EntityASMissile gps = new MCH_EntityASMissile(world, 0, 70, 0, 0, 1, 0, 0, -90, info.acceleration) {
            @Override protected void onUpdateCollided() { }
        };
        gps.setInfo(info.name, info);
        gps.shootingEntity = new MCH_EntityBullet(world);
        gps.cruiseMode = launcher.usesCruiseMode();
        assertTrue(gps.cruiseMode);
        gps.targeting = true;
        gps.originTargetPosX = range;
        gps.originTargetPosY = 65;
        for (int i = 0; i < 500 && !gps.gpsGuidanceReleased; i++) {
            gps.ticksExisted++;
            gps.onUpdate();
            assertFalse(gps.isDead);
            assertTrue(gps.posY < 200);
            if (gps.posX > 500 && gps.posX < 900) assertEquals(0, gps.motionY, 0.01);
        }
        assertTrue("GPS range " + range, gps.gpsGuidanceReleased);
        info.modeNum = 2;
        assertFalse(launcher.usesCruiseMode());
    }

    @Test public void yj20ClimbsAndReturnsToAMovingRadarContact() throws Exception {
        for (int range : new int[]{300, 1200, 1600}) checkBallistic(range);
    }

    private void checkBallistic(int range) throws Exception {
        MCH_WeaponInfo info = load("radar_type052d_yj20");
        assertTrue(info.activeRadar && info.ballisticMissile && !info.isGPSMissile && !info.cruiseMissile);
        assertEquals(4, info.maxAmmo);
        MCH_EntityATMissile radar = new MCH_EntityATMissile(world, 0, 70, 0, 0, 1, 0, 0, -90, info.acceleration) {
            @Override protected void onUpdateCollided() { }
        };
        radar.setInfo(info.name, info);
        radar.shootingEntity = new MCH_EntityBullet(world);
        MCH_EntityBullet contact = new MCH_EntityBullet(world);
        contact.setPosition(range, 65, 0);
        contact.motionZ = 0.3;
        radar.setDataLinkRelayMode(true);
        radar.setTargetEntity(contact);
        double peak = 70;
        for (int i = 0; i < 600 && radar.posY > 65; i++) {
            contact.posZ += contact.motionZ;
            radar.ticksExisted++;
            radar.onUpdate();
            assertFalse(radar.isDead);
            assertSame(contact, radar.targetEntity);
            peak = Math.max(peak, radar.posY);
        }
        assertTrue("Peak at range " + range + " was " + peak, peak > 450);
        assertTrue("Descent at range " + range, radar.posY <= 65);
        assertEquals(contact.posX, radar.posX, 12);
        assertEquals(contact.posZ, radar.posZ, 12);
    }
}
