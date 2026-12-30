package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.net.ArcaneVisuals.DelugeState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class LeviathanDelugeView {
    static final double HEAD_LENGTH = 12.65;
    /** From the snout to the end of the tail, and what shows while it roars at the seal. */
    static final double FULL_LENGTH = 125, PREVIEW_LENGTH = HEAD_LENGTH + 17.7;
    private static final double SKY_HEIGHT = LeviathanDeluge.SKY_HEIGHT;
    private static final int PATH_STEPS = 480, RINGS = 4;
    private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final double TURN = Math.PI * 2;
    private final Vec3 center, origin;
    private final Vec3[] path = new Vec3[PATH_STEPS + 1];
    private final double[] distances = new double[PATH_STEPS + 1];
    private final double length;
    private int synchronizedAge, received;

    LeviathanDelugeView(DelugeState state, int tick) {
        center = state.center();
        origin = state.origin();
        double phase = (state.sequence() % 37) * .17;
        for (int i = 0; i <= PATH_STEPS; i++) {
            double t = i / (double) PATH_STEPS;
            // A 33-block vertical approach holds the colossal front half in the seal.
            // The subsequent spiral is long enough for all 19 parts to fully emerge.
            if(t<=.32){
                double u=t/.32;
                path[i]=center.add(0,SKY_HEIGHT-33*u,0);
            }else{
                double u=(t-.32)/.68;
                double radius=15*Math.pow(Math.sin(Math.PI*u),1.25);
                double angle=phase+TURN*2.05*u;
                path[i]=center.add(Math.cos(angle)*radius,.34+(SKY_HEIGHT-33-.34)*(1-u),Math.sin(angle)*radius);
            }
            if (i > 0) { distances[i] = distances[i - 1] + path[i - 1].distanceTo(path[i]); }
        }
        length = distances[PATH_STEPS];
        sync(state.age(), tick);
    }

    void sync(int age, int tick) {
        synchronizedAge = age;
        received = tick;
    }

    float age(float tick) { return synchronizedAge + tick - received; }
    boolean finished(int tick) { return age(tick) >= LeviathanDeluge.DURATION; }

    Vec3 center(){return center;}
    Vec3 origin(){return origin;}
    Vec3 portal(){return center.add(0,SKY_HEIGHT,0);}
    double pathLength(){return length;}

    void render(AbyssWater water, Entity caster, int tick, float partial) {
        float age = age(tick + partial);
        if (age < 0 || age >= LeviathanDeluge.DURATION) { return; }
        if (age < LeviathanDeluge.DESCENT_TICKS + 10 && origin.distanceToSqr(water.eye) < 80 * 80) {
            Vec3 feet = caster == null ? origin : caster.getPosition(partial);
            invocation(water.lightAt(feet.add(0, 1, 0)), feet, age);
        }
        if (center.distanceToSqr(water.eye) > 112 * 112) { return; }
        water.lightAt(center.add(0, 8, 0));
        float impactAge = age - LeviathanDeluge.DESCENT_TICKS;
        if (impactAge < 12) { gate(water, age, impactAge); }
        if (impactAge < 16) { dragon(water, age, impactAge); }
        if (impactAge >= 0) {
            if (impactAge < 30) { impact(water, impactAge); }
            inundation(water, impactAge);
        }
    }

    /** The sea answers at the feet of the caster: threads of water rise from the seal and drops float upwards. */
    private void invocation(AbyssWater water, Vec3 feet, float age) {
        // Whoever looks from inside of it has to see the sky.
        double open = AbyssWater.out(age / 7) * (1 - AbyssWater.ease((age - LeviathanDeluge.DESCENT_TICKS) / 10));
        double alpha = open * (.2 + .8 * AbyssWater.ease((water.eye.subtract(feet).horizontalDistance() - 1) / 2));
        Vec3 floor = new Vec3(feet.x, origin.y + .05, feet.z);
        water.seal(floor, EAST, SOUTH, 2.6 * open, age * .05, open);
        water.ripple(floor.add(0, .02, 0), UP, 2.35 + .15 * Math.sin(age * .2), .7, alpha * .8);
        water.ripple(floor.add(0, .03, 0), UP, 2.6 * Mth.frac(age * .05), .4, alpha * (1 - Mth.frac(age * .05)));
        for (int i = 0; i < 5; i++) {
            double phase = i * TURN / 5 + age * .05, tall = (3.4 + 1.3 * Math.sin(i * 1.8)) * AbyssWater.out((age - i * 2) / 14);
            if (tall < .1) { continue; }
            water.stream(t -> AbyssWater.around(floor.add(0, tall * t, 0), 1.85 - .75 * t + .12 * Math.sin(t * 5 - age * .2), phase + t * 2.4), 18, 7,
                    t -> .15 * Math.pow(1 - t, .6) * (1 + .2 * Math.sin(t * 12 - age * .5)) + .01, AbyssWater.WATER.tile(1, 5).flow(0, -.09).dense(.6, .97).lit(.8), t -> alpha * Math.min(1, (1 - t) * 4), false);
            Vec3 top = AbyssWater.around(floor.add(0, tall, 0), 1.1, phase + 2.4);
            water.glow(top, .22, AbyssWater.LUMEN, alpha * .8);
        }
        for (int i = 0; i < 26; i++) {
            double t = Mth.frac(age * .022 * (.7 + .6 * AbyssWater.noise(i)) + AbyssWater.noise(i + 30));
            Vec3 point = AbyssWater.around(floor.add(0, t * 4.6, 0), .8 + 1.5 * AbyssWater.noise(i + 60), i * AbyssWater.GOLDEN + age * .04);
            water.sprite(point, .05 + .09 * AbyssWater.noise(i + 9), i % 3 == 0 ? AbyssWater.DROP : AbyssWater.BUBBLE, AbyssWater.FOAM, alpha * AbyssWater.hill(t) * 1.4);
        }
    }

    /** A whirlpool hangs from the sky. The rings of water below it open as the leviathan dives through them. */
    private void gate(AbyssWater water, float age, float impactAge) {
        double fade = 1 - AbyssWater.ease(impactAge / 12), open = AbyssWater.out(age / 19) * fade;
        if (open > .01) {
            Vec3 at = portal();
            double wide = 21.5 * open, spin = -age * .055;
            AbyssWater.Patch bowl = (u, v) -> {
                double r = Mth.lerp(v, wide, wide * .17), a = u * TURN + spin + v * v * 2.2;
                double swell = .45 * Math.sin(u * TURN * 5 + v * 9 - age * .2) * (1 - v);
                return AbyssWater.around(at.add(0, 1.2 - 6.5 * v * v * v + swell, 0), r, a);
            };
            water.sheet(72, 14, bowl, AbyssWater.WATER.tint(AbyssWater.ABYSS, AbyssWater.TEAL).tile(18, 7).flow(.02, -.05).dense(.86, .97).lit(.55), (u, v) -> open * AbyssWater.ease(v * 9 + .1));
            for (int arm = 0; arm < 6; arm++) {
                double phase = arm / 6.0;
                water.lace(34, (u, v) -> {
                    double k = .04 + .92 * u;
                    Vec3 p = bowl.at(phase + u * .42 + v * .035 * (1 + u), k);
                    return p.add(0, -.12, 0);
                }, 12, .03, (u, v) -> open * AbyssWater.ease(u * 6) * (1 - .35 * u));
            }
            water.lace(72, (u, v) -> AbyssWater.around(at.add(0, 1.1 + .4 * Math.sin(u * TURN * 7 + age * .15), 0), wide * (1.0 + .07 * v), u * TURN + spin), 40, .03, (u, v) -> open);
            water.lace(40, (u, v) -> AbyssWater.around(at.add(0, -5.35 - 1.6 * v, 0), wide * (.19 + .03 * v), u * TURN - age * .12), 8, .05, (u, v) -> open);
            water.seal(at.add(0, -1.1, 0), EAST, SOUTH, 17.5 * open, age * .02, open * .95);
            water.glow(at.add(0, -4, 0), 9 * open, AbyssWater.SHALLOW, open * .5);
            // Rain that falls from the rim, and lights that circle in the depth.
            for (int i = 0; i < 54; i++) {
                double t = Mth.frac(age * .035 * (.7 + .5 * AbyssWater.noise(i)) + AbyssWater.noise(i + 80));
                Vec3 p = AbyssWater.around(at.add(0, -t * 26, 0), wide * (.25 + .74 * AbyssWater.noise(i + 7)), i * AbyssWater.GOLDEN - age * .02);
                water.sprite(p, .22 + .22 * AbyssWater.noise(i + 3), AbyssWater.DROP, i % 3 == 0 ? AbyssWater.FOAM : AbyssWater.SHALLOW, open * (1 - t) * 1.2);
                if (i % 3 == 0) { water.glow(bowl.at(AbyssWater.noise(i) - age * .004, .12 + .8 * AbyssWater.noise(i + 21)).add(0, -.4, 0), .8, i % 2 == 0 ? AbyssWater.LUMEN : AbyssWater.VIOLET, open * (.4 + .4 * Math.sin(age * .2 + i))); }
            }
        }
        for (int i = 1; i <= RINGS; i++) {
            double grown = AbyssWater.out((age - LeviathanDeluge.DIVE_START - (i - 1) * 6) / 8) * fade;
            if (grown <= .01) { continue; }
            double radius = (18.2 - i * 2.0) * grown;
            Vec3 at = center.add(0, SKY_HEIGHT - i * (SKY_HEIGHT - 5.6) / 4, 0);
            int turn = i % 2 == 0 ? 1 : -1;
            water.sheet(64, 8, (u, v) -> {
                double a = u * TURN, b = v * TURN, thick = (.75 + .22 * Math.sin(a * 6 + age * .3)) * grown;
                return AbyssWater.around(at.add(0, Math.sin(b) * thick + .4 * Math.sin(a * 3 + age * .12), 0), radius + Math.cos(b) * thick, a);
            }, AbyssWater.WATER.tile(26, 2).flow(.09 * turn, .02).dense(.6, .95).lit(.8), (u, v) -> grown);
            water.lace(64, (u, v) -> AbyssWater.around(at.add(0, .4 * Math.sin(u * TURN * 3 + age * .12), 0), radius - .5 - v * (1.5 + .7 * Math.sin(u * TURN * 7 + age * .1) + .4 * Math.sin(u * TURN * 17)), u * TURN + v * .16 * turn), 44, .06 * turn, (u, v) -> grown * (.62 + .3 * Math.sin(u * TURN * 5 - age * .13)));
            water.seal(at, EAST, SOUTH, radius * .93, age * .035 * turn, grown * .75);
        }
    }

    private Vec3 along(double distance) {
        if(distance<=0)return portal().add(0,-distance,0);
        if(distance>=length)return path[PATH_STEPS].add(0,-(distance-length),0);
        double clamped = distance;
        int low = 0, high = PATH_STEPS;
        while (high - low > 1) {
            int middle = (low + high) / 2;
            if (distances[middle] <= clamped) { low = middle; } else { high = middle; }
        }
        double fraction = (clamped - distances[low]) / (distances[high] - distances[low]);
        return path[low].lerp(path[high], fraction);
    }

    private Vec3 direction(double distance) {
        return along(distance + .16).subtract(along(distance - .16)).normalize();
    }

    static double emergence(float age,double pathLength){
        if(age<LeviathanDeluge.HEAD_START)return 0;
        if(age<LeviathanDeluge.HEAD_END)return HEAD_LENGTH*ProceduralPlayerPose.inOutSine(
                (age-LeviathanDeluge.HEAD_START)/(LeviathanDeluge.HEAD_END-LeviathanDeluge.HEAD_START));
        if(age<LeviathanDeluge.ARMS_END)return Mth.lerp(ProceduralPlayerPose.inOutSine(
                (age-LeviathanDeluge.HEAD_END)/(LeviathanDeluge.ARMS_END-LeviathanDeluge.HEAD_END)),HEAD_LENGTH,PREVIEW_LENGTH);
        if(age<=LeviathanDeluge.DIVE_START)return PREVIEW_LENGTH;
        float fraction=Mth.clamp((age-LeviathanDeluge.DIVE_START)/LeviathanDeluge.FLIGHT_TICKS,0,1);
        return Mth.lerp(Math.pow(fraction,1.18),PREVIEW_LENGTH,pathLength);
    }

    private Vec3 swimPoint(double distance,float age){
        Vec3 p=along(distance);
        if(distance<=0||distance>=length)return p;
        Vec3 axis=direction(distance),side=LeviathanBiteView.side(axis),up=axis.cross(side).normalize();
        double envelope=Math.min(1,Math.min(distance/5,(length-distance)/7));
        double amplitude=age<LeviathanDeluge.DIVE_START?.25: .25+.90*ProceduralPlayerPose.inOutSine((age-LeviathanDeluge.DIVE_START)/14);
        return p.add(side.scale(Math.sin(distance*.20-age*.25)*envelope*amplitude))
                .add(up.scale(Math.cos(distance*.17-age*.24)*envelope*amplitude*.48));
    }

    static float gape(float age){
        if(age<LeviathanDeluge.HEAD_END)return .08F+.22F*ProceduralPlayerPose.inOutSine((age-34)/8);
        if(age<LeviathanDeluge.ARMS_END)return .30F+.17F*ProceduralPlayerPose.inOutSine((age-42)/8);
        float roar=.47F+.52F*ProceduralPlayerPose.outCubic((age-50)/5);
        if(age<LeviathanDeluge.DESCENT_TICKS)return roar;
        return roar*(1-ProceduralPlayerPose.outCubic((age-LeviathanDeluge.DESCENT_TICKS)/2));
    }

    private void dragon(AbyssWater water, float age, float impactAge) {
        if (age < LeviathanDeluge.HEAD_START) { return; }
        double distance = impactAge >= 0 ? length + FULL_LENGTH * impactAge / 16 : emergence(age, length);
        if (distance < .01) { return; }
        double alpha = 1 - AbyssWater.ease(impactAge / 16);
        Vec3 mouth = swimPoint(distance, age), neck = swimPoint(distance - HEAD_LENGTH, age), heading = mouth.subtract(neck).normalize();
        // Before the dive it looks around, as if searching for its prey.
        double search = AbyssWater.ease((age - 27) / 6) * (1 - AbyssWater.ease((age - 70) / 6));
        Vec3 facing = center.subtract(origin).multiply(1, 0, 1).normalize();
        if (facing.lengthSqr() < .01) { facing = SOUTH; }
        Vec3 aside = UP.cross(facing), aim = heading.add(aside.scale(.34 * search * Math.sin((age - 27) * .13))).add(facing.scale(-.22 * search)).normalize();
        mouth = neck.add(aim.scale(HEAD_LENGTH));
        double top = portal().y - 4.2, low = center.y;
        double fins = AbyssWater.out((age - LeviathanDeluge.HEAD_END) / 8);
        AbyssLife.leviathan(water, d -> swimPoint(distance - HEAD_LENGTH - d, age), Math.min(Math.max(0, distance - HEAD_LENGTH), FULL_LENGTH - HEAD_LENGTH), FULL_LENGTH - HEAD_LENGTH,
                neck, mouth, facing.scale(-1), HEAD_LENGTH, gape(age), fins, age, p -> alpha * AbyssWater.ease((top + 1.8 - p.y) / 3.2) * AbyssWater.ease((p.y - low + 1.5) / 1.5));
        // Water drags along the whole body while it dives.
        double wake = AbyssWater.ease((age - LeviathanDeluge.DIVE_START) / 10) * alpha;
        for (int lane = 0; lane < 4 && wake > .01; lane++) {
            double phase = lane * TURN / 4 - age * .3, from = Math.max(0, distance - 58), to = Math.min(length, distance - 3);
            if (to <= from) { break; }
            water.thread(t -> {
                double d = Mth.lerp(t, from, to), a = phase + d * .17;
                Vec3 axis = direction(d), x = AbyssWater.side(axis), y = axis.cross(x);
                return swimPoint(d, age).add(x.scale(Math.cos(a) * 4.4)).add(y.scale(Math.sin(a) * 4.4));
            }, 60, t -> .85 * t + .1, 16, -.1, t -> wake * t);
        }
        if (age >= LeviathanDeluge.ARMS_END && age < LeviathanDeluge.DIVE_START + 4) { roar(water, age, mouth, aim); }
    }

    /** The roar pushes the air in rings of torn foam. */
    private void roar(AbyssWater water, float age, Vec3 mouth, Vec3 heading) {
        for (int i = 0; i < 4; i++) {
            double t = (age - LeviathanDeluge.ARMS_END - i * 5) / 15;
            if (t <= 0 || t >= 1) { continue; }
            double fade = (1 - t) * Math.min(1, t * 6);
            Vec3 at = mouth.add(heading.scale(t * 9 - 1));
            water.ripple(at, heading, 2.4 + 11 * AbyssWater.out(t), 2.6, fade);
            water.spray(at, heading, 22, .75, 1.4, t * 15, 15, .22, i * 9);
        }
        double breath = AbyssWater.hill((age - LeviathanDeluge.ARMS_END) / 25);
        water.glow(mouth.subtract(heading.scale(3)), 5.5 * breath, AbyssWater.LUMEN, breath * .8);
    }

    private void impact(AbyssWater water, float age) {
        Vec3 floor = center.add(0, .06, 0);
        water.crown(floor, UP, LeviathanDeluge.RADIUS * .92, 11, age + .6, 26, 3, 1);
        water.crown(floor, UP, 8, 17, age - 1, 24, 8, .95);
        water.ripple(floor, UP, 1 + 23 * AbyssWater.out(age / 20), 5, 1 - age / 26);
        water.ripple(floor.add(0, .05, 0), UP, 1 + 17 * AbyssWater.out((age - 4) / 20), 3, 1 - age / 28);
        water.seal(floor, EAST, SOUTH, 15 * AbyssWater.out(age / 6), age * .03, 1 - AbyssWater.ease((age - 8) / 14));
        // A column goes up where the leviathan went into the ground.
        double tall = 20 * Math.sin(Math.PI * Math.pow(Mth.clamp((age + 1) / 28, 0, 1), .6)), fade = 1 - AbyssWater.ease((age - 14) / 13);
        water.spout(floor, 2.7, tall, age, fade, 6);
        water.spray(floor.add(0, 2, 0), UP, 70, 1.05, 1.1, age, 30, .28, 5);
        for (int i = 0; i < 12; i++) {
            double t = age / 30;
            water.sprite(AbyssWater.around(floor.add(0, 1.5 + 4 * t, 0), 5 + 13 * AbyssWater.out(t), i * TURN / 12), 2.2 + 3 * t, AbyssWater.VAPOUR, AbyssWater.FOAM, .55 * (1 - t));
        }
    }

    private void inundation(AbyssWater water, float age) {
        double drain = 1 - AbyssWater.ease((age - LeviathanDeluge.FLOOD_TICKS) / LeviathanDeluge.DRAIN_TICKS);
        double rise = AbyssWater.out((age + 1) / 10);
        double radius = LeviathanDeluge.RADIUS * AbyssWater.out((age + 1) / 8) * (.35 + .65 * drain), height = LeviathanDeluge.HEIGHT * rise * drain;
        if (height < .025 || drain <= .001) { return; }
        AbyssWater.Patch top = (u, v) -> surface(radius * v, u * TURN, height, age);
        // Flat rings keep the current in blocks; the same water stands as a wall at the rim.
        water.sheet(56, 12, top, AbyssWater.WATER.tile(18, 6).flow(.010, .012).dense(.44, .90).lit(.75), (u, v) -> drain);
        AbyssWater.Patch wall = (u, v) -> {
            Vec3 lip = surface(radius, u * TURN, height, age);
            double lean = .55 * hillock(v) + .18 * Math.sin(u * TURN * 9 + v * 5 - age * .16);
            return AbyssWater.around(new Vec3(center.x, center.y + (lip.y - center.y) * v, center.z), radius + lean, u * TURN);
        };
        water.sheet(64, 6, wall, AbyssWater.WATER.tile(28, 2).flow(.012, -.02).dense(.46, .90).lit(.7), (u, v) -> drain);
        water.lace(96, (u, v) -> wall.at(u, 1 - v * (.13 + .08 * Math.sin(u * TURN * 7 + age * .05) + .05 * Math.sin(u * TURN * 17))).add(0, .06, 0), 30, .02, (u, v) -> drain * (.72 + .28 * Math.sin(u * TURN * 5 - age * .06)));
        water.lace(96, (u, v) -> surface(radius * (1 - v * (.08 + .05 * Math.sin(u * TURN * 6 - age * .04))), u * TURN, height, age).add(0, .05, 0), 30, .02, (u, v) -> drain * .85);
        water.ripple(center.add(0, .05, 0), UP, radius * (1.01 + .015 * Math.sin(age * .12)), 1.3, drain * .85);
        water.flecks(56, 10, (u, v) -> top.at(u, .08 + .88 * v).add(0, .04, 0), 14, 5, .010, .012, (u, v) -> drain * rise * .62);
        // Arms of foam turn over where the leviathan sank.
        for (int arm = 0; arm < 5; arm++) {
            double phase = arm * TURN / 5 + age * .035;
            for (int half = -1; half < 2; half += 2) {
                int turn = half;
                water.lace(30, (u, v) -> surface(Math.max(.1, radius * (.07 + .82 * u) + turn * v * (.8 + .4 * Math.sin(u * 21 + phase))), phase + 2.7 * u, height, age).add(0, .07, 0), 9, .02, (u, v) -> drain * rise * .8 * AbyssWater.ease(u * 5) * (1 - .6 * u));
            }
        }
        // Life under the surface.
        for (int i = 0; i < 6; i++) {
            double lane = i * 1.31, r = radius * (.30 + .10 * i), deep = height * (.25 + .5 * AbyssWater.noise(i)), pace = age * (.030 + .006 * (i % 3)) * (i % 2 == 0 ? 1 : -1);
            int turn = i % 2 == 0 ? 1 : -1;
            AbyssLife.eel(water, t -> AbyssWater.around(center.add(0, deep + .22 * Math.sin(t * 9 - age * .35), 0), r + .3 * Math.sin(t * 7 - age * .3), lane + pace - t * turn * 3.4 / r), .16, age, drain * rise * .95);
        }
        for (int i = 0; i < 5; i++) {
            AbyssLife.jelly(water, AbyssWater.around(center.add(0, height * (.42 + .22 * Math.sin(age * .02 + i)), 0), radius * (.36 + .12 * i), i * AbyssWater.GOLDEN + age * .006), .55 + .12 * (i % 3), age, i, drain * rise * .9);
        }
        for (int i = 0; i < 60; i++) {
            double t = Mth.frac(age * .016 * (.7 + .6 * AbyssWater.noise(i)) + AbyssWater.noise(i + 70)), r = radius * .95 * Math.sqrt(AbyssWater.noise(i + 140));
            double up = age > LeviathanDeluge.FLOOD_TICKS ? (1 - drain) * (1.5 + i % 5) : 0;
            water.sprite(AbyssWater.around(center.add(0, t * height + up, 0), r, i * AbyssWater.GOLDEN + age * .02), .10 + .16 * AbyssWater.noise(i + 5), AbyssWater.BUBBLE, 0xFFFFFF, Math.min(1, drain * 2) * AbyssWater.hill(t) * 1.6);
        }
        for (int i = 0; i < 26; i++) {
            double a = i * AbyssWater.GOLDEN + age * .008, r = radius * Math.sqrt(AbyssWater.noise(i + 33)) * .95;
            water.glow(AbyssWater.around(center.add(0, height * AbyssWater.noise(i + 66), 0), r, a), .20, i % 3 == 0 ? AbyssWater.VIOLET : AbyssWater.LUMEN, drain * (.45 + .4 * Math.sin(age * .12 + i)));
        }
    }

    private static double hillock(double v) { return Math.sin(Math.PI * v); }

    private Vec3 surface(double radius, double angle, double height, float age) {
        double wave = (.30 * Math.sin(radius * 1.05 - age * .25) + .18 * Math.sin(angle * 5 + radius * .77 + age * .16))
                * Math.min(1, height / 2) * Math.min(1, radius * .5) - 1.3 * Math.exp(-radius * radius * .06) * Math.min(1, height / 4);
        return center.add(Math.cos(angle) * radius, height + wave, Math.sin(angle) * radius);
    }

    Vec3 shake(Vec3 position, float tick) {
        float impact = age(tick) - LeviathanDeluge.DESCENT_TICKS;
        if (impact < 0 || impact >= 22) { return Vec3.ZERO; }
        double power = 6.8 * Math.max(0, 1 - position.distanceTo(center) / 52) * Math.exp(-impact * .15);
        return new Vec3(Math.sin(impact * 1.8) * power * .62, Math.cos(impact * 2.1) * power, 0);
    }
}
