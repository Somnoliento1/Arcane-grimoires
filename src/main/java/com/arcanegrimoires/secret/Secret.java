package com.arcanegrimoires.secret;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.RealityRift;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * The ninth technique of each grimoire, which the Codex does not mention. The boss of the grimoire leaves its forbidden
 * page, the page teaches how to craft the relic, and the relic teaches the technique.
 */
public enum Secret {
    //               relic              radius  ticks  when it hits, for the server and for the camera of whoever is near
    ASH_FLAME       ("primal_ember",        12, 124, 88),
    CUTTING_GALE    ("sky_feather",         16, 158, 98, 104, 110, 116, 122, 128, 134),
    PRIMORDIAL_STONE("amber_heart",         10, 100, 36, 64),
    ABYSSAL_TIDES   ("trench_pearl",        10, 130, 34, 40, 46, 52, 58, 64, 70, 76, 98),
    CRIMSON_LIGHTNING("thunder_horn",        9, 80, 36, 42),
    THORNWOOD       ("devouring_seed",       9, 164, 58, 126),
    ETERNAL_WINTER  ("frost_tear",          12, 132, 40, 92),
    PHANTOM_STEEL   ("kingless_hilt",       16, 122, 38, 62, 76, 90),
    SHADOW_ECLIPSE  ("umbral_eye",           9, 112, 36, 56, 80),
    STELLAR_VOID    ("rift_heart",          46, RealityRift.DURATION),
    ETERNAL_CLOCK   ("stopped_gear",        14, 146, 20, 28, 36, 44, 52, 60, 68, 76, 84, 92, 100, 116),
    SOVEREIGN_GRAVITY("moon_shard",         14, 128, 70, 78);

    public static final int MANA = 100, COOLDOWN = 240 * 20;
    /** The bird of Ash Flame: when it leaves, when it turns upwards and how far it goes. */
    public static final int BIRD_LEAVES = 20, BIRD_CLIMBS = 60, BIRD_DIVES = 76;
    public static final double BIRD_REACH = 36, BIRD_SPAN = 7;
    /** The lance of Crimson Lightning leaves the hand. */
    public static final int LANCE_LEAVES = 33;
    public static final double LANCE_REACH = 64;

    private static final Secret[] ALL = values();

    public final String book = name().toLowerCase(java.util.Locale.ROOT);
    public final String relic;
    public final double radius;
    public final int ticks;
    private final int[] blows;

    Secret(String relic, double radius, int ticks, int... blows) {
        this.relic = relic;
        this.radius = radius;
        this.ticks = ticks;
        this.blows = blows;
    }

    public static Secret of(AbstractGrimoire book) { return book == null ? null : of(book.id); }

    public static Secret of(String book) {
        for (Secret secret : ALL) { if (secret.book.equals(book)) { return secret; } }
        return null;
    }

    public static Secret at(int index) { return ALL[Math.floorMod(index, ALL.length)]; }

    public int blows() { return blows.length; }
    public int blow(int index) { return blows[index]; }

    /** Which blow lands on this tick, or -1. */
    public int landing(int age) {
        for (int i = 0; i < blows.length; i++) { if (blows[i] == age) { return i; } }
        return -1;
    }

    public AbstractGrimoire grimoire() { return Grimoires.get(book); }
    public String page() { return "forbidden_page_" + book; }
    public ResourceLocation relicId() { return ArcaneGrimoires.id(relic); }
    public ResourceLocation pageId() { return ArcaneGrimoires.id(page()); }
    public int cooldown() { return this == STELLAR_VOID ? RealityRift.COOLDOWN : COOLDOWN; }
    /** Where whoever reads the page can find the relic: its boss. */
    public Component boss() { return Component.translatable("secret.arcane_grimoires." + book + ".boss"); }
    public Component title() { return this == STELLAR_VOID ? RealityRift.NAME : Component.translatable("secret.arcane_grimoires." + book); }

    /** Where the bird is, from its nest to the place where it falls. Both sides follow it, so what burns is what is seen. */
    public static Vec3 bird(double age, Vec3 nest, Vec3 target) {
        Vec3 way = target.subtract(nest).multiply(1, 0, 1), ahead = way.normalize();
        double length = way.length();
        if (age < BIRD_LEAVES) {
            double rise = Math.max(0, age) / BIRD_LEAVES;
            return nest.subtract(ahead.scale(3)).add(0, -2 + 7.5 * (1 - (1 - rise) * (1 - rise)), 0);
        }
        if (age < BIRD_CLIMBS) {
            double t = (age - BIRD_LEAVES) / (BIRD_CLIMBS - BIRD_LEAVES), run = t * t * (1.6 - .6 * t);
            double floor = nest.y + (target.y - nest.y) * run;
            return new Vec3(nest.x, floor + 2.6 + 2.9 * Math.pow(1 - t, 2), nest.z).add(ahead.scale(-3 + (length + 3) * run));
        }
        Vec3 low = target.add(0, 2.6, 0), high = target.add(0, 24, 0);
        if (age < BIRD_DIVES) {
            double t = (age - BIRD_CLIMBS) / (BIRD_DIVES - BIRD_CLIMBS);
            return low.lerp(high, 1 - (1 - t) * (1 - t)).add(ahead.scale(7 * Math.sin(Math.PI * t)));
        }
        double t = Math.min(1, (age - BIRD_DIVES) / (ASH_FLAME.blows[0] - BIRD_DIVES));
        return high.lerp(target.add(0, .5, 0), t * t);
    }
}
