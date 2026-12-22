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
// Made with Blockbench 5.2.4
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class WaterBubbleModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "water_bubble"), "main");
	private final ModelPart bubble;
	private final ModelPart outer_bubble;
	private final ModelPart inner_core;
    private final ModelPart glint_3d;

	public WaterBubbleModel(ModelPart root) {
		this.bubble = root.getChild("bubble");
		this.outer_bubble = this.bubble.getChild("outer_bubble");
		this.inner_core = this.bubble.getChild("inner_core");
        this.glint_3d = this.outer_bubble.getChild("glint_3d");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition bubble = partdefinition.addOrReplaceChild("bubble", CubeListBuilder.create(), PartPose.offset(0.0F, 12.0F, 0.0F));

		PartDefinition outer_bubble = bubble.addOrReplaceChild("outer_bubble", CubeListBuilder.create().texOffs(0, 0).addBox(-8.0F, -8.0F, -8.0F, 16.0F, 16.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(0, 32).addBox(-7.0F, -10.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 64).addBox(-5.0F, -11.0F, -5.0F, 10.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(0, 48).addBox(-7.0F, 8.0F, -7.0F, 14.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(64, 0).addBox(-5.0F, 10.0F, -5.0F, 10.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(64, 11).addBox(-7.0F, -7.0F, -10.0F, 14.0F, 14.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(32, 75).addBox(-5.0F, -5.0F, -11.0F, 10.0F, 10.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 75).addBox(-7.0F, -7.0F, 8.0F, 14.0F, 14.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(88, 79).addBox(-5.0F, -5.0F, 10.0F, 10.0F, 10.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(56, 32).addBox(-10.0F, -7.0F, -7.0F, 2.0F, 14.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(88, 59).addBox(-11.0F, -5.0F, -5.0F, 1.0F, 10.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(56, 60).addBox(8.0F, -7.0F, -7.0F, 2.0F, 14.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(64, 88).addBox(10.0F, -5.0F, -5.0F, 1.0F, 10.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.ZERO);
		outer_bubble.addOrReplaceChild("glint_3d", CubeListBuilder.create().texOffs(64, 27).addBox(3.0F, -7.0F, -10.3F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.ZERO);

		PartDefinition inner_core = bubble.addOrReplaceChild("inner_core", CubeListBuilder.create().texOffs(88, 27).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition core_box_c_r1 = inner_core.addOrReplaceChild("core_box_c_r1", CubeListBuilder.create().texOffs(88, 43).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition core_box_b_r1 = inner_core.addOrReplaceChild("core_box_b_r1", CubeListBuilder.create().texOffs(32, 88).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        animate(ageInTicks);
    }

    public void animate(float age) {
        outer_bubble.yRot = age * .045F;
        inner_core.yRot = -age * .078F;
        inner_core.xRot = -age * .037F;
        float elastic = (float)Math.sin(age * .17F) * .035F;
        bubble.xScale = bubble.zScale = 1F + elastic;
        bubble.yScale = 1F - elastic;
    }

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		        // The shell consists of many overlapping cuboids. Applying 53% to each face
        // makes it effectively opaque; distribute the requested opacity across them.
        int opacity = color >>> 24;
        int rgb = color & 0xFFFFFF;
        int shell = (Math.round(opacity * .23F) << 24) | rgb;
        int core = (Math.round(opacity * .09F) << 24) | rgb;
        poseStack.pushPose();
        bubble.translateAndRotate(poseStack);
        inner_core.render(poseStack, vertexConsumer, packedLight, packedOverlay, core);
        glint_3d.visible = false;
        outer_bubble.render(poseStack, vertexConsumer, packedLight, packedOverlay, shell);
        glint_3d.visible = true;
        poseStack.pushPose();
        outer_bubble.translateAndRotate(poseStack);
        glint_3d.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
        poseStack.popPose();
        poseStack.popPose();
	}
}
