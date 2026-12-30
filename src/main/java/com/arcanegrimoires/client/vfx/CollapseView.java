package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.GravityCollapse;
import com.arcanegrimoires.magic.GravityCollapse.Body;
import com.arcanegrimoires.net.CollapseCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.arcanegrimoires.magic.GravityCollapse.CLOSE;
import static com.arcanegrimoires.magic.GravityCollapse.DROP;
import static com.arcanegrimoires.magic.GravityCollapse.GRAB;
import static com.arcanegrimoires.magic.GravityCollapse.LET;
import static com.arcanegrimoires.magic.GravityCollapse.MEET;
import static com.arcanegrimoires.magic.GravityCollapse.READY;
import static com.arcanegrimoires.magic.GravityCollapse.SCENE;
import static com.arcanegrimoires.magic.GravityCollapse.SLAM;
import static com.arcanegrimoires.magic.GravityCollapse.TOUCH;

/**
 * Colapso Gravitacional Supremo, as everyone sees it. What the caster does, the camera, how far each half of gravity is from the other
 * and what every kind of body does in between were animated in Blender (assets/arcane_grimoires/collapse and crush), with a single
 * enemy ten blocks away. GravityCollapse decides who takes part and where they go, and everything is fitted to that here. ForceView
 * draws the two halves. The blocks of the world are never touched: every client leaves out of its own terrain the ones that sink.
 */
public final class CollapseView implements CinemaScript, CasterGesture.Motion {
    static final String FOLDER = "crush";
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1), UP = new Vec3(0, 1, 0);
    /** The ticks in which the camera jumps to another place: the caster, an enemy, between the hands, the enemies, the palms, the blow. */
    private static final int[] CUTS = {0, 14, 28, 56, 78, 90};
    private static final int CASTER = 0, VICTIM = 1, HANDS = 2, CRUSHED = 3, PALMS = 4, BLOW = 5;
    /** As in the Blender file, in blocks: how far away the enemies are, how high, and half of what one is wide. */
    private static final double APART = 10, TALL = 4.2, HALF = .3;
    /** Ticks after the end in which nothing is left of a scene that was cut short. */
    private static final int FADE = 6;
    private static final Map<Long, CollapseView> SCENES = new LinkedHashMap<>();
    private static final Map<Integer, Victim> VICTIMS = new HashMap<>();
    private static ClientLevel world;

    private final int caster, start;
    private int end;
    private final Vec3 from, floor, core, way, across;
    private final float yaw, power;
    /** Blocks to the enemies, from their middle to the outermost of them, aside and in any other direction, and how much bigger that is than in the file. */
    private final double far, wide, reach, big;
    private final boolean solid;
    private final List<Victim> victims = new ArrayList<>();
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Shard> shards = new ArrayList<>();
    /** Where the hands of the caster were the last time that they were drawn, the right one first. */
    private final Vec3[] palms = new Vec3[2];
    private Victim witness;
    private int[] sides;
    private Crater crater;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CollapseCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world == null) { return; }
            var known = SCENES.get(cue.id());
            if (known != null) { known.end = Math.min(known.end, cue.end()); }
            else if (shared() != null && cue.age() < cue.end()) { SCENES.put(cue.id(), new CollapseView(cue, ArcaneScene.now())); }
        });
    }

    private CollapseView(CollapseCue cue, int tick) {
        caster = cue.caster();
        start = tick - cue.age();
        end = cue.end();
        from = cue.from();
        floor = cue.floor();
        core = cue.core();
        solid = cue.solid();
        power = cue.power();
        var flat = core.subtract(from).multiply(1, 0, 1);
        var player = world.getEntity(caster) instanceof AbstractClientPlayer one ? one : null;
        far = Math.max(1, flat.length());
        way = flat.lengthSqr() < .01 ? Vec3.directionFromRotation(0, player == null ? 0 : player.getYRot()) : flat.normalize();
        across = new Vec3(-way.z, 0, way.x);
        yaw = (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
        double wide = HALF, reach = .98;
        for (var body : cue.bodies()) {
            var middle = body.slot().add(0, body.height() / 2, 0).subtract(core);
            wide = Math.max(wide, Math.abs(middle.dot(across)) + body.width() / 2);
            reach = Math.max(reach, Math.max(Math.abs(middle.dot(way)) + body.width() / 2, Math.abs(middle.y) + body.height() / 2));
        }
        this.wide = wide;
        this.reach = reach;
        big = Mth.clamp((reach + .6) / 1.58, 1, 2.8);
        for (var body : cue.bodies()) {
            var victim = new Victim(this, body, victims.size(), cue.bodies().size());
            victims.add(victim);
            VICTIMS.put(body.entity(), victim);
            if (witness == null || body.from().distanceToSqr(floor) < witness.body.from().distanceToSqr(floor)) { witness = victim; }
        }
        if (cue.age() < GRAB) { dig(); }
        if (player != null && cue.age() < SCENE - 8) { CasterGesture.play(player, this, start); }
    }

    private static BlenderClip shared() { return BlenderClip.of("collapse", "colapso"); }
    static Collection<CollapseView> scenes() { return SCENES.values(); }
    static boolean visible() { return !SCENES.isEmpty(); }

    static void clear() {
        for (var scene : SCENES.values()) { if (world != null && world.getEntity(scene.caster) instanceof AbstractClientPlayer player) { player.noCulling = false; } }
        SCENES.clear();
        VICTIMS.clear();
        GravityCollapse.dropHere();
        Hollow.tear(CollapseView.class, null, LongSets.EMPTY_SET);
        world = null;
    }

    private static float ease(double t) { return ProceduralPlayerPose.inOutSine((float) Mth.clamp(t, 0, 1)); }
    private static double noise(int n) {
        double wave = Math.sin(n * 12.9898) * 43758.5453;
        return wave - Math.floor(wave);
    }
    private static double track(String part, int channel, float age) { return shared().part(part).at(channel, Mth.clamp(age, 0, SCENE)); }
    /** Whether it was cut short. */
    private boolean broken() { return end < SLAM; }
    /** From 1 to 0, how much is left of it when it was cut short. */
    private float left(float age) { return broken() ? 1 - ease((age - end) / FADE) : 1; }

    // --- The caster ---

    @Override public BlenderClip clip() { return shared(); }
    @Override public float frame(float age) { return Mth.clamp(age, 0, SCENE); }
    @Override public float weight(float age) { return ease(age / 2) * (1 - ease((age - SCENE + 6) / 6)) * left(age); }
    @Override public boolean done(float age) { return age > SCENE || broken() && age > end + FADE; }
    @Override public boolean whole() { return true; }

    private static CollapseView of(Entity player) {
        if (player != null) { for (var scene : SCENES.values()) { if (scene.caster == player.getId() && !scene.broken()) { return scene; } } }
        return null;
    }

    /** Whether this player can do nothing for now. */
    public static boolean locked(Entity player) {
        if (SCENES.isEmpty() || player == null) { return false; }
        var scene = of(player);
        var victim = VICTIMS.get(player.getId());
        return scene != null && ArcaneScene.now() - scene.start < GravityCollapse.BUSY || victim != null && ArcaneScene.now() - victim.scene.start < victim.scene.end;
    }

    /** Whether the hands of this player have something better to hold than what is in them. */
    public static boolean busy(Entity player) {
        var scene = SCENES.isEmpty() ? null : of(player);
        return scene != null && ArcaneScene.now() - scene.start < SCENE - 5;
    }

    /** Whether the camera is between the eyes and the hands of this player. */
    public static boolean headless(Entity player) {
        if (SCENES.isEmpty() || player != Minecraft.getInstance().player || !SpellCinema.running()) { return false; }
        var scene = of(player);
        return scene != null && shot(ArcaneScene.now() - scene.start) == HANDS;
    }

    /** On its way back to the eyes of the player, the camera would go through the head. */
    public static boolean inside(Entity entity) {
        if (SCENES.isEmpty() || entity != Minecraft.getInstance().player) { return false; }
        var scene = of(entity);
        return scene != null && ArcaneScene.now() - scene.start >= scene.cameraReturn() && ArcaneScene.now() - scene.start <= SCENE
                && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.getEyePosition()) < 1.7;
    }

    /** Both hands pull at everything around them. The fist of Puño Soberano already does. */
    static void hands(AbstractClientPlayer player, PoseStack stack, PlayerModel<?> model, MultiBufferSource buffers) {
        var scene = SCENES.isEmpty() || player.isInvisible() ? null : of(player);
        if (scene == null) { return; }
        float age = ArcaneScene.now() - scene.start + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), there = ease((age - 5) / 6) * (1 - ease((age - SLAM - 6) / 8));
        if (there <= 0) { return; }
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        for (boolean right : new boolean[]{true, false}) {
            var arm = right ? model.rightArm : model.leftArm;
            stack.pushPose();
            arm.translateAndRotate(stack);
            BentLimb.of(arm).arcane$fold(stack);
            stack.translate((right ? -1 : 1) * (slim ? .5F : 1) / 16, 0, 0);
            if (ForceView.inWorld()) {
                var palm = new Vec3(stack.last().pose().transformPosition(0, ForceView.FIST, 0, new Vector3f())).add(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
                scene.palms[right ? 0 : 1] = palm;
                ForceView.lens(palm, .5F, .55F * there);
            }
            if (!ImbueView.fills(player, right)) { ForceView.pull(stack, buffers, age + 14, there); }
            stack.popPose();
        }
    }

    private void lead(AbstractClientPlayer player, int age) {
        player.noCulling = age <= SCENE && !broken();
        if (age >= GravityCollapse.BUSY || broken()) { return; }
        player.yBodyRot = player.yBodyRotO = yaw;
        player.yHeadRot = player.yHeadRotO = yaw;
        if (player instanceof LocalPlayer own) {
            // It ends looking at what it has done.
            var eyes = floor.add(0, .6, 0).subtract(own.getEyePosition());
            float down = (float) (-Mth.atan2(eyes.y, eyes.horizontalDistance()) * Mth.RAD_TO_DEG), pitch = Mth.lerp(ease((age - 96) / 8.), -4, down);
            own.setYRot(own.yRotO + Mth.wrapDegrees(yaw - own.yRotO));
            own.setXRot(pitch);
            own.yRotO = own.getYRot();
            own.xRotO = pitch;
        }
    }

    // --- The camera ---

    @Override public int caster() { return caster; }
    @Override public float age(float now) { return now - start; }
    @Override public int cameraReturn() { return SCENE - 8; }
    @Override public int cameraEnd() { return broken() ? 0 : SCENE; }

    private static int shot(float age) {
        int shot = CUTS.length - 1;
        while (shot > 0 && age < CUTS[shot]) { shot--; }
        return shot;
    }

    private Vec3 view(boolean aim, float age, int shot, int side) {
        // Nothing is in between one shot and the next.
        int whole = Mth.floor(Mth.clamp(age, 0, SCENE));
        float more = age - whole;
        for (int cut : CUTS) { if (whole == cut - 1) { whole--; more++; } }
        var track = shared().part(aim ? "aim" : "camera");
        double right = at(track, BlenderClip.X, whole, more) * side, up = at(track, BlenderClip.Y, whole, more), front = -at(track, BlenderClip.Z, whole, more);
        return switch (shot) {
            case CASTER, PALMS -> from.add(way.scale(front)).add(across.scale(right)).add(0, up, 0);
            case VICTIM -> {
                // Whoever is closest to where they will all meet, with the caster behind.
                var there = witness == null ? floor : witness.body.from();
                var flat = there.subtract(from).multiply(1, 0, 1);
                var toward = flat.lengthSqr() < 4 ? way : flat.normalize();
                double size = witness == null ? 1 : Mth.clamp(Math.max(Math.max(witness.body.height(), witness.body.width() * 1.2) / 1.95, big * .75), .8, 2.6);
                if (aim && witness != null) {
                    var now = witness.body.place(core, age).add(0, witness.body.height() * .5, 0);
                    yield now.subtract(toward.scale(.8 * size)).add(0, .1, 0);
                }
                yield there.add(toward.scale((front - APART) * size)).add(new Vec3(-toward.z, 0, toward.x).scale(right * size)).add(0, up, 0);
            }
            case HANDS -> aim ? from.add(way.scale(far)).add(0, core.y - from.y + (up - TALL) * big, 0) : from.add(way.scale(front)).add(across.scale(right)).add(0, up, 0);
            case CRUSHED -> core.add(way.scale((front - APART) * big * (1 + .24 * Mth.clamp(big - 1, 0, 1)))).add(across.scale(right * big)).add(0, (up - TALL) * big, 0);
            default -> {
                double size = Math.max(big, crater() / 3.4), high = aim ? Math.min(1, (core.y - floor.y) / TALL) * big : size;
                yield floor.add(way.scale((front - APART) * size)).add(across.scale(right * size)).add(0, up * high, 0);
            }
        };
    }

    private static double at(BlenderClip.Track track, int channel, float frame, float more) {
        float a = track.at(channel, frame), b = track.at(channel, frame + 1);
        return (a + (b - a) * more) / 16;
    }

    /** What a shot looks at, from where nothing can be in between. */
    private Vec3 anchor(int shot) {
        return switch (shot) {
            case CASTER, PALMS -> from.add(0, 1.4, 0);
            case VICTIM -> witness == null ? floor.add(0, 1, 0) : witness.body.from().add(0, witness.body.height() * .6, 0);
            case HANDS -> from.add(0, 1.55, 0);
            case CRUSHED -> core;
            default -> floor.add(0, 1.2, 0);
        };
    }

    /** From which side each shot sees more. */
    private int side(int shot) {
        if (sides == null) {
            sides = new int[CUTS.length];
            for (int i = 0; i < sides.length; i++) {
                int last = (i + 1 < CUTS.length ? CUTS[i + 1] : SCENE - 6) - 1;
                double[] free = new double[2];
                for (int k = 0; k < 2; k++) {
                    for (float age : new float[]{CUTS[i], (CUTS[i] + last) / 2F, last}) {
                        var hit = world.clip(new ClipContext(anchor(i), view(false, age, i, k * 2 - 1), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                        free[k] += Math.min(12, hit.getLocation().distanceTo(anchor(i)));
                    }
                }
                // The caster's shots are better from the side where the grimoire is not, unless something is there.
                int better = (i == CASTER || i == PALMS) && bookAtRight() ? -1 : 1;
                sides[i] = free[(better + 1) / 2] + .5 >= free[(1 - better) / 2] ? better : -better;
            }
        }
        return sides[shot];
    }

    private boolean bookAtRight() {
        var avatar = world.getEntity(caster) instanceof AbstractClientPlayer player ? ArcaneScene.avatar(player) : null;
        return avatar != null && avatar.carry[1].current.presence() > avatar.carry[0].current.presence();
    }

    @Override public ChronostasisCamera.Shot frame(LocalPlayer viewer, BlockGetter level, float partial, float age) {
        int shot = shot(age), side = side(shot);
        var at = view(false, age, shot, side);
        var to = view(true, age, shot, side);
        double shaken = Minecraft.getInstance().options.screenEffectScale().get();
        double fov = switch (shot) {
            case CASTER -> 62;
            case VICTIM -> 68;
            case HANDS -> 64 + 9 * (float) Mth.clamp(big - 1, 0, 1) - 8 * ease((age - CUTS[HANDS]) / 28);
            case CRUSHED -> 60 - 9 * ease((age - TOUCH) / 22) * (float) Mth.clamp(2 - big, 0, 1);
            case PALMS -> 60;
            default -> 64;
        };
        if (age > TOUCH && age < MEET) {
            // Everything trembles more and more.
            double much = (.012 + .03 * (age - TOUCH) / (MEET - TOUCH)) * shaken * big;
            at = at.add(much * Mth.sin(age * 2.9F), much * Mth.sin(age * 3.7F), much * Mth.sin(age * 3.3F));
        }
        for (int blow : new int[]{MEET, SLAM}) {
            float since = age - blow;
            if (since < 0 || since > 20) { continue; }
            double left = Math.exp(-since / 3.4) * shaken * (blow == SLAM ? 1 : .35);
            fov -= 10 * left;
            at = at.add(.08 * left * Mth.sin(since * 3.1F), .3 * left * Mth.sin(since * 2.6F), .08 * left * Mth.sin(since * 3.7F));
            to = to.add(0, .34 * left * Mth.sin(since * 2.6F + .6F), 0);
        }
        return SpellCinema.look(level, viewer, anchor(shot), at, to, fov, 1);
    }

    // --- The enemies ---

    /** Held by nothing but gravity, and then by both halves of it. */
    private record Held(boolean pressed, float age) implements WeightPose.Moment {
        @Override public float frame(BlenderClip clip) {
            if (!pressed) {
                int first = clip.mark("flota");
                return first + Mth.positiveModulo(age, clip.mark("flota fin") - first);
            }
            int first = clip.mark("aprieta"), loop = clip.mark("preso"), last = clip.mark("fin");
            return age < loop - first ? first + age : loop + (age - loop + first) % (last - loop);
        }
        @Override public float press() { return 0; }
    }

    private static final class Victim {
        final CollapseView scene;
        final Body body;
        /** How it is turned in the end, up there, and how much it leans. */
        private final float goal, lean;
        private final boolean back;
        private float facing = Float.NaN;

        Victim(CollapseView scene, Body body, int index, int many) {
            this.scene = scene;
            this.body = body;
            // A single one shows its face to whoever is behind it, and of a group some look at the caster.
            goal = scene.yaw + (index & 1) * 180;
            lean = many == 1 ? 0 : (float) (noise(body.entity() * 3 + 1) - .5) * 1.3F;
            back = noise(body.entity() * 5 + 2) > .5;
        }

        private float settled(float age) { return ease((age - 28) / (TOUCH - READY - 28)); }

        float turned(float age) {
            float loose = ease((age - GRAB) / 8.) * (1 - settled(age));
            return Mth.rotLerp(ease((age - GRAB - 4) / 34.), facing, goal) + 40 * loose * Mth.sin(age * .11F + body.entity() * 1.9F);
        }

        WeightPose.Sag sag(float age) {
            boolean odd = (body.entity() & 1) == 0;
            if (scene.broken() && age > scene.end) {
                var last = held(scene.end);
                return new WeightPose.Sag(last, last, 0, scene.left(age), 0, odd, FOLDER);
            }
            if (age >= SLAM) {
                boolean up = age >= scene.end;
                var now = new PlungeView.Step(up ? PlungeView.Step.STAND : PlungeView.Step.CRUSH, age - (up ? scene.end : SLAM), back);
                var before = up ? new PlungeView.Step(PlungeView.Step.CRUSH, scene.end - SLAM, back) : now;
                float since = age - scene.end;
                return new WeightPose.Sag(now, before, up ? 1 - ease(since / 4) : 0, up ? ease((PlungeView.STAND_UP - since) / 6) : 1, 0, odd, PlungeView.FOLDER);
            }
            var now = held(age);
            boolean pressed = now.pressed;
            return new WeightPose.Sag(now, pressed ? new Held(false, TOUCH - READY + body.entity() * 5) : now, pressed ? 1 - ease(now.age / 4) : 0, ease((age - GRAB) / 6), 0, odd, FOLDER);
        }
        private Held held(float age) { return age < TOUCH - READY ? new Held(false, age + body.entity() * 5) : new Held(true, age - TOUCH + READY); }

        /** Moves, turns and presses everything that is drawn of it, from its feet. */
        void turn(PoseStack stack, float age) {
            float middle = body.height() / 2, left = scene.left(age);
            if (age < SLAM) {
                float slim = Mth.lerp(left, 1, (float) track("group", BlenderClip.SX, age)), tall = 1 + (1 - slim) * .22F, fall = (float) GravityCollapse.fall(age);
                // The ones at the sides are pressed against the others.
                double aside = body.slot().subtract(scene.core).dot(scene.across) * (slim - 1) * (1 - fall);
                stack.translate(scene.across.x * aside, middle, scene.across.z * aside);
                var face = new Quaternionf().rotationY(-scene.yaw * Mth.DEG_TO_RAD);
                stack.mulPose(face);
                float drag = 1 + .3F * fall;
                stack.scale(slim, tall * drag, tall);
                float loose = ease((age - GRAB) / 7.) * (1 - settled(age)) * left, way = body.entity() % 2 == 0 ? 1 : -1;
                stack.mulPose(new Quaternionf().rotationXYZ(way * .55F * loose * Mth.sin(age * .13F + body.entity()) + lean * settled(age) * (1 - fall) * left, 0, .7F * loose * Mth.sin(age * .1F + body.entity() * 2.3F)));
                stack.mulPose(face.conjugate());
                stack.translate(0, -middle, 0);
                return;
            }
            float since = age - SLAM, held = 1 - ease((age - scene.end) / 8);
            float press = held * (.42F * (float) Math.exp(-since / 3.2F) * Mth.cos(since * .9F) + .06F * Mth.clamp(since / 4, 0, 1));
            stack.translate(0, -sunk(age), 0);
            stack.scale(1 + press * .55F, 1 - press, 1 + press * .55F);
        }

        float sunk(float age) { return scene.crater == null ? 0 : scene.crater.sunk(body.land().x, body.land().z, age - SLAM); }
    }

    /** What the scene does to the pose of this body, or null if it is not one of them. */
    static WeightPose.Sag sag(LivingEntity entity, float partial) {
        var one = VICTIMS.isEmpty() || entity.level() != world ? null : VICTIMS.get(entity.getId());
        return one == null ? null : one.sag(ArcaneScene.now() + partial - one.scene.start);
    }

    /** Before a body is drawn. @return whether it is held */
    public static boolean turn(Entity entity, PoseStack stack, float partial) {
        if (SCENES.isEmpty() || entity.level() != world || entity.isPassenger()) { return false; }
        var one = VICTIMS.get(entity.getId());
        if (one != null) {
            one.turn(stack, ArcaneScene.now() + partial - one.scene.start);
            return true;
        }
        float sunk = sunk(entity, partial);
        if (sunk > 0) { stack.translate(0, -sunk, 0); }
        return false;
    }

    /** How much lower than the game believes the ground under someone is, in blocks. */
    static float sunk(Entity entity, float partial) {
        float deep = 0;
        if (SCENES.isEmpty() || entity == null || entity.level() != world) { return 0; }
        var one = VICTIMS.get(entity.getId());
        for (var scene : SCENES.values()) {
            float age = ArcaneScene.now() + partial - scene.start;
            if (scene.crater == null || age < SLAM) { continue; }
            if (one != null && one.scene == scene) { return one.sunk(age); }
            if (entity.onGround() && Math.abs(entity.getY() - scene.floor.y) < 1.3) { deep = Math.max(deep, scene.crater.sunk(entity.getX(), entity.getZ(), age - SLAM)); }
        }
        return deep;
    }

    /** Whether the shadow of this entity would be where it is not. */
    public static boolean away(Entity entity) { return !SCENES.isEmpty() && sunk(entity, 0) > .05F; }

    /** The server says where they are too, but late and in steps. */
    private void carry(Victim one, int age) {
        if (!(world.getEntity(one.body.entity()) instanceof LivingEntity entity)) { return; }
        if (Float.isNaN(one.facing)) { one.facing = entity.yBodyRot; }
        if (age >= end) { GravityCollapse.carryHere(entity, false); return; }
        GravityCollapse.carryHere(entity, true);
        var before = one.body.place(core, age);
        entity.setPos(one.body.place(core, age + 1));
        entity.xo = entity.xOld = before.x;
        entity.yo = entity.yOld = before.y;
        entity.zo = entity.zOld = before.z;
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
        entity.yBodyRotO = one.turned(age);
        entity.yBodyRot = one.turned(age + 1);
        if (!(entity instanceof LocalPlayer)) {
            entity.yHeadRotO = entity.yBodyRotO;
            entity.yHeadRot = entity.yBodyRot;
            entity.setXRot(entity.xRotO = 0);
        }
        if (age > SLAM + 3) { entity.hurtTime = Math.min(entity.hurtTime, 4); }
    }

    // --- The ground that comes along ---

    /** A lump that rises, is dragged in between and ends as dust. @param seat from the middle of the enemies */
    private record Chunk(BlockState look, BlockPos source, Vec3 at, Vec3 seat, float size, int late, int seed) {}
    /** A lump that the blow throws away. */
    private record Shard(BlockState look, BlockPos source, Vec3 at, Vec3 speed, float size, int seed) {
        Vec3 place(float since) { return at.add(speed.x * since, speed.y * since - .045 * since * since, speed.z * since); }
    }

    private void dig() {
        int seed = 0;
        for (var victim : victims) {
            var body = victim.body;
            for (int i = 0; i < (victims.size() > 10 ? 1 : 3); i++) { lump(body.from(), body.width() / 2 + .2 + 1.1 * noise(seed + 3), seed++); }
        }
        for (int i = 0; i < 12; i++) { lump(floor, .5 + reach + 2.2 * noise(seed + 3), seed++); }
    }

    private void lump(Vec3 near, double out, int seed) {
        var spot = ArcaneMesh.radial(near, EAST, NORTH, out, Math.TAU * noise(seed + 7));
        var pos = LiftView.surface(world, Mth.floor(spot.x), Mth.floor(spot.z), near.y);
        if (pos == null) { return; }
        var top = world.getBlockState(pos);
        var under = world.getBlockState(pos.below());
        // None of them right over their heads, as if it was a hat.
        double angle = Math.TAU * noise(seed + 11) * (Math.sin(Math.TAU * noise(seed + 11)) > .72 ? -1 : 1), away = reach * (1.25 + .4 * noise(seed + 13)) + .3;
        var seat = way.scale(Math.cos(angle) * away).add(0, Math.sin(angle) * away, 0).add(across.scale((noise(seed + 17) - .5) * 1.8 * wide));
        chunks.add(new Chunk(noise(seed + 19) < .35 || !LiftView.solid(under) ? top : under, pos, new Vec3(spot.x, pos.getY() + .7, spot.z), seat, .12F + .18F * (float) noise(seed + 23), (int) (6 * noise(seed + 29)), seed));
    }

    private void lumps(PoseStack stack, MultiBufferSource buffers, float age) {
        if (age <= GRAB || age >= MEET + 1) { return; }
        double slim = track("group", BlenderClip.SX, age), near = within() ? 3.2 : 0;
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (var one : chunks) {
            float since = age - GRAB - one.late;
            if (since <= 0) { continue; }
            double go = Mth.clamp((since - 3) / (TOUCH - GRAB - 6), 0, 1), gone = 1 - go;
            go = go * go * (3 - 2 * go);
            var rise = one.at.add(0, 1.6 * ease(since / 14) + .12 * Mth.sin(age * .2F + one.seed), 0);
            var seat = one.seat.subtract(across.scale(one.seat.dot(across) * (1 - slim))).scale(age < TOUCH ? 1 : 1 - .35 * (age - TOUCH) / (MEET - TOUCH));
            var at = rise.lerp(core.add(seat), go).add(0, Math.sin(Math.PI * go) * 1.2 * noise(one.seed + 31), 0);
            float spin = age * (.05F + .12F * (float) noise(one.seed + 37)) * (gone > 0 ? 1 : .4F), size = one.size * ease(since / 3) * (age < MEET - 1 ? 1 : Math.max(.01F, (MEET + 1 - age) / 2));
            if (near > 0 && at.distanceToSqr(eye) < near) { continue; }
            LiftView.block(stack, buffers, world, one.look, one.source, at, LiftView.tumble(spin + one.seed, spin * .8F), size, light(at));
        }
    }

    // --- The hole ---

    /** How big it is, in blocks from its middle. */
    private double crater() { return Mth.clamp((1.9 + reach * .75) * Math.pow(power, .8), 2.5, 6); }

    private final class Crater {
        /** Ticks after the blow in which the ground begins to close, and in which it is as it was. */
        private static final int SHUT = 30, GONE = 46;
        private record Piece(BlockState look, BlockPos source, Vec3 at, Vec3 out, double away, float size, int seed) {}

        final double wide = crater(), deep = Mth.clamp(.75 + reach * .35, 1, 1.75) * Math.min(power, 1.2F);
        final LongOpenHashSet torn = new LongOpenHashSet();
        private final List<Piece> bowl = new ArrayList<>(), rim = new ArrayList<>(), hop = new ArrayList<>();

        Crater() {
            int span = Mth.ceil(wide) + 6;
            for (int x = -span; x <= span; x++) {
                for (int z = -span; z <= span; z++) {
                    var pos = LiftView.surface(world, Mth.floor(floor.x) + x, Mth.floor(floor.z) + z, floor.y);
                    if (pos == null) { continue; }
                    double top = pos.getY() + world.getBlockState(pos).getShape(world, pos).max(Direction.Axis.Y);
                    if (Math.abs(top - floor.y) > 1.6) { continue; }
                    var out = new Vec3(pos.getX() + .5 - floor.x, 0, pos.getZ() + .5 - floor.z);
                    double away = out.length();
                    if (away > span) { continue; }
                    int seed = pos.getX() * 31 + pos.getZ() * 17;
                    var piece = new Piece(world.getBlockState(pos), pos, Vec3.atCenterOf(pos), away < .01 ? NORTH : out.normalize(), away, 1, seed);
                    if (away >= wide + .3) { hop.add(piece); }
                    if (away < wide && Math.abs(top - floor.y) < 1.1) {
                        bowl.add(piece);
                        torn.add(pos.asLong());
                        for (int k = 1; k < 3; k++) {
                            var cover = world.getBlockState(pos.above(k));
                            if (cover.getRenderShape() == RenderShape.MODEL && !cover.blocksMotion() && cover.getFluidState().isEmpty() && !cover.isAir()) { torn.add(pos.above(k).asLong()); }
                        }
                        if (bowl(away) > .8 && LiftView.solid(world.getBlockState(pos.below()))) { torn.add(pos.below().asLong()); }
                    } else if (away < wide + 1.25 && Math.abs(top - floor.y) < .7) {
                        var side = new Vec3(-piece.out.z, 0, piece.out.x);
                        for (int k = 0; k < 2; k++) {
                            float size = .4F + .4F * (float) noise(seed + k);
                            rim.add(new Piece(k == 0 ? piece.look : under(pos), pos, new Vec3(pos.getX() + .5, top, pos.getZ() + .5).add(side.scale((k - .5) * .6 + .2 * noise(seed + k + 5))).subtract(piece.out.scale(.35 * noise(seed + k + 9))), piece.out, away, size, seed + k * 3));
                        }
                    }
                }
            }
        }

        private BlockState under(BlockPos pos) {
            var under = world.getBlockState(pos.below());
            return LiftView.solid(under) ? under : world.getBlockState(pos);
        }

        private double bowl(double away) { return away >= wide ? 0 : deep * Math.pow(1 - away * away / (wide * wide), .8); }
        private float open(float since) {
            if (since <= 0) { return 0; }
            return (ProceduralPlayerPose.outCubic(Math.min(1, since / 3)) + .12F * Mth.sin(Mth.clamp(since / 7, 0, 1) * Mth.PI)) * (1 - ease((since - SHUT) / (GONE - SHUT)));
        }
        boolean torn(int since) { return since >= 0 && since < GONE; }
        float sunk(double x, double z, float since) { return (float) bowl(Math.hypot(x - floor.x, z - floor.z)) * open(since); }

        void render(PoseStack stack, MultiBufferSource buffers, float since) {
            if (since < 0) { return; }
            int light = light(floor.add(0, .6, 0));
            float open = open(since);
            if (since < GONE) {
                var renderer = Minecraft.getInstance().getBlockRenderer();
                for (var one : bowl) {
                    double down = bowl(one.away) * open;
                    float tilt = (float) (-.42 * one.away / wide + .16 * (noise(one.seed) - .5)) * open;
                    var turn = lean(one.out, tilt);
                    var at = one.at.add(0, -down - .002, 0);
                    LiftView.block(stack, buffers, world, one.look, one.source, at, turn, 1, light);
                    int crack = Math.min(9, (int) (9 - 5 * one.away / wide + noise(one.seed + 3) * 2));
                    stack.pushPose();
                    stack.translate(at.x, at.y, at.z);
                    stack.mulPose(turn);
                    stack.scale(1.002F, 1.002F, 1.002F);
                    stack.translate(-.5, -.5, -.5);
                    renderer.renderBreakingTexture(one.look, one.source, world, stack, new SheetedDecalTextureGenerator(buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(crack)), stack.last(), 1));
                    stack.popPose();
                }
            }
            for (var one : rim) {
                if (open < .03F) { break; }
                float push = open + .25F * Mth.sin(Mth.clamp(since / 7, 0, 1) * Mth.PI) * (since < 7 ? 1 : 0);
                var at = one.at.add(one.out.scale(.22 * push)).add(0, one.size * (.5 * push - .52), 0);
                LiftView.block(stack, buffers, world, one.look, one.source, at, lean(one.out, (.4F + .5F * (float) noise(one.seed + 8)) * push).mul(new Quaternionf().rotationY(one.seed * 1.3F)), one.size, light);
            }
            for (var one : hop) {
                // The blow runs away under the ground.
                float t = (since - .5F - (float) (one.away - wide) * 1.15F) / 7;
                if (t <= 0 || t >= 1) { continue; }
                double up = Mth.sin(t * Mth.PI) * .5 / (1 + (one.away - wide) * .45);
                LiftView.block(stack, buffers, world, one.look, one.source, one.at.add(0, up - .004, 0), lean(one.out, (float) up * .6F), 1, light);
            }
        }

        private static Quaternionf lean(Vec3 out, float angle) { return new Quaternionf().rotationAxis(angle, (float) out.z, 0, (float) -out.x); }
    }

    private void slam(int tick) {
        ForceView.wave(floor.add(0, .8, 0), (float) crater() * 2.6F, 18, 1);
        if (!solid) { return; }
        crater = new Crater();
        int heal = start + SLAM + Crater.GONE + 8;
        for (var one : crater.hop) { GroundCracks.add(world, one.source, 7 - (int) ((one.away - crater.wide) * 2.6) + (int) (2 * noise(one.seed)), heal); }
        for (var one : crater.bowl) { LiftView.dust(world, one.look, crater.under(one.source), one.at.add(0, .6, 0), 4, .24); }
        for (var one : crater.rim) { LiftView.dust(world, one.look, one.look, one.at.add(0, .1, 0), 2, .18); }
        int count = Math.min(26, 10 + crater.bowl.size() / 3);
        for (int i = 0; i < count && !crater.bowl.isEmpty(); i++) {
            var one = crater.bowl.get(Math.floorMod(i * 7, crater.bowl.size()));
            double angle = Math.TAU * (i + noise(i)) / count, fast = .16 + .26 * noise(i + 40);
            var out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            shards.add(new Shard(i % 3 == 0 ? one.look : crater.under(one.source), one.source, floor.add(out.scale(crater.wide * .5)).add(0, .3, 0), out.scale(fast).add(0, .32 + .34 * noise(i + 60), 0), .18F + .3F * (float) noise(i + 80), i));
        }
        if (!crater.bowl.isEmpty()) { LiftView.sound(world, floor, crater.bowl.getFirst().look.getSoundType().getBreakSound(), 2, .5F); }
    }

    // --- Time ---

    static void tick(ClientLevel level, int tick) {
        if (level != world) { return; }
        var missing = new LongOpenHashSet();
        SCENES.values().removeIf(scene -> {
            int age = tick - scene.start;
            scene.update(age, tick);
            if (scene.crater != null && scene.crater.torn(age - SLAM)) { missing.addAll(scene.crater.torn); }
            boolean over = scene.broken() ? age > scene.end + FADE : age > SLAM + Crater.GONE + 14;
            if (over && level.getEntity(scene.caster) instanceof AbstractClientPlayer player) { player.noCulling = false; }
            return over;
        });
        VICTIMS.values().removeIf(one -> {
            int age = tick - one.scene.start;
            if (age < one.scene.end) { return false; }
            var entity = level.getEntity(one.body.entity());
            if (entity != null) { GravityCollapse.carryHere(entity, false); }
            return entity == null || age > one.scene.end + (one.scene.broken() ? FADE : PlungeView.STAND_UP);
        });
        Hollow.tear(CollapseView.class, level, missing);
    }

    private void update(int age, int tick) {
        if (world.getEntity(caster) instanceof AbstractClientPlayer player && age <= SCENE + 1) { lead(player, age); }
        for (var victim : victims) { if (VICTIMS.get(victim.body.entity()) == victim) { carry(victim, age); } }
        if (broken()) { return; }
        if (age == GRAB || age == GRAB + 3) {
            for (var one : chunks) { if (one.late < 4) { LiftView.dust(world, one.look, one.look, one.at, 3, .08); } }
            for (var victim : victims) { if (victims.size() < 12) { settle(victim.body.from(), 5); } }
        }
        // Every bite of it.
        if (age == TOUCH || age == TOUCH + 4 || age == TOUCH + 10 || age == TOUCH + 16) { ForceView.wave(core, (float) size() * (age == TOUCH ? 2.4F : 1.9F), 9, age == TOUCH ? .7F : .45F); }
        if (age == MEET) {
            if (palms[0] != null && palms[1] != null) { ForceView.wave(palms[0].lerp(palms[1], .5), 1.1F, 7, .7F); }
            ForceView.wave(core, (float) size() * 5, 17, 1);
            for (var one : chunks) { LiftView.dust(world, one.look, one.look, core.add(one.seat.scale(.6)), 5, .3); }
        }
        if (age == SLAM) { slam(tick); }
        if (crater != null && (age == SLAM + Crater.SHUT || age == SLAM + Crater.SHUT + 5 || age == SLAM + Crater.GONE - 2)) {
            for (int i = 0; i < crater.bowl.size(); i += 2) { var one = crater.bowl.get(i); LiftView.dust(world, one.look, crater.under(one.source), one.at.add(0, .5, 0), 3, .1); }
            if (!crater.bowl.isEmpty()) { LiftView.sound(world, floor, crater.bowl.getFirst().look.getSoundType().getBreakSound(), 1, .6F); }
        }
    }

    private static void settle(Vec3 at, int count) {
        var pos = LiftView.surface(world, Mth.floor(at.x), Mth.floor(at.z), at.y);
        if (pos != null) { LiftView.dust(world, world.getBlockState(pos), world.getBlockState(pos), new Vec3(at.x, pos.getY() + 1.05, at.z), count, .12); }
    }

    // --- Drawing ---

    /** The radius of the halves, in blocks. */
    private double size() { return Math.max(1.5, reach + .55); }

    /** The middle of everything. */
    private Vec3 heart(float age) {
        double low = floor.y + Math.min(size() * .75, core.y - floor.y);
        double high = Mth.lerp(ease((age - GRAB) / (TOUCH - READY - GRAB)), low, core.y) + GravityCollapse.raise(age);
        return new Vec3(core.x, Mth.lerp(GravityCollapse.fall(age), high, floor.y + size() * .3), core.z);
    }

    /** From the middle to where each half begins. */
    private double open(float age) {
        double open = apart(age);
        return within() ? Math.max(open, 1.15) : open;
    }

    /** Whether it is seen with the eyes of one of the enemies, who would have everything in front of them. */
    private boolean within() {
        var game = Minecraft.getInstance();
        var victim = game.getCameraEntity() == null ? null : VICTIMS.get(game.getCameraEntity().getId());
        return victim != null && victim.scene == this && game.options.getCameraType().isFirstPerson() && !SpellCinema.running();
    }

    private double apart(float age) {
        double open = Math.abs(track("half", BlenderClip.X, age)) / 16, slim = track("group", BlenderClip.SX, Math.min(age, SLAM));
        return Math.max(.02, (wide - HALF) * slim) + open * (1 + (Mth.clamp(far / APART, .75, 2.2) - 1) * Mth.clamp((open - .62) / 2, 0, 1));
    }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world || shared() == null) { return; }
        for (var scene : SCENES.values()) { if (scene.core.distanceToSqr(eye) < 110 * 110) { scene.draw(stack, buffers, mesh, tick - scene.start + partial); } }
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age) {
        float left = left(age);
        if (left <= 0) { return; }
        if (!broken()) { lumps(stack, buffers, age); }
        if (crater != null) { crater.render(stack, buffers, age - SLAM); }
        for (var one : shards) {
            float since = age - SLAM;
            var at = one.place(since);
            if (since <= 0 || since > 40 || at.y < floor.y - .2 && since > 4) { continue; }
            LiftView.block(stack, buffers, world, one.look, one.source, at, LiftView.tumble(since * .3F + one.seed, since * .22F), one.size, light(at.y < floor.y + .2 ? floor.add(0, .5, 0) : at));
        }
        var heart = heart(age);
        // Whoever is in between sees them come from both sides, and not from behind the ears.
        if (within()) { heart = heart.add(Vec3.directionFromRotation(0, Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()).scale(1.3)); }
        double size = size(), open = open(age), depth = track("half", BlenderClip.SX, Math.min(age, SLAM));
        float tense = ease((age - CLOSE) / (MEET - CLOSE)), gone = Math.max(Mth.clamp((age - SLAM) / 7, 0, 1), 1 - left);
        if (age > GRAB - 1 && gone < 1) {
            for (int side = -1; side <= 1; side += 2) {
                ForceView.half(stack, buffers, heart.add(across.scale(side * open)), across.scale(side * size * depth), way.scale(size), UP.scale(size), age - GRAB + 1, gone, tense);
            }
        }
        if (age > TOUCH - 10 && age < SLAM) { ForceView.lens(heart, (float) (size * (1.9 - .5 * ease((age - TOUCH) / (MEET - TOUCH)))), .9F * ease((age - TOUCH + 10) / 24) * left); }
        streaks(mesh, heart, size, open, depth, age, left);
        press(mesh, age, left);
        // While the camera is with the hands, all that would be seen of it is a line that crosses the picture.
        if (shot(age) != PALMS || !SpellCinema.running() || caster != Minecraft.getInstance().player.getId()) { clash(mesh, heart, size, age); }
        if (solid) { blow(mesh, age); }
    }

    /** What falls towards the middle from both sides, faster the closer the hands are. */
    private void streaks(ArcaneMesh mesh, Vec3 heart, double size, double open, double depth, float age, float left) {
        float there = ease((age - GRAB) / 8) * (1 - ease((age - MEET) / 2)) * left;
        if (there <= .01F) { return; }
        for (int i = 0; i < 34; i++) {
            double pace = age / 22 + Math.max(0, age - CLOSE) * Math.max(0, age - CLOSE) / 900 + noise(i * 13 + 5);
            int turn = Mth.floor(pace), side = (i & 1) * 2 - 1;
            double run = pace - turn, angle = Math.TAU * noise(i * 31 + turn * 7), away = size * 1.15 * Math.sqrt(noise(i * 17 + turn * 3)), back = open + size * .55 * depth;
            double x = back + (3.4 + open * .5) * (1 - run * run), tail = .35 + 1.5 * run;
            var at = heart.add(way.scale(Math.cos(angle) * away)).add(0, Math.sin(angle) * away, 0);
            if (at.y < floor.y + .05 && solid) { continue; }
            mesh.cross(at.add(across.scale(side * (x + tail))), at.add(across.scale(side * x)), .018 + .014 * run, i % 3 == 0 ? VIOLET : PALE, there * Mth.sin((float) (run * Math.PI)) * .75F);
        }
    }

    /** What the hands push against, from each of them to the other. */
    private void press(ArcaneMesh mesh, float age, float left) {
        float there = ease((age - CLOSE + 6) / 8) * (1 - ease((age - MEET) / 2)) * left;
        if (there <= .01F || palms[0] == null || palms[1] == null) { return; }
        for (int i = 0; i < 14; i++) {
            var from = palms[i & 1];
            var out = palms[1 - (i & 1)].subtract(from);
            if (out.lengthSqr() < 1E-4) { return; }
            double pace = age / (9 + 5 * noise(i + 3)) + noise(i * 7);
            int turn = Mth.floor(pace);
            double run = pace - turn, angle = Math.TAU * noise(i * 31 + turn * 7), away = .02 + .13 * noise(i * 17 + turn * 3), at = .1 + .4 * run;
            var lane = from.add(way.scale(Math.cos(angle) * away)).add(0, Math.sin(angle) * away, 0);
            mesh.cross(lane.add(out.scale(Math.max(.06, at - .16 * (1 - run * .6)))), lane.add(out.scale(at)), .0045, i % 3 == 0 ? VIOLET : PALE, there * (float) Math.sin(run * Math.PI) * .8F);
        }
    }

    /** Both halves clash, and there is nowhere to go but up, down, ahead and back. */
    private void clash(ArcaneMesh mesh, Vec3 heart, double size, float age) {
        for (int bite : new int[]{TOUCH, TOUCH + 4, TOUCH + 10, TOUCH + 16, MEET}) {
            float since = age - bite, last = bite == MEET ? 12 : 7;
            if (since <= 0 || since >= last) { continue; }
            float run = since / last, out = ProceduralPlayerPose.outCubic(run), fade = 1 - run;
            boolean end = bite == MEET;
            for (int i = 0; i < (end ? 3 : 1); i++) { mesh.ring(heart, way, UP, size * (end ? .7 : .85) + (end ? 5.5 - i * 1.3 : 1.1) * out, i, 52, (end ? .3 : .1) * fade + .02, i == 1 ? VIOLET : PALE, .9F * fade); }
            if (!end) { continue; }
            for (int i = 0; i < 26; i++) {
                double angle = Math.TAU * (i + .7 * noise(i)) / 26, reach = size * .6 + (2.5 + 5 * noise(i + 9)) * out;
                var way = this.way.scale(Math.cos(angle)).add(0, Math.sin(angle), 0);
                mesh.line(heart.add(way.scale(Math.max(size * .5, reach * (.35 + .6 * run)))), heart.add(way.scale(reach)), across, .06 * fade + .01, i % 3 == 0 ? VIOLET : PALE, fade);
            }
        }
    }

    /** Down, all of it. */
    private void blow(ArcaneMesh mesh, float age) {
        double wide = crater();
        if (age > DROP && age < SLAM + 6) {
            float fall = ease((age - DROP) / 4), fade = fall * (1 - ease((age - SLAM) / 5));
            var heart = heart(Math.min(age, SLAM));
            for (int i = 0; i < 26; i++) {
                double angle = Math.TAU * (i + noise(i)) / 26, out = Math.max(within() ? 1.5 : 0, reach * (.3 + 1.1 * noise(i + 5)));
                var low = ArcaneMesh.radial(heart, EAST, NORTH, out, angle).add(0, (noise(i + 9) - .3) * reach, 0);
                mesh.cross(low.add(0, 2.2 + 4 * noise(i + 14) * (age > LET ? 1 : fall), 0), low, .05, i % 3 == 0 ? PALE : VIOLET, fade * .75F);
            }
        }
        float since = age - SLAM;
        for (int i = 0; i < 4; i++) {
            float run = (since - i * 1.7F) / 13;
            if (run <= 0 || run >= 1) { continue; }
            mesh.ring(floor.add(0, .14 + i * .07, 0), EAST, NORTH, wide * .5 + (wide + 6) * ProceduralPlayerPose.outCubic(run), i, 64, .26 * (1 - run) + .03, i % 2 == 1 ? PALE : VIOLET, .9F * (1 - run));
        }
        // The weight stays on them for a moment.
        float held = ease(since / 4) * (1 - ease((since - 24) / 8));
        if (since <= 0 || held <= .02F) { return; }
        for (int i = 0; i < 22; i++) {
            double lane = noise(i * 17 + 3), turns = age / (6 + 4 * lane) + noise(i * 5), run = turns % 1, angle = Math.TAU * (i + noise(i * 31 + (int) turns)) / 22;
            var foot = ArcaneMesh.radial(floor, EAST, NORTH, wide * (.15 + .8 * lane), angle);
            double low = 3.2 * (1 - run * run);
            mesh.cross(foot.add(0, low + .3 + .6 * run, 0), foot.add(0, low, 0), .024, i % 3 == 0 ? PALE : VIOLET, held * (float) Math.sin(Math.PI * run) * .55F);
        }
    }

    private static int light(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at)); }

    /** Both blows are felt nearby. */
    static Vec3 shake(Vec3 viewer, float time) {
        var out = Vec3.ZERO;
        for (var scene : SCENES.values()) {
            if (scene.broken()) { continue; }
            for (int blow : new int[]{MEET, SLAM}) {
                float since = time - scene.start - blow;
                double near = 1 - viewer.distanceTo(blow == MEET ? scene.core : scene.floor) / (blow == MEET ? 24 : 44);
                if (since < 0 || since > 14 || near <= 0) { continue; }
                float left = 1 - since / 14, much = blow == MEET ? .5F : 1.5F;
                out = out.add(Mth.sin(since * 3.1F) * .7 * much * left * near, Mth.sin(since * 2.5F) * 1.6 * much * left * left * near, 0);
            }
        }
        return out;
    }
}
