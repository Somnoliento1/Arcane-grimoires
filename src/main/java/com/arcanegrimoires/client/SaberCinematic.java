package com.arcanegrimoires.client;

import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.boss.SaberBossEntity.Action;
import com.arcanegrimoires.client.vfx.ArcaneScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** The camera of the duel with Saber: when she arrives, and the first time she calls Excalibur. Sneaking skips it. */
public final class SaberCinematic {
    private static final double SEEN_FROM = 48;
    /** The shots are framed for this angle, whatever the player has chosen for theirs. */
    public static final double FOV = 46;

    /** Tick of the animation, where the camera is and what it looks at: to her left, up and to her front. A repeated tick is a cut.
     *  @param back the tick from which it returns to the eyes of the player, where it is at the last one */
    private record Scene(Action action, int back, double[]... shots) {
        double end() { return shots[shots.length - 1][0]; }
    }

    private static final Scene[] SCENES = {
            new Scene(Action.ARRIVAL, 64,
                    new double[]{0, -2.8, .45, 5.4, 0, 1.5, 0}, new double[]{25, -1.9, .6, 4.1, 0, 1, 0},
                    new double[]{25, 1.9, .7, 1.9, 0, .95, .1}, new double[]{41, 1.35, 1.3, 1.75, 0, 1.36, .05},
                    new double[]{41, .42, 1.42, 1.35, .02, 1.43, 0}, new double[]{57, .2, 1.44, 1.1, .02, 1.44, 0},
                    new double[]{57, 2.4, .8, 2.9, 0, 1, .2}, new double[]{78, 2.9, 1.3, 4.6, 0, 1.1, .2}),
            new Scene(Action.EXCALIBUR, 56,
                    new double[]{0, 1.55, 1.2, 1.35, 0, 1.34, .15}, new double[]{13, 1.45, 1.4, .95, 0, 1.46, .2},
                    new double[]{13, -1.5, .3, 2.7, 0, 1.45, .1}, new double[]{35, -1.9, .35, 3.4, 0, 2.1, 0},
                    new double[]{35, -7, 1.1, 5.2, 0, 3.4, 0}, new double[]{56, -8.4, 2.2, 6.6, 0, 6.2, 0},
                    new double[]{76, -7, 3, 9, 0, 4.6, 0})};

    private static SaberBossEntity saber;
    private static int serial;
    private static Scene scene;
    /** On which side of her each shot is, and how much of its distance has nothing in the way. */
    private static double[] sides, frees;
    /** The shot that is being shown, and whether the player would be in the way. */
    private static int shown;
    private static boolean alone;
    private static boolean skipped;
    private static float bars;

    private SaberCinematic() {}

    static void tick(Minecraft client) {
        var player = client.player;
        if (client.level == null || player == null) {
            saber = null;
            scene = null;
            return;
        }
        SaberBossEntity near = null;
        for (var each : client.level.getEntitiesOfClass(SaberBossEntity.class, player.getBoundingBox().inflate(SEEN_FROM)))
            if (each.rival() == player.getId()) near = each;
        if (near != saber || near != null && near.serial() != serial) {
            saber = near;
            scene = null;
            skipped = false;
            if (near != null) {
                serial = near.serial();
                // Whoever arrives halfway through keeps their own eyes.
                for (var each : SCENES) if (near.isScene() && near.action() == each.action && near.clipTime(0) < 12) scene = each;
            }
            if (scene != null) scout();
        }
        if (active() && client.options.keyShift.isDown() && saber.clipTime(0) > 6) skipped = true;
        bars = Mth.approach(bars, active() && saber.clipTime(0) < scene.back + 6 ? 1 : 0, .09F);
        if (active() && saber.clipTime(0) < scene.back) {
            // The player comes out of it looking at her.
            Vec3 way = saber.getEyePosition().subtract(player.getEyePosition());
            player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        }
    }

    public static boolean active() {
        var player = Minecraft.getInstance().player;
        return scene != null && !skipped && saber != null && !saber.isRemoved() && saber.action() == scene.action && saber.clipTime(0) < scene.end()
                && player != null && player.isAlive() && !player.isSpectator();
    }

    /** Between the camera and its own place, or null when there is nothing to show. */
    public static ColossusCinematic.Shot shot(Vec3 home, float yaw, float pitch, float partial) {
        if (!active()) return null;
        double tick = saber.clipTime(partial);
        var shots = scene.shots;
        int i = 1;
        while (i < shots.length - 1 && (tick >= shots[i][0] || shots[i][0] == shots[i - 1][0])) i++;
        double f = Mth.clamp((tick - shots[i - 1][0]) / (shots[i][0] - shots[i - 1][0]), 0, 1);
        f = f * f * (3 - 2 * f);
        Vec3 to = place(shots[i - 1], shots[i], f, 4, sides[i], partial);
        Vec3 at = to.add(place(shots[i - 1], shots[i], f, 1, sides[i], partial).subtract(to).scale(frees[i]));
        Vec3 way = to.subtract(at);
        float shotYaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), shotPitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        float back = home(partial);
        Vec3 eye = at.lerp(home, back);
        if (shown != i) {
            shown = i;
            alone = false;
            var body = Minecraft.getInstance().player.getBoundingBox().inflate(2);
            for (int k = 0; k <= 4; k++) alone |= body.contains(place(shots[i - 1], shots[i], k / 4.0, 1, sides[i], partial));
            alone |= i == shots.length - 1;
        }
        return new ColossusCinematic.Shot(eye, Mth.rotLerp(back, shotYaw, yaw), Mth.lerp(back, shotPitch, pitch), !alone);
    }

    /** How much of the way back to the eyes of the player the camera has gone. */
    public static float home(float partial) {
        float back = (float) Mth.clamp((saber.clipTime(partial) - scene.back) / (scene.end() - scene.back), 0, 1);
        return back * back * (3 - 2 * back);
    }

    /** A point between two shots, seen from her. @param from 1 for the camera and 4 for what it looks at */
    private static Vec3 place(double[] a, double[] b, double f, int from, double side, float partial) {
        Vec3 front = Vec3.directionFromRotation(0, Mth.rotLerp(partial, saber.yBodyRotO, saber.yBodyRot)), left = new Vec3(front.z, 0, -front.x);
        return saber.getPosition(partial).add(left.scale(Mth.lerp(f, a[from], b[from]) * side)).add(0, Mth.lerp(f, a[from + 1], b[from + 1]), 0)
                .add(front.scale(Mth.lerp(f, a[from + 2], b[from + 2])));
    }

    /** Puts every shot on the side of her where fewer walls and columns are in the way, and nearer if there still are. */
    private static void scout() {
        var shots = scene.shots;
        shown = 0;
        sides = new double[shots.length];
        frees = new double[shots.length];
        for (int i = 1; i < shots.length; i++) {
            for (double side : new double[]{1, -1}) {
                double free = 1;
                for (int k = 0; k <= 6; k++) free = Math.min(free, free(place(shots[i - 1], shots[i], k / 6.0, 4, side, 1), place(shots[i - 1], shots[i], k / 6.0, 1, side, 1)));
                if (free > frees[i] + .05) {
                    frees[i] = free;
                    sides[i] = side;
                }
            }
        }
    }

    private static double free(Vec3 from, Vec3 to) {
        var hit = saber.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, saber));
        double whole = from.distanceTo(to);
        return Mth.clamp((from.distanceTo(hit.getLocation()) - (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 0 : .35)) / whole, .1, 1);
    }

    static void overlay(GuiGraphics graphics, float partial) {
        float glare = ArcaneScene.saberGlare(partial);
        if (glare > .01F) {
            int middle = Math.round(95 * glare) << 24 | 0xFFF0B8, edge = Math.round(185 * glare) << 24 | 0xFFB83A, half = graphics.guiHeight() / 2;
            graphics.fillGradient(0, 0, graphics.guiWidth(), half, edge, middle);
            graphics.fillGradient(0, half, graphics.guiWidth(), graphics.guiHeight(), middle, edge);
        }
        if (bars <= .01F) return;
        int height = Math.round(graphics.guiHeight() * .11F * bars);
        graphics.fill(0, 0, graphics.guiWidth(), height, 0xFF000000);
        graphics.fill(0, graphics.guiHeight() - height, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
        if (!active() || saber.clipTime(0) > scene.back || height < 12) return;
        var client = Minecraft.getInstance();
        Component hint = Component.translatable("message.arcane_grimoires.colossus.skip", client.options.keyShift.getTranslatedKeyMessage());
        graphics.drawString(client.font, hint, graphics.guiWidth() - client.font.width(hint) - 8, graphics.guiHeight() - height / 2 - 4, 0xFFB8AE9C);
    }
}
