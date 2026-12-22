package com.arcanegrimoires.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

// Made with Blockbench 5.2.4
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class AbyssalVortexModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "abyssal_vortex"), "main");
	private final ModelPart vortex;
	public final ModelPart tier_1;
	public final ModelPart tier_2;
	public final ModelPart tier_3;
	public final ModelPart tier_4;

	public AbyssalVortexModel(ModelPart root) {
		this.vortex = root.getChild("vortex");
		this.tier_1 = this.vortex.getChild("tier_1");
		this.tier_2 = this.vortex.getChild("tier_2");
		this.tier_3 = this.vortex.getChild("tier_3");
		this.tier_4 = this.vortex.getChild("tier_4");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition vortex = partdefinition.addOrReplaceChild("vortex", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition tier_1 = vortex.addOrReplaceChild("tier_1", CubeListBuilder.create().texOffs(44, 77).addBox(-4.0F, -2.0F, -4.0F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -3.0F, 0.0F));

		PartDefinition placa_oeste1_r1 = tier_1.addOrReplaceChild("placa_oeste1_r1", CubeListBuilder.create().texOffs(26, 74).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, 3.0F, -3.0F, 0.0F, 0.0F, -0.1745F));

		PartDefinition placa_sur1_r1 = tier_1.addOrReplaceChild("placa_sur1_r1", CubeListBuilder.create().texOffs(78, 70).addBox(-7.0F, -5.0F, -1.0F, 8.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, 3.0F, 4.0F, 0.1745F, 0.0F, 0.0F));

		PartDefinition placa_norte1_r1 = tier_1.addOrReplaceChild("placa_norte1_r1", CubeListBuilder.create().texOffs(62, 77).addBox(-7.0F, -5.0F, -1.0F, 8.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, 3.0F, -3.0F, -0.1745F, 0.0F, 0.0F));

		PartDefinition tier_2 = vortex.addOrReplaceChild("tier_2", CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, -8.0F, 0.0F, 0.0F, -0.384F, 0.0F));

		PartDefinition placa_este2_r1 = tier_2.addOrReplaceChild("placa_este2_r1", CubeListBuilder.create().texOffs(26, 56).addBox(0.0F, -6.0F, -1.0F, 1.0F, 6.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.0F, 3.0F, -5.0F, 0.0F, 0.0F, 0.2618F));

		PartDefinition placa_oeste2_r1 = tier_2.addOrReplaceChild("placa_oeste2_r1", CubeListBuilder.create().texOffs(0, 54).addBox(0.0F, -6.0F, -1.0F, 1.0F, 6.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, 3.0F, -5.0F, 0.0F, 0.0F, 0.2618F));

		PartDefinition placa_sur2_r1 = tier_2.addOrReplaceChild("placa_sur2_r1", CubeListBuilder.create().texOffs(0, 72).addBox(-11.0F, -6.0F, -1.0F, 12.0F, 6.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, 3.0F, 6.0F, 0.2618F, 0.0F, 0.0F));

		PartDefinition placa_norte2_r1 = tier_2.addOrReplaceChild("placa_norte2_r1", CubeListBuilder.create().texOffs(52, 70).addBox(-11.0F, -6.0F, -1.0F, 12.0F, 6.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, 3.0F, -5.0F, 0.2618F, 0.0F, 0.0F));

		PartDefinition tier_3 = vortex.addOrReplaceChild("tier_3", CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, -14.0F, 0.0F, 0.0F, -0.7854F, 0.0F));

		PartDefinition placa_este3_r1 = tier_3.addOrReplaceChild("placa_este3_r1", CubeListBuilder.create().texOffs(46, 22).addBox(0.0F, -6.0F, -1.0F, 1.0F, 6.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.0F, 3.0F, -7.0F, 0.0F, 0.0F, 0.3491F));

		PartDefinition placa_oeste3_r1 = tier_3.addOrReplaceChild("placa_oeste3_r1", CubeListBuilder.create().texOffs(46, 0).addBox(0.0F, -6.0F, -1.0F, 1.0F, 6.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0F, 3.0F, -7.0F, 0.0F, 0.0F, -0.3491F));

		PartDefinition placa_sur3_r1 = tier_3.addOrReplaceChild("placa_sur3_r1", CubeListBuilder.create().texOffs(52, 63).addBox(-15.0F, -6.0F, -1.0F, 16.0F, 6.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0F, 3.0F, 8.0F, 0.3491F, 0.0F, 0.0F));

		PartDefinition placa_norte3_r1 = tier_3.addOrReplaceChild("placa_norte3_r1", CubeListBuilder.create().texOffs(52, 56).addBox(-15.0F, -6.0F, -1.0F, 16.0F, 6.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0F, 3.0F, -7.0F, -0.3491F, 0.0F, 0.0F));

		PartDefinition tier_4 = vortex.addOrReplaceChild("tier_4", CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, -20.0F, 0.0F, 0.0F, -1.1694F, 0.0F));

		PartDefinition placa_este4_r1 = tier_4.addOrReplaceChild("placa_este4_r1", CubeListBuilder.create().texOffs(0, 27).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 22.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-11.0F, 3.0F, -10.0F, 0.0F, 0.0F, 0.4363F));

		PartDefinition placa_oeste4_r1 = tier_4.addOrReplaceChild("placa_oeste4_r1", CubeListBuilder.create().texOffs(0, 0).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 22.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, 3.0F, -10.0F, 0.0F, 0.0F, -0.4363F));

		PartDefinition placa_sur4_r1 = tier_4.addOrReplaceChild("placa_sur4_r1", CubeListBuilder.create().texOffs(46, 50).addBox(-21.0F, -5.0F, -1.0F, 22.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, 3.0F, 11.0F, 0.4363F, 0.0F, 0.0F));

		PartDefinition placa_norte4_r1 = tier_4.addOrReplaceChild("placa_norte4_r1", CubeListBuilder.create().texOffs(46, 44).addBox(-21.0F, -5.0F, -1.0F, 22.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.0F, 3.0F, -10.0F, -0.4363F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		tier_1.yRot = ageInTicks * .66F;
		tier_2.yRot = -.384F + ageInTicks * .49F;
		tier_3.yRot = -.7854F + ageInTicks * .35F;
		tier_4.yRot = -1.1694F + ageInTicks * .26F;

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		vortex.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}
