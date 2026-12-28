package mcheli.weapon;

import net.minecraftforge.client.model.IModelCustom;
import net.minecraft.util.ResourceLocation;
import mcheli.wrapper.W_MOD;

public class MCH_BulletModel {

    public final String name;
    public final IModelCustom model;
    final ResourceLocation texture;


    public MCH_BulletModel(String n, IModelCustom m) {
        this.name = n;
        this.texture = new ResourceLocation(W_MOD.DOMAIN, "textures/bullets/" + n + ".png");
        this.model = m;
    }
}
