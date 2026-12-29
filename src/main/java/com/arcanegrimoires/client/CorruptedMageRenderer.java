package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.magic.CorruptedMageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

final class CorruptedMageRenderer extends GeoEntityRenderer<CorruptedMageEntity> {
    private static final int ABYSS = 0x194979, GOLD = 0xDABA62, TURQUOISE = 0x47E4E4;

    CorruptedMageRenderer(EntityRendererProvider.Context context) {
        super(context,new Model());
        withScale(1.10F);
        shadowRadius=.33F;
    }

    /** Color only the exported cover and fittings, preserving the exact texture UVs and pages. */
    @Override
    public void renderCubesOfBone(PoseStack stack, GeoBone bone, VertexConsumer vertices,int light,int overlay,int color) {
        String name=bone.getName();
        if(!name.equals("cover-front")&&!name.equals("cover-back")&&!name.equals("grimoire2")) {
            super.renderCubesOfBone(stack,bone,vertices,light,overlay,color);
            return;
        }
        if(bone.isHidden())return;
        var cubes=bone.getCubes();
        for(int i=0;i<cubes.size();i++){
            int tint=i==0?ABYSS:name.equals("cover-front")&&i==6?TURQUOISE:GOLD;
            stack.pushPose();
            renderCube(stack,cubes.get(i),vertices,light,overlay,(color&0xFF000000)|tint);
            stack.popPose();
        }
    }

    private static final class Model extends GeoModel<CorruptedMageEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("root").torso("torso", .4F, .65F).head("head", .5F)
                .stump("right-leg").stump("left-leg")
                .arm("right-arm2", "right-forearm", 5, true).arm("left-arm", "left-forearm", 5, true);
        private static final ResourceLocation GEO=ArcaneGrimoires.id("geo/mago_corrupto.geo.json");
        private static final ResourceLocation TEXTURE=ArcaneGrimoires.id("textures/entity/mago_corrupto.png");
        private static final ResourceLocation ANIM=ArcaneGrimoires.id("animations/mago_corrupto.animation.json");
        @Override public ResourceLocation getModelResource(CorruptedMageEntity mage){return GEO;}
        @Override public ResourceLocation getTextureResource(CorruptedMageEntity mage){return TEXTURE;}
        @Override public ResourceLocation getAnimationResource(CorruptedMageEntity mage){return ANIM;}

        @Override
        public void setCustomAnimations(CorruptedMageEntity mage,long id,AnimationState<CorruptedMageEntity> state){
            super.setCustomAnimations(mage,id,state);
            WEIGHT.apply(mage,this,state.getPartialTick());
            getBone("grimoire2").ifPresent(bone->{
                boolean hidden=!mage.isAlive()||mage.bookPhase()==CorruptedMageEntity.BookPhase.CLOSED;
                if(hidden)bone.updateScale(0,0,0);
                else if(mage.bookPhase()==CorruptedMageEntity.BookPhase.OPEN)bone.updateScale(1,1,1);
                bone.setHidden(hidden);
                bone.setChildrenHidden(hidden);
            });
        }
    }
}
