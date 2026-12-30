package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.LeviathanBite;
import com.arcanegrimoires.net.ArcaneVisuals.LeviathanCue;
import com.arcanegrimoires.net.ArcaneVisuals.LeviathanStage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

final class LeviathanBiteView {
    /** Length of the head, in blocks. */
    static final double HEAD = 2.7;
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0);
    private static final int BITE_TICKS = 2;
    private static final int RETRACT_TICKS = 12;
    private static final int SEAL_CLOSE_TICKS = 4;
    private static final int FINISH_TICKS = BITE_TICKS + RETRACT_TICKS + SEAL_CLOSE_TICKS;
    private static final int SPLASH_TICKS = 9;
    private final LeviathanCue cue;
    private final LeviathanBite.Path path;
    private final int received;

    LeviathanBiteView(LeviathanCue cue, int received) {
        this.cue = cue;
        this.received = received;
        this.path = LeviathanBite.Path.toward(cue.origin(), cue.target(), cue.facing());
    }

    LeviathanCue cue() { return cue; }

    boolean finished(int tick) {
        int elapsed = tick - received;
        return cue.stage() == LeviathanStage.START ? elapsed > LeviathanBite.WINDUP + cue.flight() + FINISH_TICKS
                : elapsed >= FINISH_TICKS;
    }

    void render(TideBlocks water, int tick, float partial) {
        float elapsed = tick - received + partial;
        if (elapsed < 0 || cue.origin().distanceToSqr(water.eye) > 80 * 80) return;
        boolean travelling = cue.stage() == LeviathanStage.START;
        float returnFraction = travelling ? 1 : 1 - ProceduralPlayerPose.inOutSine((elapsed - BITE_TICKS) / RETRACT_TICKS);
        float age = travelling ? elapsed : LeviathanBite.WINDUP + cue.progress() * cue.flight() + elapsed;
        float sealOpening = ProceduralPlayerPose.outCubic(age / LeviathanBite.WINDUP);
        if (!travelling) {
            sealOpening *= 1 - ProceduralPlayerPose.inOutSine((elapsed - BITE_TICKS - RETRACT_TICKS) / SEAL_CLOSE_TICKS);
        }
        water.lightAt(cue.origin());
        // Whoever calls it has the seal next to the face: a smaller one lets them see where it goes.
        boolean own = AbyssWater.through(cue.player());
        gate(water, age, sealOpening, own ? .27F : 1);

        float progress = travelling ? Mth.clamp((elapsed - LeviathanBite.WINDUP) / cue.flight(), 0, 1) : cue.progress() * returnFraction;
        // Retain the exact existing collision and return path. Only the rendered skin changes.
        Vec3 correction = travelling ? Vec3.ZERO : cue.point().subtract(path.position(cue.progress())).scale(returnFraction);
        // The local preview can be a fraction of a tick ahead of the server. Clip
        // the visual mouth to newly placed walls too, without changing combat or packets.
        WallContact wall = travelling ? previewWall(progress) :
                cue.stage() == LeviathanStage.IMPACT ? impactWall() : null;
        if(travelling&&wall!=null){
            progress=wall.progress;
            correction=wall.point.subtract(path.position(progress));
        }
        var curve = new Curve(path, progress, correction, age);
        if (curve.length > .04) {
            creature(water.lightAt(curve.at(curve.length)), curve, wall, jawAngle(travelling ? progress : cue.progress(), travelling, elapsed), age, own);
        }
        if (cue.stage() == LeviathanStage.IMPACT && elapsed < SPLASH_TICKS + 5) {
            int seed = (int) (cue.sequence() % 97);
            Vec3 foot = cue.point().add(0, -.6, 0);
            water.crown(foot, 1.6, 1.7, elapsed, SPLASH_TICKS + 3, .375, seed);
            water.crown(foot, .8, 2.4, elapsed - 1, SPLASH_TICKS, .375, seed + 5);
            water.scatter(cue.point(), AbyssWater.UP, 30, .34, 2.2, elapsed, SPLASH_TICKS + 5, .26, seed + 9);
            if (elapsed < 5) { water.particle(cue.point(), .5 + .15 * TideBlocks.beat(elapsed, 1), TideBlocks.POP + Math.min(2, (int) (elapsed / 2)), TideBlocks.WHITE, 1); }
        }
    }

    /** The mouth of the seal: a frame of blocks that turns around dark water, where a spiral falls in. */
    private void gate(TideBlocks water, float age, float opening, float size) {
        if (opening <= .02F) { return; }
        double open = opening * size, cell = size < 1 ? .125 : .25;
        Vec3 way = cue.facing(), x = AbyssWater.side(way), y = way.cross(x), at = cue.origin();
        int step = TideBlocks.beat(age, 2);
        water.seal(at.add(way.scale(-.03)), x, y, 1.9 * open, age * .10, size < 1 ? .6 : 1);
        water.disc(at, x, y, 1.35 * open, cell, (i, j, k) -> {
            double a = (i + .5) * cell, c = (k + .5) * cell, r = Math.sqrt(a * a + c * c) / open;
            double arm = AbyssWater.TURN * Mth.frac((Math.atan2(c, a) + r * 2.6 + step * .5) / AbyssWater.TURN * 3);
            return arm < 1.1 ? TideBlocks.FOAM : arm < 2.4 ? TideBlocks.WATER : TideBlocks.DARK;
        });
        int count = 14;
        double edge = .36 * open;
        for (int i = 0; i < count; i++) {
            double a = i * AbyssWater.TURN / count + TideBlocks.snap(age * .09, .06), r = 1.42 * open;
            Vec3 radial = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            water.cube(new AbyssWater.Frame(at.add(radial.scale(r)).add(way.scale(.05 * size)), way.cross(radial).scale(-1), radial, way, edge * (.85 + .3 * AbyssWater.noise(i + step / 2))), i % 3 == 0 ? TideBlocks.FOAM : i % 3 == 1 ? TideBlocks.WATER : TideBlocks.PALE);
        }
        for (int i = 0; i < 10; i++) {
            double t = Mth.frac(age * .06 + AbyssWater.noise(i)), a = i * AbyssWater.GOLDEN + age * .1, r = 1.35 * open;
            Vec3 p = at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r)).add(way.scale(.9 * t)).add(0, -1.1 * t * t, 0);
            water.cube(p, i + age * .2, .16 * size * (1 - .75 * Math.floor(t * 4) / 4), i % 2 == 0 ? TideBlocks.PALE : TideBlocks.FOAM);
        }
    }

    private void creature(TideBlocks water, Curve curve, WallContact wall, double gape, float age, boolean own) {
        double size = headReserve(curve.length), neck = curve.length - size;
        Vec3 mouth = curve.at(curve.length), socket = curve.at(neck), way = cue.facing();
        if (mouth.distanceTo(socket) < .05) { return; }
        // Nothing of it is behind of the seal yet, and nothing of it goes into a wall.
        java.util.function.UnaryOperator<Vec3> place = p -> {
            double past = p.subtract(cue.origin()).dot(way);
            if (past < 0) { p = p.subtract(way.scale(past)); }
            if (wall != null) {
                double into = p.subtract(wall.point).dot(wall.normal) - .02;
                if (into < 0) { p = p.subtract(wall.normal.scale(into)); }
            }
            return p;
        };
        // Whoever calls it has it in front of the eyes: there it leaves the seal small, and grows on its way.
        Leviathan.draw(water, d -> d < neck ? curve.at(neck - d) : cue.origin().subtract(way.scale(d - neck)), neck + .3, 1e6, socket, mouth, AbyssWater.UP, size,
                gape, AbyssWater.out((neck - 1) / 3), age, p -> own ? .24 + .76 * AbyssWater.ease((p.distanceTo(water.eye) - 1.2) / 4.5) : 1, place);
        // Blocks of water turn around the body and stay behind.
        for (int i = 0; i < Math.min(26, neck * 3); i++) {
            double d = neck * AbyssWater.noise(i * 3 + 1), a = i * AbyssWater.GOLDEN - age * .35, r = .85 + .2 * AbyssWater.noise(i);
            Vec3 axis = curve.tangent(d), x = AbyssWater.side(axis), y = axis.cross(x), p = curve.at(d).add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
            if (own && p.distanceTo(water.eye) < 2.2) { continue; }
            water.cube(p, a, .10 + .12 * AbyssWater.noise(i + 9), i % 3 == 0 ? TideBlocks.FOAM : i % 3 == 1 ? TideBlocks.PALE : TideBlocks.WATER);
        }
        for (int i = 0; i < 14; i++) {
            double t = Mth.frac(age * .05 + AbyssWater.noise(i * 3)), d = curve.length * AbyssWater.noise(i * 3 + 1);
            Vec3 p = curve.at(d).add(AbyssWater.signed(i) * .7, .4 - 1.6 * t * t + .5 * t, AbyssWater.signed(i + 50) * .7);
            if (own && p.distanceTo(water.eye) < 2) { continue; }
            water.particle(p, .16, i % 3 == 0 ? TideBlocks.BUBBLE : TideBlocks.SPLASH + i % 2, i % 3 == 0 ? TideBlocks.WHITE : TideBlocks.CLEAR, 1);
        }
    }

    private record WallContact(float progress,Vec3 point,Vec3 normal){}

    private WallContact previewWall(float progress){
        var client=Minecraft.getInstance();
        if(client.level==null||progress<=0)return null;
        var caster=client.level.getEntity(cue.player());
        if(caster==null)caster=client.player;
        if(caster==null)return null;
        int steps=Math.max(1,Mth.ceil(progress*cue.flight()));
        Vec3 from=path.origin();
        for(int i=1;i<=steps;i++){
            float t=progress*i/steps;
            Vec3 to=path.position(t);
            var hit=client.level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster));
            if(hit.getType()==HitResult.Type.BLOCK){
                double length=from.distanceTo(to);
                float at=progress*(i-1+(float)(length<1e-7?0:Mth.clamp(from.distanceTo(hit.getLocation())/length,0,1)))/steps;
                return new WallContact(at,hit.getLocation(),Vec3.atLowerCornerOf(hit.getDirection().getNormal()));
            }
            from=to;
        }
        return null;
    }

    private WallContact impactWall(){
        var client=Minecraft.getInstance();
        if(client.level==null)return null;
        var caster=client.level.getEntity(cue.player());
        if(caster==null)caster=client.player;
        if(caster==null)return null;
        Vec3 direction=path.direction(cue.progress());
        var hit=client.level.clip(new ClipContext(cue.point().subtract(direction.scale(.20)),cue.point().add(direction.scale(.23)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getLocation().distanceToSqr(cue.point())<.075
                ?new WallContact(cue.progress(),hit.getLocation(),Vec3.atLowerCornerOf(hit.getDirection().getNormal())):null;
    }

    static float jawAngle(float progress, boolean travelling, float elapsed) {
        float gape = .08F + .78F * ProceduralPlayerPose.outCubic(progress * 5);
        return travelling ? gape : gape * (1 - ProceduralPlayerPose.outCubic(elapsed / 1.0F));
    }

    /** Arc-length sampled trajectory. Undulation is restricted to the interior: mouth and
     * portal are exact server points, also after a wall or entity interrupts the lunge. */
    static final class Curve {
        private static final int SAMPLES = 48;
        private final Vec3[] points = new Vec3[SAMPLES + 1];
        private final double[] distances = new double[SAMPLES + 1];
        final double length;
        Curve(LeviathanBite.Path path, float progress, Vec3 correction, float age) {
            double distance = path.origin().distanceTo(path.position(progress).add(correction));
            double amplitude = Math.min(.24, distance * .035);
            for (int i = 0; i <= SAMPLES; i++) {
                double t = i / (double) SAMPLES;
                double envelope = Math.sin(Math.PI * t);
                Vec3 heading = path.direction(progress * t);
                Vec3 ripple = side(heading).scale(envelope * Math.sin(t * 9 - age * .40) * amplitude)
                        .add(heading.cross(side(heading)).normalize().scale(envelope * Math.sin(t * 7 - age * .29) * amplitude * .40));
                points[i] = path.position(progress * t).add(correction.scale(t)).add(ripple);
                if (i > 0) distances[i] = distances[i-1] + points[i].distanceTo(points[i-1]);
            }
            length = distances[SAMPLES];
        }
        Vec3 at(double distance) {
            if(distance <= 0) return points[0];
            if(distance >= length) return points[SAMPLES];
            int i = 1;
            while(i < SAMPLES && distances[i] < distance) i++;
            double span = distances[i] - distances[i-1];
            return points[i-1].lerp(points[i], span < 1e-7 ? 0 : (distance - distances[i-1])/span);
        }
        Vec3 tangent(double distance) {
            return at(distance+.07).subtract(at(distance-.07)).normalize();
        }
    }

    static double headReserve(double length) { return Math.min(length, HEAD); }

    /** A few bubbles of the game, emitted once on the authoritative impact packet. */
    static void impactParticles(ClientLevel level, LeviathanCue cue) {
        if (cue.stage() != LeviathanStage.IMPACT) { return; }
        var random = new Random(cue.sequence() * 31 + cue.player());
        Vec3 at = cue.point();
        for (int i = 0; i < 14; i++) {
            double a = random.nextDouble() * Math.PI * 2, fast = .10 + random.nextDouble() * .25;
            level.addParticle(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, Math.cos(a) * fast, .05 + random.nextDouble() * .2, Math.sin(a) * fast);
        }
    }

    /** A sleeve of water on the arm that calls the leviathan, and blocks that turn around it. @param place where in the world it is, for its light */
    static void armFoam(PoseStack stack, MultiBufferSource buffers, ModelPart arm, boolean right, float age, Vec3 place) {
        if (age < 0 || age >= LeviathanBite.GESTURE_TICKS) { return; }
        double grown = AbyssWater.out((age + 1) / 2) * (1 - AbyssWater.ease((age - 5) / 5)), x = right ? -.0625 : .0625;
        if (grown < .05) { return; }
        // The arm goes first, so that the water is seen through and not under it.
        if (buffers instanceof MultiBufferSource.BufferSource batch) { batch.endBatch(); }
        stack.pushPose();
        arm.translateAndRotate(stack);
        var water = TideBlocks.local(stack, age).lightAt(place);
        // Here y goes down: from the elbow to a pixel past the hand.
        var f = new AbyssWater.Frame(new Vec3(x, .72, 0), new Vec3(1, 0, 0), new Vec3(0, -1, 0), new Vec3(0, 0, -1), 1);
        double half = .17, tall = TideBlocks.snap(.55 * grown, .0625);
        water.box(f, -half, -.02, -half, half, tall, half, TideBlocks.WATER.fade(.75).hollow());
        water.box(f, -half - .02, tall - .0625, -half - .02, half + .02, tall, half + .02, TideBlocks.FOAM);
        for (int i = 0; i < 6; i++) {
            double a = age * .9 + i * AbyssWater.TURN / 6;
            water.cube(new AbyssWater.Frame(f.point(Math.cos(a) * .27, .08 + .11 * i, Math.sin(a) * .27), f.x(), f.y(), f.z(), .10 * grown), i % 2 == 0 ? TideBlocks.FOAM : TideBlocks.PALE);
        }
        water.finish();
        stack.popPose();
    }

    static Vec3 side(Vec3 direction) {
        Vec3 side = UP.cross(direction).normalize();
        return side.lengthSqr() > .001 ? side : X;
    }
}
