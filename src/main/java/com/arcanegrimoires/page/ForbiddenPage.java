package com.arcanegrimoires.page;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Spell;
import net.minecraft.network.chat.Component;

/** One page for each grimoire: the technique it rewrites, the kills that master it and the health it charges. */
public enum ForbiddenPage {
    ASH_FLAME("ash_flame", 0, 40, 2), CUTTING_GALE("cutting_gale", 0, 40, 2), PRIMORDIAL_STONE("primordial_stone", 6, 20, 6),
    ABYSSAL_TIDES("abyssal_tides", 0, 40, 2), CRIMSON_LIGHTNING("crimson_lightning", 6, 20, 6), THORNWOOD("thornwood", 0, 40, 2),
    ETERNAL_WINTER("eternal_winter", 0, 40, 2), PHANTOM_STEEL("phantom_steel", 3, 25, 4), SHADOW_ECLIPSE("shadow_eclipse", 6, 20, 6),
    STELLAR_VOID("stellar_void", 4, 25, 4), ETERNAL_CLOCK("eternal_clock", 0, 40, 2), SOVEREIGN_GRAVITY("sovereign_gravity", 6, 20, 6);

    /** A boss is worth several ordinary enemies, and so is a second sealed page read during the trial. */
    public static final int BOSS_FEATS = 5, SPARE_PAGE_FEATS = 10;
    public static final float BOSS_HEALTH = 100;

    public final String book;
    public final int slot, feats;
    /** In health points: two are one heart. */
    public final int life;

    ForbiddenPage(String book, int slot, int feats, int life) {
        this.book = book;
        this.slot = slot;
        this.feats = feats;
        this.life = life;
    }

    public static ForbiddenPage of(AbstractGrimoire book) {
        if (book != null) { for (ForbiddenPage page : values()) { if (page.book.equals(book.id)) { return page; } } }
        return null;
    }

    public static ForbiddenPage of(AbstractGrimoire book, int slot) {
        ForbiddenPage page = of(book);
        return page != null && page.slot == slot && slot < Spell.REQUIRED_LEVELS.length ? page : null;
    }

    public static int worth(float maxHealth) { return maxHealth >= BOSS_HEALTH ? BOSS_FEATS : 1; }

    /** The price never kills: whoever cannot pay it and stay alive cannot cast. */
    public boolean affordable(float health) { return health > life; }

    public Component title() { return Component.translatable("page.arcane_grimoires." + book); }
    public Component description() { return Component.translatable("page.arcane_grimoires." + book + ".effect"); }
}
