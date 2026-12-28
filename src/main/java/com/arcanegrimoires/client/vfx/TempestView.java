package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.GaleLayer.Wind;
import com.arcanegrimoires.magic.VoidTempest;
import com.arcanegrimoires.net.ArcaneVisuals.WindCue;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

final class TempestView {
    private static final Map<Integer,TempestView> ACTIVE = new HashMap<>();
    private static final int MINT = 0xB9EBD1;
    private int start;
    private Vec3 heading = Vec3.ZERO;
    private int expiry, collapse = -1;

    private TempestView(int tick) { start = tick; }

    static void receive(WindCue cue, int tick) {
        if (cue.effect() == WindEffect.TEMPEST_END || cue.effect() == WindEffect.TEMPEST_RELEASE) {
            ACTIVE.remove(cue.player());
            return;
        }
        var storm = ACTIVE.computeIfAbsent(cue.player(), id -> new TempestView(tick));
        // WindCue.to carries the fixed horizontal bearing and server age in ticks.
        storm.heading = cue.to().multiply(1,0,1);
        storm.start = tick - (int)cue.to().y;
        storm.expiry = tick+16;
        if (cue.effect()==WindEffect.TEMPEST_COLLAPSE) storm.collapse = tick;
    }

    static boolean visible() { return !ACTIVE.isEmpty(); }
    static void clear() { ACTIVE.clear(); }

    static void update(ClientLevel level, int tick) {
        ACTIVE.values().removeIf(s -> tick>=s.expiry);
        ACTIVE.forEach((id,s) -> {
            if (level.getEntity(id) instanceof Player p && p.isAlive())
                s.spray(level,p.position().add(VoidTempest.orbitOffset(s.heading,tick-s.start)),tick);
        });
    }

    static void render(ClientLevel level, Wind wind, ArcaneMesh glow, Vec3 camera, int tick, float partial) {
        if (level==null) return;
        ACTIVE.forEach((id,s) -> {
            if (!(level.getEntity(id) instanceof Player player) || !player.isAlive()) return;
            Vec3 pos = player.getPosition(partial).add(VoidTempest.orbitOffset(s.heading,tick-s.start+partial));
            if (pos.distanceToSqr(camera)>96*96) return;
            wind.pose.pushPose();
            wind.pose.translate(pos.x,pos.y,pos.z);
            s.funnel(wind,glow,tick+partial,pos.distanceToSqr(camera)<4);
            wind.pose.popPose();
        });
    }

    private double form(float time) {
        double grow = Math.clamp((time-start+1)/10.,0,1);
        double squeeze = collapse<0 ? 0 : Math.clamp((time-collapse)/VoidTempest.COLLAPSE,0,1);
        return grow*(2-grow)*(1-.81*squeeze*squeeze);
    }

    private static double radius(double h, double angle, double age) {
        return 2.15 + 2.55*h + 2.27*h*h + .33*Math.sin(3*angle+age*.34+h*6)
                + .21*Math.cos(5*angle+age*.57-8*h);
    }

    private void spray(ClientLevel level, Vec3 center, int tick) {
        double age = tick-start, scale = form(tick);
        for (int i=0;i<12;i++) {
            double h = ((tick*17+i*41)%127)/127.;
            double a = age*.31+i*2.4, x = Math.cos(a), z = Math.sin(a);
            double r = radius(h,a,age)*scale;
            Vec3 p = center.add(x*r,.16+11.34*h,z*r);
            level.addParticle(i%3==0 ? ParticleTypes.GUST : ParticleTypes.CLOUD,
                    p.x,p.y,p.z,-z*.29-x*.04,.14+h*.13,x*.29-z*.04);
        }
    }

    private void funnel(Wind w, ArcaneMesh glow, float time, boolean inside) {
        var pose = w.pose;
        double age = time-start, scale = form(time);
        double rise = Math.min(1,(age+1)/10.);
        pose.pushPose();
        pose.scale((float)scale,(float)rise,(float)scale);
        // Turbulent inner wall, brighter outer ribbons. Each strand has a different pitch.
        for (int strand=0;strand<9;strand++) {
            boolean dark = strand<4;
            double phase = strand*2.4 + age*(dark ? .19 : .27+.013*(strand%3));
            int samples = dark ? 32 : 38;
            for (int i=0;i<samples;i++) {
                double h = i/(samples-1.);
                double a = phase-h*(dark ? 7.8 : 10.5+.38*(strand%3));
                double r = radius(h,a,age)*(dark ? .85 : 1.03);
                double y = .34+h*10.65+.19*Math.sin(a*2+age*.36);
                double width = r*(dark ? .34 : .37);
                double thick = dark ? 1.42 : .39+.28*Math.cos(i*.51+phase);
                double fade = (inside && y<3.5 ? .23 : 1)*(.82+.17*Math.sin(phase+i*.71));
                pose.pushPose();
                pose.translate(.72*h*Math.sin(age*.12+4*h),y,.55*h*Math.cos(age*.13+3*h));
                pose.mulPose(Axis.YP.rotation((float)-a));
                pose.translate(r,0,0);
                pose.mulPose(Axis.XP.rotation((float)Math.atan2(.37,width)));
                if (dark) {
                    w.box(0,0,0,.83,thick,width,true,fade*.62,(i+strand)%4==0 ? 0x5A7382 : 0x394D61);
                } else {
                    w.box(0,0,0,.29,thick,width,false,fade*.7);
                    if ((i+strand)%8<5)
                        w.box(.16,thick*.43,0,.12,.105,width,true,fade*.91);
                }
                pose.popPose();
            }
        }
        // Overlapping storm clouds break up the rim and silhouette above the white blades.
        for (int i=0;i<32;i++) {
            double a = i*2.4 + age*.068;
            double r = 5.38 + .76*Math.sin(i*1.7+age*.12);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation((float)-a));
            pose.translate(r,10.95+.32*Math.sin(i+age*.15),0);
            w.box(0,0,0,3.18,1.55,2.88,true,.91,i%3==0 ? 0x4D6278 : 0x303B51);
            w.box(.48,-.68,0,2.18,.65,2.45,true,.79,0x647F8E);
            if (i%3==0) w.box(.92,-.96,0,1.32,.14,2.14,false,.82);
            pose.popPose();
        }
        for (int i=0;i<9;i++) {
            double h = .1+.093*i + .053*Math.sin(age*.17+i);
            double a = age*(.265-.066*h)+i*2.4;
            double r = radius(h,a,age)+.32;
            pose.pushPose();
            pose.translate(r*Math.cos(a),h*11,r*Math.sin(a));
            Vec3 tangent = new Vec3(-Math.sin(a),.12,Math.cos(a));
            GaleView.blade(w,glow,tangent,0,(float)(Math.PI*.5+.35*Math.sin(a)),1.15F);
            pose.popPose();
        }
        pose.popPose();
    }

    static void launch(Wind w, ArcaneMesh glow, float t) {
        for (int i=0;i<3;i++) {
            double y = .22+Math.max(0,t-i*.085)*15;
            glow.circle(new Vec3(0,y,0),1+t*(4+i),t*6+i,36,i==1 ? MINT : 0xFFFFFF,.91F*(1-t));
        }
        for (int i=0;i<24;i++) {
            w.pose.pushPose();
            w.pose.mulPose(Axis.YP.rotation(i*.2617994F+t*.8F));
            w.box(1+t*(3+i%4),1+t*(9+i%7),0,.22,2+t*3,.21,i%2==0,.88*(1-t));
            w.pose.popPose();
        }
    }
}
