package ru.godmod.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.godmod.GodEntity;
import ru.godmod.GodMod;

public class GodRenderer extends MobRenderer<GodEntity, PlayerModel<GodEntity>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GodMod.MODID, "textures/entity/god.png");

    public GodRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER), false), 0.5F);
    }
    @Override public ResourceLocation getTextureLocation(GodEntity entity) { return TEXTURE; }
}
