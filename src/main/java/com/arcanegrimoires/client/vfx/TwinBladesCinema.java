package com.arcanegrimoires.client.vfx;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Third-person view during the finale of the twin swords. The player keeps aiming, and their camera always comes back. */
public final class TwinBladesCinema {
    private static final double LIFT = 1.15;
    public record Shot(Vec3 position, boolean showBody) {}

    private static CameraType previous;
    private static LocalPlayer owner;
    private static TwinBladesView scene;

    private TwinBladesCinema() {}

    static void update(Minecraft client, TwinBladesView view, int tick) {
        // Longer cinematics keep their own idea of the previous camera, so nothing changes under them.
        if (ChronostasisClient.cinematicActive() || ArcaneScene.delugeCameraActive()
                || ArcaneScene.spellCameraActive() || EdenScene.cameraActive()) { return; }
        var player = client.player;
        if (view == null || player == null || !player.isAlive() || client.getCameraEntity() != player || view.cinema(tick) <= 0) {
            restore(client);
            return;
        }
        if (previous != null && (owner != player || scene != view)) { restore(client); }
        if (previous == null) {
            previous = client.options.getCameraType();
            owner = player;
            scene = view;
        }
        if (client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) { client.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
    }

    static void restore(Minecraft client) {
        if (previous != null) { client.options.setCameraType(previous); }
        previous = null;
        owner = null;
        scene = null;
    }

    static Shot compose(BlockGetter level, Entity viewer, Vec3 camera, float now, float partial) {
        if (previous == null || viewer != owner) { return null; }
        float weight = ProceduralPlayerPose.inOutSine(scene.cinema(now));
        double lift = viewer.isPassenger() ? 0 : LIFT * weight;
        Vec3 raised = clip(level, viewer, camera, camera.add(0, lift, 0));
        if (!previous.isFirstPerson()) { return new Shot(raised, true); }
        Vec3 eye = viewer.getEyePosition(partial);
        Vec3 position = eye.lerp(raised, weight);
        return new Shot(position, position.distanceToSqr(eye) > 1.35);
    }

    private static Vec3 clip(BlockGetter level, Entity viewer, Vec3 from, Vec3 to) {
        if (from.distanceToSqr(to) < 1.0E-6) { return from; }
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
        return hit.getType() == HitResult.Type.MISS ? to : from.lerp(hit.getLocation(), .7);
    }
}
