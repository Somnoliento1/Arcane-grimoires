package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

/** The bubble seen from inside: blocks of water in steps around the corners of the view, with foam where they end. The middle and the hotbar remain free. */
final class WaterShellVignette {
    /** Edge of a block on the screen, in its own pixels: half a picture of 16, each pixel of it two of the interface. */
    private static final int BLOCK=8;

    private WaterShellVignette() {}

    static int edgeWidth(int w,int h){return Math.max(4,Math.min(18,Math.round(Math.min(w,h)*.065F)));}

    static void render(GuiGraphics g,float time,float strength){
        int w=g.guiWidth(),h=g.guiHeight(),columns=Mth.positiveCeilDiv(w,BLOCK),rows=Mth.positiveCeilDiv(h,BLOCK),step=TideBlocks.beat(time,4);
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var water=atlas.apply(TideBlocks.Tile.STILL.id);
        var foam=atlas.apply(TideBlocks.Tile.SPRAY.id);
        var particles=atlas.apply(ArcaneGrimoires.id("block/tide_particles"));
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,InventoryMenu.BLOCK_ATLAS);
        var pose=g.pose().last().pose();
        var out=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        double band=edgeWidth(w,h);
        for(int j=0;j<rows;j++)for(int i=0;i<columns;i++){
            double deep=deep(i,j,w,h,band,step,strength);
            if(deep<=0)continue;
            int x=i*BLOCK,y=j*BLOCK,u=i%2*BLOCK,v=j%2*BLOCK;
            quad(out,pose,water,x,y,BLOCK,u/16F,v/16F,BLOCK/16F,BLOCK/16F,argb(deep>1.6?TideBlocks.NIGHT:TideBlocks.SEA,Math.min(1,.55+.2*deep)));
            // The first block of each row is the one that breaks.
            if(deep<.8)quad(out,pose,foam,x,y,BLOCK,u/16F,(v+step%4*16)/64F,BLOCK/16F,BLOCK/64F,argb(0xFFFFFF,.9));
        }
        for(int i=0;i<10;i++){
            double phase=Mth.frac(time*.0042*(.7+.6*AbyssWater.noise(i))+AbyssWater.noise(i+20)),in=4+band*1.6*AbyssWater.noise(i+60);
            int size=i%3==0?5:8,x=(int)(i%2==0?in:w-in-size)+(int)Math.round(1.5*Math.sin(time*.07+i*2.1)),y=(int)(h*(1.02-1.04*phase));
            quad(out,pose,particles,x,y,size,0,0,.25F,.5F,argb(0xFFFFFF,strength));
        }
        var built=out.build();
        if(built!=null)BufferUploader.drawWithShader(built);
        RenderSystem.enableDepthTest();
    }

    /** How many blocks into the water a place of the screen is; below 0 the view is free. */
    private static double deep(int i,int j,int w,int h,double band,int step,float strength){
        double x=Math.abs((i+.5)*BLOCK/w*2-1),y=(j+.5)*BLOCK/h*2-1,tall=Math.abs(y);
        // Distance to a rounded frame, in pixels of the interface.
        double round=Math.pow(Math.pow(Math.min(1,x),6)+Math.pow(Math.min(1,tall),6),1/6.0),margin=band*(1.05+.30*Math.sin((i-j)*.55+step*.35)+.20*Math.sin((i+j)*.9-step*.5));
        // Over the hotbar there is almost none of it, and it comes in from outside.
        if(y>0)margin*=1-.85*(1-x)*y;
        return (margin-(1-strength)*band*4-(1-round)*Math.min(w,h)*.5)/BLOCK;
    }

    private static void quad(BufferBuilder out,Matrix4f pose,TextureAtlasSprite sprite,int x,int y,int size,float u,float v,float wide,float tall,int color){
        float u0=sprite.getU(u),u1=sprite.getU(u+wide),v0=sprite.getV(v),v1=sprite.getV(v+tall);
        // Against the clock, or the interface leaves it out.
        out.addVertex(pose,x,y,0).setUv(u0,v0).setColor(color);
        out.addVertex(pose,x,y+size,0).setUv(u0,v1).setColor(color);
        out.addVertex(pose,x+size,y+size,0).setUv(u1,v1).setColor(color);
        out.addVertex(pose,x+size,y,0).setUv(u1,v0).setColor(color);
    }

    private static int argb(int rgb,double alpha){return Mth.clamp((int)(alpha*255),0,255)<<24|rgb;}
}
