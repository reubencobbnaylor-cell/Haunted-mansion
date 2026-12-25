package com.hollowmanor;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class LongManRenderer extends MobRenderer<LongMan, LongManModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(HollowManor.MODID, "textures/entity/long_man.png");

    public LongManRenderer(EntityRendererProvider.Context context) {
        super(context, new LongManModel(context.bakeLayer(LongManModel.LAYER)), 0.7F);
    }

    @Override
    public ResourceLocation getTextureLocation(LongMan entity) {
        return TEXTURE;
    }
}
