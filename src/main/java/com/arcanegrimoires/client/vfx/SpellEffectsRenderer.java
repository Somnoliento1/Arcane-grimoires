package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.function.DoubleFunction;

final class SpellEffectsRenderer {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private final ArcaneMesh m, dark;
    private final Vec3 start, feet, end, ground, forward, side;
    private final double time, phase;
    private final float alpha;
    private final int color, light;
    private final AbstractGrimoire book;

    private SpellEffectsRenderer(ArcaneMesh m, ArcaneMesh dark, ArcaneScene.CastView view, float age, Vec3 caster) {
        this.m = m;
        this.dark = dark;
        Vec3 origin = caster != null && followsCaster(view.visual.shape()) ? caster : view.cue.origin();
        start = origin.add(0, -.24, 0);
        feet = start.add(0, -1.25, 0);
        Vec3 aim = view.cue.facing();
        forward = new Vec3(aim.x, 0, aim.z).lengthSqr() > .0001 ? new Vec3(aim.x, 0, aim.z).normalize() : SOUTH;
        side = new Vec3(forward.z, 0, -forward.x);
        end = view.cue.target();
        ground = view.cue.contact() ? end.add(0, -.82, 0) : end.add(0, .05, 0);
        time = age - view.visual.charge();
        phase = Mth.clamp(time / (view.visual.duration() - view.visual.charge()), 0, 1);
        alpha = (float) ((1 - Math.pow(phase, 2.8)) * Mth.clamp((time + 2) / 4, .1, 1));
        color = view.book.color;
        light = view.visual.accent();
        book = view.book;
    }

    static void render(ArcaneMesh m, ArcaneMesh dark, ArcaneScene.CastView view, float partial, Vec3 caster) {
        float age = view.age(partial);
        var fx = new SpellEffectsRenderer(m, dark, view, age, caster);
        if (view.impact) {
            float fade = 1 - age / 14;
            if (fade <= 0) { return; }
            VolumeMesh.burst(fx.m, fx.end.add(0, -.30, 0), age / 14, view.cue.heavy() ? 1.65 : .83,
                    fx.color, fx.light, fade * .81F);
        } else {
            fx.draw(view, age, partial);
        }
    }

    private static boolean followsCaster(SpellVisual.Shape shape) {
        return switch (shape) {
            case SOMERSAULT, PRESSURE_RINGS, DRILL, GRANITE, SURF_WAVE, WATER_SHIELD, MIST,
                    ELECTRIC_CAGE, THUNDER_BODY, PLASMA, PETALS, BARK_ROSES, ICE_CROWN, SHIELDS, WEAPON_HALO,
                    SHADOW_MERGE, TENTACLES, CONSTELLATION, TIME_CLOCK, GRAVITY_FLIGHT,
                    ORBITAL_ROCKS, ITEM_ORBIT -> true;
            default -> false;
        };
    }

    private void draw(ArcaneScene.CastView view, float age, float partial) {
        if (alpha <= .005F) { return; }
        if (time < 0) {
            float charge = ProceduralPlayerPose.outCubic(age / view.visual.charge());
            Vec3 hand = start.add(forward.scale(.56)).add(side.scale(.27)).add(0, -.14, 0);
            RunicSeal.draw(m, book, hand, side, UP, .19 + .27 * charge, age * 3, .74F * charge);
            return;
        }
        if ((view.visual.motion() == SpellVisual.Motion.AURA || view.visual.motion() == SpellVisual.Motion.GUARD) && time < 49) {
            float presence = (float) (initial(6) * (1 - Mth.clamp((time - 29) / 20, 0, 1)));
            RunicSeal.draw(m, book, feet.add(0, .09, 0), EAST, SOUTH, .89 + .35 * initial(22), -age * 1.7, presence * .67F);
            RunicSeal.draw(m, book, start.add(forward.scale(.39)).add(side.scale(.37)), side, UP,
                    .33, age * 2.2, presence * .54F);
        }
        switch (view.visual.shape()) {
            case WIND_SLASH -> slash(1.5, .83, .19);
            case SOMERSAULT -> { helix(feet, .84, 3.0, 1.8, 2, false); wave(feet, 3.2, 2); }
            case REPULSION -> { sphere(feet.add(0, .9, 0), .7 + 4 * initial(16), 1); wave(feet, 6, 3); }
            case TORNADO -> vortex(ground, 2.6, 5, false, 3);
            case WIND_BLADES -> stream(20, .92, .06, .34);
            case PRESSURE_RINGS -> { for (int i = 0; i < 3; i++) { orbit(feet.add(0,.62 + i * .47,0), .92 + i*.12, 1, i, 36); } }
            case DRILL -> helix(start, .92, 6, 3.8, 3, true);
            case HURRICANE -> { vortex(ground, 10, 12, true, 5); wave(ground, 15, 3); }
            case ROCK_THROW -> crystal(travel(.78), .54, .48, 5, true);
            case SEISMIC -> { wave(feet, 7, 3); fissure(feet, 6, 5, .39); }
            case GRANITE -> plates(start, 6, .62, .42, true);
            case STALAGMITES -> stoneSpikes();
            case STONE_PRISON -> cage(ground.add(0, 1.1, 0), 1.65 - .58 * initial(12), 1.22, true);
            case GOLEM -> construct(ground, 1.25, false);
            case HAMMER -> fallingWeapon(ground, 13, true);
            case FISSURE -> { fissure(feet, 30, 19, .44); wave(ground, 7, 3); }
            case PRESSURE_JET -> { } // Individual server-synchronized jets are rendered by PressureBurstView.
            case SURF_WAVE -> waterWall(feet.add(forward.scale(initial(18) * 3)), 3.7, 1.45, 3);
            case WATER_SHIELD -> { }
            case WATER_PRISON -> { }
            case WATER_DRAGON -> { }
            case MIST -> { } // Sustained, anchored mist is rendered by MistCurtainClient.
            case ABYSSAL_VORTEX -> { }
            case INVERTED_SEA -> { }
            case CHAIN_LIGHTNING -> chainLightning(view, partial);
            case ELECTRIC_BLINK -> { bolt(start, end, 9, .3); silhouettes(feet, 3, 1.1); }
            case ELECTRIC_CAGE -> { sphere(start, 1.55, 1); for (int i = 0; i < 7; i++) { bolt(feet, around(start,1.48,i*.90,.7),5,.13); } }
            case THUNDER_SPEARS -> spearFan(start.add(0, .6, 0), 5, true);
            case ELECTRIC_GRID -> { for(int i=0;i<12;i++) { bolt(feet, around(feet, 8, i * Math.PI/6, .05),8,.21); } wave(feet, 8, 3); }
            case THUNDER_BODY -> column(feet, 5, 1.15, 5, true);
            case ORBITAL_BOLT -> skySeals(ground, 14, 2.65);
            case PLASMA -> { sphere(start, 3 + initial(18), 2); for (int i=0;i<8;i++) { int n = i + (int)(time/3)*8; bolt(start, around(start, 5 + noise(n)*4, n*2.4, noise(n+9)*6-2),6,.34); } }
            case THORNS -> spearFan(start, 8, false);
            case VINE -> whip(start, end, .78, .14, 9);
            case PETALS -> { flower(feet, 2.0, 9); sphere(start, 1.20, 1); }
            case ROOTS -> { sigil(ground, 3); tendrils(ground, 3.5, false); }
            case SPORES -> { vortex(ground, 4.1, 2.4, true, 5); flower(ground, 2.6, 11); }
            case BARK_ROSES -> { plates(start, 7, .69, .46, true); flower(start.add(0, .5, 0), .95, 7); }
            case BRANCH_WOLF -> construct(ground.add(side.scale(.8)), 1.05, true);
            case WORLD_TREE -> { } // EdenScene renders the synchronized domain.
            case ICICLE -> { Vec3 p=travel(.9); weapon(p, forward, 1.8, .26, false); slash(.9, .09, .11); }
            case ICE_BRIDGE -> { for(int i=0;i<12;i++){ Vec3 p=feet.add(forward.scale(.78*i)); m.ring(p,EAST,SOUTH,.58,time*.018,6,.055,color,alpha*.85F); } }
            case ICE_MIRROR -> { m.ring(start.add(forward.scale(.73)), side, UP, 1.20, Math.PI / 6, 6, .095, light, alpha); sigil(start.add(forward.scale(.71)), .79); }
            case FREEZE_NOVA -> { wave(feet, 8, 4); for(int i=0;i<12;i++){ crystal(around(feet, 8*initial(22), i*.524, .2),.26,.46,5,false); } }
            case BLIZZARD -> vortex(ground, 6.7, 5.2, true, 5);
            case ICE_CROWN -> { orbit(start.add(0, .91, 0), .76, 1, 1, 22); for(int i=0;i<7;i++){ crystal(around(start,.76,i*.898+time*.14,.93),.13,.45,4,false); } }
            case ICE_PRISM -> {
                VolumeMesh.crystal(dark, m, end.add(0,-1.1,0), end.add(0,1.6 * initial(13),0), 1.28 * initial(13),
                        6, .35, color, light, alpha * .72F);
                if (phase > .79) { wave(ground, 6, 3); }
            }
            case AURORA -> { skySeals(ground, 13, 9.2); wings(ground.add(0, 12, 0), 9, 8, false); }
            case DAGGER -> { weapon(travel(.90), forward, 1.3, .23, true); slash(.85, .23, .12); }
            case SWORD_STEP -> { weapon(end, UP, 1.55, .19, true); bolt(start, end, 9, .08); }
            case SHIELDS -> { for(int i=0;i<4;i++){ Vec3 p=around(start, 1.17, i*Math.PI/2+time*.12, .10*Mth.sin(i)); m.ring(p, p.subtract(start).cross(UP).normalize(), UP, .51,.78,5,.075,light,alpha); } }
            case GUILLOTINE -> skySeals(ground, 14, 2.2);
            case SWORD_RAIN -> skySeals(ground, 11, 5.4);
            case WEAPON_HALO -> { for(int i=0;i<12;i++){ double a=i*Math.PI/11; weapon(start.add(side.scale(Math.cos(a)*1.85)).add(forward.scale(-.54)).add(0,Math.sin(a)*1.64,0),side.scale(Math.cos(a)).add(0,Math.sin(a),0),.88+i%3*.22,.15,true); } }
            case EXCALIBUR -> slash(6, .10, .21);
            case SWORD_FOREST -> { for(int i=0;i<36;i++){ Vec3 p=around(ground, 1+noise(i)*10, i*2.399, 0); weapon(p, UP, initial(18+i%7)*(.6+noise(i+8)*2.1), .09,true); } gear(ground.add(0,9,0),5); }
            case DARK_SLASH -> slash(2.3, -.54, .24);
            case SHADOW_MERGE -> { shadowDisc(feet, 1.40); helix(feet,.83,.35,2.0,3,false); }
            case TENTACLES -> tendrils(feet, 1.75, true);
            case CHAINS -> {
                tendrils(ground, 2.0, true);
                for (int i = 0; i < 5; i++) { chain(around(ground, 2.4, i * 1.257, 0), end); }
            }
            case BLACK_HOLE -> hole(end, 1.32, false);
            case CLONE -> silhouettes(feet, 2, 1.9);
            case DARK_RIFT -> { slash(3.7, .22, .17); portal(end,1.85,true); }
            case ECLIPSE -> { Vec3 moon=feet.add(forward.scale(15)).add(0,16,0); disk(moon,side,UP,5.3); m.ring(moon,side,UP,5.7,time*.01,54,.18,light,alpha); wave(feet,24,4); }
            case SPACE_ORB -> { hole(travel(.93),.58,false); slash(.7,.15,.10); }
            case PORTALS -> { portal(feet.add(forward.scale(2.2)).add(0,.81,0),1.31,false); portal(end.add(0,.95,0),1.31,false); }
            case DEFLECTION -> { portal(start.add(forward.scale(.77)),.99,false); portal(end.add(forward.scale(1.35)),.81,false); }
            case COORDINATE_CUBE -> cage(ground.add(0,2,0),3.21,2.1,false);
            case BANISH -> { hole(end, Math.max(.17, 1.38*(1-initial(27))),false); helix(ground, .81, 2.36, 3.2, 2, false); }
            case CONSTELLATION -> { sphere(start,.91,1); constellation(start,1.28); }
            case SINGULARITY -> hole(end, 1.95, true);
            case BIG_BANG -> { cage(ground.add(0,3,0),6*initial(21)+1,5.5,false); sphere(ground.add(0,2.8,0),2+initial(25)*15,4); wave(ground,25,4); }
            case AGE_RAY -> {
                bolt(start,end,5,.06);
                clock(end,1.02,false,true);
                agingBranches(view, partial);
            }
            case REWIND -> { arc(t -> end.lerp(start,t).add(side.scale(.52*Math.sin(t*6))).add(0,.4,0), .16); silhouettes(feet,4,1.9); }
            case TEMPORAL_LOOP, ASTRO_CLOCK -> { }
            case WEIGHT_PALM -> { for(int i=0;i<4;i++){ orbit(ground.add(0, (4-i)*.65*(1-initial(19)),0), 1.15-i*.12,1,time*.11,36); } }
            case GRAVITY_FLIGHT -> { helix(feet,.66,.8,1.7,2,false); orbit(feet,.88,1,.28,32); }
            case ORBITAL_ROCKS -> { for(int i=0;i<6;i++){ Vec3 p=around(start,1.35,i*Math.PI/3+time*.17,Math.sin(i+time*.14)*.27); crystal(p,.23,.32,5,true); } }
            case INVERSION -> { for(int i=0;i<8;i++){ Vec3 p=around(ground,3.4,i*.785,initial(25)*5); weapon(p,UP,1.02,.18,false); } }
            case GRAVITY_DOME -> { wave(ground,9,4); for(int i=0;i<5;i++){ orbit(ground.add(0, .15+i*.34, 0), 8-i*.94,1,i,52); } }
            case ITEM_ORBIT -> { vortex(feet,2.6,1.7,false,3); for(int i=0;i<10;i++){ crystal(around(start,1.8,i*.628-time*.19,.14*i-.6),.075,.12,4,true); } }
            case PLANET -> { Vec3 center=travel(.85).add(0, (1-initial(35))*2.3,0); crystal(center,1.5,2.2,7,true); sphere(center,1.82,1); }
            case LENS -> { hole(ground.add(0,8,0),3.2,true); if(phase>.64) { column(ground,6.8,1.4,3,false); wave(ground,12,4); } }
        }
    }

    private double initial(double ticks) { return Mth.clamp(time / ticks, 0, 1); }
    private Vec3 travel(double portion) { return start.lerp(end, Mth.clamp(phase / portion, 0, 1)); }
    private static double noise(int n) { double k = Math.sin(n*127.1 + 31.7)*43758.5453; return k - Math.floor(k); }
    private Vec3 around(Vec3 center, double r, double a, double y) { return ArcaneMesh.radial(center, EAST, SOUTH, r, a).add(0,y,0); }
    private void arc(DoubleFunction<Vec3> path, double width) { m.ribbon(path,8,UP,width,color,light,alpha); }
    private void sigil(Vec3 p, double r) { RunicSeal.draw(m, book, p, EAST, SOUTH, r, time * 1.4, alpha * .72F); }
    private void sphere(Vec3 p, double r, int repeat) {
        m.sphere(p,r,time*.056,color,light,alpha*.72F);
        if(repeat > 1){ for(int i=1;i<repeat;i++){ orbit(p.add(0,(i-repeat/2.0)*r*.33,0),r*(1 +i*.055),1,i,32); } }
    }
    private void orbit(Vec3 p,double radius,int direction,double offset,int segments){
        m.circle(p,radius,direction*time*.16+offset,segments,color,alpha*.72F);
        for(int i=0;i<4;i++){
            double a=direction*time*.16+offset+i*Math.PI/2;
            m.line(around(p,radius,a-.14,0),around(p,radius,a+.14,0),UP,.077,light,alpha);
        }
    }
    private void wave(Vec3 p,double r,int layers) {
        for(int i=0;i<layers;i++){
            double progress=Mth.clamp(phase*1.45-i*.1,0,1);
            m.ring(p.add(0,.08+i*.13,0),EAST,SOUTH,.35+r*progress,time*.042*(-1+i%2*2),54,.085-i*.012,
                    i%2==0?color:light,alpha*(float)(1-progress*.65));
        }
    }
    private void stream(int count,double spread,double width,double bend){
        for(int i=0;i<count;i++){
            double fan=(i-(count-1)*.5)/Math.max(1,count-1)*spread*5;
            double launch = Mth.clamp(phase*1.8 - (i%5)*.07,0,1);
            Vec3 p = start.lerp(end,launch).add(side.scale(fan*launch)).add(0,(noise(i)-.4)*spread,0);
            Vec3 tail=p.subtract(forward.scale(.8+width*3));
            arc(t -> tail.lerp(p,t).add(side.scale(bend*Math.sin(t*4.8+fan+time*.13))).add(0,bend*Math.sin(t*Math.PI),0),width);
        }
    }
    private void slash(double radius,double tilt,double width){
        Vec3 center=travel(.82);
        m.ribbon(t -> center.add(side.scale(Math.sin((t-.5)*2.2)*radius)).add(0,(t-.5)*tilt*radius,0)
                .add(forward.scale(Math.cos((t-.5)*2.2)*radius*.49)),10,forward,width,color,light,alpha);
    }
    private void whip(Vec3 a,Vec3 b,double width,double core,int oscillations){
        arc(t -> a.lerp(b,t).add(side.scale(Math.sin(t*oscillations+time*.31)*Math.sin(t*Math.PI)*width))
                .add(0,Math.sin(t*Math.PI)*(.71+Math.cos(t*7-time*.23)*width),0),core);
    }
    private void helix(Vec3 base,double radius,double height,double coils,int strands,boolean horizontal){
        for(int i=0;i<strands;i++){
            double spin=time*.23+i*Mth.TWO_PI/strands;
            m.ribbon(t -> {
                double a=t*Mth.TWO_PI*coils+spin;
                double r=radius*(.44+.56*t);
                return horizontal ? base.add(forward.scale(t*height)).add(side.scale(r*Math.cos(a))).add(0,r*Math.sin(a),0)
                        : around(base,r,a,t*height);
            },10,horizontal?side:UP,.16,color,light,alpha);
        }
    }
    private void vortex(Vec3 base,double radius,double height,boolean wideTop,int strands){
        for(int i=0;i<strands;i++){
            double a=i*Mth.TWO_PI/strands + time*.16*(i%2==0?1:-1);
            arc(t -> around(base,radius*(wideTop?.24+t*.76:1-.69*t), a+t*12.5, t*height), .095+radius*.018);
        }
        sigil(base,radius*.7);
    }
    private void wall(Vec3 center,double width,double height,int pillars,boolean stones){
        for(int i=0;i<pillars;i++){
            Vec3 p=center.add(side.scale(width*(i/(pillars-1.0)-.5)));
            if(stones){ crystal(p.add(0,height*.39,0),width/pillars*.64,height,4,true); }
            else { column(p,height*(.72+noise(i)*.28)*initial(8),width/pillars*.61,2,false); }
        }
    }
    private void waterWall(Vec3 center,double width,double height,int rows){
        for(int i=0;i<rows;i++){
            double band=i/(rows-1.0);
            arc(t -> center.add(side.scale((t-.5)*width)).add(forward.scale(band*.9+Math.sin(t*8+time*.26)*.40))
                    .add(0,band*height+Math.sin(t*13+time*.24)*.42,0), .11+band*.13);
        }
    }
    private void column(Vec3 base,double height,double radius,int pillars,boolean bolts){
        if(height<.05){return;}
        for(int i=0;i<pillars;i++){
            Vec3 p=around(base,radius*.72,i*Mth.TWO_PI/pillars,0);
            if(bolts){ bolt(p,p.add(0,height,0),9,radius*.36); }
            else { arc(t -> around(p,radius*.4,t*8+time*.35,t*height), .115+radius*.18); }
        }
    }
    private void wings(Vec3 spine,double span,int feathers,boolean vertical){
        for(int wing : new int[]{-1,1}){
            for(int i=0;i<feathers;i++){
                double h=i/(double)feathers;
                m.ribbon(t -> spine.add(side.scale(wing*t*span*(1-.34*h)))
                        .add(forward.scale(t*(-.10-h*span*.48)+Math.sin(t*6+time*.25)*.23))
                        .add(0,(vertical?1:.48)*span*t*(.76-h)+.29*Math.sin(t*5+time*.28),0),
                        8,forward,.11+span*.035,color,light,alpha);
            }
        }
    }
    private void bolt(Vec3 from, Vec3 to, int joints,double jitter){
        int seed = joints + 13 * (int) (time / 3) + (int) (from.x * 5 + from.z);
        VolumeMesh.arc(m, from, to, seed, .024 + jitter * .068, color, light, alpha);
    }

    private void chainLightning(ArcaneScene.CastView view, float partial) {
        Vec3 from = start.add(forward.scale(.50)).add(side.scale(.17));
        var route = view.cue.links();
        for (int i = 0; i < route.size(); i++) {
            Vec3 next = ArcaneScene.chainPoint(route.get(i), partial);
            float pulse = (float) (Mth.clamp((time - i * 1.45 + 1) / 2, 0, 1)
                    * (1 - Mth.clamp((time - 9 - i * .8) / 7, 0, 1)));
            VolumeMesh.arc(m, from, next, (int) (time / 2) * 17 + i * 131,
                    .058 - i * .008, color, 0xFFB9D0, pulse * alpha);
            if (pulse > .12F) {
                m.ring(next, side, UP, .14 + pulse * .14, -time * .14, 9, .038, light, pulse * .78F);
            }
            from = next;
        }
    }

    private void agingBranches(ArcaneScene.CastView view, float partial) {
        var links = view.cue.links();
        if (links.size() < 2) { return; }
        Vec3 primary = ArcaneScene.chainPoint(links.getFirst(), partial);
        for (int i = 1; i < links.size(); i++) {
            double delay = .75 * i;
            double reach = Mth.clamp((time - delay) / 2.5, 0, 1);
            float brightness = alpha * (float) (reach * (1 - Mth.clamp((time - delay - 8) / 7, 0, 1)));
            if (brightness <= .01F) { continue; }
            var link = links.get(i);
            Vec3 target = ArcaneScene.chainPoint(link, partial);
            Vec3 tip = primary.lerp(target, reach).add(0, .44 * Math.sin(Math.PI * reach), 0);
            Vec3 crest = primary.lerp(tip, .5).add(0, .44 * reach * reach, 0);
            int seed = link.entity() * 131 + (int) (time / 3) * 17;
            VolumeMesh.arc(m, primary, crest, seed, .034, 0xD78427, 0xFFD15C, brightness);
            VolumeMesh.arc(m, crest, tip, seed + 43, .034, 0xD78427, 0xFFD15C, brightness);
        }
    }

    private void skySeals(Vec3 target, double altitude, double span) {
        for (int i = 0; i < 3; i++) {
            double progress = Mth.clamp((time - i * 2.1 + 1) / 9, 0, 1);
            Vec3 layer = target.add(0, altitude + i * (.63 + span * .17), 0);
            RunicSeal.draw(m, book, layer, EAST, SOUTH, span * (1 - i * .235) * progress,
                    time * (i == 1 ? -1.4 : 1.1) + i * 28, alpha * (float) progress * (.56F - i * .065F));
        }
    }

    private void stoneSpikes() {
        Vec3 previous = feet;
        for (int i = 0; i < 7; i++) {
            double growth = Mth.clamp((time - 2.45 * i) / 7, 0, 1);
            if (growth <= 0) { break; }
            Vec3 base = feet.add(forward.scale(2.15 + i * 1.52)).add(side.scale((noise(i + 20) - .5) * .94));
            Vec3 tip = base.add(forward.scale((.21 + noise(i + 3) * .68) * growth))
                    .add(side.scale((noise(i + 5) - .5) * .57)).add(0, growth * (1.16 + noise(i + 8) * .87), 0);
            VolumeMesh.crystal(dark, m, base.add(0, -.20, 0), tip, (.27 + noise(i) * .34) * growth,
                    5, i * 1.16, color, light, alpha);
            m.line(previous.add(0, .09, 0), base.add(0, .09, 0), UP, .055, color, alpha * .73F);
            previous = base;
        }
    }

    private void tendrils(Vec3 base, double radius, boolean shadow) {
        for (int i = 0; i < 6; i++) {
            double grow = Mth.clamp((time - i * .9) / 13, 0, 1);
            if (grow <= .015) { continue; }
            double angle = 2 * Math.PI * i / 6 + noise(i * 3) * .38;
            Vec3 outward = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 tangent = outward.cross(UP);
            Vec3 foot = base.add(outward.scale(radius * (.46 + noise(i) * .49))).add(0, -.12, 0);
            double height = shadow ? 2.2 + noise(i + 14) * 1.12 : 1.05 + noise(i + 14) * .65;
            DoubleFunction<Vec3> path = t -> {
                double rise = t * grow;
                return foot.add(outward.scale((.51 * Math.sin(rise * 3.9) - .89 * rise) * radius))
                        .add(tangent.scale(Math.sin(rise * 3.6 + time * .074) * rise * .45))
                        .add(0, Math.sin(rise * 1.40) * height, 0);
            };
            VolumeMesh.tube(dark, m, path, 9, (shadow ? .38 : .24) * grow, shadow ? 0x29203E : 0x4B3D27,
                    shadow ? 0xAE73F0 : light, alpha * .96F);
            if (!shadow && grow > .38) {
                Vec3 join = path.apply(.51);
                Vec3 tip = join.add(tangent.scale((i % 2 == 0 ? 1 : -1) * .38 * grow)).add(0, .38 * grow, 0);
                VolumeMesh.crystal(dark, m, join, tip, .093 * grow, 4, i, color, light, alpha);
            }
        }
    }
    private void crystal(Vec3 p,double width,double height,int sides,boolean blocky){
        if(height<.02){return;}
        double tilt=blocky ? Math.PI/4 : time*.074;
        Vec3 top=p.add(0,height*(blocky?.45:.64),0), base=p.add(0,-height*.56,0);
        for(int i=0;i<sides;i++){
            Vec3 a=around(p,width,tilt+i*Mth.TWO_PI/sides,-height*.12);
            Vec3 b=around(p,width,tilt+(i+1)*Mth.TWO_PI/sides,-height*.12);
            Vec3 c=blocky?b.add(0,height*.83,0):top;
            Vec3 d=blocky?a.add(0,height*.83,0):top;
            m.quad(a,b,c,d,color,alpha*.35F);
            m.cross(a,b,.039,light,alpha*.82F);
            m.cross(a,d,.026,light,alpha*.69F);
            m.cross(a,base,.025,color,alpha*.70F);
        }
    }
    private void plates(Vec3 p,int count,double radius,double size,boolean blocky){
        for(int i=0;i<count;i++) { crystal(around(p,radius,i*2.399+time*.05,Math.sin(i*1.3)*.56),size*.68,size,4,blocky); }
    }
    private void cage(Vec3 center,double half,double height,boolean stone){
        for(int i=0;i<4;i++){
            Vec3 a=around(center,half,Math.PI/4+i*Math.PI/2,-height);
            Vec3 b=around(center,half,Math.PI/4+(i+1)*Math.PI/2,-height);
            if(stone){
                for(int j=0;j<3;j++){ crystal(a.lerp(b,j/3.0).add(0,height,0),half*.28,height*1.9,4,true); }
            } else {
                m.line(a,b,UP,.065,light,alpha);
                m.line(a.add(0,2*height,0),b.add(0,2*height,0),UP,.065,color,alpha);
                m.cross(a,a.add(0,2*height,0),.072,light,alpha);
                for(int j=1;j<5;j++){ Vec3 p=a.lerp(b,j*.2); m.cross(p,p.add(0,2*height,0),.018,color,alpha*.39F); }
            }
        }
    }
    private void fissure(Vec3 base,double range,int nodes,double height){
        Vec3 prev=base;
        for(int i=1;i<=nodes;i++){
            double dist=range*i/nodes;
            if(dist>range*initial(9+nodes*1.2)){return;}
            Vec3 p=base.add(forward.scale(dist)).add(side.scale((noise(i)-.5)*1.50));
            m.line(prev,p,UP,.19,light,alpha);
            if(height>.55 || i%3==0){ crystal(p.add(0,height*.36,0),.35+noise(i)*.18,height*(.6+noise(i)),5,false); }
            if(height<=.55){ m.line(p,p.add(side.scale((i%2==0?1:-1)*1.4)).subtract(forward.scale(.8)),UP,.10,color,alpha); }
            prev=p;
        }
    }
    private void weapon(Vec3 p,Vec3 direction,double length,double width,boolean guard){
        if (length < .02) { return; }
        Vec3 axis = direction.normalize();
        Vec3 tip = p.add(axis.scale(length));
        if (guard) {
            VolumeMesh.blade(dark, m, tip, axis, length, width, time * .038, color, light, alpha);
        } else {
            VolumeMesh.crystal(dark, m, p, tip, width, 5, time * .051, color, light, alpha);
        }
    }
    private void spearFan(Vec3 p,int count,boolean electric){
        for(int i=0;i<count;i++){
            double a=(i-(count-1)*.5)/(count-1);
            Vec3 spot=p.add(side.scale(a*2)).add(0,Math.cos(a*3)*.55,0).add(forward.scale(initial(24)*8));
            weapon(spot,forward.add(side.scale(a*.36)),electric?1.72:.94,electric?.21:.12,false);
            if(electric){ bolt(spot.subtract(forward.scale(1.1)),spot,4,.17); }
        }
    }
    private void fallingWeapon(Vec3 p,double height,boolean hammer){
        Vec3 strike=p.add(0,height*(1-initial(27)),0);
        if(hammer){
            m.cross(strike.add(0,3.4,0),strike,.32,color,alpha);
            for(int i=-1;i<=1;i++){ crystal(strike.add(side.scale(i*.76)),.51,1.31,4,true); }
        }else{weapon(strike.add(0,5,0),UP.scale(-1),5,.49,true);}
        if(time>22){ wave(p,5.3,3); }
    }
    private void rain(Vec3 center,int count,double radius,double height,boolean blades){
        for(int i=0;i<count;i++){
            double t=Mth.frac(phase*2.4+noise(i+33));
            double drop=height*(1-t);
            Vec3 p=around(center,radius*Math.sqrt(noise(i)),i*2.399,drop);
            if(blades){weapon(p,UP.scale(-1), .88+noise(i+18)*1.5,.14,true);}
            else{
                crystal(p,.12+noise(i+14)*.29,.39+noise(i+15)*.55,5,true);
                m.cross(p,p.add(0,1.2+noise(i+5)*1.7,0),.10,light,alpha*.47F);
            }
        }
    }
    private void flower(Vec3 origin,double radius,int count){
        for(int i=0;i<count;i++){
            double a=i*Mth.TWO_PI/count+time*.048;
            arc(t -> around(origin,radius*Math.sin(t*Math.PI),a+.34*Math.sin(t*5),t*.95+.37*Math.sin(t*4)),.09+radius*.035);
        }
    }
    private void construct(Vec3 p,double size,boolean wolf){
        p=p.add(0,.45*(1-initial(22)),0);
        double walk = Math.sin(time * .22) * .23;
        if(wolf){
            crystal(p.add(0,size*.92,0),size*.47,size*.52,4,true);
            crystal(p.add(forward.scale(size*.84)).add(0,size*1.18,0),size*.32,size*.44,4,true);
            for(int i=0;i<4;i++){ Vec3 hip=p.add(side.scale((i%2==0?-1:1)*size*.33)).add(forward.scale((i<2?-1:1)*size*.46)); m.cross(hip.add(0,size*.91,0),hip.add(forward.scale((i%2==0?walk:-walk)*size)),size*.15,light,alpha); }
            whip(p.subtract(forward.scale(size*.46)).add(0,size,0),p.subtract(forward.scale(size*1.38)).add(0,size*1.21,0),.26,.16,3);
        } else {
            crystal(p.add(0,size*1.4,0),size*.56,size*1.1,4,true);
            crystal(p.add(0,size*2.38,0),size*.34,size*.48,4,true);
            for(int i:new int[]{-1,1}){
                crystal(p.add(side.scale(size*i*.76)).add(0,size*1.35,0),size*.26,size,4,true);
                crystal(p.add(side.scale(size*i*.34)).add(0,size*.40,0),size*.26,size*.68,4,true);
            }
        }
    }
    private void chain(Vec3 a,Vec3 b){
        Vec3 direction=b.subtract(a).normalize(), across=direction.cross(UP).normalize();
        if(across.lengthSqr()<.01){across=side;}
        for(int i=0;i<9;i++){
            Vec3 p=a.lerp(b,i/8.0);
            Vec3 second=i%2==0?across:direction.cross(across);
            m.ring(p,direction,second,.23,0,8,.058,color,alpha);
        }
    }
    private void silhouettes(Vec3 feet,int copies,double distance){
        for(int i=0;i<copies;i++){
            Vec3 p=around(feet,distance*(.55+noise(i)*.45),i*2.4-time*.025,0);
            float fade=alpha*(float)(.65+i*.30/copies);
            Vec3 waist=p.add(0,.93,0), shoulders=p.add(0,1.43,0), head=p.add(0,1.73,0);
            m.cross(waist,shoulders,.24,color,fade);
            m.ring(head,side,UP,.19,.78,4,.12,light,fade);
            for(int s:new int[]{-1,1}){
                m.cross(shoulders.add(side.scale(s*.2)),p.add(side.scale(s*.37)).add(0,.89,0),.11,light,fade);
                m.cross(waist,p.add(side.scale(s*.24)).add(forward.scale(s*.21)),.13,color,fade);
            }
        }
    }
    private void disk(Vec3 center,Vec3 u,Vec3 v,double r){
        for(int i=0;i<36;i++){
            Vec3 a=ArcaneMesh.radial(center,u,v,r,i*Mth.TWO_PI/36), b=ArcaneMesh.radial(center,u,v,r,(i+1)*Mth.TWO_PI/36);
            dark.quad(center,a,b,center,0x120C20,alpha*.77F);
        }
    }
    private void shadowDisc(Vec3 center,double r){ disk(center.add(0,.04,0),EAST,SOUTH,r); }
    private void portal(Vec3 p,double radius,boolean narrow){
        Vec3 u=side.scale(narrow?.34:.72);
        disk(p,u,UP,radius*.93);
        RunicSeal.draw(m, book, p, u, UP, radius, time * 1.55, alpha);
        for(int i=0;i<10;i++){
            Vec3 star=p.add(u.scale((noise(i)-.5)*radius*1.55)).add(0,(noise(i+61)-.5)*radius*1.6,0);
            m.cross(star.add(0,-.042,0),star.add(0,.042,0),.035,light,alpha);
        }
    }
    private void hole(Vec3 p,double r,boolean lens){
        double radius = r * (.58 + .42 * initial(13)) * (1 + Math.sin(time * .19) * .038);
        VolumeMesh.sphere(dark, p, radius * .69, time, color, alpha);
        Vec3 tilted = new Vec3(.18, .43, .88).normalize();
        for (int i = 0; i < 4; i++) {
            double turn = i * Math.PI / 2 + time * .117;
            m.ribbon(t -> {
                double azimuth = turn + t * 4.66;
                double warp = .11 * Math.sin(azimuth * 3 - time * .19);
                double dist = radius * (.79 + t * .82 + warp);
                return ArcaneMesh.radial(p, EAST, tilted, dist, azimuth)
                        .add(0, radius * (.17 + .16 * t) * Math.sin(azimuth * 2 + turn), 0);
            }, 10, UP, radius * .15, color, light, alpha * .76F);
        }
        m.ring(p, side, UP, radius * .76, time *.047, 45, radius * .034, light, alpha * .72F);
        if (lens) {
            m.ring(p, side, UP, radius * .91, -time *.023, 50, radius * .078, color, alpha * .31F);
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * 2.39996 + time * .065;
            double drift = Mth.frac(time * .075 + noise(i + 2));
            Vec3 from = ArcaneMesh.radial(p, side, UP, radius * (1.63 - .85 * drift), angle);
            Vec3 to = ArcaneMesh.radial(p, side, UP, radius * (1.45 - .85 * drift), angle + .10);
            m.cross(from, to, .049, light, alpha * (float) Math.sin(Math.PI * drift));
        }
    }
    private void constellation(Vec3 p,double r){
        Vec3 before=around(p,r,0,0);
        for(int i=1;i<=14;i++){
            Vec3 next=around(p,r*(.62+noise(i)*.38),i*2.399+time*.14,(noise(i+4)-.5)*2*r);
            m.cross(before,next,.029,color,alpha*.64F);
            crystal(next,.052,.10,4,false);
            before=next;
        }
    }
    private void gear(Vec3 p,double r){
        orbit(p,r,1,0,48);
        orbit(p,r*.81,-1,.3,48);
        for(int i=0;i<22;i++){ double a=i*Mth.TWO_PI/22+time*.07; m.line(around(p,r*.95,a,0),around(p,r*1.13,a,0),UP,.13,light,alpha); }
    }
    private void clock(Vec3 p,double r,boolean stopped,boolean vertical){
        Vec3 u=vertical?side:EAST,v=vertical?UP:SOUTH;
        double rate=stopped?.0:-time*.09;
        RunicSeal.draw(m, book, p, u, v, r, stopped ? 0 : time * 1.25, alpha);
        for(int i=0;i<12;i++){
            double a=i*Math.PI/6;
            m.line(ArcaneMesh.radial(p,u,v,r*.76,a),ArcaneMesh.radial(p,u,v,r*.91,a),u.cross(v),i%3==0?.11:.048,light,alpha);
        }
        m.line(p,ArcaneMesh.radial(p,u,v,r*.63,1.57+rate),u.cross(v),.085,light,alpha);
        m.line(p,ArcaneMesh.radial(p,u,v,r*.81,2.9+rate*5),u.cross(v),.052,color,alpha);
    }
}
