package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.SteelArmory.Model;
import com.arcanegrimoires.magic.BladeStorm;
import com.arcanegrimoires.magic.InfiniteForge;
import com.arcanegrimoires.magic.RoyalArsenal;
import com.arcanegrimoires.magic.SteelSpells;
import com.arcanegrimoires.magic.SwordDance;
import com.arcanegrimoires.magic.TwinBlades;
import com.arcanegrimoires.net.SteelCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything Acero Fantasmal draws in the world, driven by {@link SteelCue}. */
public final class SteelScene {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0);
    private static final int WHITE = SteelArmory.WHITE, SILVER = SteelArmory.SILVER, GOLD = SteelArmory.GOLD;
    private static final int LIMIT = 96;
    static final Model[] CROWN = {Model.SABRE, Model.LONGSWORD, Model.AXE, Model.SPEAR, Model.RAPIER, Model.GREATSWORD,
            Model.GREATSWORD, Model.HALBERD, Model.LONGSWORD, Model.AXE, Model.RAPIER, Model.SABRE};

    private record Key(int player, long sequence) {}

    private static final LinkedHashMap<Key, Dagger> DAGGERS = new LinkedHashMap<>();
    private static final List<Planted> PLANTED = new ArrayList<>();
    private static final Map<Integer, Dance> DANCES = new HashMap<>();
    private static final List<Shatter> SHATTERS = new ArrayList<>();
    private static final List<Guillotine> GUILLOTINES = new ArrayList<>();
    private static final Map<Integer, Storm> STORMS = new HashMap<>();
    private static final Map<Integer, Crown> CROWNS = new HashMap<>();
    private static final List<Thrown> THROWN = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final List<Slash> SLASHES = new ArrayList<>();
    private static final LinkedHashMap<Key, InfiniteForgeView> FORGES = new LinkedHashMap<>();
    private static final Map<Integer, TwinBladesView> TWINS = new HashMap<>();
    private static ClientLevel world;
    private static int tick;

    private SteelScene() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SteelCue.ID, (packet, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            enter(context.client().level);
            if (world != null && finite(packet.point()) && finite(packet.other())) { accept(packet); }
        });
        ClientPlayNetworking.registerGlobalReceiver(SteelCue.Flock.ID, (packet, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            enter(context.client().level);
            if (world == null) { return; }
            var storm = STORMS.computeIfAbsent(packet.player(), id -> new Storm(packet.sequence()));
            for (var blade : packet.blades()) {
                if (finite(blade.point()) && blade.velocity().lengthSqr() > .01) { storm.accept(blade); }
            }
        });
    }

    private static boolean finite(Vec3 v) { return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z); }

    private static void enter(ClientLevel level) {
        if (world != level) {
            clear();
            world = level;
        }
    }

    private static void accept(SteelCue cue) {
        var key = new Key(cue.player(), cue.sequence());
        switch (cue.kind()) {
            case DAGGER -> {
                DAGGERS.computeIfAbsent(key, ignored -> new Dagger()).accept(cue);
                if (DAGGERS.size() > LIMIT) { DAGGERS.pollFirstEntry(); }
            }
            case STEP -> add(PLANTED, new Planted(cue, tick, surface(cue.other(), cue.point())));
            case SWORDS -> {
                if (cue.point().lengthSqr() > .5) { add(SHATTERS, new Shatter(cue.player(), cue.point(), tick)); }
                if (cue.a() > 0 && cue.a() <= SwordDance.CHARGES && cue.b() > 0) {
                    var old = DANCES.get(cue.player());
                    int born = old != null && old.sequence == cue.sequence() ? old.born : tick - (SwordDance.DURATION - cue.b());
                    DANCES.put(cue.player(), new Dance(cue.sequence(), cue.a(), tick + cue.b(), born));
                } else {
                    DANCES.remove(cue.player());
                }
            }
            case GUILLOTINE -> add(GUILLOTINES, new Guillotine(cue, tick));
            case STORM -> {
                var storm = STORMS.get(cue.player());
                if (storm == null || storm.sequence != cue.sequence()) {
                    if (cue.b() == 0) { return; }
                    storm = new Storm(cue.sequence());
                    STORMS.put(cue.player(), storm);
                }
                storm.start = tick - Mth.clamp(cue.a(), 0, BladeStorm.CHANNEL_TICKS);
                storm.open = cue.b() == 1;
                if (!storm.open) { storm.closed = tick; }
            }
            case ARSENAL -> {
                if (cue.a() > 0 && cue.a() <= RoyalArsenal.DURATION) { CROWNS.put(cue.player(), new Crown(tick + cue.a())); }
                else { CROWNS.remove(cue.player()); }
            }
            case THROW -> {
                if (cue.a() < 0 || cue.a() >= RoyalArsenal.CROWN || cue.b() < 1 || cue.b() > 40) { return; }
                var crown = CROWNS.get(cue.player());
                if (crown != null) { crown.thrown[cue.a()] = tick; }
                add(THROWN, new Thrown(cue, tick));
            }
            case SLASH -> add(SLASHES, new Slash(cue, tick));
            case FORGE -> {
                var forge = FORGES.get(key);
                if (forge == null) {
                    if (cue.b() == InfiniteForge.BROKEN) { return; }
                    forge = new InfiniteForgeView(world, cue.point(), cue.other());
                    FORGES.put(key, forge);
                    if (FORGES.size() > 24) { FORGES.pollFirstEntry(); }
                }
                forge.sync(cue, tick);
            }
            case FORGE_MARK -> {
                var forge = FORGES.get(key);
                if (forge != null) { forge.mark(cue.point(), tick + Mth.clamp(cue.a(), 1, 40)); }
            }
            case TWIN_STATE -> {
                if (cue.a() < 0 || cue.a() >= TwinBlades.State.values().length) { return; }
                var twins = TWINS.get(cue.player());
                if (twins == null || twins.sequence != cue.sequence()) {
                    if (cue.a() == TwinBlades.State.CLOSED.ordinal()) { return; }
                    twins = new TwinBladesView(cue.sequence());
                    TWINS.put(cue.player(), twins);
                }
                twins.sync(cue, tick);
            }
            case TWIN_SWING, TWIN_GUARD, TWIN_FINALE -> {
                var twins = TWINS.get(cue.player());
                if (twins == null || twins.sequence != cue.sequence()) { return; }
                switch (cue.kind()) {
                    case TWIN_SWING -> twins.swing(cue, tick);
                    case TWIN_GUARD -> twins.guard(cue, tick);
                    default -> twins.fly(cue, tick);
                }
            }
        }
    }

    private static <T> void add(List<T> list, T value) {
        list.add(value);
        if (list.size() > LIMIT) { list.removeFirst(); }
    }

    private static Vec3 surface(Vec3 eye, Vec3 point) {
        Vec3 past = point.add(point.subtract(eye).normalize().scale(.05));
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null || point.distanceToSqr(eye) < 1.0E-4) { return UP; }
        var hit = world.clip(new ClipContext(eye, past, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? Vec3.atLowerCornerOf(hit.getDirection().getNormal()) : UP;
    }

    static void update(ClientLevel level) {
        enter(level);
        tick++;
        DAGGERS.values().removeIf(dagger -> tick - dagger.updated > (dagger.struck ? 9 : 3));
        PLANTED.removeIf(sword -> tick - sword.start > Planted.LIFE);
        DANCES.entrySet().removeIf(entry -> tick >= entry.getValue().end || gone(entry.getKey()));
        SHATTERS.removeIf(shatter -> tick - shatter.start > Shatter.LIFE);
        GUILLOTINES.removeIf(guillotine -> tick - guillotine.start > guillotine.fall() + 22);
        STORMS.entrySet().removeIf(entry -> entry.getValue().finished() || gone(entry.getKey()));
        CROWNS.entrySet().removeIf(entry -> tick >= entry.getValue().end || gone(entry.getKey()));
        THROWN.removeIf(thrown -> {
            if (tick - thrown.start <= thrown.cue.b()) { return false; }
            add(SPARKS, new Spark(thrown.goal(1), thrown.goal(1).subtract(thrown.cue.point()).normalize(), tick));
            return true;
        });
        SPARKS.removeIf(spark -> tick - spark.start > Spark.LIFE);
        SLASHES.removeIf(slash -> tick - slash.start > Slash.LIFE);
        FORGES.values().removeIf(forge -> forge.finished(tick));
        TWINS.entrySet().removeIf(entry -> entry.getValue().finished(tick) || gone(entry.getKey()));
        var client = Minecraft.getInstance();
        TwinBladesCinema.update(client, client.player == null ? null : TWINS.get(client.player.getId()), tick);
    }

    private static boolean gone(int id) {
        Entity entity = world.getEntity(id);
        return entity != null && !entity.isAlive();
    }

    static void clear() {
        world = null;
        tick = 0;
        DAGGERS.clear();
        PLANTED.clear();
        DANCES.clear();
        SHATTERS.clear();
        GUILLOTINES.clear();
        STORMS.clear();
        CROWNS.clear();
        THROWN.clear();
        SPARKS.clear();
        SLASHES.clear();
        FORGES.clear();
        TWINS.clear();
        TwinBladesCinema.restore(Minecraft.getInstance());
    }

    static boolean visible() {
        return !(DAGGERS.isEmpty() && PLANTED.isEmpty() && DANCES.isEmpty() && SHATTERS.isEmpty() && GUILLOTINES.isEmpty()
                && STORMS.isEmpty() && CROWNS.isEmpty() && THROWN.isEmpty() && SPARKS.isEmpty() && SLASHES.isEmpty() && FORGES.isEmpty()
                && TWINS.isEmpty());
    }

    static void render(ArcaneMesh glow, ArcaneMesh solid, Vec3 eye, float partial) {
        if (world == null) { return; }
        float now = tick + partial;
        DAGGERS.values().forEach(dagger -> dagger.render(solid, glow, now));
        for (var sword : PLANTED) { sword.render(solid, glow, now - sword.start); }
        DANCES.forEach((id, dance) -> {
            var player = shown(id, eye, 64);
            if (player != null) { dance.render(solid, glow, player.getPosition(partial), now); }
        });
        for (var shatter : SHATTERS) {
            var player = shown(shatter.player, eye, 64);
            if (player != null) { shatter.render(solid, glow, player.getPosition(partial), now - shatter.start); }
        }
        for (var guillotine : GUILLOTINES) { guillotine.render(solid, glow, now - guillotine.start); }
        STORMS.forEach((id, storm) -> storm.render(solid, glow, shown(id, eye, 80), now, partial));
        CROWNS.forEach((id, crown) -> {
            var player = shown(id, eye, 64);
            if (player != null) { crown.render(solid, glow, player.getPosition(partial), player.getViewYRot(partial), now); }
        });
        for (var thrown : THROWN) { thrown.render(solid, glow, now - thrown.start, partial); }
        for (var spark : SPARKS) { spark.render(glow, now - spark.start); }
        for (var slash : SLASHES) { slash.render(solid, glow, now - slash.start); }
        FORGES.values().forEach(forge -> forge.render(solid, glow, eye, now));
        TWINS.forEach((id, twins) -> twins.render(solid, glow, shown(id, eye, 80), eye, now, partial));
    }

    private static AbstractClientPlayer shown(int id, Vec3 eye, double range) {
        return world.getEntity(id) instanceof AbstractClientPlayer player && player.isAlive() && !player.isInvisible()
                && !player.isSpectator() && player.distanceToSqr(eye) < range * range ? player : null;
    }

    /** True while the player fires Lluvia de Mil Hojas. */
    static boolean firing(Player player) {
        var storm = STORMS.get(player.getId());
        return storm != null && storm.open;
    }

    /** Starts the sweep of this click at once; the server's answer corrects whose turn it was. */
    public static boolean predictSwing(Player player) {
        var twins = player.level() == world ? TWINS.get(player.getId()) : null;
        return twins != null && twins.predict(tick);
    }

    /** Small tremble while the drill leaves and tears the ground. */
    static Vec3 finaleShake(Vec3 position, float partial) {
        Vec3 total = Vec3.ZERO;
        for (var twins : TWINS.values()) { total = total.add(twins.shake(position, tick + partial)); }
        return total;
    }

    /** Degrees the view opens as the wielder's own drill leaves. */
    public static float finaleFov(Entity viewer, float partial) {
        var twins = viewer == null ? null : TWINS.get(viewer.getId());
        return twins == null ? 0 : (float) (twins.fov(tick + partial) * Minecraft.getInstance().options.fovEffectScale().get());
    }

    /** Lifts the camera a little during the finale and joins it with the player's own view on both ends. */
    public static TwinBladesCinema.Shot finaleShot(BlockGetter level, Entity viewer, Vec3 camera, float partial) {
        return TwinBladesCinema.compose(level, viewer, camera, tick + partial, partial);
    }

    /** Keeps the casting arm pointed at the crosshair for as long as the swords are being fired. */
    public static void aimArm(HumanoidModel<?> model, Player player, float partial) {
        if (player.level() != world) { return; }
        var twins = TWINS.get(player.getId());
        if (twins != null) { twins.pose(model, player, tick + partial, partial); }
        if (!firing(player)) { return; }
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        if (GrimoireCarryLayer.hasShield(player, right)) { return; }
        var storm = STORMS.get(player.getId());
        float age = tick + partial - storm.start;
        float blend = ProceduralPlayerPose.outCubic(age / 5);
        float kick = age < BladeStorm.INTERVAL ? 0 : .09F * (1 - Mth.clamp(age % BladeStorm.INTERVAL / 3F, 0, 1));
        var arm = right ? model.rightArm : model.leftArm;
        float yaw = Mth.wrapDegrees(player.getViewYRot(partial) - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
        arm.xRot = Mth.lerp(blend, arm.xRot, player.getViewXRot(partial) * Mth.DEG_TO_RAD - Mth.HALF_PI - kick);
        arm.yRot = Mth.lerp(blend, arm.yRot, yaw + (right ? -.06F : .06F));
        arm.zRot = Mth.lerp(blend, arm.zRot, 0);
    }

    static void aimHand(PoseStack stack, boolean right) {
        int side = right ? 1 : -1;
        stack.translate(-side * .16F, .13F, -.24F);
        stack.mulPose(Axis.XP.rotationDegrees(-14));
        stack.mulPose(Axis.YP.rotationDegrees(side * 9));
    }

    // ------------------------------------------------------------------ level 1

    static final class Dagger {
        private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        private Vec3 from = Vec3.ZERO, to = Vec3.ZERO, hand = Vec3.ZERO;
        private int step;
        private int updated;
        private boolean struck;

        void accept(SteelCue cue) {
            if (step == 0 && trail.isEmpty()) {
                Vec3 look = cue.other().subtract(cue.point()).normalize();
                Vec3 right = look.cross(UP);
                hand = (right.lengthSqr() < 1.0E-4 ? Vec3.ZERO : right.normalize().scale(.34)).add(0, -.30, 0);
            }
            // A jump means it crossed a spatial portal: the trail must not connect both ends.
            if (cue.point().distanceToSqr(to) > .05) { trail.clear(); }
            from = cue.point();
            to = cue.other();
            step = cue.a();
            struck = cue.b() == 1;
            updated = tick;
            trail.addLast(from);
            if (trail.size() > 4) { trail.removeFirst(); }
        }

        void render(ArcaneMesh solid, ArcaneMesh glow, float now) {
            float age = now - updated;
            Vec3 direction = to.subtract(from);
            if (direction.lengthSqr() < 1.0E-6) { return; }
            Vec3 axis = direction.normalize();
            // The model leaves the hand and joins the real path within the first steps.
            Vec3 tip = from.lerp(to, Mth.clamp(age, 0, struck ? 1 : 1.35)).add(offset(step + age));
            float alpha = struck ? 1 - Mth.clamp((age - 3) / 6, 0, 1) : 1 - Mth.clamp((age - 1.6F) / 1.4F, 0, 1);
            Vec3 flat = roll(axis, (step + Math.min(age, 1)) * .55);
            SteelArmory.drawAtTip(solid, glow, Model.DAGGER, struck ? tip.add(axis.scale(.12)) : tip, axis, flat, 1.15, alpha, .9F);
            float tail = alpha * (struck ? 1 - Mth.clamp(age / 3, 0, 1) : 1);
            Vec3 before = tip.subtract(axis.scale(.9));
            int i = 0, count = trail.size();
            for (var it = trail.descendingIterator(); it.hasNext(); i++) {
                Vec3 point = it.next().add(offset(step - i));
                float fade = tail * (1 - i / (float) count);
                glow.cross(before, point, .055 * fade, SILVER, .50F * fade);
                glow.cross(before, point, .016, WHITE, .85F * fade);
                before = point;
            }
            if (struck && age < 7) { burst(glow, to, axis, age / 7, .75, 9); }
        }

        private Vec3 offset(float steps) { return hand.scale(1 - Mth.clamp(steps / 2.5, 0, 1)); }
    }

    static Vec3 roll(Vec3 axis, double angle) {
        Vec3 x = axis.cross(Math.abs(axis.y) < .95 ? UP : EAST).normalize();
        return x.scale(Math.cos(angle)).add(axis.cross(x).scale(Math.sin(angle)));
    }

    /** Metallic splinters thrown back from an impact. */
    static void burst(ArcaneMesh glow, Vec3 at, Vec3 direction, double t, double size, int count) {
        float fade = (float) Mth.square(1 - t);
        Vec3 x = roll(direction, 0), y = direction.cross(x);
        double spread = ProceduralPlayerPose.outCubic((float) t);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            Vec3 way = x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle))).scale(.55 + .35 * (i % 3)).subtract(direction.scale(.45 + .2 * (i % 2)));
            glow.cross(at.add(way.scale(size * spread * .45)), at.add(way.scale(size * (.15 + spread))), .032, i % 3 == 0 ? GOLD : WHITE, fade);
        }
        glow.glowDisc(at, x, y, size * (.35 + .5 * t), SILVER, .6F * fade);
    }

    record Spark(Vec3 at, Vec3 direction, int start) {
        static final int LIFE = 8;
        void render(ArcaneMesh glow, float age) { if (age < LIFE) { burst(glow, at, direction, age / LIFE, .8, 8); } }
    }

    // ------------------------------------------------------------------ level 10

    record Planted(SteelCue cue, int start, Vec3 normal) {
        static final int LIFE = 46;

        void render(ArcaneMesh solid, ArcaneMesh glow, float age) {
            Vec3 point = cue.point();
            Vec3 axis = point.subtract(cue.other()).normalize();
            Vec3 flat = roll(axis, .5);
            int flight = Math.max(1, cue.a());
            if (age < flight) {
                float t = age / flight;
                Vec3 origin = cue.other().add(axis.cross(UP).scale(.3)).add(0, -.28, 0);
                Vec3 tip = origin.lerp(point, t);
                SteelArmory.drawAtTip(solid, glow, Model.LONGSWORD, tip, axis, flat, 1.15, Math.min(1, age + .4F), .5F);
                Vec3 grip = tip.subtract(axis.scale(1.7));
                Vec3 tail = grip.subtract(axis.scale(Math.min(3.5, tip.distanceTo(origin))));
                glow.cross(grip, tail, .07, SILVER, .45F);
                glow.cross(grip, tail, .02, WHITE, .8F);
                return;
            }
            float still = age - flight;
            float fade = 1 - ProceduralPlayerPose.inOutSine((still - 24) / 16);
            // Trembles for a moment after biting into the surface.
            double shake = Math.exp(-still * .38) * Math.sin(still * 2.6) * .10;
            axis = bite(axis, normal, Mth.clamp(still / 2, 0, 1));
            flat = axis.cross(flat).normalize().cross(axis);
            Vec3 lean = axis.add(flat.scale(shake)).normalize();
            SteelArmory.drawAtTip(solid, glow, Model.LONGSWORD, point.add(axis.scale(.26)), lean, flat, 1.15, fade,
                    (float) (.65 + .35 * Math.sin(still * .5)));
            Vec3 floor = point.add(normal.scale(.025));
            cracks(glow, floor, normal, ProceduralPlayerPose.outCubic(still / 6), fade, point.x * 7 + point.z * 3);
            if (still < 9) {
                Vec3 u = roll(normal, 0), v = normal.cross(u);
                glow.ring(floor, u, v, .3 + 1.7 * ProceduralPlayerPose.outCubic(still / 9), 0, 26, .07 * (1 - still / 9), SILVER, 1 - still / 9);
                burst(glow, floor, normal.scale(-1), still / 9, 1.1, 11);
            }
        }
    }

    /** A sword that arrives almost level digs in at a steeper angle, so it stands instead of lying on the surface. */
    private static Vec3 bite(Vec3 axis, Vec3 normal, float amount) {
        double depth = -axis.dot(normal);
        if (depth >= .8) { return axis; }
        return axis.subtract(normal.scale((.8 - depth) * 1.6 * amount)).normalize();
    }

    static void cracks(ArcaneMesh glow, Vec3 floor, Vec3 normal, double growth, float alpha, double seed) {
        if (alpha <= .01F) { return; }
        Vec3 u = roll(normal, 0), v = normal.cross(u);
        for (int i = 0; i < 7; i++) {
            double angle = i * Math.PI * 2 / 7 + .35 * Math.sin(seed + i * 4.1);
            double length = (.75 + .55 * Math.abs(Math.sin(seed * 1.7 + i * 2.3))) * growth;
            Vec3 before = floor;
            for (int j = 1; j <= 4; j++) {
                double bend = angle + .42 * Math.sin(seed + i * 9.7 + j * 3.9);
                Vec3 next = ArcaneMesh.radial(floor, u, v, length * j / 4, Mth.lerp(j / 5.0, angle, bend));
                double width = .075 * (1 - j / 5.0);
                glow.line(before, next, normal, width * 2.4, GOLD, alpha * .32F);
                glow.line(before, next, normal, width, WHITE, alpha * .9F);
                before = next;
            }
        }
    }

    // ------------------------------------------------------------------ level 20

    static final class Dance {
        final long sequence;
        final int charges, end, born;

        Dance(long sequence, int charges, int end, int born) {
            this.sequence = sequence;
            this.charges = charges;
            this.end = end;
            this.born = born;
        }

        void render(ArcaneMesh solid, ArcaneMesh glow, Vec3 feet, float now) {
            float age = now - born;
            float grow = ProceduralPlayerPose.outCubic((age + 1) / 9);
            float alpha = grow * Mth.clamp((end - now) / 10, 0, 1);
            for (int i = 0; i < charges; i++) {
                double angle = i * Math.PI / 2 + age * .135;
                Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 along = new Vec3(-out.z, 0, out.x);
                Vec3 grip = feet.add(out.scale(.35 + .33 * grow)).add(0, .86 + .10 * Math.sin(age * .16 + i * 1.7), 0);
                // Points outward, slightly raised and leaning into the turn.
                Vec3 axis = out.add(along.scale(.30)).add(0, .22, 0).normalize();
                SteelArmory.draw(solid, glow, Model.LONGSWORD, grip, axis, UP, .82, alpha, .75F);
                Vec3 tip = grip.add(axis.scale(Model.LONGSWORD.length * .82));
                for (int j = 0; j < 5; j++) {
                    glow.line(turn(feet, tip, -j * .085), turn(feet, tip, -(j + 1) * .085), UP, .05 * (1 - j / 5.0), SILVER, alpha * .5F * (1 - j / 5F));
                }
            }
        }

        private static Vec3 turn(Vec3 center, Vec3 point, double angle) {
            double x = point.x - center.x, z = point.z - center.z, c = Math.cos(angle), s = Math.sin(angle);
            return new Vec3(center.x + x * c - z * s, point.y, center.z + x * s + z * c);
        }
    }

    /** The sword that stopped a hit breaks on the side the hit came from. */
    record Shatter(int player, Vec3 side, int start) {
        static final int LIFE = 14;

        void render(ArcaneMesh solid, ArcaneMesh glow, Vec3 feet, float age) {
            float t = age / LIFE;
            if (t >= 1) { return; }
            Vec3 cross = new Vec3(-side.z, 0, side.x);
            Vec3 center = feet.add(side.scale(1.05)).add(0, 1.15, 0);
            shards(solid, center, cross, side, ProceduralPlayerPose.outCubic(t), 1 - t * t, 9);
            burst(glow, center, side.scale(-1), t, 1.2, 12);
            glow.ring(center, cross, UP, .25 + 1.1 * ProceduralPlayerPose.outCubic(t), 0, 24, .06 * (1 - t), WHITE, 1 - t);
        }
    }

    static void shards(ArcaneMesh solid, Vec3 center, Vec3 along, Vec3 out, double spread, float alpha, int count) {
        for (int i = 0; i < count; i++) {
            double place = (i - (count - 1) * .5) / count;
            Vec3 at = center.add(along.scale(place * (1.3 + 1.5 * spread))).add(out.scale(spread * (.35 + .3 * (i % 3))))
                    .add(0, spread * (.5 * Math.sin(i * 2.2) - .35 * spread), 0);
            shard(solid, at, i * 1.3 + spread * 5, .085 + .035 * (i % 3), alpha);
        }
    }

    /** One flat splinter of a broken blade. */
    static void shard(ArcaneMesh solid, Vec3 at, double turn, double size, float alpha) {
        Vec3 x = new Vec3(Math.cos(turn), .4 * Math.sin(turn * 1.7), Math.sin(turn)).normalize();
        Vec3 y = roll(x, turn * .8);
        Vec3 z = x.cross(y).scale(size * .16);
        Vec3 a = at.subtract(y.scale(size * 1.5)), b = at.add(x.scale(size * .62)), c = at.add(y.scale(size * 1.9)), d = at.subtract(x.scale(size * .5));
        for (int side = -1; side <= 1; side += 2) {
            Vec3 ridge = at.add(z.scale(side));
            SteelArmory.face(solid, a, b, ridge, ridge, SteelArmory.STEEL, 1.1, alpha);
            SteelArmory.face(solid, b, c, ridge, ridge, SteelArmory.STEEL, 1, alpha);
            SteelArmory.face(solid, c, d, ridge, ridge, SteelArmory.SHADE, 1.3, alpha);
            SteelArmory.face(solid, d, a, ridge, ridge, SteelArmory.SHADE, 1.2, alpha);
        }
    }

    // ------------------------------------------------------------------ level 35

    record Guillotine(SteelCue cue, int start) {
        int fall() { return cue.a() + cue.b() + 1; }

        void render(ArcaneMesh solid, ArcaneMesh glow, float age) {
            Vec3 ground = cue.point().add(0, .02, 0);
            double height = SteelSpells.GUILLOTINE_HEIGHT;
            double rise = ProceduralPlayerPose.outCubic(age / Math.max(1, cue.a() - 1));
            float time = age - cue.a() - 1;
            double progress = Mth.clamp(time / Math.max(1, cue.b()), 0, 1);
            float after = age - fall();
            float alpha = 1 - ProceduralPlayerPose.inOutSine((after - 8) / 13);
            double drop = (height - 3.2) * (1 - progress * progress);
            SteelArmory.guillotine(solid, glow, ground, cue.other(), height, rise, drop, alpha, age);
            Vec3 z = cue.other().multiply(1, 0, 1).normalize(), x = UP.cross(z);
            if (after < 0) {
                // Warns about the real radius of the hit while the blade is up.
                float warn = (float) (rise * (.35 + .25 * Math.sin(age * .7)));
                glow.ring(ground.add(0, .04, 0), EAST, new Vec3(0, 0, 1), SteelSpells.GUILLOTINE_RADIUS, 0, 40, .07, GOLD, warn);
                if (time > 0) {
                    for (int i = -3; i <= 3; i++) {
                        Vec3 edge = ground.add(x.scale(i * .5)).add(0, drop + 3, 0);
                        glow.line(edge, edge.add(0, 2.2 * progress, 0), z, .05, SILVER, (float) (.5 * progress));
                    }
                }
            } else {
                float t = Mth.clamp(after / 13, 0, 1);
                double wide = SteelSpells.GUILLOTINE_RADIUS * ProceduralPlayerPose.outCubic(t);
                for (int i = 0; i < 2; i++) {
                    glow.ring(ground.add(0, .05 + i * .10, 0), EAST, new Vec3(0, 0, 1), wide * (1 - i * .22), 0, 40, .22 * (1 - t), i == 0 ? GOLD : WHITE, 1 - t);
                }
                burst(glow, ground.add(0, .1, 0), UP.scale(-1), t, 2.8, 20);
                cracks(glow, ground.add(0, .03, 0), UP, 2.2 * ProceduralPlayerPose.outCubic(after / 4), alpha * .8F, cue.point().x + 2);
                // Light left by the cut, along the blade.
                Vec3 end = x.scale(1.7);
                glow.line(ground.subtract(end).add(0, .1, 0), ground.add(end).add(0, .1, 0), z, .9 * (1 - t), WHITE, 1 - t);
            }
        }
    }

    // ------------------------------------------------------------------ level 50

    static final class Storm {
        private final long sequence;
        private final Map<Integer, Guided> blades = new HashMap<>();
        private int start = tick, closed;
        private boolean open;

        private Storm(long sequence) {
            this.sequence = sequence;
            closed = tick;
        }

        private static final class Guided {
            Vec3 point, velocity, error = Vec3.ZERO;
            int updated, born;
            boolean struck;

            Vec3 at(float now) {
                float age = now - updated;
                Vec3 position = struck ? point : point.add(velocity.scale(Mth.clamp(age, 0, 3)));
                return position.add(error.scale(1 - Mth.clamp(age / 2, 0, 1)));
            }
        }

        private void accept(SteelCue.Blade cue) {
            var blade = blades.get(cue.index());
            if (blade == null) {
                blade = new Guided();
                blade.born = tick;
                blades.put(cue.index(), blade);
            } else {
                // The difference with what was on screen is absorbed over two ticks instead of jumping, except through portals.
                Vec3 error = blade.at(tick).subtract(cue.point());
                blade.error = error.lengthSqr() > 16 || cue.struck() ? Vec3.ZERO : error;
            }
            blade.point = cue.point();
            blade.velocity = cue.velocity();
            blade.struck = cue.struck();
            blade.updated = tick;
        }

        private boolean finished() {
            blades.values().removeIf(blade -> tick - blade.updated > (blade.struck ? 8 : 4));
            if (open && tick - start > BladeStorm.CHANNEL_TICKS + 10) { open = false; closed = tick; }
            return !open && tick - closed > 10 && blades.isEmpty();
        }

        private void render(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, float now, float partial) {
            if (player != null) { fan(solid, glow, player, now, partial); }
            for (var blade : blades.values()) {
                Vec3 axis = blade.velocity.normalize();
                Vec3 at = blade.at(now);
                float age = now - blade.updated;
                float fade = blade.struck ? 1 - Mth.clamp(age / 7, 0, 1) : 1 - Mth.clamp((age - 2.4F) / 1.6F, 0, 1);
                SteelArmory.drawAtTip(solid, glow, Model.LONGSWORD, at.add(axis.scale(blade.struck ? .3 : .1)), axis, roll(axis, blade.born), .78, fade, 0);
                if (blade.struck) {
                    if (age < 7) { burst(glow, at, axis, age / 7, .6, 7); }
                } else {
                    Vec3 grip = at.subtract(axis.scale(1.15));
                    Vec3 tail = grip.subtract(axis.scale(Math.min(2.4, .4 + (now - blade.born) * 1.1)));
                    glow.cross(grip, tail, .065, SILVER, .34F * fade);
                    glow.cross(grip, tail, .018, WHITE, .75F * fade);
                }
            }
        }

        /** Swords waiting their turn; each place grows a new one after firing. */
        private void fan(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, float now, float partial) {
            float age = now - start;
            float presence = open ? 1 : 1 - Mth.clamp((now - closed) / 8, 0, 1);
            if (presence <= .01F) { return; }
            Vec3 eye = player.getEyePosition(partial);
            float yaw = player.getViewYRot(partial);
            Vec3 look = player.getViewVector(partial);
            Vec3 focus = eye.add(look.scale(18));
            int fired = Mth.clamp((int) (age / BladeStorm.INTERVAL), 0, BladeStorm.CHANNEL_TICKS / BladeStorm.INTERVAL);
            for (int slot = 0; slot < BladeStorm.FAN; slot++) {
                float ready = age + 3 - slot * .4F;
                for (int shot = fired - 1; shot >= Math.max(0, fired - BladeStorm.FAN); shot--) {
                    if (BladeStorm.fanSlot(shot) == slot) { ready = age - (shot + 1) * BladeStorm.INTERVAL - 4; break; }
                }
                float grow = ProceduralPlayerPose.outCubic(ready / 8);
                if (grow <= .01F) { continue; }
                Vec3 place = BladeStorm.fanPoint(eye, yaw, slot).add(0, .04 * Math.sin(age * .22 + slot), 0);
                Vec3 axis = focus.subtract(place).normalize();
                // Draws back a little right before leaving.
                Vec3 grip = place.subtract(axis.scale(.70 + .25 * (1 - grow)));
                SteelArmory.draw(solid, glow, Model.LONGSWORD, grip, axis, roll(axis, slot), .78 * (.55 + .45 * grow), grow * presence, .6F * grow);
                glow.glowDisc(grip, roll(axis, 0), axis.cross(roll(axis, 0)), .15, GOLD, .30F * (1 - grow) * presence);
            }
        }
    }

    // ------------------------------------------------------------------ level 65

    static final class Crown {
        private final int end;
        final int[] thrown = new int[RoyalArsenal.CROWN];

        Crown(int end) {
            this.end = end;
            java.util.Arrays.fill(thrown, -1000);
        }

        void render(ArcaneMesh solid, ArcaneMesh glow, Vec3 feet, float yaw, float now) {
            float age = now - (end - RoyalArsenal.DURATION);
            float leave = Mth.clamp((end - now) / 12, 0, 1);
            Vec3 back = Vec3.directionFromRotation(0, yaw);
            for (int slot = 0; slot < RoyalArsenal.CROWN; slot++) {
                float grow = ProceduralPlayerPose.outCubic(Math.min((age - slot * .5F) / 9, (now - thrown[slot] - 5) / 11));
                float alpha = grow * leave;
                if (alpha <= .01F) { continue; }
                Vec3 out = RoyalArsenal.crownDirection(yaw, slot);
                Vec3 grip = RoyalArsenal.crownPoint(feet, yaw, slot).subtract(out.scale(.55 * (1 - grow)))
                        .add(out.scale(.05 * Math.sin(age * .11 + slot * .9)));
                var model = CROWN[slot];
                SteelArmory.draw(solid, glow, model, grip, out.subtract(back.scale(.16)), back, crownScale(model), alpha, .8F);
            }
            // Thin golden arch that ties the crown together.
            Vec3 before = null;
            for (int i = 0; i <= 24; i++) {
                double slot = i * (RoyalArsenal.CROWN - 1) / 24.0, angle = Math.PI * slot / (RoyalArsenal.CROWN - 1);
                Vec3 out = new Vec3(-back.z * Math.cos(angle), Math.sin(angle), back.x * Math.cos(angle));
                Vec3 point = feet.add(0, 1.15, 0).subtract(back.scale(.64)).add(out.scale(.98));
                if (before != null) { glow.line(before, point, back, .03, GOLD, .55F * leave * ProceduralPlayerPose.outCubic(age / 10)); }
                before = point;
            }
        }
    }

    static double crownScale(Model model) { return 1.32 / model.length; }

    record Thrown(SteelCue cue, int start) {
        Vec3 goal(float partial) {
            Entity target = world == null ? null : world.getEntity(cue.c());
            // Someone who teleports away must not drag the weapon across the map.
            Vec3 now = target == null ? cue.other() : target.getPosition(partial).add(0, target.getBbHeight() * .5, 0);
            return now.distanceToSqr(cue.other()) > 64 ? cue.other() : now;
        }

        void render(ArcaneMesh solid, ArcaneMesh glow, float age, float partial) {
            float t = Mth.clamp(age / (cue.b() + 1), 0, 1);
            Vec3 goal = goal(partial), from = cue.point();
            Vec3 ahead = goal.subtract(from).normalize();
            Vec3 rest = from.subtract(goal).multiply(1, 0, 1).normalize();
            Vec3 lift = new Vec3(0, 1, 0).add(rest.scale(.25)).add(side(ahead).scale(((cue.a() * 7) % 5 - 2) * .45)).normalize();
            Vec3 bend = from.add(lift.scale(1.05)).add(ahead.scale(.35));
            // Slow while it detaches and aligns, then accelerates into the target.
            double s = .12 * t + .88 * t * t * t;
            Vec3 at = curve(from, bend, goal, s);
            Vec3 tangent = curve(from, bend, goal, Math.min(1, s + .02)).subtract(curve(from, bend, goal, Math.max(0, s - .02))).normalize();
            Vec3 axis = lift.lerp(tangent.lerp(ahead, .35), ProceduralPlayerPose.inOutSine(t / .42F)).normalize();
            var model = CROWN[cue.a()];
            double scale = crownScale(model);
            Vec3 grip = at.subtract(axis.scale(model.length * scale * t));
            SteelArmory.draw(solid, glow, model, grip, axis, roll(axis, cue.a() + t * 2), scale, 1, 1);
            Vec3 before = grip;
            for (int i = 1; i <= 5 && t > .3; i++) {
                Vec3 next = curve(from, bend, goal, Math.max(0, s - i * .06)).subtract(axis.scale(model.length * scale * t));
                glow.cross(before, next, .07 * (1 - i / 6.0), GOLD, .42F * (1 - i / 6F));
                before = next;
            }
        }

        private static Vec3 side(Vec3 ahead) {
            Vec3 side = ahead.cross(UP);
            return side.lengthSqr() < 1.0E-4 ? EAST : side.normalize();
        }

        private static Vec3 curve(Vec3 a, Vec3 b, Vec3 c, double t) { return a.lerp(b, t).lerp(b.lerp(c, t), t); }
    }

    // ------------------------------------------------------------------ level 80

    record Slash(SteelCue cue, int start) {
        static final int LIFE = 40;
        private static final double[] BANDS = {0, .14, .30, .58, 1};
        private static final int[] TINTS = {WHITE, WHITE, SILVER, GOLD, GOLD};
        private static final float[] INKS = {1, .92F, .66F, .46F, 0};

        void render(ArcaneMesh solid, ArcaneMesh glow, float age) {
            Vec3 forward = cue.other().normalize();
            Vec3 right = forward.cross(UP);
            right = right.lengthSqr() < 1.0E-4 ? EAST : right.normalize();
            Vec3 up = right.cross(forward);
            // Slightly under the eyes: seen exactly from its own plane the cut would have no surface.
            Vec3 origin = cue.point().subtract(up.scale(.26));
            double length = Math.min(cue.b() / 100.0, SteelSpells.HORIZON_RANGE);
            double reach = Math.min(length, SteelSpells.horizonReach(age - 1));
            double arrival = 1 + length * (SteelSpells.HORIZON_TICKS - 1) / SteelSpells.HORIZON_RANGE;
            float gone = Mth.clamp((float) (age - arrival) / 5, 0, 1);
            if (age > .6F && gone < 1) {
                // It opens as it leaves, so the first instants do not blind the caster in first person.
                float open = Mth.clamp((float) reach / 7, .12F, 1);
                crescent(glow, origin.add(forward.scale(reach)), forward, right, up, Mth.clamp(age / 2.5F, 0, 1), open, (1 - gone) * (.45F + .55F * open));
            }
            if (age < 5) {
                float draw = ProceduralPlayerPose.outCubic(age / 2) * (1 - Mth.clamp((age - 2) / 3, 0, 1));
                line(glow, origin.add(forward.scale(1.1)), right, up, 2.6 * draw, .030, draw);
            }
            // Horizon left behind by the cut. It closes from both ends toward the middle.
            float closing = Mth.clamp((float) (age - arrival) / 14, 0, 1);
            if (age > 2 && closing < 1) {
                double half = 6.2 * Math.min(1, age / 6) * (1 - ProceduralPlayerPose.inOutSine(closing));
                line(glow, origin.add(forward.scale(reach + .2)), right, up, half, .075, 1 - closing * .5F);
            }
            for (int i = 0; i < 20; i++) {
                double place = 1.8 + i * 1.18;
                double passed = age - 1 - place * (SteelSpells.HORIZON_TICKS - 1) / SteelSpells.HORIZON_RANGE;
                if (place > length || passed < 0) { continue; }
                float fade = 1 - ProceduralPlayerPose.inOutSine((float) (passed - 6) / 13);
                if (fade <= .01F) { continue; }
                double across = 3.3 * Math.sin(i * 2.4 + .6);
                // Suspended for a moment, then they let go.
                double fall = .012 * Mth.square(Math.max(0, passed - 7));
                Vec3 at = origin.add(forward.scale(place)).add(right.scale(across)).add(up.scale(.35 * Math.sin(i * 1.9))).add(0, -fall, 0);
                shard(solid, at, i * 1.7 + passed * .05, .16 + .05 * (i % 3), fade);
            }
        }

        private static void line(ArcaneMesh glow, Vec3 center, Vec3 right, Vec3 up, double half, double width, float alpha) {
            Vec3 a = center.subtract(right.scale(half)), b = center.add(right.scale(half));
            for (int i = 0; i < 2; i++) {
                Vec3 edge = i == 0 ? a : b;
                Vec3 high = up.scale(width * 1.8), low = up.scale(width * .5);
                glow.gradient(center.subtract(high), center.add(high), edge, edge, SILVER, .55F * alpha, SILVER, 0);
                glow.gradient(center.subtract(low), center.add(low), edge, edge, WHITE, alpha, WHITE, .2F * alpha);
            }
        }

        private static void crescent(ArcaneMesh glow, Vec3 front, Vec3 forward, Vec3 right, Vec3 up, float grow, float open, float alpha) {
            int parts = 28;
            double span = SteelSpells.HORIZON_WIDTH * grow;
            for (int i = 0; i < parts; i++) {
                double s = -1 + 2.0 * i / parts, e = -1 + 2.0 * (i + 1) / parts;
                double b0 = Math.sqrt(1 - s * s), b1 = Math.sqrt(Math.max(0, 1 - e * e));
                Vec3 p = front.add(right.scale(s * span)).subtract(forward.scale(2.5 * (1 - b0)));
                Vec3 q = front.add(right.scale(e * span)).subtract(forward.scale(2.5 * (1 - b1)));
                // White core, silver edge and golden rim, side by side so they never fight for the same depth.
                bands(glow, p, q, forward.scale(-1), 1.85 * open * b0, 1.85 * open * b1, alpha);
                // Upright body so the cut also reads from behind, where the caster stands.
                bands(glow, p, q, up, .62 * open * b0, .62 * open * b1, alpha);
                bands(glow, p, q, up.scale(-1), .62 * open * b0, .62 * open * b1, alpha);
            }
        }

        private static void bands(ArcaneMesh glow, Vec3 p, Vec3 q, Vec3 way, double wide0, double wide1, float alpha) {
            for (int i = 0; i + 1 < BANDS.length; i++) {
                double in = BANDS[i], out = BANDS[i + 1];
                glow.gradient(p.add(way.scale(wide0 * in)), q.add(way.scale(wide1 * in)), q.add(way.scale(wide1 * out)), p.add(way.scale(wide0 * out)),
                        TINTS[i], INKS[i] * alpha, TINTS[i + 1], INKS[i + 1] * alpha);
            }
        }
    }
}
