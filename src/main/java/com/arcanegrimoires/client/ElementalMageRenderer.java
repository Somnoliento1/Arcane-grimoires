package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.MageView;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.magic.ElementalMageEntity.BookPhase;
import com.arcanegrimoires.magic.ElementalMageEntity;
import com.arcanegrimoires.magic.GaleMageEntity;
import com.arcanegrimoires.magic.SteelMageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The corrupted mages: they share the skeleton and the book, and each has his own body and colours. */
final class ElementalMageRenderer<T extends ElementalMageEntity> extends GeoEntityRenderer<T> {
    /** Colours of the book: the cover, the gem and the fittings. */
    private final int cover, gem, metal;

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> tide(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "tide_mage", 1.12F, .36F, 0x123C52, 0x76F6E8, 0x9AA79A);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> ash(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "ash_mage", 1.08F, .36F, 0x4A1A12, 0xFF8A2C, 0x8C6A4A);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> stone(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "stone_mage", 1.2F, .6F, 0x5A4630, 0xFFC24A, 0xB9A586);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> thunder(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "thunder_mage", 1.1F, .33F, 0x3A0A16, 0xFF4757, 0xA88C92);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> gale(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "gale_mage", 1.08F, .34F, 0x1E4A48, 0xBFFFE4, 0xC4A05C);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> thorn(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "thorn_mage", 1.16F, .46F, 0x3E2A1A, 0xC8F25A, 0x7B9A46);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> frost(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "frost_mage", 1.16F, .42F, 0x24406E, 0xC6EEFF, 0xDCE8F4);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> shadow(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "shadow_mage", 1.12F, .36F, 0x1C1230, 0xC07BFF, 0x5A4278);
    }

    static <T extends ElementalMageEntity> ElementalMageRenderer<T> steel(EntityRendererProvider.Context context) {
        return new ElementalMageRenderer<>(context, "steel_mage", 1.12F, .46F, 0x39425C, 0xDCE6FF, 0xC4CEE8);
    }

    private ElementalMageRenderer(EntityRendererProvider.Context context, String name, float scale, float shadow, int cover, int gem, int metal) {
        super(context, new Model<>(name));
        withScale(scale);
        shadowRadius = shadow;
        this.cover = cover;
        this.gem = gem;
        this.metal = metal;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Only the cover and the fittings are dyed, over the grey of the texture. */
    @Override
    public void renderCubesOfBone(PoseStack stack, GeoBone bone, VertexConsumer vertices, int light, int overlay, int color) {
        String name = bone.getName();
        if (!name.equals("cover-front") && !name.equals("cover-back") && !name.equals("grimoire2")) {
            super.renderCubesOfBone(stack, bone, vertices, light, overlay, color);
            return;
        }
        if (bone.isHidden()) { return; }
        var cubes = bone.getCubes();
        for (int i = 0; i < cubes.size(); i++) {
            int tint = i == 0 ? cover : name.equals("cover-front") && i == 6 ? gem : metal;
            stack.pushPose();
            renderCube(stack, cubes.get(i), vertices, light, overlay, (color & 0xFF000000) | tint);
            stack.popPose();
        }
    }

    @Override
    public void postRender(PoseStack stack, T mage, BakedGeoModel model, MultiBufferSource buffers, @Nullable VertexConsumer vertices,
                           boolean reRender, float partial, int light, int overlay, int color) {
        super.postRender(stack, mage, model, buffers, vertices, reRender, partial, light, overlay, color);
        if (reRender) { return; }
        MageView.joints(mage, partial, place(model, "llama"), place(model, "mano"));
    }

    private static Vec3 place(BakedGeoModel model, String bone) {
        var at = model.getBone(bone).map(GeoBone::getLocalPosition).orElseThrow();
        return new Vec3(at.x, at.y, at.z);
    }

    private static final class Model<T extends ElementalMageEntity> extends GeoModel<T> {
        private final ResourceLocation geo, texture, animations;

        Model(String name) {
            geo = ArcaneGrimoires.id("geo/" + name + ".geo.json");
            texture = ArcaneGrimoires.id("textures/entity/" + name + ".png");
            animations = ArcaneGrimoires.id("animations/" + name + ".animation.json");
        }

        /** What he has thrown is not on him: the swords of the ring, or the feathers of the mantle. */
        private void hide(String part, int count, int gone) {
            for (int i = 1; i <= count; i++) {
                boolean thrown = i <= gone;
                getBone(part + i).ifPresent(bone -> bone.setHidden(thrown));
            }
        }

        @Override public ResourceLocation getModelResource(T mage) { return geo; }
        @Override public ResourceLocation getTextureResource(T mage) { return texture; }
        @Override public ResourceLocation getAnimationResource(T mage) { return animations; }

        @Override
        public void setCustomAnimations(T mage, long id, AnimationState<T> state) {
            super.setCustomAnimations(mage, id, state);
            // The bones of the first mage are all here, so he falls and shakes as he does.
            WeightRig.apply("mago_corrupto", mage, this, state.getPartialTick());
            getBone("llama").ifPresent(bone -> bone.setTrackingMatrices(true));
            getBone("mano").ifPresent(bone -> bone.setTrackingMatrices(true));
            double age = MageView.castAge(mage, state.getPartialTick());
            if (mage instanceof SteelMageEntity) { hide("hoja_", SteelMageEntity.SWORDS, SteelMageEntity.thrown(mage.casting(), age)); }
            if (mage instanceof GaleMageEntity) { hide("pluma_", GaleMageEntity.FEATHER_COUNT, GaleMageEntity.thrown(mage.casting(), age)); }
            getBone("grimoire2").ifPresent(bone -> {
                boolean hidden = !mage.isAlive() || mage.bookPhase() == BookPhase.CLOSED;
                if (hidden) { bone.updateScale(0, 0, 0); }
                else if (mage.bookPhase() == BookPhase.OPEN) {
                    // It hangs from no bone: when the body shrinks, it has to be told.
                    float body = Mth.clamp(getBone("root").map(GeoBone::getScaleY).orElse(1F), 0, 1);
                    bone.updateScale(body, body, body);
                }
                bone.setHidden(hidden);
                bone.setChildrenHidden(hidden);
            });
        }
    }
}
