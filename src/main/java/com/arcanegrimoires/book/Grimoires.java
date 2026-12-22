package com.arcanegrimoires.book;

import net.minecraft.util.RandomSource;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Grimoires {
    public static final List<AbstractGrimoire> ALL = List.of(
            new AshFlame(), new CuttingGale(), new PrimordialStone(), new AbyssalTides(),
            new CrimsonLightning(), new Thornwood(), new EternalWinter(), new PhantomSteel(),
            new ShadowEclipse(), new StellarVoid(), new EternalClock(), new SovereignGravity());
    private static final Map<String, AbstractGrimoire> BY_ID = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(book -> book.id, Function.identity()));

    private Grimoires() {}

    public static AbstractGrimoire get(String id) {
        return BY_ID.get(id);
    }

    public record Selection(AbstractGrimoire first, AbstractGrimoire second) {}

    public static Selection select(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll == 99) {
            AbstractGrimoire first = weightedBook(random);
            AbstractGrimoire second;
            do {
                second = weightedBook(random);
            } while (second == first);
            return new Selection(first, second);
        }
        return new Selection(bookInTier(random, roll), null);
    }

    private static AbstractGrimoire weightedBook(RandomSource random) {
        return bookInTier(random, random.nextInt(99));
    }

    private static AbstractGrimoire bookInTier(RandomSource random, int roll) {
        int tierStart = 0;
        for (Rarity rarity : Rarity.values()) {
            if (roll < rarity.weight) {
                return ALL.get(tierStart + random.nextInt(3));
            }
            roll -= rarity.weight;
            tierStart += 3;
        }
        throw new IllegalArgumentException("Invalid rarity roll");
    }
}
