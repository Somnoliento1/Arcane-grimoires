package com.arcanegrimoires.book;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import java.util.List;

public abstract class AbstractGrimoire {
    public final String id;
    public final String name;
    public final Rarity rarity;
    public final int color;
    public final ParticleOptions particle;
    public final ResourceLocation texture;
    public final List<Spell> spells;

    protected AbstractGrimoire(String id, String name, Rarity rarity, int color,
                               ParticleOptions particle, Spell... spells) {
        if (spells.length != Spell.REQUIRED_LEVELS.length) {
            throw new IllegalArgumentException("Each grimoire needs eight spell slots: " + id);
        }
        this.id = id;
        this.name = name;
        this.rarity = rarity;
        this.color = color;
        this.particle = particle;
        this.texture = ArcaneGrimoires.id("textures/book/" + id + ".png");
        this.spells = List.of(spells);
    }

    protected static Spell spell(String name, int mana, int cooldown, java.util.function.Consumer<com.arcanegrimoires.magic.Cast> cast) {
        return new Spell(name, mana, cooldown, cast);
    }

    public net.minecraft.network.chat.Component title() {
        return net.minecraft.network.chat.Component.translatable("book.arcane_grimoires." + id);
    }

    public net.minecraft.network.chat.Component technique(int slot) {
        return net.minecraft.network.chat.Component.translatable("spell.arcane_grimoires." + id + "." + slot + ".name");
    }
}
