package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ContinentalFault;
import com.arcanegrimoires.magic.GraniteSkin;
import com.arcanegrimoires.magic.Pillars;
import com.arcanegrimoires.magic.SeismicLeap;
import com.arcanegrimoires.magic.StoneHammer;
import com.arcanegrimoires.magic.TectonicPrison;
import com.arcanegrimoires.net.ArcaneVisuals.SpellCue;
import com.arcanegrimoires.net.StoneCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything the reworked Roca Primordial draws, driven by {@link StoneCue}. Pieces are built from the local rock. */
final class StoneView {
    private static final int AMBER = 0xFFD27A, OCHRE = 0xC89145, VENOM = 0xA8E05A;
    private static final int LIMIT = 96, SPIKE_LIFE = 34, BURST_LIFE = 26, ECHO_LIFE = 14, ROCK_LIFT = 6, HAMMER_REST = 12, HAMMER_CRUMBLE = 9,
            WAVE_LIFE = SeismicLeap.STEPS + 9, QUAKE_SETTLE = 11, SKIN_FALL = 16, SKIN_HIT = 7, CAGE_OPEN = 16,
            RIFT_SCAR = 24;

    private record Key(int player, long id) {}
    private record Pillar(Vec3 foot, BlockState stone, int height, int end, List<BlockState> layers, StoneProp prop) {
        int start() { return end - Pillars.LIFE; }
        boolean covers(BlockPos pos) {
            BlockPos base = BlockPos.containing(foot);
            return pos.getX() == base.getX() && pos.getZ() == base.getZ() && pos.getY() >= base.getY() && pos.getY() < base.getY() + height;
        }
    }
    private record Spike(Vec3 foot, Vec3 heading, StoneProp prop, int seed, int start) {}
    private record Burst(Vec3 foot, BlockState stone, int height, List<BlockState> layers, StoneProp prop, boolean strong, int start) {}
    private record Echo(Vec3 center, double radius, int start) {}

    /** The ring of raised ground. Every sector wears the blocks it is rolling over. */
    private record Wave(Vec3 center, double[][] ground, StoneProp[] props, BlockState[] worn, List<Clod> clods, int start) {}
    /** A stone the wave leaves behind it. */
    private record Clod(Vec3 at, BlockState stone, int step, int seed) {}
    private record Slab(Vec3 at, StoneProp prop, float yaw, float size, int delay) {}
    private static final class Quake {
        final Vec3 center;
        final List<Slab> slabs = new ArrayList<>();
        final List<List<Vec3>> fissures = new ArrayList<>();
        final int start = tick;
        int end, jolt = tick;

        Quake(Vec3 center) { this.center = center; }
    }

    /** Granite plates on a player's body. {@link GraniteLayer} draws them limb by limb. */
    static final class Skin {
        private final long id;
        private final StoneProp prop = new StoneProp(StoneProp.Shape.ARMOR, 0xFFFFFFFF);
        private final int born = tick;
        private int end, hit = tick, fell = -1;

        private Skin(long id, boolean fresh) {
            this.id = id;
            prop.play(fresh ? "assemble" : "worn", !fresh, 0);
        }

        void render(PoseStack stack, MultiBufferSource buffers, String joint, float time, int light) {
            prop.joint = joint;
            prop.render(stack, buffers, time, light);
        }
    }

    /** The box of ground around the prisoners. */
    private static final class Cage {
        final long id;
        final Vec3 center;
        final double width, height;
        final StoneProp prop;
        int phase, changed = tick, seen = tick;

        Cage(long id, Vec3 center, double width, double height, StoneProp prop) {
            this.id = id;
            this.center = center;
            this.width = width;
            this.height = height;
            this.prop = prop;
        }
    }

    /** What a pillar gave: it runs along the ground until it reaches the cage. */
    private record Vein(List<Vec3> path, int start, int life) {}

    /** The cracks of one Falla Continental share the clock of whoever opened it. */
    static final class Rift {
        final long fault;
        final List<Gap> gaps = new ArrayList<>();
        int start;

        Rift(long fault, int start) {
            this.fault = fault;
            this.start = start;
        }
    }

    /** One step of a crack: when it opens, when its walls meet, and the two torn edges that stand along it. */
    static final class Gap {
        final Vec3 at, heading;
        final double half;
        final List<BlockState> layers;
        final BlockPos under;
        final int open;
        final StoneProp[] lips;
        /** Ticks since its fault began. */
        int shut;

        Gap(Vec3 at, Vec3 heading, double half, int open, int shut, boolean lipped) {
            this.at = at;
            this.heading = heading;
            this.half = half;
            this.open = open;
            this.shut = shut;
            under = BlockPos.containing(at.x, at.y - .5, at.z);
            layers = Pillars.column(Minecraft.getInstance().level, under, ContinentalFault.DEPTH);
            lips = lipped ? new StoneProp[]{StoneProp.ground(StoneProp.Shape.LIP, layers, under), StoneProp.ground(StoneProp.Shape.LIP, layers, under)} : null;
        }

        Vec3 left() { return new Vec3(heading.z, 0, -heading.x); }
    }

    /** A pillar out of the ground, in the hands of a colossus or in the air. */
    static final class Loose {
        private final StoneProp prop;
        private final int height;
        /** How far the pillar was turned about itself where it stood. */
        private final float yaw;
        /** Where it stood, until whoever pulled it out is seen holding it. */
        private Vec3 foot;
        private Vec3 from, to;
        private int seen = tick;
        private float twist = Float.NaN;

        private Loose(StoneProp prop, int height, float yaw) {
            this.prop = prop;
            this.height = height;
            this.yaw = yaw;
        }

        /** Standing on the current origin, as it stood on the ground before a body with this heading took it. */
        void held(PoseStack stack, MultiBufferSource buffers, float bodyYaw, float time, int light) {
            seen = tick;
            foot = null;
            if (Float.isNaN(twist)) { twist = yaw + (bodyYaw - 180) * Mth.DEG_TO_RAD; }
            draw(stack, buffers, time, light);
        }

        private void draw(PoseStack stack, MultiBufferSource buffers, float time, int light) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotation(Float.isNaN(twist) ? 0 : twist));
            stack.scale(1, height / (float) Pillars.HEIGHT, 1);
            prop.crack = 0;
            prop.heat = (float) (.8 + .2 * Math.sin(time * .4));
            prop.play("rise", false, 0).render(stack, buffers, time, light);
            stack.popPose();
        }
    }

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
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final Map<Long, Quake> QUAKES = new LinkedHashMap<>();
    private static final Map<Integer, Skin> SKINS = new HashMap<>();
    private static final Map<Integer, Cage> CAGES = new HashMap<>();
    private static final List<Vein> VEINS = new ArrayList<>();
    private static final Map<Long, Loose> LOOSE = new LinkedHashMap<>();
    private static final Map<Key, Rift> RIFTS = new LinkedHashMap<>();
    /** The main crack of each fault, as a scene. */
    private static final Map<Key, FaultCinema> FAULTS = new LinkedHashMap<>();
    private static int tick;

    private StoneView() {}

    static void register() {
        // The pillar's body is an unseen barrier, so its cube must not be outlined around the model.
        WorldRenderEvents.BLOCK_OUTLINE.register((context, outline) -> !outline.blockState().is(Blocks.BARRIER)
                || PILLARS.values().stream().noneMatch(pillar -> pillar.covers(outline.blockPos()))
                && CAGES.values().stream().noneMatch(cage -> Vec3.atCenterOf(outline.blockPos()).distanceToSqr(cage.center) < 36));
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
                PILLARS.put(cue.id(), new Pillar(cue.point(), cue.stone(), cue.a(), tick + cue.b(), layers,
                        known != null ? known.prop : StoneProp.ground(StoneProp.Shape.PILLAR, layers, BlockPos.containing(cue.point()))));
            }
            case SHATTER -> {
                var broken = PILLARS.remove(cue.id());
                if (cue.b() == 2) {
                    if (broken != null) {
                        var loose = new Loose(broken.prop, broken.height, turn(broken.foot));
                        loose.foot = broken.foot;
                        LOOSE.put(cue.id(), loose);
                    }
                    add(BURSTS, new Burst(cue.point(), cue.stone(), 1, broken != null ? broken.layers : List.of(cue.stone()), null, true, tick));
                    return;
                }
                LOOSE.remove(cue.id());
                add(BURSTS, new Burst(cue.point(), cue.stone(), Mth.clamp(cue.a(), 1, Pillars.HEIGHT),
                        broken != null ? broken.layers : List.of(cue.stone()), broken != null ? broken.prop : null, cue.b() == 1, tick));
            }
            case SPIKE -> add(SPIKES, new Spike(cue.point(), cue.other(),
                    new StoneProp(StoneProp.Shape.SPIKE, StoneProp.tint(cue.stone())).play("erupt", false, 0), cue.a() * 31 + (int) cue.id(), tick));
            case ECHO -> add(ECHOES, new Echo(cue.point(), Mth.clamp(cue.other().x, 0, 16), tick));
            case WAVE -> {
                var level = Minecraft.getInstance().level;
                if (WAVES.size() < 8) { add(WAVES, raise(level, cue.point())); }
            }
            case QUAKE -> {
                if (cue.a() < 0 || cue.a() > SeismicLeap.QUAKE_TICKS || cue.a() == 0 && !QUAKES.containsKey(cue.id()) || QUAKES.size() > 24) { return; }
                var quake = QUAKES.computeIfAbsent(cue.id(), id -> breakGround(cue.point(), Mth.clamp(cue.other().x, 1, 8)));
                quake.end = tick + cue.a();
                quake.jolt = tick;
            }
            case SKIN -> {
                var skin = SKINS.get(cue.player());
                if (cue.a() < 0 || cue.a() > GraniteSkin.DURATION || cue.a() == 0 && (skin == null || skin.id != cue.id())) { return; }
                if (cue.a() == 0) {
                    if (skin.fell < 0) { skin.fell = tick; }
                    skin.prop.play("crumble", false, 0);
                    return;
                }
                if (skin == null || skin.id != cue.id()) {
                    skin = new Skin(cue.id(), cue.a() > GraniteSkin.DURATION - 10);
                    SKINS.put(cue.player(), skin);
                }
                skin.end = tick + cue.a();
                skin.prop.wear = Mth.clamp((int) cue.other().x, 0, 2);
                if (cue.b() == 1 && skin.fell < 0 && tick - skin.hit >= SKIN_HIT && tick - skin.born > 22) {
                    skin.hit = tick;
                    skin.prop.replay("hit");
                }
            }
            case CAGE -> cage(cue);
            case VEIN -> {
                if (cue.a() > 0 && cue.a() <= TectonicPrison.DRAINING && cue.point().distanceToSqr(cue.other()) < 256) {
                    add(VEINS, new Vein(vein(cue.point(), cue.other()), tick, cue.a()));
                }
            }
            case LANCE -> {
                var lance = loose(cue.id(), cue.point());
                lance.from = cue.point();
                lance.to = cue.other();
                lance.seen = tick;
            }
            case RIFT -> rift(cue);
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

    /** A pillar that was already out of the ground when it came into view wears whatever is below. */
    static Loose loose(long id, Vec3 near) {
        return LOOSE.computeIfAbsent(id, key -> {
            BlockPos ground = BlockPos.containing(near).below();
            return new Loose(StoneProp.ground(StoneProp.Shape.PILLAR, Pillars.column(Minecraft.getInstance().level, ground, Pillars.HEIGHT), ground.above()),
                    Pillars.HEIGHT, 0);
        });
    }

    private static float turn(Vec3 foot) { return (float) (noise((int) (foot.x * 13 + foot.z * 29)) * Math.PI * 2); }

    private static void cage(StoneCue cue) {
        double width = cue.other().x, height = cue.other().y;
        if (cue.a() < TectonicPrison.CLOSE || cue.a() > TectonicPrison.OPEN || width < 3 || width > 7 || height < 2 || height > 8) { return; }
        var cage = CAGES.get(cue.player());
        if (cage == null || cage.id != cue.id()) {
            if (cue.a() == TectonicPrison.OPEN) { return; }
            BlockPos ground = BlockPos.containing(cue.point()).below();
            var prop = StoneProp.ground(StoneProp.Shape.CAGE, Pillars.column(Minecraft.getInstance().level, ground, 2), ground.above());
            cage = new Cage(cue.id(), cue.point(), width, height, prop);
            cage.phase = cue.a();
            CAGES.put(cue.player(), cage);
        }
        cage.seen = tick;
        if (cage.phase != cue.a()) {
            cage.phase = cue.a();
            cage.changed = tick;
        }
        if (cue.a() == TectonicPrison.OPEN && cue.other().z > 0) {
            var layers = Pillars.column(Minecraft.getInstance().level, BlockPos.containing(cue.point()).below(), 2);
            for (int i = 0; i < (width > 3 ? 3 : 2); i++) { add(BURSTS, new Burst(cue.point(), cue.stone(), (int) Math.min(3, height), layers, null, true, tick)); }
            add(ECHOES, new Echo(cue.point(), width * .5 + 2.5, tick));
            CAGES.remove(cue.player());
        }
    }

    private static void rift(StoneCue cue) {
        var key = new Key(cue.player(), cue.id());
        long fault = cue.id() / 16;
        int start = tick;
        for (var known : RIFTS.entrySet()) {
            var rift = known.getValue();
            if (known.getKey().player != cue.player() || rift.fault != fault) { continue; }
            if (cue.a() == -2 && Math.abs(tick - cue.b() - rift.start) > 1) { rift.start = tick - cue.b(); }
            if (cue.a() == -1) {
                rift.gaps.removeIf(gap -> gap.open > tick - rift.start);
                for (var gap : rift.gaps) { gap.shut = Math.min(gap.shut, tick - rift.start + ContinentalFault.JAWS); }
            }
            start = rift.start;
        }
        if (cue.a() < 0) { return; }
        double half = cue.other().y;
        Vec3 heading = cue.other().multiply(1, 0, 1);
        if (cue.a() > 80 || cue.b() <= cue.a() || cue.b() > 200 || half < .2 || half > 3 || heading.lengthSqr() < .5) { return; }
        if (!RIFTS.containsKey(key) && RIFTS.size() > 32) { return; }
        int since = start;
        var rift = RIFTS.computeIfAbsent(key, id -> new Rift(fault, since));
        var gaps = rift.gaps;
        if (gaps.size() > ContinentalFault.LONGEST) { return; }
        int now = tick - start;
        gaps.add(new Gap(cue.point(), heading.normalize(), half, now + cue.a(), now + cue.b(), gaps.size() % 2 == 1));
        if (cue.id() % 16 == 0) { FAULTS.computeIfAbsent(key, id -> new FaultCinema(cue.player(), rift)); }
    }

    static java.util.Collection<FaultCinema> faults() { return FAULTS.values(); }

    static FaultCinema fault(int player) {
        FaultCinema latest = null;
        for (var fault : FAULTS.values()) { if (fault.caster() == player) { latest = fault; } }
        return latest;
    }

    private static List<Vec3> vein(Vec3 from, Vec3 to) {
        var level = Minecraft.getInstance().level;
        var path = new ArrayList<Vec3>();
        Vec3 way = to.subtract(from).multiply(1, 0, 1), side = way.lengthSqr() < .01 ? Vec3.ZERO : new Vec3(-way.z, 0, way.x).normalize();
        for (int i = 0; i <= 9; i++) {
            Vec3 at = from.add(way.scale(i / 9.0)).add(side.scale(i % 9 == 0 ? 0 : (noise((int) (from.x * 7 + i * 13)) - .5) * .8));
            double y = SeismicLeap.surface(level, at.x, from.y, at.z);
            path.add(new Vec3(at.x, (Double.isNaN(y) ? from.y : y) + .06, at.z));
        }
        return path;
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

    static Skin skin(int player) { return SKINS.get(player); }

    static float time(float partial) { return tick + partial; }

    static boolean visible() {
        return !(PILLARS.isEmpty() && ROCKS.isEmpty() && HAMMERS.isEmpty() && SPIKES.isEmpty() && BURSTS.isEmpty() && ECHOES.isEmpty()
                && WAVES.isEmpty() && QUAKES.isEmpty() && CAGES.isEmpty() && VEINS.isEmpty() && LOOSE.isEmpty() && RIFTS.isEmpty());
    }

    static void clear() {
        PILLARS.clear();
        ROCKS.clear();
        HAMMERS.clear();
        SPIKES.clear();
        BURSTS.clear();
        ECHOES.clear();
        WAVES.clear();
        QUAKES.clear();
        SKINS.clear();
        CAGES.clear();
        VEINS.clear();
        LOOSE.clear();
        RIFTS.clear();
        FAULTS.clear();
    }

    static void update(ClientLevel level, int now) {
        tick = now;
        PILLARS.values().removeIf(pillar -> tick > pillar.end + 4);
        ROCKS.values().removeIf(rock -> tick - rock.updated > (rock.lifting ? ROCK_LIFT + 4 : 2));
        SPIKES.removeIf(spike -> tick - spike.start >= SPIKE_LIFE);
        BURSTS.removeIf(burst -> tick - burst.start >= BURST_LIFE);
        ECHOES.removeIf(echo -> tick - echo.start >= ECHO_LIFE);
        // A cue that never came, because the wearer went out of range, must not leave the plates on.
        SKINS.values().removeIf(skin -> skin.fell >= 0 ? tick - skin.fell >= SKIN_FALL : tick > skin.end + 20);
        CAGES.values().removeIf(cage -> cage.phase == TectonicPrison.OPEN ? tick - cage.changed >= CAGE_OPEN : tick - cage.seen > 45);
        VEINS.removeIf(vein -> tick - vein.start >= vein.life);
        // In the air every tick brings a cue; in someone's hands, every frame.
        LOOSE.values().removeIf(loose -> tick - loose.seen > (loose.to == null ? 200 : 3));
        RIFTS.values().removeIf(rift -> rift.gaps.stream().allMatch(gap -> tick - rift.start - gap.shut >= RIFT_SCAR));
        FAULTS.entrySet().removeIf(fault -> fault.getValue().over() || !RIFTS.containsKey(fault.getKey()));
        WAVES.removeIf(wave -> tick - wave.start >= WAVE_LIFE);
        QUAKES.values().removeIf(quake -> tick - quake.end >= QUAKE_SETTLE);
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
        for (var cage : CAGES.values()) { if (near(cage.center, eye)) { cage(stack, buffers, glow, cage, time); } }
        for (var vein : VEINS) { if (near(vein.path.getFirst(), eye)) { vein(glow, vein, time); } }
        for (var loose : LOOSE.values()) {
            if (loose.to != null && near(loose.to, eye)) { lance(stack, buffers, glow, loose, time); }
            else if (loose.foot != null && tick - loose.seen < 4 && near(loose.foot, eye)) { crag(stack, buffers, loose.foot, loose.height, loose.prop, time); }
        }
        for (var rift : RIFTS.values()) { rift(stack, buffers, glow, rift.gaps, eye, time, time - rift.start); }
        for (var fault : FAULTS.values()) { gather(stack, buffers, fault, eye, time, partial); }
        for (var wave : WAVES) { if (near(wave.center, eye)) { wave(stack, buffers, glow, wave, time); } }
        for (var quake : QUAKES.values()) { if (near(quake.center, eye)) { quake(stack, buffers, glow, quake, time); } }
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
        // A loose block has no biome, so its grass would come out in the wrong green.
        if (stone.getBlock() instanceof SpreadingSnowyDirtBlock) { stone = Blocks.DIRT.defaultBlockState(); }
        stack.pushPose();
        stack.scale((float) w, (float) h, (float) d);
        stack.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(stone, stack, buffers, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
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

    /** The crested model, turned differently at every spot and squashed under a low ceiling. */
    private static void crag(PoseStack stack, MultiBufferSource buffers, Vec3 foot, int height, StoneProp prop, float time) {
        stack.pushPose();
        stack.translate(foot.x, foot.y, foot.z);
        stack.mulPose(Axis.YP.rotation(turn(foot)));
        stack.scale(1, height / (float) Pillars.HEIGHT, 1);
        prop.render(stack, buffers, time, lightAt(foot.add(0, 1, 0)));
        stack.popPose();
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
        var prop = pillar.prop;
        prop.play(left < 50 ? "weary" : "rise", left < 50, 0);
        prop.crack = wear > .88 ? 2 : wear > .7 ? 1 : wear > .45 ? 0 : -1;
        prop.heat = (float) (.9 + .1 * Math.sin(time * (wear > .75 ? .55 : .16)));
        crag(stack, buffers, pillar.foot, pillar.height, prop, time);
        clods(stack, buffers, pillar.foot, pillar.stone, age, light);
        glow.circle(pillar.foot.add(0, .04, 0), 1.1 * rise, time * .02, 28, OCHRE, .5F * pulse);
        glow.circle(pillar.foot.add(0, .05, 0), .92 * rise, -time * .03, 7, AMBER, .42F * pulse);
        if (age < 16) { shock(glow, pillar.foot, 2, age / 16); }
    }

    /** A thrown pillar flies tip first, held by the middle. */
    private static void lance(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Loose lance, float time) {
        Vec3 at = lance.from.lerp(lance.to, Mth.clamp(time - lance.seen, 0, 1)), heading = lance.to.subtract(lance.from);
        if (heading.lengthSqr() < 1.0E-6) { return; }
        heading = heading.normalize();
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) heading.x, (float) heading.y, (float) heading.z));
        stack.mulPose(Axis.YP.rotation(time * .35F));
        stack.scale(.8F, .8F, .8F);
        stack.translate(0, -1.6, 0);
        lance.draw(stack, buffers, time, lightAt(at));
        stack.popPose();
        for (int i = 0; i < 6; i++) {
            Vec3 offset = new Vec3((noise(i) - .5) * 1.3, (noise(i + 4) - .5) * 1.3, (noise(i + 8) - .5) * 1.3);
            glow.cross(at.add(offset).subtract(heading.scale(3 + 2 * noise(i + 12))), at.add(offset), .05, i % 2 == 0 ? AMBER : OCHRE, .5F);
        }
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
        // Worn out, the pillar simply sinks back where it came from.
        if (!burst.strong && burst.prop != null && age < 11) {
            burst.prop.crack = -1;
            crag(stack, buffers, burst.foot, burst.height, burst.prop.play("sink", false, 0), burst.start + age);
        }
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

    private static void cage(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Cage cage, float time) {
        float age = time - cage.changed;
        var prop = cage.prop;
        prop.crack = -1;
        prop.glow = 0xFFFFFF;
        switch (cage.phase) {
            case TectonicPrison.CLOSE -> prop.play("close", false, 0);
            case TectonicPrison.HOLD -> {
                // The closing outlasts its phase by a moment.
                if (age > 3) { prop.play("held", true, 0); }
                double worn = age / TectonicPrison.HELD;
                prop.crack = worn > .85 ? 1 : worn > .6 ? 0 : -1;
                prop.heat = (float) (.55 + .2 * Math.sin(time * .5));
            }
            case TectonicPrison.DRAIN -> {
                prop.play("drain", true, 0);
                prop.crack = 1;
                prop.glow = VENOM;
                prop.heat = (float) (.6 + .4 * Math.sin((age / TectonicPrison.BITE) * Math.PI * 2 - .6));
            }
            case TectonicPrison.CRUSH -> {
                prop.play("crush", false, 0);
                prop.crack = 2;
                prop.heat = Mth.clamp(.5F + age / TectonicPrison.CRUSHING, 0, 1);
            }
            default -> prop.play("open", false, 0);
        }
        stack.pushPose();
        stack.translate(cage.center.x, cage.center.y, cage.center.z);
        stack.scale((float) (cage.width / 3), (float) (cage.height / 3), (float) (cage.width / 3));
        prop.render(stack, buffers, time, lightAt(cage.center.add(0, cage.height + .5, 0)));
        stack.popPose();
        double half = cage.width * .5;
        int color = cage.phase == TectonicPrison.DRAIN ? VENOM : AMBER;
        float alpha = cage.phase == TectonicPrison.OPEN ? Math.max(0, 1 - age / 10) : 1;
        glow.circle(cage.center.add(0, .06, 0), half * 1.5, time * .015, 40, color, .55F * alpha);
        if (cage.phase == TectonicPrison.CLOSE) { shock(glow, cage.center, half + 1.5, age / 14); }
    }

    private static void vein(ArcaneMesh glow, Vein vein, float time) {
        float age = time - vein.start;
        double open = Mth.clamp(age / 7, 0, 1) * (vein.path.size() - 1);
        float fade = Mth.clamp((vein.life - age) / 10, 0, 1);
        for (int i = 1; i < vein.path.size() && i <= open + .01; i++) {
            float pulse = (float) (.6 + .4 * Math.sin(i * .9 - age * .5));
            glow.line(vein.path.get(i - 1), vein.path.get(i), new Vec3(0, 1, 0), .16, VENOM, pulse * fade);
        }
    }

    /** Loose ground floats up around whoever is about to strike it. */
    private static void gather(PoseStack stack, MultiBufferSource buffers, FaultCinema fault, Vec3 eye, float time, float partial) {
        var level = Minecraft.getInstance().level;
        var caster = level == null || fault.over() ? null : level.getEntity(fault.caster());
        if (caster == null || !near(caster.position(), eye)) { return; }
        Vec3 feet = caster.getPosition(partial);
        var layers = fault.layers();
        int light = lightAt(feet.add(0, 1, 0));
        fault.gather((at, size, spin, index) -> pebble(stack, buffers, layers, at, size, spin, index, light), feet, fault.age(time));
    }

    /** Drawn on the arm of the caster, whose joint is the origin. */
    static void gauntlet(PoseStack stack, MultiBufferSource buffers, FaultCinema fault, float time, int light) {
        if (fault.over()) { return; }
        var layers = fault.layers();
        fault.gauntlet((at, size, spin, index) -> pebble(stack, buffers, layers, at, size, spin, layers.size() - 1 - index % 2, light), fault.age(time));
    }

    private static void pebble(PoseStack stack, MultiBufferSource buffers, List<BlockState> layers, Vec3 at, double size, float spin, int index, int light) {
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotation(spin));
        stack.mulPose(Axis.XP.rotation(spin * .7F));
        chunk(stack, buffers, layers.get(Math.floorMod(index, layers.size())), size, size * .85, size, light);
        stack.popPose();
    }

    /** The crack glows before it gives in, burns while it is open and leaves a scar where its walls met. */
    private static void rift(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, List<Gap> gaps, Vec3 eye, float time, float age) {
        Vec3 up = new Vec3(0, 1, 0);
        for (int i = 0; i < gaps.size(); i++) {
            var gap = gaps.get(i);
            if (!near(gap.at, eye)) { continue; }
            float own = age - gap.open, over = age - gap.shut;
            if (own > 0 && over < 16) {
                if (gap.lips != null) { lips(stack, buffers, gap, own, over, time); }
                clods(stack, buffers, gap, eye, own, i, Math.min(1, .55 + .15 * i));
            }
            if (over > 0 && over < 18) { clods(stack, buffers, gap, eye, over, i + 60, 1.25); }
            if (i == 0 && own > 0) { continue; }
            // The first stretch comes out of whatever tore the ground.
            Vec3 from = i == 0 ? gap.at.subtract(gap.heading.scale(1.3)) : gaps.get(i - 1).at, to = gap.at;
            float pulse = (float) (.8 + .2 * Math.sin(time * .35 + i * .7));
            if (own <= 0) {
                // It runs out of the blow, three times as fast as the break.
                float lead = Mth.clamp((own + ContinentalFault.LEAD - ContinentalFault.STRIKE + i * .7F) / 4, 0, 1);
                if (lead > 0) { glow.line(from.add(0, .06, 0), to.add(0, .06, 0), up, .05 + .16 * lead, AMBER, lead); }
                continue;
            }
            if (over < 0) {
                double heat = ease(own / 6) * (1 - ease((over + ContinentalFault.JAWS) / ContinentalFault.JAWS) * .5);
                // From down there the haze above the coals would only cover the view.
                for (int k = 0; k < (eye.y < gap.at.y - .4 ? 1 : 4); k++) {
                    double rise = -ContinentalFault.DEPTH + .08 + k * .55;
                    glow.line(from.add(0, rise, 0), to.add(0, rise, 0), up, gap.half * (1.5 - k * .1), k == 0 ? 0xFF9A3C : 0xF07A28, (float) (heat * pulse * (k == 0 ? .55 : .2 / k)));
                }
            } else if (over > 2 && over < RIFT_SCAR) {
                glow.line(from.add(0, .06, 0), to.add(0, .06, 0), up, .22 * (1 - over / RIFT_SCAR), AMBER, 1 - over / RIFT_SCAR);
            }
        }
    }

    /** Both edges are the same model, facing each other. */
    private static void lips(PoseStack stack, MultiBufferSource buffers, Gap gap, float own, float over, float time) {
        boolean closing = over >= -ContinentalFault.JAWS;
        int light = lightAt(gap.at.add(0, 1.2, 0));
        for (int side = 0; side < 2; side++) {
            int hand = side == 0 ? 1 : -1;
            Vec3 edge = gap.at.add(gap.left().scale(gap.half * hand));
            double y = SeismicLeap.surface(Minecraft.getInstance().level, edge.x + gap.left().x * hand, gap.at.y, edge.z + gap.left().z * hand);
            var lip = gap.lips[side].play(closing ? "shut" : own < 11 ? "open" : "held", !closing && own >= 11, 0);
            stack.pushPose();
            stack.translate(edge.x, Double.isNaN(y) || closing ? gap.at.y : y, edge.z);
            stack.mulPose(Axis.YP.rotation((float) (Math.atan2(gap.heading.x, gap.heading.z) + side * Math.PI)));
            stack.scale((float) (gap.half / ContinentalFault.HALF), (float) (.55 + .45 * gap.half / ContinentalFault.HALF), 1);
            lip.render(stack, buffers, time, light);
            stack.popPose();
        }
    }

    /** Pieces of the ground thrown out of the crack, once when it opens and again when it shuts. */
    private static void clods(PoseStack stack, MultiBufferSource buffers, Gap gap, Vec3 eye, float age, int seed, double force) {
        if (age > 18) { return; }
        int light = lightAt(gap.at.add(0, 1, 0));
        double fade = 1 - ease((age - 11) / 7);
        for (int k = 0; k < 3; k++) {
            int n = seed * 5 + k * 17;
            double side = (noise(n) - .5) * 2, y = (.34 + .22 * noise(n + 1)) * force * age - .036 * age * age, size = (.16 + .26 * noise(n + 2)) * fade * Math.min(1, force);
            if (y < size * .4) { y = size * .4; }
            Vec3 at = gap.at.add(gap.left().scale(side * (gap.half * .7 + .13 * age))).add(gap.heading.scale(noise(n + 3) - .5));
            // One of these right at the lens would hide everything else.
            if (at.add(0, y, 0).distanceToSqr(eye) < 2.6) { continue; }
            stack.pushPose();
            stack.translate(at.x, at.y + y, at.z);
            stack.mulPose(Axis.YP.rotation((float) (noise(n + 4) * 6 + age * .12)));
            stack.mulPose(Axis.XP.rotation((float) (age * (.12 + .25 * noise(n + 5)))));
            chunk(stack, buffers, gap.layers.get(k % gap.layers.size()), size, size * (.7 + .5 * noise(n + 6)), size, light);
            stack.popPose();
        }
    }

    private static Wave raise(ClientLevel level, Vec3 center) {
        var ground = SeismicLeap.trace(level, center);
        var clods = new ArrayList<Clod>();
        for (int sector = 0; sector < SeismicLeap.SECTORS; sector++) {
            for (int step = 3 + sector % 3; step <= SeismicLeap.STEPS; step += 4) {
                double y = ground[sector][step];
                if (Double.isNaN(y)) { break; }
                int seed = sector * 37 + step;
                Vec3 at = SeismicLeap.point(center, sector, step, y).add((noise(seed) - .5) * .9, 0, (noise(seed + 5) - .5) * .9);
                clods.add(new Clod(at, Pillars.column(level, BlockPos.containing(at.x, y - .5, at.z), 1).getFirst(), step, seed));
            }
        }
        return new Wave(center, ground, new StoneProp[SeismicLeap.SECTORS], new BlockState[SeismicLeap.SECTORS], clods, tick);
    }

    /** The ring grows out of the ground, travels, and breaks forwards where it ends or where something stops it. */
    private static void wave(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Wave wave, float time) {
        var level = Minecraft.getInstance().level;
        float age = time - wave.start;
        double step = Math.min(age, SeismicLeap.STEPS + (age - SeismicLeap.STEPS) * .25), r = step * SeismicLeap.STRIDE;
        double width = Math.max(.35, r) * Math.PI * 2 / SeismicLeap.SECTORS;
        for (int sector = 0; sector < SeismicLeap.SECTORS; sector++) {
            var ground = wave.ground[sector];
            int from = Mth.clamp((int) step, 0, SeismicLeap.STEPS), to = Math.min(from + 1, SeismicLeap.STEPS), last = from;
            while (last > 0 && Double.isNaN(ground[last])) { last--; }
            // Against a wall this stretch stays put and falls apart.
            double stopped = from - last, reach = stopped > 0 ? last : step;
            if (Double.isNaN(ground[last]) || stopped > 5) { continue; }
            double y = stopped > 0 || Double.isNaN(ground[to]) ? ground[last] : Mth.lerp(Math.clamp(step - from, 0, 1), ground[from], ground[to]);
            Vec3 at = SeismicLeap.point(wave.center, sector, reach, y);
            BlockPos under = BlockPos.containing(at.x, y - .5, at.z);
            var layers = Pillars.column(level, under, 2);
            if (wave.props[sector] == null) { wave.props[sector] = StoneProp.ground(StoneProp.Shape.WAVE, layers, under).play("surge", false, 0); }
            else if (wave.worn[sector] != layers.getLast()) { wave.props[sector].dress(layers, under); }
            wave.worn[sector] = layers.getLast();
            double swell = .7 + .45 * Math.sin(Math.PI * Mth.clamp(age / SeismicLeap.STEPS, 0, .75));
            stack.pushPose();
            stack.translate(at.x, at.y - .02 - stopped * .3, at.z);
            double angle = sector * Math.PI * 2 / SeismicLeap.SECTORS;
            stack.mulPose(Axis.YP.rotation((float) Math.atan2(-Math.cos(angle), -Math.sin(angle))));
            stack.scale((float) (width / 2 * 1.22), (float) (swell * (.86 + .28 * noise(sector * 7 + 2))), (float) (.55 + .5 * Mth.clamp(r / 5, 0, 1)));
            wave.props[sector].render(stack, buffers, time, lightAt(at.add(0, .7, 0)));
            stack.popPose();
        }
        for (var clod : wave.clods) {
            double since = age - clod.step - 1.5;
            if (since < 0) { continue; }
            double size = (.22 + .3 * noise(clod.seed + 2)) * (1 - ease((age - SeismicLeap.STEPS + 4) / (WAVE_LIFE - SeismicLeap.STEPS + 4)));
            double hop = Math.max(0, .5 * Math.sin(Math.min(1, since / 6) * Math.PI));
            stack.pushPose();
            stack.translate(clod.at.x, clod.at.y + hop + size * .1, clod.at.z);
            stack.mulPose(Axis.YP.rotation((float) (noise(clod.seed + 3) * 6)));
            stack.mulPose(Axis.XP.rotation((float) (Math.min(since, 6) * .4 * noise(clod.seed + 4) + .3)));
            chunk(stack, buffers, clod.stone, size, size * .8, size, lightAt(clod.at.add(0, .5, 0)));
            stack.popPose();
        }
        if (age < 14) { shock(glow, wave.center, 3, age / 14); }
    }

    private static Quake breakGround(Vec3 center, double radius) {
        var level = Minecraft.getInstance().level;
        var quake = new Quake(center);
        int seed = (int) (center.x * 31 + center.z * 17);
        int[] counts = {1, 5, 9};
        double[] reach = {0, .46, .84};
        for (int ring = 0, n = 0; ring < counts.length; ring++) {
            for (int i = 0; i < counts[ring]; i++, n++) {
                double angle = (i + noise(seed + n) * .5) * Math.PI * 2 / counts[ring] + ring * .7, r = reach[ring] * radius * (.92 + .16 * noise(seed + n + 50));
                double x = center.x + Math.cos(angle) * r, z = center.z + Math.sin(angle) * r, y = SeismicLeap.surface(level, x, center.y, z);
                if (Double.isNaN(y)) { continue; }
                BlockPos under = BlockPos.containing(x, y - .5, z);
                quake.slabs.add(new Slab(new Vec3(x, y, z), StoneProp.ground(StoneProp.Shape.SLAB, Pillars.column(level, under, 2), under),
                        (float) (noise(seed + n + 90) * Math.PI * 2), (float) ((ring == 0 ? 1.3 : ring == 1 ? 1.05 : .8) * (.88 + .24 * noise(seed + n + 70))), ring * 2 + n % 3));
            }
        }
        for (int i = 0; i < 7; i++) {
            var line = new ArrayList<Vec3>();
            double angle = i * Math.PI * 2 / 7 + noise(seed + i + 200) * .5;
            for (int k = 0; k <= 6; k++) {
                double bend = angle + (k == 0 ? 0 : (noise(seed + i * 9 + k + 300) - .5) * .75), r = radius * k / 6;
                double x = center.x + Math.cos(bend) * r, z = center.z + Math.sin(bend) * r, y = SeismicLeap.surface(level, x, center.y, z);
                if (Double.isNaN(y)) { break; }
                line.add(new Vec3(x, y + .05, z));
            }
            quake.fissures.add(line);
        }
        return quake;
    }

    private static void quake(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Quake quake, float time) {
        float age = time - quake.start, over = time - quake.end;
        double kick = Math.exp(-(time - quake.jolt) * .28);
        for (var slab : quake.slabs) {
            float own = age - slab.delay;
            if (own < 0) { continue; }
            slab.prop.play(over > 0 ? "settle" : own < 8 ? "open" : "heave", over <= 0 && own >= 8, 0);
            slab.prop.crack = over > 4 ? -1 : 1;
            slab.prop.heat = (float) (.45 + .55 * kick);
            stack.pushPose();
            stack.translate(slab.at.x, slab.at.y + .16 * kick, slab.at.z);
            stack.mulPose(Axis.YP.rotation(slab.yaw));
            stack.scale(slab.size, (float) (slab.size * (1.35 + .4 * kick)), slab.size);
            slab.prop.render(stack, buffers, time, lightAt(slab.at.add(0, .6, 0)));
            stack.popPose();
        }
        float fade = Mth.clamp(over > 0 ? 1 - over / QUAKE_SETTLE : 1, 0, 1), alpha = (float) (.5 + .5 * kick) * fade;
        double open = ease(age / 8);
        for (var line : quake.fissures) {
            for (int k = 1; k < line.size() && k <= open * 6 + .01; k++) {
                glow.line(line.get(k - 1), line.get(k), new Vec3(0, 1, 0), .15 * (1.15 - k / 7.0), AMBER, alpha);
            }
        }
        glow.circle(quake.center.add(0, .07, 0), SeismicLeap.QUAKE_RADIUS * open, time * .01, 40, OCHRE, .6F * fade);
        if (time - quake.jolt < 12 && over <= 0) { shock(glow, quake.center, SeismicLeap.QUAKE_RADIUS, (time - quake.jolt) / 12); }
    }

    /** A short tremor of the camera, in degrees, for whoever stands near a wave or a quake. */
    static Vec3 shake(Vec3 viewer, float time) {
        double strength = 0;
        for (var wave : WAVES) {
            double age = time - wave.start, far = Math.abs(viewer.distanceTo(wave.center) - age * SeismicLeap.STRIDE);
            strength += .8 * Math.max(0, 1 - far / 7) * Math.max(0, 1 - age / WAVE_LIFE);
        }
        for (var quake : QUAKES.values()) {
            double close = Math.max(0, 1 - viewer.distanceTo(quake.center) / 9);
            if (time < quake.end) { strength += close * (.12 + .6 * Math.exp(-(time - quake.jolt) * .3)); }
        }
        for (var rift : RIFTS.values()) {
            double most = 0;
            for (var gap : rift.gaps) {
                double close = Math.max(0, 1 - viewer.distanceTo(gap.at) / 14), own = time - rift.start - gap.open, over = time - rift.start - gap.shut;
                if (own > 0 && close > 0) { most = Math.max(most, close * (over > 0 ? 1.3 * Math.exp(-over * .22) : .1 + .6 * Math.exp(-own * .2))); }
            }
            strength += most;
        }
        strength = Math.min(1.2, strength);
        return strength < .01 ? Vec3.ZERO : new Vec3(Math.sin(time * 2.7), Math.sin(time * 2.1 + 1), Math.sin(time * 3.1 + 2)).scale(strength * .8);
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
