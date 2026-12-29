package com.arcanegrimoires.data;

import com.arcanegrimoires.book.Spell;

/** Eight three-bit technique indices followed by the active set bit and eight empty flags. Never stores cooldowns. */
public record SpellSets(long packed) {
    public static final int WIDTH = 4;
    private static final int ACTIVE = 1 << 24;
    public static final SpellSets DEFAULT = defaults();

    private static SpellSets defaults() {
        int value = 0;
        for (int i = 0; i < 8; i++) value |= i << (3 * i);
        return new SpellSets(value);
    }

    private static long empty(int index) { return 1L << (25 + index); }

    // Legacy saves had no empty flags. Keep the first occurrence in the active set first.
    public SpellSets {
        int seen = 0;
        for (int i = 0; i < 8; i++) {
            int index = (packed & ACTIVE) == 0 ? i : i ^ WIDTH;
            if ((packed & empty(index)) != 0) continue;
            int bit = 1 << ((packed >>> (3 * index)) & 7);
            if ((seen & bit) != 0) packed |= empty(index);
            seen |= bit;
        }
    }

    public int active() { return (packed & ACTIVE) == 0 ? 0 : 1; }
    public SpellSets toggle() { return new SpellSets(packed ^ ACTIVE); }
    public int at(int index) { return (packed & empty(index)) != 0 ? -1 : (int)(packed >>> (3 * index)) & 7; }
    public int technique(int slot) { return at(active() * WIDTH + slot); }

    public boolean equipped(int technique) {
        if (technique < 0) return false;
        for (int i = 0; i < WIDTH; i++) if (technique(i) == technique) return true;
        return false;
    }

    public SpellSets assign(int index, int technique, int level) {
        if (index < 0 || index >= 8 || technique < 0 || technique >= 8
                || level < Spell.REQUIRED_LEVELS[technique]) return this;
        int shift = 3 * index;
        long next = packed & ~empty(index);
        for (int i = 0; i < 8; i++) {
            if (i != index && at(i) == technique) next |= empty(i);
        }
        return new SpellSets((next & ~(7L << shift)) | ((long) technique << shift));
    }
}
