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


public class LeviathanModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "leviathan_water"), "main");
	private final ModelPart leviathan;
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart neck;
	private final ModelPart body_1;
	private final ModelPart arm_l;
	private final ModelPart arm_r2;
	private final ModelPart body_2;
	private final ModelPart body_3;
	private final ModelPart body_4;
	private final ModelPart body_5;
	private final ModelPart body_6;
	private final ModelPart body_7;
	private final ModelPart body_8;
	private final ModelPart body_9;
	private final ModelPart body_10;
	private final ModelPart body_11;
	private final ModelPart body_12;
	private final ModelPart body_13;
	private final ModelPart tail_1;
	private final ModelPart tail_2;
	private final ModelPart tail_3;
	private final ModelPart tail_4;
    private final ModelPart[] sections;
    private final boolean full;

	public LeviathanModel(ModelPart root) { this(root,false); }

    public LeviathanModel(ModelPart root,boolean full) {
        this.full=full;
		this.leviathan = root.getChild("leviathan");
		this.head = this.leviathan.getChild("head");
		this.jaw = this.head.getChild("jaw");
		this.neck = this.leviathan.getChild("neck");
		this.body_1 = this.leviathan.getChild("body_1");
		this.arm_l = this.body_1.getChild("arm_l");
		this.arm_r2 = this.body_1.getChild("arm_r2");
		this.body_2 = this.leviathan.getChild("body_2");
		this.body_3 = this.leviathan.getChild("body_3");
		this.body_4 = this.leviathan.getChild("body_4");
		this.body_5 = this.leviathan.getChild("body_5");
		this.body_6 = this.leviathan.getChild("body_6");
		this.body_7 = this.leviathan.getChild("body_7");
		this.body_8 = this.leviathan.getChild("body_8");
		this.body_9 = this.leviathan.getChild("body_9");
		this.body_10 = this.leviathan.getChild("body_10");
		this.body_11 = this.leviathan.getChild("body_11");
		this.body_12 = this.leviathan.getChild("body_12");
		this.body_13 = this.leviathan.getChild("body_13");
		this.tail_1 = this.leviathan.getChild("tail_1");
		this.tail_2 = this.leviathan.getChild("tail_2");
		this.tail_3 = this.leviathan.getChild("tail_3");
		this.tail_4 = this.leviathan.getChild("tail_4");
        sections=new ModelPart[]{head,neck,body_1,body_2,body_3,body_4,body_5,body_6,body_7,body_8,body_9,body_10,body_11,body_12,body_13,tail_1,tail_2,tail_3,tail_4};
        // Only the front half is manifested for Fauces. Diluvio has its own full instance.
        for (var rear : new ModelPart[]{body_4,body_5,body_6,body_7,body_8,body_9,body_10,
                body_11,body_12,body_13,tail_1,tail_2,tail_3,tail_4}) {
            rear.visible = full;
        }
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition leviathan = partdefinition.addOrReplaceChild("leviathan", CubeListBuilder.create(), PartPose.offset(0.0F, 14.0F, 0.0F));

		PartDefinition head = leviathan.addOrReplaceChild("head", CubeListBuilder.create().texOffs(154, 148).addBox(-7.0F, -7.0F, -2.0F, 14.0F, 11.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(90, 187).addBox(-6.0F, -6.0F, -10.0F, 12.0F, 9.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(228, 72).addBox(-5.0F, -4.0F, -17.0F, 10.0F, 7.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(32, 198).addBox(-4.5F, -3.0F, -21.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(236, 282).addBox(2.5F, -3.0F, -21.0F, 2.0F, 2.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(166, 95).addBox(-4.0F, 2.5F, -20.0F, 8.0F, 1.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(198, 170).addBox(-3.5F, 2.8F, -19.0F, 7.0F, 2.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition horn_r_r1 = head.addOrReplaceChild("horn_r_r1", CubeListBuilder.create().texOffs(246, 105).addBox(-2.6428F, -0.234F, -7.0F, 3.0F, 1.0F, 13.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.0F, -8.0F, 6.0F, -3.0261F, -0.6094F, 1.4959F));

		PartDefinition horn_l_r1 = head.addOrReplaceChild("horn_l_r1", CubeListBuilder.create().texOffs(244, 132).addBox(-2.6428F, -0.234F, -7.0F, 3.0F, 1.0F, 13.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, -8.0F, 6.0F, 3.0261F, -0.6094F, 1.4959F));

		PartDefinition fang_top_r_r1 = head.addOrReplaceChild("fang_top_r_r1", CubeListBuilder.create().texOffs(54, 110).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(68, 94).addBox(-6.6F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.8F, 5.5F, -19.5F, -0.0873F, 0.0F, 0.0F));

		PartDefinition head_crest_2_r1 = head.addOrReplaceChild("head_crest_2_r1", CubeListBuilder.create().texOffs(230, 272).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -7.5F, 2.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition head_crest_1_r1 = head.addOrReplaceChild("head_crest_1_r1", CubeListBuilder.create().texOffs(278, 104).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -7.0F, -4.0F, 0.4363F, 0.0F, 0.0F));

		PartDefinition gill_fin_r_r1 = head.addOrReplaceChild("gill_fin_r_r1", CubeListBuilder.create().texOffs(96, 226).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.5F, 0.0F, -2.0F, -0.2094F, 0.4189F, 0.1745F));

		PartDefinition gill_fin_l_r1 = head.addOrReplaceChild("gill_fin_l_r1", CubeListBuilder.create().texOffs(64, 205).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.5F, 0.0F, -2.0F, -0.2094F, -0.4189F, 0.1745F));

		PartDefinition horn_side_r2_r1 = head.addOrReplaceChild("horn_side_r2_r1", CubeListBuilder.create().texOffs(0, 279).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.5F, -2.5F, 6.0F, -0.384F, 0.4538F, 0.0F));

		PartDefinition horn_side_r1_r1 = head.addOrReplaceChild("horn_side_r1_r1", CubeListBuilder.create().texOffs(274, 97).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.5F, -2.0F, 2.0F, -0.2618F, 0.384F, 0.0F));

		PartDefinition horn_side_l2_r1 = head.addOrReplaceChild("horn_side_l2_r1", CubeListBuilder.create().texOffs(278, 273).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.5F, -2.5F, 5.0F, -0.384F, -0.4538F, 0.0F));

		PartDefinition horn_side_l1_r1 = head.addOrReplaceChild("horn_side_l1_r1", CubeListBuilder.create().texOffs(188, 88).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.5F, -2.0F, 2.0F, -0.2618F, -0.384F, 0.0F));

		PartDefinition horn_top_r3_r1 = head.addOrReplaceChild("horn_top_r3_r1", CubeListBuilder.create().texOffs(216, 272).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.2F, -12.5F, 7.0F, -0.8029F, 0.3142F, 0.0F));

		PartDefinition horn_top_r2_r1 = head.addOrReplaceChild("horn_top_r2_r1", CubeListBuilder.create().texOffs(114, 212).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.8F, -9.0F, 2.0F, -0.6632F, 0.2618F, 0.0F));

		PartDefinition horn_top_r1_r1 = head.addOrReplaceChild("horn_top_r1_r1", CubeListBuilder.create().texOffs(62, 266).addBox(-2.0F, -3.0F, -1.0F, 3.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.5F, -6.0F, -3.0F, -0.4887F, 0.2094F, 0.0F));

		PartDefinition horn_top_l3_r1 = head.addOrReplaceChild("horn_top_l3_r1", CubeListBuilder.create().texOffs(64, 218).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-8.2F, -12.5F, 7.0F, -0.8029F, -0.3142F, 0.0F));

		PartDefinition horn_top_l2_r1 = head.addOrReplaceChild("horn_top_l2_r1", CubeListBuilder.create().texOffs(114, 204).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.8F, -9.0F, 2.0F, -0.6632F, -0.2618F, 0.0F));

		PartDefinition horn_top_l1_r1 = head.addOrReplaceChild("horn_top_l1_r1", CubeListBuilder.create().texOffs(44, 265).addBox(-2.0F, -3.0F, -1.0F, 3.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.5F, -6.0F, -3.0F, -0.4887F, -0.2094F, 0.0F));

		PartDefinition brow_r_r1 = head.addOrReplaceChild("brow_r_r1", CubeListBuilder.create().texOffs(24, 265).addBox(-2.0F, -2.0F, -1.0F, 3.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.8F, -5.0F, -13.0F, 0.1745F, -0.1745F, -0.1396F));

		PartDefinition brow_l_r1 = head.addOrReplaceChild("brow_l_r1", CubeListBuilder.create().texOffs(264, 264).addBox(-2.0F, -2.0F, -1.0F, 3.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.8F, -5.0F, -13.0F, 0.1745F, 0.1745F, 0.1396F));

		PartDefinition eye_glow_r_r1 = head.addOrReplaceChild("eye_glow_r_r1", CubeListBuilder.create().texOffs(276, 138).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.3F, -2.0F, -11.5F, 0.0F, 0.1396F, 0.0F));

		PartDefinition eye_socket_r_r1 = head.addOrReplaceChild("eye_socket_r_r1", CubeListBuilder.create().texOffs(146, 233).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(6.0F, -1.5F, -12.0F, 0.0F, 0.1396F, 0.0F));

		PartDefinition eye_glow_l_r1 = head.addOrReplaceChild("eye_glow_l_r1", CubeListBuilder.create().texOffs(202, 88).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.6F, -2.0F, -11.5F, 0.0F, -0.1396F, 0.0F));

		PartDefinition eye_socket_l_r1 = head.addOrReplaceChild("eye_socket_l_r1", CubeListBuilder.create().texOffs(146, 224).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.3F, -1.5F, -12.0F, 0.0F, -0.1396F, 0.0F));

		PartDefinition cheek_r_r1 = head.addOrReplaceChild("cheek_r_r1", CubeListBuilder.create().texOffs(246, 87).addBox(-2.0F, -7.0F, -1.0F, 3.0F, 7.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.0F, 4.0F, -8.0F, 0.0F, -0.1745F, 0.0F));

		PartDefinition cheek_l_r1 = head.addOrReplaceChild("cheek_l_r1", CubeListBuilder.create().texOffs(96, 245).addBox(-2.0F, -7.0F, -1.0F, 3.0F, 7.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, 4.0F, -8.0F, 0.0F, 0.1745F, 0.0F));

		PartDefinition snout_tip_r1 = head.addOrReplaceChild("snout_tip_r1", CubeListBuilder.create().texOffs(264, 38).addBox(-7.0F, -5.0F, -1.0F, 8.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, 3.0F, -21.0F, -0.0698F, 0.0F, 0.0F));

		PartDefinition snout_bridge_r1 = head.addOrReplaceChild("snout_bridge_r1", CubeListBuilder.create().texOffs(236, 168).addBox(-7.0F, -3.0F, -1.0F, 8.0F, 3.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, -3.0F, -15.0F, -0.2094F, 0.0F, 0.0F));

		PartDefinition skull_crown_r1 = head.addOrReplaceChild("skull_crown_r1", CubeListBuilder.create().texOffs(166, 112).addBox(-11.0F, -3.0F, -1.0F, 12.0F, 3.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, -6.0F, -4.0F, 0.1047F, 0.0F, 0.0F));

		PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(230, 40).addBox(-5.0F, -1.0F, -5.0F, 10.0F, 4.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(262, 28).addBox(-4.0F, -0.5F, -11.0F, 8.0F, 3.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(54, 122).addBox(-3.8F, -2.3F, -12.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(50, 139).addBox(-4.4F, -2.0F, -9.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(50, 136).addBox(2.8F, -2.3F, -12.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(50, 142).addBox(3.4F, -2.0F, -9.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 4.0F, -4.0F));

		PartDefinition fang_bot_r_r1 = jaw.addOrReplaceChild("fang_bot_r_r1", CubeListBuilder.create().texOffs(54, 118).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(54, 114).addBox(-5.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, -0.5F, -14.5F, 0.0873F, 0.0F, 0.0F));

		PartDefinition tongue_r1 = jaw.addOrReplaceChild("tongue_r1", CubeListBuilder.create().texOffs(260, 0).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.5F, -0.2F, -11.0F, -0.0524F, 0.0F, 0.0F));

		PartDefinition jaw_tip_r1 = jaw.addOrReplaceChild("jaw_tip_r1", CubeListBuilder.create().texOffs(264, 78).addBox(-5.0F, -3.0F, -1.0F, 6.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 2.0F, -15.5F, 0.1047F, 0.0F, 0.0F));

		PartDefinition neck = leviathan.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(0, 110).addBox(-6.0F, -5.5F, -1.0F, 12.0F, 11.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(162, 201).addBox(-7.5F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(194, 201).addBox(5.5F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(106, 137).addBox(-8.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 141).addBox(7.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 8.0F));

		PartDefinition neck_web_r1 = neck.addOrReplaceChild("neck_web_r1", CubeListBuilder.create().texOffs(124, 245).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -5.0F, 3.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition neck_spine_2_r1 = neck.addOrReplaceChild("neck_spine_2_r1", CubeListBuilder.create().texOffs(130, 187).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.5F, 9.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition neck_spine_1_r1 = neck.addOrReplaceChild("neck_spine_1_r1", CubeListBuilder.create().texOffs(242, 272).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.5F, 2.0F, 0.4451F, 0.0F, 0.0F));

		PartDefinition neck_belly_2_r1 = neck.addOrReplaceChild("neck_belly_2_r1", CubeListBuilder.create().texOffs(254, 60).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.0F, 7.5F, 0.0698F, 0.0F, 0.0F));

		PartDefinition neck_belly_1_r1 = neck.addOrReplaceChild("neck_belly_1_r1", CubeListBuilder.create().texOffs(254, 51).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.0F, 0.5F, 0.0698F, 0.0F, 0.0F));

		PartDefinition body_1 = leviathan.addOrReplaceChild("body_1", CubeListBuilder.create().texOffs(0, 82).addBox(-7.0F, -6.5F, -1.0F, 14.0F, 13.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(0, 198).addBox(-8.5F, -4.5F, -0.5F, 2.0F, 9.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(130, 201).addBox(6.5F, -4.5F, -0.5F, 2.0F, 9.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(98, 150).addBox(-9.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(98, 154).addBox(8.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 22.0F));

		PartDefinition b1_fin_r_r1 = body_1.addOrReplaceChild("b1_fin_r_r1", CubeListBuilder.create().texOffs(258, 226).addBox(-6.0F, -1.0F, -1.0F, 7.0F, 1.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.3F, 1.9F, 4.5F, 0.0F, -0.3142F, -0.4363F));

		PartDefinition b1_fin_l_r1 = body_1.addOrReplaceChild("b1_fin_l_r1", CubeListBuilder.create().texOffs(64, 256).addBox(-6.0F, -1.0F, -1.0F, 7.0F, 1.0F, 9.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-9.0F, 4.0F, 3.0F, 0.0F, 0.3142F, 0.4363F));

		PartDefinition b1_web_r1 = body_1.addOrReplaceChild("b1_web_r1", CubeListBuilder.create().texOffs(262, 11).addBox(0.0F, -6.0F, -1.0F, 1.0F, 6.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -6.0F, 3.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition b1_spine_2_r1 = body_1.addOrReplaceChild("b1_spine_2_r1", CubeListBuilder.create().texOffs(142, 171).addBox(-1.0F, -8.0F, -1.0F, 2.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.5F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b1_spine_1_r1 = body_1.addOrReplaceChild("b1_spine_1_r1", CubeListBuilder.create().texOffs(58, 82).addBox(-1.0F, -8.0F, -1.0F, 2.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.5F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition b1_belly_2_r1 = body_1.addOrReplaceChild("b1_belly_2_r1", CubeListBuilder.create().texOffs(30, 247).addBox(-10.0F, -2.0F, -1.0F, 11.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.5F, 8.0F, 7.5F, 0.0524F, 0.0F, 0.0F));

		PartDefinition b1_belly_1_r1 = body_1.addOrReplaceChild("b1_belly_1_r1", CubeListBuilder.create().texOffs(246, 119).addBox(-10.0F, -2.0F, -1.0F, 11.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.5F, 8.0F, 0.5F, 0.0524F, 0.0F, 0.0F));

		PartDefinition arm_l = body_1.addOrReplaceChild("arm_l", CubeListBuilder.create(), PartPose.offset(-7.0F, 4.0F, 3.0F));

		PartDefinition arm_l_web3_r1 = arm_l.addOrReplaceChild("arm_l_web3_r1", CubeListBuilder.create().texOffs(150, 95).addBox(1.0F, 0.0F, 0.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-13.0F, 5.8F, -7.0F, 0.547F, 0.314F, 0.4634F));

		PartDefinition arm_l_web2_r1 = arm_l.addOrReplaceChild("arm_l_web2_r1", CubeListBuilder.create().texOffs(140, 95).addBox(-2.0F, 0.0F, 1.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-13.0F, 6.2F, -8.2F, 0.0348F, 0.7204F, -0.2206F));

		PartDefinition arm_l_web1_r1 = arm_l.addOrReplaceChild("arm_l_web1_r1", CubeListBuilder.create().texOffs(58, 94).addBox(-2.0F, 0.0F, -1.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-12.2F, 5.9F, -4.0F, -0.7418F, -1.7453F, 0.6109F));

		PartDefinition arm_l_claw_3_r1 = arm_l.addOrReplaceChild("arm_l_claw_3_r1", CubeListBuilder.create().texOffs(168, 283).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-12.2F, 6.5F, -4.0F, -0.7418F, -1.7453F, 0.6109F));

		PartDefinition arm_l_claw_2_r1 = arm_l.addOrReplaceChild("arm_l_claw_2_r1", CubeListBuilder.create().texOffs(96, 239).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-13.0F, 6.8F, -7.0F, -0.1658F, 0.6632F, -0.5672F));

		PartDefinition arm_l_claw_1_r1 = arm_l.addOrReplaceChild("arm_l_claw_1_r1", CubeListBuilder.create().texOffs(282, 236).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-10.5F, 6.5F, -8.0F, 0.0436F, -0.3927F, 1.9199F));

		PartDefinition arm_l_forearm_r1 = arm_l.addOrReplaceChild("arm_l_forearm_r1", CubeListBuilder.create().texOffs(266, 244).addBox(-2.0F, -3.0F, -1.0F, 3.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.5F, 2.5F, -5.0F, -1.7453F, 0.4363F, 0.6109F));

		PartDefinition arm_l_shoulder_r1 = arm_l.addOrReplaceChild("arm_l_shoulder_r1", CubeListBuilder.create().texOffs(144, 264).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 1.5F, -1.0F, -0.8727F, -1.7453F, 0.4363F));

		PartDefinition arm_r2 = body_1.addOrReplaceChild("arm_r2", CubeListBuilder.create(), PartPose.offset(7.0F, 4.0F, 3.0F));

		PartDefinition arm_r_web4_r1 = arm_r2.addOrReplaceChild("arm_r_web4_r1", CubeListBuilder.create().texOffs(236, 181).addBox(-3.0F, 0.0F, 0.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, 5.8F, -7.0F, 0.547F, -0.314F, -0.4634F));

		PartDefinition arm_r_web3_r1 = arm_r2.addOrReplaceChild("arm_r_web3_r1", CubeListBuilder.create().texOffs(114, 220).addBox(0.0F, 0.0F, 1.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, 6.2F, -8.2F, 0.0348F, -0.7204F, 0.2206F));

		PartDefinition arm_r_web_r1 = arm_r2.addOrReplaceChild("arm_r_web_r1", CubeListBuilder.create().texOffs(130, 198).addBox(0.0F, 0.0F, -1.0F, 2.0F, 0.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(12.2F, 5.9F, -4.0F, -0.7418F, 1.7453F, -0.6109F));

		PartDefinition arm_r_claw_4_r1 = arm_r2.addOrReplaceChild("arm_r_claw_4_r1", CubeListBuilder.create().texOffs(188, 283).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(12.2F, 6.5F, -4.0F, -0.7418F, 1.7453F, -0.6109F));

		PartDefinition arm_r_claw_3_r1 = arm_r2.addOrReplaceChild("arm_r_claw_3_r1", CubeListBuilder.create().texOffs(282, 122).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(13.0F, 6.8F, -7.0F, -0.1658F, -0.6632F, 0.5672F));

		PartDefinition arm_r_claw__r1 = arm_r2.addOrReplaceChild("arm_r_claw__r1", CubeListBuilder.create().texOffs(178, 283).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(10.5F, 6.5F, -8.0F, 0.0436F, 0.3927F, -1.9199F));

		PartDefinition arm_r_forearm_r1 = arm_r2.addOrReplaceChild("arm_r_forearm_r1", CubeListBuilder.create().texOffs(266, 253).addBox(-1.0F, -3.0F, -1.0F, 3.0F, 3.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.5F, 2.5F, -5.0F, -1.7453F, -0.4363F, -0.6109F));

		PartDefinition arm_r_shoulder_r1 = arm_r2.addOrReplaceChild("arm_r_shoulder_r1", CubeListBuilder.create().texOffs(264, 146).addBox(-1.0F, -4.0F, -1.0F, 4.0F, 4.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 1.5F, -1.0F, -0.8727F, 1.7453F, -0.4363F));

		PartDefinition body_2 = leviathan.addOrReplaceChild("body_2", CubeListBuilder.create().texOffs(82, 0).addBox(-6.5F, -6.0F, -1.0F, 13.0F, 12.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(202, 148).addBox(-8.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(82, 204).addBox(6.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(98, 158).addBox(-8.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(98, 162).addBox(7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 36.0F));

		PartDefinition b2_web_r1 = body_2.addOrReplaceChild("b2_web_r1", CubeListBuilder.create().texOffs(0, 263).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -5.5F, 3.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition b2_spine_2_r1 = body_2.addOrReplaceChild("b2_spine_2_r1", CubeListBuilder.create().texOffs(272, 166).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 9.5F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b2_spine_1_r1 = body_2.addOrReplaceChild("b2_spine_1_r1", CubeListBuilder.create().texOffs(80, 266).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 2.5F, 0.4887F, 0.0F, 0.0F));

		PartDefinition b2_belly_2_r1 = body_2.addOrReplaceChild("b2_belly_2_r1", CubeListBuilder.create().texOffs(258, 181).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 7.5F, 0.0524F, 0.0F, 0.0F));

		PartDefinition b2_belly_1_r1 = body_2.addOrReplaceChild("b2_belly_1_r1", CubeListBuilder.create().texOffs(30, 256).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 0.5F, 0.0F, 0.0F, -0.0524F));

		PartDefinition body_3 = leviathan.addOrReplaceChild("body_3", CubeListBuilder.create().texOffs(82, 27).addBox(-6.5F, -6.0F, -1.0F, 13.0F, 12.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(32, 205).addBox(-8.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(214, 88).addBox(6.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(82, 189).addBox(-8.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(82, 193).addBox(7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 51.0F));

		PartDefinition b2_web_r2 = body_3.addOrReplaceChild("b2_web_r2", CubeListBuilder.create().texOffs(96, 263).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -5.5F, 3.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition b3_spine_3_r1 = body_3.addOrReplaceChild("b3_spine_3_r1", CubeListBuilder.create().texOffs(180, 272).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 9.5F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b2_spine_2_r2 = body_3.addOrReplaceChild("b2_spine_2_r2", CubeListBuilder.create().texOffs(168, 272).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 2.5F, 0.4887F, 0.0F, 0.0F));

		PartDefinition b3_belly_3_r1 = body_3.addOrReplaceChild("b3_belly_3_r1", CubeListBuilder.create().texOffs(258, 199).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 7.5F, 0.0524F, 0.0F, 0.0F));

		PartDefinition b2_belly_2_r2 = body_3.addOrReplaceChild("b2_belly_2_r2", CubeListBuilder.create().texOffs(258, 190).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 0.5F, 0.0F, 0.0F, -0.0524F));

		PartDefinition body_4 = leviathan.addOrReplaceChild("body_4", CubeListBuilder.create().texOffs(58, 98).addBox(-6.5F, -6.0F, -1.0F, 13.0F, 12.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(214, 110).addBox(-8.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 221).addBox(6.0F, -4.0F, -0.5F, 2.0F, 8.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(82, 197).addBox(-8.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(208, 127).addBox(7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 66.0F));

		PartDefinition b2_web_r3 = body_4.addOrReplaceChild("b2_web_r3", CubeListBuilder.create().texOffs(120, 263).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -5.5F, 3.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition b4_spine_4_r1 = body_4.addOrReplaceChild("b4_spine_4_r1", CubeListBuilder.create().texOffs(204, 272).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 9.5F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b3_spine_3_r2 = body_4.addOrReplaceChild("b3_spine_3_r2", CubeListBuilder.create().texOffs(192, 272).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -5.0F, 2.5F, 0.4887F, 0.0F, 0.0F));

		PartDefinition b4_belly_4_r1 = body_4.addOrReplaceChild("b4_belly_4_r1", CubeListBuilder.create().texOffs(258, 217).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 7.5F, 0.0524F, 0.0F, 0.0F));

		PartDefinition b3_belly_3_r2 = body_4.addOrReplaceChild("b3_belly_3_r2", CubeListBuilder.create().texOffs(258, 208).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, 0.5F, 0.0F, 0.0F, -0.0524F));

		PartDefinition body_5 = leviathan.addOrReplaceChild("body_5", CubeListBuilder.create().texOffs(114, 98).addBox(-5.5F, -5.0F, -1.0F, 11.0F, 10.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(154, 169).addBox(-4.0F, 4.5F, -0.5F, 8.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(190, 51).addBox(-7.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(222, 51).addBox(5.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(98, 166).addBox(-7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(90, 173).addBox(6.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 81.0F));

		PartDefinition b3_fin_r_r1 = body_5.addOrReplaceChild("b3_fin_r_r1", CubeListBuilder.create().texOffs(264, 158).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.5F, 3.0F, 4.0F, 0.0F, -0.3142F, -0.384F));

		PartDefinition b3_fin_l_r1 = body_5.addOrReplaceChild("b3_fin_l_r1", CubeListBuilder.create().texOffs(258, 236).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, 3.0F, 3.0F, 0.0F, 0.3142F, 0.384F));

		PartDefinition b3_spine_2_r1 = body_5.addOrReplaceChild("b3_spine_2_r1", CubeListBuilder.create().texOffs(266, 273).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b3_spine_1_r1 = body_5.addOrReplaceChild("b3_spine_1_r1", CubeListBuilder.create().texOffs(254, 273).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition body_6 = leviathan.addOrReplaceChild("body_6", CubeListBuilder.create().texOffs(114, 123).addBox(-5.5F, -5.0F, -1.0F, 11.0F, 10.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(98, 171).addBox(-4.0F, 4.5F, -0.5F, 8.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(162, 223).addBox(-7.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(194, 223).addBox(5.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(90, 177).addBox(-7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(90, 181).addBox(6.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 96.0F));

		PartDefinition b3_spine_3_r3 = body_6.addOrReplaceChild("b3_spine_3_r3", CubeListBuilder.create().texOffs(36, 274).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b3_spine_2_r2 = body_6.addOrReplaceChild("b3_spine_2_r2", CubeListBuilder.create().texOffs(24, 274).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition body_7 = leviathan.addOrReplaceChild("body_7", CubeListBuilder.create().texOffs(54, 125).addBox(-5.5F, -5.0F, -1.0F, 11.0F, 10.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(46, 173).addBox(-4.0F, 4.5F, -0.5F, 8.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(114, 224).addBox(-7.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(64, 226).addBox(5.0F, -3.5F, -0.5F, 2.0F, 7.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(124, 220).addBox(-7.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(108, 239).addBox(6.7F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 111.0F));

		PartDefinition b4_spine_4_r2 = body_7.addOrReplaceChild("b4_spine_4_r2", CubeListBuilder.create().texOffs(274, 87).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b3_spine_3_r4 = body_7.addOrReplaceChild("b3_spine_3_r4", CubeListBuilder.create().texOffs(48, 274).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition body_8 = leviathan.addOrReplaceChild("body_8", CubeListBuilder.create().texOffs(0, 136).addBox(-5.0F, -4.5F, -1.0F, 10.0F, 9.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(0, 182).addBox(-3.5F, 4.0F, -1.0F, 7.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(226, 184).addBox(-6.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(226, 204).addBox(4.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(246, 128).addBox(-7.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 125).addBox(6.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 126.0F));

		PartDefinition b4_fin_l_r1 = body_8.addOrReplaceChild("b4_fin_l_r1", CubeListBuilder.create().texOffs(192, 264).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, 3.0F, 2.0F, 0.0F, 0.3142F, 0.384F));

		PartDefinition b4_spine_2_r1 = body_8.addOrReplaceChild("b4_spine_2_r1", CubeListBuilder.create().texOffs(276, 128).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b4_spine_1_r1 = body_8.addOrReplaceChild("b4_spine_1_r1", CubeListBuilder.create().texOffs(60, 275).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition b4_fin_r_r1 = body_8.addOrReplaceChild("b4_fin_r_r1", CubeListBuilder.create().texOffs(168, 264).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(9.5F, 3.0F, 3.0F, 0.0F, -0.3142F, -0.384F));

		PartDefinition body_9 = leviathan.addOrReplaceChild("body_9", CubeListBuilder.create().texOffs(138, 0).addBox(-5.0F, -4.5F, -1.0F, 10.0F, 9.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(142, 185).addBox(-3.5F, 4.0F, -1.0F, 7.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(226, 224).addBox(-6.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(32, 227).addBox(4.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(252, 128).addBox(-7.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 129).addBox(6.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 141.0F));

		PartDefinition b4_spine_3_r1 = body_9.addOrReplaceChild("b4_spine_3_r1", CubeListBuilder.create().texOffs(156, 276).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b4_spine_2_r2 = body_9.addOrReplaceChild("b4_spine_2_r2", CubeListBuilder.create().texOffs(144, 276).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition body_10 = leviathan.addOrReplaceChild("body_10", CubeListBuilder.create().texOffs(138, 24).addBox(-5.0F, -4.5F, -1.0F, 10.0F, 9.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(184, 185).addBox(-3.5F, 4.0F, -1.0F, 7.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(228, 0).addBox(-6.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(230, 20).addBox(4.5F, -3.0F, -1.0F, 2.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(258, 128).addBox(-7.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 133).addBox(6.2F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 156.0F));

		PartDefinition b4_spine_4_r3 = body_10.addOrReplaceChild("b4_spine_4_r3", CubeListBuilder.create().texOffs(84, 277).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b4_spine_3_r2 = body_10.addOrReplaceChild("b4_spine_3_r2", CubeListBuilder.create().texOffs(72, 277).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 2.0F, 0.4887F, 0.0F, 0.0F));

		PartDefinition body_11 = leviathan.addOrReplaceChild("body_11", CubeListBuilder.create().texOffs(140, 72).addBox(-4.5F, -4.0F, -1.0F, 9.0F, 8.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(188, 19).addBox(-3.0F, 3.5F, -1.0F, 6.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(234, 148).addBox(-5.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(0, 243).addBox(4.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(264, 128).addBox(-5.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(270, 128).addBox(4.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 171.0F));

		PartDefinition b5_fin_l_r1 = body_11.addOrReplaceChild("b5_fin_l_r1", CubeListBuilder.create().texOffs(240, 264).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-6.0F, 3.0F, 2.0F, 0.0F, 0.3142F, 0.384F));

		PartDefinition b5_fin_r_r1 = body_11.addOrReplaceChild("b5_fin_r_r1", CubeListBuilder.create().texOffs(216, 264).addBox(-4.0F, -1.0F, -1.0F, 5.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(8.5F, 3.0F, 3.0F, 0.0F, -0.3142F, -0.384F));

		PartDefinition b5_spine_2_r1 = body_11.addOrReplaceChild("b5_spine_2_r1", CubeListBuilder.create().texOffs(96, 279).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b5_spine_1_r1 = body_11.addOrReplaceChild("b5_spine_1_r1", CubeListBuilder.create().texOffs(12, 279).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 2.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition body_12 = leviathan.addOrReplaceChild("body_12", CubeListBuilder.create().texOffs(106, 148).addBox(-4.5F, -4.0F, -1.0F, 9.0F, 8.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(188, 72).addBox(-3.0F, 3.5F, -1.0F, 6.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(146, 244).addBox(-5.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(176, 244).addBox(4.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(272, 177).addBox(-5.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(278, 177).addBox(4.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 186.0F));

		PartDefinition b5_spine_3_r1 = body_12.addOrReplaceChild("b5_spine_3_r1", CubeListBuilder.create().texOffs(116, 279).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b5_spine_2_r2 = body_12.addOrReplaceChild("b5_spine_2_r2", CubeListBuilder.create().texOffs(106, 279).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 2.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition body_13 = leviathan.addOrReplaceChild("body_13", CubeListBuilder.create().texOffs(50, 150).addBox(-4.5F, -4.0F, -1.0F, 9.0F, 8.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(42, 189).addBox(-3.0F, 3.5F, -1.0F, 6.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(206, 244).addBox(-5.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(236, 244).addBox(4.2F, -3.0F, -1.0F, 1.0F, 6.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(136, 279).addBox(-5.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(246, 282).addBox(4.8F, -2.0F, 5.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 201.0F));

		PartDefinition b5_spine_4_r1 = body_13.addOrReplaceChild("b5_spine_4_r1", CubeListBuilder.create().texOffs(216, 280).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 9.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition b5_spine_3_r2 = body_13.addOrReplaceChild("b5_spine_3_r2", CubeListBuilder.create().texOffs(126, 279).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.0F, 2.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition tail_1 = leviathan.addOrReplaceChild("tail_1", CubeListBuilder.create().texOffs(0, 160).addBox(-4.0F, -3.5F, -1.0F, 8.0F, 7.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(190, 35).addBox(-3.0F, 3.0F, -0.5F, 6.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(136, 283).addBox(3.8F, -2.0F, 6.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(198, 283).addBox(3.8F, -2.0F, 6.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 204.0F));

		PartDefinition t1_spine_r1 = tail_1.addOrReplaceChild("t1_spine_r1", CubeListBuilder.create().texOffs(278, 280).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -3.5F, 5.0F, 0.5236F, 0.0F, 0.0F));

		PartDefinition tail_2 = leviathan.addOrReplaceChild("tail_2", CubeListBuilder.create().texOffs(166, 127).addBox(-3.0F, -3.0F, -1.0F, 6.0F, 6.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(208, 132).addBox(-2.0F, 2.5F, -0.5F, 4.0F, 2.0F, 14.0F, new CubeDeformation(0.0F))
		.texOffs(106, 145).addBox(-3.8F, -1.0F, 6.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(160, 95).addBox(2.8F, -1.0F, 6.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 218.0F));

		PartDefinition t2_fin_r_r1 = tail_2.addOrReplaceChild("t2_fin_r_r1", CubeListBuilder.create().texOffs(264, 69).addBox(-5.0F, -1.0F, -1.0F, 6.0F, 1.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(7.7F, 2.0F, 4.4F, 0.0F, -0.3142F, -0.3491F));

		PartDefinition t2_fin_l_r1 = tail_2.addOrReplaceChild("t2_fin_l_r1", CubeListBuilder.create().texOffs(66, 247).addBox(-5.0F, -1.0F, -1.0F, 6.0F, 1.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.0F, 2.0F, 3.0F, 0.0F, 0.3142F, 0.3491F));

		PartDefinition t2_spine_r1 = tail_2.addOrReplaceChild("t2_spine_r1", CubeListBuilder.create().texOffs(282, 113).addBox(0.0F, -5.0F, -1.0F, 1.0F, 5.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -2.0F, 5.0F, 0.5585F, 0.0F, 0.0F));

		PartDefinition tail_3 = leviathan.addOrReplaceChild("tail_3", CubeListBuilder.create().texOffs(188, 0).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(82, 201).addBox(-2.8F, -1.0F, 6.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(246, 181).addBox(1.8F, -1.0F, 6.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 232.0F));

		PartDefinition t3_spine_r1 = tail_3.addOrReplaceChild("t3_spine_r1", CubeListBuilder.create().texOffs(226, 282).addBox(0.0F, -4.0F, -1.0F, 1.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, -1.0F, 5.0F, 0.6109F, 0.0F, 0.0F));

		PartDefinition tail_4 = leviathan.addOrReplaceChild("tail_4", CubeListBuilder.create().texOffs(140, 48).addBox(-1.5F, -1.0F, -1.0F, 3.0F, 2.0F, 22.0F, new CubeDeformation(0.0F))
		.texOffs(0, 56).addBox(-4.5F, -0.5F, 20.0F, 11.0F, 1.0F, 25.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 246.0F));

		PartDefinition caudal_bot_2_r1 = tail_4.addOrReplaceChild("caudal_bot_2_r1", CubeListBuilder.create().texOffs(0, 28).addBox(-8.0F, 0.0F, 2.0F, 14.0F, 1.0F, 27.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-10.0F, -0.5F, 10.0F, 0.0F, -0.1396F, 0.0F));

		PartDefinition caudal_bot_1_r1 = tail_4.addOrReplaceChild("caudal_bot_1_r1", CubeListBuilder.create().texOffs(72, 77).addBox(-7.0F, 0.0F, -1.0F, 14.0F, 1.0F, 20.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, -0.5F, -1.0F, 0.0F, -0.3142F, 0.0F));

		PartDefinition caudal_top_2_r1 = tail_4.addOrReplaceChild("caudal_top_2_r1", CubeListBuilder.create().texOffs(0, 0).addBox(0.0F, 0.0F, 2.0F, 14.0F, 1.0F, 27.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.5F, -0.5F, 11.0F, 0.0F, 0.1396F, 0.0F));

		PartDefinition caudal_top_1_r1 = tail_4.addOrReplaceChild("caudal_top_1_r1", CubeListBuilder.create().texOffs(72, 56).addBox(0.0F, 0.0F, -1.0F, 14.0F, 1.0F, 20.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -0.5F, -1.0F, 0.0F, 0.3142F, 0.0F));

		return LayerDefinition.create(meshdefinition, 512, 512);
	}

	    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        if(full)animateDeluge(ageInTicks,.45F,0,.5F,1);
        else animate(ageInTicks, .15F + .22F * (float)Math.sin(ageInTicks * .35F));
    }

    public void animate(float age, float gape) {
        jaw.xRot = gape;
        float stroke = (float)Math.sin(age * .55F);
        arm_l.xRot = -.07F + .14F * stroke;
        arm_r2.xRot = -.07F + .14F * (float)Math.sin(age * .55F + .65F);
        arm_l.zRot = .07F + .11F * stroke;
        arm_r2.zRot = -.07F - .11F * (float)Math.sin(age * .55F + .65F);
        arm_l.yRot = .08F + .09F * stroke;
        arm_r2.yRot = -.08F - .09F * stroke;
    }

    /** Complete exported anatomy, with a gentle travelling wave through its independent joints. */
    public void animateDeluge(float age,float gape,float scan,float spread,float swim) {
        jaw.xRot=gape;
        head.yRot=scan*.13F*(float)Math.sin(age*.20F);
        head.xRot=scan*.075F*(float)Math.sin(age*.17F+.4F);
        head.zRot=swim*.025F*(float)Math.sin(age*.18F);
        for(int i=1;i<sections.length;i++){
            float phase=age*.26F-i*.63F;
            float amp=(.019F+.017F*i/(sections.length-1))*swim;
            sections[i].yRot=amp*(float)Math.sin(phase);
            sections[i].xRot=amp*.65F*(float)Math.cos(phase);
            sections[i].zRot=amp*.45F*(float)Math.sin(phase+.7F);
        }
        float stroke=.12F*swim*(float)Math.sin(age*.32F);
        arm_l.zRot=.30F*spread+stroke;arm_r2.zRot=-.30F*spread-stroke;
        arm_l.yRot=.18F*spread+stroke;arm_r2.yRot=-.18F*spread-stroke;
        arm_l.xRot=-.20F*spread+stroke;arm_r2.xRot=-.20F*spread-stroke;
    }

    public void renderDelugeSection(int section,PoseStack pose,VertexConsumer out,int light,int overlay,int color){
        if(!full||section<0||section>=sections.length)throw new IllegalArgumentException("Complete Leviathan segment");
        ModelPart part=sections[section];
        pose.pushPose();
        pose.translate(-part.x/16F,-part.y/16F,-part.z/16F);
        part.render(pose,out,light,overlay,color);
        pose.popPose();
    }
    public int sectionCount(){return sections.length;}

    /** The exported sections are siblings. Render them in separate curved frames,
     * cancelling each exported pivot but preserving all of its child geometry. */
    public void renderSection(int section, PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        ModelPart part = switch (section) {
            case 0 -> head;
            case 1 -> neck;
            case 2 -> body_1;
            case 3 -> body_2;
            case 4 -> body_3;
            default -> throw new IllegalArgumentException("Only the front half is visible");
        };
        pose.pushPose();
        pose.translate(-part.x / 16F, -part.y / 16F, -part.z / 16F);
        if (section == 2) {
            // The torso can elongate, but the two claws retain their original proportions.
            arm_l.visible = false;
            arm_r2.visible = false;
        }
        part.render(pose, out, light, overlay, color);
        if (section == 2) {
            arm_l.visible = true;
            arm_r2.visible = true;
        }
        pose.popPose();
    }

    public void renderClaws(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        pose.pushPose();
        pose.translate(0,0,-3 / 16F);
        arm_l.render(pose,out,light,overlay,color);
        arm_r2.render(pose,out,light,overlay,color);
        pose.popPose();
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
        leviathan.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
    }
}