package com.arcanegrimoires.client;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.client.vfx.ArcaneBookArt;
import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.client.vfx.RunicSeal;
import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import com.arcanegrimoires.ritual.RitualOrder;
import com.arcanegrimoires.ritual.RitualSequence;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.ritual.RitualSequence.*;

final class GrimoireRitualRenderer extends EntityRenderer<GrimoireRitualEntity> {
    // The beam intersects the book. Test depth against terrain, but never mask the cover or pages.
    private static final RenderType RITUAL_LIGHT = RenderType.create("arcane_ritual_light",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 NORTH = new Vec3(0, 0, -1);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    GrimoireRitualRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(GrimoireRitualEntity entity) {
        return ArcaneBookArt.TEXTURE;
    }

    @Override
    public boolean shouldRender(GrimoireRitualEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.shouldRender(x, y, z);
    }

    @Override
    public void render(GrimoireRitualEntity entity, float yaw, float partial, PoseStack stack,
                       MultiBufferSource buffers, int light) {
        float age = entity.age(partial);
        if (entity.first() == null || age >= entity.duration()) return;
        var glow = new ArcaneMesh(stack, buffers.getBuffer(RITUAL_LIGHT));
        float appear = ease(age, 0, 16);
        boolean extra = entity.second() != null && age >= SURPRISE;
        float time = age - (extra ? SECOND_REVEAL : REVEAL);
        var chosen = extra ? entity.second() : entity.first();
        float fade = appear * (1 - ease(age, entity.duration() - RETURN, RETURN));
        seal(glow, entity, age, fade, extra);
        if (time >= IGNITE - 2 && time < DELIVERED)
            beam(glow, chosen, delivery(entity.front(), extra, time), entity.front(), time, extra);

        int winner = entity.firstSlot();
        if (age < SURPRISE) {
            for (int slot = 0; slot < RitualOrder.SIZE; slot++) {
                float visibility = RitualSequence.visibility(slot, winner, age);
                if (visibility <= .01F) continue;
                int index = slot;
                glow.ribbon(t -> entity.bookPosition(index, Math.max(0, age - (float)(6 * (1 - t)))),
                        5, UP, .084, 0xE0A040, 0xFFF6DC, appear * visibility * .64F);
            }
            for (int slot = 0; slot < RitualOrder.SIZE; slot++) {
                boolean selected = slot == winner;
                float visibility = RitualSequence.visibility(slot, winner, age);
                if (visibility <= .01F) continue;
                volume(stack, buffers, entity.book(slot), entity.bookPosition(slot, age),
                        entity.facing(), age, selected ? time : -100, false, appear * visibility,
                        selected ? awakening(time) : farewell(age - discardTime(slot, winner)));
            }
        } else if (extra && time < DELIVERED) {
            float visibility = ease(time, -12, 13) * (1 - ease(time, DELIVERED - 11, 11));
            volume(stack, buffers, chosen, delivery(entity.front(), true, time),
                    entity.facing(), age, time, true, visibility, awakening(time));
        }
    }

    private void volume(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, Vec3 at,
                        float facing, float age, float time, boolean extra, float alpha, ArcaneBookArt.Lights lights) {
        if (alpha < .01F) return;
        float portrait = extra ? 1 : ease(time, -12, 14);
        float turn = ease(time, FLIGHT - 5, 35);
        float sign = extra ? -1 : 1;
        float radial = (float)Math.toDegrees(Math.atan2(at.x, at.z));
        float yaw = Mth.rotLerp(portrait, radial - 90, -facing - 90 - sign * 52 * turn);
        float size = (.94F + .48F * portrait - .24F * turn) * (float)Math.sqrt(alpha);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        float sway = portrait * (1 - turn) * 14 * Mth.sin(time * .105F);
        stack.mulPose(Axis.YP.rotationDegrees(yaw + sway));
        stack.mulPose(Axis.ZP.rotationDegrees((1 - portrait) * (8 + Mth.sin(age * .13F) * 10)));
        stack.mulPose(Axis.XP.rotationDegrees(-7 - 18 * turn));
        stack.scale(size, size, size);
        ArcaneBookArt.upright(stack, buffers, book, age, age * .082F, ease(time, OPEN, 10), alpha, lights);
        stack.popPose();
    }

    /** All the gems sleep. A glint runs over them, slower each time, until it stops at its own and wakes it up. */
    private static ArcaneBookArt.Lights awakening(float time) {
        float own = ease(time, IGNITE - 1, 5);
        float jolt = own * (1 - ease(time, IGNITE + 4, 16));
        float open = ease(time, OPEN, 12) * (1 - ease(time, DELIVERED - 11, 11));
        return new ArcaneBookArt.Lights(own, time < IGNITE + 8 ? search(time) : -1, Math.max(jolt * 2, open), 0);
    }

    /** A discarded grimoire shows for an instant which one it was, and goes out. */
    private static ArcaneBookArt.Lights farewell(float since) {
        return new ArcaneBookArt.Lights(ease(since, -16, 5) * (1 - ease(since, -7, 5)), -1, 0, 0);
    }

    private void seal(ArcaneMesh glow, GrimoireRitualEntity entity, float age, float fade, boolean extra) {
        Vec3 ground = new Vec3(0,.1,0);
        float color = ease(age, REVEAL + IGNITE - 2, 10);
        float shift = extra ? ease(age, SECOND_REVEAL + IGNITE - 2, 10) : 0;
        if (color < 1) RunicSeal.ritual(glow, ground, EAST, NORTH, 4.18, age, fade * (1 - color) * .85F);
        if (color > 0 && shift < 1) RunicSeal.draw(glow, entity.first(), ground, EAST, NORTH,
                4.18, age, fade * color * (1 - shift) * .92F);
        if (extra) {
            RunicSeal.draw(glow, entity.second(), ground, EAST, NORTH, 4.18, age, fade * shift * .95F);
            float wave = ease(age, SURPRISE, 17);
            glow.ring(ground.add(0,.12,0), EAST, NORTH, .2 + 6 * wave, 0, 80, .22, 0xFFF5C7, 1-wave);
            if (wave < 1) {
                glow.ring(ground, EAST, NORTH, .25 + 6.4 * wave, 0, 96, .46, 0xFFB32E, .87F*(1-wave));
                glow.ring(ground.add(0,.22,0), EAST, NORTH, .18 + 5.5 * wave, 0, 80, .09, 0xFFEE84, 1-wave);
            }
        }
        int hue = shift > .5F ? entity.second().color : entity.first().color;
        double angle = rotation(age) - age * .018;
        for (int i = 0; i < 12; i++) {
            double a = angle + Math.TAU * i / 12;
            Vec3 p = ArcaneMesh.radial(ground, EAST, NORTH, 3.79, a);
            glow.line(p, p.add(0,.42 + .23*Math.sin(age*.12 + i),0), EAST, .038,
                    color > .5 ? hue : 0xFFE2A2, fade*.7F);
        }
        glow.ring(ground.add(0,.05,0), EAST, NORTH, 2.65, -angle, 12, .032,
                color > .5 ? hue : 0xFFE2A2, fade * .7F);
    }

    private void beam(ArcaneMesh glow, AbstractGrimoire book, Vec3 at, Vec3 front, float time, boolean extra) {
        float power = ease(time, IGNITE - 2, 8) * (1 - ease(time, FLIGHT, 21));
        int edge = book.rarity.color, hue = book.color;
        Vec3 foot = new Vec3(at.x,.13,at.z);
        if (power > 0) {
            RunicSeal.draw(glow, book, foot, EAST, NORTH, .98, -time, power);
            for (int i = 0; i < 20; i++) {
                double a = Math.TAU*i/20;
                Vec3 base = ArcaneMesh.radial(foot, EAST, NORTH, .30, a);
                Vec3 next = ArcaneMesh.radial(foot, EAST, NORTH, .30, a+Math.TAU/20);
                glow.quad(base, next, next.add(0,9,0), base.add(0,9,0), hue, .14F*power);
            }
            for (int i = 0; i < 3; i++) {
                double phase = i * Math.TAU/3 - time*.09;
                glow.ribbon(t -> ArcaneMesh.radial(foot.add(0,t*7,0), EAST,NORTH,
                        .255+.025*t,phase+t*5), 16, EAST, .025, hue, hue, .58F*power);
                double rise = Mth.frac(i/3.0 + (time+18)*.021);
                Vec3 ring = foot.add(0, rise * (at.y - foot.y), 0);
                float light = power * (float)Math.sin(Math.PI*rise);
                glow.ring(ring, EAST, NORTH, .39, phase, 32, .019, hue, light);
                for (int mark = 0; mark < 8; mark++) {
                    double a = phase + mark * Math.PI/4;
                    Vec3 p = ArcaneMesh.radial(ring,EAST,NORTH,.39,a);
                    Vec3 q = ArcaneMesh.radial(ring,EAST,NORTH,.46,a+.09);
                    glow.line(p, q.add(0,.07,0), UP, .024, hue, light);
                }
            }
            for (int i = 0; i < 26; i++) {
                double t = Mth.frac(i*.618 + (time+18)*.016);
                Vec3 spark = ArcaneMesh.radial(foot.add(0,t*(at.y-foot.y),0), EAST,NORTH,.27+(1-t)*(.13+i%4*.11),i*2.4+time*.052);
                glow.cross(spark, spark.add(0,.11,0), .033, hue, power*(float)Math.sin(Math.PI*t));
            }
        }
        float wake = ease(time, IGNITE, 13);
        if (wake > 0 && wake < 1) {
            Vec3 side = new Vec3(-front.z, 0, front.x);
            // The gem wakes up: a wave leaves the book, upright and facing whoever was chosen.
            glow.ring(at, side, UP, .55 + 1.5 * wake, 0, 64, .07 * (1 - wake) + .01, hue, .7F * (1 - wake));
            glow.ring(at, side, UP, .5 + 1.1 * wake, 0, 64, .03, 0xFFF3CF, 1 - wake);
        }
        float bloom = ease(time, OPEN, 10) * (1 - ease(time, BURST, 16));
        if (bloom > 0) {
            double radius = .35 + 1.95 * ease(time, OPEN, 25);
            glow.ring(at, EAST, NORTH, radius, 0, 48,.073, hue, bloom);
            glow.ring(at, EAST, NORTH, radius*.93, 0, 48,.032, edge, bloom);
        }
    }
}
