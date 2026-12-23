package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.metallurgy.WyvernArmor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public final class WyvernArmorRenderer extends GeoArmorRenderer<WyvernArmor> {
    public static final class Provider implements GeoRenderProvider {
        private WyvernArmorRenderer renderer;

        @Override public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<T> original) {
            if (renderer == null) renderer = new WyvernArmorRenderer();
            return renderer;
        }
    }

    private WyvernArmorRenderer() {
        super(new GeoModel<WyvernArmor>() {
            @Override public ResourceLocation getModelResource(WyvernArmor item) {
                return ArcaneGrimoires.id("geo/wyvern_armor.geo.json");
            }
            @Override public ResourceLocation getTextureResource(WyvernArmor item) {
                return ArcaneGrimoires.id("textures/models/armor/wyvern_" + item.color + ".png");
            }
            @Override public ResourceLocation getAnimationResource(WyvernArmor item) {
                return ArcaneGrimoires.id("animations/wyvern_armor.animation.json");
            }
        });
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
