package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class StellarVoidView {
    static final double TEAR_SPEED = 1.2;
    static final double TEAR_RANGE = 35.0;
    static final int TEAR_TICKS = 40;
    static final int PORTAL_TICKS = 300;
    static final int SHIELD_TICKS = 125;
    static final int CUBE_TICKS = 120;
    static final int EXILE_RETURN = 80;
    static final int EXILE_TICKS = 96;
    static final int ETHEREAL_TICKS = 240;
    private static final int WHITE = 16777215;
    private static final int LAVENDER = 14273791;
    private static final int VIOLET = 9928703;
    private static final int INDIGO = 4927424;
    private static final int STAR = 12577279;
    private static final int VOID = 722710;
    private static final double TURN = Math.PI * 2;
    private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
    private static final Vec3 EAST = new Vec3(1.0, 0.0, 0.0);
    private static final Vec3 SOUTH = new Vec3(0.0, 0.0, 1.0);
    private static final double[][] FIGURE = new double[][]{
        {0.0, 1.78, 0.0},
        {0.05, 1.5, 0.0},
        {0.0, 1.4, 0.36},
        {0.0, 1.4, -0.36},
        {0.06, 1.02, 0.5},
        {0.06, 1.02, -0.5},
        {0.16, 0.7, 0.42},
        {0.1, 0.7, -0.42},
        {0.0, 0.8, 0.0},
        {0.04, 0.42, 0.16},
        {-0.02, 0.42, -0.16},
        {-0.04, 0.05, 0.18},
        {-0.12, 0.08, -0.18}
    };
    private static final int[][] LINKS = new int[][]{{0, 1}, {1, 2}, {1, 3}, {2, 4}, {4, 6}, {3, 5}, {5, 7}, {1, 8}, {8, 9}, {9, 11}, {8, 10}, {10, 12}};

    private StellarVoidView() {
    }

    static boolean handles(SpellVisual.Shape shape) {
        return switch (shape) {
            case SPACE_ORB, PORTALS, DEFLECTION, COORDINATE_CUBE, BANISH, CONSTELLATION -> true;
            default -> false;
        };
    }

    static void render(
        PoseStack stack,
        MultiBufferSource blocks,
        ArcaneMesh glow,
        ArcaneMesh dark,
        ArcaneScene.CastView view,
        Vec3 eye,
        Entity caster,
        ClientLevel world,
        float partial
    ) {
        float age = view.age(partial);
        ArcaneVisuals.SpellCue cue = view.cue;
        Vec3 look = cue.facing();
        Vec3 forward = flat(look);
        boolean gone = caster instanceof LivingEntity living && !living.isAlive();
        switch (view.visual.shape()) {
            case SPACE_ORB:
                tear(glow, dark, cue.origin(), look.normalize(), cue.target(), view.hitPoint, view.hitAge, age, eye);
                break;
            case PORTALS:
                if (gone) {
                    return;
                }

                gates(glow, dark, cue.origin().add(forward.scale(2.2)).add(0.0, -0.67, 0.0), cue.target().add(0.0, 0.95, 0.0), forward, age, eye);
                break;
            case DEFLECTION:
                if (caster == null || gone) {
                    return;
                }

                Vec3 facing = Vec3.directionFromRotation(0.0F, caster.getViewYRot(partial));
                Vec3 head = caster.getEyePosition(partial);
                Vec3 center = head.add(facing.scale(1.05)).add(0.0, -0.32, 0.0);
                shield(glow, center, facing, age, eye.distanceToSqr(head) < 0.16);

                for (Projectile shot : world.getEntitiesOfClass(Projectile.class, new AABB(center, center).inflate(3.0))) {
                    ripple(glow, center, facing, shot.getPosition(partial), eye.distanceToSqr(head) < 0.16 ? 0.45F : 1.0F);
                }
                break;
            case COORDINATE_CUBE:
                if (gone) {
                    return;
                }

                cube(glow, cue.target(), age, eye);
                rubble(stack, blocks, world, cue.target(), age, cue.sequence());
                break;
            case BANISH:
                if (!gone) {
                    exile(glow, dark, cue.target(), age, eye);
                }
                break;
            case CONSTELLATION:
                if (caster == null || gone) {
                    return;
                }

                Vec3 feet = caster.getPosition(partial);
                float yaw = caster instanceof LivingEntity livingx ? Mth.rotLerp(partial, livingx.yBodyRotO, livingx.yBodyRot) : caster.getYRot();
                Vec3 motion = new Vec3(caster.getX() - caster.xOld, caster.getY() - caster.yOld, caster.getZ() - caster.zOld);
                ethereal(glow, feet, Vec3.directionFromRotation(0.0F, yaw), motion, age, eye, eye.distanceToSqr(caster.getEyePosition(partial)) < 0.16);
        }
    }

    static void tear(ArcaneMesh glow, ArcaneMesh dark, Vec3 origin, Vec3 direction, Vec3 target, Vec3 hit, float hitAge, float age, Vec3 eye) {
        Vec3 side = LeviathanBiteView.side(direction);
        Vec3 up = direction.cross(side).normalize();
        double reach = Math.min(35.0, target.distanceTo(origin));
        float end = hit != null ? hitAge : (float)(reach / 1.2);
        double travelled = Math.min(age, end) * 1.2;
        Vec3 slant = side.scale(0.82).add(up.scale(-0.57));
        Vec3 width = direction.cross(slant).normalize();

        for (int i = 1; i * 1.6 < travelled; i++) {
            float since = age - (float)(i * 1.6 / 1.2);
            float fade = 1.0F - since / 7.0F;
            if (!(fade <= 0.0F)) {
                Vec3 at = path(origin, direction, up, i * 1.6);
                double tilt = hash(i, 1) * Math.PI;
                double size = 0.16 + 0.22 * hash(i, 2);
                Vec3 half = side.scale(Math.cos(tilt) * size).add(up.scale(Math.sin(tilt) * size));
                Vec3 bend = at.add(up.scale((hash(i, 3) - 0.5) * 0.16)).add(side.scale((hash(i, 4) - 0.5) * 0.16));
                seam(glow, at.subtract(half), bend, eye, 0.05 * fade, 9928703, fade * 0.8F);
                seam(glow, bend, at.add(half), eye, 0.05 * fade, 9928703, fade * 0.8F);
            }
        }

        if (age < end) {
            float grow = ProceduralPlayerPose.outCubic(age / 4.0F);
            Vec3 center = path(origin, direction, up, travelled);
            double length = 0.35 + 0.75 * grow;
            double open = 0.17 * grow;
            Vec3 lastA = null;
            Vec3 lastB = null;

            for (int ix = 0; ix <= 14; ix++) {
                double t = ix / 7.0 - 1.0;
                double taper = 1.0 - t * t;
                Vec3 spine = center.add(slant.scale(t * length)).subtract(direction.scale(t * t * 0.5));
                double w = open * taper * (0.8 + 0.2 * Math.sin(ix * 2.6 + age));
                Vec3 a = spine.add(width.scale(w));
                Vec3 b = spine.subtract(width.scale(w));
                if (lastA != null) {
                    dark.quad(lastA, lastB, b, a, 722710, 0.95F);

                    for (int edge = 0; edge < 2; edge++) {
                        Vec3 from = edge == 0 ? lastA : lastB;
                        Vec3 to = edge == 0 ? a : b;
                        seam(glow, from, to, eye, 0.16, 9928703, 0.38F);
                        seam(glow, from, to, eye, 0.045, edge == 0 ? 16777215 : 14273791, 0.95F);
                    }
                }

                lastA = a;
                lastB = b;
            }
        } else {
            float after = (age - end) / 9.0F;
            if (after < 1.0F && (hit != null || reach < 34.5)) {
                shatter(glow, hit != null ? hit : path(origin, direction, up, reach), eye, hit != null ? 1.1 : 0.65, after, 7, 11);
            }
        }
    }

    private static Vec3 path(Vec3 origin, Vec3 direction, Vec3 up, double distance) {
        return origin.add(direction.scale(distance)).add(up.scale(-0.3 * Math.exp(-distance * 0.45)));
    }

    static void gates(ArcaneMesh glow, ArcaneMesh dark, Vec3 entry, Vec3 exit, Vec3 forward, float age, Vec3 eye) {
        float close = Mth.clamp((300.0F - age) / 9.0F, 0.0F, 1.0F);
        gate(glow, dark, entry, forward, age, close, 9928703, 3, eye);
        gate(glow, dark, exit, forward, age - 6.0F, close, 7981311, 17, eye);
        if (age > 2.0F && age < 16.0F) {
            double head = ProceduralPlayerPose.inOutSine((age - 2.0F) / 7.0F);
            double tail = ProceduralPlayerPose.inOutSine((age - 6.0F) / 9.0F);
            Vec3 a = entry.lerp(exit, tail);
            Vec3 b = entry.lerp(exit, head);
            seam(glow, a, b, eye, 0.22, 9928703, 0.35F);
            seam(glow, a, b, eye, 0.05, 16777215, 0.9F);
        }
    }

    private static void gate(ArcaneMesh glow, ArcaneMesh dark, Vec3 center, Vec3 forward, float age, float close, int color, int seed, Vec3 eye) {
        if (!(age <= 0.0F) && !(close <= 0.0F)) {
            double tall = 0.9 * ProceduralPlayerPose.outCubic(age / 5.0F) * (0.5 + 0.5 * close);
            double wide = 0.74 * Math.max(0.05, (double)outBack(Mth.clamp((age - 3.0F) / 8.0F, 0.0F, 1.0F))) * close;
            Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
            Vec3 u = side.scale(wide);
            Vec3 v = UP.scale(tall);
            Vec3 view = eye.subtract(center);
            Vec3 front = center.add(forward.scale(view.dot(forward) >= 0.0 ? 0.025 : -0.025));
            fill(dark, center, u, v, 722710, 0.96F);

            for (int arm = 0; arm < 3; arm++) {
                double turn = arm * (Math.PI * 2) / 3.0 + age * 0.07;
                glow.ribbon(t -> ArcaneMesh.radial(front, u, v, 0.96 - 0.8 * t, turn + t * 3.4), 12, forward, 0.13, color, 14273791, 0.5F * close);
            }

            double distance = Math.max(0.6, view.length());
            double px = view.dot(side) / distance;
            double py = view.y / distance;

            for (int i = 0; i < 16; i++) {
                double depth = 0.35 + 0.9 * hash(seed, i);
                double x = wrap(hash(seed, 40 + i) * 2.0 - 1.0 - px * depth);
                double y = wrap(hash(seed, 80 + i) * 2.0 - 1.0 - py * depth);
                if (!(x * x + y * y > 0.72)) {
                    Vec3 star = front.add(u.scale(x)).add(v.scale(y));
                    float twinkle = (float)(0.55 + 0.45 * Math.sin(age * 0.2 + i * 1.7)) * close;
                    double size = 0.022 + 0.025 * hash(seed, 120 + i);
                    glow.line(star.subtract(side.scale(size)), star.add(side.scale(size)), forward, size * 0.7, 16777215, twinkle);
                    glow.line(star.add(0.0, -size, 0.0), star.add(0.0, size, 0.0), forward, size * 0.7, 16777215, twinkle);
                }
            }

            glow.ring(front, u, v, 1.02, 0.0, 48, 0.22, color, 0.38F * close);
            glow.ring(front, u, v, 0.99, 0.0, 48, 0.055, 16777215, 0.95F * close);

            for (int ix = 0; ix < 4; ix++) {
                double at = -age * 0.09 + ix * (Math.PI * 2) / 4.0;
                glow.line(ArcaneMesh.radial(front, u, v, 1.06, at), ArcaneMesh.radial(front, u, v, 1.12, at + 0.35), forward, 0.05, 14273791, 0.8F * close);
            }

            float flash = 1.0F - (age - 3.0F) / 8.0F;
            if (age > 3.0F && flash > 0.0F) {
                glow.ring(front, u, v, 1.0 + (1.0F - flash) * 0.7, 0.0, 48, 0.07 * flash, color, flash);
            }
        }
    }

    static void shield(ArcaneMesh glow, Vec3 center, Vec3 forward, float age, boolean firstPerson) {
        float close = Mth.clamp((125.0F - age) / 8.0F, 0.0F, 1.0F);
        double radius = (firstPerson ? 1.05 : 0.8) * outBack(Mth.clamp(age / 7.0F, 0.0F, 1.0F)) * (0.4 + 0.6 * close);
        if (!(radius <= 0.02) && !(close <= 0.0F)) {
            float blink = age > 85.0F ? 0.72F + 0.28F * Mth.sin(age * 0.8F) : 1.0F;
            float alpha = close * blink * (firstPerson ? 0.3F : 1.0F);
            double line = firstPerson ? 0.018 : 0.035;
            Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
            double spin = age * 0.035;
            glow.ring(center, side, UP, radius, spin, 6, line, 16777215, alpha * 0.9F);
            glow.ring(center, side, UP, radius, spin, 6, line * 3.6, 9928703, alpha * 0.35F);
            glow.ring(center, side, UP, radius * 1.13, -spin, 40, line * 0.6, 14273791, alpha * 0.6F);

            for (int i = 0; i < 6; i++) {
                Vec3 corner = ArcaneMesh.radial(center, side, UP, radius, spin + i * (Math.PI * 2) / 6.0);
                glow.line(corner, ArcaneMesh.radial(center, side, UP, radius * 1.13, spin + i * (Math.PI * 2) / 6.0), forward, line, 12577279, alpha);
                if (!firstPerson) {
                    Vec3 inner = ArcaneMesh.radial(center.add(forward.scale(0.12)), side, UP, radius * 0.5, spin + (i + 0.5) * (Math.PI * 2) / 6.0);
                    Vec3 next = ArcaneMesh.radial(center.add(forward.scale(0.12)), side, UP, radius * 0.5, spin + (i + 1.5) * (Math.PI * 2) / 6.0);
                    Vec3 after = ArcaneMesh.radial(center, side, UP, radius, spin + (i + 1) * (Math.PI * 2) / 6.0);
                    glow.line(corner, inner, forward, 0.025, 14273791, alpha * 0.65F);
                    glow.line(inner, after, forward, 0.025, 14273791, alpha * 0.65F);
                    glow.line(inner, next, forward, 0.03, 9928703, alpha * 0.8F);
                    float shine = 0.05F + 0.1F * (float)Math.max(0.0, Math.sin(age * 0.12 + i * 1.05));
                    glow.quad(corner, inner, after, corner, 9928703, alpha * (shine + 0.05F));
                    glow.quad(inner, next, after, inner, 4927424, alpha * (shine + 0.05F));
                }
            }
        }
    }

    static void ripple(ArcaneMesh glow, Vec3 center, Vec3 forward, Vec3 shot, float alpha) {
        double distance = shot.distanceTo(center);
        if (!(distance > 3.0)) {
            float strength = (float)(1.0 - distance / 3.0) * alpha;
            Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
            Vec3 offset = shot.subtract(center);
            Vec3 at = center.add(side.scale(Mth.clamp(offset.dot(side), -0.6, 0.6))).add(0.0, Mth.clamp(offset.y, -0.6, 0.6), 0.0);

            for (int i = 1; i <= 3; i++) {
                glow.ring(at, side, UP, 0.16 * i + 0.3 * (1.0F - strength), 0.0, 24, 0.035, i == 1 ? 16777215 : 12577279, strength / i);
            }
        }
    }

    static void cube(ArcaneMesh glow, Vec3 ground, float age, Vec3 eye) {
        float fade = Mth.clamp((120.0F - age) / 12.0F, 0.0F, 1.0F);
        if (!(fade <= 0.0F)) {
            double half = 5.0;
            double height = 6.0;
            Vec3 base = ground.add(0.0, 0.06, 0.0);
            float floor = ProceduralPlayerPose.outCubic(age / 7.0F);
            float walls = ProceduralPlayerPose.outCubic((age - 5.0F) / 8.0F);
            float roof = ProceduralPlayerPose.outCubic((age - 11.0F) / 7.0F);

            for (int i = 0; i < 4; i++) {
                Vec3 a = corner(base, half, i);
                Vec3 b = corner(base, half, i + 1);
                Vec3 middle = a.lerp(b, 0.5);
                Vec3 lift = UP.scale(height * walls);

                for (Vec3 from : new Vec3[]{a, b}) {
                    edge(glow, from, from.lerp(middle, floor), eye, fade);
                }

                if (walls > 0.0F) {
                    edge(glow, a, a.add(lift), eye, fade);
                }

                if (roof > 0.0F) {
                    Vec3 top = UP.scale(height);

                    for (Vec3 from : new Vec3[]{a, b}) {
                        edge(glow, from.add(top), from.lerp(middle, roof).add(top), eye, fade * 0.8F);
                    }
                }

                if (walls > 0.0F) {
                    glow.gradient(a, b, b.add(0.0, 2.2 * walls, 0.0), a.add(0.0, 2.2 * walls, 0.0), 9928703, 0.2F * fade, 9928703, 0.0F);
                }
            }

            RunicSeal.draw(glow, Grimoires.get("stellar_void"), base, EAST, SOUTH, 3.3 * floor, age * 1.2, 0.6F * fade);

            for (int layer = 0; layer < 3; layer++) {
                double rise = (age / 46.0F + layer / 3.0) % 1.0;
                float alpha = (float)Math.sin(rise * Math.PI) * walls * fade * 0.5F;
                if (!(alpha < 0.01F)) {
                    for (int i = 0; i < 4; i++) {
                        seam(
                            glow,
                            corner(base, half * 0.99, i).add(0.0, rise * height, 0.0),
                            corner(base, half * 0.99, i + 1).add(0.0, rise * height, 0.0),
                            eye,
                            0.05,
                            14273791,
                            alpha
                        );
                    }
                }
            }

            for (int i = 0; i < 34; i++) {
                double rise = (age * (0.011 + 0.012 * hash(5L, i)) + hash(6L, i)) % 1.0;
                Vec3 at = base.add((hash(7L, i) - 0.5) * 9.2, rise * height, (hash(8L, i) - 0.5) * 9.2);
                float alpha = (float)Math.sin(rise * Math.PI) * walls * fade;
                seam(glow, at, at.add(0.0, 0.18 + 0.3 * hash(9L, i), 0.0), eye, 0.045, i % 3 == 0 ? 12577279 : 14273791, alpha);
            }
        }
    }

    private static void edge(ArcaneMesh glow, Vec3 a, Vec3 b, Vec3 eye, float alpha) {
        seam(glow, a, b, eye, 0.2, 9928703, alpha * 0.32F);
        seam(glow, a, b, eye, 0.055, 16777215, alpha * 0.9F);
    }

    private static Vec3 corner(Vec3 base, double half, int index) {
        int i = index & 3;
        return base.add(i != 0 && i != 3 ? half : -half, 0.0, i < 2 ? -half : half);
    }

    private static void rubble(PoseStack stack, MultiBufferSource blocks, ClientLevel world, Vec3 ground, float age, long seed) {
        BlockRenderDispatcher renderer = Minecraft.getInstance().getBlockRenderer();

        for (int i = 0; i < 12; i++) {
            double x = (hash(seed, i) - 0.5) * 8.4;
            double z = (hash(seed, 20 + i) - 0.5) * 8.4;
            BlockPos below = BlockPos.containing(ground.x + x, ground.y - 0.5, ground.z + z);
            if (world.hasChunkAt(below)) {
                BlockState state = world.getBlockState(below);
                if (state.getRenderShape() == RenderShape.MODEL && state.getFluidState().isEmpty()) {
                    float up = ProceduralPlayerPose.inOutSine((age - 4.0F - i * 0.7F) / 22.0F);
                    float down = Mth.clamp((age - 120.0F + 8.0F) / 8.0F, 0.0F, 1.0F);
                    double height = (1.0 + 3.6 * hash(seed, 40 + i)) * up * (1.0F - down * down) + 0.12 * up * Math.sin(age * 0.07 + i);
                    float size = (float)(0.16 + 0.2 * hash(seed, 60 + i))
                        * Mth.clamp(age / 4.0F, 0.0F, 1.0F)
                        * (1.0F - Mth.clamp((age - 120.0F + 3.0F) / 3.0F, 0.0F, 1.0F));
                    if (!(size <= 0.01F)) {
                        Vec3 at = ground.add(x, height + size * 0.5, z);
                        stack.pushPose();
                        stack.translate(at.x, at.y, at.z);
                        stack.mulPose(Axis.YP.rotationDegrees(age * (1.2F + i % 4) + i * 40));
                        stack.mulPose(Axis.XP.rotationDegrees(up * (age * 1.1F + i * 25)));
                        stack.scale(size, size, size);
                        stack.translate(-0.5, -0.5, -0.5);
                        renderer.renderSingleBlock(state, stack, blocks, LevelRenderer.getLightColor(world, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY);
                        stack.popPose();
                    }
                }
            }
        }
    }

    static void exile(ArcaneMesh glow, ArcaneMesh dark, Vec3 at, float age, Vec3 eye) {
        Vec3 toward = eye.subtract(at).normalize();
        Vec3 side = LeviathanBiteView.side(toward);
        Vec3 up = toward.cross(side).normalize();
        float swallow = Mth.clamp(age / 11.0F, 0.0F, 1.0F);
        float wake = Mth.clamp((age - 80.0F + 12.0F) / 12.0F, 0.0F, 1.0F);
        if (age < 80.0F) {
            double radius = age < 11.0F
                ? 0.75 * Math.sin(swallow * Math.PI * 0.86) + 0.1 * swallow
                : 0.16 + 0.03 * Math.sin(age * 0.35) + 0.5 * wake * wake * wake;
            fill(dark, at.subtract(toward.scale(0.03)), side.scale(radius), up.scale(radius), 722710, 1.0F);
            glow.ring(at, side, up, radius * 1.05, age * 0.1, 32, 0.05, 16777215, 0.95F);
            glow.ring(at, side, up, radius * 1.3, -age * 0.1, 32, 0.15 * Math.min(1.0, radius * 3.0), 9928703, 0.5F);
            glow.glowDisc(at.subtract(toward.scale(0.08)), side, up, radius * 2.6 + 0.2, 9928703, 0.45F);
            Vec3 tilt = new Vec3(0.25, 0.3, 0.92).normalize();

            for (int arm = 0; arm < 3; arm++) {
                double turn = arm * (Math.PI * 2) / 3.0 + age * (0.18 + 0.4 * wake);
                glow.ribbon(t -> ArcaneMesh.radial(at, EAST, tilt, radius * (2.9 - 1.5 * t) + 0.12, turn + t * 2.6), 10, UP, 0.06, 9928703, 14273791, 0.8F);
            }
        }

        if (age < 12.0F) {
            for (int i = 0; i < 14; i++) {
                double angle = i * (Math.PI * 2) / 14.0 + hash(2L, i) * 0.5;
                double outer = (1.5 + hash(3L, i)) * (1.0F - swallow * swallow);
                double height = (hash(4L, i) - 0.5) * 0.5;
                glow.ribbon(
                    t -> ArcaneMesh.radial(at.add(0.0, height * (1.0 - t), 0.0), side, up, outer * (1.0 - t) + 0.1, angle + t * 1.5),
                    8,
                    toward,
                    0.08,
                    9928703,
                    i % 3 == 0 ? 16777215 : 14273791,
                    0.85F * (1.0F - swallow * 0.6F)
                );
            }

            glow.ring(at, side, up, 2.1 * (1.0F - swallow) + 0.1, 0.0, 48, 0.07, 14273791, 0.3F + 0.6F * swallow);
        }

        if (age >= 80.0F) {
            shatter(glow, at, eye, 1.9, (age - 80.0F) / 16.0F, 11, 23);
        }
    }

    static void ethereal(ArcaneMesh glow, Vec3 feet, Vec3 forward, Vec3 motion, float age, Vec3 eye, boolean firstPerson) {
        float in = Mth.clamp(age / 13.0F, 0.0F, 1.0F);
        float out = Mth.clamp((240.0F - age) / 13.0F, 0.0F, 1.0F);
        if (!(out <= 0.0F)) {
            float pass = in < 1.0F ? in : (out < 1.0F ? out : -1.0F);
            if (pass >= 0.0F) {
                for (int i = 0; i < 4; i++) {
                    double at = Mth.clamp(pass * 1.45 - i * 0.13, 0.0, 1.0);
                    float alpha = (float)Math.sin(at * Math.PI);
                    glow.ring(
                        feet.add(0.0, at * 2.0, 0.0),
                        EAST,
                        SOUTH,
                        0.72 - 0.2 * at,
                        age * 0.2 + i,
                        36,
                        0.06,
                        i == 0 ? 16777215 : 9928703,
                        alpha * (firstPerson ? 0.5F : 0.9F)
                    );
                }
            }

            if (firstPerson) {
                for (int i = 0; i < 12; i++) {
                    double angle = i * (Math.PI * 2) / 12.0 + age * 0.02;
                    double radius = 1.7 + 0.8 * hash(31L, i);
                    star(
                        glow,
                        feet.add(Math.cos(angle) * radius, 0.5 + 1.7 * hash(32L, i) + 0.1 * Math.sin(age * 0.08 + i), Math.sin(angle) * radius),
                        eye,
                        0.05,
                        (float)(0.35 + 0.25 * Math.sin(age * 0.15 + i * 2)) * in * out
                    );
                }
            } else {
                Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
                int ghosts = motion.lengthSqr() > 0.006 ? 3 : 1;

                for (int ghost = ghosts - 1; ghost >= 0; ghost--) {
                    float presence = in * in * out * (ghost == 0 ? 1.0F : 0.3F / ghost);
                    Vec3 shift = motion.scale(-1.8 * ghost);
                    Vec3[] points = new Vec3[FIGURE.length];

                    for (int i = 0; i < points.length; i++) {
                        double[] p = FIGURE[i];
                        double sway = 0.025 * Math.sin(age * 0.11 + i * 1.3);
                        points[i] = feet.add(shift).add(forward.scale(p[0] + sway)).add(right.scale(p[2] + sway)).add(0.0, p[1] + sway, 0.0);
                    }

                    for (int[] link : LINKS) {
                        seam(glow, points[link[0]], points[link[1]], eye, 0.08, 9928703, presence * 0.22F);
                        seam(glow, points[link[0]], points[link[1]], eye, 0.016, 14273791, presence * 0.5F);
                    }

                    if (ghost <= 0) {
                        for (int i = 0; i < points.length; i++) {
                            star(glow, points[i], eye, i != 0 && i != 8 ? 0.1 : 0.15, presence * (float)(0.7 + 0.3 * Math.sin(age * 0.23 + i * 1.9)));
                        }

                        int hop = (int)(age / 4.0F) % LINKS.length;
                        Vec3 spark = points[LINKS[hop][0]].lerp(points[LINKS[hop][1]], age / 4.0F % 1.0F);
                        star(glow, spark, eye, 0.1, presence);
                    }
                }
            }
        }
    }

    private static void shatter(ArcaneMesh glow, Vec3 at, Vec3 eye, double size, float t, int cracks, int seed) {
        if (!(t < 0.0F) && !(t >= 1.0F)) {
            Vec3 toward = eye.subtract(at).normalize();
            Vec3 side = LeviathanBiteView.side(toward);
            Vec3 up = toward.cross(side).normalize();
            float fade = 1.0F - t;
            float grow = ProceduralPlayerPose.outCubic(t * 2.6F);

            for (int i = 0; i < cracks; i++) {
                double angle = i * (Math.PI * 2) / cracks + hash(seed, i) * 0.5;
                double length = size * (0.6 + 0.6 * hash(seed, 20 + i)) * grow;
                Vec3 before = at;

                for (int joint = 1; joint <= 3; joint++) {
                    double bend = angle + (hash(seed, 40 + i * 3 + joint) - 0.5) * 0.8;
                    Vec3 next = before.add(side.scale(Math.cos(bend) * length / 3.0)).add(up.scale(Math.sin(bend) * length / 3.0));
                    seam(glow, before, next, eye, 0.16 * fade, 9928703, fade * 0.4F);
                    seam(glow, before, next, eye, 0.05 * fade * (1.2 - joint * 0.25), 16777215, fade);
                    before = next;
                }
            }

            glow.ring(at, side, up, size * (0.25 + 0.95 * grow), 0.0, 40, 0.09 * fade, 14273791, fade * 0.9F);
            float flash = 1.0F - t * 2.6F;
            if (flash > 0.0F) {
                glow.glowDisc(at, side, up, size * 0.95, 9928703, flash * 0.7F);
                glow.glowDisc(at, side, up, size * 0.45, 16777215, flash);
            }
        }
    }

    private static void star(ArcaneMesh glow, Vec3 at, Vec3 eye, double size, float alpha) {
        Vec3 toward = eye.subtract(at).normalize();
        Vec3 side = LeviathanBiteView.side(toward);
        Vec3 up = toward.cross(side).normalize();
        glow.glowDisc(at, side, up, size * 1.5, 12577279, alpha * 0.55F);
        glow.line(at.subtract(side.scale(size)), at.add(side.scale(size)), toward, size * 0.22, 16777215, alpha);
        glow.line(at.subtract(up.scale(size)), at.add(up.scale(size)), toward, size * 0.22, 16777215, alpha);
    }

    private static void seam(ArcaneMesh glow, Vec3 a, Vec3 b, Vec3 eye, double width, int color, float alpha) {
        glow.line(a, b, eye.subtract(a.add(b).scale(0.5)), width, color, alpha);
    }

    private static void fill(ArcaneMesh dark, Vec3 center, Vec3 u, Vec3 v, int color, float alpha) {
        Vec3 before = center.add(u);

        for (int i = 1; i <= 32; i++) {
            Vec3 after = ArcaneMesh.radial(center, u, v, 1.0, (Math.PI * 2) * i / 32.0);
            dark.quad(center, before, after, center, color, alpha);
            before = after;
        }
    }

    private static Vec3 flat(Vec3 look) {
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        return flat.lengthSqr() > 1.0E-4 ? flat.normalize() : SOUTH;
    }

    private static double wrap(double value) {
        return Mth.positiveModulo(value + 1.0, 2.0) - 1.0;
    }

    private static float outBack(float t) {
        double c = 1.6;
        return (float)(1.0 + (c + 1.0) * Math.pow(t - 1.0F, 3.0) + c * Math.pow(t - 1.0F, 2.0));
    }

    private static double hash(long seed, int salt) {
        long h = seed * -7046029254386353131L + salt * -4417276706812531889L;
        h ^= h >>> 31;
        h *= -4658895280553007687L;
        h ^= h >>> 29;
        return (h >>> 11) * 1.110223E-16F;
    }
}
