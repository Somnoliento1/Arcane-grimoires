package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;

final class CocoonView {
    private static final RenderType SKIN = RenderType.entityCutoutNoCull(
            ArcaneGrimoires.id("textures/entity/regenerative_cocoon.png"));
    private static final ModelPart HUSK = husk();
    private static final ModelPart SHOOT = bake(CubeListBuilder.create()
            .texOffs(0,24).addBox(-1,34,1,4,2,3)
            .texOffs(2,24).addBox(0,36,2,3,1,2)
            .texOffs(0,24).addBox(-2,33,4,5,2,2));
    private static final ModelPart SAP = bake(CubeListBuilder.create()
            .texOffs(16,24).addBox(-1,5,5.8F,2,6,1)
            .texOffs(16,24).addBox(0,11,6.8F,2,6,1)
            .texOffs(16,24).addBox(1,17,6.8F,2,6,1)
            .texOffs(16,24).addBox(0,23,5.8F,2,5,1)
            .texOffs(16,24).addBox(2,11,11.15F,1,5,1)
            .texOffs(16,24).addBox(1,16,11.15F,2,3,1)
            .texOffs(16,24).addBox(0,19,11.15F,1,5,1)
            .texOffs(16,24).addBox(-1,24,10.15F,1,3,1));

    private ThornWoodSpecies.Blend palette;

    private static ModelPart bake(CubeListBuilder cubes) {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("petal", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh,32,32).bakeRoot().getChild("petal");
    }

    private static ModelPart husk() {
        var b = CubeListBuilder.create();
        // Each quarter owns one corner. Four quarter turns close every horizontal section.
        int[] radii = {10,11,12,11,9,7,4};
        int[] levels = {0,5,10,23,28,31,33,35};
        for (int i=0;i<radii.length;i++) {
            int r=radii[i], h=levels[i+1]-levels[i];
            if (r==4) b.texOffs(0,0).addBox(0,levels[i],0,4,h,4);
            else {
                int w=r-2;
                b.texOffs(0,1).addBox(4-r,levels[i],r-4,w,h,4);
                b.texOffs(2,6).addBox(2,levels[i],r-4,w,h,4);
            }
        }
        // Two staggered buttress roots weave across the seams between plates.
        for (int i=0;i<7;i++) {
            int x = new int[]{-3,-1,2,4,3,0,-2}[i];
            int z = new int[]{9,10,11,11,11,10,8}[i];
            b.texOffs(4,2).addBox(x,i*4,z,4,5,3);
            b.texOffs(8,7).addBox(2-x,i*4,z+.1F,3,4,2);
        }
        b.texOffs(0,0).addBox(-2,0,11,4,2,4);
        return bake(b);
    }

    void render(PoseStack stack, MultiBufferSource buffers, Entity caster, float age, float partial) {
        if (age<0 || age>=68) return;
        var feet=caster.getPosition(partial);
        if (palette==null) palette=ThornWoodSpecies.detectBlend(caster.level(),feet);
        float close=ease(age/6), open=ease((age-60)/8);
        float beat=age<7 ? 0 : Math.max(0,1-Math.abs(age-Math.round(age/10)*10)/3);
        float pulse=1+.035F*beat;
        int light=LevelRenderer.getLightColor(caster.level(),caster.blockPosition().above());
        int sap=net.minecraft.util.FastColor.ARGB32.lerp(beat,0xFF68C98B,0xFFFFFFFF);
        var out=buffers.getBuffer(SKIN);
        stack.pushPose();
        stack.translate(feet.x,feet.y,feet.z);
        stack.scale(pulse,Math.max(.001F,close*(1-open)),pulse);
        for (int i=0;i<4;i++) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(i*90));
            stack.translate(0,0,.42*(1-close)+.65*open);
            int tint=IronwoodLayer.tint(palette.at(i<2?-1:1).species());
            HUSK.render(stack,out,light,OverlayTexture.NO_OVERLAY,tint);
            SHOOT.render(stack,out,light,OverlayTexture.NO_OVERLAY);
            SAP.render(stack,out,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,sap);
            stack.popPose();
        }
        stack.popPose();
    }

    private static float ease(float t) {
        t=Math.clamp(t,0F,1F);
        return t*t*(3-2*t);
    }
}
