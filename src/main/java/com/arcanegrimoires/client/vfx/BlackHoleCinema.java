package com.arcanegrimoires.client.vfx;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

final class BlackHoleCinema {
    private BlackHoleCinema() {
    }

    static void cues(LocalPlayer player, float from, float to) {
        if (crossed(from, to, 0.0F)) {
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0F, 0.5F);
            player.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.55F);
        }

        if (crossed(from, to, 42.0F)) {
            player.playNotifySound(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.55F, 1.6F);
        }

        if (crossed(from, to, 56.0F)) {
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2F, 0.6F);
        }

        if (crossed(from, to, 68.0F)) {
            player.playNotifySound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 0.9F, 0.5F);
        }
    }

    static boolean crossed(float from, float to, float mark) {
        return from < mark && to >= mark && to - mark < 3.0F;
    }

    static ChronostasisCamera.Shot frame(BlackHoleView view, LocalPlayer player, BlockGetter world, float partial, float age) {
        Vec3 feet = player.getPosition(partial);
        Vec3 forward = view.center().subtract(feet).multiply(1.0, 0.0, 1.0);
        forward = forward.lengthSqr() < 0.001 ? player.getForward().multiply(1.0, 0.0, 1.0).normalize() : forward.normalize();
        Vec3 side = new Vec3(forward.z, 0.0, -forward.x);
        Vec3 anchor = feet.add(0.0, 1.5, 0.0);
        if (age < 40.0F) {
            float p = ProceduralPlayerPose.inOutSine(age / 40.0F);
            Vec3 location = feet.add(forward.scale(3.4 + 3.6 * p)).add(side.scale(0.55 - 0.3 * p)).add(0.0, 0.75 + 0.35 * p, 0.0);
            return SpellCinema.look(world, player, anchor, location, feet.add(0.0, 1.65 + 2.1 * p, 0.0), 52.0F + 16.0F * p, 1);
        } else if (age < 68.0F) {
            float p = ProceduralPlayerPose.inOutSine((age - 40.0F) / 28.0F);
            double angle = Math.PI * p;
            Vec3 radial = forward.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
            Vec3 location = feet.add(radial.scale(7.0 - 2.3 * p)).add(side.scale(1.15 * p)).add(0.0, 1.1 + 1.5 * p, 0.0);
            float look = ProceduralPlayerPose.inOutSine((age - 50.0F) / 12.0F);
            return SpellCinema.look(world, player, anchor, location, feet.add(0.0, 3.75, 0.0).lerp(view.center(), look), 68.0F + 2.0F * p, 2);
        } else {
            float p = ProceduralPlayerPose.inOutSine((age - 68.0F) / 38.0F);
            Vec3 location = feet.subtract(forward.scale(4.7 - 1.2 * p)).add(side.scale(1.15)).add(0.0, 2.6 - 0.35 * p, 0.0);
            return SpellCinema.look(world, player, anchor, location, view.center(), 70.0F - 4.0F * p, 3);
        }
    }
}
