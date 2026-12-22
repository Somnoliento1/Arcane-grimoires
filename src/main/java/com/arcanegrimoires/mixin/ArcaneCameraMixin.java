package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.ChronostasisClient;
import com.arcanegrimoires.client.vfx.ChronostasisCamera;
import com.arcanegrimoires.client.vfx.EdenScene;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class ArcaneCameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x,double y,double z);
    @Shadow public abstract float getXRot();
    @Shadow public abstract Vec3 getPosition();
    @Shadow private boolean detached;
    @Shadow public abstract float getYRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void arcane$shake(BlockGetter level, Entity viewer, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        var shot=ChronostasisClient.cameraShot(level,viewer,partial);
        boolean temporal=shot!=null;
        if(!temporal)shot=ArcaneScene.delugeCameraShot(level,viewer,partial);
        boolean eden=shot==null;
        if(eden)shot=EdenScene.cameraShot(level,viewer,partial);
        if(shot!=null){
            var original=temporal?ChronostasisClient.returnCameraType(partial)
                    :eden?EdenScene.returnCameraType(partial):ArcaneScene.delugeReturnCameraType(partial);
            if(original!=null&&viewer instanceof LocalPlayer local){
                shot=ChronostasisCamera.towardVanilla(shot,getPosition(),getYRot(),getXRot(),level,local,partial);
                // Hide the local body just before a first-person arrival, instead of clipping through the head.
                this.detached=!(original.isFirstPerson()&&shot.position().distanceToSqr(local.getEyePosition(partial))<1.35);
            }
            setPosition(shot.position().x,shot.position().y,shot.position().z);
            setRotation(shot.yaw(),shot.pitch());
            return;
        }
        var shake = ArcaneScene.shake(viewer, partial);
        var thorn = !detached && viewer instanceof LocalPlayer local ? ArcaneScene.thornCamera(local, partial) : null;
        float thornYaw = thorn == null ? 0 : thorn.yawOffset();
        if (shake.lengthSqr() > .0001 || thornYaw != 0) {
            setRotation(getYRot() + (float) shake.x + thornYaw, getXRot() + (float) shake.y);
        }
        if (thorn != null && thorn.roll() != 0) {
            Camera camera = (Camera) (Object) this;
            var rotation = camera.rotation().rotateZ(thorn.roll() * Mth.DEG_TO_RAD);
            // The roll leaves the forward axis intact, but the near plane also uses these two vectors.
            rotation.transform(camera.getUpVector().set(0, 1, 0));
            rotation.transform(camera.getLeftVector().set(-1, 0, 0));
        }
    }
}
