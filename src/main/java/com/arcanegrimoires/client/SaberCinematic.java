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
    /** Degrees that a shot can turn around her when something is in the way. The near ones keep to the first, so that they still show her face. */
    private static final double[] TURNS = {0, -15, 15, -30, 30, -45, 45, 60, 80, 100};
    private static final int NEAR_TURNS = 5;
    /** Towards the player, where she turns to: the camera does not go along with her while she does. */
    private static Vec3 front = Vec3.ZERO;
    /** What is shown between two cuts: on which side of her, how far it is turned away from her front, and how much of its distance has nothing in the way. */
    private static int first, last;
    private static double side, turn, free;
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
            if (scene != null) {
                Vec3 way = player.position().subtract(near.position());
                front = way.horizontalDistance() < .1 ? Vec3.directionFromRotation(0, near.yBodyRot) : new Vec3(way.x, 0, way.z).normalize();
                first = last = shown = 0;
            }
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
        if (i < first || i > last) scout(i);
        Vec3 to = place(i, f, 4, side, 0, partial);
        Vec3 at = to.add(place(i, f, 1, side, turn, partial).subtract(to).scale(free));
        Vec3 way = to.subtract(at);
        float shotYaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), shotPitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        float back = home(partial);
        Vec3 eye = at.lerp(home, back);
        if (shown != i) {
            shown = i;
            alone = false;
            var body = Minecraft.getInstance().player.getBoundingBox().inflate(2);
            for (int k = 0; k <= 4; k++) alone |= body.contains(place(i, k / 4.0, 1, side, turn, partial));
            alone |= i == shots.length - 1;
        }
        return new ColossusCinematic.Shot(eye, Mth.rotLerp(back, shotYaw, yaw), Mth.lerp(back, shotPitch, pitch), !alone);
    }

    /** How much of the way back to the eyes of the player the camera has gone. */
    public static float home(float partial) {
        float back = (float) Mth.clamp((saber.clipTime(partial) - scene.back) / (scene.end() - scene.back), 0, 1);
        return back * back * (3 - 2 * back);
    }

    /** A point on the way to a shot, seen from her. @param from 1 for the camera and 4 for what it looks at */
    private static Vec3 place(int shot, double f, int from, double side, double turn, float partial) {
        double[] a = scene.shots[shot - 1], b = scene.shots[shot];
        double x = Mth.lerp(f, a[from], b[from]) * side, z = Mth.lerp(f, a[from + 2], b[from + 2]);
        double angle = Math.toRadians(turn) * Math.signum(x), cos = Math.cos(angle), sin = Math.sin(angle);
        return saber.getPosition(partial).add(new Vec3(front.z, 0, -front.x).scale(x * cos + z * sin)).add(0, Mth.lerp(f, a[from + 1], b[from + 1]), 0)
                .add(front.scale(z * cos - x * sin));
    }

    private static boolean isCut(int shot) { return shot < 1 || shot >= scene.shots.length || scene.shots[shot][0] == scene.shots[shot - 1][0]; }

    /** Puts what comes until the next cut where fewer walls and columns are in the way: on one side of her or the other, turned around her, and nearer if there still are. */
    private static void scout(int shot) {
        first = last = shot;
        while (!isCut(first - 1)) first--;
        while (!isCut(last + 1)) last++;
        Vec3 chest = saber.position().add(0, 1.2, 0), home = Minecraft.getInstance().player.getEyePosition();
        int most = Math.hypot(scene.shots[shot][1], scene.shots[shot][3]) > 5 ? TURNS.length : NEAR_TURNS;
        double best = -1;
        for (double left : new double[]{1, -1}) for (int t = 0; t < most; t++) {
            double open = 1, seen = 1, way = 0;
            for (int i = first; i <= last; i++) for (int k = 0; k <= 6; k++) {
                Vec3 eye = place(i, k / 6.0, 1, left, TURNS[t], 1);
                open = Math.min(open, free(place(i, k / 6.0, 4, left, 0, 1), eye));
                seen = Math.min(seen, free(chest, eye));
                if (i == scene.shots.length - 1 && k == 3) way = free(home, eye);
            }
            double score = open * .7 + seen * .3 + way * .15 - Math.abs(TURNS[t]) * .002 - (left < 0 ? .03 : 0);
            if (score <= best) continue;
            best = score;
            side = left;
            turn = TURNS[t];
            free = open;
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
