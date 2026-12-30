package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.BentLimb;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import com.arcanegrimoires.metallurgy.WyvernArmor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public final class WyvernArmorRenderer extends GeoArmorRenderer<WyvernArmor> {
    public static final class Provider implements GeoRenderProvider {
        private WyvernArmorRenderer normal;
        private WyvernArmorRenderer tempered;

        @Override public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<T> original) {
            // Never share a cached rig between normal and infused stacks of the same item.
            if (WyvernArmor.infused(stack)) {
                if (tempered == null) tempered = new WyvernArmorRenderer(true);
                return tempered;
            }
            if (normal == null) normal = new WyvernArmorRenderer(false);
            return normal;
        }
    }

    static void registerIcons() {
        var key = ArcaneGrimoires.id("dragon_infused");
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof WyvernArmor)
                net.minecraft.client.renderer.item.ItemProperties.register(item, key,
                        (stack, level, entity, seed) -> WyvernArmor.infused(stack) ? 1F : 0F);
        }
    }

    private WyvernArmorRenderer(boolean tempered) {
        super(new GeoModel<WyvernArmor>() {
            @Override public ResourceLocation getModelResource(WyvernArmor item) {
                return ArcaneGrimoires.id(tempered ? "geo/wyvern_tempered.geo.json" : "geo/wyvern_armor.geo.json");
            }
            @Override public ResourceLocation getTextureResource(WyvernArmor item) {
                return ArcaneGrimoires.id("textures/models/armor/" + (tempered ? "wyvern_tempered_" : "wyvern_") + item.color + ".png");
            }
            @Override public ResourceLocation getAnimationResource(WyvernArmor item) {
                return ArcaneGrimoires.id("animations/wyvern_armor.animation.json");
            }
        });
        if (tempered) addRenderLayer(new GeoRenderLayer<WyvernArmor>(this) {
            private final RenderType glow = RenderType.eyes(ArcaneGrimoires.id("textures/models/armor/wyvern_tempered_glow.png"));
            @Override public void render(PoseStack poses, WyvernArmor armor, BakedGeoModel model, RenderType type,
                    MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
                if (currentStack != null && WyvernArmor.infused(currentStack))
                    WyvernArmorRenderer.this.reRender(model, poses, buffers, armor, glow, buffers.getBuffer(glow),
                            partial, LightTexture.FULL_BRIGHT, overlay, 0xFFFFFFFF);
            }
        });
    }

    /** Folds with the knees and elbows of whoever wears it. */
    @Override public void renderCubesOfBone(PoseStack poses, GeoBone bone, VertexConsumer buffer, int light, int overlay, int color) {
        var limb = baseModel == null ? null : limb(bone);
        if (limb == null || BentLimb.of(limb).arcane$angle() == 0) {
            super.renderCubesOfBone(poses, bone, buffer, light, overlay, color);
            return;
        }
        float x = bone.getPivotX() / 16, y = bone.getPivotY() / 16, z = bone.getPivotZ() / 16;
        poses.pushPose();
        poses.translate(x, y, z);
        poses.mulPose(Axis.ZP.rotation(Mth.PI));
        var plain = new PoseStack();
        plain.mulPose(Axis.ZP.rotation(-Mth.PI));
        plain.translate(-x, -y, -z);
        var bend = BentLimb.of(limb);
        super.renderCubesOfBone(plain, bone, new BentLimb.Cutter(bend.arcane$angle(), bend.arcane$knee() / 16, poses.last(), buffer), light, overlay, color);
        poses.popPose();
    }

    private ModelPart limb(GeoBone bone) {
        if (bone == rightArm) return baseModel.rightArm;
        if (bone == leftArm) return baseModel.leftArm;
        if (bone == rightLeg || bone == rightBoot) return baseModel.rightLeg;
        return bone == leftLeg || bone == leftBoot ? baseModel.leftLeg : null;
    }

    @Override public GeoBone getHeadBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedHead").orElseThrow(); }
    @Override public GeoBone getBodyBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedBody").orElseThrow(); }
    @Override public GeoBone getRightArmBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedRightArm").orElseThrow(); }
    @Override public GeoBone getLeftArmBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedLeftArm").orElseThrow(); }
    @Override public GeoBone getRightLegBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedRightLeg").orElseThrow(); }
    @Override public GeoBone getLeftLegBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedLeftLeg").orElseThrow(); }
    @Override public GeoBone getRightBootBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedRightBoot").orElseThrow(); }
    @Override public GeoBone getLeftBootBone(GeoModel<WyvernArmor> m) { return m.getBone("bipedLeftBoot").orElseThrow(); }
}
