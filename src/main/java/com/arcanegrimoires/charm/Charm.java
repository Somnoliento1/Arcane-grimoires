package com.arcanegrimoires.charm;

import com.arcanegrimoires.data.Progression;

/** Every ring and amulet with its numbers. What someone wears travels as a mask with one bit for each. */
public enum Charm {
    SPRING("spring_ring", false), HASTE("haste_ring", false), THRIFT("thrift_ring", false),
    REAPER("reaper_ring", false), RESONANCE("resonance_ring", false),
    RESERVE("reserve_amulet", true), IMPETUS("impetus_amulet", true), AEGIS("aegis_amulet", true);

    public static final float SPRING_REGEN = .25F, HASTE_CUT = .12F, THRIFT_CUT = .10F;
    public static final int REAPER_MANA = 8;
    public static final float RESONANCE_POWER = .50F;
    public static final int RESONANCE_TICKS = 80;
    public static final int RESERVE_MANA = 40;
    public static final float IMPETUS_POWER = .20F, IMPETUS_COST = .15F;
    public static final float AEGIS_SHARE = .25F, AEGIS_MANA_PER_DAMAGE = 2;

    public final String id;
    public final boolean amulet;

    Charm(String id, boolean amulet) {
        this.id = id;
        this.amulet = amulet;
    }

    public int bit() { return 1 << ordinal(); }
    public boolean in(int mask) { return (mask & bit()) != 0; }

    public static int maxMana(int mask) { return Progression.MAX_MANA + (RESERVE.in(mask) ? RESERVE_MANA : 0); }

    /** Never above the base reserve, so that no technique becomes impossible to cast. */
    public static int cost(int mask, int mana) {
        float share = 1 - (THRIFT.in(mask) ? THRIFT_CUT : 0) + (IMPETUS.in(mask) ? IMPETUS_COST : 0);
        return mana <= 0 ? mana : Math.clamp(Math.round(mana * share), 1, Math.max(mana, Progression.MAX_MANA));
    }

    public static int cooldown(int mask, int ticks) {
        return ticks > 0 && HASTE.in(mask) ? Math.max(1, Math.round(ticks * (1 - HASTE_CUT))) : ticks;
    }

    public static float regeneration(int mask) { return SPRING.in(mask) ? 1 + SPRING_REGEN : 1; }
    public static float power(int mask) { return IMPETUS.in(mask) ? 1 + IMPETUS_POWER : 1; }

    /** How much of a hit the amulet takes, limited by the mana left to pay for it. */
    public static float shielded(int mask, float damage, int mana) {
        return AEGIS.in(mask) && damage > 0 ? Math.min(damage * AEGIS_SHARE, mana / AEGIS_MANA_PER_DAMAGE) : 0;
    }

    public static int shieldCost(float shielded) { return (int) Math.ceil(shielded * AEGIS_MANA_PER_DAMAGE); }
}
