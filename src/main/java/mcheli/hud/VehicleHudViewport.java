package mcheli.hud;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/** Shared drawing coordinates for the vehicle HUD and separately rendered panels. */
@SideOnly(Side.CLIENT)
public final class VehicleHudViewport {
    public final double width;
    public final double height;
    public final int layoutWidth;
    public final int layoutHeight;
    public final double pixelsPerUnit;
    public final double guiUnitsPerUnit;

    public VehicleHudViewport(int displayWidth, int displayHeight, int guiScale) {
        // 720p, 1080p and 1440p use 2, 3 and 4 physical pixels per unit respectively.
        // Keep at least a 4:3 layout available in narrower windows.
        displayWidth = Math.max(1, displayWidth);
        displayHeight = Math.max(1, displayHeight);
        pixelsPerUnit = Math.min(displayWidth / 480.0D, displayHeight / 360.0D);
        width = Math.max(480.0D, 360.0D * displayWidth / displayHeight);
        height = Math.max(360.0D, 480.0D * displayHeight / displayWidth);
        layoutWidth = (int) Math.ceil(width);
        layoutHeight = (int) Math.ceil(height);
        guiUnitsPerUnit = pixelsPerUnit / guiScale;
    }

    public void applyScale() {
        GL11.glScaled(guiUnitsPerUnit, guiUnitsPerUnit, 1.0D);
    }
}
