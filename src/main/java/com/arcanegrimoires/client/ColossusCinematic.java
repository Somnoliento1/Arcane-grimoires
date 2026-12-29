package com.arcanegrimoires.client;

import com.arcanegrimoires.coliseum.ColossusEntity;
import com.arcanegrimoires.coliseum.ColossusPose;
import com.arcanegrimoires.coliseum.ColossusPose.Act;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The camera of the colossus: its entrance, and the tremors of its blows. Sneaking skips the entrance. */
public final class ColossusCinematic {
    private static final double SEEN_FROM = 44;
    private static final int BACK = 162, END = 178;
    /** Tick, where the camera is, what it looks at. A repeated tick is a cut. Lengths as in ColossusPose. */
    private static final double[][] SHOTS = {
            {0, 7, 1.7, -12.5, 0, .6, 0}, {30, 5.6, 1.5, -10.6, 1.4, 1.6, -1.6},
            {30, 6.4, 1.2, -8.8, 3.2, 3, -3}, {55, 7.4, 1.4, -9.6, 2, 2.2, -3.4},
            {55, -6.8, 1.2, -9.4, -2.8, 3, -3}, {76, -7.6, 1.6, -10.6, -1, 2, -2},
            {76, 3.6, 1.1, -13.5, 0, 1, -1}, {118, 3, 1.3, -14.6, 0, 6.4, -2.5}, {131, 2.8, 1.5, -14.8, 0, 7.2, -1.5},
            {131, 2.4, 2.6, -11.6, 0, 6.5, -2}, {END, 3, 2.4, -13.2, 0, 6.3, -2}};

    private static ColossusEntity boss;
    private static boolean skipped;
    private static float bars;

    public record Shot(Vec3 position, float yaw, float pitch, boolean whole) {}

    private ColossusCinematic() {}

    static void tick(Minecraft client) {
        if (client.level == null || client.player == null) { boss = null; return; }
        ColossusEntity near = null;
        for (ColossusEntity each : client.level.getEntitiesOfClass(ColossusEntity.class, client.player.getBoundingBox().inflate(SEEN_FROM)))
            if (near == null || client.player.distanceToSqr(each) < client.player.distanceToSqr(near)) near = each;
        if (near != boss) {
            boss = near;
            // Whoever arrives halfway through keeps their own eyes.
            skipped = near == null || near.act() != Act.EMERGE || near.actTick() > 12;
        }
        if (boss != null && boss.act() == Act.EMERGE && client.options.keyShift.isDown() && boss.actTick() > 5) skipped = true;
        bars = Mth.approach(bars, active() && boss.actTick() < BACK ? 1 : 0, .09F);
        if (active() && boss.actTick() < 4) {
            // The player wakes up from it facing the boss.
            Vec3 way = boss.position().add(0, 5, 0).subtract(client.player.getEyePosition());
            client.player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            client.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        }
    }

    public static boolean active() {
        var player = Minecraft.getInstance().player;
        return boss != null && !boss.isRemoved() && !skipped && boss.act() == Act.EMERGE && boss.actTick() < END
                && player != null && player.isAlive() && !player.isSpectator();
    }

    /** Between the camera and its own place, or null when there is nothing to show. */
    public static Shot shot(Vec3 home, float yaw, float pitch, float partial) {
        if (!active()) return null;
        double tick = boss.actTick() + partial;
        int i = 1;
        while (i < SHOTS.length - 1 && (tick >= SHOTS[i][0] || SHOTS[i][0] == SHOTS[i - 1][0])) i++;
        double[] a = SHOTS[i - 1], b = SHOTS[i];
        double f = Mth.clamp((tick - a[0]) / (b[0] - a[0]), 0, 1);
        f = f * f * (3 - 2 * f);
        Vec3 at = boss.world(new Vec3(Mth.lerp(f, a[1], b[1]), Mth.lerp(f, a[2], b[2]), Mth.lerp(f, a[3], b[3])));
        Vec3 to = boss.world(new Vec3(Mth.lerp(f, a[4], b[4]), Mth.lerp(f, a[5], b[5]), Mth.lerp(f, a[6], b[6])));
        Vec3 way = to.subtract(at);
        float shotYaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), shotPitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        float back = (float) Mth.clamp((tick - BACK) / (END - BACK), 0, 1);
        back = back * back * (3 - 2 * back);
        return new Shot(at.lerp(home, back), Mth.rotLerp(back, shotYaw, yaw), Mth.lerp(back, shotPitch, pitch), at.lerp(home, back).distanceToSqr(home) > 20);
    }

    /** Degrees of yaw and pitch. */
    public static Vec3 shake(Vec3 eye, float partial) {
        if (boss == null || boss.isRemoved()) return Vec3.ZERO;
        double t = boss.actTick() + partial, power = switch (boss.act()) {
            case EMERGE -> Mth.clamp(t / 30, 0, 1) * (t < 116 ? .35 : 0) + jolt(t, 29, 1.2) + jolt(t, 45, 1.8) + jolt(t, 56, 1.2) + jolt(t, 70, 1.8)
                    + (t > 136 && t < 166 ? 1.3 * Math.min(1, (166 - t) / 14) : 0);
            case SLAM -> jolt(t, ColossusPose.SLAM_HIT, 2.6);
            case QUAKE -> jolt(t, ColossusPose.QUAKE_HIT, 4);
            case ROAR -> t > 14 && t < 46 ? 1.1 * Math.min(1, (46 - t) / 12) : 0;
            case DAZE -> jolt(t, 15, 1.4);
            case KNOCKOUT -> jolt(t, ColossusPose.KNOCKOUT_DOWN, 3);
            case DEATH -> jolt(t, 62, 3.6) + (t > 66 ? .4 : 0);
            default -> 0;
        };
        power *= Mth.clamp(1.25 - eye.distanceTo(boss.position()) / 40, 0, 1) * Minecraft.getInstance().options.screenEffectScale().get();
        double age = boss.tickCount + partial;
        return new Vec3(Math.sin(age * 2.7) * power * .7, Math.sin(age * 3.3 + 1) * power, 0);
    }

    private static double jolt(double tick, double at, double power) { return tick < at ? 0 : power * Math.exp((at - tick) * .2); }

    static void bars(GuiGraphics graphics) {
        if (bars <= .01F) return;
        int height = Math.round(graphics.guiHeight() * .11F * bars);
        graphics.fill(0, 0, graphics.guiWidth(), height, 0xFF000000);
        graphics.fill(0, graphics.guiHeight() - height, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
        if (!active() || boss.actTick() > 100 || height < 12) return;
        var font = Minecraft.getInstance().font;
        Component hint = Component.translatable("message.arcane_grimoires.colossus.skip", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage());
        graphics.drawString(font, hint, graphics.guiWidth() - font.width(hint) - 8, graphics.guiHeight() - height / 2 - 4, 0xFFB8AE9C);
    }
}
