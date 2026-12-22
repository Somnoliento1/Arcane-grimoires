package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.MistCurtainClient;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marine mist is a real local fog pass; the independent oxygen ward still clears vanilla water fog. */
@Mixin(FogRenderer.class)
abstract class WaterOxygenFogMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method="setupColor",at=@At("TAIL"))
    private static void arcane$marineColor(Camera camera,float partial,ClientLevel level,int distance,float darken,CallbackInfo ci){
        boolean rival=MistCurtainClient.fogActive(camera.getEntity(),partial);
        boolean owner=MistCurtainClient.ownerFogActive(camera.getEntity(),partial);
        if(!rival&&!owner)return;
        if(camera.getFluidInCamera()==FogType.LAVA||camera.getFluidInCamera()==FogType.POWDER_SNOW)return;
        if(rival){fogRed=.76F;fogGreen=.85F;fogBlue=.89F;}
        else{
            // The caster's haze keeps the biome/daylight colors and never becomes the rival's whiteout.
            fogRed+=(.81F-fogRed)*.28F;fogGreen+=(.91F-fogGreen)*.28F;fogBlue+=(.95F-fogBlue)*.28F;
        }
        RenderSystem.clearColor(fogRed,fogGreen,fogBlue,0);
        RenderSystem.setShaderFogColor(fogRed,fogGreen,fogBlue);
    }

    @Inject(method="setupFog",at=@At("TAIL"))
    private static void arcane$clearWaterFog(Camera camera,FogRenderer.FogMode mode,float farDistance,boolean nearFog,float partial,CallbackInfo ci){
        if(MistCurtainClient.fogActive(camera.getEntity(),partial)){
            // Do not loosen fog that is already more restrictive (lava, darkness, etc.).
            float end=Math.min(RenderSystem.getShaderFogEnd(),MistCurtainClient.FOG_END);
            float start=Math.min(RenderSystem.getShaderFogStart(),Math.min(MistCurtainClient.FOG_START,end-.1F));
            RenderSystem.setShaderFogStart(start);RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogShape(FogShape.SPHERE);
            return;
        }
        if(camera.getFluidInCamera()==FogType.WATER&&ArcaneScene.oxygenVision(camera.getEntity())
                &&!(camera.getEntity() instanceof LivingEntity living&&(living.hasEffect(MobEffects.BLINDNESS)||living.hasEffect(MobEffects.DARKNESS)))){
            float limit=Math.max(24,farDistance);
            RenderSystem.setShaderFogStart(limit*.88F);
            RenderSystem.setShaderFogEnd(limit);
            RenderSystem.setShaderFogShape(FogShape.SPHERE);
        }
        if(mode==FogRenderer.FogMode.FOG_TERRAIN&&MistCurtainClient.ownerFogActive(camera.getEntity(),partial)
                &&camera.getFluidInCamera()!=FogType.LAVA&&camera.getFluidInCamera()!=FogType.POWDER_SNOW){
            // A much longer, softer fade for the owner. Respect stronger vanilla status/environment fog.
            float end=Math.min(RenderSystem.getShaderFogEnd(),MistCurtainClient.OWNER_FOG_END);
            float start=Math.min(RenderSystem.getShaderFogStart(),Math.min(MistCurtainClient.OWNER_FOG_START,end-.1F));
            RenderSystem.setShaderFogStart(start);RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogShape(FogShape.SPHERE);
        }
    }
}
