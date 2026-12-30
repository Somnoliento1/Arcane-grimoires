package com.arcanegrimoires.client;

import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.magic.Malakor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;
import java.util.WeakHashMap;

import static com.arcanegrimoires.magic.MalakorMoves.*;

final class MalakorEffects {
    private static final Vec3 UP=new Vec3(0,1,0), X=new Vec3(1,0,0), Z=new Vec3(0,0,1);
    private static final int MINT=0x32FF99, CORE=0xDDFFF0;

    private static final DustParticleOptions EMERALD=new DustParticleOptions(new Vector3f(.05f,1,.42f),1.12f);
    private static final DustParticleOptions CRIMSON=new DustParticleOptions(new Vector3f(1,.02f,.14f),1.2f);
    private static final WeakHashMap<Malakor,Integer> lastBeamTick=new WeakHashMap<>();

    static void aura(Malakor m,Vec3 center,double radius){
        for(int i=0;i<4;i++){
            double angle=m.tickCount*.28+i*Math.PI*.5;
            double y=Math.sin(angle*1.5)*radius;
            m.level().addParticle(i%2==0?EMERALD:CRIMSON,center.x+Math.cos(angle)*radius,
                    center.y+y,center.z+Math.sin(angle)*radius,0,.075,0);
        }
    }

    static void draw(Malakor m,ArcaneMesh mesh,Vec3 boss,float partial){
        boolean emit=(m.action()==CUTS || m.beam()>=ALIGNMENT)
                && !Integer.valueOf(m.tickCount).equals(lastBeamTick.put(m,m.tickCount));
        double time=m.elapsed()+partial;
        Vec3 center=m.center().subtract(boss);
        if(m.frenzy()) mesh.ring(UP.scale(3.56),X,Z,1.16,(m.tickCount+partial)*.09,8,.074,0xFD5C9E,.87f);
        if(m.action()==RAIN && time>=0) {
            for(int i=0;i<rainCount(m.frenzy());i++){
                double age=time-rainImpact(m.frenzy(),i);
                int warning=m.frenzy()?GIANT_WARNING:FALL;
                if(age<-warning || age>=10) continue;
                Vec3 target=rainTarget(m,i);
                Vec3 floor=target.subtract(boss);
                if(age<0){
                    double radius=m.frenzy()?GIANT_RADIUS:2.45;
                    mesh.ring(floor,X,Z,radius,0,48,m.frenzy()?.16:.082,MINT,.93f);
                    if(m.frenzy()) mesh.ring(floor,X,Z,radius-.18,0,48,.065,CORE,1);
                    mesh.ring(floor,X,Z,.24-(radius-.25)*age/warning,time*.13,6,.07,CORE,.85f);
                    Vec3 hand=rainHand(m,boss,target,i,time).subtract(boss);
                    mesh.cross(hand,rainHand(m,boss,target,i,time-1.8).subtract(boss),.25,MINT,.7f);
                } else {
                    double r=.35+4.5*Malakor.ease(age/10);
                    mesh.ring(floor,X,Z,r,0,56,.39,MINT,(float)(.5-age*.05));
                    mesh.ring(floor,X,Z,r,0,56,.08,CORE,(float)(1-age*.1));
                }
            }
        }
        if(m.action()==CUTS && time>=0 && time<GUIDE+SLASH+1){
            for(int i=0;i<3;i++){
                Vec3 dir=direction(m.seed(),i);
                Vec3 at=cutCenter(center,m.seed(),i,time).add(0,.05,0);
                Vec3 a=at.subtract(dir.scale(12.6)), b=at.add(dir.scale(12.6));
                mesh.line(a,b,UP,.34,MINT,.92f);
                if(time<GUIDE) {
                    Vec3 offset=new Vec3(-dir.z,0,dir.x).scale(6);
                    mesh.line(a.add(offset),b.add(offset),UP,.045,MINT,.4f);
                    Vec3 hand=new Vec3((i%2==0?1:-1)*2.5,1.9,1.38).yRot(-m.getYRot()*net.minecraft.util.Mth.DEG_TO_RAD);
                    mesh.cross(hand,at,.045,MINT,.65f);
                    mesh.line(a,a.lerp(b,time/GUIDE),UP,.13,CORE,1);
                } else {
                    for(double height:new double[]{.53,1.55}) laser(mesh,m,boss,emit,a.add(0,height,0),b.add(0,height,0));
                }
            }
        }
        if(m.action()==COPIES && m.beam()>=ALIGNMENT) {
            double frame=(m.beam()-ALIGNMENT)%LASER_STEP+partial;
            Vec3 source=m.exitPoint().subtract(boss).add(0,2.7,0);
            Vec3 target=m.mark().subtract(boss);
            if(frame<Malakor.DODGE_TICKS){
                mesh.sphere(source,.22+frame*.027,frame*.16,MINT,CORE,.85f);
                mesh.cross(source,target,.16,MINT,.84f);
                mesh.cross(source,target,.05,CORE,1);
            } else laser(mesh,m,boss,emit,source,target.add(target.subtract(source).normalize().scale(3)));
        }
    }
    private static void laser(ArcaneMesh m,Malakor caster,Vec3 boss,boolean emit,Vec3 a,Vec3 b){
        m.cross(a,b,1.65,MINT,.24f);
        m.cross(a,b,.89,MINT,.52f);
        m.cross(a,b,.54,MINT,.94f);
        m.cross(a,b,.26,CORE,1);
        if(!emit) return;
        for(int i=0;i<12;i++){
            Vec3 p=a.lerp(b,(i+caster.getRandom().nextDouble())/12).add(boss);
            double phase=i*2.4+caster.tickCount;
            caster.level().addParticle(i%3==0?ParticleTypes.END_ROD:EMERALD,
                    p.x+.38*Math.cos(phase),p.y,p.z+.38*Math.sin(phase),0,.06,0);
        }
    }
}
