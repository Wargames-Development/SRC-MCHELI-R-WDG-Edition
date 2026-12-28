package mcheli.tool;

import mcheli.MCH_ClientTickHandlerBase;
import mcheli.MCH_Config;
import mcheli.MCH_Key;
import mcheli.tool.rangefinder.MCH_ItemRangeFinder;
import mcheli.wrapper.W_McClient;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public class MCH_ClientToolTickHandler extends MCH_ClientTickHandlerBase {

    public MCH_Key KeyUseItem;
    public MCH_Key KeySwitchMode;
    public MCH_Key[] Keys;


    public MCH_ClientToolTickHandler(Minecraft minecraft, MCH_Config config) {
        super(minecraft);
        this.updateKeybind(config);
    }

    public void updateKeybind(MCH_Config config) {
        this.KeyUseItem = new MCH_Key(MCH_Config.KeyAttack.assignedKey());
        // The handheld profile deactivates vehicle flares, but the scope shares their assigned key.
        this.KeySwitchMode = new MCH_Key(MCH_Config.KeyFlare.assignedKey());
        this.Keys = new MCH_Key[]{this.KeyUseItem, this.KeySwitchMode};
    }

    public static void scrollZoom(int steps) {
        if (!MCH_ItemRangeFinder.continueUsingItem) MCH_ItemRangeFinder.onStartUseItem();
        MCH_ItemRangeFinder.zoom = MCH_ItemRangeFinder.scrollMagnification(MCH_ItemRangeFinder.zoom, steps);
        W_McClient.MOD_playSoundFX("zoom", 0.05F, steps > 0 ? 1.0F : 0.9F);
    }

    protected void onTick(boolean inGUI) {
        MCH_Key[] arr$ = this.Keys;
        int len$ = arr$.length;

        for (int i$ = 0; i$ < len$; ++i$) {
            MCH_Key k = arr$[i$];
            k.update();
        }

        this.onTick_ItemWrench(inGUI, super.mc.thePlayer);
        this.onTick_ItemRangeFinder(inGUI, super.mc.thePlayer);
    }

    private void onTick_ItemRangeFinder(boolean inGUI, EntityPlayer player) {
        if (MCH_ItemRangeFinder.rangeFinderUseCooldown > 0) {
            --MCH_ItemRangeFinder.rangeFinderUseCooldown;
        }

        if (!MCH_ItemRangeFinder.isUsingScope(player)) {
            if (MCH_ItemRangeFinder.continueUsingItem) MCH_ItemRangeFinder.onStopUseItem();
            return;
        }
        if (!MCH_ItemRangeFinder.continueUsingItem) MCH_ItemRangeFinder.onStartUseItem();
        if (inGUI) return;

        if (this.KeyUseItem.isKeyDown() && MCH_ItemRangeFinder.rangeFinderUseCooldown == 0) {
            ItemStack stack = player.getCurrentEquippedItem();
            ((MCH_ItemRangeFinder) stack.getItem()).spotEntity(player, stack);
        }
        if (this.KeySwitchMode.isKeyDown()) {
            W_McClient.MOD_playSoundFX("lockon", 1.0F, 0.9F);
            MCH_ItemRangeFinder.mode = (MCH_ItemRangeFinder.mode + 1) % 3;
        }

    }

    private void onTick_ItemWrench(boolean inGUI, EntityPlayer player) {
        if (player != null) {
            ItemStack itemStack = player.getCurrentEquippedItem();
            if (itemStack != null && itemStack.getItem() instanceof MCH_ItemWrench) {
                int maxdm = itemStack.getMaxDamage();
                int dm = itemStack.getItemDamage();
                if (dm <= maxdm) {
                    ItemStack renderItemstack = W_Reflection.getItemRenderer_ItemToRender();
                    if (renderItemstack == null || itemStack.getItem() == renderItemstack.getItem()) {
                        W_Reflection.setItemRenderer_ItemToRender(player.inventory.getCurrentItem());
                    }
                }
            }

        }
    }
}
