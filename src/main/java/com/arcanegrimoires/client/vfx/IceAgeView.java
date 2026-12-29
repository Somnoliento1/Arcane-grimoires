package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.IceAge;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

final class IceAgeView implements CinemaScript {
    private static final Map<Integer,IceAgeView> ACTIVE = new HashMap<>();
    private static final int VIEW_RANGE = IceAge.RADIUS * 2;
    private static final int FROST = 0xBDEBFF, BLUE = 0x428FED;
    private static final Vec3 UP = new Vec3(0,1,0), X = new Vec3(1,0,0), Z = new Vec3(0,0,1);
    private final int id;
    private final Vec3 center, front, side;
    private int start;
    private static int clock;

    private IceAgeView(ArcaneVisuals.IceCue cue) {
        id = cue.player();
        center = cue.from();
        front = new Vec3(cue.to().x,0,cue.to().z).normalize();
        side = new Vec3(-front.z,0,front.x);
    }

    static void receive(ArcaneVisuals.IceCue cue,int tick) {
        int age = (int)cue.to().y;
        if (age<=0) ACTIVE.remove(cue.player());
        if (age<0) return;
        var scene = ACTIVE.computeIfAbsent(cue.player(), key -> new IceAgeView(cue));
        // Preserve the script identity and camera interpolation across resyncs.
        scene.start = tick-age;
        clock=tick;
    }

    static void clear() { ACTIVE.clear(); }
    static Collection<IceAgeView> scenes() { return ACTIVE.values(); }

    @Override public int caster() { return id; }
    @Override public float age(float now) { return now-start; }
    @Override public int cameraReturn() { return IceAge.CHANNEL * 85 / 100; }
    @Override public int cameraEnd() { return IceAge.CHANNEL; }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world,float partial,float elapsed) {
        // Keep the original four shots in the same proportions as the channel grows.
        float age = elapsed * 60 / IceAge.CHANNEL;
        Vec3 chest = player.getPosition(partial).add(0,1.23,0);
        if (age<16 || age>=33 && age<41) {
            boolean reverse = age>=33;
            double slide = reverse ? -2.9+(age-33)*.1 : 3.6-age*.07;
            Vec3 eye = chest.add(side.scale(slide)).add(front.scale(reverse ? -1.9 : 2.9))
                    .add(0,reverse ? 1.2 : .75-age*.05,0);
            return SpellCinema.look(world,player,chest,eye,chest.add(front.scale(reverse ? 1.55 : .4)),68,reverse ? 3 : 1);
        }
        boolean wide = age>=41;
        double r = IceAge.radius(elapsed);
        double turn = wide ? (age-41)*.032-1.05 : (age-16)*.045+.42;
        Vec3 focus = center.add(0,2.5,0);
        Vec3 orbit = side.scale(Math.sin(turn)).subtract(front.scale(Math.cos(turn)));
        Vec3 eye = focus.add(orbit.scale(12+r*.76)).add(0,9+r*1.36,0);
        // Climb above the spires before sweeping sideways, so a growing spire cannot
        // pull a panoramic shot back to the ground. Still respect a cave ceiling.
        Vec3 high = SpellCinema.clip(world,player,focus,new Vec3(focus.x,eye.y,focus.z));
        return SpellCinema.look(world,player,high,new Vec3(eye.x,high.y,eye.z),focus,76,wide ? 4 : 2);
    }

    static boolean pose(HumanoidModel<?> model,Player player,float partial) {
        var scene = ACTIVE.get(player.getId());
        if (scene==null || scene.age(clock+partial)>=IceAge.CHANNEL) return false;
        Vec3 delta = scene.center.subtract(player.getPosition(partial).add(0,1.38,0));
        float pitch = (float)Math.atan2(-delta.y,delta.horizontalDistance());
        float yaw = Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-delta.x,delta.z))
                - Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot))*Mth.DEG_TO_RAD;
        model.body.setRotation(.09F,0,0);
        model.head.setRotation(pitch*.72F,yaw,0);
        model.rightArm.setRotation(pitch-Mth.HALF_PI,yaw-.22F,-.12F);
        model.leftArm.setRotation(pitch-Mth.HALF_PI,yaw+.22F,.12F);
        model.rightLeg.setRotation(.18F,0,.13F);
        model.leftLeg.setRotation(-.12F,0,-.13F);
        return true;
    }

    static void tick(ClientLevel level,int tick) {
        clock=tick;
        ACTIVE.values().removeIf(s -> s.age(tick)>=IceAge.DURATION);
        if (ACTIVE.isEmpty()) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (var s : ACTIVE.values()) {
            if (eye.subtract(s.center).horizontalDistanceSqr()>VIEW_RANGE*VIEW_RANGE) continue;
            double age = s.age(tick), radius = IceAge.radius(age+1);
            s.snowfall(level,eye,radius,age);
            for (int i=0;i<23;i++) {
                double a = level.random.nextDouble()*Math.PI*2;
                double r = radius*(i<7 ? .98 : Math.sqrt(level.random.nextDouble()));
                Vec3 at = s.center.add(r*Math.cos(a),.35+level.random.nextDouble()*(i<7?1.3:10),r*Math.sin(a));
                if (eye.distanceToSqr(at)<3) continue;
                double dx = -.22*Math.sin(a), dz = .22*Math.cos(a);
                level.addParticle(i==0 && tick%3==0 ? ParticleTypes.GUST : i%6==1 ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE,
                        at.x,at.y,at.z,dx,-.055,dz);
            }
            if (age<IceAge.CHANNEL) for (int i=0;i<4;i++) {
                level.addParticle(ParticleTypes.SNOWFLAKE,s.center.x,s.center.y+.15,s.center.z,
                        level.random.nextGaussian()*.25,.32,level.random.nextGaussian()*.25);
            }
        }
    }

    private void snowfall(ClientLevel level,Vec3 eye,double radius,double age) {
        // A broad pass for the aerial shots and a denser pass around each viewer.
        var mode = Minecraft.getInstance().options.particles().get();
        int budget = mode==ParticleStatus.MINIMAL ? 18 : mode==ParticleStatus.DECREASED ? 54 : 104;
        double gust = .10+.065*Math.sin(age*.087);
        for (int i=0;i<budget;i++) {
            boolean local = i%2==0 && radius>14;
            double a = level.random.nextDouble()*Math.PI*2;
            double r = Math.sqrt(level.random.nextDouble())*(local ? 14 : radius);
            double x = (local ? eye.x : center.x)+r*Math.cos(a);
            double z = (local ? eye.z : center.z)+r*Math.sin(a);
            if (local && (x-center.x)*(x-center.x)+(z-center.z)*(z-center.z)>radius*radius) continue;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            if (!level.hasChunk(bx>>4,bz>>4)) continue;
            double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING,bx,bz);
            if (ground<=level.getMinBuildHeight()) continue;
            double y = ground+2+level.random.nextDouble()*(local ? 7 : 14);
            if (eye.distanceToSqr(x,y,z)<4) continue;
            level.addParticle(ParticleTypes.SNOWFLAKE,true,x,y,z,
                    gust+.06*Math.sin(a),-.19-level.random.nextDouble()*.15,-.08+.06*Math.cos(age*.12));
        }
    }

    static void render(ArcaneMesh solid,ArcaneMesh glow,ClientLevel level,Vec3 eye,int tick,float partial) {
        for (var scene : ACTIVE.values()) {
            if (eye.subtract(scene.center).horizontalDistanceSqr()>VIEW_RANGE*VIEW_RANGE) continue;
            float age = scene.age(tick+partial);
            scene.storm(glow,age);
            if (age<IceAge.CHANNEL && level.getEntity(scene.id) instanceof Player player) {
                scene.channel(solid,glow,player,partial,age);
            }
        }
    }

    private void storm(ArcaneMesh glow,float age) {
        double radius = IceAge.radius(age+1);
        float fade = Mth.clamp((IceAge.DURATION-age)/10,0,1);
        if (age<IceAge.CHANNEL) {
            glow.ring(center.add(0,.25,0),X,Z,radius,age*.014,96,1.3,FROST,.41F);
            glow.ring(center.add(0,.33,0),X,Z,radius,age*.014,96,.24,0xFFFFFF,.92F);
        }
        for (int i=0;i<18;i++) {
            double arc = i*2.4+age*(.012+i%4*.004);
            double band = radius*(.32+.13*(i%6)), y = .6+(i%5)*.8;
            glow.ribbon(t -> ArcaneMesh.radial(center.add(0,y+.75*Math.sin(arc+4*t)+t*1.3,0),X,Z,
                    band+Math.sin(t*5+arc),arc+t*.88),6,X,1.7,FROST,0xFFFFFF,.14F*fade);
        }
    }

    private void channel(ArcaneMesh solid,ArcaneMesh glow,Player player,float partial,float age) {
        Vec3 facing = Vec3.directionFromRotation(0,Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot));
        Vec3 right = new Vec3(-facing.z,0,facing.x);
        Vec3 chest = player.getPosition(partial).add(0,1.38,0);
        Vec3 back = chest.subtract(facing.scale(.22));
        Vec3 axis = center.subtract(chest).normalize();
        Vec3 muzzle = chest.add(axis.scale(.78));
        double spread = .14+.86*ProceduralPlayerPose.outCubic(age/10);
        for (int sign : new int[]{-1,1}) {
            Vec3 outward = right.scale(sign*spread);
            Vec3 joint = back.add(outward.scale(1.28)).subtract(facing.scale(.53)).add(0,.86*spread,0);
            VolumeMesh.crystal(solid,glow,back,joint,.29,5,.35,BLUE,FROST,1);
            for (int n=0;n<10;n++) {
                double t = n/9.0, beat = Math.sin(age*.19+t*1.8)*.19;
                Vec3 root = joint.lerp(back,t*.86);
                Vec3 tip = back.add(outward.scale(3.35-1.65*t+.32*Math.sin(t*4)))
                        .subtract(facing.scale(.85+beat+.72*t)).add(0,(2.45-3.55*t+beat)*spread,0);
                VolumeMesh.crystal(solid,glow,root,tip,.34-.1*t,5,n*.4,
                        n%2==0 ? BLUE : 0x79C7FF,FROST,.96F);
                glow.cross(root,tip,.074,FROST,.68F);
            }
            Vec3 palm = chest.add(right.scale(sign*.17)).add(axis.scale(.61));
            glow.cross(palm,muzzle,.24,FROST,.95F);
        }
        Vec3 u = axis.cross(UP).normalize();
        if (u.lengthSqr()<.01) u = X;
        Vec3 v = axis.cross(u);
        double width = .44+.055*Math.sin(age*.7);
        for (int i=0;i<8;i++) {
            double a = i*Math.PI/4+age*.16;
            Vec3 rim = ArcaneMesh.radial(muzzle,u,v,width*.57,a);
            Vec3 end = ArcaneMesh.radial(center,u,v,width*1.55,a);
            glow.quad(rim,ArcaneMesh.radial(muzzle,u,v,width*.57,a+Math.PI/4),
                    ArcaneMesh.radial(center,u,v,width*1.55,a+Math.PI/4),end,0x57BFFF,.41F);
        }
        glow.line(muzzle,center,u,width*1.15,0xFFFFFF,1);
        glow.line(muzzle,center,v,width*1.15,FROST,1);
        for (int i=0;i<3;i++) {
            double t = ((age*.085+i/3.0)%1);
            glow.ring(muzzle.lerp(center,t),u,v,width*(.85+t),age*.17,14,.09,FROST,.84F);
        }
        glow.sphere(center,.96+width,age*.2,FROST,0xFFFFFF,.7F);
    }
}
