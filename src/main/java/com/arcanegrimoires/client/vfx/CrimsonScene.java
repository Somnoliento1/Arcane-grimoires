package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.LightningSpells;
import com.arcanegrimoires.magic.MagneticField;
import com.arcanegrimoires.magic.StaticCharge;
import com.arcanegrimoires.magic.ThunderGod;
import com.arcanegrimoires.magic.ThunderSpears;
import com.arcanegrimoires.net.CrimsonCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything Relámpago Carmesí draws in the world, driven by {@link CrimsonCue}. */
public final class CrimsonScene {
    private static final int LIMIT = 128, RANGE = 96;
    private static final Vec3 UP = CrimsonBolt.UP, EAST = CrimsonBolt.EAST, SOUTH = CrimsonBolt.SOUTH;

    private static final class Charged {
        int count, until, changed, spent = Integer.MIN_VALUE, before;
        final long seed;
        Charged(int id) { seed = id * 7L; }
    }
    private record Link(Vec3 from, Vec3 to, int target, int start, long seed) {}
    private record Blink(Vec3 from, Vec3 to, boolean hunted, int start, long seed, float yaw) {}
    private static final class Field {
        int end, start, closed = -1, released = -100;
        final List<Ripple> ripples = new ArrayList<>();
    }
    private record Ripple(Vec3 way, int start) {}
    private record Grip(int player, int start, long seed) {}
    private static final class Streak {
        final int start;
        final ArrayDeque<Vec3> points = new ArrayDeque<>();
        Streak(int start) { this.start = start; }
    }
    private static final class Fan {
        int mask, end;
        final int start;
        final int[] thrown = new int[ThunderSpears.COUNT];
        Fan(int start) { this.start = start; java.util.Arrays.fill(thrown, Integer.MAX_VALUE); }
    }
    private static final class Flight {
        final int player, index, start, life;
        final Vec3 from, velocity;
        int stopped = Integer.MAX_VALUE;
        Flight(CrimsonCue cue, int tick) {
            player = cue.player();
            index = cue.a();
            start = tick;
            life = Mth.clamp(cue.b(), 1, 60);
            from = cue.point();
            velocity = cue.other();
        }
        Vec3 tip(float now) { return from.add(velocity.scale(Math.max(0, now - start) + .4)); }
    }
    private static final class Rod {
        final int player, index, start;
        final Vec3 tip, heading;
        int end;
        final List<Rod> links = new ArrayList<>();
        Rod(int player, int index, Vec3 tip, Vec3 heading, int start, int end) {
            this.player = player;
            this.index = index;
            this.tip = tip;
            this.heading = heading;
            this.start = start;
            this.end = end;
        }
        Vec3 head() { return tip.subtract(heading.scale(ThunderSpears.ARC_HEIGHT)); }
    }
    private record Flash(Vec3 from, Vec3 to, int start, long seed, float size) {}
    private record Surge(Vec3 center, double radius, int start) {}
    private record Victim(int start, int ticks, boolean bursts, long seed) {}
    private record Burst(Vec3 at, Vec3 floor, double radius, int start, long seed) {}
    private static final class God {
        int start, end, closed = -1, blow = -100;
    }
    private record Trail(Vec3 from, Vec3 to, int start, int life, long seed) {}

    private static final Map<Integer, Charged> CHARGES = new HashMap<>();
    private static final List<Link> LINKS = new ArrayList<>();
    private static final List<Blink> BLINKS = new ArrayList<>();
    private static final Map<Integer, Field> FIELDS = new HashMap<>();
    private static final Map<Integer, Grip> GRIPS = new HashMap<>();
    private static final Map<Integer, Streak> STREAKS = new HashMap<>();
    private static final Map<Integer, Fan> FANS = new HashMap<>();
    private static final List<Flight> FLIGHTS = new ArrayList<>();
    private static final List<Rod> RODS = new ArrayList<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final List<Surge> SURGES = new ArrayList<>();
    private static final Map<Integer, Victim> VICTIMS = new HashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final Map<Integer, God> GODS = new HashMap<>();
    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final List<SkyBolt> BOLTS = new ArrayList<>();
    private static final Map<Integer, PlasmaStormView> STORMS = new HashMap<>();
    private static ClientLevel world;
    private static int tick;
    private static long serial;

    private CrimsonScene() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CrimsonCue.ID, (packet, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) { clear(); world = context.client().level; }
            if (world != null && finite(packet.point()) && finite(packet.other())) { accept(packet); }
        });
        PlasmaBodyLayer.register();
    }

    private static boolean finite(Vec3 v) { return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z); }

    private static <T> void add(List<T> list, T value) {
        list.add(value);
        if (list.size() > LIMIT) { list.removeFirst(); }
    }

    private static void accept(CrimsonCue cue) {
        long seed = ++serial * 97;
        switch (cue.kind()) {
            case CHARGE -> {
                var charge = CHARGES.computeIfAbsent(cue.a(), Charged::new);
                if (cue.b() <= 0) {
                    if (charge.count > 0) { charge.spent = tick; charge.before = charge.count; }
                    charge.count = 0;
                } else {
                    charge.count = Mth.clamp(cue.b(), 1, StaticCharge.MAX);
                    charge.until = tick + Mth.clamp(cue.c(), 1, StaticCharge.LIFE);
                    charge.changed = tick;
                }
            }
            case CHAIN -> add(LINKS, new Link(cue.point(), cue.other(), cue.a(), tick + Mth.clamp(cue.c(), 0, 40), seed));
            case BLINK -> {
                Entity caster = world.getEntity(cue.player());
                add(BLINKS, new Blink(cue.point(), cue.other(), cue.a() == 1, tick, seed, caster instanceof LivingEntity body ? body.yBodyRot : 0));
            }
            case FIELD -> {
                var field = FIELDS.get(cue.player());
                if (cue.a() <= 0) {
                    if (field != null && field.closed < 0) { field.closed = tick; }
                    GRIPS.values().removeIf(grip -> grip.player == cue.player());
                    return;
                }
                if (field == null || field.closed >= 0) {
                    field = new Field();
                    field.start = tick - (MagneticField.DURATION - Mth.clamp(cue.a(), 1, MagneticField.DURATION));
                    FIELDS.put(cue.player(), field);
                }
                field.end = tick + Mth.clamp(cue.a(), 1, MagneticField.DURATION);
            }
            case CATCH -> {
                var field = FIELDS.get(cue.player());
                Entity caster = world.getEntity(cue.player());
                if (field != null && caster != null) {
                    add(field.ripples, new Ripple(cue.point().subtract(fieldCenter(caster, 1)).normalize(), tick));
                }
                add(FLASHES, new Flash(cue.point(), cue.point(), tick, seed, .6F));
                if (cue.a() >= 0) { GRIPS.put(cue.a(), new Grip(cue.player(), tick, seed)); }
            }
            case RETURN -> {
                GRIPS.remove(cue.a());
                STREAKS.put(cue.a(), new Streak(tick));
                var field = FIELDS.get(cue.player());
                if (field != null && field.released != tick) {
                    field.released = tick;
                    pose(cue.player(), SpellPose.CRIMSON_RETURN);
                }
                add(FLASHES, new Flash(cue.point(), cue.point().add(cue.other().scale(1.8)), tick, seed, .9F));
            }
            case SHOCK, ROD_HIT -> add(FLASHES, new Flash(cue.point(), cue.other(), tick, seed, 1));
            case SPEARS -> {
                int mask = cue.a() & (1 << ThunderSpears.COUNT) - 1;
                var fan = FANS.get(cue.player());
                if (fan == null) {
                    if (mask == 0) { return; }
                    fan = new Fan(tick - (ThunderSpears.WAIT - Mth.clamp(cue.b(), 0, ThunderSpears.WAIT)));
                    FANS.put(cue.player(), fan);
                }
                for (int i = 0; i < ThunderSpears.COUNT; i++) {
                    if ((fan.mask & ~mask & 1 << i) != 0) { fan.thrown[i] = tick; }
                }
                fan.mask = mask;
                fan.end = tick + Mth.clamp(cue.b(), 0, ThunderSpears.WAIT);
                if (mask == 0) { FANS.remove(cue.player()); }
            }
            case THROW -> {
                pose(cue.player(), SpellPose.CRIMSON_THROW);
                if (cue.a() >= 0 && cue.a() < ThunderSpears.COUNT) { add(FLIGHTS, new Flight(cue, tick)); }
            }
            case ROD -> {
                FLIGHTS.stream().filter(flight -> flight.player == cue.player() && flight.index == cue.a()).forEach(flight -> flight.stopped = tick);
                if (cue.b() <= 0) {
                    boolean standing = false;
                    for (var rod : RODS) {
                        if (rod.player == cue.player() && rod.index == cue.a() && rod.end > tick) { rod.end = tick; standing = true; }
                    }
                    if (!standing) { add(FLASHES, new Flash(cue.point(), cue.point(), tick, seed, 1.3F)); }
                    return;
                }
                boolean late = cue.c() == 1;
                var rod = new Rod(cue.player(), cue.a(), cue.point(), cue.other().normalize(), late ? tick - 20 : tick,
                        tick + Mth.clamp(cue.b(), 1, ThunderSpears.ROD_LIFE));
                for (var other : RODS) {
                    if (other.player == rod.player && other.end > tick && ThunderSpears.linked(rod.head(), other.head()) && clear(rod.head(), other.head())) {
                        rod.links.add(other);
                    }
                }
                add(RODS, rod);
                if (!late) { add(FLASHES, new Flash(cue.point(), cue.point(), tick, seed, 1.4F)); }
            }
            case OVERLOAD -> add(SURGES, new Surge(cue.point(), Mth.clamp(cue.a() / 100.0, 1, 32), tick));
            case CONVULSE -> VICTIMS.put(cue.a(), new Victim(tick, Mth.clamp(cue.b(), 1, 200), cue.c() == 1, seed));
            case BURST -> add(BURSTS, new Burst(cue.point(), cue.other(), Mth.clamp(cue.a() / 100.0, .5, 16), tick, seed));
            case GOD -> {
                var god = GODS.get(cue.player());
                if (cue.a() <= 0) {
                    if (god != null && god.closed < 0) { god.closed = tick; }
                    return;
                }
                god = new God();
                god.start = tick - (ThunderGod.DURATION - Mth.clamp(cue.a(), 1, ThunderGod.DURATION));
                god.end = tick + Mth.clamp(cue.a(), 1, ThunderGod.DURATION);
                GODS.put(cue.player(), god);
            }
            case TRAIL -> add(TRAILS, new Trail(cue.point(), cue.other(), tick, Mth.clamp(cue.a(), 1, 200), seed));
            case BOLT -> {
                add(BOLTS, new SkyBolt(world, cue, tick, seed));
                if (cue.c() == CrimsonCue.BLOW_BOLT && GODS.get(cue.player()) != null) { GODS.get(cue.player()).blow = tick; }
            }
            case STORM -> {
                var storm = STORMS.get(cue.player());
                if (cue.a() < 0) { if (storm != null) { storm.end(tick); } return; }
                STORMS.put(cue.player(), new PlasmaStormView(cue, tick));
            }
        }
    }

    private static boolean clear(Vec3 a, Vec3 b) {
        var player = Minecraft.getInstance().player;
        return player == null || world.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    static boolean visible() {
        return !(CHARGES.isEmpty() && LINKS.isEmpty() && BLINKS.isEmpty() && FIELDS.isEmpty() && GRIPS.isEmpty() && STREAKS.isEmpty()
                && FANS.isEmpty() && FLIGHTS.isEmpty() && RODS.isEmpty() && FLASHES.isEmpty() && SURGES.isEmpty() && VICTIMS.isEmpty()
                && BURSTS.isEmpty() && GODS.isEmpty() && TRAILS.isEmpty() && BOLTS.isEmpty() && STORMS.isEmpty());
    }

    static void clear() {
        for (var map : List.of(CHARGES, FIELDS, GRIPS, STREAKS, FANS, VICTIMS, GODS, STORMS)) { map.clear(); }
        for (var list : List.of(LINKS, BLINKS, FLIGHTS, RODS, FLASHES, SURGES, BURSTS, TRAILS, BOLTS)) { list.clear(); }
        world = null;
    }

    static void forget(int player) {
        FANS.remove(player);
        FIELDS.remove(player);
        GODS.remove(player);
        STORMS.remove(player);
        VICTIMS.remove(player);
        CHARGES.remove(player);
    }

    static void update(ClientLevel level) {
        if (world != level) { clear(); world = level; }
        tick++;
        CHARGES.entrySet().removeIf(entry -> {
            var charge = entry.getValue();
            return (charge.count == 0 || charge.until <= tick) && tick - charge.spent > 12;
        });
        LINKS.removeIf(link -> tick - link.start > 12);
        BLINKS.removeIf(blink -> tick - blink.start > 18);
        FIELDS.values().removeIf(field -> field.closed >= 0 ? tick - field.closed > 10 : field.end + 10 < tick);
        FIELDS.values().forEach(field -> field.ripples.removeIf(ripple -> tick - ripple.start > 14));
        GRIPS.entrySet().removeIf(entry -> world.getEntity(entry.getKey()) == null && tick - entry.getValue().start > 5
                || !FIELDS.containsKey(entry.getValue().player));
        STREAKS.entrySet().removeIf(entry -> {
            var streak = entry.getValue();
            Entity missile = world.getEntity(entry.getKey());
            if (missile != null && tick - streak.start < 26) { streak.points.addFirst(missile.position()); }
            if (streak.points.size() > 7 || missile == null || tick - streak.start >= 26) { streak.points.pollLast(); }
            return streak.points.isEmpty() && tick - streak.start > 5;
        });
        FANS.values().removeIf(fan -> fan.end <= tick);
        FLIGHTS.removeIf(flight -> tick - flight.start > flight.life + 4 || flight.stopped <= tick - 1);
        RODS.removeIf(rod -> rod.end + 8 <= tick);
        FLASHES.removeIf(flash -> tick - flash.start > 9);
        SURGES.removeIf(surge -> tick - surge.start > 26);
        VICTIMS.values().removeIf(victim -> tick - victim.start > victim.ticks + 8);
        BURSTS.removeIf(burst -> tick - burst.start > 16);
        GODS.values().removeIf(god -> god.closed >= 0 ? tick - god.closed > 14 : god.end + 14 < tick);
        TRAILS.removeIf(trail -> tick - trail.start > trail.life);
        BOLTS.removeIf(bolt -> bolt.finished(tick));
        STORMS.values().removeIf(storm -> storm.finished(tick));
        STORMS.values().forEach(storm -> storm.tick(world, tick));
    }

    /** Techniques whose whole look comes from the server's cues. */
    static boolean draws(SpellVisual.Shape shape) {
        return switch (shape) {
            case CHAIN_LIGHTNING, ELECTRIC_BLINK, ELECTRIC_CAGE, THUNDER_SPEARS, ELECTRIC_GRID, THUNDER_BODY, ORBITAL_BOLT, PLASMA -> true;
            default -> false;
        };
    }

    /** The movement of the caster, animated in Blender. */
    static void gesture(int player, SpellVisual.Shape shape) {
        var pose = switch (shape) {
            case CHAIN_LIGHTNING -> SpellPose.CRIMSON_CHAIN;
            case ELECTRIC_BLINK -> SpellPose.CRIMSON_BLINK;
            case ELECTRIC_CAGE -> SpellPose.CRIMSON_FIELD;
            case THUNDER_SPEARS -> SpellPose.CRIMSON_SPEARS;
            case ELECTRIC_GRID -> SpellPose.CRIMSON_OVERLOAD;
            case THUNDER_BODY -> SpellPose.CRIMSON_GOD;
            case ORBITAL_BOLT -> SpellPose.CRIMSON_JUDGMENT;
            default -> null; // PlasmaStormView starts its own, so late viewers see it too.
        };
        if (pose != null) { pose(player, pose); }
    }

    private static void pose(int player, SpellPose pose) {
        if (world.getEntity(player) instanceof AbstractClientPlayer caster) {
            for (var other : SpellPose.CRIMSON) { if (other != pose) { other.stop(caster); } }
            pose.play(caster, 0);
        }
    }

    /** Ticks since a body began to convulse, or a negative number if it is still. */
    static float convulsion(int entity, float partial) {
        var victim = VICTIMS.get(entity);
        return victim == null ? -1 : tick + partial - victim.start;
    }

    static int convulsionTicks(int entity) {
        var victim = VICTIMS.get(entity);
        return victim == null ? 0 : victim.ticks;
    }

    static Collection<PlasmaStormView> scenes() { return STORMS.values(); }

    static PlasmaStormView storm(int player) { return STORMS.get(player); }

    static float time(float partial) { return tick + partial; }

    public static boolean plasma(Entity player, float partial) {
        var storm = STORMS.isEmpty() ? null : STORMS.get(player.getId());
        return storm != null && storm.plasma(tick + partial) > .02F;
    }

    public static boolean plasmaHand(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, ModelPart arm) {
        return !STORMS.isEmpty() && PlasmaBodyLayer.hand(player, stack, buffers, arm);
    }

    /** Armour, cape and held items are not seen on a body of plasma. */
    public static boolean undressed(Entity entity, RenderLayer<?, ?> layer, float partial) {
        return !STORMS.isEmpty() && !(layer instanceof PlasmaBodyLayer) && plasma(entity, partial);
    }

    static Vec3 shake(Vec3 viewer, float partial) {
        Vec3 total = Vec3.ZERO;
        float now = tick + partial;
        for (var bolt : BOLTS) { total = total.add(bolt.shake(viewer, now)); }
        for (var burst : BURSTS) { total = total.add(tremor(viewer, burst.at, now - burst.start, 2.1, 12, 14)); }
        for (var surge : SURGES) { total = total.add(tremor(viewer, surge.center, now - surge.start, 1.5, 14, 16)); }
        return total;
    }

    /** Degrees of shake that fade with time and distance. */
    static Vec3 tremor(Vec3 viewer, Vec3 at, float age, double strength, double life, double reach) {
        if (age < 0 || age > life) { return Vec3.ZERO; }
        double power = strength * Mth.square(1 - age / life) * Math.max(0, 1 - viewer.distanceTo(at) / (reach * 2));
        return new Vec3(Math.sin(age * 3.1) * power, Math.cos(age * 2.7 + 1) * power, Math.sin(age * 3.9 + 2) * power * .6);
    }

    static void screen(GuiGraphics graphics, Entity viewer, float partial) {
        float now = tick + partial, light = 0, gloom = 0;
        Vec3 eye = viewer.getEyePosition(partial);
        for (var bolt : BOLTS) { light = Math.max(light, bolt.glare(eye, now)); }
        for (var storm : STORMS.values()) { gloom = Math.max(gloom, storm.gloom(eye, now)); }
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (gloom > .01F) {
            int dark = (int) (gloom * 150) << 24 | 0x12020A;
            graphics.fillGradient(0, 0, width, height * 2 / 5, dark, 0x0012020A);
            graphics.fillGradient(0, height * 3 / 5, width, height, 0x0012020A, dark);
        }
        if (light > .01F && !Minecraft.getInstance().options.hideLightningFlash().get()) {
            graphics.fill(0, 0, width, height, (int) (light * 255) << 24 | 0xFFC9CE);
        }
    }

    static void render(ArcaneMesh glow, ArcaneMesh shade, ArcaneMesh solid, Vec3 eye, float partial) {
        if (world == null || !visible()) { return; }
        float now = tick + partial;
        var bolt = new CrimsonBolt(glow, shade, solid, eye, now);
        STORMS.values().forEach(storm -> storm.render(bolt, world, partial, now));
        for (var sky : BOLTS) { if (near(sky.ground, eye)) { sky.render(bolt, world, partial, now); } }
        for (var trail : TRAILS) { if (near(trail.from, eye)) { trail(bolt, trail, now); } }
        for (var surge : SURGES) { if (near(surge.center, eye)) { surge(bolt, surge, now); } }
        for (var link : LINKS) { if (near(link.from, eye)) { link(bolt, link, partial, now); } }
        for (var blink : BLINKS) { if (near(blink.from, eye)) { blink(bolt, blink, now); } }
        FIELDS.forEach((id, field) -> { if (world.getEntity(id) instanceof AbstractClientPlayer player && near(player.position(), eye)) { field(bolt, player, field, partial, now); } });
        GRIPS.forEach((id, grip) -> grip(bolt, id, grip, partial, now));
        STREAKS.forEach((id, streak) -> streak(bolt, id, streak, partial, now));
        FANS.forEach((id, fan) -> { if (world.getEntity(id) instanceof AbstractClientPlayer player && near(player.position(), eye)) { fan(bolt, player, fan, partial, now); } });
        for (var flight : FLIGHTS) { flight(bolt, flight, now); }
        for (var rod : RODS) { if (near(rod.tip, eye)) { rod(bolt, rod, now); } }
        for (var flash : FLASHES) { if (near(flash.from, eye)) { flash(bolt, flash, now); } }
        GODS.forEach((id, god) -> { if (world.getEntity(id) instanceof AbstractClientPlayer player && near(player.position(), eye)) { god(bolt, player, god, partial, now); } });
        VICTIMS.forEach((id, victim) -> { if (world.getEntity(id) instanceof LivingEntity body && body.isAlive() && near(body.position(), eye)) { victim(bolt, body, victim, partial, now); } });
        CHARGES.forEach((id, charge) -> { if (world.getEntity(id) instanceof LivingEntity body && near(body.position(), eye)) { charge(bolt, body, charge, partial, now); } });
        for (var burst : BURSTS) { if (near(burst.at, eye)) { burst(bolt, burst, now); } }
    }

    private static boolean near(Vec3 at, Vec3 eye) { return at.distanceToSqr(eye) < RANGE * RANGE; }
    static boolean firstPerson(Entity entity) {
        var client = Minecraft.getInstance();
        return entity == client.getCameraEntity() && !client.gameRenderer.getMainCamera().isDetached();
    }
    static float out(float t) { return ProceduralPlayerPose.outCubic(Mth.clamp(t, 0, 1)); }
    static float smooth(float t) { return ProceduralPlayerPose.inOutSine(Mth.clamp(t, 0, 1)); }

    // ---- La Carga

    private static void charge(CrimsonBolt bolt, LivingEntity body, Charged charge, float partial, float now) {
        Vec3 feet = body.getPosition(partial);
        double radius = body.getBbWidth() * .5 + .34, height = body.getBbHeight();
        double close = Math.min(1, 14 / Math.max(1, feet.distanceTo(bolt.eye())));
        if (charge.count == 0 || charge.until <= now) {
            // Spent: the arcs snap shut over the body.
            float t = (now - charge.spent) / 7;
            if (t < 0 || t >= 1) { return; }
            for (int i = 0; i < charge.before; i++) {
                Vec3 center = feet.add(0, height * (.3 + .22 * i), 0);
                bolt.orbit(center, EAST, SOUTH, radius * (1 - .85 * t) + .1, now * .9 + i * 2.1, 4.2, charge.seed + i + bolt.beat * 3, .16, .016, 1 - t);
            }
            bolt.flare(feet.add(0, height * .5, 0), radius * 1.6 * (1 - t), CrimsonBolt.CRIMSON, .55F * (1 - t));
            return;
        }
        if (!body.isAlive() || firstPerson(body)) { return; }
        float fade = Mth.clamp((charge.until - now) / 20, 0, 1), pop = 1 - out((now - charge.changed) / 8);
        boolean full = charge.count == StaticCharge.MAX;
        double speed = full ? .34 : .2;
        for (int i = 0; i < charge.count; i++) {
            // Each charge turns on its own tilted plane.
            double lean = i == 0 ? .16 : i == 1 ? .42 : -.42, turn = i * 2.0944;
            Vec3 u = new Vec3(Math.cos(turn), Math.sin(lean) * .9, Math.sin(turn)).normalize();
            Vec3 v = u.cross(new Vec3(-Math.sin(turn), 1.6, Math.cos(turn)).normalize()).normalize();
            Vec3 center = feet.add(0, height * (charge.count == 1 ? .55 : .34 + .2 * i), 0);
            double r = radius * (1 + .55 * (i == charge.count - 1 ? pop : 0));
            double head = now * speed * (i % 2 == 0 ? 1 : -1) + turn, tail = i % 2 == 0 ? -2.3 : 2.3;
            float alpha = fade * (.78F + .22F * (float) CrimsonBolt.noise(bolt.beat + i));
            bolt.orbit(center, u, v, r, head + tail, -tail, charge.seed + i * 5 + bolt.beat * 3, .075, .014, alpha);
            Vec3 bead = ArcaneMesh.radial(center, u, v, r, head);
            bolt.flare(bead, .15 + .2 * pop, CrimsonBolt.CRIMSON, fade * .9F);
            bolt.flare(bead, .055 + .06 * pop, CrimsonBolt.HOT, fade);
        }
        if (full) {
            bolt.crackle(feet, body.getBbWidth(), height, charge.seed + bolt.beat, 2, .009 * close + .003, fade * .8F);
            bolt.flare(feet.add(0, height * .5, 0), radius * 1.7, CrimsonBolt.DEEP, fade * .2F);
        }
    }

    // ---- Descarga en Cadena

    private static void link(CrimsonBolt bolt, Link link, float partial, float now) {
        float age = now - link.start;
        if (age < 0 || age > 11) { return; }
        Entity target = world.getEntity(link.target);
        Vec3 to = target == null ? link.to : target.getPosition(partial).add(0, target.getBbHeight() * .5, 0);
        float alpha = age < 2 ? 1 : (float) (1 - (age - 2) / 9) * (.7F + .3F * (float) CrimsonBolt.noise(bolt.beat));
        long seed = link.seed + bolt.beat * 3;
        bolt.bolt(link.from, to, seed, .034 * (1 - age * .05), .095, alpha, 3);
        if (age < 6) { bolt.bolt(link.from, to, seed + 1, .014, .15, alpha * .7F, 1); }
        bolt.flare(link.from, .5 * alpha, CrimsonBolt.CRIMSON, alpha * .5F);
        bolt.flare(to, .5 + .7 * out(age / 4), CrimsonBolt.CRIMSON, alpha * .65F);
        bolt.flare(to, .34 * alpha, CrimsonBolt.HOT, alpha);
        bolt.sparks(to, link.from.subtract(to).normalize(), age, 11, link.seed, 14, .34);
    }

    // ---- Destello Instantáneo

    private static void blink(CrimsonBolt bolt, Blink blink, float now) {
        float age = now - blink.start;
        if (age > 17) { return; }
        float fade = 1 - age / 17, flash = Math.max(0, 1 - age / 7);
        long seed = blink.seed + bolt.beat * 5;
        Vec3 lift = new Vec3(0, .95, 0), from = blink.from.add(lift), to = blink.to.add(lift);
        for (int i = 0; i < 3; i++) {
            Vec3 offset = new Vec3(CrimsonBolt.noise(blink.seed + i) * .25, (i - 1) * .55, CrimsonBolt.noise(blink.seed + i + 9) * .25);
            bolt.bolt(from.add(offset), to.add(offset), seed + i, i == 1 ? .032 : .016, blink.hunted ? .06 : .05, flash, 2);
        }
        silhouette(bolt, blink.from, blink.yaw, seed, fade * fade * .95F, 1 + age * .012);
        bolt.wave(blink.from.add(0, .05, 0), .4 + 1.5 * out(age / 9), .5, CrimsonBolt.CRIMSON, flash * .8F);
        bolt.wave(blink.to.add(0, .05, 0), .4 + 2.1 * out(age / 9), .7, CrimsonBolt.CRIMSON, flash * .9F);
        bolt.sparks(blink.to.add(0, .1, 0), UP, age, 14, blink.seed, 16, .26);
        for (int i = 0; i < 5; i++) {
            double angle = i * 1.2566 + CrimsonBolt.noise(blink.seed + i);
            bolt.bolt(blink.to.add(0, .06, 0), CrimsonBolt.polar(blink.to.add(0, .06, 0), .8 + 1.3 * CrimsonBolt.chance(blink.seed + i * 3), angle), seed + i * 7, .012, .16, flash, 0, true);
        }
        if (blink.hunted) { bolt.flare(to, 1.5 * flash + .2, CrimsonBolt.CRIMSON, flash * .6F); }
    }

    /** What the current remembers of the body that was here. */
    private static void silhouette(CrimsonBolt bolt, Vec3 feet, float yaw, long seed, float alpha, double grow) {
        if (alpha <= .02F) { return; }
        Vec3 front = Vec3.directionFromRotation(0, yaw), side = new Vec3(-front.z, 0, front.x);
        double[][] limbs = {{-.13, .75, -.17, .02}, {.13, .75, .17, .02}, {-.13, .75, 0, 1.42}, {.13, .75, 0, 1.42}, {-.27, 1.38, .27, 1.38},
                {-.27, 1.38, -.42, .72}, {.27, 1.38, .42, .72}};
        for (int i = 0; i < limbs.length; i++) {
            var limb = limbs[i];
            Vec3 a = feet.add(side.scale(limb[0] * grow)).add(0, limb[1] * grow, 0), b = feet.add(side.scale(limb[2] * grow)).add(0, limb[3] * grow, 0);
            bolt.bolt(a, b, seed + i * 3, .017, .09, alpha, 0);
        }
        bolt.orbit(feet.add(0, 1.65 * grow, 0), side, UP, .21, 0, Mth.TWO_PI, seed, .1, .015, alpha);
        bolt.flare(feet.add(0, 1, 0), 1.05, CrimsonBolt.DEEP, alpha * .5F);
    }

    // ---- Campo Electromagnético

    private static Vec3 fieldCenter(Entity player, float partial) { return player.getPosition(partial).add(0, player.getBbHeight() * .56, 0); }

    private static void field(CrimsonBolt bolt, AbstractClientPlayer player, Field field, float partial, float now) {
        float open = out((now - field.start) / 9), shut = field.closed >= 0 ? 1 - smooth((now - field.closed) / 9) : 1;
        float warn = field.closed < 0 && field.end - now < 40 ? .62F + .38F * Mth.sin(now * .9F) : 1;
        boolean own = firstPerson(player);
        // From inside it must not get in the way of aiming.
        float alpha = open * shut * warn * (own ? .15F : 1);
        if (alpha <= .01F) { return; }
        Vec3 center = fieldCenter(player, partial);
        float kick = 1 - out((now - field.released) / 9);
        double radius = MagneticField.RADIUS * (.55 + .45 * open) * (1 + .14 * kick);
        shell(bolt, center, radius, now, alpha * (.8F + kick));
        // Field lines of a magnet standing on the caster, with current running along them.
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4 + now * .017;
            var line = new Vec3[19];
            for (int j = 0; j < line.length; j++) {
                double theta = .2 + (Math.PI - .4) * j / 18, r = radius * .98 * Math.pow(Math.sin(theta), 2);
                double sway = .035 * CrimsonBolt.noise(bolt.beat * 3 + i * 31L + j);
                line[j] = center.add(Math.cos(angle + sway) * r * Math.sin(theta), r * Math.cos(theta) * 1.7, Math.sin(angle + sway) * r * Math.sin(theta));
            }
            bolt.strand(line, .0055, alpha * .42F, .4, .4);
            int head = (int) ((now * .55 + i * 5) % 26);
            if (head < 19) {
                int from = Math.max(0, head - 4), to = Math.min(18, head);
                if (to > from) { bolt.strand(java.util.Arrays.copyOfRange(line, from, to + 1), .014, alpha * .95F, 1, 0); }
            }
        }
        bolt.wave(player.getPosition(partial).add(0, .06, 0), radius * (.93 + .02 * Math.sin(now * .3)), .4, CrimsonBolt.CRIMSON, alpha * .5F);
        for (var ripple : field.ripples) {
            float age = now - ripple.start;
            Vec3 u = CrimsonBolt.side(ripple.way), v = ripple.way.cross(u);
            for (int i = 0; i < 3; i++) {
                float t = (age - i * 2) / 10;
                if (t <= 0 || t >= 1) { continue; }
                double spread = .95 * out(t);
                bolt.orbit(center.add(ripple.way.scale(radius * Math.cos(spread))), u, v, radius * Math.sin(spread), 0, Mth.TWO_PI,
                        ripple.start * 7L + i, .02, (own ? .008 : .016) * (1 - t), (1 - t) * open * shut * (own ? .4F : 1));
            }
        }
        if (!own) { bolt.crackle(player.getPosition(partial), .7, 1.8, bolt.beat * 3 + player.getId(), 2, .008, alpha * .8F); }
    }

    /** Glass that only shows at its rim. */
    private static void shell(CrimsonBolt bolt, Vec3 center, double radius, float now, float alpha) {
        final int rows = 10, sides = 22;
        var mesh = bolt.glow().twoSided();
        var points = new Vec3[rows + 1][sides + 1];
        var light = new float[rows + 1][sides + 1];
        for (int i = 0; i <= rows; i++) {
            double lat = Math.PI * i / rows - Math.PI / 2;
            for (int j = 0; j <= sides; j++) {
                double lon = Mth.TWO_PI * j / sides;
                Vec3 normal = new Vec3(Math.cos(lat) * Math.cos(lon), Math.sin(lat), Math.cos(lat) * Math.sin(lon));
                points[i][j] = center.add(normal.scale(radius));
                double facing = Math.abs(normal.dot(bolt.eye().subtract(points[i][j]).normalize()));
                double veil = .5 + .5 * Math.sin(lat * 9 + now * .16 + Math.sin(lon * 3) * .7);
                light[i][j] = alpha * (float) (Math.pow(1 - facing, 2.6) * .42 + .02 + .025 * veil);
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < sides; j++) {
                mesh.shaded(points[i][j], CrimsonBolt.CRIMSON, light[i][j], points[i + 1][j], CrimsonBolt.CRIMSON, light[i + 1][j],
                        points[i + 1][j + 1], CrimsonBolt.CRIMSON, light[i + 1][j + 1], points[i][j + 1], CrimsonBolt.CRIMSON, light[i][j + 1]);
            }
        }
    }

    private static void grip(CrimsonBolt bolt, int id, Grip grip, float partial, float now) {
        Entity missile = world.getEntity(id), player = world.getEntity(grip.player);
        if (missile == null || player == null) { return; }
        Vec3 at = missile.getPosition(partial).add(0, missile.getBbHeight() * .5, 0);
        float age = now - grip.start, pop = 1 - out(age / 8), clear = firstPerson(player) ? .45F : 1;
        Vec3 way = missile.getViewVector(partial), u = CrimsonBolt.side(way), v = way.cross(u);
        for (int i = 0; i < 2; i++) {
            bolt.orbit(at.add(way.scale(.22 * (i * 2 - 1))), u, v, .17 + .35 * pop, now * .5 + i * 2, 4.6, grip.seed + i + bolt.beat * 3, .12, .009 * clear, .95F * clear);
        }
        bolt.flare(at, .36 + .5 * pop, CrimsonBolt.CRIMSON, .5F * clear);
        if (Math.floorMod(bolt.beat + id, 5) < 2) {
            Vec3 hand = fieldCenter(player, partial).add(at.subtract(fieldCenter(player, partial)).normalize().scale(.45));
            bolt.bolt(hand, at, grip.seed + bolt.beat, .008, .12, .8F * clear, 0);
        }
    }

    private static void streak(CrimsonBolt bolt, int id, Streak streak, float partial, float now) {
        if (streak.points.size() < 2) { return; }
        var points = new ArrayList<>(streak.points);
        Entity missile = world.getEntity(id);
        if (missile != null) { points.set(0, missile.getPosition(partial)); }
        long seed = id * 31L + bolt.beat * 3;
        for (int i = 0; i + 1 < points.size(); i++) {
            float fade = 1 - i / (float) points.size();
            bolt.bolt(points.get(i), points.get(i + 1), seed + i, .02 * fade, .07, fade, 1);
        }
        bolt.flare(points.getFirst(), .5, CrimsonBolt.CRIMSON, .8F);
        bolt.flare(points.getFirst(), .2, CrimsonBolt.HOT, .9F);
    }

    // ---- Lanzas de Trueno

    private static void fan(CrimsonBolt bolt, AbstractClientPlayer player, Fan fan, float partial, float now) {
        boolean own = firstPerson(player);
        Vec3 look = player.getViewVector(partial), feet = player.getPosition(partial);
        float yaw = own ? player.getViewYRot(partial) : Mth.rotLerp(partial, player.yRotO, player.getYRot());
        Vec3 forward = Vec3.directionFromRotation(0, yaw), side = new Vec3(-forward.z, 0, forward.x);
        Vec3 previous = null;
        for (int i = 0; i < ThunderSpears.COUNT; i++) {
            if ((fan.mask & 1 << i) == 0) { continue; }
            float born = Mth.clamp((now - fan.start - i * 1.2F) / 6, 0, 1), left = Mth.clamp((fan.end - now) / 8, 0, 1);
            if (born <= 0) { continue; }
            Vec3 middle;
            double scale = .8;
            if (own) {
                // Seen from inside they become the count of what is left, over the crosshair.
                Vec3 up = side.cross(look).normalize();
                double from = i - 2;
                middle = player.getEyePosition(partial).add(look.scale(1.5)).add(side.scale(from * .3)).add(up.scale(.94 - from * from * .035));
                scale = .3;
            } else {
                middle = ThunderSpears.place(feet, yaw, i);
            }
            middle = middle.add(0, Math.sin(now * .13 + i * 1.3) * .05 * (own ? .3 : 1), 0);
            Vec3 aim = own ? look : player.getEyePosition(partial).add(look.scale(18)).subtract(middle).normalize();
            Vec3 tip = middle.add(aim.scale(ThunderSpearMesh.LENGTH * scale * .5 + (1 - out(born)) * -.8));
            ThunderSpearMesh.draw(bolt, tip, aim, now * .05 + i, scale * out(born), born * left * (own ? .85F : 1), now, player.getId() * 11L + i);
            if (born < 1) { bolt.flare(middle, .8 * scale * (1 - born), CrimsonBolt.HOT, .7F * (1 - born)); }
            if (!own && previous != null && Math.floorMod(bolt.beat + i, 3) == 0) { bolt.bolt(previous, middle, bolt.beat * 7 + i, .009, .16, .8F * left, 0); }
            previous = middle;
        }
    }

    private static void flight(CrimsonBolt bolt, Flight flight, float now) {
        float age = now - flight.start;
        if (now >= flight.stopped || age > flight.life) { return; }
        Vec3 tip = flight.tip(now), heading = flight.velocity.normalize();
        ThunderSpearMesh.draw(bolt, tip, heading, now * .9, .95, 1, now, flight.index * 7L + flight.start);
        Vec3 tail = tip.subtract(heading.scale(Math.min(7, flight.velocity.length() * age + .6)));
        for (int i = 0; i < 2; i++) { bolt.bolt(tail, tip.subtract(heading.scale(.6)), bolt.beat * 5 + i + flight.index, .02 - .008 * i, .05, .9F, 1); }
        bolt.flare(tip, .75, CrimsonBolt.CRIMSON, .6F);
    }

    private static void rod(CrimsonBolt bolt, Rod rod, float now) {
        float age = now - rod.start, left = Mth.clamp((rod.end - now) / 8, 0, 1);
        if (left <= 0) { left = Mth.clamp(1 + (rod.end - now) / 8, 0, 1) * .6F; }
        double quake = Math.sin(now * 2.6) * .05 * Math.max(0, 1 - age / 9);
        Vec3 heading = rod.heading.add(CrimsonBolt.side(rod.heading).scale(quake)).normalize();
        ThunderSpearMesh.draw(bolt, rod.tip.add(heading.scale(.42)), heading, rod.index, .95, left, now, rod.index * 7L + rod.start);
        Vec3 floor = rod.tip.subtract(rod.heading.scale(.06));
        float pulse = .5F + .5F * Mth.sin(now * .22F + rod.index);
        bolt.flare(rod.head(), .45 + .12 * pulse, CrimsonBolt.CRIMSON, left * .55F);
        if (Math.abs(rod.heading.y) > .3) {
            bolt.wave(floor.add(0, .05, 0), .55 + 1.1 * out(age / 7), .4, CrimsonBolt.CRIMSON, left * (.35F + .6F * Math.max(0, 1 - age / 10)));
            for (int i = 0; i < 3; i++) {
                double angle = CrimsonBolt.chance(bolt.beat * 3 + i + rod.index * 9L) * Mth.TWO_PI;
                bolt.bolt(floor.add(0, .05, 0), CrimsonBolt.polar(floor.add(0, .05, 0), .45 + .5 * CrimsonBolt.chance(bolt.beat + i * 5L), angle), bolt.beat * 5 + i, .008, .2, left * .8F, 0, true);
            }
        }
        for (var other : rod.links) {
            float held = Math.min(left, Mth.clamp((other.end - now) / 8, 0, 1)), first = Mth.clamp(age / 4, 0, 1);
            if (held <= .01F) { continue; }
            Vec3 a = rod.head(), b = other.head();
            long seed = (rod.index * 13L + other.index) * 101 + bolt.beat * 7;
            float flicker = .74F + .26F * (float) CrimsonBolt.noise(seed);
            bolt.bolt(a, a.lerp(b, first), seed, .021, .075, held * flicker, 2);
            bolt.bolt(a, a.lerp(b, first), seed + 1, .011, .12, held * flicker * .75F, 0);
        }
    }

    // ---- Golpes cortos

    private static void flash(CrimsonBolt bolt, Flash flash, float now) {
        float age = now - flash.start, alpha = 1 - age / 9;
        if (alpha <= 0) { return; }
        if (flash.from.distanceToSqr(flash.to) > .01 && age < 7) {
            bolt.bolt(flash.from, flash.to, flash.seed + bolt.beat * 3, .026 * flash.size, .11, 1 - age / 7, 2);
        }
        bolt.flare(flash.to, (.4 + .7 * out(age / 5)) * flash.size, CrimsonBolt.CRIMSON, alpha * .75F);
        bolt.flare(flash.to, .32 * flash.size * alpha, CrimsonBolt.HOT, alpha);
        Vec3 normal = flash.from.subtract(flash.to);
        bolt.sparks(flash.to, normal.lengthSqr() < .01 ? UP : normal.normalize(), age, 9, flash.seed, (int) (12 * flash.size), .3 * flash.size);
    }

    // ---- Sobrecarga Neural

    private static void surge(CrimsonBolt bolt, Surge surge, float now) {
        float age = now - surge.start, reach = out(age / 11), fade = 1 - smooth((age - 9) / 13);
        if (fade <= .01F) { return; }
        Vec3 floor = surge.center.add(0, .07, 0);
        double radius = surge.radius * reach;
        bolt.wave(floor, radius, 1.5 * (1 - .5 * reach), CrimsonBolt.CRIMSON, fade);
        bolt.wave(floor, radius * .72, .6, CrimsonBolt.ROSE, fade * .5F);
        bolt.orbit(floor.add(0, .1, 0), EAST, SOUTH, radius, 0, Mth.TWO_PI, bolt.beat * 3, .035, .022, fade);
        bolt.orbit(floor.add(0, .5 * fade, 0), EAST, SOUTH, radius * .97, now * .1, Mth.TWO_PI, bolt.beat * 3 + 1, .06, .012, fade * .8F);
        // Nerves: the same branching roots under everybody's feet until the wave dies.
        for (int i = 0; i < 13; i++) {
            double angle = i * Mth.TWO_PI / 13 + .3 * CrimsonBolt.noise(surge.start + i);
            Vec3 tip = CrimsonBolt.polar(floor, radius * (.72 + .28 * CrimsonBolt.chance(surge.start * 3L + i)), angle);
            bolt.bolt(floor, tip, surge.start * 13L + i * 5L + bolt.beat / 2, .02, .085, fade * (.75F + .25F * (float) CrimsonBolt.noise(bolt.beat + i)), 3, true);
        }
        if (age < 8) {
            bolt.flare(floor.add(0, .9, 0), 1 + 2.4 * reach, CrimsonBolt.CRIMSON, .7F * (1 - age / 8));
            for (int i = 0; i < 6; i++) {
                double angle = i * 1.0472 + CrimsonBolt.noise(bolt.beat + i);
                bolt.bolt(floor.add(0, 1, 0), CrimsonBolt.polar(floor, 1.4 + 1.6 * reach, angle), bolt.beat * 11 + i, .02, .13, 1 - age / 8, 1);
            }
        }
    }

    private static void victim(CrimsonBolt bolt, LivingEntity body, Victim victim, float partial, float now) {
        float age = now - victim.start, left = Mth.clamp((victim.ticks - age) / 10, 0, 1);
        if (left <= 0) { return; }
        Vec3 feet = body.getPosition(partial);
        float height = body.getBbHeight(), width = body.getBbWidth();
        float rising = victim.bursts ? Mth.clamp(age / LightningSpells.OVERLOAD_BURST, 0, 1) : 0;
        if (victim.bursts && age > LightningSpells.OVERLOAD_BURST) { left *= .5F; }
        float beat = .7F + .3F * (float) CrimsonBolt.noise(bolt.beat + victim.seed);
        bolt.crackle(feet, width, height, victim.seed + bolt.beat * 3, 4 + (int) (5 * rising), .011 + .008 * rising, left * beat);
        // The nervous system shows through: a jagged spine from the feet to the head.
        bolt.bolt(feet.add(0, .05, 0), feet.add(0, height * 1.02, 0), victim.seed + bolt.beat * 5, .015, .08, left * beat * .8F, 2);
        Vec3 head = feet.add(0, height * 1.02, 0);
        bolt.orbit(head, EAST, SOUTH, width * .55 + .1, now * .5, 4.4, victim.seed + bolt.beat, .12, .012, left);
        for (int i = 0; i < 3; i++) {
            double angle = CrimsonBolt.chance(victim.seed + bolt.beat * 7 + i) * Mth.TWO_PI;
            bolt.bolt(feet.add(0, height * .15, 0), CrimsonBolt.polar(feet.add(0, .04, 0), width * .5 + .6, angle), bolt.beat * 3 + i + victim.seed, .009, .17, left * .85F, 0);
        }
        if (rising > 0 && age < LightningSpells.OVERLOAD_BURST) {
            double pulse = .5 + .5 * Math.sin(age * (.3 + age * .02));
            bolt.flare(feet.add(0, height * .55, 0), (width * .8 + .35) * (.8 + rising * .5 + .2 * pulse), CrimsonBolt.CRIMSON, rising * .34F);
            bolt.flare(feet.add(0, height * .55, 0), width * rising * (.4 + .25 * pulse), CrimsonBolt.HOT, rising * .55F);
        }
    }

    private static void burst(CrimsonBolt bolt, Burst burst, float now) {
        float age = now - burst.start, t = age / 16, fade = 1 - t;
        if (t >= 1) { return; }
        double radius = burst.radius * out(age / 6);
        float flash = Math.max(0, 1 - age / 5);
        bolt.flare(burst.at, radius * 1.25, CrimsonBolt.CRIMSON, .85F * Math.max(0, 1 - age / 9));
        bolt.flare(burst.at, radius * .75, CrimsonBolt.HOT, flash);
        shell(bolt, burst.at, Math.max(.2, radius), now, fade * 1.4F);
        for (int i = 0; i < 14; i++) {
            double lat = Math.asin(CrimsonBolt.noise(burst.seed + i)) * .9, lon = i * 2.39996;
            Vec3 way = new Vec3(Math.cos(lat) * Math.cos(lon), Math.sin(lat) + .15, Math.cos(lat) * Math.sin(lon)).normalize();
            double from = age < 4 ? 0 : (age - 4) / 12;
            bolt.bolt(burst.at.add(way.scale(radius * from)), burst.at.add(way.scale(radius * (1.05 + .35 * CrimsonBolt.chance(burst.seed + i * 3L)))),
                    burst.seed + i * 7L + bolt.beat, .03 * fade, .12, Math.max(0, 1 - age / 11), 2);
        }
        bolt.wave(burst.floor.add(0, .07, 0), radius * 1.15, 1.1, CrimsonBolt.CRIMSON, fade);
        bolt.sparks(burst.at, UP, age, 16, burst.seed, 30, .55);
    }

    // ---- Modo Dios del Trueno

    private static void god(CrimsonBolt bolt, AbstractClientPlayer player, God god, float partial, float now) {
        float open = out((now - god.start) / 12), shut = god.closed >= 0 ? 1 - smooth((now - god.closed) / 12) : Mth.clamp((god.end + 6 - now) / 12, 0, 1);
        float alpha = open * shut;
        if (alpha <= .01F || player.isSpectator()) { return; }
        Vec3 feet = player.getPosition(partial);
        boolean own = firstPerson(player);
        double speed = player.getPosition(1).subtract(player.getPosition(0)).horizontalDistance();
        if (own) { return; }
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        Vec3 front = Vec3.directionFromRotation(0, yaw), side = new Vec3(-front.z, 0, front.x);
        drums(bolt, feet.add(0, 1.42, 0).subtract(front.scale(.52 + Math.min(.25, speed * .5))), side, front, god, alpha, open, now);
        bolt.crackle(feet, .72, 1.85, bolt.beat * 3 + player.getId(), 4, .01, alpha);
        bolt.flare(feet.add(0, 1, 0), 1.35, CrimsonBolt.DEEP, alpha * .35F);
        for (int i = 0; i < 5; i++) {
            // Sparks that climb the body and die over the head.
            float t = Mth.frac(now * .045F + i * .2F);
            double angle = i * 2.4 + Math.floor(now * .045F + i * .2F) * 1.7;
            Vec3 at = CrimsonBolt.polar(feet, .55 - .2 * t, angle + t * 1.4).add(0, 2.5 * t, 0);
            bolt.ray(at.subtract(0, .22, 0), at, .004, .03, CrimsonBolt.ROSE, 0, alpha * Mth.sin(t * Mth.PI));
        }
        if (speed > .12) {
            for (int i = 0; i < 2; i++) {
                Vec3 back = feet.add(0, .5 + i * .7, 0), motion = player.getPosition(1).subtract(player.getPosition(0)).normalize();
                bolt.bolt(back, back.subtract(motion.scale(1.4 + i * .5)).add(side.scale(CrimsonBolt.noise(bolt.beat + i) * .5)), bolt.beat * 5 + i, .016, .12, alpha * .9F, 1);
            }
        }
    }

    /** The thunder god's ring of drums. A basic attack makes all of them sound. */
    private static void drums(CrimsonBolt bolt, Vec3 center, Vec3 side, Vec3 front, God god, float alpha, float open, float now) {
        final int count = 8;
        float beat = Math.max(0, 1 - (now - god.blow) / 7);
        double radius = (.98 + .16 * beat) * open, turn = now * .012;
        var solid = bolt.solid();
        var places = new Vec3[count];
        for (int i = 0; i < count; i++) {
            double angle = turn + i * Mth.TWO_PI / count;
            places[i] = ArcaneMesh.radial(center, side, UP, radius, angle);
            double size = (.17 + .05 * beat) * open;
            Vec3 face = places[i].add(front.scale(.045)), rear = places[i].subtract(front.scale(.045));
            for (int j = 0; j < 10; j++) {
                double a = j * Mth.TWO_PI / 10, b = (j + 1) * Mth.TWO_PI / 10;
                Vec3 fa = ArcaneMesh.radial(face, side, UP, size, a), fb = ArcaneMesh.radial(face, side, UP, size, b);
                Vec3 ra = ArcaneMesh.radial(rear, side, UP, size, a), rb = ArcaneMesh.radial(rear, side, UP, size, b);
                solid.quad(fa, fb, rb, ra, j % 2 == 0 ? 0x4A0A16 : 0x650F1E, alpha);
                solid.quad(face, fa, fb, face, VolumeMesh.blend(0x24060D, 0xFF6470, .12 + .5 * beat), alpha);
                solid.quad(rear, rb, ra, rear, 0x24060D, alpha);
            }
            for (int k = 0; k < 2; k++) {
                Vec3 plane = k == 0 ? face.add(front.scale(.006)) : rear.subtract(front.scale(.006));
                bolt.orbit(plane, side, UP, size, 0, Mth.TWO_PI, 3, 0, .011, alpha);
                // Three commas chasing each other.
                for (int j = 0; j < 3; j++) {
                    double a = -now * .06 + j * 2.0944;
                    bolt.orbit(plane, side, UP, size * .5, a, 1.5, 5, 0, .012, alpha * .95F);
                }
            }
            bolt.flare(places[i], .3 + .35 * beat, CrimsonBolt.CRIMSON, alpha * (.32F + .5F * beat));
        }
        for (int i = 0; i < count; i++) {
            if (beat > .2F || Math.floorMod(bolt.beat + i * 3L, 4) < 2) {
                double angle = turn + i * Mth.TWO_PI / count, gap = .21;
                bolt.orbit(center, side, UP, radius, angle + gap, Mth.TWO_PI / count - gap * 2, bolt.beat * 3 + i, .07, .011 + .008 * beat, alpha);
            }
        }
    }

    private static void trail(CrimsonBolt bolt, Trail trail, float now) {
        float age = now - trail.start, left = 1 - smooth((age - trail.life * .55F) / (trail.life * .45F)), born = Math.max(0, 1 - age / 6);
        if (left <= .01F) { return; }
        Vec3 a = trail.from.add(0, .03, 0), b = trail.to.add(0, .03, 0);
        long seed = trail.seed + bolt.beat * 3;
        Vec3 side = CrimsonBolt.side(b.subtract(a).normalize());
        CrimsonBolt.edge(bolt.glow().twoSided(), a, side, .42 + .3 * born, b, side, .42 + .3 * born, CrimsonBolt.DEEP, left * .5F);
        for (int i = 0; i < 2; i++) {
            Vec3 shift = side.scale((i * 2 - 1) * .13);
            bolt.bolt(a.add(shift), b.add(shift), seed + i, .013 + .012 * born, .16, left * (.8F + .2F * (float) CrimsonBolt.noise(seed + i)), 1, true);
        }
        if (Math.floorMod(bolt.beat + trail.seed, 6) == 0) {
            Vec3 base = a.lerp(b, CrimsonBolt.chance(seed));
            bolt.bolt(base, base.add(side.scale(CrimsonBolt.noise(seed + 5) * .4)).add(0, .35 + .45 * CrimsonBolt.chance(seed + 6), 0), seed + 7, .01, .17, left, 0);
        }
    }
}
