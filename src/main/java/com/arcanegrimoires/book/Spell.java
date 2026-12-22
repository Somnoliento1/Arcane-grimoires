package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.Cast;
import java.util.function.Consumer;

public record Spell(String name, int mana, int cooldownSeconds, Consumer<Cast> effect) {
    public static final int[] REQUIRED_LEVELS = {1, 10, 20, 35, 50, 65, 80, 100};

    public Spell {
        java.util.Objects.requireNonNull(effect, "Spell implementation for " + name);
    }
}
