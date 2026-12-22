package com.arcanegrimoires.client.model;

// Geometry exported from Blockbench 5.2.4.
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ThornBeast.Strike;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ThornBeastArmorModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ArcaneGrimoires.id("thorn_beast_armor"), "main");
	private final ModelPart body;
	private final ModelPart right_arm;
	private final ModelPart left_arm;
	private final ModelPart whip_right;
	private final ModelPart whip_left;
	private final ModelPart right_leg;
	private final ModelPart left_leg;
	private final ModelPart[] tails;
	private final ModelPart[] rightVine, leftVine;

	public ThornBeastArmorModel(ModelPart root) {
		this.body = root.getChild("body");
		this.right_arm = root.getChild("right_arm");
		this.whip_right = right_arm.getChild("whip_right");
		this.left_arm = root.getChild("left_arm");
		this.whip_left = left_arm.getChild("whip_left");
		this.right_leg = root.getChild("right_leg");
		this.left_leg = root.getChild("left_leg");
		this.tails = new ModelPart[]{body.getChild("tail_root_r2_r1"), body.getChild("tail_root_r1_r1"),
				body.getChild("tail_root_c2_r1"), body.getChild("tail_root_c1_r1"),
				body.getChild("tail_root_l2_r1"), body.getChild("tail_root_l1_r1")};
		this.rightVine = new ModelPart[]{whip_right.getChild("l_whip_7_r1"), whip_right.getChild("l_whip_8_r1"),
				whip_right.getChild("l_whip_tip_r1")};
		this.leftVine = new ModelPart[]{whip_left.getChild("r_whip_6_r1"), whip_left.getChild("r_whip_7_r1"),
				whip_left.getChild("r_whip_tip_r1")};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create().texOffs(24, 76).addBox(-4.5F, 9.0F, -2.5F, 9.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(96, 63).addBox(-4.2F, 0.0F, 1.5F, 3.0F, 11.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(98, 0).addBox(1.2F, 0.0F, 1.5F, 3.0F, 11.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(108, 89).addBox(-3.5F, 2.0F, -3.1F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(108, 92).addBox(0.8F, 4.5F, -3.1F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(108, 95).addBox(-2.8F, 7.0F, -3.1F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(40, 83).addBox(-5.6F, 5.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(46, 83).addBox(4.6F, 7.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition tail_root_r2_r1 = body.addOrReplaceChild("tail_root_r2_r1", CubeListBuilder.create().texOffs(26, 14).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.5F, 8.0F, 7.0F, 0.0F, 0.384F, 0.0F));

		PartDefinition tail_root_r1_r1 = body.addOrReplaceChild("tail_root_r1_r1", CubeListBuilder.create().texOffs(0, 63).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, 14.0F, 3.0F, 0.9599F, 0.3142F, 0.0F));

		PartDefinition tail_root_l2_r1 = body.addOrReplaceChild("tail_root_l2_r1", CubeListBuilder.create().texOffs(0, 14).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.5F, 8.0F, 7.0F, 0.0F, -0.384F, 0.0F));

		PartDefinition tail_root_l1_r1 = body.addOrReplaceChild("tail_root_l1_r1", CubeListBuilder.create().texOffs(54, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, 14.0F, 3.0F, 0.9599F, -0.3142F, 0.0F));

		PartDefinition tail_root_c2_r1 = body.addOrReplaceChild("tail_root_c2_r1", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 12.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 8.0F, 7.0F, -0.7854F, -0.1396F, 0.0F));

		PartDefinition tail_root_c1_r1 = body.addOrReplaceChild("tail_root_c1_r1", CubeListBuilder.create().texOffs(52, 52).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 14.0F, 3.0F, 0.9599F, 0.0F, 0.0F));

		PartDefinition chest_band_4_r1 = body.addOrReplaceChild("chest_band_4_r1", CubeListBuilder.create().texOffs(52, 45).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 8.0F, -1.5F, 0.0F, 0.0F, 0.3142F));

		PartDefinition chest_band_3_r1 = body.addOrReplaceChild("chest_band_3_r1", CubeListBuilder.create().texOffs(52, 38).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 7.5F, -1.5F, 0.0F, 0.0F, -0.3142F));

		PartDefinition chest_band_2_r1 = body.addOrReplaceChild("chest_band_2_r1", CubeListBuilder.create().texOffs(52, 31).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 4.5F, -1.6F, 0.0F, 0.0F, 0.3491F));

		PartDefinition chest_band_1_r1 = body.addOrReplaceChild("chest_band_1_r1", CubeListBuilder.create().texOffs(52, 24).addBox(-9.0F, -2.0F, -1.0F, 10.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 4.0F, -1.5F, 0.0F, 0.0F, -0.3491F));

		// Map the export's positive-X arm to the player's left, keeping its UVs.
		PartDefinition right_arm = partdefinition.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(76, 76).addBox(-1.0F, -2.5F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(16, 87).addBox(3.1F, 4.0F, -0.5F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(5.0F, 2.0F, 0.0F));

		PartDefinition r_arm_sprout2_r1 = right_arm.addOrReplaceChild("r_arm_sprout2_r1", CubeListBuilder.create().texOffs(96, 103).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 0.0F, -3.1F, 0.2618F, -1.5272F, 0.0436F));

		PartDefinition r_arm_sprout1_r1 = right_arm.addOrReplaceChild("r_arm_sprout1_r1", CubeListBuilder.create().texOffs(16, 91).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 5.0F, 2.5F, 0.2618F, -1.5272F, 0.0436F));

		PartDefinition r_thorn_wr12_r1 = right_arm.addOrReplaceChild("r_thorn_wr12_r1", CubeListBuilder.create().texOffs(48, 104).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 13.0F, 1.5F, 0.4034F, -1.1267F, 0.6177F));

		PartDefinition r_thorn_wr11_r1 = right_arm.addOrReplaceChild("r_thorn_wr11_r1", CubeListBuilder.create().texOffs(32, 104).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, 11.0F, 1.5F, -1.0385F, -0.6782F, 2.276F));

		PartDefinition r_thorn_wr10_r1 = right_arm.addOrReplaceChild("r_thorn_wr10_r1", CubeListBuilder.create().texOffs(102, 103).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 8.0F, -0.5F, 0.2223F, -1.1536F, 0.8169F));

		PartDefinition r_thorn_wr9_r1 = right_arm.addOrReplaceChild("r_thorn_wr9_r1", CubeListBuilder.create().texOffs(88, 103).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 4.0F, -0.5F, -0.8878F, -0.8942F, 2.0647F));

		PartDefinition r_thorn_wr8_r1 = right_arm.addOrReplaceChild("r_thorn_wr8_r1", CubeListBuilder.create().texOffs(24, 103).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 1.0F, -2.5F, -0.273F, -1.1479F, 1.3572F));

		PartDefinition r_thorn_wr7_r1 = right_arm.addOrReplaceChild("r_thorn_wr7_r1", CubeListBuilder.create().texOffs(16, 103).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, -2.0F, -2.5F, -1.4748F, -0.6782F, 2.276F));

		PartDefinition r_thorn_wr6_r1 = right_arm.addOrReplaceChild("r_thorn_wr6_r1", CubeListBuilder.create().texOffs(48, 102).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, -2.0F, 2.5F, 1.304F, -0.6265F, -0.751F));

		PartDefinition r_thorn_wr5_r1 = right_arm.addOrReplaceChild("r_thorn_wr5_r1", CubeListBuilder.create().texOffs(100, 60).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -1.0F, 2.5F, 1.591F, -1.475F, -0.9512F));

		PartDefinition r_thorn_wr4_r1 = right_arm.addOrReplaceChild("r_thorn_wr4_r1", CubeListBuilder.create().texOffs(100, 58).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 1.0F, 2.5F, 2.9371F, -1.0802F, -2.3208F));

		PartDefinition r_thorn_wr3_r1 = right_arm.addOrReplaceChild("r_thorn_wr3_r1", CubeListBuilder.create().texOffs(96, 83).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 7.0F, 3.5F, -2.656F, -0.8905F, 2.8587F));

		PartDefinition r_thorn_wr2_r1 = right_arm.addOrReplaceChild("r_thorn_wr2_r1", CubeListBuilder.create().texOffs(90, 49).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 13.0F, 5.5F, -1.7443F, -1.2681F, 1.8588F));

		PartDefinition r_thorn_wr1_r1 = right_arm.addOrReplaceChild("r_thorn_wr1_r1", CubeListBuilder.create().texOffs(82, 49).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, 13.0F, 5.5F, 0.0F, -0.5236F, 0.1745F));

		PartDefinition r_thorn_wr_r1 = right_arm.addOrReplaceChild("r_thorn_wr_r1", CubeListBuilder.create().texOffs(44, 12).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, 15.0F, 3.5F, 0.0F, 0.0F, 0.1745F));

		PartDefinition r_thorn_el_r1 = right_arm.addOrReplaceChild("r_thorn_el_r1", CubeListBuilder.create().texOffs(36, 12).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.0F, 9.5F, 2.5F, 0.0F, 0.0F, 0.1745F));

		PartDefinition r_thorn_sh_r1 = right_arm.addOrReplaceChild("r_thorn_sh_r1", CubeListBuilder.create().texOffs(28, 12).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(5.5F, 0.5F, 0.5F, 0.0F, 0.0F, 0.2618F));

		PartDefinition r_forearm_r1 = right_arm.addOrReplaceChild("r_forearm_r1", CubeListBuilder.create().texOffs(24, 83).addBox(-3.0F, -8.0F, -1.0F, 4.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.5F, 16.5F, 3.0F, 0.2094F, 0.0F, 0.0F));

		PartDefinition r_upper_arm_r1 = right_arm.addOrReplaceChild("r_upper_arm_r1", CubeListBuilder.create().texOffs(82, 30).addBox(-3.0F, -8.0F, -1.0F, 4.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.5F, 9.5F, 1.0F, 0.2182F, 0.0F, 0.0F));

		// Keep the exported neutral shape, but pivot it where it joins the forearm.
		PartDefinition whip_right = right_arm.addOrReplaceChild("whip_left", CubeListBuilder.create(), PartPose.offset(2.0F, 16.0F, 3.0F));

		PartDefinition r_whip_tip_r1 = whip_right.addOrReplaceChild("r_whip_tip_r1", CubeListBuilder.create().texOffs(40, 94).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.8F, 6.0F, 15.0F, 0.0F, 0.384F, 0.0F));

		PartDefinition r_whip_7_r1 = whip_right.addOrReplaceChild("r_whip_7_r1", CubeListBuilder.create().texOffs(48, 64).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)).texOffs(108, 98).addBox(0.0F, -2.7F, 2.4F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.8F, 6.0F, 6.0F, 0.0F, 0.3142F, 0.0F));

		PartDefinition r_whip_6_r1 = whip_right.addOrReplaceChild("r_whip_6_r1", CubeListBuilder.create().texOffs(24, 63).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 1.0F, -0.0873F, 0.1745F, 0.0F));

		PartDefinition r_whip_5_r1 = whip_right.addOrReplaceChild("r_whip_5_r1", CubeListBuilder.create().texOffs(0, 99).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 1.5F, -0.0458F, 0.0338F, -0.1265F));

		PartDefinition r_whip_4_r1 = whip_right.addOrReplaceChild("r_whip_4_r1", CubeListBuilder.create().texOffs(80, 98).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 1.5F, 0.2597F, 0.0338F, -0.1265F));

		PartDefinition r_whip_3_r1 = whip_right.addOrReplaceChild("r_whip_3_r1", CubeListBuilder.create().texOffs(72, 98).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 1.5F, 0.2597F, -0.0338F, 0.1265F));

		PartDefinition r_whip_2_r1 = whip_right.addOrReplaceChild("r_whip_2_r1", CubeListBuilder.create().texOffs(98, 30).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 2.5F, 0.2597F, -0.0338F, 0.1265F));

		PartDefinition r_whip_1_r1 = whip_right.addOrReplaceChild("r_whip_1_r1", CubeListBuilder.create().texOffs(32, 95).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.5F, 6.0F, 2.5F, 0.2618F, 0.0F, 0.0F));

		PartDefinition left_arm = partdefinition.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(78, 0).addBox(-4.0F, -2.5F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(106, 62).addBox(-4.1F, 4.0F, -0.5F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(-5.0F, 2.0F, 0.0F));

		PartDefinition l_arm_sprout3_r1 = left_arm.addOrReplaceChild("l_arm_sprout3_r1", CubeListBuilder.create().texOffs(106, 66).addBox(-1.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 0.0F, -3.1F, 0.2618F, 1.5272F, -0.0436F));

		PartDefinition l_arm_sprout_r1 = left_arm.addOrReplaceChild("l_arm_sprout_r1", CubeListBuilder.create().texOffs(64, 106).addBox(-1.0F, -2.0F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 5.0F, 2.5F, 0.2618F, 1.5272F, -0.0436F));

		PartDefinition l_thorn_wr13_r1 = left_arm.addOrReplaceChild("l_thorn_wr13_r1", CubeListBuilder.create().texOffs(56, 106).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 13.0F, 1.5F, 0.4034F, 1.1267F, -0.6177F));

		PartDefinition l_thorn_wr1_r1 = left_arm.addOrReplaceChild("l_thorn_wr1_r1", CubeListBuilder.create().texOffs(48, 106).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, 11.0F, 1.5F, -1.0385F, 0.6782F, -2.276F));

		PartDefinition l_thorn_wr11_r1 = left_arm.addOrReplaceChild("l_thorn_wr11_r1", CubeListBuilder.create().texOffs(106, 37).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 8.0F, -0.5F, 0.2223F, 1.1536F, -0.8169F));

		PartDefinition l_thorn_wr10_r1 = left_arm.addOrReplaceChild("l_thorn_wr10_r1", CubeListBuilder.create().texOffs(106, 35).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 4.0F, -0.5F, -0.8878F, 0.8942F, -2.0647F));

		PartDefinition l_thorn_wr9_r1 = left_arm.addOrReplaceChild("l_thorn_wr9_r1", CubeListBuilder.create().texOffs(106, 33).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 1.0F, -2.5F, -0.273F, 1.1479F, -1.3572F));

		PartDefinition l_thorn_wr8_r1 = left_arm.addOrReplaceChild("l_thorn_wr8_r1", CubeListBuilder.create().texOffs(32, 106).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, -2.0F, -2.5F, -1.4748F, 0.6782F, -2.276F));

		PartDefinition l_thorn_wr7_r1 = left_arm.addOrReplaceChild("l_thorn_wr7_r1", CubeListBuilder.create().texOffs(106, 31).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, -2.0F, 2.5F, 1.304F, 0.6265F, 0.751F));

		PartDefinition l_thorn_wr6_r1 = left_arm.addOrReplaceChild("l_thorn_wr6_r1", CubeListBuilder.create().texOffs(106, 29).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -1.0F, 2.5F, 1.591F, 1.475F, 0.9512F));

		PartDefinition l_thorn_wr5_r1 = left_arm.addOrReplaceChild("l_thorn_wr5_r1", CubeListBuilder.create().texOffs(102, 105).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 1.0F, 2.5F, 2.9371F, 1.0802F, 2.3208F));

		PartDefinition l_thorn_wr4_r1 = left_arm.addOrReplaceChild("l_thorn_wr4_r1", CubeListBuilder.create().texOffs(88, 105).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 7.0F, 3.5F, -2.656F, 0.8905F, -2.8587F));

		PartDefinition l_thorn_wr3_r1 = left_arm.addOrReplaceChild("l_thorn_wr3_r1", CubeListBuilder.create().texOffs(24, 105).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 13.0F, 5.5F, -1.7443F, 1.2681F, -1.8588F));

		PartDefinition l_thorn_wr_r1 = left_arm.addOrReplaceChild("l_thorn_wr_r1", CubeListBuilder.create().texOffs(16, 105).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.0F, 13.0F, 5.5F, 0.0F, 0.5236F, -0.1745F));

		PartDefinition l_thorn_wr_r2 = left_arm.addOrReplaceChild("l_thorn_wr_r2", CubeListBuilder.create().texOffs(104, 83).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, 15.0F, 3.5F, 0.0F, 0.0F, -0.1745F));

		PartDefinition l_thorn_el_r1 = left_arm.addOrReplaceChild("l_thorn_el_r1", CubeListBuilder.create().texOffs(64, 104).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.0F, 9.5F, 2.5F, 0.0F, 0.0F, -0.1745F));

		PartDefinition l_thorn_sh_r1 = left_arm.addOrReplaceChild("l_thorn_sh_r1", CubeListBuilder.create().texOffs(56, 104).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-5.5F, 0.5F, 0.5F, 0.0F, 0.0F, -0.2618F));

		PartDefinition l_forearm_r1 = left_arm.addOrReplaceChild("l_forearm_r1", CubeListBuilder.create().texOffs(0, 87).addBox(-1.0F, -8.0F, -1.0F, 4.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.5F, 16.5F, 3.0F, 0.2094F, 0.0F, 0.0F));

		PartDefinition l_upper_arm_r1 = left_arm.addOrReplaceChild("l_upper_arm_r1", CubeListBuilder.create().texOffs(76, 86).addBox(-1.0F, -8.0F, -1.0F, 4.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.5F, 9.5F, 1.0F, 0.2182F, 0.0F, 0.0F));

		PartDefinition whip_left = left_arm.addOrReplaceChild("whip_right", CubeListBuilder.create(), PartPose.offset(-2.0F, 16.0F, 3.0F));

		PartDefinition l_whip_tip_r1 = whip_left.addOrReplaceChild("l_whip_tip_r1", CubeListBuilder.create().texOffs(16, 95).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.8F, 6.0F, 15.0F, 0.0F, -0.384F, 0.0F));

		PartDefinition l_whip_8_r1 = whip_left.addOrReplaceChild("l_whip_8_r1", CubeListBuilder.create().texOffs(0, 75).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)).texOffs(16, 109).addBox(-1.0F, -2.7F, 2.4F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.8F, 6.0F, 6.0F, 0.0F, -0.3142F, 0.0F));

		PartDefinition l_whip_7_r1 = whip_left.addOrReplaceChild("l_whip_7_r1", CubeListBuilder.create().texOffs(72, 64).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 1.0F, -0.0873F, -0.1745F, 0.0F));

		PartDefinition l_whip_6_r1 = whip_left.addOrReplaceChild("l_whip_6_r1", CubeListBuilder.create().texOffs(40, 102).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 1.5F, -0.0458F, -0.0338F, 0.1265F));

		PartDefinition l_whip_5_r1 = whip_left.addOrReplaceChild("l_whip_5_r1", CubeListBuilder.create().texOffs(102, 39).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 1.5F, 0.2597F, -0.0338F, 0.1265F));

		PartDefinition l_whip_4_r1 = whip_left.addOrReplaceChild("l_whip_4_r1", CubeListBuilder.create().texOffs(102, 20).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 1.5F, 0.2597F, 0.0338F, -0.1265F));

		PartDefinition l_whip_3_r1 = whip_left.addOrReplaceChild("l_whip_3_r1", CubeListBuilder.create().texOffs(100, 49).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 2.5F, 0.2597F, 0.0338F, -0.1265F));

		PartDefinition l_whip__r1 = whip_left.addOrReplaceChild("l_whip__r1", CubeListBuilder.create().texOffs(8, 99).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, 6.0F, 2.5F, 0.2618F, 0.0F, 0.0F));

		PartDefinition right_leg = partdefinition.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(60, 87).addBox(-2.0F, -1.5F, -1.9F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(78, 10).addBox(-2.5F, 5.5F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(82, 42).addBox(-2.5F, 10.0F, -2.5F, 5.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(0, 27).addBox(-1.0F, 11.0F, -13.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(22, 109).addBox(-0.5F, 10.2F, -10.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(1.9F, 12.0F, 0.0F));

		PartDefinition r_thorn_wr15_r1 = right_leg.addOrReplaceChild("r_thorn_wr15_r1", CubeListBuilder.create().texOffs(108, 6).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 2.0F, -0.5F, 1.7009F, -0.4161F, -0.3139F));

		PartDefinition r_thorn_wr14_r1 = right_leg.addOrReplaceChild("r_thorn_wr14_r1", CubeListBuilder.create().texOffs(108, 4).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 6.0F, 1.5F, 1.1845F, -0.2047F, 1.1064F));

		PartDefinition r_thorn_wr13_r1 = right_leg.addOrReplaceChild("r_thorn_wr13_r1", CubeListBuilder.create().texOffs(108, 2).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 8.0F, 1.5F, 1.6382F, -0.4299F, -0.1615F));

		PartDefinition r_thorn_wr12_r2 = right_leg.addOrReplaceChild("r_thorn_wr12_r2", CubeListBuilder.create().texOffs(108, 0).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 10.0F, 1.5F, 1.6372F, 0.3975F, -0.1077F));

		PartDefinition r_thorn_wr11_r2 = right_leg.addOrReplaceChild("r_thorn_wr11_r2", CubeListBuilder.create().texOffs(0, 108).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 10.0F, -0.5F, 1.2469F, -0.524F, 0.5459F));

		PartDefinition r_thorn_wr10_r2 = right_leg.addOrReplaceChild("r_thorn_wr10_r2", CubeListBuilder.create().texOffs(102, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 10.0F, -2.5F, -0.254F, -1.1103F, 2.5618F));

		PartDefinition r_thorn_wr9_r2 = right_leg.addOrReplaceChild("r_thorn_wr9_r2", CubeListBuilder.create().texOffs(94, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.9F, 7.0F, -2.5F, 1.319F, -1.3217F, -0.2111F));

		PartDefinition r_thorn_wr8_r2 = right_leg.addOrReplaceChild("r_thorn_wr8_r2", CubeListBuilder.create().texOffs(86, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.9F, 4.0F, 2.5F, -1.4669F, -0.9371F, 2.6023F));

		PartDefinition r_thorn_wr7_r2 = right_leg.addOrReplaceChild("r_thorn_wr7_r2", CubeListBuilder.create().texOffs(78, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.1F, 4.0F, 3.5F, -1.3532F, -1.2823F, 2.4773F));

		PartDefinition r_thorn_wr6_r2 = right_leg.addOrReplaceChild("r_thorn_wr6_r2", CubeListBuilder.create().texOffs(70, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 6.0F, 3.5F, 1.4033F, -1.1936F, -0.2995F));

		PartDefinition r_thorn_wr5_r2 = right_leg.addOrReplaceChild("r_thorn_wr5_r2", CubeListBuilder.create().texOffs(24, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.1F, 7.0F, 3.5F, -1.4432F, -1.0671F, 2.5743F));

		PartDefinition r_thorn_wr4_r2 = right_leg.addOrReplaceChild("r_thorn_wr4_r2", CubeListBuilder.create().texOffs(16, 107).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 7.0F, -2.5F, -1.4432F, -1.0671F, 2.5743F));

		PartDefinition r_thorn_wr3_r2 = right_leg.addOrReplaceChild("r_thorn_wr3_r2", CubeListBuilder.create().texOffs(106, 74).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.1F, 4.0F, -1.5F, -1.183F, -1.4077F, 2.303F));

		PartDefinition r_thorn_wr2_r2 = right_leg.addOrReplaceChild("r_thorn_wr2_r2", CubeListBuilder.create().texOffs(106, 72).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 2.0F, -1.5F, -0.9493F, -0.8248F, 2.1458F));

		PartDefinition r_thorn_wr1_r2 = right_leg.addOrReplaceChild("r_thorn_wr1_r2", CubeListBuilder.create().texOffs(106, 70).addBox(-2.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.9F, 3.0F, -1.5F, 2.4264F, -1.3106F, -1.4578F));

		PartDefinition r_foot_branch_r_r1 = right_leg.addOrReplaceChild("r_foot_branch_r_r1", CubeListBuilder.create().texOffs(92, 95).addBox(0.0F, -1.0F, -2.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.3F, 12.0F, -13.0F, 0.0F, -0.4887F, 0.0F));

		PartDefinition r_foot_branch_l_r1 = right_leg.addOrReplaceChild("r_foot_branch_l_r1", CubeListBuilder.create().texOffs(96, 76).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 12.0F, -11.0F, 0.0F, 0.4887F, 0.0F));

		PartDefinition r_foot_root_main4_r1 = right_leg.addOrReplaceChild("r_foot_root_main4_r1", CubeListBuilder.create().texOffs(52, 76).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, 7.0F, 0.0F, 0.2618F, 0.0F));

		PartDefinition r_foot_root_main3_r1 = right_leg.addOrReplaceChild("r_foot_root_main3_r1", CubeListBuilder.create().texOffs(0, 39).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, 3.0F, 0.0F, 0.0436F, 0.0F));

		PartDefinition r_foot_root_main2_r1 = right_leg.addOrReplaceChild("r_foot_root_main2_r1", CubeListBuilder.create().texOffs(28, 0).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, 12.0F, -12.0F, 0.0F, 0.0436F, 0.0F));

		PartDefinition r_foot_root_main1_r1 = right_leg.addOrReplaceChild("r_foot_root_main1_r1", CubeListBuilder.create().texOffs(26, 27).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, -12.0F, 0.0F, -0.1309F, 0.0F));

		PartDefinition left_leg = partdefinition.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(92, 86).addBox(-2.0F, -1.5F, -1.9F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(82, 20).addBox(-2.5F, 5.5F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(40, 87).addBox(-2.5F, 10.0F, -2.5F, 5.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(26, 39).addBox(-1.0F, 11.0F, -13.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(70, 109).addBox(-0.5F, 10.2F, -10.0F, 1.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.9F, 12.0F, 0.0F));

		PartDefinition l_thorn_wr16_r1 = left_leg.addOrReplaceChild("l_thorn_wr16_r1", CubeListBuilder.create().texOffs(108, 87).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 2.0F, -0.5F, 1.7009F, 0.4161F, 0.3139F));

		PartDefinition l_thorn_wr15_r1 = left_leg.addOrReplaceChild("l_thorn_wr15_r1", CubeListBuilder.create().texOffs(108, 85).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 6.0F, 1.5F, 1.1845F, 0.2047F, -1.1064F));

		PartDefinition l_thorn_wr14_r1 = left_leg.addOrReplaceChild("l_thorn_wr14_r1", CubeListBuilder.create().texOffs(108, 60).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 8.0F, 1.5F, 1.6382F, 0.4299F, 0.1615F));

		PartDefinition l_thorn_wr13_r2 = left_leg.addOrReplaceChild("l_thorn_wr13_r2", CubeListBuilder.create().texOffs(108, 58).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 10.0F, 1.5F, 1.6372F, -0.3975F, 0.1077F));

		PartDefinition l_thorn_wr1_r2 = left_leg.addOrReplaceChild("l_thorn_wr1_r2", CubeListBuilder.create().texOffs(108, 56).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 10.0F, -0.5F, 1.2469F, 0.524F, -0.5459F));

		PartDefinition l_thorn_wr11_r2 = left_leg.addOrReplaceChild("l_thorn_wr11_r2", CubeListBuilder.create().texOffs(56, 108).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 10.0F, -2.5F, -0.254F, 1.1103F, -2.5618F));

		PartDefinition l_thorn_wr10_r2 = left_leg.addOrReplaceChild("l_thorn_wr10_r2", CubeListBuilder.create().texOffs(108, 54).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.9F, 7.0F, -2.5F, 1.319F, 1.3217F, 0.2111F));

		PartDefinition l_thorn_wr9_r2 = left_leg.addOrReplaceChild("l_thorn_wr9_r2", CubeListBuilder.create().texOffs(108, 52).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.9F, 4.0F, 2.5F, -1.4669F, 0.9371F, -2.6023F));

		PartDefinition l_thorn_wr8_r2 = left_leg.addOrReplaceChild("l_thorn_wr8_r2", CubeListBuilder.create().texOffs(108, 50).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.1F, 4.0F, 3.5F, -1.3532F, 1.2823F, -2.4773F));

		PartDefinition l_thorn_wr7_r2 = left_leg.addOrReplaceChild("l_thorn_wr7_r2", CubeListBuilder.create().texOffs(108, 48).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 6.0F, 3.5F, 1.4033F, 1.1936F, 0.2995F));

		PartDefinition l_thorn_wr6_r2 = left_leg.addOrReplaceChild("l_thorn_wr6_r2", CubeListBuilder.create().texOffs(48, 108).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.1F, 7.0F, 3.5F, -1.4432F, 1.0671F, -2.5743F));

		PartDefinition l_thorn_wr5_r2 = left_leg.addOrReplaceChild("l_thorn_wr5_r2", CubeListBuilder.create().texOffs(32, 108).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 7.0F, -2.5F, -1.4432F, 1.0671F, -2.5743F));

		PartDefinition l_thorn_wr4_r2 = left_leg.addOrReplaceChild("l_thorn_wr4_r2", CubeListBuilder.create().texOffs(108, 10).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.1F, 4.0F, -1.5F, -1.183F, 1.4077F, -2.303F));

		PartDefinition l_thorn_wr3_r2 = left_leg.addOrReplaceChild("l_thorn_wr3_r2", CubeListBuilder.create().texOffs(108, 8).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.1F, 2.0F, -1.5F, -0.9493F, 0.8248F, -2.1458F));

		PartDefinition l_thorn_wr_r3 = left_leg.addOrReplaceChild("l_thorn_wr_r3", CubeListBuilder.create().texOffs(8, 108).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.9F, 3.0F, -1.5F, -0.9493F, 0.8248F, -2.1458F));

		PartDefinition l_foot_branch_r_r1 = left_leg.addOrReplaceChild("l_foot_branch_r_r1", CubeListBuilder.create().texOffs(56, 96).addBox(-1.0F, -1.0F, -2.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.3F, 12.0F, -13.0F, 0.0F, 0.4887F, 0.0F));

		PartDefinition l_foot_branch_l_r1 = left_leg.addOrReplaceChild("l_foot_branch_l_r1", CubeListBuilder.create().texOffs(98, 13).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.1F, 12.0F, -11.0F, 0.0F, -0.4887F, 0.0F));

		PartDefinition l_foot_root_main5_r1 = left_leg.addOrReplaceChild("l_foot_root_main5_r1", CubeListBuilder.create().texOffs(76, 52).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 1.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, 7.0F, 0.0F, -0.2618F, 0.0F));

		PartDefinition l_foot_root_main4_r1 = left_leg.addOrReplaceChild("l_foot_root_main4_r1", CubeListBuilder.create().texOffs(52, 12).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, 3.0F, 0.0F, -0.0436F, 0.0F));

		PartDefinition l_foot_root_main3_r1 = left_leg.addOrReplaceChild("l_foot_root_main3_r1", CubeListBuilder.create().texOffs(26, 51).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, 12.0F, -12.0F, 0.0F, -0.0436F, 0.0F));

		PartDefinition l_foot_root_main_r1 = left_leg.addOrReplaceChild("l_foot_root_main_r1", CubeListBuilder.create().texOffs(0, 51).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 11.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 12.0F, -12.0F, 0.0F, 0.1309F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		renderUpperBody(poseStack, vertexConsumer, packedLight, packedOverlay, color);
		renderLegs(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}

    public void renderUpperBody(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        body.render(stack, vertices, light, overlay, color);
        renderArms(stack, vertices, light, overlay, color);
    }

    public void renderLegs(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        right_leg.render(stack, vertices, light, overlay, color);
        left_leg.render(stack, vertices, light, overlay, color);
    }

    public void follow(PlayerModel<?> player) {
        body.copyFrom(player.body);
        right_arm.copyFrom(player.rightArm);
        left_arm.copyFrom(player.leftArm);
        right_leg.copyFrom(player.rightLeg);
        left_leg.copyFrom(player.leftLeg);
    }

    public ModelPart arm(float side) {
        return side < 0 ? right_arm : left_arm;
    }

    public ModelPart leg(float side) {
        return side < 0 ? right_leg : left_leg;
    }

    public ModelPart torso() {
        return body;
    }

    public void march(float phase, float weight, float lean, float sway, float bob) {
        float stride = Mth.sin(phase) * weight;
        float plant = Mth.cos(phase) * weight;
        // Rotate from the hips so the forward lean does not move the waist away from the legs.
        body.x += sway * 9;
        body.y += .43F + bob + 11F * (1 - Mth.cos(lean));
        body.z -= 11F * Mth.sin(lean);
        body.xRot = lean;
        body.yRot += .13F * stride;
        body.zRot += sway;
        float drag = Mth.sin(phase * .63F - .72F) * weight;
        placeShoulder(right_arm, -1, drag, weight);
        placeShoulder(left_arm, 1, drag, weight);
        plantLeg(right_leg, -1, stride, plant);
        plantLeg(left_leg, 1, stride, plant);
    }

    private void placeShoulder(ModelPart arm, float side, float drag, float weight) {
        var joint = new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot)
                .transform(new Vector3f(side * 5, 2, 0));
        arm.setPos(body.x + joint.x, body.y + joint.y, body.z + joint.z);
        arm.xRot = -.32F - .14F * weight - side * .17F * drag;
        arm.yRot = body.yRot - side * .09F;
        arm.zRot = body.zRot - side * .14F;
    }

    private void plantLeg(ModelPart leg, float side, float stride, float plant) {
        float lift = Math.max(0, side * plant);
        leg.x = body.x * .62F + side * 1.95F;
        leg.y -= .38F + lift * lift * 1.55F - Math.abs(stride) * .30F;
        leg.z -= .15F;
        leg.xRot = side * .69F * stride + .035F;
        leg.zRot = body.zRot * .46F - side * .045F;
    }

    public void braceLegs(float weight) {
        left_leg.x = Mth.lerp(weight, left_leg.x, 2.1F);
        left_leg.y = Mth.lerp(weight, left_leg.y, 11.63F);
        left_leg.z = Mth.lerp(weight, left_leg.z, -1.5F);
        left_leg.xRot = Mth.lerp(weight, left_leg.xRot, .025F);
        left_leg.yRot = Mth.lerp(weight, left_leg.yRot, -.10F);
        left_leg.zRot = Mth.lerp(weight, left_leg.zRot, -.045F);

        right_leg.x = Mth.lerp(weight, right_leg.x, -2.35F);
        right_leg.y = Mth.lerp(weight, right_leg.y, 11.7F);
        right_leg.z = Mth.lerp(weight, right_leg.z, 1.45F);
        right_leg.xRot = Mth.lerp(weight, right_leg.xRot, -.12F);
        right_leg.yRot = Mth.lerp(weight, right_leg.yRot, .13F);
        right_leg.zRot = Mth.lerp(weight, right_leg.zRot, .045F);
    }

    public void animateTails(float age, float walk, float stride, float turn) {
        float drag = Mth.clamp(turn * .021F + body.yRot * .38F, -.33F, .33F);
        for (int i = 0; i < tails.length; i++) {
            ModelPart tail = tails[i];
            tail.resetPose();
            float phase = i * .54F;
            tail.xRot += .035F * Mth.sin(age * .13F + phase) + stride * .19F * Mth.sin(walk - phase - .8F);
            tail.yRot += .045F * Mth.sin(age * .17F - phase) + drag * (.65F + i * .05F)
                    - stride * .10F * Mth.sin(walk - phase);
            tail.zRot += .035F * Mth.cos(walk * .65F + phase) * stride;
        }
    }

    public void renderArms(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        right_arm.render(stack, vertices, light, overlay, color);
        left_arm.render(stack, vertices, light, overlay, color);
    }

    public record WhipSwing(float age, float blend, float extension, float yaw, float pitch, Strike strike) {}

    public void animateWhip(float side, float clock, float drag, WhipSwing swing, boolean firstPerson) {
        ModelPart arm = arm(side);
        ModelPart whip = side < 0 ? whip_right : whip_left;
        float extension = swing == null ? 0 : swing.extension();
        arm.yScale = 1 + .13F * extension;
        arm.zScale = 1 + .05F * extension;
        float sway = .045F * Mth.sin(clock * .15F + side) + drag * .12F;
        var direction = new Quaternionf().rotationYXZ(Mth.PI - side * (.24F + sway), -.17F + sway, 0);
        if (swing != null) direction.slerp(new Quaternionf().rotationYXZ(Mth.PI + swing.yaw(), swing.pitch(),
                side * .14F), swing.blend());
        // Bring the desired direction into the arm's local frame before posing its children.
        setRotation(whip, new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).invert().mul(direction));
        poseVine(side < 0 ? rightVine : leftVine, side, sway, swing,
                Mth.lerp(extension, .77F, firstPerson ? 3.5F : 2.24F));
    }

    private static void poseVine(ModelPart[] vine, float side, float sway, WhipSwing swing, float length) {
        var orientation = new Quaternionf();
        var joint = new Vector3f();
        for (int i = 0; i < vine.length; i++) {
            ModelPart segment = vine[i];
            segment.resetPose();
            if (i == 0) joint.set(segment.x, segment.y - 1F, segment.z);
            // The bend travels down each local joint while its origin stays attached to the preceding joint.
            float yaw = side * (.10F + sway);
            float pitch = .10F + sway;
            if (swing != null) {
                float delayed = swing.age() - i * .76F;
                float coil = ramp(delayed, 0, 3.1F) * (1 - ramp(delayed, 3.4F, 6.6F));
                float followThrough = ramp(delayed, 5, 7.8F) * (1 - ramp(delayed, 8, 12.7F));
                float bend = (coil * .74F - followThrough * .55F) * swing.blend();
                yaw += side * bend * switch (swing.strike()) {
                    case THRUST -> .24F;
                    case SWEEP -> 1F;
                    case SPIN -> 1.08F;
                };
                pitch += bend * switch (swing.strike()) {
                    case THRUST -> .55F;
                    case SWEEP -> .32F;
                    case SPIN -> .72F;
                };
            }
            var bindRotation = new Quaternionf().rotationZYX(segment.zRot, segment.yRot, segment.xRot);
            orientation.rotateYXZ(yaw, pitch, 0);
            var rotation = new Quaternionf(orientation).mul(bindRotation);
            boolean tip = i == vine.length - 1;
            var center = rotation.transform(new Vector3f(tip ? side * .5F : 0, tip ? -.5F : -1F, 0));
            segment.setPos(joint.x - center.x, joint.y - center.y, joint.z - center.z);
            segment.zScale = length;
            setRotation(segment, rotation);
            // Advance inside the preceding wooden link, keeping overlap through tight bends.
            joint.add(rotation.transform(new Vector3f(0, 0, length * (i == 0 ? 5.7F : 7.8F))));
        }
    }

    private static float ramp(float age, float from, float to) {
        float t = Mth.clamp((age - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void setRotation(ModelPart part, Quaternionf rotation) {
        // ModelPart rebuilds its rotation as Rz * Ry * Rx. Extract that order from the matrix.
        var matrix = new Matrix3f().rotation(rotation);
        float horizontal = (float) Math.hypot(matrix.m00(), matrix.m01());
        part.yRot = (float) Math.atan2(-matrix.m02(), horizontal);
        if (horizontal > 1.0e-5F) {
            part.xRot = (float) Math.atan2(matrix.m12(), matrix.m22());
            part.zRot = (float) Math.atan2(matrix.m01(), matrix.m00());
        } else {
            part.xRot = 0;
            part.zRot = (float) Math.atan2(-matrix.m10(), matrix.m11());
        }
    }

    public Vec3 whipTip(PoseStack stack, float side) {
        stack.pushPose();
        arm(side).translateAndRotate(stack);
        (side < 0 ? whip_right : whip_left).translateAndRotate(stack);
        (side < 0 ? rightVine[2] : leftVine[2]).translateAndRotate(stack);
        var point = stack.last().pose().transformPosition(new Vector3f(side / 32, -.5F / 16, 6F / 16));
        stack.popPose();
        return new Vec3(point.x, point.y, point.z);
    }
}
