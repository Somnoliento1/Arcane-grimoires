package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.dungeon.DungeonGear;
import com.arcanegrimoires.dungeon.DungeonKind;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** The armour of the bosses: the usual pieces, with the horns, plumes and crystals that a flat layer cannot show. */
final class DungeonArmorRenderer implements ArmorRenderer {
    private final Map<DungeonKind, HumanoidModel<LivingEntity>> outer = new EnumMap<>(DungeonKind.class);
    private HumanoidModel<LivingEntity> inner;

    static void register() { ArmorRenderer.register(new DungeonArmorRenderer(), DungeonGear.pieces().toArray(net.minecraft.world.level.ItemLike[]::new)); }

    @Override public void render(PoseStack poses, MultiBufferSource buffers, ItemStack stack, LivingEntity wearer, EquipmentSlot slot, int light, HumanoidModel<LivingEntity> body) {
        if (!(stack.getItem() instanceof DungeonGear.Piece piece)) return;
        boolean legs = slot == EquipmentSlot.LEGS;
        if (legs && inner == null) inner = new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(.5F), 0), 64, 64).bakeRoot());
        var model = legs ? inner : outer.computeIfAbsent(piece.kind, DungeonArmorRenderer::shape);
        body.copyPropertiesTo(model);
        model.setAllVisible(false);
        switch (slot) {
            case HEAD -> model.head.visible = true;
            case CHEST -> model.body.visible = model.rightArm.visible = model.leftArm.visible = true;
            case LEGS -> model.body.visible = model.rightLeg.visible = model.leftLeg.visible = true;
            case FEET -> model.rightLeg.visible = model.leftLeg.visible = true;
            default -> { return; }
        }
        ArmorRenderer.renderPart(poses, buffers, light, stack, model, texture(piece.kind, legs));
    }

    private static ResourceLocation texture(DungeonKind kind, boolean legs) {
        String name = switch (kind) { case YETI -> "yeti"; case GLADIATOR -> "champion"; case HERALD -> "rupture"; default -> kind.getSerializedName(); };
        return ArcaneGrimoires.id("textures/models/armor/dungeon_" + name + (legs ? "_inner" : "_outer") + ".png");
    }

    private static HumanoidModel<LivingEntity> shape(DungeonKind kind) {
        var mesh = HumanoidModel.createMesh(new CubeDeformation(1), 0);
        var root = mesh.getRoot();
        PartDefinition head = root.getChild("head"), right = root.getChild("right_arm"), left = root.getChild("left_arm"), body = root.getChild("body");
        switch (kind) {
            case YETI, SALAMANDER, BEHEMOTH, HYDRA, DRAGON -> {
                for (int side = -1; side <= 1; side += 2) {
                    var horn = head.addOrReplaceChild(side < 0 ? "right_horn" : "left_horn", CubeListBuilder.create().texOffs(0, 32).addBox(side < 0 ? -5 : 0, -1.5F, -1.5F, 5, 3, 3),
                            PartPose.offsetAndRotation(side * 4.6F, -6.4F, -1, 0, 0, side * -.28F));
                    var middle = horn.addOrReplaceChild("middle", CubeListBuilder.create().texOffs(0, 40).addBox(-1.25F, -4.5F, -1.25F, 2.5F, 5, 2.5F),
                            PartPose.offsetAndRotation(side * 4.2F, -.6F, 0, .15F, 0, side * .5F));
                    middle.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(0, 49).addBox(-.75F, -4, -.75F, 1.5F, 4, 1.5F), PartPose.offsetAndRotation(0, -4.2F, 0, .35F, 0, side * -.6F));
                }
                head.addOrReplaceChild("ruff", CubeListBuilder.create().texOffs(32, 32).addBox(-5.6F, -1, -5.6F, 11.2F, 2, 11.2F, new CubeDeformation(.1F)), PartPose.offset(0, .1F, 0));
            }
            case GLADIATOR, ROC, LEVIATHAN, SPHINX -> {
                head.addOrReplaceChild("crest", CubeListBuilder.create().texOffs(0, 32).addBox(-1, -14, -6, 2, 5, 12), PartPose.ZERO);
                head.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 50).addBox(-1, -11, 5.4F, 2, 9, 2), PartPose.ZERO);
                shoulders(right, left, 32, 32, 6, 4, 6.4F, .22F);
                shoulders(right, left, 32, 44, 5, 2, 6, .45F);
            }
            case HERALD, TITAN, WOLF, SOVEREIGN -> {
                float[][] crown = {{0, -8.6F, -4.6F, 6.5F, .2F, 0}, {-3.6F, -8.4F, -3.4F, 5, .1F, -.35F}, {3.6F, -8.4F, -3.4F, 5, .1F, .35F}, {-4.4F, -8, 2, 4, -.3F, -.45F}, {4.4F, -8, 2, 4, -.3F, .45F}};
                for (int i = 0; i < crown.length; i++) {
                    float high = crown[i][3];
                    head.addOrReplaceChild("crystal" + i, CubeListBuilder.create().texOffs(8 * (i % 3), 32).addBox(-.9F, -high, -.9F, 1.8F, high + 1, 1.8F),
                            PartPose.offsetAndRotation(crown[i][0], crown[i][1], crown[i][2], crown[i][4], .7F, crown[i][5]));
                }
                shoulders(right, left, 32, 32, 6, 3, 6, .2F);
                for (int side = -1; side <= 1; side += 2) (side < 0 ? right : left).addOrReplaceChild("shard", CubeListBuilder.create().texOffs(0, 44).addBox(-1, -6, -1, 2, 6, 2),
                        PartPose.offsetAndRotation(side * 2.4F, -3.2F, 0, 0, .7F, side * .55F));
                for (int side = -1; side <= 1; side += 2) body.addOrReplaceChild(side < 0 ? "right_wing" : "left_wing", CubeListBuilder.create().texOffs(16, 44).addBox(-1, -8, -.5F, 2, 8, 1),
                        PartPose.offsetAndRotation(side * 2.2F, 5, 3.8F, -.45F, 0, side * .5F));
            }
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    private static void shoulders(PartDefinition right, PartDefinition left, int u, int v, float wide, float high, float deep, float slope) {
        String name = "plate" + v;
        right.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(-wide + 1.6F, -high, -deep / 2, wide, high, deep), PartPose.offsetAndRotation(-.6F, v == 32 ? -.6F : 1.6F, 0, 0, 0, -slope));
        left.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).mirror().addBox(-1.6F, -high, -deep / 2, wide, high, deep), PartPose.offsetAndRotation(.6F, v == 32 ? -.6F : 1.6F, 0, 0, 0, slope));
    }
}