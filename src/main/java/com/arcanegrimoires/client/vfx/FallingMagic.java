package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

record FallingMagic(ArcaneVisuals.AirDrop cue, AbstractGrimoire book, int start) {
    boolean finished(int tick) { return tick - start > cue.delay() + cue.flight() + 12; }

    void render(ArcaneMesh glow, ArcaneMesh solid, float age) {
        boolean glacier = cue.form()==ArcaneVisuals.DropForm.GLACIER;
        float time = age - cue.delay() - (glacier ? 0 : 1);
        Vec3 impact = cue.impact().add(0, .08, 0);
        int color = book.color, light = SpellVisual.get(book, 0).accent();
        if (time < 0) { return; }
        if (time >= cue.flight()) {
            double after = (time - cue.flight()) / 12;
            if (after < 1) {
                VolumeMesh.burst(glow, impact, after, glacier ? 4.7 : 1.2,
                        color, light, (float) (1 - after));
            }
            return;
        }
        double progress = time / Math.max(1, cue.flight());
        Vec3 at = position(impact, progress);
        Vec3 tail = position(impact, Math.max(0, progress - .29)).add(0, .11, 0);
        switch (cue.form()) {
            case METEOR -> VolumeMesh.crystal(solid, glow, at.add(0,.76,0), at, .45, 6, age * .14, color, light, .95F);
            case GLACIER -> {
                glow.ring(impact,new Vec3(1,0,0),new Vec3(0,0,1),4.7,age*.03,36,.12,0xBDEBFF,.64F);
                VolumeMesh.crystal(solid,glow,at.add(.24,6.9,.19),at,2.08,7,age*.037,0x458DEC,0xE7FAFF,.99F);
                for (int i=0;i<7;i++) {
                    double angle = i*Math.PI*2/7+age*.037;
                    Vec3 side = new Vec3(Math.cos(angle),0,Math.sin(angle));
                    VolumeMesh.crystal(solid,glow,at.add(side.scale(2.45)).add(0,4.3+i%3,0),
                            at.add(side.scale(.73)).add(0,.4+i%2,0),.87,5,angle,0x70BCFF,0xBDEBFF,.96F);
                }
            }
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
