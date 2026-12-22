package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.EdenTrunkCollision;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The synchronized garden remains visible to everyone. Only the caster gets the camera. */
public final class EdenScene {
    private static final Map<Integer, Scene> GARDENS = new HashMap<>();
    private static ClientLevel world;
    private static CameraType savedCamera;
    private static LocalPlayer cameraOwner;
    private static Scene cameraScene;

    private record Scene(ArcaneVisuals.EdenState cue, long start, List<EdenFlora.Roots> roots,
                         ThornWoodSpecies.Blend palette) {
        float age(float partial) { return world.getGameTime() - start + partial; }
    }

    private record Frame(Vec3 position, Vec3 focus, double fov) {
        Frame blend(Frame next, float weight) {
            return new Frame(position.lerp(next.position(), weight), focus.lerp(next.focus(), weight),
                    Mth.lerp(weight, fov, next.fov()));
        }
    }

    private EdenScene() {}

    static void register() {
        EdenTreeVoxels.preload();
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.EdenState.ID, (packet, context) -> {
            var client = context.client();
            selectWorld(client);
            if (world == null || !finite(packet.seedOrigin()) || !finite(packet.center()) || !finite(packet.facing())) return;
            var existing = GARDENS.get(packet.player());
            if (packet.age() < 0) {
                if (existing != null && existing.cue().sequence() == packet.sequence()) {
                    GARDENS.remove(packet.player());
                    EdenTrunkCollision.close(world, packet.player(), existing.start());
                }
            } else if (packet.age() < EdenGarden.DURATION && (existing == null || existing.cue().sequence() < packet.sequence())) {
                long start = world.getGameTime() - packet.age();
                GARDENS.put(packet.player(), new Scene(packet, start, new ArrayList<>(packet.roots()), packet.palette().resolve(world)));
                EdenTrunkCollision.open(world, packet.player(), packet.center(), start);
            } else if (existing != null && existing.cue().sequence() == packet.sequence()) {
                existing.roots().clear();
                existing.roots().addAll(packet.roots());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(EdenScene::tick);
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.lengthSqr());
    }

    private static void selectWorld(Minecraft client) {
        if (world == client.level) return;
        restore(client);
        if (world != null) EdenTrunkCollision.clear(world);
        EdenTreeVoxels.clear();
        GARDENS.clear();
        world = client.level;
    }

    private static void tick(Minecraft client) {
        selectWorld(client);
        if (world == null) return;
        GARDENS.values().removeIf(scene -> {
            if (scene.age(0) < EdenGarden.DURATION) return false;
            EdenTrunkCollision.close(world, scene.cue().player(), scene.start());
            return true;
        });
        var scene = ownScene(client, 0);
        if (scene == null || ChronostasisClient.cinematicActive() || ArcaneScene.delugeCameraActive()) {
            restore(client);
            return;
        }
        if (savedCamera != null && (cameraOwner != client.player || cameraScene != scene)) restore(client);
        if (savedCamera == null) {
            savedCamera = client.options.getCameraType();
            cameraOwner = client.player;
            cameraScene = scene;
        }
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private static void restore(Minecraft client) {
        if (savedCamera != null) client.options.setCameraType(savedCamera);
        savedCamera = null;
        cameraOwner = null;
        cameraScene = null;
    }

    private static Scene ownScene(Minecraft client, float partial) {
        if (world == null || client.level != world || client.player == null || !client.player.isAlive()
                || client.getCameraEntity() != client.player) return null;
        var scene = GARDENS.get(client.player.getId());
        return scene != null && scene.age(partial) >= 0 && scene.age(partial) < EdenGarden.INVOCATION ? scene : null;
    }

    static boolean visible() { return !GARDENS.isEmpty(); }

    static void render(PoseStack stack, Matrix4f projection, ArcaneMesh glow, ArcaneMesh body, Vec3 eye, float partial) {
        if (world == null || world != Minecraft.getInstance().level) return;
        for (var scene : GARDENS.values()) {
            if (scene.cue().center().distanceToSqr(eye) <= EdenGarden.VISUAL_RANGE * EdenGarden.VISUAL_RANGE) {
                float age = scene.age(partial);
                Vec3 center = scene.cue().center();
                EdenTreeVoxels.render(stack, projection, glow, center, age, scene.palette());
                EdenTreeView.render(glow, body, eye, scene.cue().seedOrigin(), center, age);
                EdenFloraView.render(stack, projection, glow, body, eye, center, scene.cue().sites(), scene.roots(),
                        age, world, scene.palette());
            }
        }
    }

    public static boolean cameraActive() {
        return savedCamera != null && ownScene(Minecraft.getInstance(), 0) != null;
    }

    public static CameraType returnCameraType(float partial) {
        var scene = ownScene(Minecraft.getInstance(), partial);
        return savedCamera != null && scene != null && scene.age(partial) >= EdenGarden.RETURN_CAMERA ? savedCamera : null;
    }

    public static ChronostasisCamera.Shot cameraShot(BlockGetter level, Entity viewer, float partial) {
        var client = Minecraft.getInstance();
        var scene = ownScene(client, partial);
        if (savedCamera == null || scene == null || viewer != client.player) return null;
        float age = scene.age(partial);
        Vec3 center = scene.cue().center();
        Vec3 forward = scene.cue().facing().multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < .01) forward = Vec3.directionFromRotation(0, client.player.getYRot());
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        float seedSettled = ease((age - 9) / 9);
        Vec3 seed = EdenTreeView.seedPosition(scene.cue().seedOrigin(), center, age);
        Vec3 seedFocus = seed.add(0, .19 + .24 * seedSettled, 0);
        var front = new Frame(seedFocus.add(forward.scale(2.8 - 1.3 * seedSettled))
                .add(side.scale(1.28 - .68 * seedSettled)).add(0, .76 - .18 * seedSettled, 0), seedFocus, 47);
        float orbit = ease((age - EdenGarden.SEED_PLANE_END) /
                (EdenGarden.GROWTH_PLANE_END - EdenGarden.SEED_PLANE_END));
        float rise = EdenTrunkCollision.growth(age);
        double angle = .58 - orbit * 1.21;
        Vec3 radial = forward.scale(Math.sin(angle)).add(side.scale(Math.cos(angle)));
        var tree = new Frame(center.add(radial.scale(3.5 + 98 * rise)).add(0, 1.2 + 35 * rise, 0),
                center.add(0, .58 + EdenTreeView.HEIGHT * .48 * rise, 0), 62);

        Frame frame;
        int plane;
        if (age < EdenGarden.SEED_PLANE_END) {
            frame = front;
            plane = 1;
        } else if (age < EdenGarden.GROWTH_PLANE_END) {
            frame = front.blend(tree, ease((age - EdenGarden.SEED_PLANE_END) / 8));
            plane = 2;
        } else {
            float descend = ease((age - EdenGarden.GROWTH_PLANE_END) / 11);
            var guardians = new Frame(center.add(radial.scale(68)).add(0, 28, 0),
                    center.add(0, 7.5, 0), 70);
            frame = tree.blend(guardians, descend);
            plane = 3;
        }
        Vec3 pos = frame.position();
        var hit = level.clip(new ClipContext(frame.focus(), pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        if (hit.getType() != HitResult.Type.MISS) {
            pos = hit.getLocation().subtract(pos.subtract(frame.focus()).normalize().scale(.24));
        }
        Vec3 look = frame.focus().subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        float weight = ease((age - EdenGarden.RETURN_CAMERA) / (EdenGarden.INVOCATION - EdenGarden.RETURN_CAMERA));
        return new ChronostasisCamera.Shot(pos, yaw, Mth.clamp(pitch, -89, 89), frame.fov(), plane, weight);
    }

    private static float ease(float t) { return ProceduralPlayerPose.inOutSine(t); }
}
