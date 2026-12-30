package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Draws the caster of Tormenta Apocalíptica as a body of plasma, which stands in for the invisible player. */
final class PlasmaBodyLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation CORE = ArcaneGrimoires.id("textures/effect/crimson_core.png");
    private static final ResourceLocation VEINS = ArcaneGrimoires.id("textures/effect/crimson_plasma.png");

    private PlasmaBodyLayer(PlayerRenderer renderer) { super(renderer); }

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer players) { helper.register(new PlasmaBodyLayer(players)); }
        });
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float walk, float strength, float partial, float age, float yaw, float pitch) {
        var storm = CrimsonScene.storm(player.getId());
        float now = CrimsonScene.time(partial), plasma = storm == null ? 0 : storm.plasma(now);
        if (plasma <= .02F || player.isSpectator()) { return; }
        paint(getParentModel(), .72F, stack, buffers, plasma, now);
    }

    /** The arm seen in first person. Answers whether it took the place of the skin. */
    static boolean hand(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, ModelPart arm) {
        var storm = CrimsonScene.storm(player.getId());
        float now = CrimsonScene.time(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        float plasma = storm == null ? 0 : storm.plasma(now);
        if (plasma <= .02F) { return false; }
        arm.xRot = 0;
        paint(new Model(RenderType::entityTranslucentEmissive) {
            @Override public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
                arm.render(pose, buffer, light, overlay, color);
            }
        }, .4F, stack, buffers, plasma, now);
        return true;
    }

    private static void paint(Model model, float middle, PoseStack stack, MultiBufferSource buffers, float plasma, float now) {
        int fade = (int) (plasma * 255);
        model.renderToBuffer(stack, buffers.getBuffer(RenderType.entityTranslucentEmissive(CORE)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, fade << 24 | 0xFFFFFF);
        for (int i = 0; i < 2; i++) {
            // Two sheets of veins that slide past each other.
            float slide = now * (i == 0 ? .011F : -.017F) + i * .4F;
            float grow = 1.03F + .05F * i;
            stack.pushPose();
            stack.translate(0, middle, 0);
            stack.scale(grow, grow, grow);
            stack.translate(0, -middle, 0);
            var swirl = buffers.getBuffer(RenderType.energySwirl(VEINS, wrap(slide), wrap(slide * .7F + i * .3F)));
            int strength = (int) (fade * (i == 0 ? 1F : .6F));
            model.renderToBuffer(stack, swirl, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    0xFF000000 | strength << 16 | strength << 8 | strength);
            stack.popPose();
        }
    }

    private static float wrap(float value) { return value - (float) Math.floor(value); }
}
