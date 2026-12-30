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
    /** Edge of the blocks of the whirlpool in the sky and of the rings under it. */
    private static final double SKY_BLOCK = 2, RING_BLOCK = 1.5;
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

    void render(TideBlocks water, Entity caster, int tick, float partial) {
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

    /** The sea answers at the feet of the caster: pillars of blocks climb around them. */
    private void invocation(TideBlocks water, Vec3 feet, float age) {
        double open = AbyssWater.out(age / 7) * (1 - AbyssWater.ease((age - LeviathanDeluge.DESCENT_TICKS) / 10));
        if (open < .02) { return; }
        // Whoever looks from inside of it has to see the sky.
        boolean inside = water.eye.subtract(feet).horizontalDistance() < 1;
        Vec3 floor = new Vec3(feet.x, origin.y + .02, feet.z);
        water.seal(floor.add(0, .02, 0), EAST, SOUTH, 2.7 * open, age * .06, 1);
        water.ring(floor, EAST, SOUTH, 2.5 * open, .6, .25, .75, TideBlocks.FOAM, 1);
        for (int i = 0; i < 5; i++) {
            double phase = i * TURN / 5 + age * .06, tall = (3.4 + 1.3 * Math.sin(i * 1.8)) * AbyssWater.out((age - i * 2) / 14) * open;
            int blocks = Math.min(9, (int) (tall / .5));
            for (int j = 0; j < blocks && !inside; j++) {
                double t = (j + .5) / 9, a = phase + t * 2.4, bob = .0625 * Math.round(1.5 * Math.sin(age * .3 - j * .8));
                water.cube(AbyssWater.around(floor.add(0, .25 + j * .5 + bob, 0), 1.95 - .6 * t, a), a, .5 - .035 * j, j == blocks - 1 ? TideBlocks.FOAM : j % 2 == 0 ? TideBlocks.WATER : TideBlocks.PALE);
            }
        }
        for (int i = 0; i < 20; i++) {
            double t = Mth.frac(age * .022 * (.7 + .6 * AbyssWater.noise(i)) + AbyssWater.noise(i + 30));
            Vec3 point = AbyssWater.around(floor.add(0, t * 4.6, 0), .9 + 1.5 * AbyssWater.noise(i + 60), i * AbyssWater.GOLDEN + age * .04);
            water.particle(point, .10 + .08 * AbyssWater.noise(i + 9), t > .94 ? TideBlocks.POP : i % 3 == 0 ? TideBlocks.SPLASH : TideBlocks.BUBBLE, i % 3 == 0 ? TideBlocks.CLEAR : TideBlocks.WHITE, open);
        }
    }

    /** A whirlpool of blocks hangs from the sky in steps, like a hill upside down. The rings below it open as the leviathan dives through them. */
    private void gate(TideBlocks water, float age, float impactAge) {
        double fade = 1 - AbyssWater.ease(impactAge / 12), open = AbyssWater.out(age / 19) * fade;
        int step = TideBlocks.beat(age, 2);
        if (open > .03) {
            Vec3 at = portal();
            double wide = 21.5 * open;
            int reach = Mth.ceil(wide / SKY_BLOCK);
            water.cells(TideBlocks.level(at.add(0, 1, 0), SKY_BLOCK), -reach, -4, -reach, reach, 0, reach, (x, y, z) -> {
                double a = (x + .5) * SKY_BLOCK, c = (z + .5) * SKY_BLOCK, r = Math.sqrt(a * a + c * c);
                if (r > wide * (1 + (y + 1) * .20) || y < -1 && r < wide * (.16 + .14 * (-1 - y)) - 3) { return null; }
                double arm = Mth.frac((Math.atan2(c, a) - r * .13 + step * .09) / TURN * 5);
                if (arm < .20 && TideBlocks.noise(x, y, z) > .15) { return TideBlocks.FOAM; }
                return arm < .45 ? TideBlocks.PALE : arm < .75 ? TideBlocks.WATER : TideBlocks.DARK;
            });
            water.wheel(at.add(0, 1.2, 0), wide + .6, 1.6, 1.6, 2, -age * .03, (i, y, count) -> TideBlocks.noise(i, 3, step / 4) < .15 ? null : TideBlocks.FOAM);
            water.seal(at.add(0, -7.4, 0), EAST, SOUTH, 12 * open, age * .03, 1);
            // Rain falls from it in long drops.
            for (int i = 0; i < 60; i++) {
                double t = Mth.frac(age * .035 * (.7 + .5 * AbyssWater.noise(i)) + AbyssWater.noise(i + 80));
                Vec3 p = AbyssWater.around(at.add(0, -2 - t * 30, 0), wide * (.25 + .74 * AbyssWater.noise(i + 7)), i * AbyssWater.GOLDEN);
                double half = .11 * open;
                water.box(TideBlocks.upright(p, i, 1), -half, 0, -half, half, 1.4 * (1 - .5 * t), half, i % 3 == 0 ? TideBlocks.FOAM : TideBlocks.PALE);
            }
        }
        for (int i = 1; i <= RINGS; i++) {
            double grown = AbyssWater.out((age - LeviathanDeluge.DIVE_START - (i - 1) * 6) / 8) * fade;
            if (grown <= .03) { continue; }
            double radius = (18.2 - i * 2.0) * grown;
            Vec3 at = center.add(0, SKY_HEIGHT - i * (SKY_HEIGHT - 5.6) / 4, 0);
            int turn = i % 2 == 0 ? 1 : -1, number = i;
            double block = RING_BLOCK * Math.max(.3, grown);
            water.wheel(at, radius, block, block, block, age * .045 * turn, (k, y, count) -> k % 7 == 0 ? TideBlocks.LIGHT : k % 7 < 3 ? TideBlocks.FOAM : k % 2 == 0 ? TideBlocks.WATER : TideBlocks.PALE);
            water.wheel(at.add(0, -.2, 0), radius - block * 1.1, block * .7, block * .7, block * .8, age * .07 * turn, (k, y, count) -> TideBlocks.noise(k, number, step / 3) < .4 ? null : TideBlocks.WATER);
            water.seal(at, EAST, SOUTH, radius * .93, age * .035 * turn, .8);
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

    private void dragon(TideBlocks water, float age, float impactAge) {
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
        // It is born from the whirlpool and goes into the ground: nothing of it is seen behind of either.
        double top = portal().y - 5, low = center.y;
        double fins = AbyssWater.out((age - LeviathanDeluge.HEAD_END) / 8);
        Leviathan.draw(water, d -> swimPoint(distance - HEAD_LENGTH - d, age), Math.min(Math.max(0, distance - HEAD_LENGTH), FULL_LENGTH - HEAD_LENGTH), FULL_LENGTH - HEAD_LENGTH,
                neck, mouth, facing.scale(-1), HEAD_LENGTH, gape(age), fins, age, p -> 1, p -> p.y > top ? new Vec3(p.x, top, p.z) : p.y < low ? new Vec3(p.x, low, p.z) : p);
        // Blocks of water turn around the whole body while it dives.
        if (age > LeviathanDeluge.DIVE_START && alpha > .1) {
            double from = Math.max(0, distance - 62), to = Math.min(length, distance - 4);
            for (int i = 0; i < 84 && to > from; i++) {
                double d = from + (to - from) * (i + .5) / 84, a = d * .42 - age * .35 + (i % 3) * TURN / 3;
                Vec3 axis = direction(d), x = AbyssWater.side(axis), y = axis.cross(x);
                water.cube(swimPoint(d, age).add(x.scale(Math.cos(a) * 5.2)).add(y.scale(Math.sin(a) * 5.2)), a, 1.1 * (d - from) / (to - from) + .25, i % 2 == 0 ? TideBlocks.FOAM : i % 4 == 1 ? TideBlocks.PALE : TideBlocks.WATER);
            }
        }
        if (age >= LeviathanDeluge.ARMS_END && age < LeviathanDeluge.DIVE_START + 4) { roar(water, age, mouth, aim); }
    }

    /** The roar pushes the air in rings of blocks. */
    private void roar(TideBlocks water, float age, Vec3 mouth, Vec3 heading) {
        Vec3 x = AbyssWater.side(heading), y = heading.cross(x);
        for (int i = 0; i < 4; i++) {
            double t = (age - LeviathanDeluge.ARMS_END - i * 5) / 15;
            if (t <= 0 || t >= 1) { continue; }
            Vec3 at = mouth.add(heading.scale(t * 9 - 1));
            double radius = 2.4 + 11 * AbyssWater.out(t), edge = 1.1 * (1 - .8 * Math.floor(t * 5) / 5);
            int count = (int) (radius * 3);
            for (int k = 0; k < count; k++) {
                double a = k * TURN / count + i;
                Vec3 radial = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
                water.cube(new AbyssWater.Frame(at.add(radial.scale(radius)), heading.cross(radial), radial, heading.scale(-1), edge), k % 3 == 0 ? TideBlocks.PALE : TideBlocks.FOAM);
            }
            water.scatter(at, heading, 16, .85, 1.4, t * 15, 15, .7, i * 9);
        }
    }

    private void impact(TideBlocks water, float age) {
        water.crown(center, LeviathanDeluge.RADIUS * .92, 11, age + .6, 26, 1.5, 3);
        water.crown(center, 8, 17, age - 1, 24, 1.5, 8);
        water.ring(center.add(0, .05, 0), EAST, SOUTH, 1 + 23 * AbyssWater.out(age / 20), 5, 1, .9 - age / 34, TideBlocks.FOAM, 3);
        water.seal(center.add(0, .08, 0), EAST, SOUTH, 15 * AbyssWater.out(age / 6), age * .05, age < 14 ? 1 : 0);
        // A column goes up where the leviathan went into the ground.
        double tall = 20 * Math.sin(Math.PI * Math.pow(Mth.clamp((age + 1) / 28, 0, 1), .6));
        water.geyser(center, 2.7, tall, age, 1.5, 1, 6);
        water.scatter(center.add(0, 2, 0), UP, 80, 1.3, 1.1, age, 30, 1.0, 5);
    }

    private void inundation(TideBlocks water, float age) {
        double drain = 1 - AbyssWater.ease((age - LeviathanDeluge.FLOOD_TICKS) / LeviathanDeluge.DRAIN_TICKS);
        double rise = AbyssWater.out((age + 1) / 10);
        double radius = LeviathanDeluge.RADIUS * AbyssWater.out((age + 1) / 8) * (.35 + .65 * drain), height = LeviathanDeluge.HEIGHT * rise * drain;
        if (height < .05 || drain <= .001) { return; }
        int step = TideBlocks.beat(age, 3);
        water.pool(center, radius, TideBlocks.WATER, (x, z) -> surface(x, z, height, step * 3) + (x * x + z * z > (radius - 1.2) * (radius - 1.2) ? .125 : 0), (x, z) -> {
            // Arms of foam turn over where the leviathan sank, and the rim breaks in it.
            double r = Math.sqrt(x * x + z * z);
            if (r > radius - 1.6) { return TideBlocks.noise((int) Math.floor(x), step / 2, (int) Math.floor(z)) - .2; }
            return Mth.frac((Math.atan2(z, x) - r * .15 + step * .06) / TURN * 5) < .17 ? 1 : TideBlocks.noise((int) Math.floor(x), step / 5, (int) Math.floor(z)) - .95;
        });
        // Life under the surface: squids that shine and a few eels made of blocks.
        for (int i = 0; i < 5; i++) {
            Vec3 at = AbyssWater.around(center.add(0, height * (.42 + .22 * Math.sin(age * .02 + i)), 0), radius * (.36 + .12 * i), i * AbyssWater.GOLDEN + age * .006);
            squid(water, at, .8 + .15 * (i % 3), age + i * 9, i);
        }
        for (int i = 0; i < 5; i++) {
            int turn = i % 2 == 0 ? 1 : -1;
            double lane = i * 1.31, r = radius * (.30 + .12 * i), deep = height * (.25 + .5 * AbyssWater.noise(i)), pace = age * (.030 + .006 * (i % 3)) * turn;
            for (int k = 0; k < 7; k++) {
                double t = k * .42 / r, a = lane + pace - t * turn;
                water.cube(AbyssWater.around(center.add(0, deep + .2 * Math.sin(k * .9 - age * .35), 0), r + .25 * Math.sin(k * .8 - age * .3), a), a, k == 0 ? .40 : .36 - .03 * k, k == 0 || k % 3 == 2 ? TideBlocks.LIGHT : TideBlocks.DARK);
            }
        }
        water.bubbles(center, radius * .95, height, 60, .012, .22, 7, Math.min(1, drain * 2));
        if (age > LeviathanDeluge.FLOOD_TICKS) { water.ring(center.add(0, .05, 0), EAST, SOUTH, radius, 2.5, .5, .5 * drain, TideBlocks.FOAM, 9); }
    }

    /** As the squids of the game: a body and arms that open and close. */
    private static void squid(TideBlocks water, Vec3 at, double size, double age, int seed) {
        double beat = Math.sin(age * .15), lift = TideBlocks.snap(.25 * Math.sin(age * .15 - 1), .0625);
        var f = TideBlocks.upright(at.add(0, lift * size, 0), seed + age * .01, size);
        water.box(f, -.38, 0, -.38, .38, .95, .38, TideBlocks.LIGHT.tint(seed % 2 == 0 ? 0x58E0C8 : 0x8FB8FF));
        for (int side = -1; side < 2; side += 2) { water.box(f, side * .24 - .07, .28, -.40, side * .24 + .07, .42, -.37, TideBlocks.LIGHT.tint(0x0C2540)); }
        for (int i = 0; i < 8; i++) {
            double a = i * TURN / 8, open = .28 + .10 * beat, x = Math.cos(a) * .28, z = Math.sin(a) * .28, tip = open - .28;
            water.box(f, x - .06, -.45, z - .06, x + .06, 0, z + .06, TideBlocks.LIGHT.tint(0x3FB7B0));
            water.box(f, x + Math.cos(a) * tip * 1.5 - .06, -.95, z + Math.sin(a) * tip * 1.5 - .06, x + Math.cos(a) * tip * 1.5 + .06, -.45, z + Math.sin(a) * tip * 1.5 + .06, TideBlocks.LIGHT.tint(0x7DFFE6));
        }
    }

    private static double surface(double x, double z, double height, double age) {
        double r = Math.sqrt(x * x + z * z), wave = (.26 * Math.sin(r * .9 - age * .25) + .16 * Math.sin(Math.atan2(z, x) * 5 + r * .77 + age * .16)) * Math.min(1, height / 2) * Math.min(1, r * .5);
        return Math.max(.0625, height + wave - (r < 3 ? .75 : r < 5 ? .375 : 0) * Math.min(1, height / 4));
    }

    Vec3 shake(Vec3 position, float tick) {
        float impact = age(tick) - LeviathanDeluge.DESCENT_TICKS;
        if (impact < 0 || impact >= 22) { return Vec3.ZERO; }
        double power = 6.8 * Math.max(0, 1 - position.distanceTo(center) / 52) * Math.exp(-impact * .15);
        return new Vec3(Math.sin(impact * 1.8) * power * .62, Math.cos(impact * 2.1) * power, 0);
    }
}
