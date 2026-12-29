package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Pillars;
import com.arcanegrimoires.magic.StoneHammer;
import com.arcanegrimoires.net.ArcaneVisuals.SpellCue;
import com.arcanegrimoires.net.StoneCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything the reworked Roca Primordial draws, driven by {@link StoneCue}. Pieces are built from the local rock. */
final class StoneView {
    private static final int AMBER = 0xFFD27A, OCHRE = 0xC89145;
    private static final int LIMIT = 96, SPIKE_LIFE = 34, BURST_LIFE = 26, ECHO_LIFE = 14, ROCK_LIFT = 6, HAMMER_REST = 12, HAMMER_CRUMBLE = 9;
    private static final ResourceLocation[] CRACKS = {ArcaneGrimoires.id("block/stone/pillar_cracks_1"),
            ArcaneGrimoires.id("block/stone/pillar_cracks_2"), ArcaneGrimoires.id("block/stone/pillar_cracks_3")};

    private record Key(int player, long id) {}
    private record Pillar(Vec3 foot, BlockState stone, int height, int end, List<BlockState> layers) {
        int start() { return end - Pillars.LIFE; }
    }
    private record Spike(Vec3 foot, Vec3 heading, StoneProp prop, int seed, int start) {}
    private record Burst(Vec3 foot, BlockState stone, int height, List<BlockState> layers, boolean strong, int start) {}
    private record Echo(Vec3 center, double radius, int start) {}

    private static final class Rock {
        Vec3 from, to;
        StoneProp prop;
        int updated, born;
        boolean lifting, struck;
    }

    private static final class Hammer {
        final long id;
        final StoneProp prop = new StoneProp(StoneProp.Shape.HAMMER, 0xFFFFFFFF);
        Vec3 previous, center;
        float yaw, oldPower, power;
        int born, phase, changed;

        Hammer(long id) { this.id = id; }
    }

    private static final Map<Long, Pillar> PILLARS = new LinkedHashMap<>();
    private static final Map<Key, Rock> ROCKS = new LinkedHashMap<>();
    private static final Map<Integer, Hammer> HAMMERS = new HashMap<>();
    private static final List<Spike> SPIKES = new ArrayList<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Echo> ECHOES = new ArrayList<>();
    private static int tick;

    private StoneView() {}

    static void register() {
        ModelLoadingPlugin.register(context -> context.addModels(CRACKS));
        ClientPlayNetworking.registerGlobalReceiver(StoneCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (context.client().level != null && finite(cue.point()) && finite(cue.other())) { accept(cue); }
        });
    }

    private static boolean finite(Vec3 v) { return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z); }

    private static void accept(StoneCue cue) {
        switch (cue.kind()) {
            case PILLAR -> {
                if (cue.a() < 1 || cue.a() > Pillars.HEIGHT || cue.b() < 1 || cue.b() > Pillars.LIFE) { return; }
                var known = PILLARS.get(cue.id());
                var layers = known != null ? known.layers : Pillars.column(Minecraft.getInstance().level,
                        BlockPos.containing(cue.point()).below(), cue.a());
                PILLARS.put(cue.id(), new Pillar(cue.point(), cue.stone(), cue.a(), tick + cue.b(), layers));
            }
            case SHATTER -> {
                var broken = PILLARS.remove(cue.id());
                add(BURSTS, new Burst(cue.point(), cue.stone(), Mth.clamp(cue.a(), 1, Pillars.HEIGHT),
                        broken != null ? broken.layers : List.of(cue.stone()), cue.b() == 1, tick));
            }
            case SPIKE -> add(SPIKES, new Spike(cue.point(), cue.other(),
                    new StoneProp(StoneProp.Shape.SPIKE, StoneProp.tint(cue.stone())).play("erupt", false, 0), cue.a() * 31 + (int) cue.id(), tick));
            case ECHO -> add(ECHOES, new Echo(cue.point(), Mth.clamp(cue.other().x, 0, 16), tick));
            case ROCK -> {
                var rock = ROCKS.computeIfAbsent(new Key(cue.player(), cue.id()), key -> {
                    var fresh = new Rock();
                    fresh.born = tick;
                    fresh.prop = new StoneProp(StoneProp.Shape.BOULDER, StoneProp.tint(cue.stone()));
                    return fresh;
                });
                rock.from = cue.point();
                rock.to = cue.other();
                rock.updated = tick;
                rock.lifting = cue.a() < 0;
                rock.struck = cue.b() == 1;
            }
            case HAMMER -> swing(cue);
        }
    }

    private static void swing(StoneCue cue) {
        var hammer = HAMMERS.get(cue.player());
        if (cue.a() == StoneHammer.CANCEL) {
            if (hammer != null && hammer.id == cue.id()) { HAMMERS.remove(cue.player()); }
            return;
        }
        float power = (float) Mth.clamp(cue.other().y, 0, 1);
        if (hammer == null || hammer.id != cue.id()) {
            hammer = new Hammer(cue.id());
            hammer.born = hammer.changed = tick;
            hammer.center = cue.point();
            hammer.power = power;
            // Swung from the side, so the haft never covers the target in first person.
            hammer.yaw = (float) Math.atan2(-cue.other().x, -cue.other().z) + .75F;
            HAMMERS.put(cue.player(), hammer);
        }
        hammer.previous = hammer.center;
        hammer.center = cue.point();
        hammer.oldPower = hammer.power;
        hammer.power = power;
        if (hammer.phase != cue.a()) {
            hammer.phase = cue.a();
            hammer.changed = tick;
        }
    }

    private static <T> void add(List<T> list, T value) {
        list.add(value);
        if (list.size() > LIMIT) { list.removeFirst(); }
    }

    static boolean visible() {
        return !(PILLARS.isEmpty() && ROCKS.isEmpty() && HAMMERS.isEmpty() && SPIKES.isEmpty() && BURSTS.isEmpty() && ECHOES.isEmpty());
    }

    static void clear() {
        PILLARS.clear();
        ROCKS.clear();
        HAMMERS.clear();
        SPIKES.clear();
        BURSTS.clear();
        ECHOES.clear();
    }

    static void update(ClientLevel level, int now) {
        tick = now;
        PILLARS.values().removeIf(pillar -> tick > pillar.end + 4);
        ROCKS.values().removeIf(rock -> tick - rock.updated > (rock.lifting ? ROCK_LIFT + 4 : 2));
        SPIKES.removeIf(spike -> tick - spike.start >= SPIKE_LIFE);
        BURSTS.removeIf(burst -> tick - burst.start >= BURST_LIFE);
        ECHOES.removeIf(echo -> tick - echo.start >= ECHO_LIFE);
        HAMMERS.values().removeIf(hammer -> {
            if (tick != hammer.changed && hammer.phase != StoneHammer.CHARGE) {
                hammer.previous = hammer.center;
                hammer.oldPower = hammer.power;
            }
            int limit = hammer.phase == StoneHammer.CHARGE ? StoneHammer.FULL + 10
                    : hammer.phase == StoneHammer.DROP ? StoneHammer.FALL + 10 : HAMMER_REST + HAMMER_CRUMBLE;
            return tick - hammer.changed >= limit;
        });
    }

    /** Holds the arms overhead for as long as the key is down, then swings together with the hammer. */
    static float hammerPose(SpellCue cue, float age, float now) {
        int charge = SpellVisual.get(com.arcanegrimoires.book.Grimoires.get(cue.book()), cue.slot()).charge();
        var hammer = HAMMERS.get(cue.player());
        if (hammer == null || hammer.id != cue.sequence()) { return age < 3 ? age : Math.max(age, charge + 23); }
        if (hammer.phase == StoneHammer.CHARGE) { return Math.min(age, charge); }
        float drop = now - hammer.changed + (hammer.phase == StoneHammer.IMPACT ? StoneHammer.FALL : 0);
        return charge + Math.max(0, drop - 3);
    }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, int now, float partial) {
        float time = now + partial;
        for (var spike : SPIKES) { if (near(spike.foot, eye)) { spike(stack, buffers, spike, time); } }
        for (var pillar : PILLARS.values()) { if (near(pillar.foot, eye)) { pillar(stack, buffers, glow, pillar, time); } }
        for (var rock : ROCKS.values()) { if (near(rock.to, eye)) { rock(stack, buffers, glow, rock, time); } }
        for (var burst : BURSTS) { if (near(burst.foot, eye)) { burst(stack, buffers, glow, burst, time - burst.start); } }
        for (var echo : ECHOES) { if (near(echo.center, eye)) { shock(glow, echo.center, echo.radius, (time - echo.start) / ECHO_LIFE); } }
        for (var hammer : HAMMERS.values()) { if (near(hammer.center, eye)) { hammer(stack, buffers, glow, hammer, time, partial); } }
    }

    private static boolean near(Vec3 point, Vec3 eye) { return point.distanceToSqr(eye) < 80 * 80; }

    private static double noise(int seed) {
        double raw = Math.sin(seed * 79.17 + 23.1) * 15973.382;
        return raw - Math.floor(raw);
    }

    private static double ease(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Overshoots a little before settling, so the stone punches out of the ground. */
    private static double punch(double t) {
        t = Mth.clamp(t, 0, 1) - 1;
        return 1 + 2.4 * t * t * t + 1.4 * t * t;
    }

    /** The brightest light around a point: the pillars are solid blocks, and it is always dark inside them. */
    private static int lightAt(Vec3 point) {
        var level = Minecraft.getInstance().level;
        if (level == null) { return LightTexture.FULL_BRIGHT; }
        BlockPos pos = BlockPos.containing(point);
        int light = LevelRenderer.getLightColor(level, pos), block = LightTexture.block(light), sky = LightTexture.sky(light);
        for (Direction side : Direction.values()) {
            light = LevelRenderer.getLightColor(level, pos.relative(side));
            block = Math.max(block, LightTexture.block(light));
            sky = Math.max(sky, LightTexture.sky(light));
        }
        return LightTexture.pack(block, sky);
    }

    /** A piece of local rock centered on the current origin. */
    private static void chunk(PoseStack stack, MultiBufferSource buffers, BlockState stone, double w, double h, double d, int light) {
        if (w < .01 || h < .01 || d < .01) { return; }
        stack.pushPose();
        stack.scale((float) w, (float) h, (float) d);
        stack.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(stone, stack, buffers, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    private static void model(PoseStack stack, MultiBufferSource buffers, ResourceLocation id, float brightness, int light) {
        var client = Minecraft.getInstance();
        client.getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                client.getModelManager().getModel(id), brightness, brightness, brightness, light, OverlayTexture.NO_OVERLAY);
    }

    private static void spike(PoseStack stack, MultiBufferSource buffers, Spike spike, float time) {
        stack.pushPose();
        stack.translate(spike.foot.x, spike.foot.y - .05, spike.foot.z);
        // Leans along the line, as if the wave had pushed it out.
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(spike.heading.x, spike.heading.z)));
        stack.mulPose(Axis.XP.rotation((float) (.10 + .16 * noise(spike.seed + 4))));
        stack.mulPose(Axis.YP.rotation((float) (noise(spike.seed + 1) * Math.PI * 2)));
        float size = (float) (.72 + .3 * noise(spike.seed + 6));
        stack.scale(size, size, size);
        spike.prop.render(stack, buffers, time, lightAt(spike.foot.add(0, .5, 0)));
        stack.popPose();
    }

    /** The pillar's own blocks, moved by a share of its height: 0 is fully out and -1 fully buried. */
    private static void column(PoseStack stack, MultiBufferSource buffers, Vec3 foot, List<BlockState> layers, double shift) {
        for (int layer = 0; layer < layers.size(); layer++) {
            Vec3 at = foot.add(0, layer + .5 + shift * layers.size(), 0);
            if (at.y < foot.y - .5) { continue; }
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            chunk(stack, buffers, layers.get(layer), .998, .998, .998, lightAt(new Vec3(at.x, Math.max(at.y, foot.y + .5), at.z)));
            stack.popPose();
        }
    }

    /** Earth pushed aside around the foot, so the pillar grows out of the ground instead of standing on it. */
    private static void clods(PoseStack stack, MultiBufferSource buffers, Vec3 foot, BlockState stone, double age, int light) {
        int seed = (int) (foot.x * 31 + foot.z * 17);
        for (int i = 0; i < 11; i++) {
            double grow = punch((age - (i % 4) * .8) / 7), size = .2 + .24 * noise(seed + i * 3);
            if (grow <= 0) { continue; }
            stack.pushPose();
            stack.translate(foot.x, foot.y, foot.z);
            stack.mulPose(Axis.YP.rotation((float) (i * Math.PI * 2 / 11 + noise(seed + i) * .4)));
            stack.translate(0, -.3 * (1 - grow) - .02, .56 + .16 * noise(seed + i + 40));
            stack.mulPose(Axis.XP.rotation((float) (.35 + .4 * noise(seed + i * 5))));
            stack.mulPose(Axis.ZP.rotation((float) ((noise(seed + i * 7) - .5) * .7)));
            chunk(stack, buffers, stone, size, size * (.8 + .7 * noise(seed + i * 11)), size * .8, light);
            stack.popPose();
        }
    }

    private static void pillar(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Pillar pillar, float time) {
        float age = time - pillar.start(), left = pillar.end - time;
        double rise = punch(age / Pillars.RISE);
        double wear = 1 - left / Pillars.LIFE;
        float pulse = (float) (.78 + .22 * Math.sin(time * (wear > .75 ? .55 : .16)));
        int light = lightAt(pillar.foot.add(0, 1, 0));
        // The ground slides out of itself until the real blocks take over.
        var level = Minecraft.getInstance().level;
        if (age < 30 && level != null && level.getBlockState(BlockPos.containing(pillar.foot).above(pillar.height - 1)).isAir()) {
            column(stack, buffers, pillar.foot, pillar.layers, Math.min(1, rise) - 1);
        }
        clods(stack, buffers, pillar.foot, pillar.stone, age, light);
        stack.pushPose();
        stack.translate(pillar.foot.x - .5, pillar.foot.y, pillar.foot.z - .5);
        int crack = wear > .88 ? 2 : wear > .7 ? 1 : wear > .45 ? 0 : -1;
        if (crack >= 0) {
            for (int layer = 0; layer < pillar.height; layer++) {
                model(stack, buffers, CRACKS[crack], pulse, LightTexture.FULL_BRIGHT);
                stack.translate(0, 1, 0);
            }
        }
        stack.popPose();
        glow.circle(pillar.foot.add(0, .04, 0), 1.1 * rise, time * .02, 28, OCHRE, .5F * pulse);
        glow.circle(pillar.foot.add(0, .05, 0), .92 * rise, -time * .03, 7, AMBER, .42F * pulse);
        if (age < 16) { shock(glow, pillar.foot, 2, age / 16); }
    }

    private static void rock(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Rock rock, float time) {
        if (rock.struck && time - rock.updated > 1) { return; }
        double part = rock.lifting ? ease((time - rock.born) / ROCK_LIFT) : Mth.clamp(time - rock.updated, 0, 1);
        Vec3 at = rock.from.lerp(rock.to, part);
        float spin = time - rock.born;
        Vec3 heading = rock.to.subtract(rock.from);
        rock.prop.play(rock.lifting ? "lift" : "fly", !rock.lifting, rock.lifting ? 0 : 1);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        if (!rock.lifting) { stack.mulPose(Axis.YP.rotation((float) Math.atan2(-heading.x, -heading.z))); }
        rock.prop.render(stack, buffers, time, lightAt(at));
        stack.popPose();
        if (rock.lifting) {
            glow.circle(rock.from.add(0, .06, 0), .7 + .3 * part, spin * .2, 7, AMBER, (float) (.7 * (1 - part * .5)));
            return;
        }
        if (heading.lengthSqr() < 1.0E-6) { return; }
        heading = heading.normalize();
        for (int i = 0; i < 3; i++) {
            Vec3 offset = new Vec3((noise(i) - .5) * .7, (noise(i + 4) - .5) * .7, (noise(i + 8) - .5) * .7);
            glow.cross(at.add(offset).subtract(heading.scale(1.5 + noise(i + 12))), at.add(offset), .035, OCHRE, .45F);
        }
    }

    /** Fragments thrown on a real arc, larger and faster when a technique broke the pillar. */
    private static void burst(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Burst burst, float age) {
        // Worn out, the column simply sinks back where it came from.
        if (!burst.strong && age < 10) { column(stack, buffers, burst.foot, burst.layers, -ease(age / 9)); }
        int count = burst.strong ? 30 : 10, light = lightAt(burst.foot.add(0, 1, 0));
        double fade = 1 - ease((age - BURST_LIFE * .6) / (BURST_LIFE * .4));
        for (int i = 0; i < count; i++) {
            double angle = i * 2.399963, speed = (burst.strong ? .2 : .05) * (.6 + .8 * noise(i + 3));
            double y = noise(i + 40) * burst.height + (burst.strong ? .30 : .05) * noise(i + 11) * age - .028 * age * age;
            double r = .3 + speed * age, size = (.2 + .26 * noise(i + 21)) * fade;
            if (y < size / 2) { y = size / 2; }
            stack.pushPose();
            stack.translate(burst.foot.x + Math.cos(angle) * r, burst.foot.y + y, burst.foot.z + Math.sin(angle) * r);
            stack.mulPose(Axis.YP.rotation((float) (angle + age * .1)));
            stack.mulPose(Axis.XP.rotation((float) (age * (.1 + .3 * noise(i + 31)))));
            chunk(stack, buffers, burst.layers.get(i % burst.layers.size()), size, size * (.7 + .6 * noise(i)), size, light);
            stack.popPose();
        }
        if (burst.strong) { shock(glow, burst.foot, 4, age / 13); }
    }

    private static void shock(ArcaneMesh glow, Vec3 center, double radius, double progress) {
        if (progress < 0 || progress >= 1) { return; }
        double open = 1 - (1 - progress) * (1 - progress);
        float alpha = (float) (1 - progress);
        glow.circle(center.add(0, .09, 0), radius * open, 0, 44, AMBER, alpha);
        glow.circle(center.add(0, .14, 0), radius * open * .8, .2, 44, OCHRE, alpha * .7F);
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.PI / 5 + noise(i) * .4;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            glow.line(center.add(out.scale(radius * open * .45)).add(0, .08, 0), center.add(out.scale(radius * open)).add(0, .08, 0),
                    new Vec3(0, 1, 0), .09, AMBER, alpha * .8F);
        }
    }

    private static void hammer(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Hammer hammer, float time, float partial) {
        Vec3 center = hammer.previous.lerp(hammer.center, partial);
        float power = Mth.lerp(partial, hammer.oldPower, hammer.power), stage = time - hammer.changed;
        double size = 1.7 + 1.1 * power, reach = StoneHammer.radius(power), emerge = ease((time - hammer.born) / 9);
        switch (hammer.phase) {
            case StoneHammer.CHARGE -> hammer.prop.play("charge", false, 0);
            case StoneHammer.DROP -> {
                hammer.prop.play("drop", false, 1);
                double t = Mth.clamp(stage / StoneHammer.FALL, 0, 1);
                for (int i = -2; i <= 2; i++) {
                    Vec3 top = center.add(i * .4 * size, size * 2.4 * (1 - t) + 1, (noise(i + 9) - .5) * size);
                    glow.cross(top.add(0, size * t, 0), top, .05, AMBER, (float) (.5 * t));
                }
            }
            default -> {
                hammer.prop.play("impact", false, 0);
                shock(glow, center, reach + .6, stage / 15);
            }
        }
        if (hammer.phase != StoneHammer.IMPACT) {
            float alpha = (float) emerge;
            glow.circle(center.add(0, .07, 0), reach * emerge, time * .012, 56, AMBER, .75F * alpha);
            glow.circle(center.add(0, .08, 0), reach * emerge * (.35 + .6 * power), -time * .02, 7, OCHRE, .7F * alpha);
        }
        stack.pushPose();
        stack.translate(center.x, center.y, center.z);
        stack.mulPose(Axis.YP.rotation(hammer.yaw));
        stack.scale((float) size, (float) size, (float) size);
        hammer.prop.render(stack, buffers, time, lightAt(center.add(0, 2, 0)));
        stack.popPose();
    }
}
