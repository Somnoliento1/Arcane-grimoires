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

    void render(AbyssWater water, int tick, float partial) {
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
        gate(water, age, sealOpening, own ? .43F : 1);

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
            Vec3 way = path.direction(cue.progress()), back = way.scale(-1);
            int seed = (int) (cue.sequence() % 97);
            water.crown(cue.point(), back, 1.9, 1.7, elapsed, SPLASH_TICKS + 3, seed, 1);
            water.crown(cue.point(), way, 1.1, 1.3, elapsed - 1, SPLASH_TICKS, seed + 5, .9);
            water.ripple(cue.point(), way, .3 + 1.9 * AbyssWater.out(elapsed / SPLASH_TICKS), .42, .8 * (1 - elapsed / (SPLASH_TICKS + 1)));
            water.glow(cue.point(), 1.7 * (1 - elapsed / 8), AbyssWater.BURST, AbyssWater.LUMEN, 1 - elapsed / 7);
            water.spray(cue.point(), AbyssWater.UP, 26, .30, 2.2, elapsed, SPLASH_TICKS + 5, .10, seed + 9);
        }
    }

    /** The mouth of the seal: water that turns and falls into it, and the foam that the body drags out. */
    private void gate(AbyssWater water, float age, float opening, float size) {
        if (opening <= .001F) { return; }
        float open = opening * size;
        Vec3 way = cue.facing(), x = AbyssWater.side(way), y = way.cross(x), at = cue.origin();
        water.seal(at.add(way.scale(.03)), x, y, 1.75 * open, age * .07, opening);
        water.sheet(28, 5, (u, v) -> {
            double a = u * AbyssWater.TURN + v * 1.4, r = Mth.lerp(v, 1.32, .02) * open;
            return at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r)).add(way.scale((-.55 * v * v + .08) * size));
        }, AbyssWater.WATER.tint(AbyssWater.ABYSS, AbyssWater.TEAL).tile(5, 2).flow(.05, -.06).dense(.80, .95), (u, v) -> opening);
        for (int arm = 0; arm < 4; arm++) {
            double phase = arm * AbyssWater.TURN / 4 - age * .28;
            water.thread(t -> {
                double a = phase + t * 2.6, r = (1.55 - 1.05 * t) * open;
                return at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r)).add(way.scale((.14 - .3 * t) * size));
            }, 14, t -> .16 * open * (1 - .7 * t), 4, -.05, t -> opening * (1 - t * .8));
        }
        water.ripple(at.add(way.scale(.10)), way, 1.42 * open, .34 * size, opening);
        for (int i = 0; i < 12; i++) {
            double t = Mth.frac(age * .06 + AbyssWater.noise(i)), a = i * AbyssWater.GOLDEN + age * .1, r = 1.3 * open;
            Vec3 p = at.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r)).add(way.scale(.9 * t)).add(0, -1.1 * t * t, 0);
            water.sprite(p, .055 + .05 * AbyssWater.noise(i + 40), i % 3 == 0 ? AbyssWater.BUBBLE : AbyssWater.DROP, AbyssWater.SHALLOW, opening * (1 - t) * 1.4);
        }
    }

    private void creature(AbyssWater water, Curve curve, WallContact wall, double gape, float age, boolean own) {
        double size = headReserve(curve.length), neck = curve.length - size;
        Vec3 mouth = curve.at(curve.length), socket = curve.at(neck), way = cue.facing();
        if (mouth.distanceTo(socket) < .05) { return; }
        // It takes shape as it crosses the seal, and what would go into a wall stays out of sight.
        java.util.function.ToDoubleFunction<Vec3> shown = p -> {
            double seen = AbyssWater.ease((p.subtract(cue.origin()).dot(way) + .05) / .35);
            if (own) { seen *= .30 + .70 * AbyssWater.ease((p.distanceTo(water.eye) - .9) / 2.2); }
            return wall == null ? seen : seen * AbyssWater.ease((p.subtract(wall.point).dot(wall.normal) + .22) / .12);
        };
        AbyssLife.leviathan(water, d -> d < neck ? curve.at(neck - d) : cue.origin().subtract(way.scale(d - neck)), neck + .3, 1e6, socket, mouth, AbyssWater.UP, size,
                gape, AbyssWater.out((neck - 1) / 3), age, shown);
        // Water that the body tears away as it swims.
        for (int lane = 0; lane < 3; lane++) {
            double phase = lane * AbyssWater.TURN / 3 - age * .5;
            if (neck < .4) { break; }
            water.thread(t -> {
                double d = neck * t, a = phase + d * 1.7, r = .62 + .22 * Math.sin(d * 2.1 + age * .3);
                Vec3 axis = curve.tangent(d), x = AbyssWater.side(axis), y = axis.cross(x);
                return curve.at(d).add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
            }, Math.max(8, (int) (neck * 5)), t -> .10 * Math.min(1, t * 6), neck * 1.4, -.12, t -> .55 * Math.min(1, t * 5) * Math.pow(.5 + .5 * Math.sin(neck * t * 2.6 - age * .7 + phase), 2));
        }
        for (int i = 0; i < 18; i++) {
            double t = Mth.frac(age * .05 + AbyssWater.noise(i * 3)), d = curve.length * AbyssWater.noise(i * 3 + 1);
            Vec3 p = curve.at(d).add(AbyssWater.signed(i) * .7, .4 - 1.6 * t * t + .5 * t, AbyssWater.signed(i + 50) * .7);
            water.sprite(p, .05 + .06 * AbyssWater.noise(i + 9), i % 4 == 0 ? AbyssWater.BUBBLE : AbyssWater.DROP, i % 2 == 0 ? AbyssWater.FOAM : AbyssWater.SHALLOW, (1 - t) * 1.3);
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

    /** Water that winds around the arm that calls the leviathan. @param place where in the world it is, for its light */
    static void armFoam(PoseStack stack, MultiBufferSource buffers, ModelPart arm, boolean right, float age, Vec3 place) {
        if (age < 0 || age >= LeviathanBite.GESTURE_TICKS) { return; }
        double alpha = AbyssWater.out((age + 1) / 2) * (1 - AbyssWater.ease((age - 4) / 6)), x = right ? -.04 : .04;
        // The arm goes first, so that the water is seen through and not under it.
        if (buffers instanceof MultiBufferSource.BufferSource batch) { batch.endBatch(); }
        stack.pushPose();
        arm.translateAndRotate(stack);
        var water = AbyssWater.local(stack, age).lightAt(place);
        water.stream(t -> new Vec3(x, .05 + .72 * t, 0), 8, 10, t -> (.165 + .02 * Math.sin(t * 9 - age)) * (1 + .3 * t * t), AbyssWater.WATER.tile(2, 2).flow(.03, -.12).dense(.38, .85), t -> alpha * Math.min(1, t * 4), false);
        for (int lane = 0; lane < 3; lane++) {
            double phase = age * .92 + lane * AbyssWater.TURN / 3;
            water.thread(t -> new Vec3(x + Math.cos(phase + t * 4) * (.20 + .05 * t), .05 + t * .74, Math.sin(phase + t * 4) * (.20 + .05 * t)), 14, t -> .055, 2, -.1, t -> alpha);
        }
        water.glow(new Vec3(x, .74, 0), .26, AbyssWater.LUMEN, alpha * .7);
        water.finish();
        stack.popPose();
    }

    static Vec3 side(Vec3 direction) {
        Vec3 side = UP.cross(direction).normalize();
        return side.lengthSqr() > .001 ? side : X;
    }
}
