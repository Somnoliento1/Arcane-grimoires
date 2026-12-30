package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.ColossusCinematic;
import com.arcanegrimoires.client.SaberCinematic;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after ArcaneCameraMixin, on whatever camera that one left. */
@Mixin(value = Camera.class, priority = 1100)
abstract class ColossusCameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow public abstract Vec3 getPosition();
    @Shadow public abstract float getXRot();
    @Shadow public abstract float getYRot();
    @Shadow private boolean detached;

    @Inject(method = "setup", at = @At("TAIL"))
    private void arcane$colossus(BlockGetter level, Entity viewer, boolean third, boolean mirrored, float partial, CallbackInfo ci) {
        var shot = ColossusCinematic.shot(getPosition(), getYRot(), getXRot(), partial);
        if (shot == null) { shot = SaberCinematic.shot(getPosition(), getYRot(), getXRot(), partial); }
        if (shot != null) {
            setPosition(shot.position().x, shot.position().y, shot.position().z);
            setRotation(shot.yaw(), shot.pitch());
            detached |= shot.whole();
        }
        Vec3 shake = ColossusCinematic.shake(getPosition(), partial);
        if (shake.lengthSqr() > .0001) setRotation(getYRot() + (float) shake.x, getXRot() + (float) shake.y);
    }
}
