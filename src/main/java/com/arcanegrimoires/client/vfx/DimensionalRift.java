package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A narrow, torn vertical seam: dark interior, colored plasma edges and bright filaments. */
final class DimensionalRift {
    private static final Vec3 NORMAL=new Vec3(0,0,1);
    private static final int STEPS=12;
    private DimensionalRift(){}
    static void draw(PoseStack stack,MultiBufferSource buffers,int color,float amount,float age){
        if(amount<.005F)return;

        var dark=new ArcaneMesh(stack,buffers.getBuffer(RenderType.debugQuads())).twoSided();
        Vec3[] ls=new Vec3[STEPS+1],rs=new Vec3[STEPS+1],ms=new Vec3[STEPS+1];
        for(int i=0;i<=STEPS;i++){
            float t=i/(float)STEPS;
            float taper=Mth.sin(Mth.PI*t);
            float width=amount*.27F*taper*(.85F+.15F*Mth.sin(i*2.63F+age*.31F));
            float offset=.035F*amount*taper*Mth.sin(i*3.17F+age*.24F);
            float y=(t-.5F)*1.28F*(.25F+.75F*amount);
            Vec3 l=new Vec3(offset-width,y,0),r=new Vec3(offset+width,y,0),m=new Vec3(offset,y,-.012);
            ls[i]=l;rs[i]=r;ms[i]=m;
            if(i>0){
                dark.quad(ls[i-1],rs[i-1],r,l,0x11101B,.91F*amount);
                // Saturated elemental rim below the additive corona stays readable even against a bright sky.
                dark.line(ls[i-1].add(0,0,.004),l.add(0,0,.004),NORMAL,.060*amount,color,.94F*amount);
                dark.line(rs[i-1].add(0,0,.004),r.add(0,0,.004),NORMAL,.060*amount,color,.94F*amount);
            }
        }
        // Default BufferSource may flush when its RenderType changes; never write into its previous builder.
        var glow=new ArcaneMesh(stack,buffers.getBuffer(RenderType.lightning())).twoSided();
        for(int i=1;i<=STEPS;i++){
            float taper=Mth.sin(Mth.PI*i/STEPS);
            Vec3 left=ls[i-1],right=rs[i-1],middle=ms[i-1],l=ls[i],r=rs[i],m=ms[i];
                glow.quad(left.add(0,0,.008),middle.add(0,0,.008),m.add(0,0,.008),l.add(0,0,.008),color,.17F*amount);
                glow.quad(middle.add(0,0,.008),right.add(0,0,.008),r.add(0,0,.008),m.add(0,0,.008),color,.17F*amount);
                for(int side=0;side<2;side++){
                    Vec3 a=(side==0?left:right).add(0,0,.015),b=(side==0?l:r).add(0,0,.015);
                    glow.line(a,b,NORMAL,.115*amount,color,.11F*amount);
                    glow.line(a,b,NORMAL,.026*amount,color,.50F*amount);
                    glow.line(a,b,NORMAL,.007*amount,0xFFF5E4,.56F*amount);
                    if(i%3==1&&taper>.45F){
                        Vec3 tip=b.add((side==0?-1:1)*.12*amount,.065*amount,0);
                        glow.line(b,tip,NORMAL,.017*amount,color,.62F*amount);
                    }
                }

        }
        // A few short streaks stream into the slit rather than a particle cloud.
        for(int i=0;i<8;i++){
            float t=(age*.12F+i*.173F)%1F,sign=(i%2==0?-1:1);
            float y=(i/7F-.5F)*amount*.95F;
            var a=new Vec3(sign*(.28+.22*(1-t))*amount,y,.022);
            var b=a.add(-sign*.065*amount,.028*amount,0);
            glow.line(a,b,NORMAL,.012*amount,color,Mth.sin(t*Mth.PI)*amount*.75F);
        }
    }
}