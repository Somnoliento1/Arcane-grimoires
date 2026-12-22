package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.MistCurtainClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The normal glowing-outline pass is enabled locally, including invisible entities. */
@Mixin(Minecraft.class)
abstract class MistOwnerOutlineMixin {
    @Inject(method="shouldEntityAppearGlowing",at=@At("HEAD"),cancellable=true)
    private void arcane$mistOwnerOutline(Entity target,CallbackInfoReturnable<Boolean> cir){
        if(MistCurtainClient.shouldOutline(target))cir.setReturnValue(true);
    }
}
