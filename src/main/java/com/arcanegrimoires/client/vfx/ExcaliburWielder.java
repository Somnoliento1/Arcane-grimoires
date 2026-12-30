package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.client.vfx.SaberView.Brush;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.arcanegrimoires.client.vfx.SaberView.ease;

/** Whoever holds Excalibur up or has just let it go: how they stand, where the sword is, the light that it gathers and the scene that they see. */
public final class ExcaliburWielder {
    private static final Map<Integer, ExcaliburWielder> WIELDERS = new HashMap<>();
    /** Ticks until the server is taken to have said no, ticks that the sword needs to come down, and how high it starts, in radians. */
    private static final int WAIT = 10;
    private static final float FALL = 2.6F, RAISED = 1.75F, LETS_GO = 30;
    private static final double SEEN_FROM = 72, LONG = 20;
    /** In the space of what a hand holds: the middle of the fist, and how far in front of it the model of the sword is, for each hand. */
    private static final Vector3f FIST = new Vector3f(0, -.125F, .03F);
    private static final float AHEAD_RIGHT = .165F, AHEAD_LEFT = .053F;
    /** Along the sword: where the first hand takes it, right under the guard, where the blade starts, and its point. */
    private static final float HOLD = -.05F, HEEL = .08F, TIP = 1.39F;

    private final AbstractClientPlayer player;
    /** When they started to call the light, when they stopped and when it was let go, or -1. */
    private int began, stopped = -1, released = -1;
    private float charge;
    private ArcaneVisuals.SaberCue cue;
    private Vec3 heel, way;
    private float seen = -100;
    private ExcaliburCinema cinema;

    private ExcaliburWielder(AbstractClientPlayer player, int began) {
        this.player = player;
        this.began = began;
    }

    static void tick(ClientLevel level, int tick) {
        for (var player : level.players()) {
            if (!ExcaliburItem.isCharging(player) || player.isInvisible()) continue;
            var known = WIELDERS.get(player.getId());
            if (known == null || known.stopped >= 0 || known.player != player) {
                if (known != null && known.cinema != null) known.cinema.stop();
                var next = new ExcaliburWielder(player, tick - player.getTicksUsingItem());
                WIELDERS.put(player.getId(), next);
                if (clip() != null) CasterGesture.play(player, next.new Raise(), next.began);
            }
        }
        WIELDERS.values().removeIf(wielder -> !wielder.update(tick));
    }

    private boolean update(int tick) {
        if (player.isRemoved() || !player.isAlive() || WIELDERS.get(player.getId()) != this) {
            if (cinema != null) cinema.stop();
            return false;
        }
        if (stopped < 0) {
            if (ExcaliburItem.isCharging(player)) charge = Math.min(tick - began, ExcaliburItem.FULL_CHARGE);
            else stopped = tick;
        }
        var client = Minecraft.getInstance();
        if (player == client.player) {
            boolean skips = client.options.keyShift.isDown();
            if (skips && cinema == null) cinema = ExcaliburCinema.SKIPPED;
            if (skips) cinema.stop();
            if (cinema == null && stopped < 0 && tick - began >= ExcaliburItem.MIN_CHARGE && !player.isPassenger() && !player.isFallFlying()) cinema = new ExcaliburCinema(player, tick);
            if (cinema != null && released < 0 && stopped >= 0 && tick - stopped > WAIT) cinema.leave(tick);
        }
        return stopped < 0 || tick - (released < 0 ? stopped + WAIT : released) < 40;
    }

    /** The server has let the light go. */
    static void release(ArcaneVisuals.SaberCue cue, int tick, ClientLevel level) {
        if (!(level.getEntity(cue.boss()) instanceof AbstractClientPlayer player)) return;
        var wielder = WIELDERS.computeIfAbsent(player.getId(), id -> new ExcaliburWielder(player, tick - ExcaliburItem.MIN_CHARGE));
        wielder.cue = cue;
        wielder.released = tick;
        if (wielder.stopped < 0) wielder.stopped = tick;
        if (clip() != null) CasterGesture.play(player, wielder.new Strike(), tick);
        if (wielder.cinema != null) wielder.cinema.release(cue, tick, level);
    }

    static void clear() { WIELDERS.clear(); }
    static boolean visible() { return !WIELDERS.isEmpty(); }

    /** The scene of whoever is playing. */
    static List<ExcaliburCinema> scenes() {
        var own = Minecraft.getInstance().player;
        var wielder = own == null ? null : WIELDERS.get(own.getId());
        return wielder == null || wielder.cinema == null || wielder.cinema == ExcaliburCinema.SKIPPED ? List.of() : List.of(wielder.cinema);
    }

    /** From 0 to 1, how much light a player had when they let it go. */
    static float gathered(int id) {
        var wielder = WIELDERS.get(id);
        return wielder == null ? .5F : Mth.clamp((wielder.charge - ExcaliburItem.MIN_CHARGE) / (ExcaliburItem.FULL_CHARGE - ExcaliburItem.MIN_CHARGE), 0, 1);
    }

    /** From 0 to 1, how dark it is around the eyes because somebody takes the light. */
    static float dusk(Vec3 eye, float partial) {
        float dusk = 0, now = ArcaneScene.now() + partial;
        for (var wielder : WIELDERS.values()) {
            float near = Mth.clamp(2 - (float) wielder.player.position().distanceTo(eye) / 32, 0, 1);
            if (near <= 0) continue;
            float most = ease((Math.min(now, wielder.stopped < 0 ? now : wielder.stopped) - wielder.began - 5) / 28);
            float left = wielder.stopped < 0 ? 1 : 1 - ease(wielder.released < 0 ? (now - wielder.stopped - WAIT) / 12 : (now - wielder.released - 14) / 22);
            dusk = Math.max(dusk, near * most * left);
        }
        return dusk;
    }

    // The body.

    private static BlenderClip clip() { return BlenderClip.of("excalibur", "excalibur"); }

    private abstract class Gesture implements CasterGesture.Motion {
        @Override public BlenderClip clip() { return ExcaliburWielder.clip(); }
        @Override public boolean mirrored() { return player.getMainArm() == HumanoidArm.LEFT; }
        final float hold() { return player.getMainHandItem().getItem() instanceof ExcaliburItem ? 1 : 0; }
    }

    /** Up, and then it stays there, trembling. */
    private final class Raise extends Gesture {
        @Override public float frame(float age) {
            int up = clip().mark("carga"), holds = clip().mark("sostiene"), turn = clip().mark("sostiene fin") - holds;
            return age < holds - up ? up + age : holds + (age - (holds - up)) % turn;
        }
        @Override public float weight(float age) {
            float out = stopped < 0 ? 0 : (began + age - stopped - (hold() > 0 ? WAIT : 0)) / 5;
            return ease(age / 5) * (1 - ease(out));
        }
        @Override public boolean done(float age) { return stopped >= 0 && began + age - stopped > WAIT + 5; }
    }

    private final class Strike extends Gesture {
        @Override public float frame(float age) { return clip().mark("suelta") + Math.min(age, clip().mark("suelta fin") - clip().mark("suelta")); }
        @Override public float weight(float age) { return hold() * (1 - ease((age - LETS_GO + 6) / 6)); }
        @Override public boolean done(float age) { return age > LETS_GO; }
    }

    /** How much the sword points to where the beam goes, from 0 to 1. */
    static float aiming(Player player, float partial) {
        var wielder = WIELDERS.get(player.getId());
        if (wielder == null || wielder.released < 0) return 0;
        float age = ArcaneScene.now() + partial - wielder.released;
        return ease(age / FALL) * (1 - ease((age - LETS_GO + 6) / 6));
    }

    /** Turns the sword in the hand as in the animation, and takes note of where it is. */
    public static void grip(LivingEntity entity, HumanoidArm arm, PoseStack stack) {
        var wielder = WIELDERS.get(entity.getId());
        if (wielder == null || wielder.player != entity || arm != wielder.player.getMainArm() || clip() == null || clip().part("sword") == null) return;
        float now = ArcaneScene.now() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), age = now - wielder.began;
        var raise = wielder.new Raise();
        var hand = clip().part("sword");
        float frame = raise.frame(age), bends = hand.at(BlenderClip.RX, frame), rolls = hand.at(BlenderClip.RZ, frame), weight = raise.weight(age);
        if (wielder.released >= 0) {
            var strike = wielder.new Strike();
            float since = now - wielder.released, blend = ease(since / 2);
            frame = strike.frame(since);
            bends = Mth.lerp(blend, bends, hand.at(BlenderClip.RX, frame));
            rolls = Mth.lerp(blend, rolls, hand.at(BlenderClip.RZ, frame));
            weight = strike.weight(since);
        }
        if (weight <= 0) return;
        if (arm == HumanoidArm.LEFT) rolls = -rolls;
        // The fists close around the hilt: a sword is always held in front of the hand, and with both of them that would leave it in the air.
        float ahead = arm == HumanoidArm.LEFT ? AHEAD_LEFT : AHEAD_RIGHT;
        stack.translate(FIST.x * weight, FIST.y * weight, FIST.z * weight);
        stack.mulPose(Axis.XP.rotation(bends * weight));
        stack.mulPose(Axis.ZP.rotation(rolls * weight));
        stack.translate(0, -HOLD * weight, -ahead * weight);
        var pose = stack.last().pose();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 heel = eye.add(new Vec3(pose.transformPosition(new Vector3f(0, HEEL, ahead)))), tip = eye.add(new Vec3(pose.transformPosition(new Vector3f(0, TIP, ahead))));
        // A player is also drawn in the inventory, and there the place means nothing.
        if (heel.distanceToSqr(entity.position()) > 16) return;
        wielder.heel = heel;
        wielder.way = tip.subtract(heel).normalize();
        wielder.seen = now;
    }

    // The light.

    static void render(Brush brush, float partial) {
        for (var wielder : WIELDERS.values()) if (!wielder.player.isInvisible() && wielder.player.distanceToSqr(brush.eye()) < SEEN_FROM * SEEN_FROM) wielder.draw(brush, partial);
    }

    private void draw(Brush brush, float partial) {
        float now = ArcaneScene.now() + partial, age = now - began, since = released < 0 ? -1 : now - released;
        Vec3 feet = player.getPosition(partial), look = player.getViewVector(partial);
        Vec3 flat = Vec3.directionFromRotation(0, player.getViewYRot(partial));
        boolean unseen = player == Minecraft.getInstance().player && !Minecraft.getInstance().gameRenderer.getMainCamera().isDetached();
        // Whoever looks from their own eyes sees it leave their hand upwards.
        boolean known = !unseen && heel != null && now - seen < .5F;
        double hand = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 hilt = known ? heel : feet.add(0, player.getEyeHeight() + (unseen ? .12 : .45), 0).add(flat.scale(unseen ? .8 : .35)).add(new Vec3(-flat.z, 0, flat.x).scale(hand * (unseen ? .5 : .1)));
        Vec3 up = known ? way : new Vec3(flat.x * .1, 1, flat.z * .1).normalize();
        float went = since < 0 ? 0 : ease((since - 1) / 7), quits = stopped >= 0 && released < 0 ? ease((now - stopped - WAIT) / 6) : 0;
        float held = Math.min(age, stopped < 0 ? ExcaliburItem.FULL_CHARGE : charge);
        float gathered = ease(held / 14) * (1 - went) * (1 - quits), grown = ease((held - 5) / (ExcaliburItem.FULL_CHARGE - 5)) * (1 - quits);
        Vec3 floor = feet.add(0, .05, 0);
        double length = 1.4 + (LONG - 1.4) * grown, wide = .35 + 2 * grown;
        if (since < 0) {
            // What goes to the sword would cross in front of their eyes while they aim.
            ExcaliburLight.gather(brush, floor, unseen ? null : hilt, up, length, now, gathered, grown);
            ExcaliburLight.blade(brush, hilt, up, length, wide, now, gathered);
            if (held >= ExcaliburItem.FULL_CHARGE && stopped < 0) {
                // It is whole: a wave says so, once.
                float full = (age - ExcaliburItem.FULL_CHARGE) / 12;
                ExcaliburLight.burst(brush, floor.add(0, .05, 0), 8, full, 77, 1);
            }
            if (!scenes().isEmpty() && player == Minecraft.getInstance().player) aim(brush, look, now, ease((held - 24) / 8));
            return;
        }
        ExcaliburLight.gather(brush, floor, null, up, length, now, gathered, grown);
        if (since > 5.5F || cue == null) return;
        Vec3 axis = cue.axis().normalize(), over = SaberView.across(axis).cross(axis);
        double down = RAISED * (1 - Math.pow(Mth.clamp(since / FALL, 0, 1), 1.7)), before = RAISED * (1 - Math.pow(Mth.clamp((since - 1.5F) / FALL, 0, 1), 1.7));
        Vec3 falling = axis.scale(Math.cos(down)).add(over.scale(Math.sin(down)));
        float left = 1 - ease((since - FALL) / 2);
        ExcaliburLight.fan(brush, hilt, axis, over, before, down, length, left);
        ExcaliburLight.blade(brush, hilt, falling, length, wide, now, left);
    }

    /** Where it would hit, for whoever aims from behind their own back. */
    private void aim(Brush brush, Vec3 look, float now, float strength) {
        if (strength <= 0) return;
        Vec3 eye = player.getEyePosition(), end = SpellCinema.clip(player.level(), Minecraft.getInstance().player, eye, eye.add(look.scale(28)));
        Vec3 to = brush.eye().subtract(end).normalize(), side = SaberView.across(to), up = side.cross(to);
        double size = Math.max(.35, brush.eye().distanceTo(end) * .045);
        ExcaliburLight.thorns(brush.colors(), end, side, up, size * .78, size, size * .16, 16, now * .05, 5, ExcaliburLight.FLAME, .2F * strength, strength);
        brush.ring(end, side, up, size * .84, size * .12, SaberView.WHITE, strength, 0, Mth.TWO_PI);
        for (int i = 0; i < 4; i++) {
            Vec3 ray = ArcaneMesh.radial(Vec3.ZERO, side, up, size, i * Mth.HALF_PI);
            brush.paint().stroke(end.add(ray.scale(1.2)), end.add(ray.scale(1.75)), size * .14, ExcaliburLight.YELLOW, strength, 0);
        }
    }
}
