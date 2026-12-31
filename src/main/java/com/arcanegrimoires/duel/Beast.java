package com.arcanegrimoires.duel;

import java.util.Locale;
import net.minecraft.world.BossEvent.BossBarColor;

/** One creature for each grimoire that had no boss of its own. The rarer the grimoire, the harder its beast. */
public enum Beast {
    SALAMANDER(Guardian.IGNAR, Tier.COMMON, 0xFF9A4A, BossBarColor.YELLOW, 1.55F, 3.2F, 2, 1.1F, 2.6F, .17),
    ROC(Guardian.CEFIRA, Tier.COMMON, 0x9CF2DC, BossBarColor.GREEN, 1.4F, 2.6F, 3.4F, 2.6F, 1.8F, .22),
    TITAN(Guardian.TECTUS, Tier.COMMON, 0xF0B860, BossBarColor.YELLOW, 2.2F, 2.8F, 4.6F, 3.4F, 1.6F, .11),
    LEVIATHAN(Guardian.NEREA, Tier.RARE, 0x6FD8F2, BossBarColor.BLUE, 1.9F, 2.6F, 5.4F, 4.3F, 2.2F, .15),
    BEHEMOTH(Guardian.VOLKAR, Tier.RARE, 0xFF6B7E, BossBarColor.RED, 2, 3.6F, 3.8F, 2.2F, 3.2F, .15),
    HYDRA(Guardian.SYLVARA, Tier.RARE, 0xB6F06A, BossBarColor.GREEN, 1.7F, 3.4F, 4.8F, 3.6F, 2, .06),
    DRAGON(Guardian.HIELA, Tier.EPIC, 0xA8E4FF, BossBarColor.BLUE, 2.1F, 3.8F, 3.8F, 3, 4.4F, .18),
    WOLF(Guardian.UMBRA, Tier.EPIC, 0xC79BFF, BossBarColor.PURPLE, 2, 2.8F, 3.4F, 2.4F, 2.8F, .27),
    SPHINX(Guardian.EON, Tier.LEGENDARY, 0xFFDF8A, BossBarColor.YELLOW, 2, 3.4F, 4.4F, 3.7F, 2.2F, .16),
    SOVEREIGN(Guardian.MAGNA, Tier.LEGENDARY, 0xE59BFF, BossBarColor.PINK, 1.5F, 3, 5.8F, 3.8F, 1.6F, .16);

    /**
     * The rarity of the grimoire decides how hard the fight is.
     *
     * @param power what its blows are multiplied by
     * @param guard no blow takes more than this share of its health
     * @param rest  ticks between two of its moves
     */
    public enum Tier {
        COMMON(350, 4, .75F, .09F, 30, 1, 150), RARE(550, 6, .95F, .07F, 22, 2, 300),
        EPIC(800, 8, 1.15F, .055F, 16, 3, 500), LEGENDARY(1000, 10, 1.35F, .05F, 12, 4, 800);

        public final int health, armor, rest, phases, experience;
        public final float power, guard;

        Tier(int health, int armor, float power, float guard, int rest, int phases, int experience) {
            this.health = health;
            this.armor = armor;
            this.power = power;
            this.guard = guard;
            this.rest = rest;
            this.phases = phases;
            this.experience = experience;
        }
    }

    public final Guardian style;
    public final Tier tier;
    public final int color;
    public final BossBarColor bar;
    /** How big its model is drawn, and the body that can be hit. */
    public final float scale, width, height;
    /** Where its mouth, or its hand, is: above its feet and ahead of them. */
    final float mouth, reach;
    /** Blocks for each tick when it walks. */
    final double speed;
    public final String id = name().toLowerCase(Locale.ROOT);

    Beast(Guardian style, Tier tier, int color, BossBarColor bar, float scale, float width, float height, float mouth, float reach, double speed) {
        this.style = style;
        this.tier = tier;
        this.color = color;
        this.bar = bar;
        this.scale = scale;
        this.width = width;
        this.height = height;
        this.mouth = mouth;
        this.reach = reach;
        this.speed = speed;
    }

    /** The share of its health at which a phase ends. */
    float ends(int phase) { return (tier.phases - phase) / (float) tier.phases; }
}