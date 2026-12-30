package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * What whoever calls Excalibur sees: the hands, the face, and then their own back, from where they aim for as long as they want.
 * When they let it go, the sword comes down, the light leaves from above and the pillar rises where it hits. Sneaking skips it.
 */
final class ExcaliburCinema implements CinemaScript {
    /** For whoever does not want it this time. */
    static final ExcaliburCinema SKIPPED = new ExcaliburCinema(null, 0);
    private static final int NEVER = 1 << 24;
    /** Ticks of the charge with a cut, ticks after the blow with one, and when the camera goes back to the eyes. */
    private static final float FACE = 18, BACK = 29, ABOVE = 4, FAR = 10;
    private static final int RETURNS = 28, HOME = 10;
    /** Places for the last shot: to a side, up and ahead, the last one as a part of the way to the end. */
    private static final double[][] FARS = {{8, 4.2, .5}, {6, 5, .3}, {4.6, 5.5, 0}, {3.4, 3.4, .25}, {3.2, 4.4, .05}, {3.2, 4, -.12}, {2.4, 3, -.16}, {2.2, 7, -.1}};

    private final AbstractClientPlayer player;
    private final int start;
    private int returns = NEVER, ends = NEVER, released = -1;
    private Vec3 from, front, right, goal, seat;
    private double length;
    private int near = 1;

    ExcaliburCinema(AbstractClientPlayer player, int start) {
        this.player = player;
        this.start = start;
    }

    void stop() { ends = 0; }

    /** Nothing came of it. */
    void leave(int tick) {
        if (ends != NEVER) return;
        returns = tick - start;
        ends = returns + 6;
    }

    void release(ArcaneVisuals.SaberCue cue, int tick, BlockGetter level) {
        if (ends == 0) return;
        released = tick;
        returns = tick - start + RETURNS;
        ends = returns + HOME;
        from = player.position();
        Vec3 flat = new Vec3(cue.axis().x, 0, cue.axis().z);
        front = flat.lengthSqr() < .01 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
        right = new Vec3(-front.z, 0, front.x);
        length = cue.length();
        goal = cue.origin().add(cue.axis().scale(length));
        // The side with fewer walls for each shot.
        near = open(level, chest(), first(1, 1)) >= open(level, chest(), first(1, -1)) ? 1 : -1;
        double best = -1;
        for (var place : FARS) for (int side = -1; side <= 1; side += 2) {
            Vec3 at = from.add(right.scale(side * place[0])).add(0, place[1], 0).add(front.scale(place[2] * Math.max(length, 12)));
            double score = open(level, chest(), at) + 1.4 * clear(level, chest().lerp(at, Math.max(0, open(level, chest(), at) - .05))) + (place == FARS[0] ? .06 : 0);
            if (score <= best) continue;
            best = score;
            seat = at;
        }
    }

    private Vec3 chest() { return from.add(0, 1.5, 0); }
    private Vec3 first(double t, int side) { return from.add(front.scale(2.5 + .5 * t)).add(right.scale(side * (2.5 + .3 * t))).add(0, .5 + .1 * t, 0); }

    /** How much of the light can be seen from there, and how much of the view has nothing right before the lens. */
    private double clear(BlockGetter level, Vec3 at) {
        double seen = 0, free = 0;
        Vec3 to = goal.add(0, 2, 0).subtract(at).normalize(), side = new Vec3(-to.z, 0, to.x).normalize();
        for (int i = 0; i < 5; i++) {
            Vec3 point = i < 3 ? from.add(0, 2, 0).lerp(goal, .4 + .2 * i) : goal.add(0, 2.5 + 4 * (i - 3), 0);
            if (open(level, at, point.add(at.subtract(point).normalize().scale(1.2))) > .97) seen += .2;
        }
        for (int x = -3; x <= 3; x++) for (int y = -1; y <= 1; y++)
            free += open(level, at, at.add(to.add(side.scale(x * .36)).add(0, y * .4, 0).normalize().scale(7))) / 21;
        return seen + free;
    }

    private double open(BlockGetter level, Vec3 a, Vec3 b) {
        var hit = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return a.distanceTo(hit.getLocation()) / Math.max(.01, a.distanceTo(b));
    }

    @Override public int caster() { return player == null ? -1 : player.getId(); }
    @Override public float age(float now) { return now - start; }
    @Override public int cameraReturn() { return returns; }
    @Override public int cameraEnd() { return ends; }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer viewer, BlockGetter world, float partial, float age) {
        float since = released < 0 ? -1 : age + start - released, held = age + ExcaliburItem.MIN_CHARGE;
        Vec3 shake = shake(since, held);
        if (since < 0) {
            Vec3 feet = viewer.getPosition(partial), look = viewer.getViewVector(partial), eye = viewer.getEyePosition(partial), front = Vec3.directionFromRotation(0, viewer.getViewYRot(partial));
            Vec3 side = new Vec3(-front.z, 0, front.x).scale(viewer.getMainArm() == HumanoidArm.RIGHT ? 1 : -1), chest = feet.add(0, 1.4, 0);
            if (held < FACE) {
                double t = (held - ExcaliburItem.MIN_CHARGE) / (FACE - ExcaliburItem.MIN_CHARGE);
                return SpellCinema.look(world, viewer, chest, feet.add(side.scale(1.3 - .3 * t)).add(front.scale(2.1 - .3 * t)).add(0, .4 + .35 * t, 0).add(shake), feet.add(0, 1.55 + .55 * t, 0).add(front.scale(.15)), 54, 1);
            }
            if (held < BACK) {
                // From the side of the sword: the grimoire floats at the other one.
                double t = (held - FACE) / (BACK - FACE);
                return SpellCinema.look(world, viewer, chest, feet.add(side.scale(2.1 - .25 * t)).add(front.scale(1.35 - .5 * t)).add(0, 1.35 + .15 * t, 0).add(shake), feet.add(0, 2.02 + .06 * t, 0).add(front.scale(.2)), 54, 2);
            }
            double t = SaberView.outCubic((held - BACK) / 16);
            Vec3 at = eye.subtract(look.scale(7.4 - 1.8 * t)).add(side.scale(1.5)).add(0, 1.1, 0);
            return SpellCinema.look(world, viewer, eye.add(0, .3, 0), at.add(shake), eye.add(look.scale(26)), 76, 3);
        }
        if (since < ABOVE) return SpellCinema.look(world, viewer, chest(), first(since / ABOVE, near).add(shake), from.add(0, 1.7 - .1 * since, 0).add(front.scale(.5)), 70, 4);
        if (since < FAR) {
            double t = (since - ABOVE) / (FAR - ABOVE);
            return SpellCinema.look(world, viewer, chest(), from.add(front.scale(-2.6)).add(right.scale(.6)).add(0, 11 + 3.5 * t, 0).add(shake), from.add(front.scale(Math.min(7, length * .4) + t)), 76, 5);
        }
        double t = SaberView.outCubic((since - FAR) / 18);
        return SpellCinema.look(world, viewer, chest(), seat.add(0, .9 * t, 0).add(shake), goal.add(0, 1 + 3.4 * t, 0), 74 + 6 * t, 6);
    }

    private Vec3 shake(float since, float held) {
        double power = Minecraft.getInstance().options.screenEffectScale().get()
                * (since < 0 ? .012 + .03 * Mth.clamp((held - 12) / 28, 0, 1) : since < 2 ? .03 : .32 * Math.exp((2 - since) * .13));
        double now = held * 1.9;
        return new Vec3(Math.sin(now * 1.31) * power, Math.sin(now * 1.73 + 1) * power, Math.sin(now * 1.17 + 2) * power);
    }

    /** The white of the blow. */
    void flash(GuiGraphics graphics, float age) {
        float since = released < 0 ? -1 : age + start - released;
        float white = since < 0 ? 0 : (float) Math.max(since < 1.5F ? 0 : .9 * Math.exp((1.5 - since) * 1.1), since < FAR ? 0 : Math.exp((FAR - since) * .85));
        if (Minecraft.getInstance().options.hideLightningFlash().get()) white *= .2F;
        if (white > .01F) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(255 * white) << 24 | 0xFFF4D6);
    }

    /** How to skip the scene. */
    void hint(GuiGraphics graphics, float age) {
        var client = Minecraft.getInstance();
        if (age < 4 || age >= returns) return;
        Component hint = Component.translatable("message.arcane_grimoires.colossus.skip", client.options.keyShift.getTranslatedKeyMessage());
        graphics.drawString(client.font, hint, graphics.guiWidth() - client.font.width(hint) - 8, graphics.guiHeight() - Math.round(graphics.guiHeight() * .0575F) - 4, 0xFFB8AE9C);
    }
}
