package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.experimental.WyvernEntity;
import com.arcanegrimoires.experimental.WyvernRiding;
import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.client.vfx.WyvernBreath;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.joml.Matrix4f;
import software.bernie.geckolib.util.RenderUtil;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

final class WyvernRenderer extends GeoEntityRenderer<WyvernEntity> {
    // Valid only inside a single render call. Never reuse a previous pose or a different mount.
    private Matrix4f toEntity;
    private WyvernBreath.Mouth mouthPose;

    WyvernRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        withScale(WyvernEntity.MODEL_SCALE);
        shadowRadius = 1.55F;
    }

    @Override
    public void render(WyvernEntity wyvern, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        boolean firing = wyvern.breathFrame() > 0 && wyvern.isAlive() && !wyvern.isInvisible();
        toEntity = firing ? new Matrix4f(stack.last().pose()).invert() : null;
        try {
            super.render(wyvern, yaw, partial, stack, buffers, light);
            if (mouthPose != null && firing) renderBreath(wyvern, partial, stack, buffers);
        } finally {
            toEntity = null;
            mouthPose = null;
        }
        if (!wyvern.isAlive() || wyvern.isInvisible()) return;
        if (wyvern.visualWind().lengthSqr() < .035) return;
        float glide = wyvern.visualGlide(partial), rush = wyvern.visualRush(partial);
        float lift = wyvern.visualClimb(partial);
        float strength = Math.min(1F, glide * .53F + rush * .76F + lift * .64F);
        if (strength < .06F) return;
        var mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning()));
        Vec3 flow = wyvern.visualWind().normalize().scale(-1);
        float time = wyvern.tickCount + partial;
        wake(mesh, "wing_l_vortex", flow, time, strength, rush, lift);
        wake(mesh, "wing_r_vortex", flow, time, strength, rush, lift);
        float dive = wyvern.visualDive(partial);
        if (dive > .4F && rush > .1F) {
            // Wisps of condensation curl back from the folded leading edges.
            Vec3 across = Vec3.directionFromRotation(0, wyvern.getYRot() + 90);
            Vec3 normal = flow.cross(across).normalize();
            Vec3 center = new Vec3(0, wyvern.getBbHeight() * .54, 0);
            for (int sign : new int[]{-1, 1}) {
                Vec3 root = center.add(across.scale(sign * .59 * wyvern.getScale()));
                mesh.ribbon(t -> root.add(flow.scale(t * 4.7 - .9))
                        .add(across.scale(sign * Math.sqrt(t) * 1.6 * wyvern.getScale()))
                        .add(normal.scale(.26 * Math.sin(4 * t - time * .18))),
                        7, normal, .15, 0x97CAED, 0xE4F7FF, (dive - .4F) * rush * .49F);
            }
        }
    }

    private void renderBreath(WyvernEntity wyvern, float partial, PoseStack stack, MultiBufferSource buffers) {
        Vec3 mouth = mouthPose.position();
        Minecraft client = Minecraft.getInstance();
        Vec3 end = mouth;
        Vec3 origin = wyvern.getPosition(partial);
        if (wyvern.breathFrame() >= WyvernRiding.Attack.BREATH.hit) {
            end = client.player != null && client.player == wyvern.getControllingPassenger()
                    ? wyvern.riderBreathEnd(client.player, partial) : wyvern.breathEnd(partial);
            // A wingbeat can put the animated snout on the other side of a nearby corner.
            var hit = wyvern.level().clip(new ClipContext(origin.add(mouth), origin.add(end),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, wyvern));
            if (hit.getType() == HitResult.Type.BLOCK) end = hit.getLocation().subtract(origin);
        }
        var camera = client.gameRenderer.getMainCamera();
        Vec3 view = camera.getPosition().subtract(origin.add(mouth)).normalize();
        boolean onboard = !camera.isDetached() && camera.getEntity() == wyvern.getControllingPassenger();
        var mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning()));
        WyvernBreath.render(mesh, mouthPose, end, view, wyvern.breathFrame() + partial, wyvern.getScale(), onboard, wyvern.variant());
    }

    // The anchors are children of the last flexible joint, so a bank, dive or upstroke carries the wake.
    private void wake(ArcaneMesh mesh, String anchor, Vec3 flow, float time, float strength, float rush, float lift) {
        GeoBone bone = getGeoModel().getBone(anchor).orElse(null);
        if (bone == null) return;
        var p = bone.getLocalPosition();
        Vec3 tip = new Vec3(p.x, p.y, p.z);
        Vec3 side = tip.subtract(flow.scale(tip.dot(flow))).normalize();
        Vec3 up = side.cross(flow).normalize();
        if (up.y < 0) up = up.scale(-1);
        Vec3 last = tip;
        for (int i = 1; i <= 14; i++) {
            double t = i / 14.0;
            double phase = 7 * t - time * .29;
            Vec3 point = tip.add(flow.scale(t * (2.6 + 4.1 * rush + 1.5 * lift)))
                    .add(side.scale(t * (.22 * Math.cos(phase) - .36)))
                    .add(up.scale(.19 * t * Math.sin(phase))).add(0, -lift * t * t * 1.25, 0);
            float alpha = strength * (float) (1 - t * t);
            mesh.line(last, point, up, .095 + .055 * rush, 0xB6E3FA, alpha * .19F);
            mesh.line(last, point, side, .034, 0xE2F6FF, alpha * .48F);
            last = point;
        }
    }

    @Override protected float getDeathMaxRotation(WyvernEntity wyvern) { return 0F; }

    @Override
    public void renderRecursively(PoseStack stack, WyvernEntity wyvern, GeoBone bone, RenderType type,
                                  MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                  float partial, int light, int overlay, int color) {
        float pitch = wyvern.visualPitch(partial) * Mth.DEG_TO_RAD;
        float bank = wyvern.visualBank(partial) * Mth.DEG_TO_RAD;
        float x = bone.getRotX(), y = bone.getRotY(), z = bone.getRotZ();
        float posY = bone.getPosY(), scaleZ = bone.getScaleZ(), scaleX = bone.getScaleX();
        float glide = wyvern.visualGlide(partial), dive = wyvern.visualDive(partial);
        float clock = wyvern.tickCount + partial;
        float lift = wyvern.visualClimb(partial), rush = wyvern.visualRush(partial);
        String name = bone.getName();
        if (wyvern.isHatchling() && wyvern.isAlive()) {
            // A hatchling tests its little wings and tilts its head between steps.
            if (name.equals("head")) bone.setRotZ(z + .11F * Mth.sin(clock * .12F));
            if (name.endsWith("_upper") && name.startsWith("wing_")) {
                float stretch = Math.max(0, Mth.sin(.075F * clock));
                bone.setRotZ(z + (name.startsWith("wing_l") ? 1 : -1) * .23F * stretch * Mth.sin(clock * .65F));
            }
        }
        if (glide > .001F || dive > .001F) blendAirPose(bone, glide, dive, clock);

        if (wyvern.mountedAttack() == WyvernRiding.Attack.BREATH && wyvern.isAlive()) {
            flyingBreath(wyvern, bone, name, partial, dive);
        }
        boolean seatPivot = name.equals("body") && wyvern.isVehicle();
        float ascent = lift * (1F - dive) * wyvern.visualAir(partial);
        switch (name) {
            case "body" -> {
                bone.setRotX(bone.getRotX() + pitch * (.55F + .43F * dive + .31F * ascent));
                bone.setRotZ(bone.getRotZ() + bank * .55F);
                if (seatPivot) {
                    var offset = WyvernRiding.seatOffset(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ(),
                            bone.getPosX(), bone.getPosY(), bone.getPosZ(),
                            bone.getRotX(), bone.getRotY(), bone.getRotZ());
                    stack.pushPose();
                    stack.translate(offset.x, offset.y, offset.z);
                }
            }
            case "chest_flex" -> {
                bone.setRotX(bone.getRotX() + pitch * (.35F - .33F * dive - .18F * ascent) + .045F * ascent);
                bone.setRotZ(bone.getRotZ() + bank * .30F);
            }
            case "hips_flex" -> {
                bone.setRotX(bone.getRotX() - pitch * (.28F - .16F * ascent) * (1F - dive));
                bone.setRotZ(bone.getRotZ() - bank * .32F);
            }
            case "neck_base" -> {
                bone.setRotX(bone.getRotX() - pitch * .12F * (1F - dive));
                bone.setRotZ(bone.getRotZ() - bank * .12F);
            }
            case "head" -> {
                bone.setRotX(bone.getRotX() - pitch * .10F * (1F - dive));
                bone.setRotZ(bone.getRotZ() - bank * .28F);
            }
            case "leg_l_thigh", "leg_r_thigh" -> bone.setRotX(bone.getRotX() + .21F * ascent);
            case "leg_l_shin", "leg_r_shin" -> bone.setRotX(bone.getRotX() - .23F * ascent);
            case "wing_l_upper", "wing_r_upper" -> {
                // The inside wing subtly retracts as the body banks.
                float extension = wyvern.visualAir(partial);
                float side = name.startsWith("wing_l_") ? 1F : -1F;
                float insideBank = Mth.clamp(side * bank, 0F, .32F);
                bone.setRotY(bone.getRotY() - side * (insideBank * extension * .34F + rush * .13F * (1F - dive)));
                bone.setRotZ(bone.getRotZ() * (1F + lift * .21F * (1F - glide)));
                bone.setRotZ(bone.getRotZ() + bank * extension * .16F);
            }
            case "wing_l_fore", "wing_r_fore" -> {
                bone.setRotZ(bone.getRotZ() + bank * wyvern.visualAir(partial) * .12F);
            }
            default -> { }
        }
        if (!wyvern.isTamed() && wyvern.breathFrame() > 0) {
            float weight = switch (name) {
                case "neck_base", "neck_1", "neck_2", "neck_3", "head" -> .2F;
                default -> 0F;
            };
            float blend = Mth.clamp((wyvern.breathFrame() + partial - 16) / 12F, 0F, 1F);
            bone.setRotX(bone.getRotX() - weight * blend * wyvern.getViewXRot(partial) * Mth.DEG_TO_RAD);
            if (wyvern.airBreath() && name.equals("jaw")) bone.setRotX(-.74F * blend);
        }
        if (wyvern.mountedAttack() != null && wyvern.isAlive()) {
            mountedStrike(wyvern, bone, name, partial, pitch);
        }
        if (name.startsWith("tail_") && name.length() == 6) {
            int joint = name.charAt(5) - '1';
            if (joint >= 0 && joint < 9) {
                // The bind pose is now straight. Transmit turns down the spine, with less play at speed.
                float air = wyvern.visualAir(partial);
                float t = clock * .18F - joint * .62F;
                float flex = air * (1F - .62F * Math.max(dive, rush));
                bone.setRotX(x + flex * Mth.sin(t) * .017F + (joint < 3 ? pitch * .06F * (1F - dive) : 0F));
                bone.setRotY(y + flex * Mth.cos(t) * .024F - bank * (joint < 3 ? .17F : .06F));
            }
        }
        try {
            if (toEntity != null && !reRender && name.equals("jaw")) {
                // jaw is a direct child of head. Capture the exact transforms used to draw both sets of teeth.
                Matrix4f upper = toEntity.mul(stack.last().pose(), new Matrix4f());
                stack.pushPose();
                try {
                    RenderUtil.prepMatrixForBone(stack, bone);
                    Matrix4f lower = toEntity.mul(stack.last().pose(), new Matrix4f());
                    mouthPose = WyvernBreath.Mouth.sample(upper, lower);
                } finally {
                    stack.popPose();
                }
            }
            super.renderRecursively(stack, wyvern, bone, type, buffers, vertices, reRender, partial, light, overlay, color);
        } finally {
            bone.setRotX(x);
            bone.setRotY(y);
            bone.setRotZ(z);
            bone.setPosY(posY);
            bone.setScaleZ(scaleZ);
            bone.setScaleX(scaleX);
            if (seatPivot) stack.popPose();
        }
    }

    /**
     * Mix the steady aerodynamic poses with the uninterrupted wingbeat loop.
     * GeoBone rotations use the opposite X/Y signs to the authored animation coordinates.
     */
    private static void blendAirPose(GeoBone bone, float glide, float dive, float time) {
        float breeze = Mth.sin(time * .11F);
        String name = bone.getName();
        if (name.startsWith("wing_")) {
            float side = name.startsWith("wing_l_") ? 1F : -1F;
            // Small travelling gusts flex the tips independently in a sustained glide.
            float gust = Mth.sin(.19F * time + side * .48F) * Mth.sin(.044F * time);
            // Gather the membrane before sweeping both spars aft. Reverse the sequence on pull-out.
            if (name.endsWith("_hand") || name.endsWith("_web_inner") || name.endsWith("_web_outer")) {
                float gather = Mth.clamp(dive * 1.24F, 0F, 1F);
                bone.setScaleZ(bone.getScaleZ() * (1F - .84F * gather));
                if (name.endsWith("_hand")) bone.setScaleX(bone.getScaleX() * (1F - .24F * dive));
            }
            if (name.endsWith("_upper")) {
                mixRotation(bone, glide, dive,
                        .5F * breeze, side * (7F + breeze * .6F), side * (9F + breeze * 1.3F + 2.2F * gust),
                        .5F * breeze, 76F * side, side * (12F + breeze));
            } else if (name.endsWith("_fore")) {
                float flex = Mth.sin(time * .11F - .65F);
                mixRotation(bone, glide, dive, 0F, 0F, side * (3F + flex), 0F, 0F, -16F * side);
            } else if (name.endsWith("_hand")) {
                float flex = Mth.sin(time * .11F - 1.15F);
                mixRotation(bone, glide, dive, 0F, 0F, side * (1F + flex - gust * 2.4F), 0F, 0F, 8F * side);
            } else if (name.endsWith("_tip")) {
                float flex = Mth.sin(time * .11F - 1.65F);
                mixRotation(bone, glide, dive, 0F, 0F, side * (-7F + 3.8F * flex - gust * 3F), 0F, 0F, side * (10F + flex));
            }
            return;
        }

        switch (name) {
            case "body" -> {
                mixRotation(bone, glide, dive, breeze * 1.2F, 0F, breeze * .5F,
                        breeze * .5F, 0F, breeze * .3F);
                bone.setPosY(Mth.lerp(dive, Mth.lerp(glide, bone.getPosY(), .35F * breeze), 0F));
            }
            case "chest_flex" -> mixRotation(bone, glide, dive,
                    breeze * .8F, 0F, breeze * .3F, breeze * .6F, 0F, 0F);
            case "hips_flex" -> mixRotation(bone, glide, dive,
                    -breeze * .8F, 0F, -breeze * .3F, -breeze * .6F, 0F, 0F);
            case "neck_base" -> mixRotation(bone, glide, dive,
                    15F - breeze, 0F, 0F, 24F + breeze * .7F, 0F, 0F);
            case "neck_1" -> mixRotation(bone, glide, dive,
                    12F + breeze * .6F, 0F, 0F, 15F + breeze * .5F, 0F, 0F);
            case "head" -> mixRotation(bone, glide, dive,
                    -20F - breeze * .5F, 0F, 0F, -29F - breeze * .5F, 0F, 0F);
            case "leg_l_thigh", "leg_r_thigh" -> mixRotation(bone, glide, dive,
                    -33F, 0F, 0F, -48F, 0F, 0F);
            case "leg_l_shin", "leg_r_shin" -> mixRotation(bone, glide, dive,
                    39F, 0F, 0F, 55F, 0F, 0F);
            case "leg_l_foot", "leg_r_foot" -> mixRotation(bone, glide, dive,
                    -15F, 0F, 0F, -12F, 0F, 0F);
            default -> { }
        }
    }

    private static void mixRotation(GeoBone bone, float glide, float dive,
                                    float gx, float gy, float gz, float dx, float dy, float dz) {
        bone.setRotX(Mth.lerp(dive, Mth.lerp(glide, bone.getRotX(), -gx * Mth.DEG_TO_RAD), -dx * Mth.DEG_TO_RAD));
        bone.setRotY(Mth.lerp(dive, Mth.lerp(glide, bone.getRotY(), -gy * Mth.DEG_TO_RAD), -dy * Mth.DEG_TO_RAD));
        bone.setRotZ(Mth.lerp(dive, Mth.lerp(glide, bone.getRotZ(), gz * Mth.DEG_TO_RAD), dz * Mth.DEG_TO_RAD));
    }

    // Draw the chest back on inhalation, brace the wings, then drive the neck
    // forward. Leave the active beat running and respect the folded dive pose.
    private static void flyingBreath(WyvernEntity w, GeoBone bone, String name, float partial, float dive) {
        float air = w.visualAir(partial) * (1F - dive);
        if (air < .01F) return;
        float t = w.mountedAttackAge(partial);
        float inhale = air * WyvernRiding.envelope(t, 7, 24, 26, 32);
        float fire = air * WyvernRiding.envelope(t, 26, 32, 56, 69);
        float kick = air * WyvernRiding.envelope(t, 31, 33, 34, 40);
        float side = name.startsWith("wing_l_") ? 1F : -1F;
        switch (name) {
            case "body" -> bone.setRotX(bone.getRotX() + .12F * inhale + .07F * fire + .085F * kick);
            case "chest_flex" -> bone.setRotX(bone.getRotX() + .11F * inhale - .10F * fire);
            case "neck_base" -> bone.setRotX(bone.getRotX() - .11F * fire - .055F * kick);
            case "head" -> bone.setRotX(bone.getRotX() + .14F * fire - .03F * kick + .014F * fire * Mth.sin(1.75F * t));
            case "wing_l_upper", "wing_r_upper" -> {
                bone.setRotZ(bone.getRotZ() * (1 - .23F * fire) + side * (.25F * inhale + .1F * fire - .27F * kick));
                bone.setRotY(bone.getRotY() + side * .13F * fire);
            }
            case "wing_l_fore", "wing_r_fore" -> bone.setRotZ(bone.getRotZ() + side * (.12F * inhale - .15F * kick));
            case "leg_l_thigh", "leg_r_thigh" -> bone.setRotX(bone.getRotX() - .31F * fire);
            case "leg_l_foot", "leg_r_foot" -> bone.setRotX(bone.getRotX() - .19F * fire);
            default -> { }
        }
    }

    // An additive neck pose keeps the current wingbeat, banking and saddle intact.
    private static void mountedStrike(WyvernEntity wyvern, GeoBone bone, String name, float partial, float pitch) {
        float weight = switch (name) {
            case "neck_base" -> .24F;
            case "neck_1", "neck_2" -> .19F;
            case "neck_3" -> .16F;
            case "head" -> .22F;
            case "jaw" -> 1F;
            default -> 0F;
        };
        if (weight == 0 || wyvern.getControllingPassenger() == null) return;
        float age = wyvern.mountedAttackAge(partial);
        boolean bite = wyvern.mountedAttack() == WyvernRiding.Attack.BITE;
        if (name.equals("jaw")) {
            float open = bite ? WyvernRiding.envelope(age, 0, 4, 5, 7)
                    : WyvernRiding.envelope(age, 12, 31, 56, 67);
            bone.setRotX(Mth.lerp(open, bone.getRotX(), bite ? -.96F : -.74F + .04F * Mth.sin(age * 1.3F)));
            return;
        }
        float active = bite ? WyvernRiding.envelope(age, 0, 5, 8, 16)
                : WyvernRiding.envelope(age, 0, 22, 56, 74);
        float windup = bite ? WyvernRiding.envelope(age, 0, 3, 4, 6.5F)
                : WyvernRiding.envelope(age, 0, 18, 23, 32);
        float thrust = bite ? WyvernRiding.envelope(age, 4, 7, 8, 15)
                : WyvernRiding.envelope(age, 23, 32, 56, 71);
        var rider = wyvern.getControllingPassenger();
        float aim = Mth.clamp(-rider.getViewXRot(partial) * Mth.DEG_TO_RAD - pitch * .85F, -1.18F, .98F);
        // Aim relative to this frame's rendered body, even when yaw wraps across 180 degrees.
        float bodyYaw = Mth.rotLerp(partial, wyvern.yBodyRotO, wyvern.yBodyRot);
        float turn = Mth.clamp(Mth.wrapDegrees(rider.getViewYRot(partial) - bodyYaw), -44F, 44F);
        float reach = switch (name) {
            case "neck_base", "neck_1" -> -.17F;
            case "neck_2" -> -.05F;
            case "neck_3" -> .16F;
            default -> .23F;
        };
        bone.setRotX(bone.getRotX() + weight * aim * active + reach * (thrust - .85F * windup));
        bone.setRotY(bone.getRotY() - weight * turn * Mth.DEG_TO_RAD * active);
    }

    private static final class Model extends GeoModel<WyvernEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("body").hips(.6F)
                .leg("leg_r_thigh", "leg_r_shin", "leg_r_foot").leg("leg_l_thigh", "leg_l_shin", "leg_l_foot")
                .droop("chest_flex", .1F, .16F).droop("neck_base", .3F, .35F).droop("neck_1", .1F, .2F).droop("head", -.2F, -.45F)
                .droop("tail_1", -.1F, -.1F);
        private static final ResourceLocation GEOMETRY = ArcaneGrimoires.id("geo/wyvern.geo.json");
        private static final ResourceLocation BABY = ArcaneGrimoires.id("geo/wyvern_baby.geo.json");
        private static final ResourceLocation TEEN = ArcaneGrimoires.id("geo/wyvern_juvenile.geo.json");
        private static final ResourceLocation ASH = ArcaneGrimoires.id("textures/entity/wyvern.png");
        private static final ResourceLocation CRIMSON = ArcaneGrimoires.id("textures/entity/wyvern_crimson.png");
        private static final ResourceLocation MOSS = ArcaneGrimoires.id("textures/entity/wyvern_moss.png");
        private static final ResourceLocation AZURE = ArcaneGrimoires.id("textures/entity/wyvern_azure.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/wyvern.animation.json");

        @Override public ResourceLocation getModelResource(WyvernEntity wyvern) {
            return wyvern.isHatchling() ? BABY : wyvern.isYoung() ? TEEN : GEOMETRY;
        }
        @Override public ResourceLocation getTextureResource(WyvernEntity wyvern) {
            return switch (wyvern.variant()) {
                case ASH -> ASH;
                case CRIMSON -> CRIMSON;
                case MOSS -> MOSS;
                case AZURE -> AZURE;
            };
        }
        @Override public ResourceLocation getAnimationResource(WyvernEntity wyvern) { return ANIMATIONS; }

        @Override public void setCustomAnimations(WyvernEntity wyvern, long id, AnimationState<WyvernEntity> state) {
            super.setCustomAnimations(wyvern, id, state);
            WEIGHT.apply(wyvern, this, state.getPartialTick());
            getBone("wing_l_vortex").ifPresent(bone -> bone.setTrackingMatrices(true));
            getBone("wing_r_vortex").ifPresent(bone -> bone.setTrackingMatrices(true));
            getBone("saddle").ifPresent(bone -> {
                bone.setHidden(!wyvern.isSaddled());
                bone.setChildrenHidden(!wyvern.isSaddled());
            });
            getBone("covered_spines").ifPresent(bone -> {
                boolean hidden = wyvern.isSaddled() || wyvern.isVehicle();
                bone.setHidden(hidden);
                bone.setChildrenHidden(hidden);
            });
        }
    }
}
