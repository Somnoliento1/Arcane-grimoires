package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Chronostasis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Camera-only direction: never changes the player's real position or rotation. */
public final class ChronostasisCamera {
    public record Shot(Vec3 position,float yaw,float pitch,double fov,int plane,float returnWeight){}
    private static CameraType previous;
    private static LocalPlayer owner;
    private static long scene;
    private static final double DOMAIN_SCALE=Chronostasis.RADIUS/30.0;
    private ChronostasisCamera(){}
    static void update(Minecraft client,ChronostasisView view){
        if(view==null||client.player==null||!client.player.isAlive()||client.getCameraEntity()!=client.player){
            restore(client);return;
        }
        if(previous!=null&&(owner!=client.player||scene!=view.id()))restore(client);
        if(previous==null){previous=client.options.getCameraType();owner=client.player;scene=view.id();}
        if(client.options.getCameraType()!=CameraType.THIRD_PERSON_BACK)client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }
    static void restore(Minecraft client){
        if(previous!=null)client.options.setCameraType(previous);
        previous=null;owner=null;scene=0;
    }
    static boolean running(){return previous!=null;}
    static CameraType previousType(){return previous;}
    static int plane(float t){return t<22?1:t<56?2:3;}
    static float returnWeight(float t){return ProceduralPlayerPose.inOutSine((t-65)/15F);}
    static boolean returning(float t){return t>=65&&t<Chronostasis.DEPLOY_TICKS;}

    static Shot compose(ChronostasisView zone,LocalPlayer player,BlockGetter level,float partial,float elapsed){
        if(zone==null||player==null||elapsed<0||elapsed>=Chronostasis.DEPLOY_TICKS)return null;
        Vec3 feet=player.getPosition(partial),forward=zone.facing().multiply(1,0,1).normalize();
        if(forward.lengthSqr()<.01)forward=new Vec3(0,0,1);
        Vec3 side=new Vec3(forward.z,0,-forward.x);
        Vec3 destination,target;double fov;
        int plane=plane(elapsed);
        if(plane==1){
            float p=ProceduralPlayerPose.inOutSine(elapsed/22);
            destination=feet.add(forward.scale(4.4-.48*p)).add(side.scale(.48-.28*p)).add(0,1.95,0);
            target=feet.add(0,2.05,0);fov=53+4*p;
        }else if(plane==2){
            // A genuine eased orbit around the target domain: low at entry, rising
            // past successive open gates, rather than a fixed close camera.
            float p=ProceduralPlayerPose.inOutSine((elapsed-22)/34);
            Vec3 radial=orbitDirection(forward,side,p);
            destination=zone.center().add(radial.scale((10.5+14*p)*DOMAIN_SCALE)).add(0,(2.1+8.5*p)*DOMAIN_SCALE,0);
            target=zone.center().add(0,5.5+4.5*p,0);fov=67+9*p;
        }else{
            // Begin exactly at the final orbit pose, then elevate/pull back until 65.
            // 65..80 blends this held panorama to the real vanilla camera in the mixin.
            float p=ProceduralPlayerPose.inOutSine((elapsed-56)/9);
            Vec3 radial=orbitDirection(forward,side,1);
            destination=zone.center().add(radial.scale((24.5+26.5*p)*DOMAIN_SCALE))
                    .add(0,(10.6+27.5*p)*DOMAIN_SCALE,0);
            target=zone.center().add(0,10+3*p,0);fov=76+6*p;
        }
        destination=clip(level,player,feet.add(0,1.5,0),destination);
        Vec3 look=target.subtract(destination);
        if(look.lengthSqr()<.04)look=forward;
        float yaw=(float)(Math.atan2(-look.x,look.z)*180/Math.PI);
        float pitch=(float)(-Math.atan2(look.y,look.horizontalDistance())*180/Math.PI);
        return new Shot(destination,yaw,Mth.clamp(pitch,-89,89),fov,plane,returnWeight(elapsed));
    }
    private static Vec3 orbitDirection(Vec3 forward,Vec3 side,float progress){
        double a=-.55+2.42*progress;
        return forward.scale(Math.cos(a)).add(side.scale(Math.sin(a))).normalize();
    }
    private static Vec3 clip(BlockGetter level,LocalPlayer player,Vec3 anchor,Vec3 destination){
        var hit=level.clip(new ClipContext(anchor,destination,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        if(hit.getType()==HitResult.Type.MISS)return destination;
        Vec3 dir=destination.subtract(anchor).normalize();
        Vec3 safe=hit.getLocation().subtract(dir.scale(.22));
        return safe.distanceToSqr(anchor)<.12?anchor:safe;
    }
    /** The vanilla pose is sampled by the original main Camera.setup, using the saved first/back/front type. */
    public static Shot towardVanilla(Shot cinematic,Vec3 vanilla,float yaw,float pitch,BlockGetter world,LocalPlayer player,float partial){
        float w=cinematic.returnWeight();
        if(w<=0)return cinematic;
        if(w>=.999999F)return new Shot(vanilla,yaw,pitch,cinematic.fov(),3,1);
        Vec3 destination=cinematic.position().lerp(vanilla,w);
        destination=clip(world,player,player.getPosition(partial).add(0,1.5,0),destination);
        return new Shot(destination,Mth.rotLerp(w,cinematic.yaw(),yaw),Mth.lerp(w,cinematic.pitch(),pitch),cinematic.fov(),3,w);
    }
}