package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.ChronostasisClient;
import com.arcanegrimoires.client.vfx.ChronostasisCamera;
import com.arcanegrimoires.client.vfx.EdenScene;
import com.arcanegrimoires.client.vfx.PlungeView;
import com.arcanegrimoires.client.vfx.SteelScene;
import com.arcanegrimoires.client.vfx.WeightPose;
import com.arcanegrimoires.experimental.WyvernEntity;
import com.arcanegrimoires.client.WyvernFlightView;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class ArcaneCameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x,double y,double z);
    @Shadow public abstract float getXRot();
    @Shadow public abstract Vec3 getPosition();
    @Shadow private boolean detached;
    @Shadow public abstract float getYRot();

    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private void arcane$raiseWyvernCamera(BlockGetter level, Entity viewer, boolean detached, boolean mirrored,
                                         float partial, CallbackInfo ci) {
        if (!(viewer.getVehicle() instanceof WyvernEntity wyvern)) return;
        Vec3 start = getPosition(), raised = start.add(0, 1.1 * wyvern.getScale(), 0);
        var hit = level.clip(new ClipContext(start, raised, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        if (hit.getType() == HitResult.Type.BLOCK) raised = start.add(0, Math.max(0, hit.getLocation().y - start.y - .15), 0);
        setPosition(raised.x, raised.y, raised.z);
    }

    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float arcane$wyvernCameraDistance(float zoom) {
        Camera camera = (Camera)(Object)this;
        return camera.getEntity().getVehicle() instanceof WyvernEntity wyvern ? Math.max(zoom, 10.5F * wyvern.getScale()) : zoom;
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void arcane$shake(BlockGetter level, Entity viewer, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
        var archive=com.arcanegrimoires.client.MalakorRenderer.shot(viewer,partial);
        boolean clash=archive==null;
        if(clash)archive=com.arcanegrimoires.client.vfx.ScribeClashView.shot(viewer,partial);
        if(archive!=null){
            float f=(float)archive.weight();
            Vec3 point=getPosition().lerp(archive.position(),f);
            Vec3 d=archive.focus().subtract(point);
            // On the way back to their own eyes it does not go through their head.
            this.detached=!clash || detached || point.distanceTo(viewer.getEyePosition(partial))>1.25;
            setPosition(point.x,point.y,point.z);
            setRotation(Mth.rotLerp(f,getYRot(),(float)Math.toDegrees(Math.atan2(-d.x,d.z))),
                    Mth.lerp(f,getXRot(),(float)Math.toDegrees(Math.atan2(-d.y,d.horizontalDistance()))));
            return;
        }
        var shot=ChronostasisClient.cameraShot(level,viewer,partial);
        boolean temporal=shot!=null;
        if(!temporal)shot=ArcaneScene.delugeCameraShot(level,viewer,partial);
        boolean spell=false;
        if(shot==null){shot=ArcaneScene.spellCameraShot(level,viewer,partial);spell=shot!=null;}
        boolean eden=shot==null;
        if(eden)shot=EdenScene.cameraShot(level,viewer,partial);
        if(shot!=null){
            var original=temporal?ChronostasisClient.returnCameraType(partial)
                    :spell?ArcaneScene.spellReturnCameraType(partial)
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
        float knees = detached ? 0 : WeightPose.eyeDrop(viewer, partial);
        if (knees != 0) { setPosition(getPosition().x, getPosition().y - knees, getPosition().z); }
        var finale = detached ? SteelScene.finaleShot(level, viewer, getPosition(), partial) : null;
        if (finale != null) {
            setPosition(finale.position().x, finale.position().y, finale.position().z);
            this.detached = finale.showBody();
        }
        var shake = ArcaneScene.shake(viewer, partial).add(com.arcanegrimoires.client.MalakorRenderer.shake(viewer,partial)).add(com.arcanegrimoires.client.vfx.DuelCamera.shake(viewer,partial));
        var thorn = !detached && viewer instanceof LocalPlayer local ? ArcaneScene.thornCamera(local, partial) : null;
        float thornYaw = thorn == null ? 0 : thorn.yawOffset();
        if (shake.lengthSqr() > .0001 || thornYaw != 0) {
            setRotation(getYRot() + (float) shake.x + thornYaw, getXRot() + (float) shake.y);
        }
        float roll = thorn == null ? 0 : thorn.roll();
        var fall = detached ? null : PlungeView.lean(viewer, getYRot(), partial);
        if (fall != null) { roll += fall[0]; setRotation(getYRot(), Mth.clamp(getXRot() + fall[1], -90, 90)); }
        if (!detached && viewer instanceof LocalPlayer player && player.isAlive()
                && player.getVehicle() instanceof WyvernEntity w && w.isAlive()) {
            float air = w.visualAir(partial);
            float beat = WyvernFlightView.beat(w, partial);
            float gust = WyvernFlightView.buffeting(w, partial);
            float steady = w.mountedAttack() == null ? 1F : .22F;
            roll += air * (w.visualBank(partial) * .36F + (.9F * beat + gust) * steady);
            float pitch = air * (-2.2F * w.visualClimb(partial) + .96F * beat + .43F * gust) * steady;
            setRotation(getYRot(), Mth.clamp(getXRot() + pitch, -90, 90));
            // Look over the neck crest without lifting the player's hitbox into a ceiling.
            Vec3 start = getPosition();
            Vec3 raised = start.add(0, w.getScale() * (.32 + air * (.19 + .085 * beat * steady)), 0);
            var hit = level.clip(new ClipContext(start, raised, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
            if (hit.getType() == HitResult.Type.BLOCK) raised = start.add(0, Math.max(0, hit.getLocation().y - start.y - .15), 0);
            setPosition(raised.x, raised.y, raised.z);
        }
        if (roll != 0) {
            Camera camera = (Camera) (Object) this;
            var rotation = camera.rotation().rotateZ(roll * Mth.DEG_TO_RAD);
            // The roll leaves the forward axis intact, but the near plane also uses these two vectors.
            rotation.transform(camera.getUpVector().set(0, 1, 0));
            rotation.transform(camera.getLeftVector().set(-1, 0, 0));
        }
    }
}
