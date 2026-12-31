package com.hollowmanor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class LongManRenderer extends MobRenderer<LongMan, LongManModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(HollowManor.MODID, "textures/entity/long_man.png");
    private static final ResourceLocation EYES = new ResourceLocation(HollowManor.MODID, "textures/entity/long_man_eyes.png");

    public LongManRenderer(EntityRendererProvider.Context context) {
        super(context, new LongManModel(context.bakeLayer(LongManModel.LAYER)), 0.7F);
        this.addLayer(new GlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(LongMan entity) {
        return TEXTURE;
    }

    /** Two pale burning eyes that glow in the dark. */
    private static class GlowLayer extends RenderLayer<LongMan, LongManModel> {
        GlowLayer(RenderLayerParent<LongMan, LongManModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffer, int light, LongMan e, float a, float b,
                           float c, float d, float f, float g) {
            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(EYES));
            getParentModel().renderToBuffer(pose, vc, 0xF000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
