package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.client.model.LeviathanModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import com.arcanegrimoires.net.ArcaneVisuals.DelugeState;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class LeviathanDelugeView {
    static final int SEGMENTS = 19;
    static final float HEAD_SCALE = 4.5F * 1.5F;
    static final int MODEL_COLOR=0xE6FFFFFF;
    private static final RenderType DRAGON_MATERIAL=RenderType.entityTranslucent(LeviathanBiteView.TEXTURE);
    private static final double HEAD_LENGTH=30*HEAD_SCALE/16.0;
    private static final double BODY_STEP=14*HEAD_SCALE/16.0;
    static final double FULL_LENGTH=HEAD_LENGTH+17*BODY_STEP+45*HEAD_SCALE/16.0;
    static final double PREVIEW_LENGTH=HEAD_LENGTH+3*BODY_STEP;
    private static final double SKY_HEIGHT = LeviathanDeluge.SKY_HEIGHT;
    private static final int PATH_STEPS = 480, SEALS = 5;
    private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final int ABYSS = 0x164B91, WATER = 0x27C6E6, FOAM = 0xE9FFFF;
    private static final double TURN = Math.PI * 2;
    // Blending the flood without writing depth keeps the submerged bubbles
    // and currents visible while still respecting solid terrain depth.
    private static final RenderType FLOOD_MATERIAL = RenderType.create("arcane_deluge_volume", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 131072, false, true, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(LeviathanDelugeHead.TEXTURE, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static LeviathanModel<Entity> model;
    private static EntityModelSet modelSet;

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
    private static void prepareModel(){
        var set=Minecraft.getInstance().getEntityModels();
        if(model!=null&&modelSet==set)return;
        modelSet=set;
        model=new LeviathanModel<>(set.bakeLayer(LeviathanModel.LAYER_LOCATION),true);
    }

    void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, Vec3 eye, Entity caster, int tick, float partial) {
        float age = age(tick + partial);
        if (age < 0 || age >= LeviathanDeluge.DURATION) { return; }
        if (age < LeviathanDeluge.DESCENT_TICKS + 10 && origin.distanceToSqr(eye) < 80 * 80) {
            Vec3 feet = caster == null ? origin : caster.getPosition(partial);
            invocation(mesh, feet, eye, age);
        }
        if (center.distanceToSqr(eye) > 112 * 112) { return; }
        float impactAge = age - LeviathanDeluge.DESCENT_TICKS;
        if (impactAge < 12) { seals(mesh, age, impactAge); }
        if (impactAge < 16) { dragon(stack, buffers, mesh, age, impactAge); }
        if (impactAge >= 0) {
            if (impactAge < 22) { impact(mesh, impactAge); }
            inundation(stack, buffers, mesh, eye, impactAge);
        }
    }

    private void invocation(ArcaneMesh mesh, Vec3 feet, Vec3 eye, float age) {
        float alpha = ProceduralPlayerPose.outCubic(age / 7) * (1 - ProceduralPlayerPose.inOutSine((age - LeviathanDeluge.DESCENT_TICKS) / 10));
        Vec3 floor = new Vec3(feet.x, origin.y + .05, feet.z);
        RunicSeal.draw(mesh, Grimoires.get("abyssal_tides"), floor, EAST, SOUTH, 1.75 * alpha, age * 3.5, alpha * .74F);
        for (int i = 0; i < 7; i++) {
            double angle = i * TURN / 7 + age * .035;
            Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 base = floor.add(radial.scale(1.5 + .23 * Math.sin(i * 2.4)));
            Vec3 top = base.add(0, 5.7 + 1.7 * Math.sin(i * 1.8 + .3), 0);
            Vec3 side = new Vec3(-radial.z, 0, radial.x);
            double width = .10 + .055 * (i % 3);
            mesh.gradient(base.subtract(side.scale(width)), base.add(side.scale(width)), top.add(side.scale(width * .36)),
                    top.subtract(side.scale(width * .36)), WATER, alpha * .32F, FOAM, 0);
            mesh.line(base.add(0, .3, 0), top.subtract(0, .7, 0), side, .043, FOAM, alpha * .68F);
        }
        for (int i = 0; i < 14; i++) {
            double a = i * 2.399963 + age * .085;
            double t = (age * .045 + i * .137) % 1;
            Vec3 point = floor.add(Math.cos(a) * (1.05 + .4 * (i % 3)), t * 6.0, Math.sin(a) * (1.05 + .4 * (i % 3)));
            bubble(mesh, point, eye, .095 + .055 * (i % 4), alpha * (float) Math.sin(t * Math.PI));
        }
    }

    private void seals(ArcaneMesh mesh, float age, float impactAge) {
        float dissolve = 1 - ProceduralPlayerPose.inOutSine(impactAge / 12);
        for (int i = 0; i < SEALS; i++) {
            float openingAge=i==0?age:age-LeviathanDeluge.DIVE_START-(i-1)*6;
            float open = ProceduralPlayerPose.outCubic(openingAge / (i==0?19:8)) * dissolve;
            if (open <= .01) { continue; }
            double radius = (20.25 - i * 2.02) * open;
            Vec3 at = center.add(0, SKY_HEIGHT - i * (SKY_HEIGHT-5.6)/4, 0);
            double spin = age * (i % 2 == 0 ? 5.2 : -6.1) + 23 * i;
            mesh.ring(at, EAST, SOUTH, radius * 1.035, spin * .01, 64, .23, ABYSS, open * .62F);
            RunicSeal.draw(mesh, Grimoires.get("abyssal_tides"), at, EAST, SOUTH, radius, spin, open * .95F);
            mesh.ring(at.add(0, .11, 0), EAST, SOUTH, radius * .96, 0, 72, .035, FOAM, open * .88F);
            mesh.glowDisc(at, EAST, SOUTH, radius * .71, ABYSS, open * .14F);
            for (int arm = 0; arm < 4; arm++) {
                double phase = arm * TURN / 4 - age * .13 * (i % 2 == 0 ? 1 : -1);
                vortex(mesh, at, radius, phase, open * (i == 0 ? .88F : .52F));
                mesh.ribbon(t -> ArcaneMesh.radial(at.add(0, .09 + .10 * t, 0), EAST, SOUTH,
                                radius * (.08 + .69 * t), phase + 2.7 * t),
                        20, UP, radius * .052, WATER, FOAM, open * (i == 0 ? .92F : .65F));
            }
        }
    }

    private static void vortex(ArcaneMesh mesh, Vec3 at, double radius, double phase, float alpha) {
        for (int section = 0; section < 22; section++) {
            double t = section / 22.0, next = (section + 1.0) / 22;
            double r = radius * (.08 + .69 * t), r2 = radius * (.08 + .69 * next);
            double w = radius * .105 * Math.sin(Math.PI * t), w2 = radius * .105 * Math.sin(Math.PI * next);
            double a = phase + 2.7 * t, a2 = phase + 2.7 * next;
            Vec3 p = ArcaneMesh.radial(at, EAST, SOUTH, r - w, a), q = ArcaneMesh.radial(at, EAST, SOUTH, r + w, a);
            Vec3 p2 = ArcaneMesh.radial(at, EAST, SOUTH, r2 - w2, a2), q2 = ArcaneMesh.radial(at, EAST, SOUTH, r2 + w2, a2);
            mesh.gradient(p, p2, q2, q, ABYSS, alpha * .23F, WATER, alpha * .18F);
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

    static int visibleSections(float age){
        if(age<LeviathanDeluge.HEAD_START)return 0;
        if(age<LeviathanDeluge.HEAD_END)return 1;
        if(age<LeviathanDeluge.DIVE_START)return 4;
        return SEGMENTS;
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

    private void dragon(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age, float impactAge) {
        int available=visibleSections(age);
        if(available==0)return;
        double distance=emergence(age,length);
        if(impactAge>=0)distance=length+FULL_LENGTH*impactAge/16;
        if(distance<.01)return;
        prepareModel();
        float scan=ProceduralPlayerPose.inOutSine((age-25)/4)*(1-ProceduralPlayerPose.inOutSine((age-72)/6));
        float arms=ProceduralPlayerPose.outCubic((age-42)/8);
        float swim=age<LeviathanDeluge.DIVE_START?.25F:.25F+.75F*ProceduralPlayerPose.inOutSine((age-75)/14);
        model.animateDeluge(age,gape(age),scan,arms,swim);
        int alpha=impactAge<0?230:Math.round(230*(1-ProceduralPlayerPose.inOutSine(impactAge/16)));
        if(alpha<=0)return;
        int color=impactAge<0?MODEL_COLOR:(alpha<<24)|0xFFFFFF;
        // The same geometric plane clipping used by Fauces, now with the requested
        // dense alpha on ALL faces and a second plane at the ground to dissolve the dive.
        VertexConsumer clipped=new LeviathanPortalClip(buffers.getBuffer(DRAGON_MATERIAL),stack.last().pose(),
                portal(),new Vec3(0,-1,0),center,UP,false);
        Vec3 mouth=swimPoint(distance,age),socket=swimPoint(distance-HEAD_LENGTH,age);
        Vec3 heading=mouth.subtract(socket).normalize();
        if(heading.lengthSqr()<.001)heading=new Vec3(0,-1,0);
        if(impactAge<5){
            stack.pushPose();stack.translate(mouth.x,mouth.y,mouth.z);
            orientDragon(stack,heading);stack.scale(-HEAD_SCALE,-HEAD_SCALE,HEAD_SCALE);
            stack.translate(0,0,22/16.0);
            model.renderDelugeSection(0,stack,clipped,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,color);
            stack.popPose();
        }
        for(int section=1;section<available;section++){
            double front=distance-HEAD_LENGTH-(section-1)*BODY_STEP;
            double back=front-BODY_STEP;
            // Skip wholly unmanifested sections and sections that have already
            // submerged. Border sections are cut at the exact portal/ground planes.
            if(front < -BODY_STEP*.18)break;
            if(back>length+BODY_STEP && section!=SEGMENTS-1)continue;
            if(section==SEGMENTS-1&&front-45*HEAD_SCALE/16.0>length+1)continue;
            Vec3 a=swimPoint(front,age),b=swimPoint(back,age);
            Vec3 axis=a.subtract(b).normalize();
            if(axis.lengthSqr()<.001)axis=new Vec3(0,-1,0);
            stack.pushPose();stack.translate(a.x,a.y,a.z);
            orientDragon(stack,axis);
            // Uniform model scale. The original dorsal plates, claws and fins
            // never stretch into invented rectangular body pieces.
            stack.scale(-HEAD_SCALE,-HEAD_SCALE,HEAD_SCALE);
            model.renderDelugeSection(section,stack,clipped,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,color);
            stack.popPose();
            if(front>0&&back<length&&section<SEGMENTS-1){
                Vec3 side=LeviathanBiteView.side(axis),up=axis.cross(side).normalize();
                double radius=(3.65-2.75*(section/(double)(SEGMENTS-1)));
                double phase=age*.26-section*.86;
                Vec3 start=swimPoint(Math.min(length,front),age),end=swimPoint(Math.max(0,back),age);
                for(int lane=0;lane<2;lane++){
                    double spin=phase+lane*Math.PI;
                    mesh.ribbon(t->{
                        Vec3 p=start.lerp(end,t).add(side.scale(Math.cos(spin+t*2.1)*radius))
                                .add(up.scale(Math.sin(spin+t*2.1)*radius*.85));
                        return new Vec3(p.x,Math.clamp(p.y,center.y,portal().y),p.z);
                    },10,axis,.13,WATER,FOAM,(alpha/230F)*.71F);
                }
            }
        }
        if(age>=LeviathanDeluge.ARMS_END&&age<LeviathanDeluge.DIVE_START+4)roarFoam(mesh,age,mouth,heading);
    }

    /** Keep a stable roll axis while the dragon hangs almost vertically. Vanilla
     * yaw from an almost-zero horizontal tangent otherwise spins the head and claws. */
    private void orientDragon(PoseStack stack,Vec3 axis){
        Vec3 ref=center.subtract(origin).multiply(1,0,1).normalize();
        if(ref.lengthSqr()<.01)ref=SOUTH;
        float nearVertical=ProceduralPlayerPose.inOutSine((float)((Math.abs(axis.y)-.78)/.20));
        Vec3 dorsal=UP.scale(1-nearVertical).add(ref.scale(nearVertical));
        dorsal=dorsal.subtract(axis.scale(dorsal.dot(axis))).normalize();
        if(dorsal.lengthSqr()<.001)dorsal=ref.subtract(axis.scale(ref.dot(axis))).normalize();
        if(dorsal.lengthSqr()<.001)dorsal=axis.cross(EAST).normalize();
        Vec3 side=dorsal.cross(axis).normalize(),up=axis.cross(side).normalize();
        var basis=new org.joml.Matrix3f()
                .setColumn(0,(float)-side.x,(float)-side.y,(float)-side.z)
                .setColumn(1,(float)up.x,(float)up.y,(float)up.z)
                .setColumn(2,(float)-axis.x,(float)-axis.y,(float)-axis.z);
        stack.mulPose(new org.joml.Quaternionf().setFromNormalized(basis));
    }

    private void roarFoam(ArcaneMesh mesh,float age,Vec3 mouth,Vec3 heading){
        Vec3 side=LeviathanBiteView.side(heading),up=heading.cross(side).normalize();
        for(int i=0;i<3;i++){
            float t=Mth.clamp((age-LeviathanDeluge.ARMS_END-i*6)/15,0,1);
            if(t<=0||t>=1)continue;
            Vec3 at=mouth.add(heading.scale(t*5.5));
            double radius=2.6+9*ProceduralPlayerPose.outCubic(t);
            float alpha=(1-t)*ProceduralPlayerPose.outCubic(t*5);
            mesh.ring(at,side,up,radius,0,64,.24,WATER,alpha*.7F);
            mesh.ring(at,side,up,radius,0,64,.055,FOAM,alpha);
        }
    }

    private void impact(ArcaneMesh mesh, float age) {
        float power = 1 - ProceduralPlayerPose.inOutSine(age / 22);
        double radius = .4 + LeviathanDeluge.RADIUS * ProceduralPlayerPose.outCubic(age / 16);
        Vec3 floor = center.add(0, .09, 0);
        mesh.glowDisc(floor, EAST, SOUTH, radius, WATER, power * .20F);
        mesh.ring(floor, EAST, SOUTH, radius, 0, 72, .35 + power * .30, WATER, power * .7F);
        mesh.ring(floor.add(0, .16, 0), EAST, SOUTH, radius, 0, 72, .10, FOAM, power);
        for (int i = 0; i < 12; i++) {
            double angle = i * TURN / 12 + age * .027;
            Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 normal = UP.cross(radial);
            double height = (3.8 + 8.6 * Math.sin(Math.PI * (i + .5) / 12)) * Math.sin(Math.PI * Mth.clamp((age + 1) / 22, 0, 1));
            mesh.ribbon(t -> floor.add(radial.scale(radius * (.05 + t * .70))).add(0, height * Math.sin(Math.PI * t), 0),
                    20, normal, .49 + .5 * power, WATER, FOAM, power * .88F);
        }
        double plume = 13 * Math.sin(Math.PI * Mth.clamp((age + 1) / 22, 0, 1));
        for (int i = 0; i < 6; i++) {
            double phase = i * TURN / 6 + age * .15;
            Vec3 base = ArcaneMesh.radial(center, EAST, SOUTH, 1.15, phase);
            Vec3 tip = ArcaneMesh.radial(center.add(0, plume, 0), EAST, SOUTH, 2.9, phase + .76);
            Vec3 tangent = new Vec3(-Math.sin(phase), 0, Math.cos(phase));
            mesh.gradient(base.subtract(tangent.scale(.65)), base.add(tangent.scale(.65)), tip.add(tangent.scale(.14)),
                    tip.subtract(tangent.scale(.14)), WATER, power * .34F, FOAM, 0);
            mesh.ribbon(t -> ArcaneMesh.radial(center.add(0, plume * t, 0), EAST, SOUTH, .36 + t * 2.35, phase + t * 2.8),
                    14, UP, .65 * power, WATER, FOAM, power * .94F);
        }
    }

    private void inundation(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, Vec3 eye, float age) {
        float drain = 1 - ProceduralPlayerPose.inOutSine((age - LeviathanDeluge.FLOOD_TICKS) / LeviathanDeluge.DRAIN_TICKS);
        float rise = ProceduralPlayerPose.outCubic((age + 1) / 10);
        double radius = LeviathanDeluge.RADIUS * ProceduralPlayerPose.outCubic((age + 1) / 8) * (.35 + .65 * drain);
        double height = LeviathanDeluge.HEIGHT * rise * drain;
        if (height < .025 || drain <= .001F) { return; }
        VertexConsumer vertices = buffers.getBuffer(FLOOD_MATERIAL);
        int slices = 64, rows = 8;
        int surface = argb(0xC5F5FF, .32F * drain);
        int deep = argb(0x488BC4, .21F * drain);
        int rim = argb(0xC3EFFB, .32F * drain);
        for (int step = 0; step < slices; step++) {
            double a = step * TURN / slices, b = (step + 1) * TURN / slices;
            for (int band = 0; band < rows; band++) {
                double inner = radius * band / rows, outer = radius * (band + 1) / rows;
                waterQuad(stack, vertices, surface(inner, a, height, age), surface(outer, a, height, age),
                        surface(outer, b, height, age), surface(inner, b, height, age), UP, surface, surface);
            }
            Vec3 topA = surface(radius, a, height, age), topB = surface(radius, b, height, age);
            Vec3 bottomA = new Vec3(topA.x, center.y, topA.z), bottomB = new Vec3(topB.x, center.y, topB.z);
            Vec3 normal = new Vec3(Math.cos((a + b) / 2), 0, Math.sin((a + b) / 2));
            for (int layer = 0; layer < 3; layer++) {
                double low = layer / 3.0, high = (layer + 1) / 3.0;
                waterQuad(stack, vertices, bottomA.lerp(topA, low), bottomB.lerp(topB, low),
                        bottomB.lerp(topB, high), bottomA.lerp(topA, high), normal, deep, layer == 2 ? rim : deep);
            }
        }
        for (int flow = 0; flow < 6; flow++) {
            double phase = flow * TURN / 6 + age * .052;
            mesh.ribbon(t -> surface(radius * (.17 + .81 * t), phase + 2.9 * t, height, age).add(0, .056, 0),
                    28, UP, .29, WATER, FOAM, drain * rise * .81F);
            double depth = height * (.27 + .19 * (flow % 3));
            mesh.ribbon(t -> ArcaneMesh.radial(center.add(0, depth + .18 * Math.sin(t * 7 + age * .05), 0), EAST, SOUTH,
                            radius * (.21 + .68 * t), phase - t * 2.1),
                    16, UP, .15, ABYSS, WATER, drain * rise * .52F);
        }
        for (int wave = 0; wave < 3; wave++) {
            double phase = wave * TURN / 3 + age * .073;
            double bandRadius = radius * (.25 + .27 * wave);
            for (int section = 0; section < slices; section++) {
                double a = phase + section * TURN / slices, b = phase + (section + 1) * TURN / slices;
                float brightness = (float) Math.pow(.5 + .5 * Math.sin(a * 3 - age * .09 + wave), 2);
                double r1 = bandRadius + .42 * Math.sin(a * 4 + age * .08);
                double r2 = bandRadius + .42 * Math.sin(b * 4 + age * .08);
                mesh.line(surface(r1, a, height, age).add(0, .06, 0), surface(r2, b, height, age).add(0, .06, 0),
                        UP, .15, FOAM, drain * rise * brightness * .52F);
            }
        }
        for (int i = 0; i < slices; i++) {
            double a = i * TURN / slices, b = (i + 1) * TURN / slices;
            mesh.line(surface(radius, a, height, age).add(0, .046, 0), surface(radius, b, height, age).add(0, .046, 0),
                    UP, .073, FOAM, drain * rise * .84F);
        }
        for (int i = 0; i < 42; i++) {
            double t = (age * (.022 + .003 * (i % 4)) + i * .137) % 1;
            double a = i * 2.399963 + age * .041;
            double r = radius * (.14 + .82 * Math.sqrt((i + .8) / 42));
            Vec3 point = center.add(Math.cos(a) * r, t * height, Math.sin(a) * r);
            if (age > LeviathanDeluge.FLOOD_TICKS) { point = point.add(0, (1 - drain) * (1.5 + i % 4), 0); }
            bubble(mesh, point, eye, .13 + .075 * (i % 5), drain * rise * (float) Math.sin(t * Math.PI));
        }
        if (age > LeviathanDeluge.FLOOD_TICKS) {
            double progress = (age - LeviathanDeluge.FLOOD_TICKS) / LeviathanDeluge.DRAIN_TICKS;
            for (int i = 0; i < 24; i++) {
                double angle = i * 2.399963;
                double band = LeviathanDeluge.RADIUS * (.18 + .68 * Math.sqrt((i + .5) / 24));
                Vec3 at = ArcaneMesh.radial(center.add(0, height + progress * (2.8 + i % 5), 0), EAST, SOUTH,
                        band + progress * .55, angle);
                bubble(mesh, at, eye, .12 + .11 * (i % 3), drain * .95F);
            }
        }
    }

    private Vec3 surface(double radius, double angle, double height, float age) {
        double wave = (.28 * Math.sin(radius * 1.05 - age * .25) + .16 * Math.sin(angle * 5 + radius * .77 + age * .16))
                * Math.min(1, height / 2) * Math.min(1, radius);
        return center.add(Math.cos(angle) * radius, height + wave, Math.sin(angle) * radius);
    }

    private static void bubble(ArcaneMesh mesh, Vec3 point, Vec3 eye, double radius, float alpha) {
        Vec3 toward = eye.subtract(point).normalize();
        Vec3 side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
        mesh.ring(point, side, up, radius, 0, 12, .040, WATER, alpha * .62F);
        mesh.ring(point, side, up, radius, 0, 12, .014, FOAM, alpha * .88F);
        mesh.glowDisc(point.add(side.scale(-radius * .36)).add(up.scale(radius * .40)), side, up, radius * .29, FOAM, alpha * .89F);
    }

    private static int argb(int rgb, float alpha) { return ((int) (255 * Mth.clamp(alpha, 0, 1)) << 24) | rgb; }

    private static void waterQuad(PoseStack stack, VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                  Vec3 normal, int lower, int upper) {
        waterVertex(stack, vertices, a, normal, lower);
        waterVertex(stack, vertices, b, normal, lower);
        waterVertex(stack, vertices, c, normal, upper);
        waterVertex(stack, vertices, d, normal, upper);
    }

    private static void waterVertex(PoseStack stack, VertexConsumer vertices, Vec3 p, Vec3 normal, int color) {
        vertices.addVertex(stack.last().pose(), (float) p.x, (float) p.y, (float) p.z)
                .setColor(color).setUv(.94F, .94F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(stack.last(), (float) normal.x, (float) normal.y, (float) normal.z);
    }

    Vec3 shake(Vec3 position, float tick) {
        float impact = age(tick) - LeviathanDeluge.DESCENT_TICKS;
        if (impact < 0 || impact >= 22) { return Vec3.ZERO; }
        double power = 6.8 * Math.max(0, 1 - position.distanceTo(center) / 52) * Math.exp(-impact * .15);
        return new Vec3(Math.sin(impact * 1.8) * power * .62, Math.cos(impact * 2.1) * power, 0);
    }
}
