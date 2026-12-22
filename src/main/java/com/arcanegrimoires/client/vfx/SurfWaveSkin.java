package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** A transverse, breaking water crest with a long tapered wake.
 * All ridges use the same animated, biome-tinted water material. */
final class SurfWaveSkin {
    private static final int ACROSS=16, ALONG=30;
    private static final float[] Z={-1.16F,-.98F,-.76F,-.54F,-.26F,0F,.42F,.92F,1.40F,1.82F};
    private static final float[] HEIGHT={.03F,.23F,.68F,.71F,.61F,.52F,.34F,.16F,.055F,0F};
    private static final float[] WIDTH={.76F,.84F,.91F,.92F,.90F,.86F,.79F,.66F,.49F,.30F};
    private SurfWaveSkin(){}
    private static float interpolate(float[] values,float z) {
        int i=0;while(i<Z.length-2&&z>Z[i+1])i++;
        float t=Mth.clamp((z-Z[i])/(Z[i+1]-Z[i]),0,1);
        // Rounded joins without changing the block-inspired silhouette.
        t=t*t*(3-2*t);
        return Mth.lerp(t,values[i],values[i+1]);
    }
    private static float z(int row) {return Mth.lerp(row/(float)ALONG,Z[0],Z[Z.length-1]);}
    private static float height(float side,float z,float age) {
        // A broad transverse crest, not a radial dome. The edges only curl
        // downward at the very end of the span; the wake falls away behind it.
        float side2=side*side;
        float edge=1-.10F*side2*side2*side2;
        float envelope=Mth.sin((z-Z[0])/(Z[Z.length-1]-Z[0])*Mth.PI);
        float ripple=.012F*Mth.sin(z*10+age*.30F+side*3)*envelope;
        float crestBand=1-Mth.clamp(Math.abs(z+.65F)/.29F,0,1);
        // Small attached water ridges replace the detached white Blockbench teeth.
        float crestCurl=.040F*crestBand*(.5F+.5F*Mth.sin(side*12+age*.23F));
        return Math.max(0,(interpolate(HEIGHT,z)+ripple+crestCurl)*edge);
    }
    private static void vertex(PoseStack stack,VertexConsumer out,float side,float z,float y,float u,float v,int rgb,int alpha,int light,float nx,float ny,float nz) {
        float x=side*interpolate(WIDTH,z);
        // The crest breaks at a slight diagonal rather than following a circle.
        float crestOffset=(1-Mth.clamp(Math.abs(z+.65F)/.48F,0,1))*(side*.075F-.065F);
        // SpriteCoordinateExpander returns the raw delegate from addVertex.
        // Do not chain calls: setUv must go through the sprite mapping.
        out.addVertex(stack.last(),x,-y,z+crestOffset);
        out.setColor((alpha<<24)|rgb);
        out.setUv(Mth.lerp(u,.015F,.985F),Mth.lerp(v,.015F,.985F));
        out.setOverlay(OverlayTexture.NO_OVERLAY);
        out.setLight(light);
        out.setNormal(stack.last(),nx,ny,nz);
    }
    static void render(PoseStack stack,VertexConsumer still,VertexConsumer flow,float bank,float pitch,float age,int rgb,int light) {
        stack.pushPose();
        stack.translate(0,1.5,0);
        stack.mulPose(Axis.ZP.rotation(bank));
        stack.mulPose(Axis.XP.rotation(pitch));
        // Surface: tile the native 16px animated water sprite about every block.
        for(int row=0;row<ALONG;row++) for(int col=0;col<ACROSS;col++){
            float a=z(row),b=z(row+1),l=2F*col/ACROSS-1,r=2F*(col+1)/ACROSS-1;
            float u0=(col%4)/4F,u1=(col%4+1)/4F,v0=(row%5)/5F,v1=(row%5+1)/5F;
            float hl=height(l,a,age),hr=height(r,a,age),bl=height(l,b,age),br=height(r,b,age);
            float dz=(bl+br-hl-hr)*.5F/Math.max(.001F,b-a);
            float ny=-1/(float)Math.sqrt(1+dz*dz),nz=dz*ny;
            vertex(stack,still,l,a,hl,u0,v0,rgb,alpha(l,a),light,0,ny,nz);
            vertex(stack,still,r,a,hr,u1,v0,rgb,alpha(r,a),light,0,ny,nz);
            vertex(stack,still,r,b,br,u1,v1,rgb,alpha(r,b),light,0,ny,nz);
            vertex(stack,still,l,b,bl,u0,v1,rgb,alpha(l,b),light,0,ny,nz);
        }
        // A flowing flank follows each side of the ridge and dissolves into its wake.
        for(int row=0;row<ALONG;row++){
            float a=z(row),b=z(row+1),u0=(row%5)/5F,u1=(row%5+1)/5F;
            for(int side:new int[]{-1,1}){
                float ha=height(side,a,age),hb=height(side,b,age);
                if(side<0){
                    vertex(stack,flow,side,a,ha,u0,0,rgb,138,light,-1,0,0);
                    vertex(stack,flow,side,b,hb,u1,0,rgb,138,light,-1,0,0);
                    vertex(stack,flow,side,b,-.05F,u1,1,rgb,20,light,-1,0,0);
                    vertex(stack,flow,side,a,-.05F,u0,1,rgb,20,light,-1,0,0);
                }else{
                    vertex(stack,flow,side,a,-.05F,u0,1,rgb,20,light,1,0,0);
                    vertex(stack,flow,side,b,-.05F,u1,1,rgb,20,light,1,0,0);
                    vertex(stack,flow,side,b,hb,u1,0,rgb,138,light,1,0,0);
                    vertex(stack,flow,side,a,ha,u0,0,rgb,138,light,1,0,0);
                }
            }
        }
        stack.popPose();
    }
    private static int alpha(float side,float z){
        float taper=Mth.clamp((Z[Z.length-1]-z)*1.8F,0,1);
        float sides=1-.12F*Math.abs(side);
        return (int)(230*sides*taper);
    }
}




