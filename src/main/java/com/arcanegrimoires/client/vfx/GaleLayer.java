package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import com.arcanegrimoires.magic.WindSpells;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.util.HashMap;
import java.util.Map;

final class GaleLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final Map<Integer,Integer> wings = new HashMap<>(), guard = new HashMap<>();
    private static int tick;

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) helper.register(new GaleLayer(player));
        });
    }

    private GaleLayer(PlayerRenderer player) { super(player); }

    static void cast(int player, SpellVisual.Shape shape, int now) {
        if (shape == SpellVisual.Shape.SOMERSAULT) wings.put(player,now+WindSpells.STEP_DURATION);
        if (shape == SpellVisual.Shape.PRESSURE_RINGS) guard.put(player,now+300);
    }

    static void update(int now, net.minecraft.client.multiplayer.ClientLevel world) {
        tick = now;
        for (var timers : java.util.List.of(wings,guard)) {
            timers.entrySet().removeIf(e -> e.getValue() <= now ||
                    world.getEntity(e.getKey()) instanceof AbstractClientPlayer p && !p.isAlive());
        }
    }

    // Only the local player simulates movement. The server-confirmed cast timer
    // ends independently of the slow falling potion that can outlast the wings.
    static void sprint(Minecraft client) {
        var player = client.player;
        if (player == null || client.screen != null || !client.options.keySprint.isDown()
                || !wings.containsKey(player.getId()) || player.onGround() || player.isPassenger()
                || player.isInWaterOrBubble() || player.isInLava() || player.isFallFlying()
                || player.getAbilities().flying || player.isSpectator() || !player.isAlive()) return;
        player.setDeltaMovement(WindSpells.accelerate(player.getDeltaMovement(),player.getYRot(),
                player.input.forwardImpulse,player.input.leftImpulse));
    }

    static void clear() {
        wings.clear();
        guard.clear();
    }

    // Two 8-pixel cubes share one atlas. The lower half is the white crest of each current.
    static final class Wind {
        private static final ModelPart tiles = tiles();
        private static final RenderType material = RenderType.entityTranslucentEmissive(
                ArcaneGrimoires.id("textures/entity/cutting_gale.png"));
        final PoseStack pose;
        private final VertexConsumer vertices;

        Wind(PoseStack pose, MultiBufferSource buffers) {
            this(pose,buffers,material);
        }

        Wind(PoseStack pose, MultiBufferSource buffers, RenderType material) {
            this.pose = pose;
            vertices = buffers.getBuffer(material);
        }

        private static ModelPart tiles() {
            var mesh = new MeshDefinition();
            for (int i=0; i<2; i++) {
                mesh.getRoot().addOrReplaceChild(i==0?"mint":"foam",
                        CubeListBuilder.create().texOffs(0,16*i).addBox(-4,-4,-4,8,8,8), PartPose.ZERO);
            }
            return LayerDefinition.create(mesh,32,32).bakeRoot();
        }

        void box(double x, double y, double z, double w, double h, double d, boolean white, double opacity) {
            box(x,y,z,w,h,d,white,opacity,0xFFFFFF);
        }

        void box(double x, double y, double z, double w, double h, double d, boolean white, double opacity, int tint) {
            if (opacity <= .005) return;
            pose.pushPose();
            pose.translate(x,y,z);
            pose.scale((float)(2*w),(float)(2*h),(float)(2*d));
            int color = (Math.min(255,(int)(255*opacity)) << 24) | tint;
            tiles.getChild(white?"foam":"mint").render(pose,vertices,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,color);
            pose.popPose();
        }
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                 float walk, float speed, float partial, float age, float yaw, float pitch) {
        if (player.isInvisible() || !player.isAlive() || player.isSpectator()) return;
        float foot = wings.getOrDefault(player.getId(),0)-tick-partial;
        float armor = guard.getOrDefault(player.getId(),0)-tick-partial;
        if (foot<=0 && armor<=0) return;
        Wind wind = new Wind(pose,buffers);
        var model = getParentModel();
        if (foot>0) {
            wing(wind,model.leftLeg,1,age,Math.min(1,foot/6));
            wing(wind,model.rightLeg,-1,age,Math.min(1,foot/6));
        }
        if (armor>0) {
            float alpha = Math.min(1,armor/8);
            shoulder(wind,model.leftArm,1,age,alpha);
            shoulder(wind,model.rightArm,-1,age,alpha);
            pose.pushPose();
            model.body.translateAndRotate(pose);
            // Two interrupted helices follow the narrow depth of the torso.
            for (int side : new int[]{-1,1}) {
                for (int i=0; i<14; i++) {
                    double t=i/13., angle=age*.105+t*4.7;
                    double width=.31+.025*Math.cos(age*.11);
                    pose.pushPose();
                    pose.translate(side*width*Math.sin(angle),.11+.57*t,side*.221*Math.cos(angle));
                    pose.mulPose(Axis.YP.rotation((float)Math.atan2(side*.221*Math.sin(angle),side*width*Math.cos(angle))));
                    pose.mulPose(Axis.ZP.rotation(.43f));
                    wind.box(0,0,0,.134,.018+.034*t,.023,i==12,alpha*(.16+.55*t));
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }

    private static void wing(Wind w, ModelPart leg, int side, float age, double alpha) {
        PoseStack pose=w.pose;
        pose.pushPose();
        leg.translateAndRotate(pose);
        pose.translate(side*.184,.588,.032);
        pose.mulPose(Axis.YP.rotation(side*(.46f+.22f*(float)Math.sin(age*.5))));
        w.box(0,0,0,.075,.11,.13,true,.95*alpha);
        for (int i=0; i<3; i++) {
            pose.pushPose();
            pose.translate(0,.04*i,0);
            pose.mulPose(Axis.XP.rotation(.76f-i*.31f));
            double length=.46-.078*i;
            w.box(0,0,length*.5,.064,.072,length,false,alpha*.85);
            w.box(0,-.019,length+.041,.041,.035,.092,true,alpha*.91);
            w.box(0,.012,length+.135,.024,.026,.075,false,alpha*.45);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void shoulder(Wind w, ModelPart arm, int side, float age, float alpha) {
        var pose=w.pose;
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(side*.079,-.185+.012*Math.sin(age*.25),0);
        pose.mulPose(Axis.ZP.rotation(side*.21f));
        for (int i=0;i<3;i++) {
            double drift=.045*Math.sin(age*.23-i*.84);
            double x=side*(.025+i*.075);
            w.box(x,i*.082,drift,.29-i*.058,.074,.44+i*.052,false,.79*alpha);
            w.box(x+side*(.135-i*.029),i*.082-.023,drift,.033,.027,.45+i*.052,true,.92*alpha);
            w.box(x,i*.082,drift+.29+i*.026,.12-i*.024,.037,.14,false,.55*alpha);
        }
        pose.popPose();
    }
}
