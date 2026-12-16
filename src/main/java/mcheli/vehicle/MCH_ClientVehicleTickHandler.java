package mcheli.vehicle;

import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.MCH_ViewEntityDummy;
import mcheli.aircraft.MCH_AircraftClientTickHandler;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.ship.MCH_EntityShip;
import mcheli.weapon.MCH_WeaponBase;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_Network;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_ClientVehicleTickHandler extends MCH_AircraftClientTickHandler {

    public MCH_Key KeySwitchMode;
    public MCH_Key KeySwitchHovering;
    public MCH_Key KeyHatch;
    public MCH_Key KeyExtra;
    public MCH_Key[] Keys;


    public MCH_ClientVehicleTickHandler(Minecraft minecraft, MCH_Config config) {
        super(minecraft, config);
        this.updateKeybind(config);
    }

    public void updateKeybind(MCH_Config config) {
        super.updateKeybind(config);
        this.KeySwitchMode = new MCH_Key(MCH_Config.KeySwitchMode.prmInt);
        this.KeySwitchHovering = new MCH_Key(MCH_Config.KeySwitchHovering.prmInt);
        this.KeyHatch = new MCH_Key(MCH_Config.KeyVehicleHatch.prmInt);
        this.KeyExtra = new MCH_Key(MCH_Config.KeyExtra.prmInt);
        this.Keys = new MCH_Key[]{super.KeyUp, super.KeyDown, super.KeyRight, super.KeyLeft, this.KeySwitchMode, this.KeySwitchHovering, super.KeyUseWeapon, super.KeyCurrentWeaponLock, super.KeySwWeaponMode, super.KeySwitchWeapon1, super.KeySwitchWeapon2, this.KeyHatch, super.KeyCameraMode, super.KeyUnmount, super.KeyFlare, super.KeyChaff, super.KeyMaintenance, super.KeyAPS, super.KeyECMJammer, super.KeyAirburstDistReset, super.KeyOpenGPSPanel, super.KeyFireControlLock, super.KeyRadarSwitch, this.KeyExtra, super.KeyGUI};
    }

    protected void update(EntityPlayer player, MCH_EntityAircraft vehicle, MCH_AircraftInfo info) {
        if (info != null) {
            setRotLimitPitch(info.minRotationPitch, info.maxRotationPitch, player);
        }

        vehicle.updateCameraRotate(player.rotationYaw, player.rotationPitch);
        vehicle.updateRadar(5);
    }

    protected void onTick(boolean inGUI) {
        MCH_Key[] player = this.Keys;
        int vehicle = player.length;

        for (int isPilot = 0; isPilot < vehicle; ++isPilot) {
            MCH_Key viewEntityDummy = player[isPilot];
            viewEntityDummy.update();
        }

        super.isBeforeRiding = super.isRiding;
        EntityClientPlayerMP var6 = super.mc.thePlayer;
        MCH_EntityAircraft var7 = null;
        boolean var8 = true;
        if (var6 != null) {
            if (var6.ridingEntity instanceof MCH_EntityVehicle || var6.ridingEntity instanceof MCH_EntityShip) {
                var7 = (MCH_EntityAircraft) var6.ridingEntity;
            } else if (var6.ridingEntity instanceof MCH_EntitySeat) {
                MCH_EntitySeat var9 = (MCH_EntitySeat) var6.ridingEntity;
                if (var9.getParent() instanceof MCH_EntityVehicle || var9.getParent() instanceof MCH_EntityShip) {
                    var8 = false;
                    var7 = var9.getParent();
                }
            }
        }

        if (var7 != null && var7.getAcInfo() != null) {
            MCH_Lib.disableFirstPersonItemRender(var6.getCurrentEquippedItem());
            this.update(var6, var7, var7.getAcInfo());
            MCH_ViewEntityDummy var10 = MCH_ViewEntityDummy.getInstance(super.mc.theWorld);
            var10.update(var7.camera);
            if (!inGUI) {
                if (!var7.isDestroyed()) {
                    this.playerControl(var6, var7, var8);
                }
            } else {
                this.playerControlInGUI(var6, var7, var8);
            }

            if (var7 instanceof MCH_EntityShip && !var8) {
                MCH_Lib.setRenderViewEntity(var6);
            } else {
                MCH_Lib.setRenderViewEntity(var10);
            }
            super.isRiding = true;
        } else {
            super.isRiding = false;
        }

        if (!this.isBeforeRiding && this.isRiding) {
        } else if (this.isBeforeRiding && !this.isRiding) {
            MCH_Lib.enableFirstPersonItemRender();
            MCH_Lib.setRenderViewEntity(var6);
        }

    }

    protected void playerControlInGUI(EntityPlayer player, MCH_EntityAircraft vehicle, boolean isPilot) {
        if (isPilot && vehicle instanceof MCH_EntityShip
            && (vehicle.throttleUp || vehicle.throttleDown || vehicle.moveLeft || vehicle.moveRight
                || vehicle.getCurrentThrottle() > 0.0D)) {
            vehicle.throttleUp = vehicle.throttleDown = vehicle.moveLeft = vehicle.moveRight = false;
            // Empty input now holds power. Opening a menu should still put the helm in neutral.
            MCH_PacketVehiclePlayerControl idle = new MCH_PacketVehiclePlayerControl();
            idle.throttleUp = idle.throttleDown = true;
            W_Network.sendToServer(idle);
        }
        this.commonPlayerControlInGUI(player, vehicle, isPilot, new MCH_PacketVehiclePlayerControl());
    }

    protected void playerControl(EntityPlayer player, MCH_EntityAircraft vehicle, boolean isPilot) {
        MCH_PacketVehiclePlayerControl pc = new MCH_PacketVehiclePlayerControl();
        boolean send = this.commonPlayerControl(player, vehicle, isPilot, pc);
        if (isPilot && vehicle instanceof MCH_EntityShip && (!isBeforeRiding || player.ticksExisted % 10 == 0)) {
            send = true;
        }
        if (this.KeyExtra.isKeyDown()) {
            if (vehicle.getTowChainEntity() != null) {
                playSoundOK();
                pc.unhitchChainId = W_Entity.getEntityId(vehicle.getTowChainEntity());
                send = true;
            } else {
                playSoundNG();
            }
        }

        if (!this.KeySwitchHovering.isKeyDown() && this.KeySwitchMode.isKeyDown()) {
            ;
        }

        if (this.KeyHatch.isKeyDown()) {
            if (isPilot && vehicle.getAcInfo().haveHatch()) {
                if (vehicle.canFoldHatch()) {
                    pc.switchHatch = 2;
                    send = true;
                } else if (vehicle.canUnfoldHatch()) {
                    pc.switchHatch = 1;
                    send = true;
                } else {
                    playSoundNG();
                }
            }
        }
        if (!vehicle.isDestroyed() && this.KeyAirburstDistReset.isKeyDown()) {
            if (vehicle.getSeatIdByEntity(player) <= 1) {
                if (vehicle.getCurrentWeapon(player) != null) {
                    MCH_WeaponSet ws = vehicle.getCurrentWeapon(player);
                    if (ws.getCurrentWeapon() != null) {
                        MCH_WeaponBase wb = ws.getCurrentWeapon();
                        if (wb.getInfo() != null && wb.getInfo().canAirburst) {
                            vehicle.resetAirburstDistance(player, wb);
                            playSoundOK();
                        }
                    }
                }
            }
        }
        if (send) {
            W_Network.sendToServer(pc);
        }

    }
}
