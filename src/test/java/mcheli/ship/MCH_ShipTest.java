package mcheli.ship;

import com.google.common.io.ByteStreams;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_SeatInfo;
import mcheli.vehicle.MCH_PacketVehiclePlayerControl;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import net.minecraft.util.Vec3;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

import static org.junit.Assert.*;

public class MCH_ShipTest {
    @Test
    public void radarAndPropellersUseDistinctModelsIndependentOfThrottles() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test_destroyer");
        ship.loadItemData("addpartthrottle", "0,0,0,1,0,0,30");
        ship.loadItemData("addpartrotation", "0,13,-50,0,-1,0,3.6,true");
        ship.loadItemData("addpartrotation", "4,-5,-93,0,0,1,15,true");
        ship.loadItemData("addpartrotation", "-4,-5,-93,0,0,1,15,true");

        assertEquals(3, ship.partRotPart.size());
        for (int i = 0; i < 3; i++) {
            MCH_AircraftInfo.RotPart part = (MCH_AircraftInfo.RotPart) ship.partRotPart.get(i);
            assertEquals("rotpart" + i, part.modelName);
        }
        ship.preReload();
        ship.loadItemData("addpartrotation", "0,13,-50,0,-1,0,3.6,true");
        assertEquals(1, ship.partRotPart.size());
        assertEquals("rotpart0", ((MCH_AircraftInfo.RotPart) ship.partRotPart.get(0)).modelName);
    }

    @Test
    public void elevatedGunnerAccessReachesBothBurkeWalkwaysOnlyBesideTheMount() {
        Vec3 forward = Vec3.createVectorHelper(0, 15.53, 0);
        for (int side : new int[]{-1, 1}) {
            Vec3 walkway = Vec3.createVectorHelper(side * 9.3, 7.0, 1.5);
            assertTrue(MCH_EntityShip.besideElevatedStation(walkway, forward, 5));
            assertFalse(MCH_EntityShip.besideElevatedStation(walkway, Vec3.createVectorHelper(0, 9, 0), 5));
            assertFalse(MCH_EntityShip.besideElevatedStation(walkway, Vec3.createVectorHelper(0, 13.88, -58.51), 5));
        }
        assertFalse(MCH_EntityShip.besideElevatedStation(Vec3.createVectorHelper(0, 7, 6), forward, 5));
        assertFalse(MCH_EntityShip.besideElevatedStation(Vec3.createVectorHelper(12, 7, 0), forward, 5));
    }

    @Test
    public void shipGunnerCamerasAreOptInAndResetOnReload() {
        MCH_ShipInfo ship = new MCH_ShipInfo("camera_test");
        assertFalse(ship.useGunnerCameras);
        ship.loadItemData("usegunnercameras", "true");
        assertTrue(ship.useGunnerCameras);
        ship.preReload();
        assertFalse(ship.useGunnerCameras);
    }

    @Test
    public void deckFollowsTheHullAndOnlyAcceptsLandingsOnThePad() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test");
        MCH_ShipDeck deck = ship.deck;
        assertFalse(deck.enabled());
        ship.loadItemData("adddecksection", "-90, 6, 4");
        ship.loadItemData("adddecksection", "-70, 8, 3.5");
        ship.loadItemData("adddecksection", "-64, 9, 6");
        ship.loadItemData("helipad", "-89, -71");
        deck.validate();
        assertEquals(7, deck.width(-80), 0);
        assertEquals(3.75, deck.height(-80), 0);
        assertEquals(4.75, deck.height(-67), 0);
        assertTrue(Double.isNaN(deck.height(-91)));
        assertTrue(deck.onPad(6, -80));
        assertFalse(deck.onPad(-6.1, -80));
        assertFalse(deck.onPad(0, -68));
        assertNotNull(deck.rail(net.minecraft.util.Vec3.createVectorHelper(0, -1, -92)));
        assertNull(deck.rail(net.minecraft.util.Vec3.createVectorHelper(0, -1, -94)));
        assertNull(deck.rail(net.minecraft.util.Vec3.createVectorHelper(0, -1, -80)));
        assertEquals(-6, deck.rail(net.minecraft.util.Vec3.createVectorHelper(-9, -1, -80)).xCoord, 0);
        ship.preReload();
        assertFalse(deck.enabled());
        assertFalse(deck.onPad(0, -80));
    }

    @Test
    public void runwayUsesDeckEdgesIndependentlyOfTheHelipad() {
        MCH_ShipInfo ship = new MCH_ShipInfo("carrier");
        ship.loadItemData("adddecksection", "-128, 12, 18.6");
        ship.loadItemData("adddecksection", "0, 18, 18.6");
        ship.loadItemData("adddecksection", "128, 10, 18.6");
        ship.loadItemData("planerunway", "-125, 126");
        ship.deck.validate();
        assertFalse(ship.deck.onPad(0, 0));
        assertTrue(ship.deck.onRunway(15, 0));
        assertFalse(ship.deck.onRunway(15, 120));
        assertFalse(ship.deck.onRunway(0, -126));
        assertFalse(ship.deck.onRunway(0, 127));
        ship.preReload();
        ship.loadItemData("adddecksection", "-128, 18, 18.6");
        ship.loadItemData("adddecksection", "128, 18, 18.6");
        assertFalse(ship.deck.onRunway(0, 0));
    }

    @Test(expected = IllegalArgumentException.class)
    public void runwayMustFitOnTheShip() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test");
        ship.loadItemData("adddecksection", "-10, 8, 4");
        ship.loadItemData("adddecksection", "10, 8, 4");
        ship.loadItemData("planerunway", "-11, 10");
        ship.deck.validate();
    }

    @Test
    public void descentCanCrossTheSurfaceButLiftAndJumpAreFree() {
        assertTrue(MCH_ShipDeck.touches(-0.35, 0.1, -0.45, true));
        assertFalse(MCH_ShipDeck.touches(-0.35, -0.2, -0.15, true));
        assertTrue(MCH_ShipDeck.touches(0, 0, 0, true));
        assertFalse(MCH_ShipDeck.touches(0, 0, 0.001, true));
        assertFalse(MCH_ShipDeck.touches(0.2, 0, 0.28, false));
        assertTrue(MCH_ShipDeck.touches(-0.18, -0.18, 0, false));
    }

    @Test(expected = IllegalArgumentException.class)
    public void helipadMustHaveSupportingDeck() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test");
        ship.loadItemData("helipad", "-45,-5");
        ship.deck.validate();
    }

    @Test
    public void installedRhibHasOneTwinFmurGroupForTheSecondSeat() throws Exception {
        MCH_WeaponInfo gun = new MCH_WeaponInfo("rhib_hmg");
        for (String line : Files.readAllLines(new File("content/weapons/rhib_hmg.txt").toPath())) {
            String[] pair = line.split("=", 2);
            if (pair.length == 2) gun.loadItemData(pair[0].trim().toLowerCase(Locale.ROOT), pair[1].trim());
        }
        gun.checkData();
        assertEquals("50calammo", gun.fmurBullet);
        assertEquals("50calammoTracer", gun.fmurTracerBullet);
        assertEquals(1, gun.fmurTracerInterval);
        assertEquals(1.0F, gun.fmurBulletDamage, 0);
        // As in the stationary vehicle tests, avoid the directory loader's Forge proxy.
        java.lang.reflect.Field field = MCH_WeaponInfoManager.class.getDeclaredField("map");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, MCH_WeaponInfo> registry = (Map<String, MCH_WeaponInfo>) field.get(null);
        MCH_WeaponInfo old = registry.put(gun.name, gun);
        MCH_ShipInfo ship = new MCH_ShipInfo("rhib");
        try {
            for (String line : Files.readAllLines(new File("content/ships/rhib.txt").toPath())) {
                String[] pair = line.split("=", 2);
                if (pair.length == 2) ship.loadItemData(pair[0].trim().toLowerCase(Locale.ROOT), pair[1].trim());
            }
            assertTrue(ship.isValidData());
            assertTrue(ship.breakLilyPads);
            assertEquals(6, ship.getNumSeat());
            for (int i = 2; i < 6; i += 2) {
                MCH_SeatInfo left = (MCH_SeatInfo) ship.seatList.get(i);
                MCH_SeatInfo right = (MCH_SeatInfo) ship.seatList.get(i + 1);
                assertFalse(left.gunner || right.gunner);
                assertTrue(left.pos.xCoord < 0);
                assertEquals(-left.pos.xCoord, right.pos.xCoord, 0.001);
                assertEquals(left.pos.zCoord, right.pos.zCoord, 0.001);
                assertTrue(i == 2 ? left.pos.zCoord < 0 : left.pos.zCoord > 0);
            }
            assertEquals(1, ship.getWeaponNum());
            assertEquals(2, ship.getWeaponSetById(0).weapons.size());
            for (Object mount : ship.getWeaponSetById(0).weapons) {
                assertEquals(1, ((MCH_AircraftInfo.Weapon) mount).seatID);
            }
        } finally {
            if (old == null) registry.remove(gun.name);
            else registry.put(gun.name, old);
            MCH_AircraftInfo.allAircraftInfo.remove(ship.name);
        }
    }

    @Test
    public void shipTexturesFollowTheDefinitionAndSelectedSkinWithoutAdvancingSpawns() throws Exception {
        for (String name : new String[]{"patrol_test", "tug_test"}) {
            MCH_ShipInfo info = MCH_ShipInfoManager.getInstance().newInfo(name);
            try {
                info.loadItemData("addseat", "0, 0, 0");
                info.loadItemData("addtexture", name + "_winter");
                assertTrue(info.isValidData());
                assertSame(info, MCH_AircraftInfo.allAircraftInfo.get(name));
                assertEquals("ship", info.getKindName());
                assertEquals("ships", info.getDirectoryName());
                String base = "textures/ships/" + name;
                assertEquals(base + ".png", info.getTexturePath(null));
                assertEquals(base + ".png", info.getTexturePath(""));
                assertEquals(base + "_winter.png", info.getTexturePath(info.getNextTextureName(name)));
                assertEquals(name, info.getTextureName());
                assertEquals(name + "_winter", info.getTextureName());
            } finally {
                MCH_AircraftInfo.allAircraftInfo.remove(name);
            }
        }
    }

    @Test
    public void hullSettlesFromAboveAndBelowTheWaterline() {
        for (double y : new double[]{1.0D, -2.0D}) {
            double speed = 0.0D;
            for (int tick = 0; tick < 180; tick++) {
                int slices = 0;
                for (int i = 0; i < 5; i++) {
                    if (y - 0.425D - 0.125D + 0.17D * i < 0.0D) slices++;
                }
                speed = MCH_ShipMotion.vertical(speed, slices / 5.0D, -0.04F);
                y += speed;
            }
            assertEquals(0.0D, speed, 0.0001D);
            assertTrue(y > 0.03D && y < 0.22D);
        }
        assertTrue(MCH_ShipMotion.vertical(0.0D, 0.0D, -0.04F) < 0.0D);
    }

    @Test
    public void blastArmorIsOptInAndResetsWhenRemovedFromTheDefinition() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test");
        ship.loadItemData("armormindamage", "100");
        ship.loadItemData("armorexplosiondamagemultiplier", "0.5");
        assertEquals(16.5F, ship.applyExplosionArmor(33.0F), 0.0F);
        ship.loadItemData("armorminexplosiondamage", "25");
        assertEquals(0.0F, ship.applyExplosionArmor(33.0F), 0.0F);
        ship.preReload();
        ship.loadItemData("armorexplosiondamagemultiplier", "0.5");
        assertEquals(16.5F, ship.applyExplosionArmor(33.0F), 0.0F);
    }

    @Test
    public void blastArmorDeductsOnceAfterTheExplosionMultiplier() {
        MCH_ShipInfo ship = new MCH_ShipInfo("test");
        ship.loadItemData("armorexplosiondamagemultiplier", "0.5");
        ship.loadItemData("armorminexplosiondamage", "25");
        assertEquals(0.0F, ship.applyExplosionArmor(49.0F), 0.0F);
        assertEquals(0.0F, ship.applyExplosionArmor(50.0F), 0.0F);
        assertEquals(1.0F, ship.applyExplosionArmor(52.0F), 0.0F);
        assertEquals(15.5F, ship.applyExplosionArmor(81.0F), 0.0F);
        assertEquals(2382.5F, ship.applyExplosionArmor(321.0F * 15.0F), 0.0F);
    }

    @Test
    public void wrecksSettleGraduallyAndClearTheirTopBoxBeforeCleanup() {
        for (float height : new float[]{1.0F, 3.4F, 20.3F, 27.8F, 33.7F}) {
            double speed = 0.0D;
            double drop = 0.0D;
            int ticks = MCH_ShipMotion.wreckLifetime(100, height);
            assertTrue(ticks >= 100 && ticks <= 500);
            for (int tick = 1; tick < ticks - 1; tick++) {
                double next = MCH_ShipMotion.sinkingSpeed(speed, height);
                assertTrue(next < 0.0D && next >= -0.09D);
                assertTrue(next <= speed && speed - next <= 0.005D);
                speed = next;
                drop -= speed;
                if (tick == 20) assertTrue(drop < 0.75D);
            }
            assertTrue(drop > height);
        }
    }

    @Test
    public void sinkingDampsImpulsesAndPreservesLongerCleanupSettings() {
        assertTrue(MCH_ShipMotion.sinkingSpeed(1.0D, 4) < 0);
        assertEquals(-0.04D, MCH_ShipMotion.sinkingSpeed(-2.0D, 4), 0.00001D);
        assertEquals(600, MCH_ShipMotion.wreckLifetime(600, 20));
        assertEquals(500, MCH_ShipMotion.wreckLifetime(100, 1000));
    }

    @Test
    public void driveRequiresPowerAndUnambiguousInput() {
        assertFalse(MCH_ShipMotion.afloat(0.0D, false));
        assertFalse(MCH_ShipMotion.afloat(0.2D, false));
        assertFalse(MCH_ShipMotion.afloat(0.6D, true));
        assertTrue(MCH_ShipMotion.afloat(0.6D, false));
        MCH_ShipInfo info = new MCH_ShipInfo("test");
        assertEquals(0, MCH_ShipMotion.throttle(1, false, false, false, info), 0);
        assertEquals(0, MCH_ShipMotion.throttle(1, true, true, true, info), 0);
        info.enableBack = false;
        assertEquals(0, MCH_ShipMotion.throttle(0, true, false, true, info), 0);
        assertTrue(MCH_ShipMotion.throttle(1, true, false, true, info) < 1);
    }

    @Test
    public void throttleCoastsAndReversesWithLimitedRudderAtLowSpeed() {
        MCH_ShipInfo info = new MCH_ShipInfo("test");
        info.loadItemData("speed", "0.8");
        info.loadItemData("mobilityyaw", "3.5");
        double speed = 0.0D;
        assertEquals(0.0F, MCH_ShipMotion.turn(speed, 1, info), 0.0F);
        for (int i = 0; i < 100; i++) speed = MCH_ShipMotion.forwardSpeed(speed, 1, info);
        assertEquals(info.speed, speed, 0.0001D);
        assertEquals(3.5F, MCH_ShipMotion.turn(speed, 1, info), 0.0001F);
        assertEquals(speed * info.motionFactor, MCH_ShipMotion.forwardSpeed(speed, 0, info), 0.0001D);
        for (int i = 0; i < 100; i++) speed = MCH_ShipMotion.forwardSpeed(speed, -1, info);
        assertEquals(-0.32D, speed, 0.0001D);
        assertTrue(MCH_ShipMotion.turn(speed, 1, info) < 0.0F);
    }

    @Test
    public void steeringRampsThroughNeutralAndSettlesAfterRelease() {
        float rudder = MCH_ShipMotion.rudder(0, 1);
        assertTrue(rudder > 0 && rudder < 0.3F);
        for (int i = 0; i < 20; i++) rudder = MCH_ShipMotion.rudder(rudder, 1);
        assertEquals(1.0F, rudder, 0.0F);
        rudder = MCH_ShipMotion.rudder(rudder, -1);
        assertTrue(rudder > 0 && rudder < 1);
        for (int i = 0; i < 20; i++) rudder = MCH_ShipMotion.rudder(rudder, -1);
        assertEquals(-1.0F, rudder, 0.0F);
        for (int i = 0; i < 12; i++) rudder = MCH_ShipMotion.rudder(rudder, 0);
        assertEquals(0.0F, rudder, 0.0F);
    }

    @Test
    public void throttleHoldsInBothDirectionsAndStopsAtNeutral() {
        MCH_ShipInfo info = new MCH_ShipInfo("test");
        double first = MCH_ShipMotion.throttle(0, true, true, false, info);
        assertTrue(first > 0 && first < 1);
        assertEquals(1, MCH_ShipMotion.throttle(1, true, true, false, info), 0);
        assertEquals(0, MCH_ShipMotion.throttle(first / 2, true, false, true, info), 0);
        assertEquals(-first, MCH_ShipMotion.throttle(0, true, false, true, info), 0);
        for (double power : new double[]{0.5D, -0.5D}) {
            double speed = 0;
            for (int i = 0; i < 100; i++) {
                assertEquals(power, MCH_ShipMotion.throttle(power, true, false, false, info), 0);
                speed = MCH_ShipMotion.forwardSpeed(speed, power, info);
            }
            assertEquals(info.speed * (power > 0 ? 0.5 : -0.2), speed, 0.0001);
        }
    }

    @Test
    public void engineIdlesQuietlyAndRisesWithThrottle() {
        assertEquals(0, MCH_ShipMotion.engineVolume(false, 1), 0);
        float idle = MCH_ShipMotion.engineVolume(true, 0);
        float cruise = MCH_ShipMotion.engineVolume(true, MCH_ShipMotion.soundLoad(0.5, 10, 0.78F));
        assertTrue(idle > 0 && idle < cruise && cruise < 1);
        assertEquals(1, MCH_ShipMotion.engineVolume(true, MCH_ShipMotion.soundLoad(-1, 12, 0.78F)), 0);
    }

    @Test
    public void shipSoundFollowsHeadwayInNeutralAndClampsTrackerJumps() {
        assertEquals(0, MCH_ShipMotion.soundLoad(0, 0, 0.78F), 0);
        assertEquals(0.65F, MCH_ShipMotion.soundLoad(0, 0.78 * 72000 / 1852, 0.78F), 0.001F);
        assertEquals(1, MCH_ShipMotion.soundLoad(0, 500, 0.78F), 0);
        assertEquals(0, MCH_ShipMotion.soundLoad(0, 1, 0), 0);
    }

    @Test
    public void brakeOverridesDriveAndStopsWithoutReversing() {
        MCH_PacketVehiclePlayerControl packet = new MCH_PacketVehiclePlayerControl();
        packet.useBrake = packet.throttleUp = packet.throttleDown = true;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.writeData(new DataOutputStream(bytes));
        MCH_PacketVehiclePlayerControl received = new MCH_PacketVehiclePlayerControl();
        received.readData(ByteStreams.newDataInput(bytes.toByteArray()));
        assertTrue(received.valid);
        MCH_EntityShip.HelmInput helm = new MCH_EntityShip.HelmInput(7, 50, received);
        assertTrue(helm.brake);
        assertFalse(helm.forward || helm.reverse);

        MCH_ShipInfo info = new MCH_ShipInfo("rhib");
        for (double initial : new double[]{1.2D, -0.48D}) {
            double speed = initial;
            for (int tick = 1; tick <= 60; tick++) {
                double coast = MCH_ShipMotion.forwardSpeed(speed, 0, info);
                double next = MCH_ShipMotion.brake(coast);
                assertTrue(Math.abs(next) < Math.abs(coast));
                assertTrue(next * speed >= 0);
                if (tick == 10) assertTrue(next / initial > 0.3D);
                speed = next;
                if (speed == 0) {
                    assertTrue(tick > 10);
                    break;
                }
            }
            assertEquals(0, speed, 0);
        }
        assertEquals(0, MCH_ShipMotion.brake(0), 0);
    }

    @Test
    public void emptyHelmUpdatesHoldThrottleBeyondTimeoutWithoutSteering() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new MCH_PacketVehiclePlayerControl().writeData(new DataOutputStream(bytes));
        MCH_PacketVehiclePlayerControl received = new MCH_PacketVehiclePlayerControl();
        received.readData(ByteStreams.newDataInput(bytes.toByteArray()));
        assertTrue(received.valid);
        MCH_ShipInfo info = new MCH_ShipInfo("rhib");
        for (double power : new double[]{0.7D, -0.4D}) {
            MCH_EntityShip.HelmInput input = new MCH_EntityShip.HelmInput(7, 0, received);
            for (int tick = 1; tick <= 100; tick++) {
                if (tick % 10 == 0) input = new MCH_EntityShip.HelmInput(7, tick, received);
                assertFalse(input.left || input.right || input.brake);
                assertEquals(power, MCH_ShipMotion.throttle(power, input.active(7, tick),
                    input.forward, input.reverse, info), 0);
            }
        }
    }

    @Test
    public void helmRejectsTruncatedControlsAndExpiresOnPilotChangeOrSilence() {
        MCH_PacketVehiclePlayerControl packet = new MCH_PacketVehiclePlayerControl();
        packet.throttleUp = packet.moveRight = true;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        packet.writeData(new DataOutputStream(bytes));
        byte[] payload = bytes.toByteArray();
        assertEquals(537002000, packet.getMessageID());
        assertArrayEquals(new byte[]{0, 18, 0, -1, -1, 0, -1, -1, -1, -1, -1}, payload);
        MCH_PacketVehiclePlayerControl received = new MCH_PacketVehiclePlayerControl();
        received.readData(ByteStreams.newDataInput(payload));
        assertTrue(received.valid);
        MCH_EntityShip.HelmInput helm = new MCH_EntityShip.HelmInput(7, 50, received);
        assertTrue(helm.forward && helm.right && !helm.reverse && !helm.left);
        assertTrue(helm.active(7, 70));
        assertFalse(helm.active(8, 51));
        assertFalse(helm.active(7, 71));
        for (int length = 0; length < payload.length; length++) {
            received.readData(ByteStreams.newDataInput(Arrays.copyOf(payload, length)));
            assertFalse(received.valid);
        }
    }

    @Test
    public void nonFiniteShipMotionIsRejected() {
        MCH_ShipInfo info = new MCH_ShipInfo("test");
        for (String key : new String[]{"speed", "floatoffset", "motionfactor", "mobilityyaw", "throttleupdown"}) {
            assertThrows(IllegalArgumentException.class, () -> info.loadItemData(key, "NaN"));
        }
        assertThrows(IllegalArgumentException.class, () -> info.loadItemData("addseat", "0,Infinity,0"));
    }
}
