package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

record FallingMagic(ArcaneVisuals.AirDrop cue, AbstractGrimoire book, int start) {
    private static final Vec3 DOWN = new Vec3(0, -1, 0);

    boolean finished(int tick) { return tick - start > cue.delay() + cue.flight() + 12; }

    void render(ArcaneMesh glow, ArcaneMesh solid, float age) {
        float time = age - cue.delay() - 1;
        Vec3 impact = cue.impact().add(0, .08, 0);
        int color = book.color, light = SpellVisual.get(book, 0).accent();
        if (time < 0) { return; }
        if (time >= cue.flight()) {
            double after = (time - cue.flight()) / 12;
            if (after < 1) {
                VolumeMesh.burst(glow, impact, after, cue.form() == ArcaneVisuals.DropForm.EXECUTIONER ? 3.4 : 1.2,
                        color, light, (float) (1 - after));
            }
            return;
        }
        double progress = time / Math.max(1, cue.flight());
        Vec3 at = position(impact, progress);
        Vec3 tail = position(impact, Math.max(0, progress - .29)).add(0, .11, 0);
        switch (cue.form()) {
            case SPELLBLADE -> VolumeMesh.blade(solid, glow, at, DOWN, 1.23, .17, age * .064 + impact.x, color, light, .88F);
            case EXECUTIONER -> VolumeMesh.blade(solid, glow, at, DOWN, 5.25, .68, .50, color, light, .93F);
            case METEOR -> VolumeMesh.crystal(solid, glow, at.add(0,.76,0), at, .45, 6, age * .14, color, light, .95F);
            case GLACIER -> VolumeMesh.crystal(solid, glow, at.add(.24,3.1,.19), at, .62, 5, age * .037, color, light, .88F);
            case SKY_BOLT -> VolumeMesh.arc(glow, impact.add(cue.launchOffset()), at, (int) (age / 2) + book.color,
                    .16, color, light, .99F);
        }
        if (cue.form() != ArcaneVisuals.DropForm.SKY_BOLT) {
            Vec3 crest = at.lerp(tail, .51).add(.19 * Math.sin(age * .45), .08, .11 * Math.cos(age * .28));
            glow.ribbon(t -> t < .5 ? at.lerp(crest, t * 2) : crest.lerp(tail, t * 2 - 1),
                    3, new Vec3(.7, 0, .7), .14, color, light, .76F);
        }
    }

    private Vec3 position(Vec3 impact, double progress) {
        double p = Mth.clamp(progress, 0, 1);
        Vec3 launch = cue.launchOffset();
        return impact.add(launch.x * (1 - p), launch.y * (1 - p * p), launch.z * (1 - p));
    }
}
