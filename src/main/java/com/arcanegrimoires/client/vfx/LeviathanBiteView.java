package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.model.LeviathanModel;
import com.arcanegrimoires.magic.LeviathanBite;
import com.arcanegrimoires.net.ArcaneVisuals.LeviathanCue;
import com.arcanegrimoires.net.ArcaneVisuals.LeviathanStage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

final class LeviathanBiteView {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "textures/entity/leviathan_water.png");
    static final RenderType MATERIAL = RenderType.entityTranslucent(TEXTURE);
    static final float SCALE = 1.45F;
    static final int COLOR = 0x9EFFFFFF;
    static final int BODY_SECTIONS = 4; // neck + body_1, body_2 and body_3
    static final int EXTRA_RINGS = 2;
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0);
    private static final int WATER = 0x49C9F1, FOAM = 0xE6FAFF;
    private static final int BITE_TICKS = 2;
    private static final int RETRACT_TICKS = 12;
    private static final int SEAL_CLOSE_TICKS = 4;
    private static final int FINISH_TICKS = BITE_TICKS + RETRACT_TICKS + SEAL_CLOSE_TICKS;
    private static final int SPLASH_TICKS = 9;
    private static final double HEAD_PIXELS = 30, TIP_PIXELS = 22, SECTION_PIXELS = 14;
    private static LeviathanModel<Entity> model;
    private static EntityModelSet modelSet;

    private final LeviathanCue cue;
    private final LeviathanBite.Path path;
    private final int received;

    LeviathanBiteView(LeviathanCue cue, int received) {
        this.cue = cue;
        this.received = received;
        this.path = LeviathanBite.Path.toward(cue.origin(), cue.target(), cue.facing());
    }

    LeviathanCue cue() { return cue; }

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(LeviathanModel.LAYER_LOCATION, LeviathanModel::createBodyLayer);
        LeviathanDelugeHead.register();
    }

    private static void prepareModel() {
        var set = Minecraft.getInstance().getEntityModels();
        if (model != null && set == modelSet) return;
        modelSet = set;
        model = new LeviathanModel<>(set.bakeLayer(LeviathanModel.LAYER_LOCATION));
    }

    boolean finished(int tick) {
        int elapsed = tick - received;
        return cue.stage() == LeviathanStage.START ? elapsed > LeviathanBite.WINDUP + cue.flight() + FINISH_TICKS
                : elapsed >= FINISH_TICKS;
    }

    void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, Vec3 eye, int tick, float partial) {
        float elapsed = tick - received + partial;
        if (elapsed < 0 || cue.origin().distanceToSqr(eye) > 80 * 80) return;
        boolean travelling = cue.stage() == LeviathanStage.START;
        float returnFraction = travelling ? 1 : 1 - ProceduralPlayerPose.inOutSine((elapsed - BITE_TICKS) / RETRACT_TICKS);
        float age = travelling ? elapsed : LeviathanBite.WINDUP + cue.progress() * cue.flight() + elapsed;
        float sealOpening = ProceduralPlayerPose.outCubic(age / LeviathanBite.WINDUP);
        if (!travelling) {
            sealOpening *= 1 - ProceduralPlayerPose.inOutSine((elapsed - BITE_TICKS - RETRACT_TICKS) / SEAL_CLOSE_TICKS);
        }
        seal(mesh, age, sealOpening);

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
            prepareModel();
            float gape = jawAngle(travelling ? progress : cue.progress(), travelling, elapsed);
            model.animate(age, gape);
            // The camera-space clipping plane prevents even an articulated claw or horn
            // from being rendered on the wrong side of the world-space portal.
            var clipped = new LeviathanPortalClip(buffers.getBuffer(MATERIAL), stack.last().pose(), cue.origin(), cue.facing(),
                    wall==null?null:wall.point, wall==null?null:wall.normal);
            renderCreature(stack, clipped, mesh, curve, eye, age);
            secondaryRings(mesh, curve, age, sealOpening);
        }
        if (cue.stage() == LeviathanStage.IMPACT && elapsed < SPLASH_TICKS) {
            Vec3 impactDirection = path.direction(cue.progress());
            Vec3 impactSide = side(impactDirection);
            splash(mesh, cue.point(), impactSide, impactDirection.cross(impactSide).normalize(), impactDirection, elapsed);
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

    static double headReserve(double length) { return Math.min(length, HEAD_PIXELS * SCALE / 16); }
    static double bodySpan(double available,float scale) { return Math.max(SECTION_PIXELS*scale/16, available/BODY_SECTIONS); }

    private void renderCreature(PoseStack stack, VertexConsumer vertices, ArcaneMesh mesh, Curve curve, Vec3 eye, float age) {
        double neckEnd = Math.max(0,curve.length - headReserve(curve.length));
        Vec3 mouth = curve.at(curve.length), neckBase = curve.at(neckEnd);
        Vec3 axis = mouth.subtract(neckBase).normalize();
        if(axis.lengthSqr()<.001)axis = cue.facing();
        // The skull's +8px neck joint and -22px snout exactly span this chord.
        float scale = (float)Math.min(SCALE, mouth.distanceTo(neckBase) * 16 / HEAD_PIXELS);
        if(scale < .015F)return;
        Vec3 up = axis.cross(side(axis)).normalize();
        Vec3 offset = up.scale(3*scale/16);
        stack.pushPose();
        stack.translate(mouth.x,mouth.y,mouth.z);
        orient(stack,axis);
        stack.scale(-scale,-scale,scale);
        // Model -Z is forward; the bite plane (y=3px) is centred on the contact.
        stack.translate(0,-3/16.0,TIP_PIXELS/16);
        model.renderSection(0,stack,vertices,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,COLOR);
        stack.popPose();

        if(neckEnd > .005){
            double span = bodySpan(neckEnd,scale);
            for(int part=0;part<BODY_SECTIONS;part++){
                double front=neckEnd-part*span;
                if(front<=.003)break;
                double back=Math.max(0,front-span);
                Vec3 a=bodyPoint(curve,front,neckEnd,offset);
                Vec3 b=bodyPoint(curve,back,neckEnd,offset);
                Vec3 heading=a.subtract(b).normalize();
                if(heading.lengthSqr()<.001)continue;
                double visible=front-back;
                // The final partially-emerged section still has its original longitudinal
                // proportions: the clipping plane (not a growing cap) hides its rear.
                float stretch=(float)(a.distanceTo(b)*span/visible*16/SECTION_PIXELS);
                stack.pushPose();
                stack.translate(a.x,a.y,a.z);
                orient(stack,heading);
                stack.scale(-scale,-scale,stretch);
                model.renderSection(part+1,stack,vertices,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,COLOR);
                stack.popPose();

                if(part==1){
                    Vec3 shoulder=a.subtract(heading.scale(3*stretch/16));
                    stack.pushPose();
                    stack.translate(shoulder.x,shoulder.y,shoulder.z);
                    orient(stack,heading);
                    stack.scale(-scale,-scale,scale);
                    model.renderClaws(stack,vertices,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,COLOR);
                    stack.popPose();
                    if(front>1.05*scale)clawFoam(mesh,shoulder,heading,scale,age,eye);
                }
            }
            bodyFoam(mesh,curve,neckEnd,offset,scale,age,eye);
        }
    }

    private static Vec3 bodyPoint(Curve curve,double distance,double end,Vec3 offset){
        return curve.at(distance).add(offset.scale(ProceduralPlayerPose.inOutSine((float)(distance/end))));
    }

    private void bodyFoam(ArcaneMesh mesh,Curve curve,double end,Vec3 offset,float scale,float age,Vec3 eye){
        double growth=Math.min(1,end/.8);
        for(int lane=0;lane<2;lane++){
            double phase=lane*Math.PI-age*.54;
            mesh.ribbon(t->{
                double d=end*t;
                Vec3 center=bodyPoint(curve,d,end,offset);
                Vec3 tangent=curve.tangent(d), side=side(tangent), up=tangent.cross(side).normalize();
                double r=.55*scale*(.72+.28*Math.sin(t*Math.PI)) * Math.min(1,t*6);
                double angle=phase+d*2.9;
                // The loops start at the seal and stay on its forward side.
                return forwardOnly(center.add(side.scale(Math.cos(angle)*r)).add(up.scale(Math.sin(angle)*r)));
            },Math.max(8,(int)Math.ceil(end*7)),eye.subtract(curve.at(end*.55)).normalize(),
                    .064*scale*growth,WATER,FOAM,.82F);
        }
    }

    private void clawFoam(ArcaneMesh mesh,Vec3 shoulder,Vec3 heading,float scale,float age,Vec3 eye){
        Vec3 side=side(heading),up=heading.cross(side).normalize();
        for(int sign:new int[]{-1,1}){
            Vec3 root=shoulder.add(side.scale(sign*.43*scale)).add(up.scale(-.26*scale));
            Vec3 tip=root.add(side.scale(sign*.82*scale)).add(up.scale(-.40*scale)).add(heading.scale(.36*scale));
            double phase=age*.62+sign*.8;
            mesh.ribbon(t->{
                Vec3 center=root.lerp(tip,t);
                double r=.13*scale*Math.sin(Math.PI*t);
                return forwardOnly(center.add(up.scale(Math.cos(phase+t*7)*r)).add(heading.scale(Math.sin(phase+t*7)*r)));
            },13,eye.subtract(shoulder).normalize(),.055*scale,WATER,FOAM,.88F);
        }
    }

    private Vec3 forwardOnly(Vec3 p){
        Vec3 normal=cue.facing();
        double distance=p.subtract(cue.origin()).dot(normal);
        return distance>=0?p:p.subtract(normal.scale(distance));
    }

    private void secondaryRings(ArcaneMesh mesh, Curve curve, float age, float opening) {
        for(int i=0;i<EXTRA_RINGS;i++){
            double at=curve.length*(i==0?.30:.62);
            float expand=opening*ProceduralPlayerPose.outCubic((float)((curve.length-(i==0?1.1:2.3))/2.1));
            if(expand<=.01)continue;
            Vec3 center=curve.at(at),direction=curve.tangent(at),side=side(direction),up=direction.cross(side).normalize();
            double radius=(i==0?1.01:.91)*expand;
            mesh.ring(center,side,up,radius,age*.09*(i==0?1:-1),36,.075,WATER,expand*.65F);
            mesh.ring(center,side,up,radius,0,36,.027,FOAM,expand*.95F);
            mesh.ring(center,side,up,radius*.89,-age*.12,32,.020,WATER,expand*.80F);
            for(int wave=0;wave<3;wave++){
                double phase=age*.36+wave*Math.PI*2/3+i;
                mesh.ribbon(t->ArcaneMesh.radial(center,side,up,radius*(.86+.13*t),phase+t*1.9),
                        9,direction,.042,WATER,FOAM,expand*.82F);
            }
        }
    }

    /** Local-only particles, emitted once on the authoritative impact packet. */
    static void impactParticles(ClientLevel level,LeviathanCue cue){
        if(cue.stage()!=LeviathanStage.IMPACT)return;
        Vec3 center=cue.point(),direction=LeviathanBite.Path.toward(cue.origin(),cue.target(),cue.facing()).direction(cue.progress());
        Vec3 side=side(direction),up=direction.cross(side).normalize();
        Random random=new Random(cue.sequence()*31+cue.player());
        for(int i=0;i<70;i++){
            double theta=random.nextDouble()*Math.PI*2, radius=.10+random.nextDouble()*.27;
            Vec3 radial=side.scale(Math.cos(theta)).add(up.scale(Math.sin(theta)));
            Vec3 start=center.add(radial.scale(radius));
            Vec3 motion=radial.scale(.12+random.nextDouble()*.30).add(direction.scale(.04+random.nextDouble()*.12));
            var particle=i<42?ParticleTypes.SPLASH:i<58?ParticleTypes.BUBBLE_POP:ParticleTypes.CLOUD;
            level.addParticle(particle,start.x,start.y,start.z,motion.x,motion.y+.055,motion.z);
        }
    }

    private void seal(ArcaneMesh mesh, float age, float opening) {
        if (opening <= .001F) { return; }
        float alpha = opening;
        Vec3 normal = cue.facing(), side = side(normal), up = normal.cross(side).normalize();
        Vec3 origin = cue.origin();
        RunicSeal.draw(mesh, Grimoires.get("abyssal_tides"), origin, side, up, 1.16 * opening, age * 16, alpha * .88F);
        for (int wave = 0; wave < 3; wave++) {
            double phase = age * .65 + wave * Math.PI * 2 / 3;
            mesh.ribbon(t -> ArcaneMesh.radial(origin, side, up, (.62 + t * .57) * opening, phase + t * 1.7),
                    13, normal, .09, WATER, FOAM, alpha);
        }
    }

    private static void splash(ArcaneMesh mesh, Vec3 origin, Vec3 side, Vec3 up, Vec3 direction, float age) {
        float progress = Mth.clamp(age / SPLASH_TICKS, 0, 1);
        float fade = 1 - progress;
        double spread = .34 + 2.12 * ProceduralPlayerPose.outCubic(progress);
        mesh.ring(origin, side, up, spread, 0, 40, .09, WATER, fade * .55F);
        mesh.ring(origin, side, up, spread, 0, 40, .024, FOAM, fade);
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.PI * 2 / 10 + .26;
            Vec3 radial = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 start = origin.add(radial.scale(spread * .75));
            Vec3 end = origin.add(radial.scale(spread + .28)).add(direction.scale(.48 * progress)).add(0, -.48 * progress * progress, 0);
            mesh.cross(start, end, .035, FOAM, fade * .85F);
        }
    }

    static void armFoam(PoseStack stack, MultiBufferSource buffers, ModelPart arm, boolean right, float age) {
        if (age < 0 || age >= LeviathanBite.GESTURE_TICKS) { return; }
        float alpha = ProceduralPlayerPose.outCubic((age + 1) / 2) * (1 - ProceduralPlayerPose.inOutSine((age - 4) / 6));
        stack.pushPose();
        arm.translateAndRotate(stack);
        var mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning())).twoSided();
        double centerX = right ? -.04 : .04;
        for (int i = 0; i < 3; i++) {
            double phase = age * .92 + i * Math.PI * 2 / 3;
            mesh.ribbon(t -> new Vec3(centerX + Math.cos(phase + t * 2.3) * .17,
                            .09 + t * .55, Math.sin(phase + t * 2.3) * .17),
                    11, X, .060, WATER, FOAM, alpha * .91F);
        }
        stack.popPose();
    }

    static Vec3 side(Vec3 direction) {
        Vec3 side = UP.cross(direction).normalize();
        return side.lengthSqr() > .001 ? side : X;
    }

    static void orient(PoseStack stack, Vec3 forward) {
        float yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        float pitch = (float) Math.toDegrees(Math.atan2(-forward.y, forward.horizontalDistance()));
        stack.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        stack.mulPose(Axis.XP.rotationDegrees(-pitch));
    }

}
