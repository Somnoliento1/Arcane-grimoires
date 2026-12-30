package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.MalakorLoot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

final class MalakorGauntletLayer extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation MODEL=ArcaneGrimoires.id("geo/malakor.geo.json");
    private static final ResourceLocation SKIN=ArcaneGrimoires.id("textures/entity/malakor.png");

    private MalakorGauntletLayer(PlayerRenderer player){super(player);}
    static void register(){
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type,renderer,helper,ctx)->{
            if(renderer instanceof PlayerRenderer player) helper.register(new MalakorGauntletLayer(player));
        });
    }
    @Override public void render(PoseStack stack,MultiBufferSource buffers,int light,AbstractClientPlayer player,
            float swing,float amount,float partial,float age,float yaw,float pitch){
        if(!player.getOffhandItem().is(MalakorLoot.GAUNTLET) || player.isInvisible() || player.isSpectator()) return;
        var model=GeckoLibCache.getBakedModels().get(MODEL);
        if(model==null) return;
        var hand=model.getBone("right_titan").orElse(null);
        if(hand==null) return;
        stack.pushPose();
        getParentModel().body.translateAndRotate(stack);
        stack.translate(-.68,-.025+.052*Math.sin(age*.105),.44);
        stack.scale(-.47f,-.47f,.47f);
        stack.mulPose(Axis.XP.rotationDegrees(-28+4*(float)Math.sin(age*.105)));
        stack.mulPose(Axis.ZP.rotationDegrees(-14));
        RenderUtil.translateAwayFromPivotPoint(stack,hand);
        draw(hand,stack,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)));
        stack.popPose();
    }

    // Use baked cubes only. Never read or mutate the live boss animation.
    private static void draw(GeoBone bone,PoseStack stack,VertexConsumer out){
        for(var cube:bone.getCubes()){
            stack.pushPose();
            RenderUtil.translateToPivotPoint(stack,cube);
            RenderUtil.rotateMatrixAroundCube(stack,cube);
            RenderUtil.translateAwayFromPivotPoint(stack,cube);
            for(var quad:cube.quads()){
                if(quad==null) continue;
                var normal=quad.normal();
                for(var v:quad.vertices()){
                    var pos=v.position();
                    out.addVertex(stack.last(),pos.x,pos.y,pos.z).setColor(-1).setUv(v.texU(),v.texV())
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(stack.last(),normal.x,normal.y,normal.z);
                }
            }
            stack.popPose();
        }
        for(var child:bone.getChildBones()) draw(child,stack,out);
    }
}
