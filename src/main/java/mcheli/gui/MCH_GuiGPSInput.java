package mcheli.gui;

import mcheli.MCH_I18n;
import mcheli.MCH_MOD;
import mcheli.network.packets.PacketUseWeapon;
import mcheli.weapon.MCH_MopFuseSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.input.Keyboard;

public class MCH_GuiGPSInput extends GuiScreen {
    private final EntityPlayer player;
    private GuiTextField depthField;
    private GuiTextField heightField;
    private GuiButton enabledButton;
    private GuiButton saveButton;
    private boolean enabled;
    private boolean edited;
    private String message = "";

    public MCH_GuiGPSInput(EntityPlayer player) {
        this.player = player;
    }

    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int x = width / 2;
        int y = height / 2;
        buttonList.clear();
        enabledButton = new GuiButton(3, x - 150, y - 58, 300, 20, "");
        buttonList.add(enabledButton);
        saveButton = new GuiButton(1, x - 150, y + 74, 146, 20, MCH_I18n.format("gui.done"));
        buttonList.add(saveButton);
        buttonList.add(new GuiButton(2, x + 4, y + 74, 146, 20, MCH_I18n.format("gui.cancel")));
        depthField = new GuiTextField(fontRendererObj, x + 75, y - 27, 75, 20);
        heightField = new GuiTextField(fontRendererObj, x + 75, y + 1, 75, 20);
        depthField.setMaxStringLength(3);
        heightField.setMaxStringLength(3);
        loadSettings();
        depthField.setFocused(true);
        MCH_MOD.getPacketHandler().sendToServer(PacketUseWeapon.mopFuseSettings(null));
    }

    private void loadSettings() {
        MCH_MopFuseSettings settings = MCH_MopFuseSettings.get(player);
        enabled = settings.enabled;
        depthField.setText(Integer.toString(settings.depth));
        heightField.setText(Integer.toString(settings.height));
        updateButton();
    }

    private void updateButton() {
        enabledButton.displayString = MCH_I18n.format("gui.mcheli.mop.enabled") + " "
            + MCH_I18n.format(enabled ? "gui.mcheli.key.key_on" : "gui.mcheli.key.key_off");
    }

    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    public void updateScreen() {
        depthField.updateCursorCounter();
        heightField.updateCursorCounter();
        if (!edited) loadSettings();
        boolean available = MCH_MopFuseSettings.canConfigure(player);
        saveButton.enabled = available;
        enabledButton.enabled = available;
    }

    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        if (button.id == 2) mc.thePlayer.closeScreen();
        if (button.id == 1) applySettings();
        if (button.id == 3) {
            edited = true;
            enabled = !enabled;
            updateButton();
        }
    }

    protected void keyTyped(char c, int code) {
        if (code == 1) {
            mc.thePlayer.closeScreen();
        } else if (code == 15) {
            boolean depthFocused = depthField.isFocused();
            depthField.setFocused(!depthFocused);
            heightField.setFocused(depthFocused);
        } else if (code == 28 || code == 156) {
            if (saveButton.enabled) applySettings();
        } else {
            boolean changedDepth = depthField.textboxKeyTyped(c, code);
            boolean changedHeight = heightField.textboxKeyTyped(c, code);
            edited |= changedDepth || changedHeight;
        }
    }

    protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        depthField.mouseClicked(x, y, button);
        heightField.mouseClicked(x, y, button);
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int x = width / 2;
        int y = height / 2;
        drawCenteredString(fontRendererObj, MCH_I18n.format("gui.mcheli.mop.title"), x, y - 80, 0xFFFFFF);
        drawString(fontRendererObj, MCH_I18n.format(enabled ? "gui.mcheli.mop.depth"
            : "gui.mcheli.mop.detonation_depth"), x - 150, y - 21, 0xFFFFFF);
        drawString(fontRendererObj, MCH_I18n.format("gui.mcheli.mop.height"), x - 150, y + 7, 0xFFFFFF);
        depthField.drawTextBox();
        heightField.drawTextBox();
        drawCenteredString(fontRendererObj, MCH_I18n.format("gui.mcheli.mop.reference"), x, y + 34, 0xAAAAAA);
        drawCenteredString(fontRendererObj, MCH_I18n.format("gui.mcheli.mop.safety"), x, y + 48, 0xAAAAAA);
        String status = MCH_MopFuseSettings.canConfigure(player) ? message : MCH_I18n.format("gui.mcheli.mop.select");
        drawCenteredString(fontRendererObj, status, x, y + 102, 0xFF5555);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void applySettings() {
        try {
            int depth = Integer.parseInt(depthField.getText().trim());
            int cavityHeight = Integer.parseInt(heightField.getText().trim());
            if (!MCH_MopFuseSettings.isValid(depth, cavityHeight)) throw new NumberFormatException();
            MCH_MOD.getPacketHandler().sendToServer(PacketUseWeapon.mopFuseSettings(
                new MCH_MopFuseSettings(enabled, depth, cavityHeight)));
            mc.thePlayer.closeScreen();
        } catch (NumberFormatException invalid) {
            message = MCH_I18n.format("gui.mcheli.mop.invalid");
        }
    }
}
