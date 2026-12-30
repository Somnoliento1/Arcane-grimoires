package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** The bubble seen from inside: water rounds the corners of the view, with foam where it ends. The middle and the hotbar remain free. */
final class WaterShellVignette {
    private static final ResourceLocation CURRENT = ArcaneGrimoires.id("textures/effect/abyss_current.png"),
            LACE = ArcaneGrimoires.id("textures/effect/abyss_lace.png"), CAUSTICS = ArcaneGrimoires.id("textures/effect/abyss_caustics.png"),
            SPRITES = ArcaneGrimoires.id("textures/effect/abyss_sprites.png");
    /** Size of the textures on the screen, in its own pixels, and distance between two points of the rim. */
    private static final float TILE = 64, STEP = 7;

    private WaterShellVignette() {}

    static int edgeWidth(int w,int h){return Math.max(4,Math.min(18,Math.round(Math.min(w,h)*.065F)));}

    /** Where the water ends, clockwise from the top left corner: the point, the way out of the screen and how far along the rim it is. */
    private record Rim(float x,float y,float outX,float outY,float along){}

    private static Rim[] rim(int w,int h,float time,float strength){
        int wide=Math.max(4,Math.round(w/STEP)),high=Math.max(4,Math.round(h/STEP)),count=2*(wide+high);
        var rim=new Rim[count+1];
        float band=edgeWidth(w,h)*.52F,repeats=Math.max(1,Math.round(2F*(w+h)/TILE));
        for(int i=0;i<=count;i++){
            int k=i%count;
            float x=k<wide?-1+2F*k/wide:k<wide+high?1:k<2*wide+high?1-2F*(k-wide-high)/wide:-1;
            float y=k<wide?-1:k<wide+high?-1+2F*(k-wide)/high:k<2*wide+high?1:1-2F*(k-2*wide-high)/high;
            float turn=Mth.TWO_PI*k/count,round=(float)Math.pow(Math.pow(Math.abs(x),5)+Math.pow(Math.abs(y),5),-.2);
            float margin=band*(1+.24F*Mth.sin(turn*6+time*.06F)+.15F*Mth.sin(turn*11-time*.09F));
            // Above the hotbar there is only a thread of it, and it comes in from outside.
            if(y>0)margin*=1-.72F*(1-Math.abs(x))*y*y;
            margin-=(1-strength)*band*4;
            float outX=x*x*x*x*x*h,outY=y*y*y*y*y*w,length=Mth.sqrt(outX*outX+outY*outY);
            rim[i]=new Rim(w*.5F+x*round*(w*.5F-margin),h*.5F+y*round*(h*.5F-margin),outX/length,outY/length,repeats*i/count);
        }
        return rim;
    }

    static void render(GuiGraphics g,float time,float strength){
        int w=g.guiWidth(),h=g.guiHeight();
        float band=edgeWidth(w,h);
        var rim=rim(w,h,time,strength);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        var pose=g.pose().last().pose();
        // Water that gets deeper towards the corners, a net of light on it, and foam to both sides of where it ends.
        var water=start(CURRENT);
        strip(water,pose,rim,band*3.6F,0,time*.004F,time*.006F+band*3.6F/TILE,time*.006F,argb(0x0B4C80,225),argb(0x9FF0FF,66));
        draw(water);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
        var light=start(CAUSTICS);
        strip(light,pose,rim,band*3.6F,0,-time*.003F,time*.004F+band*3.6F/TILE,time*.004F,argb(0x46CFE6,150),argb(0xBFF4FF,150));
        draw(light);
        RenderSystem.defaultBlendFunc();
        var foam=start(LACE);
        strip(foam,pose,rim,band*.62F,0,time*.0035F,0,1,argb(0xBFF4FF,140),argb(0xEAFDFF,180));
        strip(foam,pose,rim,0,-band*.30F,time*.0035F,1,0,argb(0xEAFDFF,180),argb(0xEAFDFF,150));
        draw(foam);
        var bubbles=start(SPRITES);
        for(int i=0;i<12;i++){
            float phase=Mth.frac(time*.0042F*(.7F+.6F*noise(i))+noise(i+20)),size=2+3.2F*noise(i+40);
            float in=2+(band*1.5F)*noise(i+60)+1.5F*Mth.sin(time*.07F+i*2.1F);
            float x=i%2==0?in:w-in,y=h*(1.02F-1.04F*phase);
            sprite(bubbles,pose,x,y,size,argb(0xFFFFFF,230*strength*Mth.sin(phase*Mth.PI)));
        }
        draw(bubbles);
        RenderSystem.enableDepthTest();
    }

    private static float noise(int seed){return (float)AbyssWater.noise(seed*17+5);}

    private static BufferBuilder start(ResourceLocation texture){
        RenderSystem.setShaderTexture(0,texture);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
    }
    private static void draw(BufferBuilder out){var built=out.build();if(built!=null)BufferUploader.drawWithShader(built);}

    /** What lies between two distances from the rim, towards the edge of the screen. Against the clock, or the interface leaves it out. */
    private static void strip(BufferBuilder out,Matrix4f pose,Rim[] rim,float far,float near,float run,float farV,float nearV,int farColor,int nearColor){
        for(int i=0;i+1<rim.length;i++){
            point(out,pose,rim[i],far,run,farV,farColor);
            point(out,pose,rim[i],near,run,nearV,nearColor);
            point(out,pose,rim[i+1],near,run,nearV,nearColor);
            point(out,pose,rim[i+1],far,run,farV,farColor);
        }
    }

    private static void point(BufferBuilder out,Matrix4f pose,Rim at,float away,float run,float v,int color){
        vertex(out,pose,at.x+at.outX*away,at.y+at.outY*away,at.along+run,v,color);
    }

    private static void sprite(BufferBuilder out,Matrix4f pose,float x,float y,float size,int color){
        float u=AbyssWater.BUBBLE/4F;
        vertex(out,pose,x-size,y-size,u,0,color);
        vertex(out,pose,x-size,y+size,u,.5F,color);
        vertex(out,pose,x+size,y+size,u+.25F,.5F,color);
        vertex(out,pose,x+size,y-size,u+.25F,0,color);
    }

    private static void vertex(BufferBuilder out,Matrix4f pose,float x,float y,float u,float v,int color){out.addVertex(pose,x,y,0).setUv(u,v).setColor(color);}
    private static int argb(int rgb,float alpha){return (Mth.clamp(Math.round(alpha),0,255)<<24)|rgb;}
}
