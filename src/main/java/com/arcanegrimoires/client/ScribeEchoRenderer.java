package com.arcanegrimoires.client;

import com.arcanegrimoires.client.vfx.ScribeBooks;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/** A loose grimoire, or an image of the scribe: her own body somewhere else, with one grimoire less. */
final class ScribeEchoRenderer extends EntityRenderer<ScribeEchoEntity> {
    ScribeEchoRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public void render(ScribeEchoEntity echo, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        var scribe = echo.owner();
        if (scribe == null || echo.isInvisible()) { return; }
        shadowRadius = echo.image() ? .5F : .3F;
        if (!echo.image()) { ScribeBooks.loose(echo, scribe, partial, stack, buffers, light); return; }
        ScribeBooks.as(echo, scribe, partial, () -> entityRenderDispatcher.getRenderer(scribe).render(scribe, yaw, partial, stack, buffers, light));
    }

    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(ScribeEchoEntity echo) { return TextureAtlas.LOCATION_BLOCKS; }
}
