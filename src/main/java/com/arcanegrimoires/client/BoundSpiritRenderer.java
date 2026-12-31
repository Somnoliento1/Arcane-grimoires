package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.BoundSpirit;
import com.arcanegrimoires.magic.SpiritGestures;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import com.arcanegrimoires.magic.BoundSpirit.Mood;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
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
        float scale = SpiritGestures.SCALE;
        var client = Minecraft.getInstance();
        if (client.player != null && spirit.ownerId()==client.player.getId()
                && client.getCameraEntity()==client.player && !client.gameRenderer.getMainCamera().isDetached()
                && (mood==Mood.NAP || mood!=Mood.PET && spirit.getPosition(partial)
                        .distanceToSqr(client.gameRenderer.getMainCamera().getPosition()) < .25)) return;
        float tilt = 0, turn = 0, lift = 0;
        switch (mood) {
            case APPEAR -> { scale *= smooth(t/9); turn = 360*sample(SPIN,progress); }
            case VICTORY -> lift=.63F*sample(JUMP,progress);
            case GREET -> {
                tilt=22*pulse*Mth.sin(progress*4*Mth.PI);
                turn=360*smooth((t-28)/16);
            }
            case RETURN -> scale *= 1-u;
            case PET -> {
                scale = Mth.lerp(SpiritGestures.reach(t),scale,SpiritGestures.CLOSE);
                lift = -.018F*SpiritGestures.tap(t);
            }
            case JOY -> { lift = .34F*pulse; tilt = 17*Mth.sin(2*Mth.PI*u); }
            case BURP -> { scale *= 1+.27F*smooth(t/6)*(1-smooth((t-7)/6)); tilt = -15*pulse; }
            case NAP -> lift = -SpiritGestures.sole(spirit.bookId())*scale*breathing(t)/16;
            case SLIDE_FRONT, SLIDE_BACK -> tilt = 16*pulse*Mth.sin(t*1.65F);
            case GRUMP, CRY, SURPRISE -> tilt = 9*(1-smooth(t/13))*Mth.sin(t*1.4F);
            case REJECT -> tilt = 6*pulse*Mth.sin(t*1.6F);
            case BEG -> tilt = 8*smooth(t/6)*Mth.sin(t*.57F);
            case CHAIN -> { tilt = 15*pulse*Mth.sin(t*.42F); lift=.12F*pulse; }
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
        // Blend out network interpolation only at contact. Keep the balloon on the same anchor.
        if ((mood==Mood.PET || mood==Mood.NAP) && spirit.level().getEntity(spirit.ownerId()) instanceof Player owner) {
            float pitch = owner.getViewXRot(partial);
            var anchor = mood==Mood.PET
                    ? owner.getEyePosition(partial).add(SpiritGestures.petOffset(spirit.bookId(),owner.getViewYRot(partial),pitch))
                    : owner.getPosition(partial).add(SpiritGestures.perch(owner,spirit.bookId(),
                            Mth.rotLerp(partial,owner.yHeadRotO,owner.yHeadRot),pitch));
            float weight = mood==Mood.PET ? SpiritGestures.reach(t) : settle(t);
            var offset = anchor.subtract(spirit.getPosition(partial)).scale(weight);
            pose.translate(offset.x,offset.y,offset.z);
        }
        pose.pushPose();
        pose.translate(0, lift + .29, 0);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(Axis.ZP.rotationDegrees(tilt));
        pose.translate(0, -.29, 0);
        pose.scale(scale, scale, scale);
        super.render(spirit, yaw, partial, pose, buffers,
                mood == Mood.CAST || mood == Mood.APPEAR ? LightTexture.FULL_BRIGHT : light);
        pose.popPose();
        bubble(pose,buffers,spirit,t,lift);
        pose.popPose();
    }

    private static float settle(float t) {
        return smooth((t-SpiritGestures.LAND+9)/9);
    }

    private static float breathing(float t) {
        return settle(t)*(.024F*Mth.sin(t*.13F)-.09F);
    }

    // Tile order in the 4-column atlas. No font, glyph fallback or client-side timers.
    private enum Icon { FOOD, YAWN, SLEEP, LOVE, QUEASY, PUFF, MUSIC, SPARKS, SWORDS, FLAME, ANGER, CROWN, CRY, SURPRISE }
    private static final RenderType BUBBLES = RenderType.entityTranslucentEmissive(
            ArcaneGrimoires.id("textures/entity/spirits_bubbles.png"));

    private void bubble(PoseStack pose, MultiBufferSource buffers, BoundSpirit spirit, float age, float lift) {
        Mood mood = spirit.mood();
        Icon icon = switch (mood) {
            case PECKISH, BEG -> Icon.FOOD;
            case RESTLESS -> Icon.YAWN;
            case NAP -> Icon.SLEEP;
            case PET, JOY -> Icon.LOVE;
            case BURP -> age < 8 ? Icon.QUEASY : Icon.PUFF;
            case GREET -> (int)(age/12)%2 == 0 ? Icon.MUSIC : Icon.SPARKS;
            case CHAIN -> age < 11 ? Icon.SWORDS : Icon.FLAME;
            case REJECT, GRUMP -> Icon.ANGER;
            case CRY -> Icon.CRY;
            case SURPRISE -> Icon.SURPRISE;
            case VICTORY -> Icon.CROWN;
            default -> null;
        };
        if (icon == null || spirit.ownerId() < 0) return;
        float fade = mood==Mood.NAP ? settle(age) : smooth(age/4);
        if (mood.duration > 0) fade *= smooth((mood.duration-age)/4);
        if (fade < .02F) return;
        float size = (.52F + .024F*Mth.sin(age*.21F)) * (.64F+.36F*fade);
        float u = (icon.ordinal()%4)*.25F, v = (icon.ordinal()/4)*.25F;
        float inset = .5F/128;
        int color = ((int)(255*fade)<<24) | 0xFFFFFF;
        pose.pushPose();
        double above = 1.06 + .04*Mth.sin(age*.14F);
        if (mood==Mood.PET) {
            size *= .64F;
            float scale = Mth.lerp(SpiritGestures.reach(age),SpiritGestures.SCALE,SpiritGestures.CLOSE);
            above = SpiritGestures.crown(spirit.bookId())*scale/16
                    * (1-.105F*SpiritGestures.tap(age)) + .12 + size/2;
        }
        pose.translate(0, above + lift, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(size,size,size);
        var out = buffers.getBuffer(BUBBLES);
        for (int i=0;i<4;i++) {
            boolean right = i==1 || i==2, top = i>=2;
            out.addVertex(pose.last(),right?.5F:-.5F,top?.5F:-.5F,0).setColor(color)
                    .setUv(u+(right?.25F-inset:inset),v+(top?inset:.25F-inset))
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),0,0,1);
        }
        pose.popPose();
    }

    @Override protected void applyRotations(BoundSpirit spirit, PoseStack stack, float age,
                                             float bodyYaw, float partial, float scale) {
        Mood mood=spirit.mood();
        float pitch = 0;
        float facing = Mth.rotLerp(partial, spirit.yRotO, spirit.getYRot());
        if (mood==Mood.NAP && spirit.level().getEntity(spirit.ownerId()) instanceof Player owner) {
            // Match the rendered head directly once perched, even if the spirit has stopped sending movement.
            float head = Mth.rotLerp(partial, owner.yHeadRotO, owner.yHeadRot);
            pitch = Mth.clamp(owner.getViewXRot(partial),-SpiritGestures.LIMIT,SpiritGestures.LIMIT)
                    *settle(spirit.age(partial));
            facing = Mth.rotLerp(settle(spirit.age(partial)), facing, head);
        }
        stack.mulPose(Axis.YP.rotationDegrees(180 - facing));
        stack.mulPose(Axis.XP.rotationDegrees(-pitch));
        float f=spirit.age(partial)/Math.max(1,mood.duration);
        float angle=switch(mood) {
            case SLIDE_FRONT, SLIDE_BACK -> (mood==Mood.SLIDE_FRONT ? -1 : 1)
                    * (32+42*smooth(f*2))*(1-smooth((f-.48F)/.52F));
            case APPEAR -> 38*sample(BOW,f);
            case GREET -> 15*sample(JUMP,f);
            case BEG -> smooth(spirit.age(partial)/6)*(12+8*Mth.sin(spirit.age(partial)*.57F));
            case REJECT -> -14*sample(REST,f);
            case VICTORY -> 360*sample(FLIP,f);
            case PECKISH -> smooth(spirit.age(partial)/8)*(27 + 4*Mth.sin((spirit.tickCount+partial)*.13F));
            case RESTLESS -> -10*smooth(spirit.age(partial)/8);
            case PET -> -16*SpiritGestures.reach(spirit.age(partial))+8*SpiritGestures.tap(spirit.age(partial));
            default -> 0;
        };
        stack.translate(0,.46,0);
        stack.mulPose(Axis.XP.rotationDegrees(angle));
        stack.translate(0,-.46,0);
    }

    @Override public void renderRecursively(PoseStack stack, BoundSpirit spirit, GeoBone bone, RenderType type,
                                              MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                              float partial, int light, int overlay, int color) {
        boolean lid = bone.getName().equals("sleep_lids");
        if (lid && spirit.mood()!=Mood.NAP) return;
        float x = bone.getRotX(), y = bone.getRotY(), z = bone.getRotZ(), height = bone.getScaleY();
        float posY = bone.getPosY();
        float t = spirit.age(partial);
        int side = switch (bone.getName()) { case "left" -> 1; case "right" -> -1; default -> 0; };
        float f=t/Math.max(1,spirit.mood().duration);
        float gesture=switch(spirit.mood()) {
            case SLIDE_FRONT, SLIDE_BACK -> smooth(t/4)*(.5F+.83F*Mth.sin(t*1.85F));
            case GRUMP, CRY, SURPRISE -> (1-smooth(t/10))*(.5F+.83F*Mth.sin((14+t)*1.85F));
            case APPEAR -> sample(WAVE,f);
            case GREET -> smooth(t/10)*smooth((72-t)/10)*(.55F+.5F*Mth.sin(t*.44F));
            case REJECT -> -.75F*sample(REST,f);
            case CHAIN -> sample(WAVE,f);
            case VICTORY -> sample(JUMP,f);
            case PECKISH -> -.66F*smooth(t/8);
            case BEG -> (.64F + .32F*Mth.sin(t*.57F))*smooth(t/5);
            case RESTLESS -> .42F*Mth.sin(t*.26F)*smooth(t/6);
            case PET -> .3F*SpiritGestures.reach(t) - .22F*SpiritGestures.tap(t);
            case SULK -> -.55F*sample(REST,f);
            default -> 0;
        };
        if (side!=0) bone.setRotZ(z+side*gesture*(side==1?1.1F:.7F));
        if (bone.getName().equals("orbit")) bone.setRotZ(z+.32F*gesture);
        if (bone.getName().equals("tail")) bone.setRotX(x-.55F*gesture);
        if (bone.getName().equals("root")) {
            float squash = switch (spirit.mood()) {
                case APPEAR -> -.09F*sample(BOW,f);
                case VICTORY -> .10F*sample(JUMP,f) - .12F*sample(BOW,f);
                case GREET -> .055F*gesture;
                case NAP -> breathing(t);
                case PET -> -.105F*SpiritGestures.tap(t);
                case PECKISH -> -.13F*smooth(t/8);
                case BEG -> .085F*smooth(t/6)*Mth.sin(t*.57F);
                case REJECT -> -.12F*sample(REST,f);
                default -> 0;
            };
            bone.setScaleY(height*(1+squash));
        }
        if (spirit.mood()==Mood.NAP) {
            float rest = settle(t);
            bone.setPosY(posY*(1-rest));
            bone.setRotX(x*(1-rest));
            bone.setRotY(y*(1-rest));
            bone.setRotZ(z*(1-rest));
            if (lid) bone.setScaleY(height*Math.max(.001F,rest));
        } else if (spirit.mood()==Mood.PET && bone.getName().equals("root")) {
            bone.setPosY(posY*(1-SpiritGestures.reach(t)));
        }
        if (spirit.mood() == Mood.CAST && side != 0)
            bone.setRotZ(z + side * 1.1F * smooth(t/5)*(1-smooth((t-6)/8)));
        try {
            super.renderRecursively(stack, spirit, bone, type, buffers, vertices, reRender, partial,
                    bone.getName().equals("eyes") ? LightTexture.FULL_BRIGHT : light, overlay, color);
        } finally {
            bone.setPosY(posY);
            bone.setRotY(y);
            bone.setRotZ(z);
            bone.setRotX(x);
            bone.setScaleY(height);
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
