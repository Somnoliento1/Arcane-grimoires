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

// Made with Blockbench 5.2.2
// Exported for Minecraft version 1.17 or later with Mojang mappings



public class DragonHeadModel<T extends Entity> extends EntityModel<T> {
    
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "dragon_head"), "main");
    public final ModelPart head;
    public final ModelPart jaw;

    public DragonHeadModel(ModelPart root) {
        this.head = root.getChild("head");
        this.jaw = this.head.getChild("jaw");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition head = partdefinition.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, -7.0F, 0.0F, 10.0F, 7.0F, 10.0F, new CubeDeformation(0.0F))
        .texOffs(0, 28).addBox(-8.0F, -7.0F, -8.0F, 6.0F, 4.0F, 8.0F, new CubeDeformation(0.0F))
        .texOffs(28, 28).addBox(-9.0F, -6.0F, -7.0F, 6.0F, 3.0F, 8.0F, new CubeDeformation(0.0F))
        .texOffs(30, 17).addBox(-7.0F, -6.0F, -7.0F, 6.0F, 3.0F, 8.0F, new CubeDeformation(0.0F))
        .texOffs(40, 13).addBox(-7.0F, -6.0F, -9.0F, 4.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
        .texOffs(56, 60).addBox(-6.0F, -5.0F, -10.0F, 2.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
        .texOffs(58, 19).addBox(-10.0F, -9.0F, 0.0F, 2.0F, 2.0F, 6.0F, new CubeDeformation(0.0F))
        .texOffs(58, 44).addBox(-2.0F, -9.0F, 0.0F, 2.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offset(5.0F, 19.0F, -5.0F));

        PartDefinition horn_c2_r1 = head.addOrReplaceChild("horn_c2_r1", CubeListBuilder.create().texOffs(38, 59).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, -7.0F, 8.0F, 0.7418F, 0.0F, 0.0F));

        PartDefinition horn_c1_r1 = head.addOrReplaceChild("horn_c1_r1", CubeListBuilder.create().texOffs(30, 59).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, -7.0F, 6.0F, 0.7418F, 0.0F, 0.0F));

        PartDefinition horn_c_r1 = head.addOrReplaceChild("horn_c_r1", CubeListBuilder.create().texOffs(50, 13).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, -8.0F, 7.0F, 0.5672F, 0.0F, 0.0F));

        PartDefinition horn_b_r1 = head.addOrReplaceChild("horn_b_r1", CubeListBuilder.create().texOffs(18, 44).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, -7.0F, 3.0F, 0.5672F, 0.0F, 0.0F));

        PartDefinition horn_a_r1 = head.addOrReplaceChild("horn_a_r1", CubeListBuilder.create().texOffs(18, 40).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, -7.0F, -1.0F, 0.5672F, 0.0F, 0.0F));

        PartDefinition brow_b_r1 = head.addOrReplaceChild("brow_b_r1", CubeListBuilder.create().texOffs(56, 28).addBox(-3.0F, 2.0F, -1.0F, 4.0F, -2.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.0F, -8.0F, -6.0F, 0.0873F, 0.0F, 0.0F));

        PartDefinition brow_a_r1 = head.addOrReplaceChild("brow_a_r1", CubeListBuilder.create().texOffs(0, 17).addBox(-5.0F, -2.0F, -1.0F, 6.0F, 2.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, -6.0F, 1.0F, 0.0436F, 0.0F, 0.0F));

        PartDefinition tooth_top_r2_r1 = head.addOrReplaceChild("tooth_top_r2_r1", CubeListBuilder.create().texOffs(62, 60).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.7F, -2.9F, -7.3F, 0.5672F, -0.5236F, 0.0F));

        PartDefinition tooth_top_ll1_r1 = head.addOrReplaceChild("tooth_top_ll1_r1", CubeListBuilder.create().texOffs(42, 63).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.0F, -3.0F, -6.0F, 0.6109F, -0.1309F, 0.0F));

        PartDefinition tooth_top_ll_r1 = head.addOrReplaceChild("tooth_top_ll_r1", CubeListBuilder.create().texOffs(36, 63).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
        .texOffs(36, 63).addBox(5.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.0F, -2.5F, -3.5F, 0.829F, 0.0F, 0.0F));

        PartDefinition tooth_top_l_r1 = head.addOrReplaceChild("tooth_top_l_r1", CubeListBuilder.create().texOffs(0, 62).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
        .texOffs(30, 63).addBox(5.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.0F, -2.5F, -1.0F, 0.5672F, 0.0F, 0.0F));

        PartDefinition tooth_top_rr2_r1 = head.addOrReplaceChild("tooth_top_rr2_r1", CubeListBuilder.create().texOffs(48, 63).addBox(-1.0602F, -1.8414F, -1.1953F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.362F, -3.1586F, -7.2F, 0.5672F, 0.5236F, 0.0F));

        PartDefinition tooth_top_rr1_r1 = head.addOrReplaceChild("tooth_top_rr1_r1", CubeListBuilder.create().texOffs(42, 63).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, -3.0F, -6.0F, 0.48F, 0.1745F, 0.0F));

        PartDefinition horn_r1_r1 = head.addOrReplaceChild("horn_r1_r1", CubeListBuilder.create().texOffs(58, 52).addBox(1.7412F, -0.3907F, 0.2497F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.7F, -6.0F, 8.0F, 0.331F, 0.7253F, 0.1327F));

        PartDefinition horn_r_r1 = head.addOrReplaceChild("horn_r_r1", CubeListBuilder.create().texOffs(38, 49).addBox(-1.2588F, -1.3907F, 0.2497F, 2.0F, 2.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, -6.0F, 8.0F, 0.2618F, 0.3491F, 0.0F));

        PartDefinition horn_l1_r1 = head.addOrReplaceChild("horn_l1_r1", CubeListBuilder.create().texOffs(18, 59).addBox(-0.2588F, -0.3907F, 0.2497F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-10.0F, -6.0F, 8.0F, 0.331F, -0.7253F, -0.1327F));

        PartDefinition horn_l_r1 = head.addOrReplaceChild("horn_l_r1", CubeListBuilder.create().texOffs(18, 49).addBox(-1.2588F, -1.3907F, 0.2497F, 2.0F, 2.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.0F, -6.0F, 8.0F, 0.2618F, -0.3491F, 0.0F));

        PartDefinition snout_10_r1 = head.addOrReplaceChild("snout_10_r1", CubeListBuilder.create().texOffs(46, 61).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.5F, -4.5F, -9.0F, -0.3491F, 0.0F, 0.0F));

        PartDefinition snout_9_r1 = head.addOrReplaceChild("snout_9_r1", CubeListBuilder.create().texOffs(4, 66).addBox(-0.9659F, -2.7412F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.0F, -2.2588F, -9.0F, 0.0F, 0.0F, 0.2618F));

        PartDefinition snout_8_r1 = head.addOrReplaceChild("snout_8_r1", CubeListBuilder.create().texOffs(0, 66).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.0F, -2.0F, -9.0F, 0.0F, 0.0F, -0.2618F));

        PartDefinition snout_5_r1 = head.addOrReplaceChild("snout_5_r1", CubeListBuilder.create().texOffs(58, 10).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
        .texOffs(0, 53).addBox(7.0F, -1.0F, -1.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.0F, -5.0F, -6.0F, 0.0873F, 0.0F, 0.0F));

        PartDefinition skull_r_r1 = head.addOrReplaceChild("skull_r_r1", CubeListBuilder.create().texOffs(40, 0).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -1.0F, 2.0F, 0.0F, 0.0873F, 0.0F));

        PartDefinition skull_l_r1 = head.addOrReplaceChild("skull_l_r1", CubeListBuilder.create().texOffs(0, 40).addBox(-0.9962F, -5.0F, -1.0872F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.5F, -1.0F, 2.0F, 0.0F, -0.0873F, 0.0F));

        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(28, 39).addBox(-3.0F, -1.0F, -8.0F, 6.0F, 2.0F, 8.0F, new CubeDeformation(0.0F))
        .texOffs(46, 59).addBox(-2.0F, -1.0F, -9.0F, 4.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(-5.0F, -1.0F, 1.0F));

        PartDefinition tooth_bot_r4_r1 = jaw.addOrReplaceChild("tooth_bot_r4_r1", CubeListBuilder.create().texOffs(30, 67).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, 0.0F, -6.7F, 0.6981F, -0.3491F, 0.0F));

        PartDefinition tooth_bot_l4_r1 = jaw.addOrReplaceChild("tooth_bot_l4_r1", CubeListBuilder.create().texOffs(12, 66).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 0.0F, -6.4F, 0.6981F, 0.3491F, 0.0F));

        PartDefinition tooth_bot_r3_r1 = jaw.addOrReplaceChild("tooth_bot_r3_r1", CubeListBuilder.create().texOffs(66, 64).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, 0.0F, -5.0F, 0.6981F, -0.0873F, 0.0F));

        PartDefinition tooth_bot_l3_r1 = jaw.addOrReplaceChild("tooth_bot_l3_r1", CubeListBuilder.create().texOffs(8, 66).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 0.0F, -5.0F, 0.6981F, 0.0873F, 0.0F));

        PartDefinition tooth_bot_r2_r1 = jaw.addOrReplaceChild("tooth_bot_r2_r1", CubeListBuilder.create().texOffs(24, 65).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, 0.0F, -3.0F, 0.7854F, -0.0873F, 0.0F));

        PartDefinition tooth_bot_l2_r1 = jaw.addOrReplaceChild("tooth_bot_l2_r1", CubeListBuilder.create().texOffs(60, 64).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 0.0F, -3.0F, 0.7854F, 0.0873F, 0.0F));

        PartDefinition tooth_bot_r_r1 = jaw.addOrReplaceChild("tooth_bot_r_r1", CubeListBuilder.create().texOffs(18, 65).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
        .texOffs(54, 64).addBox(5.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, 0.0F, 0.0F, 0.7854F, 0.0F, 0.0F));

        PartDefinition jaw_main_r_r1 = jaw.addOrReplaceChild("jaw_main_r_r1", CubeListBuilder.create().texOffs(58, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 1.0F, -7.0F, 0.0F, -0.2618F, 0.0F));

        PartDefinition jaw_main_l_r1 = jaw.addOrReplaceChild("jaw_main_l_r1", CubeListBuilder.create().texOffs(56, 34).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 1.0F, -7.0F, 0.0F, 0.2618F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        head.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}