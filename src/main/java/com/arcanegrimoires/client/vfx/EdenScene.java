package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.EdenHarvest;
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
import net.minecraft.client.renderer.MultiBufferSource;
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

    /** The first cue says where it is; what grows afterwards arrives with the next ones. */
    private static final class Scene {
        final ArcaneVisuals.EdenState cue;
        final long start;
        final ThornWoodSpecies.Blend palette;
        final List<EdenFlora.Roots> roots = new ArrayList<>();
        EdenFlora.Bounty bounty;
        EdenHarvestView harvest;

        Scene(ArcaneVisuals.EdenState cue) {
            this.cue = cue;
            start = world.getGameTime() - cue.age();
            palette = cue.palette().resolve(world);
            EdenTrunkCollision.open(world, cue.player(), cue.center(), start);
            update(cue);
        }

        void update(ArcaneVisuals.EdenState next) {
            roots.clear();
            roots.addAll(next.roots());
            bounty = next.bounty();
            if (bounty.harvest() != null && harvest == null) {
                harvest = new EdenHarvestView(world, cue.center(), bounty.harvest());
                float late = next.age() - bounty.harvest().start();
                if (world.getEntity(cue.player()) instanceof net.minecraft.client.player.AbstractClientPlayer caster && late < SpellPose.EDEN_HARVEST.length()) {
                    SpellPose.EDEN_HARVEST.play(caster, late);
                }
            }
            if (bounty.wither() >= 0) EdenTrunkCollision.close(world, cue.player(), start);
        }

        ArcaneVisuals.EdenState cue() { return cue; }
        float age(float partial) { return world.getGameTime() - start + partial; }
        /** Ticks since it began to dry, or less than 0. */
        float withering(float partial) { return bounty.wither() < 0 ? -1 : Math.max(0, age(partial) - bounty.wither()); }

        /** Whether the harvest is being shown from outside to the caster. */
        boolean reaping(float partial) {
            return harvest != null && harvest.plan.scene() && age(partial) < harvest.plan.over() + EdenHarvest.FAREWELL;
        }
        boolean filming(float partial) { return age(partial) >= 0 && age(partial) < EdenGarden.INVOCATION || reaping(partial); }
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
                    EdenTrunkCollision.close(world, packet.player(), existing.start);
                }
            } else if (existing == null || existing.cue().sequence() < packet.sequence()) {
                if (existing != null) EdenTrunkCollision.close(world, packet.player(), existing.start);
                GARDENS.put(packet.player(), new Scene(packet));
            } else if (existing.cue().sequence() == packet.sequence()) {
                existing.update(packet);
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
            // The server says when it is over. This is only for a message that never came.
            if (scene.age(0) < EdenGarden.LONGEST + EdenGarden.LITTER + 20) return false;
            EdenTrunkCollision.close(world, scene.cue().player(), scene.start);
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
        return scene != null && scene.filming(partial) ? scene : null;
    }

    static boolean visible() { return !GARDENS.isEmpty(); }

    static void render(PoseStack stack, MultiBufferSource buffers, Matrix4f projection, ArcaneMesh glow, ArcaneMesh body, Vec3 eye, float partial) {
        if (world == null || world != Minecraft.getInstance().level) return;
        for (var scene : GARDENS.values()) {
            if (scene.cue().center().distanceToSqr(eye) <= EdenGarden.VISUAL_RANGE * EdenGarden.VISUAL_RANGE) {
                float age = scene.age(partial), withering = scene.withering(partial);
                // The rest of the garden gives what it has left to the harvest.
                float yielding = scene.harvest == null ? withering : (age - scene.harvest.plan.start()) * 1.7F;
                Vec3 center = scene.cue().center();
                EdenTreeVoxels.render(stack, projection, glow, center, age, withering, scene.palette);
                EdenTreeView.render(glow, body, eye, scene.cue().seedOrigin(), center, age, withering, scene.bounty.radius());
                EdenFloraView.render(stack, projection, glow, body, eye, center, scene.cue().sites(), scene.roots,
                        age, yielding, world, scene.palette);
                var brush = new EdenBrush(stack, buffers, world, eye);
                EdenFruits.render(brush, glow, center, scene.bounty.fruits(), scene.harvest == null ? null : scene.harvest.plan, age);
                if (scene.harvest != null) scene.harvest.render(brush, glow, age, partial, scene.palette);
                if (withering >= 0) EdenFruits.litter(brush, center, withering, scene.palette);
                brush.finish();
            }
        }
    }

    public static boolean cameraActive() {
        return savedCamera != null && ownScene(Minecraft.getInstance(), 0) != null;
    }

    public static CameraType returnCameraType(float partial) {
        var scene = ownScene(Minecraft.getInstance(), partial);
        return savedCamera != null && scene != null && (scene.reaping(partial)
                ? scene.age(partial) >= scene.harvest.plan.over() + EdenHarvest.FAREWELL - EdenHarvestView.HOME : scene.age(partial) >= EdenGarden.RETURN_CAMERA) ? savedCamera : null;
    }

    public static ChronostasisCamera.Shot cameraShot(BlockGetter level, Entity viewer, float partial) {
        var client = Minecraft.getInstance();
        var scene = ownScene(client, partial);
        if (savedCamera == null || scene == null || viewer != client.player) return null;
        if (scene.reaping(partial)) return scene.harvest.shot(level, client.player, scene.age(partial), partial);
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
        float weight = ease((age - EdenGarden.RETURN_CAMERA) / (EdenGarden.INVOCATION - EdenGarden.RETURN_CAMERA));
        return shot(level, viewer, frame.position(), frame.focus(), frame.fov(), plane, weight);
    }

    /** Looks at something from somewhere, or from as near as the walls allow. */
    static ChronostasisCamera.Shot shot(BlockGetter level, Entity viewer, Vec3 pos, Vec3 focus, double fov, int plane, float weight) {
        var hit = level.clip(new ClipContext(focus, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        if (hit.getType() != HitResult.Type.MISS) {
            pos = hit.getLocation().subtract(pos.subtract(focus).normalize().scale(.24));
        }
        Vec3 look = focus.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        return new ChronostasisCamera.Shot(pos, yaw, Mth.clamp(pitch, -89, 89), fov, plane, weight);
    }

    private static float ease(float t) { return ProceduralPlayerPose.inOutSine(t); }
}
