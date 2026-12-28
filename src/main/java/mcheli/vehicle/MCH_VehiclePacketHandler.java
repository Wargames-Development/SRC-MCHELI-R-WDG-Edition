package mcheli.vehicle;

import com.google.common.io.ByteArrayDataInput;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.chain.MCH_EntityChain;
import mcheli.ship.MCH_EntityShip;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_VehiclePacketHandler {

    public static void onPacket_PlayerControl(EntityPlayer player, ByteArrayDataInput data) {
        Entity mount = player.ridingEntity;
        boolean ship = mount instanceof MCH_EntityShip;
        if (mount instanceof MCH_EntityVehicle || ship) {
            if (!player.worldObj.isRemote) {
                MCH_EntityAircraft vehicle = (MCH_EntityAircraft) mount;
                if (ship && (player.isDead || vehicle.isDead || vehicle.getAcInfo() == null || vehicle.isDestroyed()
                    || vehicle.riddenByEntity != player || vehicle.worldObj != player.worldObj)) return;
                MCH_PacketVehiclePlayerControl pc = new MCH_PacketVehiclePlayerControl();
                pc.readData(data);
                if (!pc.valid) return;
                if (pc.isUnmount == 1) {
                    vehicle.unmountEntity();
                } else if (pc.isUnmount == 2) {
                    vehicle.unmountCrew();
                } else {
                    if (pc.switchSearchLight && (!ship || vehicle.canSwitchSearchLight(player))) {
                        vehicle.setSearchLight(!vehicle.isSearchLightON());
                    }

                    if (pc.switchCameraMode > 0 && (!ship || vehicle.canSwitchCameraMode(0))) {
                        vehicle.switchCameraMode(player, pc.switchCameraMode - 1);
                    }

                    if (vehicle.canSelectWeapon(player, pc.switchWeapon)) {
                        vehicle.switchWeapon(player, pc.switchWeapon);
                    }

                    if (ship) {
                        ((MCH_EntityShip) vehicle).receiveHelmInput(player, pc);
                    } else if (vehicle.isPilot(player)) {
                        vehicle.throttleUp = pc.throttleUp;
                        vehicle.throttleDown = pc.throttleDown;
                        vehicle.moveLeft = pc.moveLeft;
                        vehicle.moveRight = pc.moveRight;
                    }

                    if (vehicle.canOperateCountermeasures(player)) {
                        if (pc.useFlareType > 0) {
                            vehicle.useFlare(pc.useFlareType);
                        }
                        if (pc.useChaff) {
                            vehicle.useChaff();
                        }
                    }

                    if (pc.useMaintenance) {
                        vehicle.useMaintenance();
                    }

                    if (pc.useAPS) {
                        vehicle.useAPS(player);
                    }

                    if (pc.useECMJammer) {
                        vehicle.useECMJammer(player);
                    }

                    if (pc.unhitchChainId >= 0) {
                        Entity e1 = player.worldObj.getEntityByID(pc.unhitchChainId);
                        if (e1 instanceof MCH_EntityChain && (!ship || e1 == vehicle.getTowChainEntity())) {
                            e1.setDead();
                        }
                    }

                    if (pc.openGui) {
                        vehicle.openGui(player);
                    }

                    if (pc.switchHatch > 0 && (!ship || pc.switchHatch == 2 && vehicle.canFoldHatch()
                        || pc.switchHatch == 1 && vehicle.canUnfoldHatch())) {
                        vehicle.foldHatch(pc.switchHatch == 2);
                    }

                    if (pc.isUnmount == 3) {
                        vehicle.unmountAircraft();
                    }
                }

            }
        }
    }
}
