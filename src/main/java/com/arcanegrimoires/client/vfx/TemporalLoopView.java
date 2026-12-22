package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.TemporalLoop;
import com.arcanegrimoires.net.ArcaneVisuals.LoopAnchor;
import com.arcanegrimoires.net.ArcaneVisuals.LoopStage;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A time anchor is an actual chain of alternating, interlocking metallic 3D links. */
record TemporalLoopView(LoopAnchor cue, int received, Vec3 previousEndpoint) {
    private static final int AMBER=0xD78524, GOLD=0xFFCB64, IVORY=0xFFF1BD,
            RED=0xE63819, HOT=0xFF7A34, WHITE=0xFFFBE8;
    private static final Vec3 EAST=new Vec3(1,0,0), NORTH=new Vec3(0,0,-1), UP=new Vec3(0,1,0);
    private static final double TAU=2*Math.PI;
    private static final int END_TICKS=10, LINK_SIDES=12, TUBE_SIDES=6;
    private static final float RETRACT_TICKS=4.5F;
    private static final double LINK_PITCH=.31;
    private static final double VIEW_RADIUS=96;

    TemporalLoopView(LoopAnchor cue,int received){this(cue,received,cue.endpoint());}

    Vec3 fallbackEndpoint(int tick,float partial){
        return previousEndpoint.lerp(cue.endpoint(),Mth.clamp((tick-received+partial)/5F,0,1));
    }

    boolean finished(int tick) {
        return cue.stage()==LoopStage.ANCHOR ? tick-received+cue.age()>=TemporalLoop.DURATION+4
                : tick-received>=END_TICKS;
    }

    void render(ArcaneMesh glow, ArcaneMesh solid, Entity target, Entity caster, Vec3 eye, int tick, float partial) {
        Vec3 endpoint=cue.stage()==LoopStage.ANCHOR
                ? target!=null&&target.isAlive()?target.getPosition(partial).add(0,target.getBbHeight()*TemporalLoop.TORSO_HEIGHT,0)
                    :fallbackEndpoint(tick,partial)
                :cue.endpoint();
        if(TemporalLoop.distanceToSegmentSquared(eye,cue.anchor(),endpoint)>VIEW_RADIUS*VIEW_RADIUS)return;
        float age=tick-received+partial;
        Vec3 base=cue.anchor().add(0,.055,0);
        Vec3 root=base.add(0,.07,0);
        switch(cue.stage()){
            case ANCHOR -> held(glow,solid,target,caster,eye,base,root,endpoint,age+cue.age(),partial);
            case RETURN -> returned(glow,solid,target,eye,base,root,age,partial);
            case BREAK -> broken(glow,solid,eye,base,root,age);
        }
    }

    private void held(ArcaneMesh glow,ArcaneMesh solid,Entity target,Entity caster,Vec3 eye,
                      Vec3 base,Vec3 root,Vec3 endpoint,float age,float partial){
        Vec3 torso=endpoint;
        double distance=torso.distanceTo(cue.anchor());
        double width=.60;
        if(target!=null&&target.isAlive()){
            Vec3 feet=target.getPosition(partial);
            torso=feet.add(0,target.getBbHeight()*TemporalLoop.TORSO_HEIGHT,0);
            distance=feet.distanceTo(cue.anchor());
            width=target.getBbWidth();
        }
        float heat=TemporalLoop.tension(distance*distance);
        float opening=.30F+.70F*ProceduralPlayerPose.outCubic(age/4F);
        Vec3 tip=attachment(root,torso,width);
        double sag=sag(root,tip,heat);
        if(base.distanceToSqr(eye)<=VIEW_RADIUS*VIEW_RADIUS)portal(glow,solid,base,age,opening,heat);
        chain(glow,solid,root,tip,sag,heat,opening,age,eye);
        if(target!=null&&target.isAlive()&&torso.distanceToSqr(eye)<=VIEW_RADIUS*VIEW_RADIUS)
            clasp(glow,solid,torso,tip,width,heat,opening);
        essence(glow,root,tip,sag,caster,eye,age,partial,opening,heat);
    }

    private static Vec3 attachment(Vec3 root,Vec3 torso,double width){
        Vec3 side=root.subtract(torso).multiply(1,0,1).normalize();
        if(side.lengthSqr()<.01)side=EAST;
        return torso.add(side.scale(Math.min(1.7,width*.46)));
    }

    private static double sag(Vec3 from,Vec3 to,float heat){
        return Math.min(.64,from.subtract(to).horizontalDistance()*.075)*(1-.94*heat);
    }

    static Vec3 chainPoint(Vec3 from,Vec3 to,double sag,double t){
        return from.lerp(to,t).add(0,-4*sag*t*(1-t),0);
    }

    static int linkCount(double length){
        return Math.max(1,(int)Math.min(Integer.MAX_VALUE-2,Math.ceil(length/LINK_PITCH)));
    }

    record LinkWindow(int first,int end){}

    /** The chain is unlimited; only the camera-visible portion is tessellated, at the original link pitch. */
    static LinkWindow visibleLinks(Vec3 from,Vec3 to,Vec3 eye,int count,double radius){
        Vec3 axis=to.subtract(from);
        double length=axis.length();
        if(length<1e-8)return new LinkWindow(0,0);
        Vec3 unit=axis.scale(1/length);
        Vec3 offset=eye.subtract(from);
        double projection=offset.dot(unit);
        double perpendicular=Math.max(0,offset.lengthSqr()-projection*projection);
        if(perpendicular>radius*radius)return new LinkWindow(0,0);
        double span=Math.sqrt(radius*radius-perpendicular);
        int first=(int)Math.max(0,Math.min(count,Math.floor((projection-span)/length*count)-1));
        int end=(int)Math.max(first,Math.min(count,Math.ceil((projection+span)/length*count)+1));
        return new LinkWindow(first,end);
    }

    private static void chain(ArcaneMesh glow,ArcaneMesh solid,Vec3 from,Vec3 to,double sag,float heat,float alpha,float age,Vec3 eye){
        double length=from.distanceTo(to);
        if(length<.065||alpha<=.01F)return;
        int links=linkCount(length+sag*.28);
        double pitch=length/links;
        double major=Mth.clamp(pitch*.78,.10,.245);
        LinkWindow window=visibleLinks(from,to,eye,links,VIEW_RADIUS+sag+.5);
        for(int i=window.first;i<window.end;i++){
            double t=(i+.5)/links;
            Vec3 center=chainPoint(from,to,sag,t);
            Vec3 axis=to.subtract(from).add(0,-4*sag*(1-2*t),0).normalize();
            if(axis.lengthSqr()<.01)axis=UP;
            Vec3 across=axis.cross(Math.abs(axis.y)>.92?EAST:UP).normalize();
            Vec3 other=axis.cross(across).normalize();
            // Adjacent links are perpendicular: their rounded ends overlap through each other's hole.
            double twist=(i%2)*Math.PI*.5 + .14*Math.sin(t*4+age*.18)*(1-heat);
            Vec3 side=across.scale(Math.cos(twist)).add(other.scale(Math.sin(twist)));
            float shimmer=.88F+.12F*Mth.sin(age*.44F-i*.6F);
            double distance=center.distanceToSqr(eye);
            // Close links keep the exact existing geometry. Distant links use fewer facets,
            // but keep the same spacing, alternating planes, tube thickness and palette.
            int sides=length<18||distance<22*22?LINK_SIDES:distance<48*48?8:6;
            int tubeSides=sides==LINK_SIDES?TUBE_SIDES:sides==8?4:3;
            link(glow,solid,center,axis,side,major,.145,.037+heat*.006,heat,alpha,shimmer,sides,tubeSides);
        }
    }

    /** Elliptical swept tube: six faces per cross section, bright facing facet, dark inside edge.
     * The additive surface is narrower than the metal so the hole remains visible. */
    private static void link(ArcaneMesh glow,ArcaneMesh solid,Vec3 center,Vec3 axis,Vec3 side,
                             double major,double minor,double tube,float heat,float alpha,float shimmer){
        link(glow,solid,center,axis,side,major,minor,tube,heat,alpha,shimmer,LINK_SIDES,TUBE_SIDES);
    }

    private static void link(ArcaneMesh glow,ArcaneMesh solid,Vec3 center,Vec3 axis,Vec3 side,
                             double major,double minor,double tube,float heat,float alpha,float shimmer,int sides,int tubeSides){
        Vec3 normal=axis.cross(side).normalize();
        int metal=blend(0xA96820,0xA92818,heat),bright=blend(GOLD,HOT,heat),core=blend(IVORY,0xFFD6A2,heat);
        Vec3[][] points=new Vec3[sides][tubeSides];
        for(int i=0;i<sides;i++){
            double a=i*TAU/sides;
            Vec3 rim=center.add(axis.scale(Math.cos(a)*major)).add(side.scale(Math.sin(a)*minor));
            Vec3 radial=axis.scale(Math.cos(a)/major).add(side.scale(Math.sin(a)/minor)).normalize();
            for(int j=0;j<tubeSides;j++){
                double b=j*TAU/tubeSides;
                points[i][j]=rim.add(radial.scale(Math.cos(b)*tube)).add(normal.scale(Math.sin(b)*tube));
            }
        }
        for(int i=0;i<sides;i++){
            int next=(i+1)%sides;
            for(int j=0;j<tubeSides;j++){
                int k=(j+1)%tubeSides;
                // Alternating polished facets give the tubes metal-like volume, rather than flat circles.
                float light=.23F+.72F*(float)(.5-.5*Math.cos((j+.5)*TAU/tubeSides+.48));
                solid.quad(points[i][j],points[next][j],points[next][k],points[i][k],blend(metal,bright,light),alpha*.96F);
                if(j==1||j==tubeSides-2){
                    glow.quad(points[i][j],points[next][j],points[next][k],points[i][k],
                            bright,alpha*shimmer*(.34F+.35F*heat));
                }
            }
            Vec3 a=points[i][0],b=points[next][0];
            glow.line(a,b,normal,.018,core,alpha*shimmer*.76F);
        }
    }

    private static void portal(ArcaneMesh glow,ArcaneMesh solid,Vec3 base,float age,float opening,float heat){
        if(opening<.015F)return;
        double r=.75*opening,turn=age*.115;
        int color=blend(GOLD,HOT,heat), rim=blend(AMBER,RED,heat);
        // A dark dimensional opening with an irregular, rotating inner lip, not a flat pin.
        Vec3 center=base.add(0,.004,0);
        for(int i=0;i<36;i++){
            double a=i*TAU/36,b=(i+1)*TAU/36;
            double ra=r*(.65+.065*Math.sin(a*5+turn)),rb=r*(.65+.065*Math.sin(b*5+turn));
            Vec3 p=ArcaneMesh.radial(center,EAST,NORTH,ra,a),q=ArcaneMesh.radial(center,EAST,NORTH,rb,b);
            solid.quad(center,p,q,q,0x241724,opening*.91F);
            glow.line(p,q,UP,.036,rim,opening*.91F);
        }
        glow.glowDisc(base.add(0,.018,0),EAST,NORTH,r*.65,rim,opening*.28F);
        glow.ring(base,EAST,NORTH,r,turn,40,.085,rim,opening*.48F);
        glow.ring(base,EAST,NORTH,r,turn,40,.026,IVORY,opening*.96F);
        glow.ring(base,EAST,NORTH,r*.82,-turn,36,.023,color,opening*.94F);
        for(int i=0;i<12;i++){
            double a=i*TAU/12-turn*.58;
            Vec3 p=ArcaneMesh.radial(base,EAST,NORTH,r*.82,a);
            Vec3 mid=ArcaneMesh.radial(base,EAST,NORTH,r*.91,a+.09);
            Vec3 q=ArcaneMesh.radial(base,EAST,NORTH,r,a);
            glow.line(p,mid,UP,.032,color,opening*.83F);
            glow.line(mid,q,UP,.025,IVORY,opening*.83F);
        }
        // Angular fissure rotating inside the seal; gold rim borders the dark opening.
        Vec3 u=EAST.scale(Math.cos(turn)).add(NORTH.scale(Math.sin(turn)));
        Vec3 v=UP.cross(u).normalize();
        Vec3 before=base.add(u.scale(-r*.60)).add(0,.028,0);
        for(int i=1;i<=8;i++){
            double p=i/8.0;
            Vec3 next=base.add(u.scale((p-.5)*r*1.2))
                    .add(v.scale(Math.sin(i*2.3)*r*.18*Math.sin(p*Math.PI))).add(0,.028,0);
            glow.line(before,next,UP,.095*opening,rim,.60F*opening);
            glow.line(before,next,UP,.033*opening,WHITE,.96F*opening);
            before=next;
        }
        // The radial hour marker takes exactly the full duration to complete one revolution.
        double timer=TAU*Mth.clamp(age/TemporalLoop.DURATION,0,1);
        glow.line(ArcaneMesh.radial(base,EAST,NORTH,r*.95,timer),
                ArcaneMesh.radial(base,EAST,NORTH,r*1.18,timer),UP,.068,color,opening);
    }

    private static void clasp(ArcaneMesh glow,ArcaneMesh solid,Vec3 torso,Vec3 tip,double width,float heat,float alpha){
        double r=Math.max(.23,Math.min(1.7,width*.54));
        int color=blend(GOLD,HOT,heat);
        // Metal links form a visible cuff around the torso, with an extra small clasp at the chain's end.
        int count=Mth.clamp((int)Math.round(TAU*r/.32),5,24);
        for(int i=0;i<count;i++){
            double a=i*TAU/count;
            Vec3 radial=EAST.scale(Math.cos(a)).add(NORTH.scale(Math.sin(a)));
            Vec3 tangent=EAST.scale(-Math.sin(a)).add(NORTH.scale(Math.cos(a)));
            Vec3 point=torso.add(radial.scale(r));
            Vec3 side=(i%2==0?UP:radial);
            link(glow,solid,point,tangent,side,.19,.10,.027,heat,alpha,.95F);
        }
        glow.glowDisc(tip,UP,EAST,.15,color,alpha*.45F);
    }

    private void essence(ArcaneMesh glow,Vec3 root,Vec3 tip,double sag,Entity caster,Vec3 eye,float age,float partial,float alpha,float heat){
        // Essence first runs along the actual links, then tiny pulses travel from seal to caster.
        double phase=age*.15+cue.id()*.37;
        for(int i=0;i<4;i++){
            double u=1-fract(phase+i*.25);
            Vec3 p=chainPoint(root,tip,sag,u);
            mote(glow,p,eye,(.055+.035*heat)*(.7+.3*Math.sin(Math.PI*u)),IVORY,alpha*.85F);
        }
        if(caster==null||!caster.isAlive())return;
        Vec3 chest=caster.getPosition(partial).add(0,caster.getBbHeight()*.63,0);
        if(chest.distanceToSqr(root)>38*38)return;
        for(int i=0;i<2;i++){
            double u=fract(phase*.78+i*.5);
            Vec3 p=root.lerp(chest,u).add(0,Math.sin(Math.PI*u)*.65,0);
            // Avoid flaring over the caster's camera in first person.
            if(p.distanceToSqr(eye)>.42)mote(glow,p,eye,.06, GOLD,alpha*.78F);
        }
    }

    private static double fract(double x){return x-Math.floor(x);}
    private static int blend(int a,int b,float t){return FastColor.ARGB32.lerp(Mth.clamp(t,0,1),a,b);}

    private static void mote(ArcaneMesh mesh,Vec3 p,Vec3 eye,double size,int color,float alpha){
        if(p.distanceToSqr(eye)>VIEW_RADIUS*VIEW_RADIUS)return;
        Vec3 n=eye.subtract(p).normalize();
        Vec3 side=UP.cross(n).normalize();
        if(side.lengthSqr()<.01)side=EAST;
        Vec3 up=n.cross(side).normalize();
        mesh.glowDisc(p,side,up,size*2.25,color,alpha*.60F);
        mesh.quad(p.add(up.scale(size)),p.add(side.scale(size*.58)),p.subtract(up.scale(size)),
                p.subtract(side.scale(size*.58)),IVORY,alpha);
    }

    private void returned(ArcaneMesh glow,ArcaneMesh solid,Entity target,Vec3 eye,Vec3 base,Vec3 root,float age,float partial){
        float pull=ProceduralPlayerPose.outCubic(age/RETRACT_TICKS);
        Vec3 original=attachment(root,cue.endpoint(),target==null?.6:target.getBbWidth());
        if(age<RETRACT_TICKS){
            Vec3 tip=original.lerp(root,pull);
            float opacity=1-.55F*pull;
            // The server returns the target on tick 160; the remote entity model interpolates
            // its position for a few frames. Keep the chain and cuff attached to that model.
            if(target!=null&&target.isAlive()){
                Vec3 torso=target.getPosition(partial).add(0,target.getBbHeight()*TemporalLoop.TORSO_HEIGHT,0);
                Vec3 actual=attachment(root,torso,target.getBbWidth());
                if(torso.distanceToSqr(cue.anchor())>target.getBbHeight()*target.getBbHeight()+.6){
                    tip=actual;
                    clasp(glow,solid,torso,tip,target.getBbWidth(),1,opacity);
                }else{
                    if(original.distanceToSqr(root)<20*20)tip=actual.lerp(root,pull);
                }
            }
            chain(glow,solid,root,tip,0,1,opacity,age,eye);
            mote(glow,tip,eye,.14,WHITE,1-pull);
        }
        float close=1-ProceduralPlayerPose.inOutSine((age-RETRACT_TICKS)/5F);
        if(base.distanceToSqr(eye)<=VIEW_RADIUS*VIEW_RADIUS){
            portal(glow,solid,base,TemporalLoop.DURATION+age,close,.75F);
            if(age<6)glow.ring(base.add(0,.025,0),EAST,NORTH,.84*(1-age/6F)+.04,0,32,.07,GOLD,1-age/6F);
        }
    }

    private void broken(ArcaneMesh glow,ArcaneMesh solid,Vec3 eye,Vec3 base,Vec3 root,float age){
        float fade=Mth.clamp(1-age/END_TICKS,0,1);
        Vec3 end=cue.endpoint(),mid=root.lerp(end,.53);
        // The two real chain ends recoil apart, sag and lose light, then the seal vanishes.
        if(age<5){
            float p=age/5;
            chain(glow,solid,root,mid.lerp(root,p*.76).add(0,-.26*p,0),.17*p,.9F,fade,age,eye);
            chain(glow,solid,mid.lerp(end,p*.78).add(0,-.40*p,0),end.add(0,-.62*p,0),.16*p,1,fade*.76F,age,eye);
        }
        for(int i=0;i<8;i++){
            double angle=i*2.39+cue.id()*.71;
            Vec3 side=EAST.scale(Math.cos(angle)).add(NORTH.scale(Math.sin(angle)));
            Vec3 origin=i<5?mid:root;
            Vec3 p=origin.add(side.scale(age*(.055+.012*(i%4)))).add(0,.15*age-.024*age*age,0);
            Vec3 tangent=UP.lerp(side,Mth.clamp(age/6,0,1)).normalize();
            Vec3 transverse=side.cross(tangent).normalize();
            if(transverse.lengthSqr()<.01)transverse=tangent.cross(Math.abs(tangent.y)>.9?EAST:UP).normalize();
            if(i<4)link(glow,solid,p,tangent,transverse,.11,.075,.019,1,fade,.88F);
            else mote(glow,p,eye,.06, GOLD,fade);
        }
        if(base.distanceToSqr(eye)<=VIEW_RADIUS*VIEW_RADIUS)portal(glow,solid,base,TemporalLoop.DURATION+age,fade,1);
    }
}
