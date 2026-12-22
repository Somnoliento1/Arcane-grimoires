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

public class SkeletonClockModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ArcaneGrimoires.id("skeleton_clock"), "main");
	private final ModelPart clock_ring;
	public final ModelPart gear_big;
	public final ModelPart hour_hand;
	public final ModelPart minute_hand;

	public SkeletonClockModel(ModelPart root) {
		this.clock_ring = root.getChild("clock_ring");
		this.gear_big = this.clock_ring.getChild("gear_big");
		this.hour_hand = this.clock_ring.getChild("hour_hand");
		this.minute_hand = this.clock_ring.getChild("minute_hand");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition clock_ring = partdefinition.addOrReplaceChild("clock_ring", CubeListBuilder.create().texOffs(26, 40).addBox(-16.0F, -7.0F, -1.5F, 2.0F, 14.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(36, 40).addBox(14.0F, -7.0F, -1.5F, 2.0F, 14.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(66, 48).addBox(-1.0F, -20.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(60, 35).addBox(-4.5F, -22.4F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(60, 19).addBox(-1.5F, -21.3F, -2.0F, 3.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(66, 63).addBox(-1.0F, -1.0F, -2.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 8.0F, 0.0F));

		PartDefinition crown_loop11_r1 = clock_ring.addOrReplaceChild("crown_loop11_r1", CubeListBuilder.create().texOffs(60, 29).addBox(-4.7887F, -2.4532F, 1.0F, 4.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(14.2887F, -9.8468F, 0.0F, 1.5708F, 0.0F, 0.8727F));

		PartDefinition crown_loop10_r1 = clock_ring.addOrReplaceChild("crown_loop10_r1", CubeListBuilder.create().texOffs(60, 12).addBox(-2.7887F, -2.4532F, -1.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(12.2887F, -9.8468F, 1.0F, 1.5708F, 0.0F, 0.8727F));

		PartDefinition crown_loop8_r1 = clock_ring.addOrReplaceChild("crown_loop8_r1", CubeListBuilder.create().texOffs(66, 67).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.1887F, -18.2468F, 0.0F, 0.0F, 0.0F, -1.1345F));

		PartDefinition crown_loop6_r1 = clock_ring.addOrReplaceChild("crown_loop6_r1", CubeListBuilder.create().texOffs(0, 71).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.5113F, -20.3F, 0.0F, 0.0F, 0.0F, 0.6981F));

		PartDefinition crown_loop5_r1 = clock_ring.addOrReplaceChild("crown_loop5_r1", CubeListBuilder.create().texOffs(70, 67).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.4887F, -25.6F, 0.0F, 0.0F, 0.0F, -1.5708F));

		PartDefinition crown_loop4_r1 = clock_ring.addOrReplaceChild("crown_loop4_r1", CubeListBuilder.create().texOffs(70, 54).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.4887F, -22.0F, 0.0F, 0.0F, 0.0F, -0.6981F));

		PartDefinition crown_loop3_r1 = clock_ring.addOrReplaceChild("crown_loop3_r1", CubeListBuilder.create().texOffs(70, 40).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.3887F, -18.0F, 0.0F, 0.0F, 0.0F, -0.0436F));

		PartDefinition crown_loop2_r1 = clock_ring.addOrReplaceChild("crown_loop2_r1", CubeListBuilder.create().texOffs(70, 35).addBox(-1.7887F, -4.4532F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.9887F, -16.0F, 0.0F, 0.0F, 0.0F, 1.1345F));

		PartDefinition ring_br_r1 = clock_ring.addOrReplaceChild("ring_br_r1", CubeListBuilder.create().texOffs(56, 57).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 12.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(11.0F, 11.0F, 0.0F, 0.0F, 0.0F, 0.7854F));

		PartDefinition ring_bl_r1 = clock_ring.addOrReplaceChild("ring_bl_r1", CubeListBuilder.create().texOffs(46, 57).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 12.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-11.0F, 11.0F, 0.0F, 0.0F, 0.0F, -0.7854F));

		PartDefinition ring_tr_r1 = clock_ring.addOrReplaceChild("ring_tr_r1", CubeListBuilder.create().texOffs(36, 57).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 12.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(11.0F, -11.0F, 0.0F, 0.0F, 0.0F, -0.7854F));

		PartDefinition ring_tl3_r1 = clock_ring.addOrReplaceChild("ring_tl3_r1", CubeListBuilder.create().texOffs(56, 40).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 14.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 15.0F, 0.0F, 0.0F, 0.0F, 1.5708F));

		PartDefinition ring_tl2_r1 = clock_ring.addOrReplaceChild("ring_tl2_r1", CubeListBuilder.create().texOffs(46, 40).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 14.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -15.0F, 0.0F, 0.0F, 0.0F, 1.5708F));

		PartDefinition ring_tl_r1 = clock_ring.addOrReplaceChild("ring_tl_r1", CubeListBuilder.create().texOffs(26, 57).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 12.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-11.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.7854F));

		PartDefinition gear_big = clock_ring.addOrReplaceChild("gear_big", CubeListBuilder.create().texOffs(0, 27).addBox(-14.0F, -6.0F, 0.2F, 29.0F, 12.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition gb_core_d_r1 = gear_big.addOrReplaceChild("gb_core_d_r1", CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, -7.0F, -0.5F, 29.0F, 13.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -9.0F, 0.77F, 0.0F, 0.0F, 1.5708F));

		PartDefinition gb_core_b_r1 = gear_big.addOrReplaceChild("gb_core_b_r1", CubeListBuilder.create().texOffs(0, 14).addBox(-6.0F, -6.0F, -0.5F, 29.0F, 12.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.0F, 6.0F, 0.84F, 0.0F, 0.0F, -0.7854F));

		PartDefinition gb_core_a_r1 = gear_big.addOrReplaceChild("gb_core_a_r1", CubeListBuilder.create().texOffs(0, 40).addBox(-11.0F, -12.0F, -1.0F, 12.0F, 30.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, -6.0F, 1.41F, 0.0F, 0.0F, -0.7854F));

		PartDefinition crossbar_h8_r1 = gear_big.addOrReplaceChild("crossbar_h8_r1", CubeListBuilder.create().texOffs(60, 27).addBox(-14.0F, -2.0F, -1.0F, 8.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-10.0F, 9.0F, 0.5F, 0.0F, 0.0F, -3.1416F));

		PartDefinition crossbar_h7_r1 = gear_big.addOrReplaceChild("crossbar_h7_r1", CubeListBuilder.create().texOffs(60, 10).addBox(-15.0F, -2.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, 14.0F, 0.5F, 0.0F, 0.0F, 2.3126F));

		PartDefinition crossbar_h6_r1 = gear_big.addOrReplaceChild("crossbar_h6_r1", CubeListBuilder.create().texOffs(60, 8).addBox(-14.0F, -2.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.0F, 9.0F, 0.5F, 0.0F, 0.0F, 1.5708F));

		PartDefinition crossbar_h5_r1 = gear_big.addOrReplaceChild("crossbar_h5_r1", CubeListBuilder.create().texOffs(60, 25).addBox(-12.0F, -2.0F, -1.0F, 8.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.0F, -12.0F, 0.5F, 0.0F, 0.0F, -3.1416F));

		PartDefinition crossbar_h4_r1 = gear_big.addOrReplaceChild("crossbar_h4_r1", CubeListBuilder.create().texOffs(60, 6).addBox(-14.0F, -2.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-14.0F, -2.0F, 0.5F, 0.0F, 0.0F, 2.3562F));

		PartDefinition crossbar_h3_r1 = gear_big.addOrReplaceChild("crossbar_h3_r1", CubeListBuilder.create().texOffs(60, 4).addBox(-14.0F, -2.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-11.0F, 9.0F, 0.5F, 0.0F, 0.0F, 1.5708F));

		PartDefinition crossbar_h2_r1 = gear_big.addOrReplaceChild("crossbar_h2_r1", CubeListBuilder.create().texOffs(60, 2).addBox(-14.0F, -2.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 15.0F, 0.5F, 0.0F, 0.0F, 0.7854F));

		PartDefinition crossbar_h_r1 = gear_big.addOrReplaceChild("crossbar_h_r1", CubeListBuilder.create().texOffs(60, 0).addBox(-14.0F, -1.0F, -1.0F, 9.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, 0.0F, 0.5F, 0.0F, 0.0F, 0.7854F));

		PartDefinition hour_hand = clock_ring.addOrReplaceChild("hour_hand", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, -2.0F));

		PartDefinition hand_h_r1 = hour_hand.addOrReplaceChild("hand_h_r1", CubeListBuilder.create().texOffs(66, 54).addBox(0.0F, -8.0F, -1.0F, 1.0F, 8.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 0.0F, 1.8F, 0.0F, 0.0F, -2.3562F));

		PartDefinition minute_hand = clock_ring.addOrReplaceChild("minute_hand", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, -2.5F));

		PartDefinition hand_m_r1 = minute_hand.addOrReplaceChild("hand_m_r1", CubeListBuilder.create().texOffs(66, 35).addBox(0.0F, -12.0F, -1.0F, 1.0F, 12.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 0.0F, 1.8F, 0.0F, 0.0F, -0.5672F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		clock_ring.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}