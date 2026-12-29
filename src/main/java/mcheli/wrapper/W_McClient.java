/*
 * Decompiled with CFR 0_123.
 *
 * Could not load the following classes:
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.audio.ISound
 *  net.minecraft.client.audio.SoundHandler
 *  net.minecraft.client.renderer.texture.TextureManager
 *  net.minecraft.entity.Entity
 *  net.minecraft.entity.EntityLivingBase
 *  net.minecraft.util.ResourceLocation
 */
package mcheli.wrapper;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

public class W_McClient {

    public static void DEF_playSoundFX(String name, float volume, float pitch) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new W_Sound(new ResourceLocation(name), volume, pitch));
    }

    public static void MOD_playSoundFX(String name, float volume, float pitch) {
        W_McClient.DEF_playSoundFX(W_MOD.DOMAIN + ":" + name, volume, pitch);
    }

    public static void playMountedGunSound(String name, float volume, float pitch) {
        // The optional stereo mix stays centered in OpenAL. The world event remains positional mono.
        String local = name + "_local";
        boolean hasLocal = Minecraft.getMinecraft().getSoundHandler().getSound(new ResourceLocation(local)) != null;
        DEF_playSoundFX(hasLocal ? local : name, volume, pitch);
    }

    public static void addSound(String name) {
        Minecraft mc = Minecraft.getMinecraft();
    }

    public static void DEF_bindTexture(String tex) {
        Minecraft.getMinecraft().renderEngine.bindTexture(new ResourceLocation(tex));
    }

    public static void MOD_bindTexture(String tex) {
        Minecraft.getMinecraft().renderEngine.bindTexture(new ResourceLocation(W_MOD.DOMAIN, tex));
    }

    public static boolean isGamePaused() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.isGamePaused();
    }

    public static Entity getRenderEntity() {
        return Minecraft.getMinecraft().renderViewEntity;
    }

    public static void setRenderEntity(EntityLivingBase entity) {
        Minecraft.getMinecraft().renderViewEntity = entity;
    }
}

