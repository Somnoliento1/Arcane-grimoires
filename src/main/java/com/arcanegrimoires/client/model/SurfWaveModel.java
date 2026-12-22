package com.arcanegrimoires.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

public class SurfWaveModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "surf_wave"), "main");
	private final ModelPart wave;
	public final ModelPart curl;
    private final ModelPart[] waterParts;

	public SurfWaveModel(ModelPart root) {
		this.wave = root.getChild("wave");
		this.curl = this.wave.getChild("curl");
        waterParts = new ModelPart[]{curl.getChild("inner_curve_high_r1"),curl.getChild("inner_curve_low_r1"),
            curl.getChild("wing_curve_r_r1"),curl.getChild("wing_curve_l_r1"),curl.getChild("curl_lip_r1"),
            curl.getChild("crest_wall_r1"),curl.getChild("swell_mid_r1")};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition wave = partdefinition.addOrReplaceChild("wave", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition curl = wave.addOrReplaceChild("curl", CubeListBuilder.create().texOffs(0, 0).addBox(-12.0F, 1.0F, -6.0F, 24.0F, 2.0F, 20.0F, new CubeDeformation(0.0F))
		.texOffs(0, 62).addBox(-10.0F, 2.0F, 10.0F, 20.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(0, 50).addBox(-12.0F, -2.0F, 0.0F, 24.0F, 3.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(0, 36).addBox(-12.0F, -4.0F, -8.0F, 24.0F, 5.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -3.0F, 0.0F));

		PartDefinition foam_tooth_3_r1 = curl.addOrReplaceChild("foam_tooth_3_r1", CubeListBuilder.create().texOffs(32, 78).addBox(-3.0F, -1.0F, -1.0F, 4.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.0F, -3.0F, -13.0F, -2.0944F, 0.0F, 0.0F));

		PartDefinition foam_tooth_2_r1 = curl.addOrReplaceChild("foam_tooth_2_r1", CubeListBuilder.create().texOffs(72, 30).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -5.0F, -13.0F, -1.9199F, 0.0F, 0.0F));

		PartDefinition foam_tooth_1_r1 = curl.addOrReplaceChild("foam_tooth_1_r1", CubeListBuilder.create().texOffs(78, 79).addBox(-3.0F, -1.0F, -1.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0F, -4.0F, -13.0F, -2.0071F, 0.0F, 0.0F));

		PartDefinition inner_curve_high_r1 = curl.addOrReplaceChild("inner_curve_high_r1", CubeListBuilder.create().texOffs(66, 52).addBox(-19.0F, -3.0F, -1.0F, 20.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.0F, -4.0F, -8.0F, -0.6981F, 0.0F, 0.0F));

		PartDefinition inner_curve_low_r1 = curl.addOrReplaceChild("inner_curve_low_r1", CubeListBuilder.create().texOffs(66, 45).addBox(-21.0F, -5.0F, -1.0F, 22.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, 1.0F, -8.0F, 0.7854F, 0.0F, 0.0F));

		PartDefinition wing_foam_r_r1 = curl.addOrReplaceChild("wing_foam_r_r1", CubeListBuilder.create().texOffs(78, 71).addBox(-4.0F, -2.0F, -1.0F, 5.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(14.0F, -2.0F, -8.0F, -0.7854F, -0.384F, 0.0F));

		PartDefinition wing_foam_l_r1 = curl.addOrReplaceChild("wing_foam_l_r1", CubeListBuilder.create().texOffs(72, 22).addBox(-4.0F, -2.0F, -1.0F, 5.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-11.0F, -2.0F, -8.0F, -0.7854F, 0.384F, 0.0F));

		PartDefinition wing_curve_r_r1 = curl.addOrReplaceChild("wing_curve_r_r1", CubeListBuilder.create().texOffs(0, 78).addBox(-5.0F, -5.0F, -1.0F, 6.0F, 5.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(16.0F, 2.0F, -5.0F, -0.2094F, -0.3142F, 0.0F));

		PartDefinition wing_curve_l_r1 = curl.addOrReplaceChild("wing_curve_l_r1", CubeListBuilder.create().texOffs(46, 71).addBox(-5.0F, -5.0F, -1.0F, 6.0F, 5.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-12.0F, 2.0F, -5.0F, -0.2094F, 0.3142F, 0.0F));

		PartDefinition foam_edge_r1 = curl.addOrReplaceChild("foam_edge_r1", CubeListBuilder.create().texOffs(0, 71).addBox(-17.0F, -2.0F, -1.0F, 18.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.0F, -5.0F, -12.0F, -1.9199F, 0.0F, 0.0F));

		PartDefinition curl_lip_r1 = curl.addOrReplaceChild("curl_lip_r1", CubeListBuilder.create().texOffs(56, 62).addBox(-19.0F, -3.0F, -1.0F, 20.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.0F, -6.0F, -11.0F, -1.1345F, 0.0F, 0.0F));

		PartDefinition crest_wall_r1 = curl.addOrReplaceChild("crest_wall_r1", CubeListBuilder.create().texOffs(66, 36).addBox(-21.0F, -6.0F, -1.0F, 22.0F, 6.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, -1.0F, -7.0F, -0.3491F, 0.0F, 0.0F));

		PartDefinition swell_mid_r1 = curl.addOrReplaceChild("swell_mid_r1", CubeListBuilder.create().texOffs(0, 22).addBox(-23.0F, -2.0F, -1.0F, 24.0F, 2.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(11.0F, 1.0F, -5.0F, 0.3403F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) { curl.zRot = limbSwing; curl.xRot = limbSwingAmount; }

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		wave.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
    public void renderFoam(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        curl.skipDraw=true;
        for (ModelPart part : waterParts) part.visible=false;
        try { wave.render(stack,vertices,light,overlay,color); }
        finally { curl.skipDraw=false; for (ModelPart part : waterParts) part.visible=true; }
    }
}



