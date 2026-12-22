package com.arcanegrimoires.client.model;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.Entity;

public class HourglassModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ArcaneGrimoires.id("hourglass"), "main");
	private final ModelPart hourglass;
    public final ModelPart glass_chamber;
	public final ModelPart sand_top;
	public final ModelPart sand_stream;
	public final ModelPart sand_bot;

	public HourglassModel(ModelPart root) {
		this.hourglass = root.getChild("hourglass");
        this.glass_chamber = hourglass.getChild("glass_chamber");
		this.sand_top = this.hourglass.getChild("sand_top");
		this.sand_stream = this.hourglass.getChild("sand_stream");
		this.sand_bot = this.hourglass.getChild("sand_bot");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition hourglass = partdefinition.addOrReplaceChild("hourglass", CubeListBuilder.create().texOffs(0, 0).addBox(-8.0F, -2.0F, -8.0F, 16.0F, 2.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(64, 0).addBox(-7.0F, -4.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 36).addBox(-8.0F, -34.0F, -8.0F, 16.0F, 2.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(64, 32).addBox(-7.0F, -32.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(60, 107).addBox(-0.5F, -30.0F, -8.5F, 1.0F, 26.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(52, 77).addBox(-1.0F, -18.5F, -9.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(64, 107).addBox(-9.0F, -30.0F, -0.5F, 1.0F, 26.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(40, 90).addBox(-9.5F, -18.5F, -1.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(68, 107).addBox(0.0F, -30.0F, 7.5F, 1.0F, 26.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(80, 95).addBox(-0.5F, -18.5F, 7.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		, PartPose.offset(0.0F, 24.0F, 0.0F));
        hourglass.addOrReplaceChild("glass_chamber", CubeListBuilder.create().texOffs(92, 82).addBox(-5.0F, -6.0F, -5.0F, 10.0F, 2.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(64, 64).addBox(-6.5F, -11.0F, -6.5F, 13.0F, 5.0F, 13.0F, new CubeDeformation(0.0F))
		.texOffs(52, 82).addBox(-5.0F, -14.0F, -5.0F, 10.0F, 3.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(100, 106).addBox(-3.0F, -16.0F, -3.0F, 6.0F, 2.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(52, 72).addBox(-1.5F, -18.0F, -1.5F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(36, 107).addBox(-3.0F, -20.0F, -3.0F, 6.0F, 2.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(0, 90).addBox(-5.0F, -23.0F, -5.0F, 10.0F, 3.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(0, 72).addBox(-6.5F, -28.0F, -6.5F, 13.0F, 5.0F, 13.0F, new CubeDeformation(0.0F))
		.texOffs(92, 94).addBox(-5.0F, -30.0F, -5.0F, 10.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.ZERO);

		PartDefinition top_step_b_r1 = hourglass.addOrReplaceChild("top_step_b_r1", CubeListBuilder.create().texOffs(64, 48).addBox(-7.0F, -1.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 54).addBox(-8.0F, -3.0F, -8.0F, 16.0F, 2.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(64, 16).addBox(-7.0F, 27.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 18).addBox(-8.0F, 29.0F, -8.0F, 16.0F, 2.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -31.0F, 0.0F, 0.0F, -0.7854F, 0.0F));

		PartDefinition sand_top = hourglass.addOrReplaceChild("sand_top", CubeListBuilder.create().texOffs(40, 95).addBox(-4.5F, -8.0F, -4.5F, 9.0F, 3.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(100, 114).addBox(-2.5F, -5.0F, -2.5F, 5.0F, 3.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -17.0F, 0.0F));

		PartDefinition sand_stream = hourglass.addOrReplaceChild("sand_stream", CubeListBuilder.create().texOffs(76, 95).addBox(-0.5F, -13.0F, -0.5F, 1.0F, 10.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -4.0F, 0.0F));

		PartDefinition sand_bot = hourglass.addOrReplaceChild("sand_bot", CubeListBuilder.create().texOffs(0, 103).addBox(-4.5F, 10.0F, -4.5F, 9.0F, 3.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(76, 106).addBox(-3.0F, 7.0F, -3.0F, 6.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -17.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 256, 256);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        glass_chamber.visible=false;
        hourglass.render(poseStack,vertexConsumer,packedLight,packedOverlay,color);
        glass_chamber.visible=true;
        poseStack.pushPose();
        hourglass.translateAndRotate(poseStack);
        int glassColor=(Math.round((color>>>24)*.46F)<<24)|(color&0xFFFFFF);
        glass_chamber.render(poseStack,vertexConsumer,packedLight,packedOverlay,glassColor);
        poseStack.popPose();
	}
}