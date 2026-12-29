package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ContinentalFault;
import com.arcanegrimoires.magic.TerracottaColossus;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Falla Continental as its caster sees it: the fist that breaks the ground, the crack running away along the floor, a
 * victim falling to the bottom, and the walls slamming shut from behind the caster. Everybody else only sees the body move.
 */
final class FaultCinema implements CinemaScript {
    private static final int RAISED = 12, TAIL = 4, RETURN = 14;
    /** How long before the walls meet the caster opens the arms to pull them together. */
    private static final int REACH = 13;
    private static final float KNEEL = .7F;

    /** Rotations of torso, right arm, left arm, right leg, left leg and head, and how far the whole body sinks. */
    private record Stance(float[] turn, float sink) {
        static Stance of(double sink, double... turn) {
            var values = new float[18];
            for (int i = 0; i < turn.length; i++) { values[i] = (float) turn[i]; }
            return new Stance(values, (float) sink);
        }

        Stance blend(Stance to, float t) {
            var mixed = new float[18];
            for (int i = 0; i < mixed.length; i++) { mixed[i] = Mth.lerp(t, turn[i], to.turn[i]); }
            return new Stance(mixed, Mth.lerp(t, sink, to.sink));
        }
    }

    private static final Stance
            GATHER = Stance.of(.16, .34, .42, .03, .62, 0, .34, -.95, .35, -.12, .42, .05, .08, -.46, -.05, -.08, .05, -.3, 0),
            RAISE = Stance.of(-.42, -.24, -.34, 0, -2.84, 0, .34, -.5, 0, -1.05, .62, .04, .06, -.5, -.04, -.08, .22, .15, 0),
            STRIKE = Stance.of(KNEEL, .98, .12, .04, -.3, 0, .1, 1.05, 0, -.62, 1.18, .05, .12, -1.2, -.05, -.14, .3, 0, 0),
            HOLD = Stance.of(KNEEL - .03, .9, .06, .02, -.34, 0, .12, .8, 0, -.5, 1.14, .05, .12, -1.16, -.05, -.14, -.32, 0, 0),
            SPREAD = Stance.of(.06, -.14, 0, 0, -1.5, 1.2, 0, -1.5, -1.2, 0, .26, .05, .07, -.3, -.05, -.07, -.05, 0, 0),
            CLOSE = Stance.of(.12, .24, 0, 0, -1.5, -.34, 0, -1.5, .34, 0, .3, .05, .07, -.36, -.05, -.07, -.08, 0, 0);

    private final int caster;
    private final StoneView.Rift rift;
    private LivingEntity victim;
    private Vec3 fallen;
    private int prey = -1;
    private double lift = -1;

    FaultCinema(int caster, StoneView.Rift rift) {
        this.caster = caster;
        this.rift = rift;
    }

    @Override public int caster() { return caster; }
    @Override public float age(float now) { return now - rift.start; }
    @Override public int cameraReturn() { return over() ? 0 : last().shut + TAIL; }
    @Override public int cameraEnd() { return cameraReturn() + RETURN; }

    private StoneView.Gap first() { return rift.gaps.getFirst(); }
    private StoneView.Gap last() { return rift.gaps.getLast(); }

    /** Over when nothing of the crack is left, for instance because the caster died before the blow. */
    boolean over() { return rift.gaps.isEmpty(); }

    List<BlockState> layers() { return first().layers; }

    Vec3 heading() {
        var gaps = rift.gaps;
        return gaps.size() < 2 ? first().heading : gaps.get(Math.min(8, gaps.size() - 1)).at.subtract(first().at).multiply(1, 0, 1).normalize();
    }

    /** The middle of the crack at any step, also before its first one. Smoothed, because a camera hates corners. */
    private Vec3 path(double step) {
        Vec3 sum = Vec3.ZERO;
        for (int i = -2; i <= 2; i++) { sum = sum.add(point(step + i)); }
        return sum.scale(.2);
    }

    private Vec3 point(double step) {
        var gaps = rift.gaps;
        int top = gaps.size() - 1;
        if (step <= 0) { return first().at.add(heading().scale(step)); }
        if (step >= top) { return last().at.add(last().heading.scale(step - top)); }
        int low = (int) step;
        return gaps.get(low).at.lerp(gaps.get(low + 1).at, step - low);
    }

    /** Who will be seen falling: somebody on the way, neither too close to the caster nor at the very end. */
    private void choose(LocalPlayer player) {
        if (prey >= 0) { return; }
        var gaps = rift.gaps;
        prey = Math.max(1, Math.min(gaps.size() - 3, 15));
        double best = 1000;
        for (int i = Math.min(5, gaps.size() - 1); i < gaps.size(); i++) {
            var gap = gaps.get(i);
            for (var body : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(gap.at, gap.at).inflate(gap.half + .5, 2.5, gap.half + .5),
                    found -> found.isAlive() && found.getId() != caster && !(found instanceof TerracottaColossus))) {
                double cost = Math.abs(i - 14) + body.position().subtract(gap.at).horizontalDistance() * 2;
                if (cost < best) {
                    best = cost;
                    prey = i;
                    victim = body;
                }
            }
        }
    }

    /** When the view drops to the bottom of the crack. */
    private float drop() {
        return Math.max(ContinentalFault.LEAD + Math.min(11, rift.gaps.size() * .5F), rift.gaps.get(Math.min(prey, rift.gaps.size() - 1)).open + 1.5F);
    }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        if (over()) { return null; }
        Vec3 feet = player.getPosition(partial), way = heading(), side = new Vec3(-way.z, 0, way.x);
        ChronostasisCamera.Shot shot;
        if (age < ContinentalFault.LEAD) { shot = blow(player, world, feet, way, side, age); }
        else {
            choose(player);
            float pull = first().shut - REACH + 3;
            shot = age < Math.min(drop(), pull) ? chase(player, world, side, age)
                    : age < pull ? bottom(player, world, partial, age, pull)
                    : slam(player, world, feet, way, side, age - pull);
        }
        float hit = age - ContinentalFault.STRIKE;
        Vec3 shake = StoneView.shake(shot.position(), StoneView.time(partial)).scale(1.15);
        if (hit > 0) { shake = shake.add(new Vec3(Math.sin(age * 3.1), Math.sin(age * 2.6 + 1), 0).scale(2.4 * Math.exp(-hit * .33))); }
        return new ChronostasisCamera.Shot(shot.position(), shot.yaw() + (float) shake.x, Mth.clamp(shot.pitch() + (float) shake.y, -89, 89),
                shot.fov(), shot.plane(), 0);
    }

    /** Low in front of the caster, following the fist up and then down to the ground. */
    private ChronostasisCamera.Shot blow(LocalPlayer player, BlockGetter world, Vec3 feet, Vec3 way, Vec3 side, float age) {
        float in = ProceduralPlayerPose.inOutSine(age / RAISED), down = ProceduralPlayerPose.cubic((age - RAISED - 1) / (ContinentalFault.STRIKE - RAISED));
        Vec3 eye = feet.add(way.scale(3.6 - .6 * in + .3 * down)).add(side.scale(1.5 - .25 * in)).add(0, .95 - .5 * in + .1 * down, 0);
        Vec3 look = feet.add(way.scale(.2 + .5 * down)).add(0, 1.15 + .5 * in - 1.05 * down, 0);
        return SpellCinema.look(world, player, feet.add(0, 1.2, 0), eye, look, 46 + 6 * in + 2 * down, 1);
    }

    /** Past the caster and along the floor, right behind the ground that is giving in. */
    private ChronostasisCamera.Shot chase(LocalPlayer player, BlockGetter world, Vec3 side, float age) {
        float front = age - ContinentalFault.LEAD, settle = ProceduralPlayerPose.inOutSine(front / 9);
        double step = front * .97 - 6.4;
        Vec3 floor = path(step);
        Vec3 eye = floor.add(side.scale(Mth.lerp(settle, 2.1, .4))).add(0, Mth.lerp(settle, 2.2, 2.65), 0);
        return SpellCinema.look(world, player, floor.add(0, 1.6, 0), eye, path(step + 7).add(0, .15, 0), 72 + 8 * settle, 2);
    }

    /** From the coals, up at whoever comes down. */
    private ChronostasisCamera.Shot bottom(LocalPlayer player, BlockGetter world, float partial, float age, float end) {
        float t = age - drop(), drift = ProceduralPlayerPose.inOutSine(t / Math.max(10, end - drop()));
        Vec3 rim = path(prey);
        if (lift < 0) {
            // Where the ground steps up the floor does too.
            Vec3 floor = path(prey - 4.4).add(0, -ContinentalFault.DEPTH + .55, 0), way = rim.subtract(floor).multiply(1, 0, 1).normalize();
            for (lift = 0; lift < 1.5 && blocked(world, floor.add(0, lift, 0), way); ) { lift += .25; }
        }
        Vec3 eye = path(prey - 4.4 + 1.3 * drift).add(0, -ContinentalFault.DEPTH + .55 + lift + .5 * drift, 0);
        if (victim != null && victim.isAlive() && !victim.isRemoved()) { fallen = victim.getPosition(partial).add(0, victim.getBbHeight() * .6, 0); }
        Vec3 look = fallen != null && fallen.distanceTo(rim) < 9 ? fallen : rim.add(0, -1.8, 0);
        // Never straight at a body on the floor: the rim and a strip of sky tell how deep this is.
        look = new Vec3(look.x, Math.max(look.y, rim.y - 2.35), look.z);
        return SpellCinema.look(world, player, new Vec3(eye.x, rim.y - .3, eye.z), eye, look, 82 - 8 * drift, 3);
    }

    private static boolean blocked(BlockGetter world, Vec3 eye, Vec3 way) {
        Vec3 side = new Vec3(-way.z, 0, way.x);
        for (double ahead = -.4; ahead < 2.5; ahead += .9) {
            for (double across = -.5; across < 1; across += .5) {
                if (!world.getBlockState(BlockPos.containing(eye.add(way.scale(ahead)).add(side.scale(across)).add(0, -.3, 0))).isAir()) { return true; }
            }
        }
        return false;
    }

    /** Nobody but the caster and the one the shot is about may stand right against the lens. */
    static boolean covers(Entity body, double x, double y, double z) {
        var client = Minecraft.getInstance();
        if (body == client.player || client.player == null || !SpellCinema.running() || body.distanceToSqr(x, y - body.getBbHeight() * .5, z) > 7) { return false; }
        var scene = StoneView.fault(client.player.getId());
        if (scene == null || scene.over() || body == scene.victim) { return false; }
        float age = scene.age(StoneView.time(0));
        return age >= ContinentalFault.LEAD && age < scene.cameraReturn();
    }

    /** Behind the caster, whose hands bring both sides together. */
    private ChronostasisCamera.Shot slam(LocalPlayer player, BlockGetter world, Vec3 feet, Vec3 way, Vec3 side, float t) {
        float rise = ProceduralPlayerPose.inOutSine(t / 24);
        Vec3 eye = feet.subtract(way.scale(3.8 + 3 * rise)).add(side.scale(1.9 - .5 * rise)).add(0, 3.3 + 2.3 * rise, 0);
        return SpellCinema.look(world, player, feet.add(0, 1.9, 0), eye, path(Math.min(rift.gaps.size() * .5, 6 + 4 * rise)).add(0, -.6, 0), 58 + 6 * rise, 4);
    }

    /** Loose ground that floats up around the caster until the blow. */
    void gather(Consumer consumer, Vec3 feet, float age) {
        float hit = age - ContinentalFault.STRIKE;
        if (over() || age < 2 || hit > 7) { return; }
        Vec3 way = heading();
        double front = Math.atan2(way.z, way.x);
        for (int i = 0; i < 13; i++) {
            // None of them between the caster and whoever looks from the front.
            double angle = front + 1.15 + i * 2.4 % (2 * Math.PI - 2.3), far = 1.1 + (i * 37 % 11) * .14;
            double rise = ProceduralPlayerPose.inOutSine((age - 2 - i * .5F) / 11) * (.45 + (i * 53 % 11) * .13);
            if (hit > 0) { rise = Math.max(0, rise * (1 - hit * hit / 16)); }
            if (rise <= 0) { continue; }
            consumer.stone(feet.add(Math.cos(angle) * far, rise, Math.sin(angle) * far), .09 + (i * 29 % 11) * .014, age * .09F + i, i);
        }
    }

    /** Local rock that closes around the fist, piece by piece, until the blow breaks it. */
    void gauntlet(Consumer consumer, float age) {
        if (over()) { return; }
        float broken = Mth.clamp((age - ContinentalFault.STRIKE - 1) / 2, 0, 1);
        for (int i = 0; i < 6; i++) {
            float grown = ProceduralPlayerPose.outCubic((age - 3 - i * 1.1F) / 4) * (1 - broken);
            if (grown <= .03F) { continue; }
            double angle = i * 1.26;
            // The arm hangs from its shoulder, in sixteenths, with the hand at 10. Pieces fly in from further out.
            double out = i == 0 ? 0 : 2.1 + 9 * (1 - Math.min(1, grown * 1.1));
            consumer.stone(new Vec3(-1 + Math.cos(angle) * out, 8.6 + (i == 0 ? 0 : 1.3 * Math.sin(i * 2.1)), Math.sin(angle) * out).scale(1 / 16.0),
                    (i == 0 ? .37 : .19 + .03 * (i % 3)) * grown, i * .8F + .2F, i);
        }
    }

    interface Consumer { void stone(Vec3 at, double size, float spin, int index); }

    @Override
    public void cues(LocalPlayer player, float from, float to) {
        if (BlackHoleCinema.crossed(from, to, 0)) { player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1, .6F); }
        if (BlackHoleCinema.crossed(from, to, RAISED - 4)) { player.playNotifySound(SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, .9F, .55F); }
        if (rift.gaps.isEmpty()) { return; }
        if (BlackHoleCinema.crossed(from, to, first().shut - REACH + 2)) { player.playNotifySound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, .9F, .5F); }
    }

    /** The body of any caster, for everyone who sees it. */
    static boolean pose(HumanoidModel<?> model, Player player, float partial) {
        var scene = StoneView.fault(player.getId());
        if (scene == null) { return false; }
        float age = scene.age(StoneView.time(partial)), weight = scene.weight(age);
        if (weight <= 0) { return false; }
        var stance = scene.stance(age);
        float x = model.body.xRot, y = model.body.yRot, z = model.body.zRot;
        ModelPart[] parts = {model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg, model.head};
        for (int i = 0; i < parts.length; i++) {
            parts[i].xRot = Mth.lerp(weight, parts[i].xRot, stance.turn[i * 3]);
            parts[i].yRot = Mth.lerp(weight, parts[i].yRot, stance.turn[i * 3 + 1]);
            parts[i].zRot = Mth.lerp(weight, parts[i].zRot, stance.turn[i * 3 + 2]);
        }
        ProceduralPlayerPose.carry(model, x, y, z);
        return true;
    }

    static boolean root(Player player, PoseStack stack, float yaw, float partial) {
        var scene = StoneView.fault(player.getId());
        if (scene == null) { return false; }
        float age = scene.age(StoneView.time(partial)), weight = scene.weight(age);
        if (weight <= 0) { return false; }
        Vec3 way = scene.heading();
        float turn = Mth.wrapDegrees(yaw - (float) Math.toDegrees(Math.atan2(-way.x, way.z)));
        stack.translate(0, -scene.stance(age).sink * weight, 0);
        stack.mulPose(Axis.YP.rotationDegrees(turn * weight));
        return true;
    }

    private float weight(float age) {
        if (over() || age < 0) { return 0; }
        return ProceduralPlayerPose.outCubic(age / 4) * (1 - ProceduralPlayerPose.inOutSine((age - first().shut - 9) / 9));
    }

    private Stance stance(float age) {
        float strike = ContinentalFault.STRIKE, pull = first().shut - REACH;
        if (age < RAISED + 2) { return GATHER.blend(RAISE, ProceduralPlayerPose.cubic((age - 4) / (RAISED - 5))); }
        if (age < strike) {
            float t = (age - RAISED - 2) / (strike - RAISED - 2);
            return RAISE.blend(STRIKE, t * t);
        }
        if (age < pull) { return STRIKE.blend(HOLD, ProceduralPlayerPose.inOutSine((age - strike - 3) / 8)); }
        float opened = ProceduralPlayerPose.cubic((age - pull) / (REACH - 3)), shut = (age - first().shut + 3) / 3;
        return HOLD.blend(SPREAD, opened).blend(CLOSE, shut <= 0 ? 0 : Math.min(1, shut * shut));
    }
}
