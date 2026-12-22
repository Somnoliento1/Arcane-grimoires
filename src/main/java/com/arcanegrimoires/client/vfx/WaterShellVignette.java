package com.arcanegrimoires.client.vfx;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Screen-space water glints: no world depth writes or tint across the player's view. */
final class WaterShellVignette {
    private WaterShellVignette() {}

    static int edgeWidth(int w,int h){return Math.max(4,Math.min(18,Math.round(Math.min(w,h)*.065F)));}

    static void render(GuiGraphics g,float time,float strength){
        int w=g.guiWidth(),h=g.guiHeight(),band=edgeWidth(w,h);
        float pulse=.84F+.16F*Mth.sin(time*.085F);
        float opacity=strength*pulse;
        for(int i=0;i<band;i++){
            float fade=1-i/(float)band;
            int color=argb(0x7DD3FC,opacity*27*fade*fade);
            g.fill(i,i,w-i,i+1,color);
            g.fill(i,h-1-i,w-i,h-i,color);
            g.fill(i,i+1,i+1,h-1-i,color);
            g.fill(w-1-i,i+1,w-i,h-1-i,color);
        }
        // A few tiny droplets drift along the edges; the center and hotbar remain free.
        for(int i=0;i<8;i++){
            float phase=((time*.0037F+i*.137F)%1+1)%1;
            float fade=Mth.sin(phase*Mth.PI)*opacity;
            int depth=Math.min(band-2,3+(i*7)%Math.max(1,band-3));
            int x,y;
            if(i<4){
                x=i%2==0?depth:w-1-depth;
                y=Math.round(h*(.08F+.72F*phase));
            }else{
                x=Math.round(w*(.12F+.76F*phase));
                y=i%2==0?depth:h-1-depth;
            }
            droplet(g,x,y,i%3==0?2:1,fade);
        }
    }

    private static void droplet(GuiGraphics g,int x,int y,int radius,float a){
        int rim=argb(0x8CEBFF,76*a),shine=argb(0xE0F2FE,115*a),shadow=argb(0x2098CC,38*a);
        g.fill(x-radius,y,x-radius+1,y+radius+1,rim);
        g.fill(x+radius,y,x+radius+1,y+radius+1,rim);
        g.fill(x-radius+1,y+radius+1,x+radius,y+radius+2,shadow);
        g.fill(x-radius+1,y-1,x+radius,y,rim);
        g.fill(x-radius+1,y,x-radius+2,y+1,shine);
    }

    private static int argb(int rgb,float alpha){return (Mth.clamp(Math.round(alpha),0,255)<<24)|rgb;}
}
