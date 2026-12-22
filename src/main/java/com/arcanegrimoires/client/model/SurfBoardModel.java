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

public class SurfBoardModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "surf_board"), "main");
	private final ModelPart board;
	public final ModelPart deck;

	public SurfBoardModel(ModelPart root) {
		this.board = root.getChild("board");
		this.deck = this.board.getChild("deck");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition board = partdefinition.addOrReplaceChild("board", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition deck = board.addOrReplaceChild("deck", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, 0.0F, -9.0F, 8.0F, 1.0F, 18.0F, new CubeDeformation(0.0F))
		.texOffs(0, 19).addBox(-1.0F, -0.2F, -10.0F, 2.0F, 1.0F, 20.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -1.0F, 0.0F));

		PartDefinition fin_r1 = deck.addOrReplaceChild("fin_r1", CubeListBuilder.create().texOffs(44, 19).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 3.0F, 9.0F, -0.2618F, 0.0F, 0.0F));

		PartDefinition tail_r1 = deck.addOrReplaceChild("tail_r1", CubeListBuilder.create().texOffs(22, 40).addBox(-5.0F, -1.0F, -1.0F, 6.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 1.0F, 10.0F, 0.1745F, 0.0F, 0.0F));

		PartDefinition nose_tip_r1 = deck.addOrReplaceChild("nose_tip_r1", CubeListBuilder.create().texOffs(42, 40).addBox(-3.0F, -1.0F, -1.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 1.0F, -16.0F, 0.2443F, 0.0F, 0.0F));

		PartDefinition nose_mid_r1 = deck.addOrReplaceChild("nose_mid_r1", CubeListBuilder.create().texOffs(0, 40).addBox(-5.0F, -1.0F, -1.0F, 6.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 1.0F, -13.0F, 0.1047F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) { deck.zRot = limbSwing; deck.xRot = limbSwingAmount; }

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		board.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}

