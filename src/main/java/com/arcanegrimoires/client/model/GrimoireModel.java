package com.arcanegrimoires.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public class GrimoireModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("arcane_grimoires","grimoire"), "main");
	private final ModelPart grimoire;
	private final ModelPart cover_front;
	private final ModelPart cover_back;
	private final ModelPart pages_left;
	private final ModelPart page_flip;
	private final ModelPart pages_right;

	public GrimoireModel(ModelPart root) {
		this.grimoire = root.getChild("grimoire");
		this.cover_front = this.grimoire.getChild("cover_front");
		this.cover_back = this.grimoire.getChild("cover_back");
		this.pages_left = this.grimoire.getChild("pages_left");
		this.page_flip = this.grimoire.getChild("page_flip");
		this.pages_right = this.grimoire.getChild("pages_right");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition grimoire = partdefinition.addOrReplaceChild("grimoire", CubeListBuilder.create().texOffs(48, 0).addBox(-2.0F, -16.0F, -6.0F, 4.0F, 16.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(48, 18).addBox(-2.5F, -14.0F, -6.3F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(48, 21).addBox(-2.5F, -9.0F, -6.3F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(48, 24).addBox(-2.5F, -4.0F, -6.3F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition cover_front = grimoire.addOrReplaceChild("cover_front", CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, -8.0F, 0.0F, 1.0F, 16.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(12, 51).addBox(-0.3F, -8.2F, 8.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(20, 51).addBox(-0.3F, 5.2F, -0.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(28, 51).addBox(-0.3F, 5.2F, 8.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(0, 51).addBox(-0.2F, -2.5F, 2.5F, 1.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(36, 51).addBox(0.0F, -1.5F, 3.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(28, 57).addBox(-1.3F, -1.0F, 10.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(2.0F, -8.0F, -5.0F));

		PartDefinition cover_back = grimoire.addOrReplaceChild("cover_back", CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, -8.0F, 0.0F, 1.0F, 16.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(44, 51).addBox(-0.7F, -8.2F, -0.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(52, 51).addBox(-0.7F, -8.2F, 8.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(12, 57).addBox(-0.7F, 5.2F, -0.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(20, 57).addBox(-0.7F, 5.2F, 8.2F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.0F, -8.0F, -5.0F));

		PartDefinition pages_left = grimoire.addOrReplaceChild("pages_left", CubeListBuilder.create().texOffs(0, 27).addBox(-1.0F, -7.0F, 0.0F, 1.0F, 14.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offset(1.5F, -8.0F, -5.0F));

		PartDefinition page_flip = grimoire.addOrReplaceChild("page_flip", CubeListBuilder.create().texOffs(44, 27).addBox(-0.5F, -7.0F, 0.0F, 1.0F, 14.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -8.0F, -5.0F));

		PartDefinition pages_right = grimoire.addOrReplaceChild("pages_right", CubeListBuilder.create().texOffs(22, 27).addBox(0.0F, -7.0F, 0.0F, 1.0F, 14.0F, 10.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.5F, -8.0F, -5.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		grimoire.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
    /** Zero is the original closed geometry; the pivots and UVs stay intact. */
    public void pose(float opening,float page) {
        float open=Mth.clamp(opening,0,1);
        cover_front.yRot=pages_left.yRot=1.15F*open;
        cover_back.yRot=pages_right.yRot=-1.15F*open;
        page_flip.yRot=1.10F*open*Mth.clamp(page,-1,1);
        page_flip.visible=open>.12F;
    }
}
