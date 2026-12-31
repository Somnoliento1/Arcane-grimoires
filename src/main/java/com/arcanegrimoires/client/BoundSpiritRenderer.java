package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.BoundSpirit;
import com.arcanegrimoires.magic.BoundSpirit.Mood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import static com.arcanegrimoires.magic.BoundSpirit.smooth;
import static com.arcanegrimoires.client.SpiritMotion.*;

final class BoundSpiritRenderer extends GeoEntityRenderer<BoundSpirit> {
    BoundSpiritRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 0;
    }

    @Override public void render(BoundSpirit spirit, float yaw, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        Mood mood = spirit.mood();
        float t = spirit.age(partial);
        float u = smooth(t / Math.max(1, mood.duration));
        float pulse = Mth.sin(u * Mth.PI);
        float progress=t/Math.max(1,mood.duration);
        float scale = .61F;
        float tilt = 0, turn = 0, lift = 0;
        switch (mood) {
            case APPEAR -> { scale *= smooth(t/9); turn = 360*sample(SPIN,progress); }
            case VICTORY -> lift=.63F*sample(JUMP,progress);
            case GREET -> tilt=15*sample(WAVE,progress);
            case RETURN -> scale *= 1-u;
            case PET -> { tilt = 24*pulse; turn = 360*u; lift = .16F*pulse; }
            case JOY -> { lift = .34F*pulse; tilt = 17*Mth.sin(2*Mth.PI*u); }
            case BURP -> { scale *= 1+.27F*smooth(t/6)*(1-smooth((t-7)/6)); tilt = -15*pulse; }
            case NAP -> { tilt = 26*sample(REST,progress); sleep(pose, buffers, t); }
            case SHIVER -> tilt = 6*Mth.sin(2.1F*t)*pulse;
            case CAST -> tilt = -10*Mth.sin(2*Mth.PI*u);
            case OFFER -> tilt = 8*Mth.sin(t*.41F);
            default -> {}
        }
        float clock = spirit.tickCount + partial;
        if (spirit.hostile() && mood==Mood.SULK) {
            tilt += Mth.sin(clock*2.15F)*6;
            lift += .025F*Mth.sin(clock*1.74F);
        } else if (mood==Mood.IDLE || mood==Mood.FOLLOW) {
            switch (spirit.nature()) {
                case PLAYFUL -> {
                    float flip=smooth((clock%80)/20);
                    turn += 360*flip;
                    lift += .24F*Mth.sin(flip*Mth.PI);
                }
                case CURIOUS -> tilt += 14*Mth.sin(clock*.09F);
                case STORMY -> tilt += 9*Mth.sin(clock*.37F);
                case HUNGRY -> scale *= 1.05F+.03F*Mth.sin(clock*.14F);
                default -> {}
            }
        }
        if (scale < .001F) return;
        pose.pushPose();
        pose.translate(0, lift + .29, 0);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(Axis.ZP.rotationDegrees(tilt));
        pose.translate(0, -.29, 0);
        pose.scale(scale, scale, scale);
        super.render(spirit, yaw, partial, pose, buffers,
                mood == Mood.CAST || mood == Mood.APPEAR ? LightTexture.FULL_BRIGHT : light);
        pose.popPose();
    }

    private void sleep(PoseStack pose, MultiBufferSource buffers, float t) {
        for (int i=0; i<3; i++) {
            float f = ((t+i*10)%30)/30;
            int alpha = (int)(220*Mth.sin(Mth.PI*f)*smooth(t/10)*smooth((90-t)/10));
            if (alpha < 6) continue;
            pose.pushPose();
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.translate(.1+.23*f+.045*Mth.sin(7*f), .63+.46*f, 0);
            float s = .012F+.009F*f;
            pose.scale(-s,-s,s);
            getFont().drawInBatch(Component.translatable("spirit.arcane_grimoires.sleep"), 0, 0,
                    (alpha<<24)|0xC2F8FF, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL,
                    0, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    @Override protected void applyRotations(BoundSpirit spirit, PoseStack stack, float age,
                                             float bodyYaw, float partial, float scale) {
        stack.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, spirit.yRotO, spirit.getYRot())));
        Mood mood=spirit.mood();
        float f=spirit.age(partial)/Math.max(1,mood.duration);
        float angle=switch(mood) {
            case APPEAR -> 32*sample(BOW,f);
            case VICTORY -> 360*sample(FLIP,f);
            case NAP -> 14*sample(REST,f);
            default -> 0;
        };
        stack.translate(0,.46,0);
        stack.mulPose(Axis.XP.rotationDegrees(angle));
        stack.translate(0,-.46,0);
    }

    @Override public void renderRecursively(PoseStack stack, BoundSpirit spirit, GeoBone bone, RenderType type,
                                              MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                              float partial, int light, int overlay, int color) {
        float z = bone.getRotZ(), eyes = bone.getScaleY();
        float t = spirit.age(partial);
        int side = switch (bone.getName()) { case "left" -> 1; case "right" -> -1; default -> 0; };
        float f=t/Math.max(1,spirit.mood().duration);
        float gesture=switch(spirit.mood()) {
            case GREET, APPEAR -> sample(WAVE,f);
            case VICTORY -> sample(JUMP,f);
            case NAP -> -.42F*sample(REST,f);
            case SULK -> -.55F*sample(REST,f);
            default -> 0;
        };
        if (side!=0) bone.setRotZ(z+side*gesture*(side==1?1.1F:.7F));
        if (bone.getName().equals("extra")) bone.setRotZ(z-.18F*gesture);
        if (spirit.mood() == Mood.CAST && side != 0)
            bone.setRotZ(z + side * 1.1F * smooth(t/5)*(1-smooth((t-6)/8)));
        if (bone.getName().equals("eyes") && spirit.mood() == Mood.NAP)
            bone.setScaleY(eyes * (1-.8F*smooth(t/12)*(1-smooth((t-78)/12))));
        try {
            super.renderRecursively(stack, spirit, bone, type, buffers, vertices, reRender, partial,
                    bone.getName().equals("eyes") ? LightTexture.FULL_BRIGHT : light, overlay, color);
        } finally {
            bone.setRotZ(z);
            bone.setScaleY(eyes);
        }
    }

    private static final class Model extends GeoModel<BoundSpirit> {
        @Override public ResourceLocation getModelResource(BoundSpirit s) {
            return ArcaneGrimoires.id("geo/spirits/" + s.bookId() + ".geo.json");
        }
        @Override public ResourceLocation getTextureResource(BoundSpirit s) {
            return ArcaneGrimoires.id("textures/entity/spirits/" + s.bookId() + ".png");
        }
        @Override public ResourceLocation getAnimationResource(BoundSpirit s) {
            return ArcaneGrimoires.id("animations/spirits/" + s.bookId() + ".animation.json");
        }
    }
}
