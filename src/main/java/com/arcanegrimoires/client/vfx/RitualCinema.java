package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.ArcaneClient;
import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

import static com.arcanegrimoires.ritual.RitualSequence.*;

/** Only the chosen player's camera follows this entity. Spectators see the same books in world space. */
final class RitualCinema implements CinemaScript {
    private final GrimoireRitualEntity ritual;
    private int clock;

    private RitualCinema(GrimoireRitualEntity entity) { ritual = entity; }

    static RitualCinema update(RitualCinema current, Minecraft client, int tick) {
        var player = client.player;
        if (!ArcaneClient.binding() || player == null || !player.isAlive() || player.isSpectator()) return null;
        if (current == null || current.ritual.isRemoved() || current.caster() != player.getId()) {
            var nearby = client.level.getEntitiesOfClass(GrimoireRitualEntity.class,
                    player.getBoundingBox().inflate(4), e -> e.ownerId() == player.getId() && e.first() != null);
            if (nearby.isEmpty()) return null;
            current = new RitualCinema(nearby.getFirst());
        }
        current.clock = tick;
        return current;
    }

    @Override public int caster() { return ritual.ownerId(); }
    @Override public float age(float now) { return ritual.age(now - clock); }
    @Override public int cameraEntry() { return 18; }
    @Override public int cameraReturn() { return cameraEnd() - RETURN; }
    @Override public int cameraEnd() { return ritual.duration(); }

    private record Frame(Vec3 eye, Vec3 target, double fov) {
        Frame blend(Frame next, float t) {
            return new Frame(eye.lerp(next.eye, t), target.lerp(next.target, t), Mth.lerp(t, fov, next.fov));
        }
    }

    private Frame portrait(boolean extra, float t) {
        Vec3 front = ritual.front(), side = new Vec3(-front.z, 0, front.x);
        Vec3 book = delivery(front, extra, t);
        float sweep = ease(t, FLIGHT - 7, 39);
        float wide = ease(t, DELIVERED - 28, 28);
        double angle = (.16 + 1.48 * sweep) * (extra ? -1 : 1);
        Vec3 offset = front.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
        Vec3 eye = book.add(offset.scale(2.75 - .35 * sweep + 1.95 * wide)).add(0,.13 + .48 * sweep + .7 * wide,0);
        return new Frame(eye, book.lerp(new Vec3(0, 2, 0), wide), 44 + 12 * sweep + 10 * wide);
    }

    @Override public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        Vec3 center = ritual.position(), front = ritual.front();
        double turn = -Math.PI * (1 - ease(age, 0, REVEAL));
        Vec3 radial = front.scale(Math.cos(turn)).add(-front.z * Math.sin(turn), 0, front.x * Math.sin(turn));
        double lift = Math.sin(Math.PI * ease(age, 0, REVEAL));
        Frame orbit = new Frame(radial.scale(7.75 + lift).add(0, 4.6 + lift * 2.8, 0), new Vec3(0,1.14,0), 69);
        Frame view = orbit.blend(portrait(false, age - REVEAL), ease(age, 102, 18));
        if (ritual.second() != null && age >= SURPRISE) {
            // Curve around the front of the seal rather than crossing the player's body.
            float pan = ease(age, SURPRISE, SECOND_REVEAL - SURPRISE);
            view = view.blend(portrait(true, age - SECOND_REVEAL), pan);
            double arc = Math.sin(Math.PI * pan);
            view = new Frame(view.eye.add(front.scale(2.4 * arc)).add(0, 1.1 * arc, 0), view.target, view.fov);
        }
        return SpellCinema.look(world, player, center.add(0,1.55,0), center.add(view.eye),
                center.add(view.target), view.fov, 1);
    }

    void overlay(GuiGraphics g, float age) {
        boolean extra = ritual.second() != null && age >= SURPRISE;
        float t = age - (extra ? SECOND_REVEAL : REVEAL);
        var book = extra ? ritual.second() : ritual.first();
        if (extra) {
            float flash = ease(age, SURPRISE, 3) * (1 - ease(age, SURPRISE + 3, 10));
            if (flash > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int)(flash*194)<<24 | 0xFFEDA4);
        }
        float visible = ease(t, extra ? SURPRISE - SECOND_REVEAL : IGNITE, extra ? 2 : 7) * (1 - ease(t, DELIVERED - 17, 12));
        if (visible < .04F || book == null) return;
        var font = Minecraft.getInstance().font;
        int x = g.guiWidth()/2, y = (int)(g.guiHeight()*.82), alpha = (int)(visible*255)<<24;
        var rarity = Component.translatable("gui.arcane_grimoires.rarity." + book.rarity.name().toLowerCase(Locale.ROOT));
        if (extra) g.drawCenteredString(font, Component.translatable("gui.arcane_grimoires.ritual.surprise"), x,
                (int)(g.guiHeight()*.14), alpha | 0xFFDF8B);
        if (t < IGNITE) return; // the gem says it first
        int ink = (int)(255 * visible * ease(t, IGNITE, 7)) << 24;
        if ((ink >>> 24) < 5) return;
        g.drawCenteredString(font, book.title(), x, y-10, ink | 0xFFFFFF);
        g.drawCenteredString(font, rarity, x, y+1, ink | book.rarity.color);
    }
}
