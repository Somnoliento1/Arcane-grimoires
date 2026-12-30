package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Random;

public final class MalakorSky {
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final Vec3[][] STARS=new Vec3[540][4];
    static {
        var rng=new Random(0x5EA1);
        for(int i=0;i<STARS.length;i++) {
            double a=rng.nextDouble()*Math.TAU, y=rng.nextDouble()*1.18-.18;
            double r=Math.sqrt(1-y*y);
            Vec3 p=new Vec3(Math.sin(a)*r,y,Math.cos(a)*r).scale(24);
            double size=i%19==0?.085:.016+.026*rng.nextDouble();
            Vec3 x=p.cross(UP).normalize().scale(size), v=x.cross(p).normalize().scale(size);
            STARS[i]=new Vec3[]{p.add(x),p.add(v),p.subtract(x),p.subtract(v)};
        }
    }

    public static void register() {
        ResourceKey<Level> key=ResourceKey.create(Registries.DIMENSION,ArcaneGrimoires.id("malakor_void"));
        DimensionRenderingRegistry.registerSkyRenderer(key,MalakorSky::draw);
        DimensionRenderingRegistry.registerCloudRenderer(key,c->{});
        DimensionRenderingRegistry.registerWeatherRenderer(key,c->{});
    }

    private static void draw(WorldRenderContext context) {
        double time=(context.world().getGameTime()+context.tickCounter().getGameTimeDeltaPartialTick(true))*.014;
        var pose=new PoseStack();
        pose.mulPose(context.positionMatrix());
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            var sky=new ArcaneMesh(pose,buffer);
            for(int i=0;i<48;i++) {
                double a=Math.TAU*i/48,b=Math.TAU*(i+1)/48;
                Vec3 p=new Vec3(Math.cos(a)*32,0,Math.sin(a)*32),q=new Vec3(Math.cos(b)*32,0,Math.sin(b)*32);
                var zenith=UP.scale(32);
                sky.gradient(p,q,zenith,zenith,0x282147,1,0x030618,1);
                sky.gradient(p,q,zenith.scale(-1),zenith.scale(-1),0x282147,1,0x030618,1);
            }
            for(int i=0;i<STARS.length;i++) {
                var v=STARS[i];
                sky.quad(v[0],v[1],v[2],v[3],i%4==0?0x8EFADB:0xE8EAFF,(float)(.78+.21*Math.sin(i*13+time*3)));
            }
            for(int band=0;band<3;band++) {
                Vec3 prior=null;
                int tint=band==1?0xBB70FF:0x30FFC1;
                for(int i=0;i<=192;i++) {
                    double a=i*Math.TAU/192;
                    double wave=Math.sin(a*4+time+band*2)+.36*Math.sin(9*a-time);
                    double radius=15-band*3+wave*1.6;
                    Vec3 point=new Vec3(radius*Math.cos(a),4+band*1.9+wave*1.4,radius*Math.sin(a));
                    if(prior!=null) {
                        float light=(float)(.22+.13*Math.cos(5*a-time)+.09*Math.sin(37*a+time));
                        sky.gradient(prior,point,point.add(0,9,0),prior.add(0,9,0),tint,light,tint,0);
                        sky.gradient(prior,point,point.add(0,-.85,0),prior.add(0,-.85,0),tint,light,tint,0);
                    }
                    prior=point;
                }
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
        }
    }
}
