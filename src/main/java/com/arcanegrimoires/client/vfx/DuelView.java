package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.duel.Act;
import com.arcanegrimoires.duel.DuelBoltEntity;
import com.arcanegrimoires.duel.DuelCue;
import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.Duelist;
import com.arcanegrimoires.duel.GuardianEntity;
import com.arcanegrimoires.duel.BeastEntity;
import com.arcanegrimoires.duel.HeraldEntity;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeMoves;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/**
 * Every stroke of a duel: first its warning, laid over the ground and filling up until the blow, and then the blow in the
 * element of its guardian. It also draws the loose bolts and the shells.
 */
final class DuelView {
    static final double FAR = 80 * 80, LIFT = .035;
    static final int WHITE = 0xFFFFFF;

    record Ink(int dark, int main, int light) {}

    static final Ink[] INKS = {
            new Ink(0x3A0D06, 0xFF5A12, 0xFFD070), new Ink(0x1F6F5C, 0x5FE0B8, 0xEFFFF8), new Ink(0x3B2C20, 0xD08C38, 0xFFD58A),
            new Ink(0x06324F, 0x1C9BD6, 0xC8F6FF), new Ink(0x3A0410, 0xF0203C, 0xFFC2CC), new Ink(0x16300F, 0x74C832, 0xE2FF9A),
            new Ink(0x2F6090, 0x8CD6FF, 0xFFFFFF), new Ink(0x0C0616, 0x8238DC, 0xD9A8FF), new Ink(0x120B33, 0x7C5CFF, 0xFFE9A8),
            new Ink(0x3B2508, 0xE6A82C, 0xFFF0B0), new Ink(0x1E0F2E, 0xB04BE0, 0xF5C0FF),
            new Ink(0x0A0418, 0x977EFF, 0xF4EEFF), new Ink(0x232C48, 0x8FA8EE, 0xF6F9FF)};
    private static final int GOLD = 0xFFE9B0;

    static final class Mark {
        final DuelCue cue;
        final int start, seed;
        /** Null for the strokes of the Herald and for those of steel. */
        final Guardian style;
        final boolean steel;
        /** The corrupted scribe has plants, swords and shadows of her own. */
        final boolean scribe;
        StoneProp plant;
        /** The pieces of the floor that a stroke of stone has torn out. */
        StoneProp[] stones;
        /** The last of her shadows turns out to be herself. */
        boolean herself;
        final Ink ink;
        final Map<Long, Float> floors = new HashMap<>();
        boolean seen;

        boolean briar() { return scribe && style == Guardian.SYLVARA; }
        boolean shadow() { return scribe && style == Guardian.UMBRA; }
        /** How long the blow itself lasts: what the scribe does stays on the floor for a while after it. */
        double brief() { return scribe && lingers(cue.shape()) ? cue.life() - DuelCue.LINGER : cue.life(); }

        Mark(DuelCue cue, int start, int seed) {
            this.cue = cue;
            this.start = start;
            this.seed = seed;
            style = cue.guardian() >= DuelCue.RUPTURE ? null : Guardian.at(cue.guardian());
            steel = cue.guardian() == DuelCue.STEEL;
            scribe = world != null && world.getEntity(cue.caster()) instanceof ScribeEntity;
            ink = INKS[Math.min(cue.guardian(), INKS.length - 1)];
        }

        /** The same point on the floor below it, however uneven it is. */
        Vec3 lay(double x, double z, double lift) {
            int column = Mth.floor(x), row = Mth.floor(z);
            float y = floors.computeIfAbsent(BlockPos.asLong(column, 0, row), key -> {
                double base = cue.at().y;
                if (world == null) { return (float) base; }
                var pos = new BlockPos.MutableBlockPos();
                for (int level = Mth.floor(base + 1.6); level >= Mth.floor(base) - 4; level--) {
                    var state = world.getBlockState(pos.set(column, level, row));
                    var shape = state.getCollisionShape(world, pos);
                    if (!shape.isEmpty()) { return (float) (level + shape.max(net.minecraft.core.Direction.Axis.Y)); }
                }
                return (float) base;
            });
            return new Vec3(x, y + lift, z);
        }

        Vec3 lay(Vec3 at, double lift) { return lay(at.x, at.z, lift); }
        Vec3 polar(double radius, double angle, double lift) { return lay(cue.at().x + Math.cos(angle) * radius, cue.at().z + Math.sin(angle) * radius, lift); }
    }

    static final List<Mark> MARKS = new ArrayList<>();
    /** The circle of each Herald, with the floor it has already measured. */
    private static final Map<Integer, Mark> circles = new HashMap<>();
    static ClientLevel world;
    static int tick;
    private static MultiBufferSource.BufferSource solids, inks, lights, spaces;
    static MultiBufferSource.BufferSource props;
    static PoseStack poses;
    private static float moment;
    private static final Map<Integer, StoneProp> THORNS = new HashMap<>();
    static ArcaneMesh solid, ink, light;
    private static ArcaneMesh space;
    /** Whether space is painted by its shader, or by hand when a shader pack is on. */
    private static boolean starry;
    static Vec3 eye = Vec3.ZERO;

    private DuelView() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DuelCue.ID, (cue, context) -> {
            select(context.client().level);
            if (world == null || !(cue.radius() > 0 && cue.radius() <= 48) || cue.life() <= 0) { return; }
            if (MARKS.size() >= 160) { MARKS.removeFirst(); }
            // What was growing there is what has just broken.
            if (cue.shape() == Shape.SHATTER) {
                MARKS.removeIf(mark -> (mark.cue.shape() == Shape.SEED || mark.cue.shape() == Shape.SEAM) && mark.cue.at().distanceToSqr(cue.at()) < 1);
            }
            if (cue.shape() == Shape.NIGHT) { MARKS.removeIf(mark -> mark.cue.shape() == Shape.NIGHT && mark.cue.caster() == cue.caster()); }
            // The hole has closed, and with it everything that came out of it.
            if (cue.shape() == Shape.PULL && cue.inner() > 0) { MARKS.removeIf(mark -> mark.cue.caster() == cue.caster() && (mark.cue.shape() == Shape.PULL || mark.cue.shape() == Shape.ZONE || mark.cue.shape() == Shape.ORBIT)); return; }
            MARKS.add(new Mark(cue, tick, world.random.nextInt(10000)));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) { return; }
            tick++;
            ScribeTrials.tick(client.player);
            THORNS.keySet().removeIf(id -> world.getEntity(id) == null);
            for (Mark mark : MARKS) {
                if (!mark.scribe || mark.cue.at().distanceToSqr(eye) > FAR) { continue; }
                int since = tick - mark.start - mark.cue.delay();
                if (since == 0) { ScribeStrokes.land(world, mark); }
                ScribeStrokes.breathe(world, mark, since);
            }
            MARKS.removeIf(mark -> tick - mark.start >= mark.cue.delay() + mark.cue.life() || abandoned(mark));
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(DuelView::render);
    }

    /** What had not landed yet dies with whoever cast it. */
    private static boolean abandoned(Mark mark) {
        if (mark.cue.shape() == Shape.SHATTER || mark.cue.shape() == Shape.BLINK) { return false; }
        if (mark.cue.shape() == Shape.GATE && mark.cue.radius() > 2) { return false; }
        Entity caster = world.getEntity(mark.cue.caster());
        if (caster != null) { mark.seen = true; }
        if (mark.cue.shape() == Shape.SEAM && caster instanceof HeraldEntity herald && !herald.onTrial() && tick - mark.start > 5) { return true; }
        if (caster instanceof Duelist duelist && duelist.act() == Act.STAGGER && mark.cue.shape() != Shape.SEED && mark.start < tick - duelist.actAge(0)) {
            return tick - mark.start < mark.cue.delay() || switch (mark.cue.shape()) { case WAVE, ZONE, HANDS, PULL -> true; default -> false; };
        }
        return mark.seen && (caster == null || caster instanceof Duelist duelist && duelist.act() == Act.DEFEAT);
    }

    private static boolean lingers(Shape shape) { return shape == Shape.CIRCLE || shape == Shape.LINE || shape == Shape.DONUT || shape == Shape.HALF || shape == Shape.WEDGE; }

    /** Degrees that the camera moves with the blows of the scribe. */
    public static Vec3 shake(Entity viewer, float partial) {
        if (world == null || MARKS.isEmpty() || viewer == null || viewer.level() != world || !viewer.isAlive()) { return Vec3.ZERO; }
        return ScribeStrokes.shake(viewer.getEyePosition(partial), partial).scale(Minecraft.getInstance().options.screenEffectScale().get());
    }

    private static void select(ClientLevel level) {
        if (world != level) { MARKS.clear(); circles.clear(); ScribeLegends.forget(); ScribeTrials.forget(); THORNS.clear(); world = level; tick = 0; }
    }

    private static void render(WorldRenderContext context) {
        if (world == null || context.world() != world || context.matrixStack() == null) { return; }
        List<GuardianEntity> guardians = new ArrayList<>();
        List<HeraldEntity> heralds = new ArrayList<>();
        List<BeastEntity> beasts = new ArrayList<>();
        List<ScribeEntity> scribes = new ArrayList<>();
        List<DuelBoltEntity> bolts = new ArrayList<>();
        List<ScribeEchoEntity> echoes = new ArrayList<>();
        for (Entity entity : world.entitiesForRendering()) {
            if (entity instanceof GuardianEntity guardian) { guardians.add(guardian); }
            else if (entity instanceof HeraldEntity herald) { heralds.add(herald); }
            else if (entity instanceof BeastEntity beast) { beasts.add(beast); }
            else if (entity instanceof ScribeEntity scribe) { scribes.add(scribe); }
            else if (entity instanceof DuelBoltEntity bolt) { bolts.add(bolt); }
            else if (entity instanceof ScribeEchoEntity echo) { echoes.add(echo); }
        }
        if (MARKS.isEmpty() && guardians.isEmpty() && heralds.isEmpty() && beasts.isEmpty() && scribes.isEmpty() && bolts.isEmpty() && echoes.isEmpty()) { return; }
        if (solids == null) {
            solids = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            inks = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            lights = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            spaces = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            props = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
        }
        eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
        PoseStack stack = context.matrixStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        poses = stack;
        moment = partial;
        solid = new ArcaneMesh(stack, solids.getBuffer(RenderType.debugQuads()));
        ink = new ArcaneMesh(stack, inks.getBuffer(PIGMENT));
        light = new ArcaneMesh(stack, lights.getBuffer(LIGHT));
        starry = RiftShaders.ready();
        if (starry) { RiftShaders.prepare(tick % 24000 + partial, SOUTH); }
        space = new ArcaneMesh(stack, spaces.getBuffer(starry ? RiftShaders.SPACE : RenderType.debugQuads()));
        for (Mark mark : MARKS) { if (mark.cue.at().distanceToSqr(eye) < FAR) { draw(mark, tick - mark.start + partial); } }
        for (DuelBoltEntity bolt : bolts) { bolt(bolt, partial); }
        for (GuardianEntity guardian : guardians) { ward(guardian, partial); }
        for (HeraldEntity herald : heralds) { herald(herald, partial); }
        for (BeastEntity beast : beasts) { beast(beast, partial); }
        for (ScribeEntity scribe : scribes) { scribe(scribe, partial); }
        for (ScribeEchoEntity echo : echoes) { ScribeStrokes.echo(echo, partial); }
        props.endBatch();
        spaces.endBatch();
        solids.endBatch();
        inks.endBatch();
        lights.endBatch();
        solid = ink = light = space = null;
        stack.popPose();
    }

    private static void draw(Mark mark, double age) {
        DuelCue cue = mark.cue;
        double since = age - cue.delay(), full = cue.delay() == 0 ? 1 : Math.clamp(age / cue.delay(), 0, 1);
        double t = Math.clamp(since / mark.brief(), 0, 1);
        switch (cue.shape()) {
            case CIRCLE -> { if (since < 0) { warnRing(mark, 0, full, age); omen(mark, -since); } else if (!mark.scribe || !ScribeStrokes.circle(mark, since, t)) { circle(mark, since, t); } }
            case DONUT -> {
                if (since < 0) { warnRing(mark, cue.inner(), full, age); } else {
                    if (mark.scribe) { ScribeStrokes.donut(mark, since); }
                    if (!mark.scribe || mark.style != Guardian.TECTUS) { donut(mark, since, t); } else { scar(mark, cue.inner(), cue.radius(), since, t); }
                }
                if (mark.scribe && mark.style == Guardian.HIELA) { blizzard(mark, since, full, t); }
            }
            case LINE -> {
                if (since < 0) { warnLine(mark, full, age); } else if (!mark.scribe || !ScribeStrokes.line(mark, since, t)) { line(mark, since, t); }
                if (mark.steel && cue.inner() > 0) { swords(mark, since, t); }
                if (mark.shadow()) { stalker(mark, since, full); }
            }
            case WAVE -> { if (since < 0) { rim(mark, .6 + .8 * full, .16, mark.ink.main, .9F); } else if (!mark.scribe || !ScribeStrokes.wave(mark, since)) { wave(mark, since, t); } }
            case ZONE -> {
                if (mark.briar()) { briar(mark, since, cue.life() - since); }
                else if (since < 0) { warnRing(mark, 0, full, age); } else { zone(mark, since, cue.life() - since); }
            }
            case HANDS -> { if (mark.shadow()) { shadows(mark, since, full, cue.life() - since); } else { hands(mark, since, full, cue.life() - since); } }
            case SWEEP -> sweep(mark, since);
            case PULL -> { if (mark.scribe && mark.style == Guardian.NEREA) { ScribeStrokes.whirlpool(mark, since, cue.life() - since); } else { pull(mark, since, cue.life() - since); } }
            case BLINK -> { vanish(mark, cue.at(), t, 0); vanish(mark, cue.end(), t, 1); }
            case SEED -> seed(mark, since, t);
            case SHATTER -> shatter(mark, since, t);
            case HALF -> { if (since < 0) { warnHalf(mark, full, age); } else if (mark.steel) { cut(mark, since, t); } else { half(mark, since, t); } }
            case GATE -> gate(mark, since, cue.life() - since);
            case SEAM -> seam(mark, since, cue.life() - since);
            case NIGHT -> { if (mark.style == Guardian.EON) { ScribeLegends.night(mark, age); } else { ScribeStrokes.night(mark, age); } }
            case WEDGE -> { if (since < 0) { ScribeLegends.warnWedge(mark, full, age); } else { ScribeLegends.wedge(mark, since); } }
            case DIAL -> ScribeLegends.dial(mark, age);
            case NOVA -> ScribeLegends.nova(mark, age, since, full);
            case ORBIT -> ScribeLegends.orbit(mark, since, full);
            case TRACK -> ScribeTrials.track(mark, age, full, moment);
        }
    }

    // ---------- warnings ----------

    /** A tinted floor with a hard edge; the brighter part reaches the edge when the blow lands. */
    private static void warnRing(Mark mark, double inner, double full, double age) {
        double outer = mark.cue.radius(), edge = inner + (outer - inner) * full;
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .7) / .3), pulse = (float) (.5 + .5 * Math.sin(age * (.5 + full)));
        floor(mark, inner, outer, mark.ink.main, .24F * open, .30F * open);
        floor(mark, inner, edge, mark.ink.main, .10F * open, (.34F + .22F * urge) * open);
        rim(mark, outer + .06, .26, mark.ink.dark, .75F * open);
        rim(mark, outer, .13, VolumeMesh.blend(mark.ink.main, mark.ink.light, .3 + .7 * urge * pulse), open);
        rim(mark, edge, .07, mark.ink.light, .85F * open);
        if (inner > 0) {
            rim(mark, inner, .16, mark.ink.light, open);
            rim(mark, inner - .12, .16, mark.ink.dark, .7F * open);
        }
        if (mark.scribe) { ScribeStrokes.writeRing(mark, inner, full, age); return; }
        for (int i = 0, runes = Math.max(6, (int) (outer * 3)); i < runes; i++) {
            double angle = TURN * i / runes + age * .015, size = i % 3 == 0 ? .34 : .18;
            Vec3 a = mark.polar(outer - .12, angle, LIFT + .012), b = mark.polar(outer - .12 - size, angle + signed(mark.seed + i) * .3 / outer, LIFT + .012);
            ink.line(a, b, UP, .06, mark.ink.light, .8F * open);
        }
    }

    private static void warnLine(Mark mark, double full, double age) {
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1), axis = way.normalize();
        double length = way.length(), half = mark.cue.radius();
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .7) / .3), pulse = (float) (.5 + .5 * Math.sin(age * (.5 + full)));
        strip(mark, 0, length, -half, half, mark.ink.main, .27F * open);
        strip(mark, 0, length, -half * full, half * full, mark.ink.main, (.22F + .22F * urge) * open);
        int edge = VolumeMesh.blend(mark.ink.main, mark.ink.light, .3 + .7 * urge * pulse);
        for (int side = -1; side <= 1; side += 2) {
            strip(mark, 0, length, side * half - .09, side * half + .09, mark.ink.dark, .7F * open);
            strip(mark, 0, length, side * half - .05, side * half + .05, edge, open);
        }
        Vec3 across = new Vec3(-axis.z, 0, axis.x);
        if (mark.scribe && !(mark.steel && mark.cue.inner() > 0)) { ScribeStrokes.writeLine(mark, full, age); return; }
        // Nothing runs along a row of falling swords.
        for (double at = mark.steel && mark.cue.inner() > 0 ? length : (age * .35) % 1.6; at < length; at += 1.6) {          // Chevrons run the way it will go.
            Vec3 tip = mark.lay(from.add(axis.scale(at)), LIFT + .012);
            for (int side = -1; side <= 1; side += 2) {
                ink.line(tip, mark.lay(from.add(axis.scale(at - half * .45)).add(across.scale(side * half * .7)), LIFT + .012), UP, .07, mark.ink.light, .7F * open);
            }
        }
    }

    /** What can be seen coming from above during the last ticks. */
    private static void omen(Mark mark, double left) {
        double radius = mark.cue.radius();
        if (mark.scribe && mark.style == Guardian.IGNAR) { if (radius < 3.5) { ScribeStrokes.meteor(mark, left); } return; }
        if (mark.scribe && mark.style == Guardian.ASTRAEL) { ScribeLegends.fallen(mark, left); return; }
        if (mark.scribe && mark.style == Guardian.MAGNA) {
            if (radius > ScribeLegends.WHOLE) { return; }       // What comes down is the black hole itself.
            if (radius > 4) { ScribeLegends.planet(mark, left); return; }
            // Around her own feet only the weight falls.
            if (world.getEntity(mark.cue.caster()) instanceof ScribeEntity scribe && scribe.distanceToSqr(mark.cue.at()) < 4) { return; }
        }
        if (mark.steel) {
            double born = 1 - Math.max(0, left - 8) / 12, high = 3.4 + .25 * Math.sin(left * .4) + Math.max(0, 3 - left) * .7;
            greatsword(mark, left < 3 ? high * left / 3 : high, (float) Math.clamp(born, 0, 1), (float) Math.clamp(born, 0, 1));
        } else if (mark.style == Guardian.ASTRAEL && left < 9) {
            Vec3 head = mark.cue.at().add(left * .5, left * 1.7 + .3, left * .3), back = new Vec3(.27, .92, .16);
            streak(head, head.add(back.scale(3.2)), .34 + radius * .06, mark.ink.light, mark.ink.main, 1);
            star(head, .5 + radius * .1, left, mark.ink.light, 1);
        } else if (mark.style == Guardian.MAGNA && left < 10) {
            double height = left * left * .12 + .4;
            for (int i = 0; i < 4; i++) {
                double angle = GOLDEN * i + mark.seed, reach = radius * .5 * Math.sqrt(i / 4.0);
                rock(mark.polar(reach, angle, height + noise(mark.seed + i) * .8), .3 + radius * .10, left * .2 + i, 0x7B6250, 0x5B4356);
            }
        } else if (mark.style == Guardian.IGNAR && left < 10 && radius < 3) {
            Vec3 head = mark.cue.at().add(left * .35, left * 1.5 + .2, -left * .2);
            streak(head, head.add(.5, 2.2, -.3), .5, mark.ink.light, mark.ink.main, 1);
            rock(head, .32, left * .3, 0x3A1A12, 0xFF7A1E);
        }
    }

    // ---------- blows ----------

    private static void circle(Mark mark, double since, double t) {
        double radius = mark.cue.radius();
        scar(mark, 0, radius, since, t);
        if (mark.briar()) { debris(mark, since, t); return; }
        if (mark.steel) { greatsword(mark, -.35, (float) (1 - smooth((t - .6) / .4)), (float) (1 - t)); }
        if (mark.style == Guardian.VOLKAR) {
            if (since < 9) {
                int seed = mark.seed + (int) (since / 2) * 37;
                Vec3 from = mark.cue.at().add(signed(seed) * 3, 17, signed(seed + 1) * 3);
                bolt(from, mark.cue.at(), seed, .16, mark.ink, (float) (1 - since / 10));
                bolt(from, mark.cue.at().add(signed(seed + 2) * .5, 0, signed(seed + 3) * .5), seed + 90, .07, mark.ink, (float) (1 - since / 10));
            }
        } else if (mark.style == Guardian.ASTRAEL) {
            star(mark.cue.at().add(0, .7, 0), radius * .95 * Math.sqrt(t + .15), mark.seed, mark.ink.light, (float) (1 - t));
        }
        int count = Math.clamp((int) (radius * radius * 1.25), 5, 34);
        for (int i = 0; i < count; i++) {
            Vec3 at = mark.polar(radius * .92 * Math.sqrt((i + .5) / count), i * GOLDEN + mark.seed, 0);
            unit(mark, at, at.subtract(mark.cue.at()), (.75 + .65 * noise(mark.seed + i)) * (.8 + radius * .10), since - noise(mark.seed + i * 3) * 1.5, mark.brief(), mark.seed + i * 17);
        }
    }

    private static void donut(Mark mark, double since, double t) {
        double inner = mark.cue.inner(), outer = mark.cue.radius();
        scar(mark, inner, outer, since, t);
        int count = outer > 10 ? 190 : 74;
        for (int i = 0; i < count; i++) {
            double reach = Math.sqrt(Mth.lerp((i + .5) / count, (inner + .5) * (inner + .5), outer * outer));
            Vec3 at = mark.polar(reach, i * GOLDEN + mark.seed, 0);
            unit(mark, at, at.subtract(mark.cue.at()), 1.2 + .9 * noise(mark.seed + i), since - (reach - inner) * (outer > 10 ? .07 : .16), mark.brief(), mark.seed + i * 17);
        }
    }

    private static void line(Mark mark, double since, double t) {
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1), axis = way.normalize(), across = new Vec3(-axis.z, 0, axis.x);
        double length = way.length(), half = mark.cue.radius();
        float fade = (float) (1 - smooth(t));
        strip(mark, 0, length, -half, half, mark.ink.dark, .5F * fade);
        strip(mark, 0, length, -half * fade, half * fade, mark.ink.light, (mark.scribe ? .5F : .8F) * (float) Math.max(0, 1 - since / 5));
        if (mark.style == Guardian.VOLKAR || mark.style == Guardian.ASTRAEL) {
            if (since < 9) {
                Vec3 a = mark.lay(from, .9), b = mark.lay(mark.cue.end(), .9);
                float power = (float) (1 - since / 10);
                if (mark.style == Guardian.VOLKAR) { for (int i = 0; i < 3; i++) { bolt(a, b, mark.seed + (int) (since / 2) * 37 + i * 91, i == 0 ? .14 : .06, mark.ink, power); } }
                else { beam(a, b, .45 * power, mark.ink, power); }
            }
        } else if (mark.style == Guardian.UMBRA || mark.style == Guardian.CEFIRA) {
            crescent(mark, from, axis, length, since, fade);
        } else if (mark.steel) {
            if (mark.cue.inner() == 0) { gust(mark, from, axis, length, since, fade); }
            return;
        }
        int rows = Math.max(1, (int) Math.round(half / .75)), steps = Math.max(2, (int) (length / 1.05));
        for (int row = 0; row < rows; row++) {
            double side = rows == 1 ? 0 : Mth.lerp(row / (rows - 1.0), -half * .8, half * .8);
            for (int i = 0; i < steps; i++) {
                int seed = mark.seed + i * 17 + row * 131;
                Vec3 at = mark.lay(from.add(axis.scale(length * (i + .5) / steps)).add(across.scale(side + signed(seed) * .25)), 0);
                unit(mark, at, axis.add(across.scale(signed(seed + 1) * .8)), .75 + half * .28 + .4 * noise(seed + 2), since - 2.5 * i / steps, mark.brief(), seed);
            }
        }
    }

    /** A ring that runs along the floor, as high as the jump that clears it. */
    private static void wave(Mark mark, double since, double t) {
        double front = Math.min(mark.cue.radius(), (since + 1) * .55), fade = 1 - smooth((t - .86) / .14);
        int sides = Math.clamp((int) (front * 8), 18, 110);
        for (int i = 0; i < sides; i++) {
            double a = TURN * i / sides, b = TURN * (i + 1) / sides, high = .5 + .14 * Math.sin(i * 1.7 + since * .8), next = .5 + .14 * Math.sin((i + 1) % sides * 1.7 + since * .8);
            Vec3 lowA = mark.polar(front, a, LIFT), lowB = mark.polar(front, b, LIFT), backA = mark.polar(Math.max(0, front - 1.1), a, LIFT), backB = mark.polar(Math.max(0, front - 1.1), b, LIFT);
            Vec3 topA = lowA.add(-Math.cos(a) * .12, high, -Math.sin(a) * .12), topB = lowB.add(-Math.cos(b) * .12, next, -Math.sin(b) * .12);
            ink.shaded(lowA, mark.ink.main, .9F * (float) fade, lowB, mark.ink.main, .9F * (float) fade, topB, mark.ink.light, .75F * (float) fade, topA, mark.ink.light, .75F * (float) fade);
            ink.shaded(topA, mark.ink.light, .7F * (float) fade, topB, mark.ink.light, .7F * (float) fade, backB, mark.ink.main, 0, backA, mark.ink.main, 0);
            ink.shaded(lowA, mark.ink.dark, .7F * (float) fade, lowB, mark.ink.dark, .7F * (float) fade, backB, mark.ink.dark, 0, backA, mark.ink.dark, 0);
        }
        int count = Math.clamp((int) (front * 3.4), 6, 40);
        for (int i = 0; i < count; i++) {
            int seed = mark.seed + i * 17;
            Vec3 at = mark.polar(Math.max(.2, front - .25), TURN * (i + .5 * noise(seed)) / count, 0);
            unit(mark, at, at.subtract(mark.cue.at()), .55 * fade, 2.5 + 2 * noise(seed + (int) since), 12, seed);
        }
    }

    private static void zone(Mark mark, double since, double left) {
        double radius = mark.cue.radius();
        float open = (float) (Math.min(1, since / 5) * Math.min(1, left / 10)), beat = (float) Math.max(0, 1 - since % 10 / 5);
        floor(mark, 0, radius, mark.ink.dark, .55F * open, .42F * open);
        floor(mark, 0, radius, mark.ink.main, (.2F + .15F * beat) * open, .4F * open);
        rim(mark, radius + .05, .2, mark.ink.dark, .7F * open);
        rim(mark, radius, .1, mark.ink.light, .9F * open);
        int count = Math.max(4, (int) (radius * radius * 1.3));
        for (int i = 0; i < count; i++) {
            double clock = since * .06 + noise(mark.seed + i * 5), cycle = clock - Math.floor(clock);
            int seed = mark.seed + i * 17 + (int) Math.floor(clock) * 101;
            Vec3 at = mark.polar(radius * .9 * Math.sqrt(noise(seed)), noise(seed + 1) * TURN, 0);
            unit(mark, at, at.subtract(mark.cue.at()), .55 * open + .1, cycle * 14, 14, seed);
        }
        if (mark.style == Guardian.ASTRAEL) { hole(mark.cue.at().add(0, 1.3, 0), .85 * open, since, mark.ink, open); }
    }

    /** The dial of a clock on the floor and the blades of its hands. */
    private static void hands(Mark mark, double since, double full, double left) {
        double length = mark.cue.radius(), first = mark.cue.end().x, turn = mark.cue.end().y, now = first + turn * Math.max(0, since);
        int count = Math.max(1, (int) Math.round(mark.cue.end().z));
        float open = (float) (full * Math.min(1, left / 6));
        floor(mark, 0, length, mark.ink.dark, .16F * open, .34F * open);
        rim(mark, length, .16, mark.ink.main, open);
        rim(mark, length * .82, .06, mark.ink.light, .7F * open);
        rim(mark, .6, .12, mark.ink.light, open);
        for (int i = 0; i < 12; i++) {
            double angle = TURN * i / 12;
            ink.line(mark.polar(length * .84, angle, LIFT + .01), mark.polar(length * .97, angle, LIFT + .01), UP, i % 3 == 0 ? .3 : .13, mark.ink.light, .9F * open);
        }
        for (int hand = 0; hand < count; hand++) {
            double angle = now + TURN * hand / count, sign = Math.signum(turn);
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), across = new Vec3(-out.z, 0, out.x);
            // The trail says which way it turns.
            for (int i = 0; i < 5; i++) {
                double a = angle - sign * i * .06, b = angle - sign * (i + 1) * .06;
                float alpha = .30F * open * (1 - i / 5F);
                for (double r = .5; r < length - .1; r += 1.5) {
                    double end = Math.min(length, r + 1.5);
                    ink.quad(mark.polar(r, a, LIFT + .02), mark.polar(end, a, LIFT + .02), mark.polar(end, b, LIFT + .02), mark.polar(r, b, LIFT + .02), mark.ink.main, alpha);
                }
            }
            if (since < 0) { continue; }
            Vec3 hub = mark.cue.at().add(0, .5, 0), tip = hub.add(out.scale(length)), waist = hub.add(out.scale(length * .78));
            for (int side = -1; side <= 1; side += 2) {
                Vec3 edge = across.scale(side * .42);
                solid.quad(hub, waist.add(edge), tip, hub.add(0, .22, 0), side > 0 ? mark.ink.main : VolumeMesh.blend(mark.ink.main, mark.ink.dark, .4), open);
                solid.quad(hub, waist.add(edge), tip, hub.add(0, -.22, 0), VolumeMesh.blend(mark.ink.main, mark.ink.dark, .6), open);
            }
            light.cross(hub, tip, .12, mark.ink.light, .8F * open);
        }
    }

    /** The weapon's own cut, in the air. */
    private static void sweep(Mark mark, double since) {
        Vec3 aim = mark.cue.end();
        double reach = mark.cue.radius(), facing = Math.atan2(aim.z, aim.x), t = since / mark.cue.life(), side = mark.seed % 2 == 0 ? 1 : -1;
        double head = ease(Math.min(1, since / 4.5)) * 2.5, tail = smooth((since - 1.5) / 5.5) * 2.5;
        for (int i = 0; i < 16; i++) {
            double a = Mth.lerp(i / 16.0, tail, head), b = Mth.lerp((i + 1) / 16.0, tail, head);
            float alphaA = (float) ((1 - t) * i / 16.0), alphaB = (float) ((1 - t) * (i + 1) / 16.0);
            Vec3[] p = new Vec3[6];
            for (int k = 0; k < 6; k++) {
                double angle = facing + side * ((k < 3 ? a : b) - 1.25), radius = reach * (k % 3 == 0 ? .5 : k % 3 == 1 ? .86 : 1);
                p[k] = mark.cue.at().add(Math.cos(angle) * radius, .22 * Math.sin((angle - facing) * 1.1) * side, Math.sin(angle) * radius);
            }
            ink.shaded(p[0], mark.ink.dark, 0, p[1], mark.ink.main, alphaA * .85F, p[4], mark.ink.main, alphaB * .85F, p[3], mark.ink.dark, 0);
            ink.shaded(p[1], mark.ink.main, alphaA * .85F, p[2], mark.ink.light, alphaA, p[5], mark.ink.light, alphaB, p[4], mark.ink.main, alphaB * .85F);
            light.shaded(p[1], mark.ink.main, 0, p[2], mark.ink.light, alphaA * .7F, p[5], mark.ink.light, alphaB * .7F, p[4], mark.ink.main, 0);
        }
    }

    private static void pull(Mark mark, double since, double left) {
        double radius = mark.cue.radius();
        float open = (float) (Math.min(1, since / 6) * Math.min(1, left / 8));
        floor(mark, 0, radius, mark.ink.dark, .5F * open, 0);
        for (int i = 0; i < 3; i++) {
            double cycle = 1 - (since * .035 + i / 3.0) % 1;
            rim(mark, radius * cycle, .1, mark.ink.main, open * (float) (.75 * (1 - cycle)));
        }
        for (int i = 0; i < 26; i++) {
            double cycle = (since * .045 + noise(mark.seed + i)) % 1, start = noise(mark.seed + i * 7) * TURN, height = .15 + noise(mark.seed + i * 3) * 1.6;
            Vec3 before = null;
            for (int k = 0; k <= 5; k++) {
                double at = Math.clamp(cycle - k * .035, 0, 1), reach = radius * (1 - at);
                Vec3 p = mark.cue.at().add(Math.cos(start + at * 3.4) * reach, height, Math.sin(start + at * 3.4) * reach);
                if (before != null) { ink.cross(before, p, .10 * (1 - k / 6.0), k < 3 ? mark.ink.light : mark.ink.main, open * (float) (Math.sin(Math.PI * cycle) * (1 - k / 6.0))); }
                before = p;
            }
        }
    }

    private static void vanish(Mark mark, Vec3 feet, double t, int which) {
        float fade = (float) (1 - t);
        Vec3 floor = feet.add(0, LIFT, 0);
        ink.ring(floor, EAST, SOUTH, .4 + 1.5 * ease(t), 0, 26, .14 * fade, mark.ink.main, fade);
        ink.glowDisc(floor, EAST, SOUTH, 1.5, mark.ink.dark, .7F * fade);
        for (int i = 0; i < 16; i++) {
            int seed = mark.seed + i * 23 + which * 700;
            double angle = noise(seed) * TURN, reach = (.15 + .55 * noise(seed + 1)) * (which == 0 ? 1 - t * .6 : .4 + t), low = noise(seed + 2) * 1.6 + t * 1.1, tall = (.4 + .7 * noise(seed + 3)) * fade;
            Vec3 at = feet.add(Math.cos(angle) * reach, low, Math.sin(angle) * reach);
            streak(at.add(0, tall, 0), at, .13 * fade, i % 3 == 0 ? mark.ink.light : mark.ink.main, mark.ink.dark, fade);
        }
    }

    /** A bulb that swells: whoever steps on it stops it. */
    private static void seed(Mark mark, double since, double t) {
        double grow = ease(since / 10), swell = (.35 + .55 * t) * grow, beat = 1 + .07 * Math.sin(since * (.25 + t * .5));
        rim(mark, mark.cue.radius(), .1, mark.ink.light, .9F);
        rim(mark, mark.cue.radius() * (1 - since * .02 % 1), .05, 0xFF7AB8, .8F);
        Vec3 root = mark.cue.at();
        for (int i = 0; i < 6; i++) {
            double angle = TURN * i / 6 + mark.seed, lean = .55 + .35 * t;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            VolumeMesh.crystal(solid, light, root.add(out.scale(.1)), root.add(out.scale(swell * lean * 1.5)).add(0, swell * (1.5 - .4 * t), 0), swell * .34 * beat, 4, angle, 0x4E9A2A, 0xB6F05A, 1);
        }
        VolumeMesh.crystal(solid, light, root, root.add(0, swell * 1.7, 0), swell * .42 * beat, 6, since * .02, 0xD84C93, 0xFFD0E8, 1);
        light.glowDisc(root.add(0, swell, 0), view(root.add(0, swell, 0)), UP, swell * 1.6, 0xFF7AB8, (float) (.25 + .35 * t));
    }

    private static void shatter(Mark mark, double since, double t) {
        double radius = mark.cue.radius();
        float fade = (float) (1 - t * t);
        int count = (int) (6 + radius * 7);
        for (int i = 0; i < count; i++) {
            int seed = mark.seed + i * 29;
            Vec3 way = new Vec3(signed(seed), signed(seed + 1) * .8 + .35, signed(seed + 2)).normalize();
            Vec3 at = fall(mark.cue.at().add(way.scale(radius * .25)), way.scale(radius * (.10 + .10 * noise(seed + 3))), since, .012);
            double size = (.05 + .09 * radius * noise(seed + 4)) * (1 - t * .6), spin = since * .3 + seed;
            Vec3 u = new Vec3(Math.cos(spin), Math.sin(spin * .7) * .6, Math.sin(spin)).normalize().scale(size), v = perpendicular(u.normalize()).scale(size * 1.5);
            ink.quad(at.subtract(u), at.add(v), at.add(u), at.subtract(v.scale(.5)), mark.briar() ? SPLINTERS[i % SPLINTERS.length] : i % 3 == 0 ? mark.ink.light : mark.ink.main, fade);
        }
        if (mark.briar()) { return; }
        Vec3 u = view(mark.cue.at());
        ink.ring(mark.cue.at(), u, UP, radius * (.3 + .9 * ease(t)), 0, 28, .10 * fade, mark.ink.light, fade);
        light.glowDisc(mark.cue.at(), u, UP, radius * (1 - t * .5), mark.ink.main, .7F * fade);
    }

    // ---------- the matter of each one ----------

    /** One piece of the element of a guardian, which bursts out of the floor and goes away. */
    private static void unit(Mark mark, Vec3 at, Vec3 way, double size, double age, double life, int seed) {
        if (age <= 0 || age >= life || size < .05) { return; }
        double t = age / life, rise = ease(age / 3.2) * (1 - smooth((t - .4) / .6));
        float fade = (float) (1 - smooth((t - .55) / .45));
        Vec3 out = way.multiply(1, 0, 1).normalize();
        Ink c = mark.ink;
        if (mark.steel) {
            Vec3 spark = fall(at.add(0, .1, 0), out.scale(.05 + .1 * noise(seed)).add(0, .12 + .14 * noise(seed + 1), 0), age, .014);
            streak(spark, spark.subtract(out.scale(.25 * size)).subtract(0, .2 * size, 0), .06 * size, WHITE, c.main, fade);
            return;
        }
        if (mark.style == null) { shard(at, out, size, rise, t, seed, c, fade); return; }
        switch (mark.style) {
            case IGNAR -> tongue(at, out.scale(.25).add(UP), size * 1.5 * rise, size * .62, seed, age, c.dark, c.main, c.light, fade);
            case UMBRA -> {
                tongue(at, out.scale(.35).add(UP), size * 1.6 * rise, size * .55, seed, age * .8, 0x05020A, 0x1C0C30, c.main, fade);
                if (seed % 3 == 0) { streak(at.add(0, size * (1 + t), 0), at.add(0, size * .4, 0), .07, c.light, c.main, fade); }
            }
            case CEFIRA -> {
                Vec3 before = null;
                for (int i = 0; i <= 9; i++) {
                    double k = i / 9.0, angle = seed + k * 6 + age * .55, reach = size * (.15 + .42 * k);
                    Vec3 p = at.add(Math.cos(angle) * reach, k * size * 1.6 * rise + .05, Math.sin(angle) * reach);
                    if (before != null) { ink.cross(before, p, .10 * size, i % 4 < 2 ? c.light : c.main, fade * (float) (.25 + .75 * Math.sin(Math.PI * k))); }
                    before = p;
                }
            }
            case TECTUS -> {
                Vec3 lean = UP.add(out.scale(.35 * noise(seed))).add(signed(seed + 1) * .2, 0, signed(seed + 2) * .2).normalize();
                spike(at.subtract(0, .1, 0), lean, size * 1.35 * rise, size * .34, seed, VolumeMesh.blend(0x6E5D4C, 0x8D8172, noise(seed + 4)), 0xB59A72, 1);
                if (seed % 4 == 0) { rock(fall(at.add(0, .3, 0), out.scale(.09).add(0, .25, 0), age, .014), .14 * size, age * .3 + seed, 0x7D6B58, 0x54663A); }
            }
            case NEREA -> {
                double tall = size * 1.9 * rise;
                Vec3 side = view(at).scale(size * .36), top = at.add(0, tall, 0), middle = at.add(0, tall * .45, 0);
                ink.shaded(at.subtract(side), c.main, .25F * fade, at.add(side), c.main, .25F * fade, middle.add(side.scale(.75)), c.main, .85F * fade, middle.subtract(side.scale(.75)), c.main, .85F * fade);
                ink.shaded(middle.subtract(side.scale(.75)), c.main, .85F * fade, middle.add(side.scale(.75)), c.main, .85F * fade, top.add(side.scale(.4)), c.light, .9F * fade, top.subtract(side.scale(.4)), c.light, .9F * fade);
                for (int i = 0; i < 3; i++) {
                    Vec3 drop = fall(at.add(0, size, 0), new Vec3(signed(seed + i) * .09, .12 + .1 * noise(seed + i + 5), signed(seed + i + 9) * .09).add(out.scale(.05)), age, .017);
                    dot(drop, .055 * size + .02, i == 0 ? WHITE : c.light, fade);
                }
            }
            case VOLKAR -> {
                if (seed % 2 == 0 && age < 10) {
                    int flicker = seed + (int) (age / 2) * 31;
                    VolumeMesh.arc(ink, at.add(0, .05, 0), at.add(signed(flicker) * size, size * noise(flicker + 1), signed(flicker + 2) * size), flicker, .05, c.main, c.light, fade);
                }
                dot(fall(at.add(0, .1, 0), out.scale(.06).add(0, .16, 0), age, .012), .05, c.light, fade);
            }
            case SYLVARA -> {
                double curl = signed(seed) * 1.6;
                Vec3 side = new Vec3(-out.z, 0, out.x);
                VolumeMesh.tube(solid, light, k -> at.add(UP.scale(size * 1.7 * rise * Math.sin(k * 1.9) / .95)).add(out.scale(size * .7 * k * k * rise)).add(side.scale(curl * k * k * size * .35)), 6,
                        size * .15 * Math.min(1, rise * 2), 0x7A5A34, 0x9BE04A, 1);
                if (seed % 3 == 0) { dot(at.add(out.scale(size * .5)).add(0, size * 1.5 * rise, 0), .09 * size, 0xFF6FB0, fade); }
            }
            case HIELA -> {
                Vec3 lean = UP.add(out.scale(.45)).add(signed(seed + 1) * .3, 0, signed(seed + 2) * .3).normalize();
                spike(at.subtract(0, .1, 0), lean, size * 1.7 * rise, size * .22, seed, 0x9ADAFF, 0xFFFFFF, .92F);
                spike(at, lean.add(signed(seed + 5) * .9, 0, signed(seed + 6) * .9).normalize(), size * .9 * rise, size * .15, seed + 1, 0xBFE8FF, 0xFFFFFF, .92F);
            }
            case ASTRAEL -> {
                Vec3 spark = at.add(out.scale(size * .8 * ease(t))).add(0, size * (.3 + 1.2 * noise(seed)) * ease(t), 0);
                streak(spark, spark.subtract(out.scale(.5 * size)).subtract(0, .3 * size, 0), .10 * size, c.light, c.main, fade);
                if (seed % 3 == 0) { star(spark, .3 * size, seed, c.light, fade); }
            }
            case EON -> {
                Vec3 center = at.add(0, .1 + size * (.4 + .8 * noise(seed)) * ease(t), 0), u = new Vec3(Math.cos(seed + age * .12), 0, Math.sin(seed + age * .12));
                if (seed % 2 == 0) { gear(center, u, UP, size * .34 * Math.min(1, age / 2), age * .2 * (seed % 4 - 1), c, fade); }
                else { streak(center.add(0, size * .5, 0), center, .08 * size, c.light, c.main, fade); }
            }
            case MAGNA -> {
                Vec3 chunk = fall(at.add(0, .2, 0), out.scale(.07).add(0, .13 + .1 * noise(seed), 0), age, .011);
                rock(chunk, .17 * size + .04, age * .25 + seed, 0x6E5548, c.main);
                double press = 1 - ease(t);
                streak(at.add(0, .05, 0), at.add(0, size * 2.4 * press + .1, 0), .10 * size, c.light, c.main, fade * .8F);
            }
        }
    }

    /** What stays on the floor after a blow. */
    static void scar(Mark mark, double inner, double outer, double since, double t) {
        float fade = (float) (1 - smooth(t)), flash = (float) Math.max(0, 1 - since / 4);
        floor(mark, inner, outer, mark.ink.dark, .6F * fade, .35F * fade);
        floor(mark, inner, outer, mark.ink.light, .85F * flash, .55F * flash);
        rim(mark, inner + (outer - inner) * Math.min(1.08, .55 + since * .13), .3 * fade, mark.ink.light, fade);
    }

    /** A blade of air or of shadow that crosses the line. */
    private static void crescent(Mark mark, Vec3 from, Vec3 axis, double length, double since, float fade) {
        Vec3 across = new Vec3(-axis.z, 0, axis.x), at = mark.lay(from.add(axis.scale(length * Math.min(1, since / 4))), 1);
        if (since > 7) { return; }
        for (int i = 0; i < 12; i++) {
            double a = (i / 12.0 - .5) * 2.6, b = ((i + 1) / 12.0 - .5) * 2.6, wide = mark.cue.radius() * 1.25;
            Vec3 pa = at.add(across.scale(Math.sin(a) * wide)).add(axis.scale(Math.cos(a) * 1.3)).add(0, Math.sin(a) * .5, 0), pb = at.add(across.scale(Math.sin(b) * wide)).add(axis.scale(Math.cos(b) * 1.3)).add(0, Math.sin(b) * .5, 0);
            Vec3 qa = pa.subtract(axis.scale(1.4 * Math.cos(a * .6))), qb = pb.subtract(axis.scale(1.4 * Math.cos(b * .6)));
            ink.shaded(pa, mark.ink.light, fade, pb, mark.ink.light, fade, qb, mark.ink.main, 0, qa, mark.ink.main, 0);
            light.line(pa, pb, UP, .09, mark.ink.light, fade * .7F);
        }
    }

    // ---------- bolts and shells ----------

    static void bolt(DuelBoltEntity bolt, float partial) {
        Vec3 at = bolt.getPosition(partial).add(0, bolt.getBbHeight() * .5, 0), way = bolt.getDeltaMovement();
        if (at.distanceToSqr(eye) > FAR) { return; }
        Guardian style = bolt.style();
        Ink c = INKS[Math.min(bolt.ink(), INKS.length - 1)];
        double size = bolt.size(), age = bolt.tickCount + partial, speed = way.length();
        Vec3 axis = speed < .01 ? UP : way.scale(1 / speed), tail = at.subtract(axis.scale(size * (1.2 + speed * 2.2)));
        if (style == Guardian.SYLVARA && bolt.getOwner() instanceof ScribeEntity) {
            thorn(bolt, at, axisOf(way), age);
            if (speed > .1) { ScribeStrokes.wake(at, axisOf(way), age, bolt.getId()); }
            return;
        }
        if (style == Guardian.CEFIRA && bolt.getOwner() instanceof ScribeEntity) { ScribeStrokes.blade(at, axisOf(way), size, age, bolt.getId()); return; }
        light.glowDisc(at, view(at), UP, size * 1.3, c.main, .55F);
        if (style == null) {
            VolumeMesh.crystal(solid, light, at.subtract(axis.scale(size * 1.6)), at.add(axis.scale(size * 1.6)), size * .3, 4, age * .3, c.dark, c.light, 1);
            streak(at, tail, size * .9, c.light, c.main, .9F);
            return;
        }
        switch (style) {
            case CEFIRA -> {
                if (size > 1) {                                  // A whirlwind that follows.
                    for (int i = 0; i < 9; i++) {
                        double k = i / 8.0, reach = size * (.25 + .6 * k);
                        ink.ring(at.add(Math.sin(age * .4 + k * 4) * .12, (k - .6) * 2.6, Math.cos(age * .4 + k * 4) * .12), EAST, SOUTH, reach, age * .5 + k * 5, 11, .13, i % 2 == 0 ? c.light : c.main, .75F);
                    }
                    return;
                }
                Vec3 side = axis.cross(UP).normalize();
                for (int i = -4; i < 4; i++) {
                    Vec3 a = at.add(side.scale(i * size * .32)).subtract(axis.scale(i * i * size * .055)), b = at.add(side.scale((i + 1) * size * .32)).subtract(axis.scale((i + 1) * (i + 1) * size * .055));
                    ink.shaded(a, c.light, 1, b, c.light, 1, b.subtract(axis.scale(size * .9)), c.main, 0, a.subtract(axis.scale(size * .9)), c.main, 0);
                }
            }
            case HIELA -> { VolumeMesh.crystal(solid, light, at.subtract(axis.scale(size * 1.4)), at.add(axis.scale(size * 1.4)), size * .34, 5, age * .2, 0x9ADAFF, WHITE, 1); streak(at, tail, size * .4, c.light, c.main, .7F); }
            case SYLVARA -> { VolumeMesh.crystal(solid, light, at.subtract(axis.scale(size)), at.add(axis.scale(size * 1.3)), size * .24, 4, age * .3, 0x7A5A34, 0x9BE04A, 1); streak(at, tail, size * .3, c.main, c.dark, .7F); }
            case NEREA -> { orb(at, size * (.85 + .08 * Math.sin(age * .7)), 0x1C7FC0, c.light); streak(at, tail, size * .9, c.main, c.dark, .6F); }
            case MAGNA -> { rock(at, size * .8, age * .15, 0x7B6250, c.main); ink.ring(at, EAST, new Vec3(0, Math.sin(age * .1), Math.cos(age * .1)), size * 1.35, age * .2, 20, .07, c.light, .9F); streak(at, tail, size * .7, c.main, c.dark, .5F); }
            case UMBRA -> { orb(at, size * .8, 0x0A0412, c.main); streak(at, tail, size, 0x1C0C30, c.main, .85F); }
            case IGNAR -> { rock(at, size * .7, age * .3, 0x3A1A12, c.main); streak(at, tail, size * 1.2, c.light, c.main, .95F); }
            case EON -> { gear(at, view(at), UP, size * .8, age * .3, c, 1); streak(at, tail, size * .5, c.light, c.main, .7F); }
            default -> { star(at, size * 1.25, age, c.light, 1); streak(at, tail, size * .7, c.light, c.main, .9F); }
        }
    }

    private static void ward(GuardianEntity guardian, float partial) {
        Vec3 feet = guardian.getPosition(partial);
        if (feet.distanceToSqr(eye) > FAR || guardian.isInvisible()) { return; }
        Ink c = INKS[guardian.kind().ordinal()];
        double age = guardian.tickCount + partial;
        if (guardian.shield() > 0 && guardian.kind() != Guardian.MAGNA) {
            Vec3 center = feet.add(0, 1.35, 0);
            double radius = 1.75 + .04 * Math.sin(age * .2), worn = 1 - guardian.shield();
            int rows = 8, sides = 18;
            for (int row = 0; row < rows; row++) {
                for (int k = 0; k < sides; k++) {
                    int id = row * 31 + k * 7;
                    if (noise(id) < worn * .75) { continue; }                                    // Missing plates tell how much it has taken.
                    Vec3 a = globe(center, radius, row, k, rows, sides), b = globe(center, radius, row, k + 1, rows, sides), d = globe(center, radius, row + 1, k, rows, sides), e = globe(center, radius, row + 1, k + 1, rows, sides);
                    Vec3 out = a.add(e).scale(.5).subtract(center).normalize();
                    float facing = 1 - (float) Math.abs(out.dot(eye.subtract(center).normalize()));
                    float alpha = (float) (.10 + .5 * facing * facing + .12 * Math.max(0, Math.sin(age * .15 + row)));
                    ink.quad(a, b, e, d, noise(id + 5) > .7 ? c.light : c.main, alpha);
                    light.line(a, b, out, .03, c.light, .45F + .4F * facing);
                    light.line(a, d, out, .03, c.light, .35F + .3F * facing);
                }
            }
        }
        if (guardian.exposed()) { dizzy(feet.add(0, 3.05, 0), .52, age); }
    }

    /** Broken ring overhead: now it hurts more. */
    private static void dizzy(Vec3 center, double radius, double age) {
        double size = radius / .52;
        for (int i = 0; i < 6; i++) {
            double angle = TURN * i / 6 + age * .09;
            ink.line(ArcaneMesh.radial(center, EAST, SOUTH, radius, angle), ArcaneMesh.radial(center, EAST, SOUTH, radius, angle + .6), UP, .11 * size, 0xFFE27A, 1);
            star(ArcaneMesh.radial(center, EAST, SOUTH, radius, angle + .8), .16 * size, age, 0xFFF3C0, 1);
        }
    }

    // ---------- the Herald ----------

    /** How far the half of a disc reaches at an angle measured from the way it faces: the cut runs straight. */
    private static void halfFloor(Mark mark, double from, double to, ArcaneMesh mesh, int color, float near, float far) {
        double radius = mark.cue.radius(), facing = Math.atan2(mark.cue.end().z, mark.cue.end().x);
        if (to - from < .02) { return; }
        int rows = Math.max(1, (int) Math.ceil((to - from) / 1.2));
        Vec3 ahead = new Vec3(Math.cos(facing), 0, Math.sin(facing)), side = new Vec3(-ahead.z, 0, ahead.x);
        for (int row = 0; row < rows; row++) {
            double a = Mth.lerp(row / (double) rows, from, to), b = Mth.lerp((row + 1.0) / rows, from, to);
            double wideA = Math.sqrt(Math.max(0, radius * radius - a * a)), wideB = Math.sqrt(Math.max(0, radius * radius - b * b));
            float alphaA = Mth.lerp(row / (float) rows, near, far), alphaB = Mth.lerp((row + 1F) / rows, near, far);
            int lanes = 34;
            for (int lane = 0; lane < lanes; lane++) {
                double l = lane * 2.0 / lanes - 1, r = (lane + 1) * 2.0 / lanes - 1;
                mesh.shaded(mark.lay(mark.cue.at().add(ahead.scale(a)).add(side.scale(l * wideA)), LIFT), color, alphaA, mark.lay(mark.cue.at().add(ahead.scale(a)).add(side.scale(r * wideA)), LIFT), color, alphaA,
                        mark.lay(mark.cue.at().add(ahead.scale(b)).add(side.scale(r * wideB)), LIFT), color, alphaB, mark.lay(mark.cue.at().add(ahead.scale(b)).add(side.scale(l * wideB)), LIFT), color, alphaB);
            }
        }
    }

    /** The cut between both halves, on the floor and standing up from it. */
    private static void divide(Mark mark, double high, float alpha) {
        Vec3 ahead = mark.cue.end().normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
        double radius = mark.cue.radius();
        int steps = 30;
        for (int i = 0; i < steps; i++) {
            Vec3 a = mark.lay(mark.cue.at().add(side.scale(Mth.lerp(i / (double) steps, -radius, radius))), LIFT + .012), b = mark.lay(mark.cue.at().add(side.scale(Mth.lerp((i + 1.0) / steps, -radius, radius))), LIFT + .012);
            ink.line(a, b, UP, .34, mark.ink.dark, .8F * alpha);
            ink.line(a.add(0, .004, 0), b.add(0, .004, 0), UP, .16, mark.ink.light, alpha);
            ink.shaded(a, mark.ink.light, .55F * alpha, b, mark.ink.light, .55F * alpha, b.add(0, high, 0), mark.ink.main, 0, a.add(0, high, 0), mark.ink.main, 0);
        }
    }

    private static void warnHalf(Mark mark, double full, double age) {
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .7) / .3), pulse = (float) (.5 + .5 * Math.sin(age * (.5 + full)));
        double radius = mark.cue.radius();
        halfFloor(mark, 0, radius, ink, mark.ink.main, .30F * open, .30F * open);
        halfFloor(mark, 0, radius * full, ink, mark.ink.main, .14F * open, (.36F + .24F * urge) * open);
        divide(mark, 1.6 + urge * pulse, open);
        // Arrows run from the lost half to the safe one.
        Vec3 ahead = mark.cue.end().normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
        double gap = Math.min(5.2, radius * .38), arm = gap * .154;
        for (int lane = -3; lane <= 3; lane++) {
            for (int i = 0; i < 4; i++) {
                double at = radius * .8 - (age * .22 + i * 4.6) % (radius * .8);
                if (Math.hypot(at, lane * gap) > radius - 1) { continue; }
                Vec3 tip = mark.cue.at().add(side.scale(lane * gap)).add(ahead.scale(at));
                for (int k = -1; k <= 1; k += 2) { ink.line(mark.lay(tip, LIFT + .014), mark.lay(tip.add(ahead.scale(arm)).add(side.scale(k * arm)), LIFT + .014), UP, .2 * arm, mark.ink.light, .8F * open); }
            }
        }
    }

    /** For a moment there is no ground on that side: only what lies between both halves of the world. */
    private static void half(Mark mark, double since, double t) {
        double radius = mark.cue.radius();
        float fade = (float) (1 - smooth(t)), flash = (float) Math.max(0, 1 - since / 5);
        double left = 1 - smooth((since - 6) / (mark.cue.life() - 6.0));
        halfFloor(mark, radius * (1 - left), radius, space, starry ? (int) (150 * flash) << 16 : 0x0B0618, 1, 1);
        halfFloor(mark, 0, radius, light, mark.ink.light, .8F * flash, .5F * flash);
        divide(mark, 5 * fade, fade);
        double facing = Math.atan2(mark.cue.end().z, mark.cue.end().x);
        for (int i = 0; i < 110; i++) {
            double angle = facing + (noise(mark.seed + i) - .5) * Math.PI, reach = radius * Math.sqrt(noise(mark.seed + i * 5));
            Vec3 at = mark.polar(reach, angle, 0);
            unit(mark, at, at.subtract(mark.cue.at()), 1.5 + 1.6 * noise(mark.seed + i * 7), since - noise(mark.seed + i * 3) * 3, mark.cue.life(), mark.seed + i * 17);
        }
    }

    /** A torn oval with stars inside. {@code wide} is half of its width and {@code tall} half of its height. */
    private static void tear(Vec3 center, Vec3 side, double wide, double tall, int seed, double age, Ink c, float power) {
        if (wide < .03 || tall < .05) { return; }
        int rows = 16;
        Vec3 near = eye.subtract(center).normalize().scale(.03);
        Vec3[][] before = null;
        for (int i = 0; i <= rows; i++) {
            double k = i / (double) rows * 2 - 1, belly = Math.pow(Math.max(0, 1 - k * k), .8), ragged = i == 0 || i == rows ? 0 : .24;
            double tremble = .05 * wide * Math.sin(age * .5 + i * 1.9);
            Vec3 middle = center.add(0, k * tall, 0);
            Vec3[][] row = new Vec3[2][];
            for (int hand = 0; hand < 2; hand++) {
                int sign = hand * 2 - 1;
                Vec3 edge = middle.add(side.scale(sign * Math.max(.02, wide * (belly + ragged * signed(seed + i * 3 + hand)) - sign * tremble))).add(near);
                // Every band grows from the edge itself, so that the joints never overlap.
                Vec3 out = side.scale(sign * (.35 + .65 * belly)).add(0, k * .6, 0);
                row[hand] = new Vec3[]{edge, edge.add(out.scale(.04 + .03 * wide)), edge.add(out.scale(.10 + .09 * wide)), edge.add(out.scale(.16 + .20 * wide)), edge.add(out.scale(.22 + .36 * wide))};
            }
            if (before != null) {
                space.quad(before[0][0], before[1][0], row[1][0], row[0][0], starry ? 0 : 0x0B0618, 1);
                for (int hand = 0; hand < 2; hand++) {
                    Vec3[] from = before[hand], to = row[hand];
                    ink.quad(from[0], from[1], to[1], to[0], i % 5 == 0 ? GOLD : c.light, power);
                    ink.quad(from[1], from[2], to[2], to[1], c.main, power);
                    light.quad(from[2], from[3], to[3], to[2], c.main, .40F * power);
                    light.quad(from[3], from[4], to[4], to[3], c.main, .16F * power);
                }
            }
            before = row;
        }
    }

    private static void gate(Mark mark, double since, double left) {
        double radius = mark.cue.radius(), open = ease(since / (radius > 2 ? 34 : 9)) * smooth(left / (radius > 2 ? 16 : 7));
        Vec3 way = mark.cue.end().multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
        // First a thread of light, and only then a wound.
        double height = radius * Math.min(1, ease(since / (radius > 2 ? 16 : 5))) * Math.min(1, left / 6);
        tear(mark.cue.at(), side, radius * .42 * open, height, mark.seed, since, mark.ink, 1);
        light.line(mark.cue.at().add(0, -height * 1.3, 0), mark.cue.at().add(0, height * 1.3, 0), eye.subtract(mark.cue.at()).normalize(), .10 + .05 * radius * (1 - open), WHITE, .9F);
        if (radius < 2) { return; }
        for (int i = 0; i < 26; i++) {
            double cycle = (since * .03 + noise(mark.seed + i)) % 1, angle = noise(mark.seed + i * 7) * TURN, reach = radius * 1.7 * (1 - cycle);
            Vec3 at = mark.cue.at().add(side.scale(Math.cos(angle) * reach)).add(0, Math.sin(angle) * reach, 0).add(way.scale((1 - cycle) * 2 * signed(mark.seed + i * 11)));
            streak(at, at.lerp(mark.cue.at(), -.12), .10, i % 5 == 0 ? GOLD : mark.ink.light, mark.ink.main, (float) Math.sin(Math.PI * cycle));
        }
        if (since % 5 < 3) { bolt(mark.cue.at().add(0, height, 0), mark.cue.at().add(signed(mark.seed + (int) (since / 5)) * 5, -radius * .7, signed(mark.seed + (int) (since / 5) + 9) * 5), mark.seed + (int) since * 31, .06, mark.ink, .8F); }
    }

    /** A crack in the floor. The ring around it fills while somebody stands inside. */
    private static void seam(Mark mark, double since, double left) {
        double radius = mark.cue.radius(), open = ease(since / 10) * smooth(left / 8);
        float done = world.getEntity(mark.cue.caster()) instanceof HeraldEntity herald ? herald.closed((int) mark.cue.end().x) : 0;
        float urge = (float) (left < 80 ? .5 + .5 * Math.sin(since * .7) : 1);
        floor(mark, 0, radius, mark.ink.main, .34F, .22F);
        rim(mark, radius + .08, .3, mark.ink.dark, .8F);
        rim(mark, radius, .16, left < 80 ? VolumeMesh.blend(0xFF5470, mark.ink.light, urge) : mark.ink.light, 1);
        int sides = 40;
        for (int i = 0; i < sides * done; i++) {
            double a = TURN * i / sides, b = TURN * (i + 1) / sides;
            ink.quad(mark.polar(radius - .5, a, LIFT + .014), mark.polar(radius - .5, b, LIFT + .014), mark.polar(radius - .12, b, LIFT + .014), mark.polar(radius - .12, a, LIFT + .014), GOLD, 1);
        }
        Vec3 look = view(mark.cue.at()), root = mark.cue.at().add(0, 1.7, 0);
        tear(root, look, .62 * open * (1 - .75 * done), 1.7 * open, mark.seed, since, mark.ink, 1);
        // Seen from afar over the terrain.
        light.line(root, root.add(0, 12, 0), eye.subtract(root).normalize(), .34 * (1 - done), mark.ink.main, .55F * (float) open);
        light.line(root, root.add(0, 12, 0), eye.subtract(root).normalize(), .12 * (1 - done), mark.ink.light, .8F * (float) open);
    }

    /** A splinter of the world that leaves the floor and hangs for a moment. */
    private static void shard(Vec3 at, Vec3 out, double size, double rise, double t, int seed, Ink c, float fade) {
        Vec3 lean = UP.add(out.scale(.5 * noise(seed))).add(signed(seed + 1) * .5, 0, signed(seed + 2) * .5).normalize();
        spike(at.add(0, size * .8 * t, 0), lean, size * 1.25 * rise, size * .18, seed, c.dark, seed % 5 == 0 ? GOLD : c.light, 1);
        if (seed % 3 == 0) { streak(at.add(0, size * (.8 + 2 * t), 0), at.add(0, size * .5, 0), .08 * size, c.light, c.main, fade); }
    }

    /** The edge of its circle, the wound that follows it and what holds it together. */
    private static void herald(HeraldEntity herald, float partial) {
        Vec3 feet = herald.getPosition(partial);
        if (feet.distanceToSqr(eye) > FAR || herald.isInvisible()) { return; }
        Ink c = INKS[DuelCue.RUPTURE];
        double age = herald.tickCount + partial, split = Mth.lerp(partial, herald.splitBefore, herald.split);
        float alive = herald.act() == Act.DEFEAT || herald.act() == Act.BOW ? Math.max(0, 1 - herald.actAge(partial) / 40) : herald.act() == Act.ENTER ? Math.min(1, herald.actAge(partial) / 30) : 1;
        if (alive <= .01F) { return; }
        Vec3 way = Vec3.directionFromRotation(0, herald.getPreciseBodyRotation(partial)), side = new Vec3(-way.z, 0, way.x);
        double beat = Math.exp(-(age % (herald.phase() > 2 ? 16 : 28)) * .3);
        tear(feet.add(0, 3.1, 0).subtract(way.scale(1.5)), side, (.42 + .42 * split + .10 * beat) * alive, (2.9 + .5 * split) * alive, 77, age, c, .95F);
        if (herald.exposed()) { dizzy(feet.add(0, 5.6, 0), 1.1, age); }
        if (herald.onTrial()) {
            Vec3 center = feet.add(0, 2.5, 0);
            for (int i = 0; i < 3; i++) {
                double tilt = age * .03 + i * TURN / 3;
                Vec3 v = new Vec3(Math.sin(tilt) * .5, .6, Math.cos(tilt) * .5).normalize();
                ink.ring(center, new Vec3(Math.cos(tilt), 0, -Math.sin(tilt)), v, 3.2 + .1 * Math.sin(age * .1 + i), age * .05, 34, .10, i == 0 ? GOLD : c.light, .8F);
            }
        }
        fence(herald.getId(), DuelCue.RUPTURE, herald.home(), c, age, alive);
    }

    private static void scribe(ScribeEntity scribe, float partial) {
        Vec3 feet = scribe.getPosition(partial);
        if (feet.distanceToSqr(eye) > FAR || scribe.isInvisible()) { return; }
        if (!scribe.hidden()) { ScribeBooks.threads(scribe, partial, ink, light); }
        if (scribe.exposed()) { dizzy(feet.add(0, 1.85, 0), .5, scribe.tickCount + partial); }
        if (scribe.pose() == ScribeMoves.Pose.SHELL) { ScribeTrials.dome(scribe, feet, partial); }
        if (!scribe.hidden() && (scribe.pose() == ScribeMoves.Pose.LURK || scribe.pose() == ScribeMoves.Pose.LUNGE)) { ScribeTrials.lurking(scribe, feet, partial); }
        ScribeSword.render(scribe, partial, eye, solid, ink, light);
        if (scribe.pose() == ScribeMoves.Pose.ECLIPSE) { sun(feet.add(0, 5.3, 0), scribe.actAge(partial)); }
        if (ScribeLegends.striking(scribe)) { ScribeLegends.midnight(scribe, feet, partial); }
        if (scribe.pose() == ScribeMoves.Pose.UNBOUND) { ScribeStrokes.shell(scribe, feet, partial); }
        if (ScribeStrokes.sealing(scribe)) { ScribeStrokes.seal(scribe, feet, partial); }
        if (scribe.pose() == ScribeMoves.Pose.STALK) { puddle(feet, scribe.actAge(partial)); }
    }

    private static void beast(BeastEntity beast, float partial) {
        Vec3 feet = beast.getPosition(partial);
        if (feet.distanceToSqr(eye) > FAR || beast.isInvisible()) { return; }
        double age = beast.tickCount + partial;
        float alive = beast.act() == Act.DEFEAT || beast.act() == Act.BOW ? Math.max(0, 1 - beast.actAge(partial) / 40) : beast.act() == Act.ENTER ? Math.min(1, beast.actAge(partial) / 30) : 1;
        if (alive <= .01F) { return; }
        if (beast.exposed()) { dizzy(feet.add(0, beast.beast.height + .8, 0), beast.beast.width * .45, age); }
        int style = beast.beast.style.ordinal();
        fence(beast.getId(), style, beast.home(), INKS[style], age, alive);
    }

    /** The edge of the circle that nobody can fight from outside. */
    private static void fence(int owner, int style, Vec3 home, Ink c, double age, float alive) {
        Mark circle = circles.compute(owner, (id, old) -> old != null && old.cue.at().equals(home) ? old
                : new Mark(new DuelCue(Shape.PULL, id, style, home, home, 24, 0, 0, 1), tick, 5));
        rim(circle, 24, .34, c.dark, .7F * alive);
        rim(circle, 24, .13, c.light, .9F * alive);
        for (int i = 0; i < 72; i++) {                               // A fence of light, low enough to see over it.
            double a = TURN * i / 72 + age * .002, b = a + TURN / 72 * .55, high = .7 + 1.1 * noise(i * 7) + .25 * Math.sin(age * .08 + i);
            Vec3 p = circle.polar(24, a, LIFT), q = circle.polar(24, b, LIFT);
            ink.shaded(p, c.main, .5F * alive, q, c.main, .5F * alive, q.add(0, high, 0), i % 9 == 0 ? GOLD : c.light, 0, p.add(0, high, 0), i % 9 == 0 ? GOLD : c.light, 0);
        }
    }

    // ---------- the scribe's own ----------

    /** Ticks of the clip before the blow and until the canes rest; then a lash every ten, as often as the zone hurts. */
    private static final int BUDS = 19, RESTS = 30, WITHERS = 20;
    private static final int[] SPLINTERS = {0x5B4030, 0x7CC23A, 0x33221A, 0xE8D6A0, 0x4C8A26};

    static int lit(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at.x, at.y + .6, at.z)); }

    /** A whole plant comes out of the floor, lashes around and goes back to it. */
    private static void briar(Mark mark, double since, double left) {
        double radius = mark.cue.radius();
        float open = (float) (Math.min(1, since / 4) * Math.min(1, left / 12));
        if (since > 0) {
            float beat = (float) Math.max(0, 1 - since % 10 / 4);
            floor(mark, 0, radius, 0x0D1408, .72F * open, .5F * open);
            floor(mark, 0, radius, mark.ink.main, 0, (.14F + .16F * beat) * open);
            rim(mark, radius + .04, .16, 0x0D1408, .8F * open);
            rim(mark, radius, .08, VolumeMesh.blend(mark.ink.main, mark.ink.light, beat), .9F * open);
            for (int i = 0; i < 6; i++) {                        // Pollen and petals over the thorns.
                double clock = since * .022 + noise(mark.seed + i), cycle = clock - Math.floor(clock), angle = noise(mark.seed + i * 5) * TURN + clock;
                Vec3 at = mark.cue.at().add(Math.cos(angle) * radius * (.3 + .6 * cycle), .5 + 1.9 * cycle, Math.sin(angle) * radius * (.3 + .6 * cycle));
                dot(at, .035, i % 2 == 0 ? 0xF58AC4 : mark.ink.light, open * (float) Math.sin(Math.PI * cycle));
            }
        }
        double time = since + BUDS;
        if (time < 0) { return; }
        if (mark.plant == null) { mark.plant = new StoneProp(StoneProp.Shape.BRIAR, 0xFFFFFFFF); }
        if (left < WITHERS) { mark.plant.play("wither", false, 0); } else if (since >= RESTS) { mark.plant.play("beat", true, 0); } else { mark.plant.play("burst", false, 0); }
        poses.pushPose();
        Vec3 root = mark.lay(mark.cue.at(), 0);
        poses.translate(root.x, root.y, root.z);
        poses.mulPose(Axis.YP.rotationDegrees(mark.seed % 360));
        float size = (float) (radius / 2.05);
        poses.scale(size, size, size);
        mark.plant.render(poses, props, (float) time, lit(root));
        poses.popPose();
    }

    /** Clods, splinters and leaves that the plant throws when it breaks out. */
    private static void debris(Mark mark, double since, double t) {
        float fade = (float) (1 - smooth((t - .6) / .4));
        for (int i = 0; i < 18; i++) {
            int seed = mark.seed + i * 23;
            double angle = noise(seed) * TURN, pace = .05 + .13 * noise(seed + 1);
            Vec3 at = fall(mark.cue.at().add(Math.cos(angle) * .5, .2, Math.sin(angle) * .5), new Vec3(Math.cos(angle) * pace, .2 + .2 * noise(seed + 2), Math.sin(angle) * pace), since, .022);
            if (i % 3 == 0) { rock(at, .07 + .07 * noise(seed + 3), since * .3 + seed, 0x3B2C20, 0x33221A); }
            else {
                double spin = since * .35 + seed;
                Vec3 u = new Vec3(Math.cos(spin), Math.sin(spin * .8) * .5, Math.sin(spin)).scale(.12), v = new Vec3(-Math.sin(spin), .5, Math.cos(spin)).scale(.07);
                ink.quad(at.subtract(u), at.add(v), at.add(u), at.subtract(v), SPLINTERS[i % SPLINTERS.length], fade);
            }
        }
    }

    private static Vec3 axisOf(Vec3 way) { return way.lengthSqr() < 1.0E-9 ? UP : way.normalize(); }

    private static void thorn(DuelBoltEntity bolt, Vec3 at, Vec3 axis, double age) {
        var prop = THORNS.computeIfAbsent(bolt.getId(), id -> new StoneProp(StoneProp.Shape.THORN, 0xFFFFFFFF));
        boolean waits = bolt.waiting();
        if (waits) { prop.play("sprout", false, 0); } else { prop.play("fly", true, 0); }
        poses.pushPose();
        poses.translate(at.x, at.y, at.z);
        poses.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) axis.x, (float) axis.y, (float) axis.z));
        prop.render(poses, props, (float) age, lit(at));
        poses.popPose();
        if (waits) { return; }
        Vec3 side = axis.cross(UP).normalize();
        for (int k = 0; k < 2; k++) {                            // Two threads of sap turn behind it.
            Vec3 before = null;
            for (int i = 0; i <= 7; i++) {
                double back = .35 + i * .2, angle = age * 1.2 - i * .7 + k * Math.PI, open = .12 * (1 - i / 9.0);
                Vec3 p = at.subtract(axis.scale(back)).add(side.scale(Math.cos(angle) * open)).add(0, Math.sin(angle) * open, 0);
                if (before != null) { ink.cross(before, p, .045, k == 0 ? 0x9BE04A : 0x4C8A26, .75F * (1 - i / 8F)); }
                before = p;
            }
        }
    }

    /** Snow that turns around the eye, faster and faster until everything freezes. */
    private static void blizzard(Mark mark, double since, double full, double t) {
        double inner = mark.cue.inner(), outer = mark.cue.radius(), clock = tick + moment;
        float force = since < 0 ? (float) full : (float) (1 - t);
        for (int i = 0; i < 150; i++) {
            double reach = inner + .3 + (outer - inner) * Math.sqrt(noise(mark.seed + i)), high = .15 + 3.4 * noise(mark.seed + i * 3);
            double angle = noise(mark.seed + i * 7) * TURN + clock * (.5 + .5 * noise(i)) * 1.1 / Math.sqrt(reach);
            Vec3 at = mark.cue.at().add(Math.cos(angle) * reach, high, Math.sin(angle) * reach);
            Vec3 tail = mark.cue.at().add(Math.cos(angle - .5 * force / Math.sqrt(reach)) * reach, high + .05, Math.sin(angle - .5 * force / Math.sqrt(reach)) * reach);
            streak(at, tail, .05 + .05 * noise(i * 5), WHITE, mark.ink.main, .25F + .6F * force);
        }
        // The edge of the eye, as a low wall of wind.
        for (int i = 0; i < 40; i++) {
            double a = TURN * i / 40 + clock * .05, b = a + TURN / 40, high = .5 + .5 * force + .2 * Math.sin(i * 2.3 + clock * .3);
            Vec3 p = mark.polar(inner, a, LIFT), q = mark.polar(inner, b, LIFT);
            ink.shaded(p, WHITE, .55F * force, q, WHITE, .55F * force, q.add(0, high, 0), mark.ink.main, 0, p.add(0, high, 0), mark.ink.main, 0);
        }
    }

    /** The row of swords: they come out of the air one after the other, tremble and fall together. */
    private static void swords(Mark mark, double since, double t) {
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1), axis = way.normalize(), across = new Vec3(-axis.z, 0, axis.x);
        double length = way.length(), before = -since, age = since + mark.cue.delay();
        int count = Math.max(2, (int) (length / 1.9));
        for (int i = 0; i < count; i++) {
            int seed = mark.seed + i * 31;
            Vec3 floor = mark.lay(from.add(axis.scale(length * (i + .5) / count)).add(across.scale(signed(seed) * mark.cue.radius() * .55)), 0);
            double born = Math.clamp((age - i * .9) / 7, 0, 1), hang = 4.6 + 1.1 * noise(seed + 1);
            double high = since >= 0 ? -.3 - .15 * noise(seed + 5) : before < 2.5 ? hang * before / 2.5 : hang + .5 * smooth((7 - before) / 4.5) + .06 * Math.sin(age * .7 + i);
            float seen = since >= 0 ? (float) (1 - smooth((t - .55) / .45)) : (float) born;
            Vec3 lean = new Vec3(signed(seed + 2) * .12, -1, signed(seed + 3) * .12);
            double turn = seed + (since < 0 ? (1 - ease(born)) * 5 : 0), tremble = since >= 0 && since < 6 ? .08 * Math.sin(since * 4) * (1 - since / 6) : 0;
            SteelArmory.drawAtTip(solid, light, i % 3 == 0 ? SteelArmory.Model.GREATSWORD : SteelArmory.Model.LONGSWORD, floor.add(0, high, 0), lean.add(tremble, 0, tremble),
                    new Vec3(Math.cos(turn), 0, Math.sin(turn)), 1.1 * (.3 + .7 * ease(born)), seen, since < 0 ? (float) born : .4F * seen);
            if (since < 0 && before < 2.5 || since >= 0 && since < 3) {
                float flash = since < 0 ? 1 : (float) (1 - since / 3);
                streak(floor.add(0, Math.max(0, high), 0), floor.add(0, Math.max(0, high) + 3.2, 0), .22, WHITE, mark.ink.main, flash);
            }
            if (since >= 0) { for (int k = 0; k < 2; k++) { unit(mark, floor, new Vec3(signed(seed + k), 0, signed(seed + k + 7)), 1, since + .01, 12, seed + k * 13); } }
        }
    }

    /** One sword as tall as a tower, over the middle of a circle. */
    private static void greatsword(Mark mark, double high, float seen, float runes) {
        Vec3 tip = mark.cue.at().add(0, high, 0);
        SteelArmory.drawAtTip(solid, light, SteelArmory.Model.COLOSSUS, tip, new Vec3(.05, -1, .03), new Vec3(Math.cos(mark.seed), 0, Math.sin(mark.seed)), 2.5, seen, runes);
        light.glowDisc(tip.add(0, 2, 0), view(tip), UP, 2.2 * seen, mark.ink.main, .25F * seen);
    }

    /** The wind of a hidden sword: a great crescent over the half that is lost. */
    private static void cut(Mark mark, double since, double t) {
        Vec3 aim = mark.cue.end().normalize();
        double radius = mark.cue.radius(), facing = Math.atan2(aim.z, aim.x), side = mark.seed % 2 == 0 ? 1 : -1;
        float fade = (float) (1 - smooth(t)), flash = (float) Math.max(0, 1 - since / 4);
        halfFloor(mark, 0, radius, ink, mark.ink.dark, .5F * fade, .3F * fade);
        halfFloor(mark, 0, radius, light, mark.ink.light, .5F * flash, .35F * flash);
        double head = ease(Math.min(1, (since + 1.2) / 4)) * Math.PI, tail = smooth((since - 1) / 8) * Math.PI;
        for (int layer = 0; layer < 3; layer++) {
            double lift = .55 + layer * .42, grow = 1 - layer * .09;
            for (int i = 0; i < 26; i++) {
                double a = facing + side * (Mth.lerp(i / 26.0, tail, head) - Math.PI / 2), b = facing + side * (Mth.lerp((i + 1) / 26.0, tail, head) - Math.PI / 2);
                float alphaA = fade * i / 26F, alphaB = fade * (i + 1) / 26F;
                Vec3 inA = mark.polar(radius * .45 * grow, a, lift), inB = mark.polar(radius * .45 * grow, b, lift), outA = mark.polar(radius * grow, a, lift - .2), outB = mark.polar(radius * grow, b, lift - .2);
                ink.shaded(inA, mark.ink.main, 0, outA, mark.ink.main, alphaA * .6F, outB, mark.ink.main, alphaB * .6F, inB, mark.ink.main, 0);
                ink.line(outA, outB, UP, .16, mark.ink.light, alphaB);
                light.line(outA, outB, UP, .3, mark.ink.main, alphaB * .5F);
            }
        }
        for (int i = 0; i < 26; i++) {
            double angle = facing + (noise(mark.seed + i) - .5) * Math.PI, reach = radius * (.4 + .6 * noise(mark.seed + i * 5));
            Vec3 at = mark.polar(reach, angle, .2);
            unit(mark, at, at.subtract(mark.cue.at()), 1.3, since + .01, 16, mark.seed + i * 17);
        }
    }

    /** All the wind that the sword was hiding in, in one straight gust. */
    static void gust(Mark mark, Vec3 from, Vec3 axis, double length, double since, float fade) {
        Vec3 across = new Vec3(-axis.z, 0, axis.x), origin = from.add(0, 1.15, 0);
        double front = Math.min(length, (since + 1) * 3.4), back = Math.max(0, front - 12 + since * .2), half = mark.cue.radius();
        for (double at = .6; at < front; at += .9) {
            double age = since - at / 3.4;
            if (age < -1 || age > 8) { continue; }
            ink.ring(origin.add(axis.scale(at)), across, UP, half * (.55 + .5 * ease(age / 5)), age * .3, 20, .12, at % 1.8 < .9 ? mark.ink.light : mark.ink.main, .6F * (float) (1 - age / 8));
        }
        for (int lane = 0; lane < 7; lane++) {
            Vec3 before = null;
            for (int i = 0; i <= 22; i++) {
                double k = i / 22.0, at = Mth.lerp(k, back, front), angle = lane * TURN / 7 + at * .6 + since * .8, open = half * (.35 + .6 * Math.sin(Math.PI * Math.min(1, .15 + k * .8)));
                Vec3 p = origin.add(axis.scale(at)).add(across.scale(Math.cos(angle) * open)).add(0, Math.sin(angle) * open * .8, 0);
                if (before != null) { ink.cross(before, p, .11 * (.4 + k), lane % 2 == 0 ? mark.ink.light : mark.ink.main, fade * (float) (.2 + .75 * k)); }
                before = p;
            }
        }
        // The cut itself, standing on the floor.
        for (int i = 0; i < 14; i++) {
            double a = front * i / 14, b = front * (i + 1) / 14, high = 2.6 * fade;
            Vec3 p = mark.lay(from.add(axis.scale(a)), LIFT), q = mark.lay(from.add(axis.scale(b)), LIFT);
            light.shaded(p, mark.ink.light, .8F * fade, q, mark.ink.light, .8F * fade, q.add(0, high, 0), mark.ink.main, 0, p.add(0, high, 0), mark.ink.main, 0);
            ink.line(p, q, UP, .3 * fade, mark.ink.light, fade);
        }
        light.glowDisc(origin.add(axis.scale(front)), across, UP, half * 1.3, mark.ink.main, .5F * fade);
    }

    /** One of her shadows: it comes out of the floor where the line starts and runs along it with the blow. */
    private static void stalker(Mark mark, double since, double full) {
        if (!(world.getEntity(mark.cue.caster()) instanceof ScribeEntity scribe) || since > 8) { return; }
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1);
        double gone = since < 0 ? 0 : smooth(Math.min(1, since / 5)), rises = ease(Math.min(1, full * 2.2));
        Vec3 feet = mark.lay(from.add(way.scale(gone)), 0).add(0, -2.1 * (1 - rises), 0);
        // The last one is herself.
        mark.herself |= since < 0 && scribe.pose() == ScribeMoves.Pose.STALK && scribe.actAge(moment) > 38 && !scribe.hidden() && from.distanceToSqr(scribe.getPosition(moment)) < 4;
        if (mark.herself) { return; }
        float seen = since < 0 ? .85F : (float) Math.max(0, .85 * (1 - since / 8));
        puddle(from, since < 0 ? 6 + 6 * full : 20 + since);
        if (seen < .03F) { return; }
        float yaw = (float) Math.toDegrees(Mth.atan2(-way.x, way.z)), body = scribe.yBodyRot, bodyBefore = scribe.yBodyRotO, head = scribe.yHeadRot, headBefore = scribe.yHeadRotO;
        scribe.yBodyRot = scribe.yBodyRotO = scribe.yHeadRot = scribe.yHeadRotO = yaw;
        ScribeBooks.shade = seen;
        poses.pushPose();
        poses.translate(feet.x, feet.y, feet.z);
        try { Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(scribe).render(scribe, yaw, moment, poses, props, lit(from)); }
        finally {
            poses.popPose();
            ScribeBooks.shade = 0;
            scribe.yBodyRot = body;
            scribe.yBodyRotO = bodyBefore;
            scribe.yHeadRot = head;
            scribe.yHeadRotO = headBefore;
        }
        for (int i = 0; i < 7; i++) {
            Vec3 at = feet.add(signed(mark.seed + i) * .4, .1, signed(mark.seed + i * 3) * .4);
            tongue(at, UP.add(way.normalize().scale(-.3 - gone)), .9 + .9 * noise(mark.seed + i), .4, mark.seed + i, tick + moment, 0x05020A, 0x1C0C30, mark.ink.main, seen);
        }
    }

    /** The floor turned into shadow where somebody sinks or comes out. */
    private static void puddle(Vec3 feet, double age) {
        double open = ease(Math.min(1, age / 9)) * (1 - smooth((age - 22) / 8));
        if (open < .03) { return; }
        Vec3 floor = feet.add(0, LIFT, 0);
        for (int i = 0; i < 3; i++) { ink.glowDisc(floor.add(0, .004 * i, 0), EAST, SOUTH, 1.5 * open * (1 - i * .2), i == 2 ? 0x1C0C30 : 0x030106, .9F); }
        ink.ring(floor.add(0, .014, 0), EAST, SOUTH, 1.15 * open, age * .12, 22, .07, 0x8238DC, (float) open * .8F);
    }

    /** The shadows that the black sun throws: they lie on the floor and smoke, and turn together. */
    private static void shadows(Mark mark, double since, double full, double left) {
        double length = mark.cue.radius(), first = mark.cue.end().x, turn = mark.cue.end().y, now = first + turn * Math.max(0, since), sign = Math.signum(turn);
        int count = Math.max(1, (int) Math.round(mark.cue.end().z));
        float open = (float) (full * Math.min(1, left / 5)), live = since < 0 ? .45F : 1;
        if (since < 0) { length *= ease(full); }
        rim(mark, mark.cue.radius(), .1, mark.ink.main, .6F * open);
        for (int hand = 0; hand < count; hand++) {
            double angle = now + TURN * hand / count;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), across = new Vec3(-out.z, 0, out.x);
            for (double r = .5; r < length; r += 1) {
                double end = Math.min(length, r + 1), wide = .85, next = .85;
                Vec3 a = mark.lay(mark.cue.at().add(out.scale(r)).add(across.scale(-wide)), LIFT + .02), b = mark.lay(mark.cue.at().add(out.scale(r)).add(across.scale(wide)), LIFT + .02);
                Vec3 c = mark.lay(mark.cue.at().add(out.scale(end)).add(across.scale(next)), LIFT + .02), d = mark.lay(mark.cue.at().add(out.scale(end)).add(across.scale(-next)), LIFT + .02);
                ink.quad(a, b, c, d, 0x07030D, .88F * open * (since < 0 ? .7F : 1));
                // A bright edge on the side that it is going to, and a trail on the other one.
                Vec3 lead = across.scale(sign * wide), trail = across.scale(-sign * wide);
                Vec3 p = mark.lay(mark.cue.at().add(out.scale(r)).add(lead), LIFT + .03), q = mark.lay(mark.cue.at().add(out.scale(end)).add(lead), LIFT + .03);
                ink.line(p, q, UP, .13, mark.ink.light, open);
                ink.shaded(p, mark.ink.main, .6F * open * live, q, mark.ink.main, .6F * open * live, q.add(0, .75 * live, 0), mark.ink.main, 0, p.add(0, .75 * live, 0), mark.ink.main, 0);
                Vec3 m = mark.lay(mark.cue.at().add(out.scale(r)).add(trail), LIFT + .018), n = mark.lay(mark.cue.at().add(out.scale(end)).add(trail), LIFT + .018);
                Vec3 mm = mark.polar(Math.hypot(r, wide), angle - sign * (.22 + wide / Math.max(1, r)), LIFT + .018), nn = mark.polar(Math.hypot(end, wide), angle - sign * (.22 + wide / Math.max(1, end)), LIFT + .018);
                if (since >= 0) { ink.shaded(m, mark.ink.main, .4F * open, n, mark.ink.main, .4F * open, nn, mark.ink.main, 0, mm, mark.ink.main, 0); }
            }
            if (since < 0) { continue; }
            for (int i = 0; i < 9; i++) {
                int seed = mark.seed + i * 17 + hand * 101;
                Vec3 at = mark.lay(mark.cue.at().add(out.scale(1 + (length - 1.4) * (i + noise(seed)) / 9)).add(across.scale(signed(seed + 1) * .5)), 0);
                tongue(at, UP.add(across.scale(-sign * .5)), .8 + .55 * noise(seed + 2), .6, seed, since * .9, 0x05020A, 0x1C0C30, mark.ink.main, open);
            }
        }
    }

    /** What covers the light over her head. */
    static void sun(Vec3 at, double age) {
        double open = ease(Math.min(1, age / 16)) * (1 - smooth((age - 96) / 10)), size = 1.05 * open;
        if (open < .03) { return; }
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        light.glowDisc(at.subtract(look.scale(.2)), u, v, size * 2.9, 0x8238DC, .45F * (float) open);
        for (int i = 0; i < 22; i++) {
            double angle = TURN * i / 22 + age * .01, reach = size * (1.45 + .7 * noise(i * 3) + .2 * Math.sin(age * .25 + i * 2));
            Vec3 root = ArcaneMesh.radial(at.subtract(look.scale(.1)), u, v, size * .95, angle), tip = ArcaneMesh.radial(at.subtract(look.scale(.1)), u, v, reach, angle + .12);
            streak(root, tip, .28 * size, 0xD9A8FF, i % 3 == 0 ? 0xB070F0 : 0x5A1FA8, .8F * (float) open);
        }
        for (int i = 0; i < 32; i++) { solid.quad(at, ArcaneMesh.radial(at, u, v, size, TURN * i / 32), ArcaneMesh.radial(at, u, v, size, TURN * (i + .5) / 32), ArcaneMesh.radial(at, u, v, size, TURN * (i + 1) / 32), 0x05020A, 1); }
        ink.ring(at.add(look.scale(.03)), u, v, size, 0, 40, .07, 0xE9CCFF, (float) open);
    }

    // ---------- brushes ----------

    private static Vec3 globe(Vec3 center, double radius, int row, int k, int rows, int sides) {
        double latitude = Math.PI * row / rows - Math.PI / 2, turn = TURN * k / sides;
        return center.add(radius * Math.cos(latitude) * Math.cos(turn), radius * 1.05 * Math.sin(latitude), radius * Math.cos(latitude) * Math.sin(turn));
    }

    /** The horizontal axis that faces the viewer. */
    static Vec3 view(Vec3 at) {
        Vec3 way = eye.subtract(at).multiply(1, 0, 1);
        return way.lengthSqr() < 1.0E-4 ? EAST : new Vec3(-way.z, 0, way.x).normalize();
    }

    /** Lays a ring of floor. The first opacity is the one of the middle. */
    static void floor(Mark mark, double inner, double outer, int color, float from, float to) {
        if (outer - inner < .02 || from < .01F && to < .01F) { return; }
        int sides = Math.clamp((int) (outer * 9), 20, 84), steps = Math.max(1, (int) Math.ceil((outer - inner) / 1.1));
        for (int step = 0; step < steps; step++) {
            double a = step / (double) steps, b = (step + 1.0) / steps, near = Mth.lerp(a, inner, outer), far = Mth.lerp(b, inner, outer);
            float alphaA = (float) Mth.lerp(a, from, to), alphaB = (float) Mth.lerp(b, from, to);
            for (int i = 0; i < sides; i++) {
                double u = TURN * i / sides, v = TURN * (i + 1) / sides;
                ink.shaded(mark.polar(near, u, LIFT), color, alphaA, mark.polar(near, v, LIFT), color, alphaA, mark.polar(far, v, LIFT), color, alphaB, mark.polar(far, u, LIFT), color, alphaB);
            }
        }
    }

    static void rim(Mark mark, double radius, double width, int color, float alpha) {
        if (radius < .03 || alpha < .01F) { return; }
        int sides = Math.clamp((int) (radius * 11), 20, 110);
        for (int i = 0; i < sides; i++) {
            double u = TURN * i / sides, v = TURN * (i + 1) / sides, a = Math.max(0, radius - width / 2), b = radius + width / 2;
            ink.quad(mark.polar(a, u, LIFT + .008), mark.polar(a, v, LIFT + .008), mark.polar(b, v, LIFT + .008), mark.polar(b, u, LIFT + .008), color, alpha);
        }
    }

    /** Lays a band of floor along the line of the cue, between two distances and two sides. */
    static void strip(Mark mark, double from, double to, double left, double right, int color, float alpha) {
        if (alpha < .01F || right - left < .01) { return; }
        Vec3 start = mark.cue.at(), axis = mark.cue.end().subtract(start).multiply(1, 0, 1).normalize(), across = new Vec3(-axis.z, 0, axis.x);
        int steps = Math.max(1, (int) Math.ceil((to - from) / .9)), lanes = Math.max(1, (int) Math.ceil((right - left) / 1.1));
        for (int i = 0; i < steps; i++) {
            Vec3 a = start.add(axis.scale(Mth.lerp(i / (double) steps, from, to))), b = start.add(axis.scale(Mth.lerp((i + 1.0) / steps, from, to)));
            for (int lane = 0; lane < lanes; lane++) {
                Vec3 l = across.scale(Mth.lerp(lane / (double) lanes, left, right)), r = across.scale(Mth.lerp((lane + 1.0) / lanes, left, right));
                double lift = right - left < .3 ? LIFT + .008 : LIFT;
                ink.quad(mark.lay(a.add(l), lift), mark.lay(a.add(r), lift), mark.lay(b.add(r), lift), mark.lay(b.add(l), lift), color, alpha);
            }
        }
    }

    /** A flame that sways and thins out. */
    static void tongue(Vec3 base, Vec3 way, double tall, double wide, int seed, double time, int dark, int main, int tip, float alpha) {
        if (tall < .04 || alpha < .01F) { return; }
        Vec3 axis = way.normalize(), side = view(base);
        DoubleFunction<Vec3> path = k -> base.add(axis.scale(tall * k)).add(side.scale(tall * .13 * k * Math.sin(k * 4 - time * .6 + seed)));
        Vec3 before = path.apply(0);
        double last = wide * .5;
        for (int i = 1; i <= 6; i++) {
            double k = i / 6.0, half = wide * .5 * Math.pow(1 - k, .7) * (.8 + .6 * k), was = (i - 1) / 6.0;
            Vec3 next = path.apply(k), a = side.scale(last), b = side.scale(half);
            int low = VolumeMesh.blend(main, dark, was * .5), high = VolumeMesh.blend(main, dark, k * .5);
            ink.shaded(before.subtract(a), low, 0, before, low, alpha, next, high, alpha, next.subtract(b), high, 0);
            ink.shaded(before, low, alpha, before.add(a), low, 0, next.add(b), high, 0, next, high, alpha);
            ink.quad(before.subtract(a.scale(.6)), before.add(a.scale(.6)), next.add(b.scale(.6)), next.subtract(b.scale(.6)), low, alpha * .85F);
            light.shaded(before.subtract(a.scale(.5)), tip, 0, before, tip, alpha * (float) (1 - was) * .8F, next, tip, alpha * (float) (1 - k) * .8F, next.subtract(b.scale(.5)), tip, 0);
            light.shaded(before, tip, alpha * (float) (1 - was) * .8F, before.add(a.scale(.5)), tip, 0, next.add(b.scale(.5)), tip, 0, next, tip, alpha * (float) (1 - k) * .8F);
            before = next;
            last = half;
        }
    }

    /** A drop of light with a tail, always facing the viewer. */
    static void streak(Vec3 head, Vec3 tail, double wide, int core, int edge, float alpha) {
        Vec3 way = head.subtract(tail), side = way.cross(eye.subtract(head));
        if (side.lengthSqr() < 1.0E-7 || alpha < .01F) { return; }
        side = side.normalize().scale(wide * .5);
        ink.shaded(head.subtract(side), edge, alpha, head.add(side), edge, alpha, tail, edge, 0, tail, edge, 0);
        Vec3 nose = head.add(way.normalize().scale(wide * .5)), thin = side.scale(.5);
        ink.quad(head.subtract(side), nose, head.add(side), head, edge, alpha);
        light.shaded(head.subtract(thin), core, alpha, head.add(thin), core, alpha, tail, core, 0, tail, core, 0);
    }

    static void star(Vec3 at, double size, double turn, int color, float alpha) {
        if (size < .02 || alpha < .01F) { return; }
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        for (int i = 0; i < 4; i++) {
            double angle = TURN * i / 4 + turn * .03;
            Vec3 tip = ArcaneMesh.radial(at, u, v, size, angle), a = ArcaneMesh.radial(at, u, v, size * .2, angle - .78), b = ArcaneMesh.radial(at, u, v, size * .2, angle + .78);
            ink.quad(at, a, tip, b, color, alpha);
        }
        light.glowDisc(at, u, v, size * .8, color, alpha * .6F);
    }

    static void dot(Vec3 at, double size, int color, float alpha) {
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look).scale(size), v = look.cross(u);
        ink.quad(at.subtract(u).subtract(v), at.add(u).subtract(v), at.add(u).add(v), at.subtract(u).add(v), color, alpha);
    }

    private static void spike(Vec3 base, Vec3 way, double tall, double wide, int seed, int color, int accent, float alpha) {
        if (tall > .06) { VolumeMesh.crystal(solid, light, base, base.add(way.scale(tall)), wide, 5, seed, color, accent, alpha); }
    }

    static void rock(Vec3 at, double half, double spin, int stone, int vein) {
        Vec3 x = new Vec3(Math.cos(spin), 0, Math.sin(spin)), y = new Vec3(-Math.sin(spin) * Math.sin(spin * .7), Math.cos(spin * .7), Math.cos(spin) * Math.sin(spin * .7)), z = x.cross(y);
        Vec3[] axes = {x.scale(half), y.scale(half), z.scale(half)};
        for (int face = 0; face < 6; face++) {
            Vec3 out = axes[face / 2].scale(face % 2 == 0 ? 1 : -1), u = axes[(face / 2 + 1) % 3], v = axes[(face / 2 + 2) % 3], middle = at.add(out);
            if (out.dot(eye.subtract(middle)) <= 0) { continue; }
            int shade = VolumeMesh.blend(0x120E10, stone, .7 + .3 * out.y / half);
            solid.quad(middle.subtract(u).subtract(v), middle.add(u).subtract(v), middle.add(u).add(v), middle.subtract(u).add(v), shade, 1);
            Vec3 lift = out.scale(.02);
            solid.quad(middle.add(lift).subtract(u.scale(.5)).subtract(v), middle.add(lift).add(u.scale(.1)).subtract(v), middle.add(lift).add(u.scale(.6)).add(v.scale(.3)), middle.add(lift).add(u.scale(.1)).add(v.scale(.3)), vein, 1);
        }
    }

    private static void orb(Vec3 at, double radius, int core, int edge) {
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        for (int i = 0; i < 16; i++) {
            double a = TURN * i / 16, b = TURN * (i + 1) / 16;
            Vec3 innerA = ArcaneMesh.radial(at, u, v, radius * .8, a), innerB = ArcaneMesh.radial(at, u, v, radius * .8, b);
            ink.shaded(at, core, .95F, innerA, core, .95F, innerB, core, .95F, at, core, .95F);
            ink.shaded(innerA, core, .95F, ArcaneMesh.radial(at, u, v, radius, a), edge, 1, ArcaneMesh.radial(at, u, v, radius, b), edge, 1, innerB, core, .95F);
        }
        dot(at.add(u.scale(radius * .3)).subtract(v.scale(radius * .35)), radius * .13, WHITE, .9F);
    }

    /** The hole that swallows the light around it. */
    private static void hole(Vec3 at, double radius, double age, Ink c, float alpha) {
        if (radius < .05) { return; }
        light.glowDisc(at, view(at), UP, radius * 2.6, c.main, .6F * alpha);
        orb(at, radius, 0x03010A, c.light);
        Vec3 tilt = new Vec3(0, .35, .94);
        for (int i = 0; i < 4; i++) { ink.ring(at, EAST, tilt, radius * (1.5 + i * .28), age * (.12 - i * .02), 30, .13 - i * .02, i % 2 == 0 ? c.light : c.main, alpha * (.9F - i * .17F)); }
    }

    static void gear(Vec3 at, Vec3 u, Vec3 v, double radius, double turn, Ink c, float alpha) {
        if (radius < .04) { return; }
        ink.ring(at, u, v, radius * .8, turn, 16, radius * .34, c.main, alpha);
        ink.ring(at, u, v, radius * .62, turn, 16, radius * .08, c.dark, alpha);
        for (int i = 0; i < 8; i++) {
            double angle = turn + TURN * i / 8;
            ink.line(ArcaneMesh.radial(at, u, v, radius * .9, angle), ArcaneMesh.radial(at, u, v, radius * 1.22, angle), u.cross(v), radius * .26, c.main, alpha);
            if (i % 2 == 0) { ink.line(at, ArcaneMesh.radial(at, u, v, radius * .7, angle), u.cross(v), radius * .12, c.light, alpha); }
        }
    }

    static void bolt(Vec3 from, Vec3 to, int seed, double width, Ink c, float power) {
        Vec3 before = from, way = to.subtract(from), side = perpendicular(way.normalize()), other = way.normalize().cross(side);
        int steps = Math.clamp((int) (way.length() * .9), 6, 26);
        for (int i = 1; i <= steps; i++) {
            double k = i / (double) steps, loose = i == steps ? 0 : .75;
            Vec3 next = from.add(way.scale(k)).add(side.scale(signed(seed + i * 11) * loose)).add(other.scale(signed(seed + i * 19) * loose));
            Vec3 normal = eye.subtract(next).normalize();
            ink.line(before, next, normal, width * 3.2, c.dark, .45F * power);
            ink.line(before, next, normal, width * 1.9, c.main, power);
            light.line(before, next, normal, width, c.light, power);
            if (i % 4 == 2) { VolumeMesh.arc(ink, next, next.add(signed(seed + i) * 2, -1.2 * noise(seed + i + 3), signed(seed + i + 7) * 2), seed + i, width * .35, c.main, c.light, power * .8F); }
            before = next;
        }
    }

    private static void beam(Vec3 from, Vec3 to, double half, Ink c, float power) {
        Vec3 side = to.subtract(from).cross(eye.subtract(from)).normalize();
        ink.quad(from.subtract(side.scale(half)), from.add(side.scale(half)), to.add(side.scale(half)), to.subtract(side.scale(half)), c.main, .85F * power);
        ink.quad(from.subtract(side.scale(half * .5)), from.add(side.scale(half * .5)), to.add(side.scale(half * .5)), to.subtract(side.scale(half * .5)), c.light, power);
        light.quad(from.subtract(side.scale(half * 1.4)), from.add(side.scale(half * 1.4)), to.add(side.scale(half * 1.4)), to.subtract(side.scale(half * 1.4)), c.main, .4F * power);
    }
}
