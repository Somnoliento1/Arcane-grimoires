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

public class GrandfatherClockModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ArcaneGrimoires.id("grandfather_clock"), "main");
	private final ModelPart clock;
    public final ModelPart glass_pane;
	public final ModelPart pendulum;
	public final ModelPart hour_hand;
	public final ModelPart minute_hand;

	public GrandfatherClockModel(ModelPart root) {
		this.clock = root.getChild("clock");
        this.glass_pane = clock.getChild("glass_pane");
		this.pendulum = this.clock.getChild("pendulum");
		this.hour_hand = this.clock.getChild("hour_hand");
		this.minute_hand = this.clock.getChild("minute_hand");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition clock = partdefinition.addOrReplaceChild("clock", CubeListBuilder.create().texOffs(0, 0).addBox(-9.0F, -2.0F, -6.0F, 18.0F, 2.0F, 12.0F, new CubeDeformation(0.0F))
		.texOffs(34, 40).addBox(-8.0F, -4.0F, -5.0F, 16.0F, 2.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(56, 28).addBox(-7.5F, -6.0F, -4.5F, 15.0F, 2.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(60, 11).addBox(-7.0F, -11.0F, -4.0F, 14.0F, 5.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(60, 24).addBox(-5.0F, -10.0F, -4.4F, 10.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 40).addBox(-7.0F, -41.0F, 1.0F, 14.0F, 30.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(34, 64).addBox(-7.0F, -41.0F, -3.0F, 2.0F, 30.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(52, 64).addBox(5.0F, -41.0F, -3.0F, 2.0F, 30.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(86, 57).addBox(-7.2F, -14.0F, -4.5F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(24, 73).addBox(-6.7F, -38.0F, -4.0F, 2.0F, 24.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(88, 76).addBox(-7.2F, -41.0F, -4.5F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(88, 82).addBox(4.2F, -14.0F, -4.5F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(0, 85).addBox(4.7F, -38.0F, -4.0F, 2.0F, 24.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(88, 88).addBox(4.2F, -41.0F, -4.5F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(8, 85).addBox(-4.5F, -29.0F, -3.5F, 1.0F, 18.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(12, 85).addBox(3.5F, -29.0F, -3.5F, 1.0F, 18.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(60, 0).addBox(-7.5F, -43.0F, -4.5F, 15.0F, 2.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(34, 52).addBox(-8.0F, -45.0F, -5.0F, 16.0F, 2.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(0, 14).addBox(-9.0F, -47.0F, -6.0F, 18.0F, 2.0F, 12.0F, new CubeDeformation(0.0F))
		.texOffs(0, 28).addBox(-8.5F, -48.0F, -5.5F, 17.0F, 1.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(70, 64).addBox(-5.0F, -40.0F, -4.0F, 10.0F, 10.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(86, 39).addBox(-4.0F, -39.0F, -4.33F, 8.0F, 8.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(20, 90).addBox(-0.5F, -35.5F, -5.1F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		, PartPose.offset(0.0F, 24.0F, 0.0F));
        clock.addOrReplaceChild("glass_pane", CubeListBuilder.create().texOffs(70, 76).addBox(-4.0F, -28.0F, -3.6F, 8.0F, 17.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.ZERO);

		PartDefinition dial_diag_r1 = clock.addOrReplaceChild("dial_diag_r1", CubeListBuilder.create().texOffs(86, 48).addBox(-4.0F, -4.0F, 0.0F, 8.0F, 8.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 73).addBox(-5.0F, -5.0F, 0.3F, 10.0F, 10.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -35.0F, -4.35F, 0.0F, 0.0F, 0.7854F));

		PartDefinition pendulum = clock.addOrReplaceChild("pendulum", CubeListBuilder.create().texOffs(16, 85).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 15.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(86, 24).addBox(-0.5F, 19.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(94, 63).addBox(-2.5F, 14.0F, -0.6F, 5.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -29.0F, -2.0F));

		PartDefinition bob_diag_r1 = pendulum.addOrReplaceChild("bob_diag_r1", CubeListBuilder.create().texOffs(94, 69).addBox(-2.5F, -2.5F, 0.0F, 5.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 16.5F, -0.6F, 0.0F, 0.0F, 0.7854F));

		PartDefinition hour_hand = clock.addOrReplaceChild("hour_hand", CubeListBuilder.create().texOffs(82, 24).addBox(-0.5F, -3.0F, -0.8F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -35.0F, -4.0F));

		PartDefinition minute_hand = clock.addOrReplaceChild("minute_hand", CubeListBuilder.create(), PartPose.offset(0.0F, -35.0F, -4.0F));

		PartDefinition hand_m_r1 = minute_hand.addOrReplaceChild("hand_m_r1", CubeListBuilder.create().texOffs(20, 85).addBox(0.0F, -3.5F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.0F, 0.0F, 1.5708F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        glass_pane.visible=false;
        clock.render(poseStack,vertexConsumer,packedLight,packedOverlay,color);
        glass_pane.visible=true;
        poseStack.pushPose();
        clock.translateAndRotate(poseStack);
        int glassColor=(Math.round((color>>>24)*.36F)<<24)|(color&0xFFFFFF);
        glass_pane.render(poseStack,vertexConsumer,packedLight,packedOverlay,glassColor);
        poseStack.popPose();
	}
}