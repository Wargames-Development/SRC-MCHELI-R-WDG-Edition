package mcheli.aircraft;

import mcheli.MCH_ClientTickHandlerBase;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.MCH_Lib;
import mcheli.wrapper.W_Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.EntityPlayer;

public class MCH_ClientSeatTickHandler extends MCH_ClientTickHandlerBase {

    public MCH_Key KeyParachuting;
    public MCH_Key KeyHeliEject;
    public MCH_Key KeyFreeLook;
    public MCH_Key[] Keys;
    protected boolean isRiding = false;
    protected boolean isBeforeRiding = false;


    public MCH_ClientSeatTickHandler(Minecraft minecraft, MCH_Config config) {
        super(minecraft);
        this.updateKeybind(config);
    }

    public void updateKeybind(MCH_Config config) {
        this.KeyParachuting = new MCH_Key(MCH_Config.KeySwitchHovering.prmInt);
        this.KeyHeliEject = new MCH_Key(MCH_Config.KeyEjectHeli.prmInt);
        this.KeyFreeLook = new MCH_Key(MCH_Config.KeyFreeLook.prmInt);
        this.Keys = new MCH_Key[]{this.KeyParachuting, this.KeyHeliEject, this.KeyFreeLook};
    }

    protected void onTick(boolean inGUI) {
        for (MCH_Key k : this.Keys)
            k.update();
        this.isBeforeRiding = this.isRiding;
        EntityClientPlayerMP entityClientPlayerMP = super.mc.thePlayer;
        MCH_EntityAircraft ac = null;
        if (entityClientPlayerMP != null && entityClientPlayerMP.ridingEntity instanceof MCH_EntitySeat) {
            MCH_EntitySeat seat = (MCH_EntitySeat) entityClientPlayerMP.ridingEntity;
            if (seat.getParent() == null || seat.getParent().getAcInfo() == null) {
                return;
            }

            ac = seat.getParent();
            if (!inGUI && !ac.isDestroyed()) {
                this.playerControl(entityClientPlayerMP, seat, ac);
            }

            this.isRiding = true;
        } else {
            this.isRiding = false;
        }

        if (this.isBeforeRiding && !this.isRiding) {
            MCH_Lib.setRenderViewEntity(entityClientPlayerMP);
        }
    }

    private void playerControlInGUI(EntityPlayer player, MCH_EntitySeat seat, MCH_EntityAircraft ac) {
    }

    private void playerControl(EntityPlayer player, MCH_EntitySeat seat, MCH_EntityAircraft ac) {
        MCH_PacketSeatPlayerControl pc = new MCH_PacketSeatPlayerControl();
        boolean send = false;
        if (this.KeyFreeLook.isKeyDown() && ac.canSwitchGunnerFreeLook(player)
                && MCH_Config.KeyFreeLook.prmInt != MCH_Config.KeyMarkGunnerGPS.prmInt) {
            ac.switchGunnerFreeLookMode();
        }

        if (this.KeyParachuting.isKeyDown() || this.KeyHeliEject.isKeyDown()) {
            if (ac.canParachuting(player)) {
                pc.parachuting = true;
                send = true;
            } else if (ac.canRepelling(player)) {
                pc.parachuting = true;
                send = true;
            } else {
                playSoundNG();
            }
        }

        if (send) {
            W_Network.sendToServer(pc);
        }

    }
}
