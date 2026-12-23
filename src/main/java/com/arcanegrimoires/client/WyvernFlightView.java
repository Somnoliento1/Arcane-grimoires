package com.arcanegrimoires.client;

import com.arcanegrimoires.experimental.WyvernEntity;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

public final class WyvernFlightView {
    private static Airflow sound;

    private WyvernFlightView() {}

    private static WyvernEntity mount(Minecraft client) {
        if (!client.options.getCameraType().isFirstPerson() || client.player == null
                || client.getCameraEntity() != client.player || !client.player.isAlive()) return null;
        return client.player.getVehicle() instanceof WyvernEntity w && w.isAlive() ? w : null;
    }

    private static float pressure(WyvernEntity w, float partial) {
        return w.visualAir(partial) * Mth.clamp(((float) w.visualWind().length() - .15F) * .84F, 0F, 1F);
    }

    static void tick(Minecraft client) {
        var w = mount(client);
        if (sound != null && (sound.wyvern != w || sound.isStopped())) {
            client.getSoundManager().stop(sound);
            sound = null;
        }
        if (sound == null && w != null && pressure(w, 1) > .07F) {
            sound = new Airflow(w);
            client.getSoundManager().play(sound);
        }
    }

    private static final class Airflow extends AbstractTickableSoundInstance {
        private final WyvernEntity wyvern;
        Airflow(WyvernEntity wyvern) {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, RandomSource.create());
            this.wyvern = wyvern;
            relative = true;
            attenuation = Attenuation.NONE;
            looping = true;
            delay = 0;
            volume = .015F;
            pitch = .79F;
        }

        @Override public void tick() {
            if (mount(Minecraft.getInstance()) != wyvern || wyvern.isRemoved()) {
                stop();
                return;
            }
            float intensity = pressure(wyvern, 1);
            volume = Mth.lerp(.16F, volume, .42F * intensity * intensity);
            pitch = .76F + .32F * intensity + .17F * wyvern.visualDive(1);
            if (intensity < .01F && volume < .003F) stop();
        }
    }

    // Short wisps stream past the rim. Keep the centre clear for aiming the breath.
    static void wind(GuiGraphics graphics, Minecraft client, float partial) {
        var w = mount(client);
        if (w == null) return;
        float strength = pressure(w, partial);
        if (strength < .22F) return;
        float time = w.tickCount + partial;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(width * .5F, height * .5F, 0);
        for (int i = 0; i < 22; i++) {
            float angle = i * 2.399963F + .06F * Mth.sin(.065F * time + i);
            float edge = .5F / Math.max(Math.abs(Mth.cos(angle)) / width, Math.abs(Mth.sin(angle)) / height);
            float progress = Mth.frac(time * (.046F + i % 5 * .006F) + i * .618034F);
            float alpha = Mth.sin(progress * Mth.PI) * strength * strength;
            int start = (int) (edge * (.69F + .33F * progress));
            int length = (int) (edge * (.025F + .112F * strength) * (.4F + progress));
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotation(angle));
            graphics.fill(start, 0, start + length, 1, ((int) (alpha * 54) << 24) | 0xD7EFFF);
            pose.popPose();
        }
        pose.popPose();
    }

    public static float beat(WyvernEntity w, float partial) {
        float phase = (w.tickCount + partial) * (Mth.TWO_PI / 24F);
        float intensity = (1F - w.visualGlide(partial)) * (1F - w.visualDive(partial));
        return Mth.sin(phase - .18F * Mth.cos(phase)) * intensity * (.58F + .42F * w.visualClimb(partial));
    }

    public static float buffeting(WyvernEntity w, float partial) {
        float t = w.tickCount + partial;
        return pressure(w, partial) * (.22F + .78F * w.visualRush(partial))
                * (.55F * Mth.sin(t * .74F) + .45F * Mth.sin(t * 1.32F));
    }
}
