package com.arcanegrimoires.ritual;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import net.minecraft.util.RandomSource;

public final class RitualOrder {
    public static final int SIZE = Grimoires.ALL.size();

    private RitualOrder() {}

    public static long shuffle(RandomSource random) {
        int[] slots = new int[SIZE];
        for (int i = 0; i < SIZE; i++) { slots[i] = i; }
        for (int i = SIZE - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = slots[i];
            slots[i] = slots[j];
            slots[j] = swap;
        }
        long packed = 0;
        for (int i = 0; i < SIZE; i++) { packed |= (long) slots[i] << (i * 4); }
        return packed;
    }

    public static AbstractGrimoire book(long order, int slot) {
        return Grimoires.ALL.get((int) (order >>> (slot * 4)) & 15);
    }

    public static int slot(long order, AbstractGrimoire selected) {
        for (int i = 0; i < SIZE; i++) if (book(order, i) == selected) return i;
        return -1;
    }

    public static int winner(long order, int slot, AbstractGrimoire first, AbstractGrimoire second) {
        AbstractGrimoire book = book(order, slot);
        return book == first ? 0 : book == second ? 1 : -1;
    }

    public static int discardRank(long order, int slot, AbstractGrimoire first, AbstractGrimoire second) {
        int rank = 0;
        for (int previous = 0; previous < slot; previous++) {
            if (winner(order, previous, first, second) < 0) { rank++; }
        }
        return rank;
    }
}
