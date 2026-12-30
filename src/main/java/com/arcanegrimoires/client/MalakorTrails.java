package com.arcanegrimoires.client;

import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.magic.Malakor;
import com.arcanegrimoires.magic.MalakorMoves;
import com.arcanegrimoires.magic.MalakorSweep;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.model.GeoModel;
import java.util.ArrayDeque;
import java.util.WeakHashMap;

/** World-space history per encounter, sampled at most four times per tick. */
final class MalakorTrails {
    static final String[] ANCHORS={"staff_glow","right_titan","left_titan"};
    private final WeakHashMap<Malakor,Trace[]> history=new WeakHashMap<>();
    private record Point(Vec3 pos,double time) {}

    void draw(Malakor m,GeoModel<Malakor> model,Vec3 boss,ArcaneMesh mesh,float partial,float scale) {
        if(scale<.995f || m.isDeadOrDying()) {
            history.remove(m);
            return;
        }
        Trace[] tracks=history.computeIfAbsent(m,k->new Trace[]{new Trace(),new Trace(),new Trace()});
        Vec3 camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for(int i=0;i<ANCHORS.length;i++){
            var point=model.getBone(ANCHORS[i]).orElseThrow().getLocalPosition();
            Vec3 tip=boss.add(point.x,point.y,point.z);
            if(i>0 && m.frenzy() && tracks[i].lastAura!=m.tickCount){
                tracks[i].lastAura=m.tickCount;
                MalakorEffects.aura(m,tip,.62);
                if(i==1) MalakorEffects.aura(m,boss.add(0,1.8,0),1.12);
            }
            float size=i>0 && m.action()==MalakorMoves.COLOSSAL_X?MalakorSweep.scale(m.elapsed()+partial):1;
            tracks[i].paint(mesh,tip,boss,camera,m.tickCount+partial,i==0,size);
        }
    }

    private static final class Trace {
        int lastAura=-1;
        private final ArrayDeque<Point> samples=new ArrayDeque<>();
        void paint(ArcaneMesh mesh,Vec3 tip,Vec3 boss,Vec3 camera,double time,boolean staff,float size) {
            double life=staff?5:3.4+.8*(size-1);
            Point recent=samples.peekFirst();
            if(recent!=null && (time<recent.time || time-recent.time>2 || tip.distanceToSqr(recent.pos)>64))
                samples.clear();
            while(!samples.isEmpty() && time-samples.getLast().time>life) samples.removeLast();
            Vec3 a=tip, prior=null;
            float alpha=.93f;
            for(Point p:samples){
                Vec3 delta=p.pos.subtract(a);
                if(delta.lengthSqr()<.000015) continue;
                Vec3 normal=delta.cross(camera.subtract(a)).normalize();
                if(prior!=null && prior.dot(normal)<0) normal=normal.scale(-1);
                float fade=(float)(1-(time-p.time)/life);
                double width=staff?.105:.27*size;
                Vec3 first=prior==null?normal.scale(width):prior;
                Vec3 last=normal.scale(width*fade);
                Vec3 start=a.subtract(boss), end=p.pos.subtract(boss);
                mesh.quad(start.add(first),start.subtract(first),end.subtract(last),end.add(last),
                        staff?0x62FFC8:0x14F9A2,alpha*.45f);
                Vec3 h=first.scale(.23), k=last.scale(.23);
                mesh.quad(start.add(h),start.subtract(h),end.subtract(k),end.add(k),0xCCFFF1,alpha);
                prior=last;
                a=p.pos;
                alpha=fade;
            }
            if(samples.isEmpty() || time-samples.getFirst().time>=.24) samples.addFirst(new Point(tip,time));
        }
    }
}
