package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.ChronostasisClient;
import com.arcanegrimoires.client.vfx.EdenScene;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class ArcaneGameRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V", ordinal = 0))
    private void arcane$gradeChronostasis(DeltaTracker timer, boolean renderLevel, CallbackInfo ci) {
        ChronostasisClient.grade(Minecraft.getInstance(), timer.getGameTimeDeltaTicks());
    }

    @ModifyArgs(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V"))
    private void arcane$sampleOriginalCameraForReturn(Args args){
        float partial=args.get(4);
        var original=ChronostasisClient.returnCameraType(partial);
        if(original==null)original=ArcaneScene.delugeReturnCameraType(partial);
        if(original==null)original=ArcaneScene.spellReturnCameraType(partial);
        if(original==null)original=EdenScene.returnCameraType(partial);
        if(original!=null){
            args.set(2,!original.isFirstPerson());
            args.set(3,original.isMirrored());
        }
    }

    @Inject(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",shift=At.Shift.AFTER))
    private void arcane$gradeWorldBeforeImmuneHands(DeltaTracker timer,CallbackInfo ci){
        ChronostasisClient.gradeBeforeHand(Minecraft.getInstance(),timer.getGameTimeDeltaTicks());
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void arcane$drawChronostasisGlass(Gui gui, GuiGraphics graphics, DeltaTracker timer, Operation<Void> render) {
        ChronostasisClient.screen(graphics, timer.getGameTimeDeltaPartialTick(true));
        boolean spell=ArcaneScene.spellCameraActive();
        if(!ChronostasisClient.cinematicActive()&&!ArcaneScene.delugeCameraActive()&&!EdenScene.cameraActive()&&!spell)
            render.call(gui, graphics, timer);
        if(spell)ArcaneScene.cinemaScreen(graphics, timer.getGameTimeDeltaPartialTick(true));
    }

    /** What bends the picture of the hand has to wait until there is one. */
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
    private void arcane$bendAroundHand(net.minecraft.client.renderer.ItemInHandRenderer hands, float partial, com.mojang.blaze3d.vertex.PoseStack stack,
                                       net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, net.minecraft.client.player.LocalPlayer player, int light, Operation<Void> render) {
        if (com.arcanegrimoires.client.ColossusCinematic.active() || com.arcanegrimoires.client.SaberCinematic.active()) return;
        com.arcanegrimoires.client.vfx.ForceView.hands(() -> render.call(hands, partial, stack, buffers, player, light));
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void arcane$fov(Camera camera, float partial, boolean applySettings, CallbackInfoReturnable<Double> cir) {
        if (applySettings) {
                        double shot=ChronostasisClient.cinematicFov(partial);
            float weight=ChronostasisClient.cameraReturnWeight(partial);
            if(shot<=0){shot=ArcaneScene.delugeCameraFov(partial);weight=ArcaneScene.delugeCameraReturnWeight(partial);}
            if(shot<=0){shot=ArcaneScene.spellCameraFov(partial);weight=ArcaneScene.spellCameraReturnWeight(partial);}
            if(shot<=0){
                var client=Minecraft.getInstance();
                var garden=client.level==null?null:EdenScene.cameraShot(client.level,camera.getEntity(),partial);
                if(garden!=null){shot=garden.fov();weight=garden.returnWeight();}
            }
            if(shot<=0&&com.arcanegrimoires.client.SaberCinematic.active()){shot=com.arcanegrimoires.client.SaberCinematic.FOV;weight=com.arcanegrimoires.client.SaberCinematic.home(partial);}
            double normal=cir.getReturnValue()+ArcaneScene.fov(camera.getEntity(),partial)
                    +com.arcanegrimoires.client.vfx.SteelScene.finaleFov(camera.getEntity(),partial);
            cir.setReturnValue(shot>0?net.minecraft.util.Mth.lerp(weight,shot,normal):normal);
        }
    }
}
