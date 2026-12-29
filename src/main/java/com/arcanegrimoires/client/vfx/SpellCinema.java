package com.arcanegrimoires.client.vfx;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class SpellCinema {
    private static CameraType previous;
    private static LocalPlayer owner;
    private static CinemaScript scene;
    private static float lastAge;

    private SpellCinema() {
    }

    static SoundEvent custom(String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", path);
        return Minecraft.getInstance().getSoundManager().getSoundEvent(id) == null ? null : SoundEvent.createVariableRangeEvent(id);
    }

    static SoundInstance theme(String path) {
        SoundEvent event = custom(path);
        if (event == null) {
            return null;
        } else {
            SimpleSoundInstance instance = SimpleSoundInstance.forUI(event, 1.0F, 1.0F);
            Minecraft.getInstance().getSoundManager().play(instance);
            return instance;
        }
    }

    static void stop(SoundInstance instance) {
        if (instance != null) {
            Minecraft.getInstance().getSoundManager().stop(instance);
        }
    }

    static void update(Minecraft client, CinemaScript script, float age) {
        if (script != null && client.player != null && client.player.isAlive() && client.getCameraEntity() == client.player) {
            if (previous != null && (owner != client.player || scene != script)) {
                restore(client);
            }

            if (previous == null) {
                previous = client.options.getCameraType();
                owner = client.player;
                scene = script;
                lastAge = -1.0F;
            }

            if (client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }

            if (age > lastAge) {
                script.cues(client.player, lastAge, age);
                lastAge = age;
            }
        } else {
            restore(client);
        }
    }

    static void restore(Minecraft client) {
        if (previous != null) {
            client.options.setCameraType(previous);
        }

        previous = null;
        owner = null;
        scene = null;
        lastAge = -1.0F;
    }

    static CameraType previousType() {
        return previous;
    }

    static boolean running() {
        return previous != null;
    }

    static boolean returning(CinemaScript script, float age) {
        return age < script.cameraEntry() || age >= script.cameraReturn() && age < script.cameraEnd();
    }

    static float weight(CinemaScript script, float age) {
        if (age < script.cameraEntry()) return 1 - ProceduralPlayerPose.inOutSine(age / script.cameraEntry());
        return ProceduralPlayerPose.inOutSine((age - script.cameraReturn()) / (script.cameraEnd() - script.cameraReturn()));
    }

    static ChronostasisCamera.Shot compose(CinemaScript script, LocalPlayer player, BlockGetter world, float partial, float age) {
        if (!(age < 0.0F) && !(age >= script.cameraEnd())) {
            ChronostasisCamera.Shot shot = script.frame(player, world, partial, age);
            return shot == null ? null : new ChronostasisCamera.Shot(shot.position(), shot.yaw(), shot.pitch(), shot.fov(), shot.plane(), weight(script, age));
        } else {
            return null;
        }
    }

    static void bars(GuiGraphics graphics, CinemaScript script, float age) {
        float amount = Math.min(ProceduralPlayerPose.outCubic(age / 8.0F), 1.0F - weight(script, age));
        if (!(amount <= 0.0F)) {
            int height = Math.round(graphics.guiHeight() * 0.115F * amount);
            graphics.fill(0, 0, graphics.guiWidth(), height, -16777216);
            graphics.fill(0, graphics.guiHeight() - height, graphics.guiWidth(), graphics.guiHeight(), -16777216);
        }
    }

    static ChronostasisCamera.Shot look(BlockGetter world, LocalPlayer player, Vec3 anchor, Vec3 location, Vec3 target, double fov, int plane) {
        location = clip(world, player, anchor, location);
        Vec3 look = target.subtract(location);
        if (look.lengthSqr() < 0.01) {
            look = player.getForward();
        }

        float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float)(-Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        return new ChronostasisCamera.Shot(location, yaw, Math.max(-89.0F, Math.min(89.0F, pitch)), fov, plane, 0.0F);
    }

    static Vec3 clip(BlockGetter world, LocalPlayer player, Vec3 anchor, Vec3 destination) {
        BlockHitResult hit = world.clip(new ClipContext(anchor, destination, Block.COLLIDER, Fluid.NONE, player));
        if (hit.getType() == Type.MISS) {
            return destination;
        } else {
            Vec3 direction = destination.subtract(anchor).normalize();
            Vec3 safe = hit.getLocation().subtract(direction.scale(0.25));
            return safe.distanceToSqr(anchor) < 0.12 ? anchor : safe;
        }
    }
}
