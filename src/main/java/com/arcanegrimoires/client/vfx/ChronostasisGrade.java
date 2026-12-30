package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;

/** Depth-tested immune-player mask. The final shader preserves the ORIGINAL pixels under the silhouette. */
final class ChronostasisGrade {
    private static final ResourceLocation EFFECT=ArcaneGrimoires.id("shaders/post/chronostasis.json");
    private static PostChain chain;
    private static RenderTarget target;
    private static int width,height;
    private static ByteBufferBuilder vertices;
    private static LinkedHashMap<RenderType,ByteBufferBuilder> glints;
    private static boolean maskReady,capturing;
    private ChronostasisGrade(){}

    static void register(){
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public ResourceLocation getFabricId(){return ArcaneGrimoires.id("chronostasis_grade");}
            @Override public void onResourceManagerReload(ResourceManager resources){reset();}
        });
    }
    private static void reset(){
        if(chain!=null)chain.close();
        if(vertices!=null)vertices.close();
        if(glints!=null)glints.values().forEach(ByteBufferBuilder::close);
        chain=null;target=null;vertices=null;glints=null;width=height=0;maskReady=false;capturing=false;
    }
    private static boolean prepare(Minecraft client){
        RenderTarget main=client.getMainRenderTarget();
        if(target!=main){
            reset();target=main;
            try{chain=new PostChain(client.getTextureManager(),client.getResourceManager(),main,EFFECT);}
            catch(IOException|RuntimeException error){LogUtils.getLogger().error("Could not load Chronostasis selectivity pass",error);}
        }
        if(chain==null)return false;
        if(width!=main.width||height!=main.height){
            width=main.width;height=main.height;chain.resize(width,height);maskReady=false;
        }
        return true;
    }

    static void capture(WorldRenderContext context){
        maskReady=false;
        Minecraft client=Minecraft.getInstance();
        if(!ChronostasisClient.gradeActive(client)||context.matrixStack()==null||context.world()!=client.level||!prepare(client))return;
        RenderTarget main=client.getMainRenderTarget(),mask=chain.getTempTarget("chronostasis_immune");
        if(mask==null)return;
        if(vertices==null)vertices=new ByteBufferBuilder(262144);
        if(glints==null){
            // An enchanted item writes its glint and its own model at once. Like in vanilla, each glint needs a buffer
            // of its own: with a single one, asking for the second closes the first and the game crashes.
            glints=new LinkedHashMap<>();
            for(var type:List.of(RenderType.armorEntityGlint(),RenderType.glint(),RenderType.glintTranslucent(),
                    RenderType.entityGlint(),RenderType.entityGlintDirect()))glints.put(type,new ByteBufferBuilder(type.bufferSize()));
        }
        var buffers=MultiBufferSource.immediateWithBuffers(glints,vertices);
        // Copy scene depth after world entities and terrain so bodies behind walls
        // cannot mark foreground pixels. Clear only the offscreen color/depth.
        mask.setClearColor(0,0,0,0);
        mask.clear(Minecraft.ON_OSX);
        mask.copyDepthFrom(main);
        mask.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        var dispatcher=client.getEntityRenderDispatcher();
        var eye=context.camera().getPosition();
        float partial=context.tickCounter().getGameTimeDeltaPartialTick(true);
        dispatcher.setRenderShadow(false);
        capturing=true;
        try{
            for(var player:client.level.players()){
                if(!player.isAlive()||player.isInvisible()||player.isSpectator()||!ChronostasisClient.colorImmune(player)
                        ||player.distanceToSqr(eye)>120*120
                        ||player==client.getCameraEntity()&&!context.camera().isDetached())continue;
                var pos=player.getPosition(partial);
                float yaw=Mth.lerp(partial,player.yRotO,player.getYRot());
                dispatcher.render(player,pos.x-eye.x,pos.y-eye.y,pos.z-eye.z,yaw,partial,
                        context.matrixStack(),buffers,dispatcher.getPackedLightCoords(player,partial));
            }
            buffers.endBatch();
            // Only Sincronía's own gold/silver energy is also exempt from the monochrome pass.
            if(ChronostasisClient.hasSynchronies()){
                var stack=context.matrixStack();
                stack.pushPose();
                try{
                    stack.translate(-eye.x,-eye.y,-eye.z);
                    ChronostasisClient.renderSynchronies(new ArcaneMesh(stack,buffers.getBuffer(RenderType.debugQuads())).twoSided(),eye,partial);
                    buffers.endBatch();
                }finally{stack.popPose();}
            }
            maskReady=true;
        }finally{
            capturing=false;
            dispatcher.setRenderShadow(true);
            main.bindWrite(true);
        }
    }
    static boolean capturing(){return capturing;}
    static void render(Minecraft client,float delta,float inversion){
        if(!prepare(client))return;
        chain.setUniform("Mode",inversion>=0?1:0);
        chain.setUniform("Pulse",Math.max(0,inversion));
        chain.setUniform("MaskReady",maskReady?1:0);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(delta);
        client.getMainRenderTarget().bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }
}
