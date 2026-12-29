package com.arcanegrimoires.duel;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The guardian that waits inside each grimoire, except for Phantom Steel, which has Saber.
 * The numbers of every duel are here; what each guardian does is in {@link GuardianMoves}.
 */
public enum Guardian {
    //      grimoire              altar                      health armor speed reach  floats bar                   relic: damage speed  recharge (s)
    IGNAR("ash_flame",          Blocks.CAMPFIRE,            520, 12, .31, 2.6, false, BossBarColor.RED,    5, -2.6F, 50),
    CEFIRA("cutting_gale",      Blocks.BELL,                430,  8, .36, 4.0, true,  BossBarColor.GREEN,  3, -2.0F, 25),
    TECTUS("primordial_stone",  Blocks.STONECUTTER,         560, 16, .25, 2.8, false, BossBarColor.YELLOW, 7, -3.0F, 45),
    NEREA("abyssal_tides",      Blocks.WATER_CAULDRON,      480, 10, .29, 7.0, false, BossBarColor.BLUE,   4, -2.4F, 45),
    VOLKAR("crimson_lightning", Blocks.LIGHTNING_ROD,       460, 10, .34, 5.0, false, BossBarColor.RED,    4, -2.3F, 45),
    SYLVARA("thornwood",        Blocks.COMPOSTER,           480, 10, .28, 8.0, false, BossBarColor.GREEN,  3, -2.2F, 45),
    HIELA("eternal_winter",     Blocks.BLUE_ICE,            490, 10, .28, 7.0, true,  BossBarColor.WHITE,  4, -2.4F, 45),
    UMBRA("shadow_eclipse",     Blocks.DAYLIGHT_DETECTOR,   450,  8, .35, 3.0, true,  BossBarColor.PURPLE, 5, -2.5F, 35),
    ASTRAEL("stellar_void",     Blocks.ENDER_CHEST,         460,  8, .30, 9.0, true,  BossBarColor.PURPLE, 3, -2.2F, 60),
    EON("eternal_clock",        Blocks.REPEATER,            480, 10, .30, 5.0, true,  BossBarColor.YELLOW, 3, -2.0F, 60),
    MAGNA("sovereign_gravity",  Blocks.ANVIL,               520, 12, .28, 5.0, true,  BossBarColor.PINK,   7, -3.0F, 50);

    public final String id = name().toLowerCase(Locale.ROOT);
    public final String book;
    public final Block altar;
    public final int health, armor, relicDamage, recharge;
    public final double speed;
    /** The distance it likes to keep. */
    public final double reach;
    public final boolean floats;
    public final BossBarColor bar;
    public final float relicSpeed;

    Guardian(String book, Block altar, int health, int armor, double speed, double reach, boolean floats, BossBarColor bar,
             int relicDamage, float relicSpeed, int recharge) {
        this.book = book;
        this.altar = altar;
        this.health = health;
        this.armor = armor;
        this.speed = speed;
        this.reach = reach;
        this.floats = floats;
        this.bar = bar;
        this.relicDamage = relicDamage;
        this.relicSpeed = relicSpeed;
        this.recharge = recharge;
    }

    private static final Guardian[] ALL = values();

    public static Guardian at(int index) { return ALL[Math.floorMod(index, ALL.length)]; }

    public static Guardian of(AbstractGrimoire book) {
        if (book != null) { for (Guardian guardian : ALL) { if (guardian.book.equals(book.id)) { return guardian; } } }
        return null;
    }

    public AbstractGrimoire grimoire() { return Grimoires.get(book); }
    public int color() { return grimoire().color; }
    public String relic() { return "relic_" + id; }
    /** Only the name, and the name with its title. */
    public Component shortName() { return Component.translatable("guardian.arcane_grimoires." + id + ".name"); }
    public Component title() { return Component.translatable("guardian.arcane_grimoires." + id); }
}
