package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.LeviathanDeluge;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Local camera director. Never changes the player's real aim or position. */
final class LeviathanCinema {
    private static CameraType previous;
    private static LocalPlayer owner;
    private static LeviathanDelugeView scene;

    static void update(Minecraft client,LeviathanDelugeView view){
        if(view==null||client.player==null||!client.player.isAlive()||client.getCameraEntity()!=client.player){
            restore(client);return;
        }
        if(previous!=null&&(owner!=client.player||scene!=view))restore(client);
        if(previous==null){previous=client.options.getCameraType();owner=client.player;scene=view;}
        if(client.options.getCameraType()!=CameraType.THIRD_PERSON_BACK)client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    static CameraType previousType(){return previous;}
    static void restore(Minecraft client){
        if(previous!=null)client.options.setCameraType(previous);
        previous=null;owner=null;scene=null;
    }
    static int plane(float age){return age<25?1:age<75?2:3;}
    static float weight(float age){return ProceduralPlayerPose.inOutSine((age-LeviathanDeluge.CAMERA_RETURN)/(float)(LeviathanDeluge.CAMERA_END-LeviathanDeluge.CAMERA_RETURN));}
    static boolean returning(float age){return age>=LeviathanDeluge.CAMERA_RETURN&&age<LeviathanDeluge.CAMERA_END;}

    static ChronostasisCamera.Shot compose(LeviathanDelugeView view,LocalPlayer player,BlockGetter world,float partial,float age){
        if(age<0||age>=LeviathanDeluge.CAMERA_END)return null;
        Vec3 feet=player.getPosition(partial);
        Vec3 forward=view.center().subtract(view.origin()).multiply(1,0,1).normalize();
        if(forward.lengthSqr()<.001)forward=new Vec3(0,0,1);
        Vec3 side=new Vec3(forward.z,0,-forward.x);
        Vec3 location,target;double fov;
        if(age<25){
            float p=ProceduralPlayerPose.inOutSine(age/25);
            location=feet.add(forward.scale(4.75+.35*p)).add(side.scale(.85-.42*p)).add(0,1.20+.30*p,0);
            target=feet.add(0,1.62,0);
            fov=54+5*p;
            location=clip(world,player,feet.add(0,1.5,0),location);
        }else{
            // Start below the giant gate, then drift around the emerging head
            // and pull back to include the enormous outstretched claws.
            float p=ProceduralPlayerPose.inOutSine((Math.min(age,70)-25)/45);
            double angle=-1.02+.51*p;
            Vec3 radial=side.scale(Math.cos(angle)).add(forward.scale(Math.sin(angle))).normalize();
            Vec3 portal=view.portal();
            location=portal.add(radial.scale(37+12*p)).add(0,-13-19*p,0);
            target=portal.add(0,-8-10*p,0);
            fov=62+8*p;
            location=clip(world,player,target,location);
        }
        Vec3 look=target.subtract(location);
        if(look.lengthSqr()<.01)look=forward;
        float yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance()));
        return new ChronostasisCamera.Shot(location,yaw,Mth.clamp(pitch,-89,89),fov,plane(age),weight(age));
    }
    private static Vec3 clip(BlockGetter world,LocalPlayer player,Vec3 anchor,Vec3 destination){
        var hit=world.clip(new ClipContext(anchor,destination,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        if(hit.getType()==HitResult.Type.MISS)return destination;
        Vec3 dir=destination.subtract(anchor).normalize();
        return hit.getLocation().subtract(dir.scale(.25));
    }
}
