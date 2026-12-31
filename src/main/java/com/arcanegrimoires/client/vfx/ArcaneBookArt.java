package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.client.model.GrimoireModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Unified model used by the codex, ritual, and the player's carry layer. */
public final class ArcaneBookArt {
    private static GrimoireModel<Entity> model;
    private static EntityModelSet modelSet;
    private ArcaneBookArt() {}

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(GrimoireModel.LAYER_LOCATION,GrimoireModel::createBodyLayer);
    }

    public static void centered(PoseStack stack,MultiBufferSource buffers,AbstractGrimoire book,float opening,float page,
                                float age,float alpha,int light) {
        centered(stack,buffers,book,opening,page,age,alpha,light,0);
    }

    static void centered(PoseStack stack,MultiBufferSource buffers,AbstractGrimoire book,float opening,float page,
                         float age,float alpha,int light,float summon) {
        var root=Minecraft.getInstance().getEntityModels();
        if(model==null||root!=modelSet){
            modelSet=root;model=new GrimoireModel<>(root.bakeLayer(GrimoireModel.LAYER_LOCATION));
        }
        var theme=GrimoireVisualTheme.of(book);
        model.pose(opening,page);
        stack.pushPose();
        stack.translate(0,-1,0); // center the original 24px root about the book's middle
        int color=(Math.round(Mth.clamp(alpha,0,1)*255)<<24)|0xFFFFFF;
        model.renderToBuffer(stack,buffers.getBuffer(RenderType.entityTranslucent(theme.texture())),light,OverlayTexture.NO_OVERLAY,color);
        float pulse=Mth.lerp(summon,.70F+.30F*Mth.sin(age*.13F),1F);
        int glow=(Math.round(Mth.clamp(alpha*pulse,0,1)*255)<<24)|0xFFFFFF;
        model.renderToBuffer(stack,buffers.getBuffer(RenderType.entityTranslucentEmissive(theme.glow())),LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,glow);
        stack.popPose();
    }

    // Legacy callers supply degrees; retain the ritual's scale and reveal.
    public static void render(PoseStack stack,MultiBufferSource buffers,AbstractGrimoire book,float age,float page,float opening,float alpha) {
        stack.pushPose();
        stack.scale(.61F,.61F,.61F);
        centered(stack,buffers,book,Mth.clamp(opening/150F,0,1),Mth.sin(page*Mth.TWO_PI),age,alpha,LightTexture.FULL_BRIGHT);
        stack.popPose();
    }

    public static void preview(GuiGraphics graphics,AbstractGrimoire book,int x,int y,float size,float age) {
        graphics.flush();
        var stack=graphics.pose();
        stack.pushPose();
        stack.translate(x,y+Math.sin(age*.08)*2,90);
        stack.scale(size*.83F,size*.83F,size*.83F);
        stack.mulPose(Axis.YP.rotationDegrees(20+Mth.sin(age*.055F)*28));
        stack.mulPose(Axis.XP.rotationDegrees(-12));
        centered(stack,graphics.bufferSource(),book,.85F,Mth.sin(age*.06F),age,1,LightTexture.FULL_BRIGHT);
        graphics.flush();
        stack.popPose();
    }
}

