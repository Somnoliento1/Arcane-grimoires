package com.arcanegrimoires.charm;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.Progression;
import java.util.List;

public final class CharmChecks {
    private CharmChecks() {}

    public static void verify() {
        int none = 0, all = (1 << Charm.values().length) - 1;
        check(Charm.cost(none, 37) == 37 && Charm.cooldown(none, 37) == 37 && Charm.maxMana(none) == 100 && Charm.power(none) == 1, "nothing worn changes nothing");
        check(Charm.cost(Charm.THRIFT.bit(), 20) == 18 && Charm.cost(Charm.IMPETUS.bit(), 20) == 23, "costs");
        check(Charm.cooldown(Charm.HASTE.bit(), 1000) == 880 && Charm.cooldown(Charm.HASTE.bit(), 1) == 1 && Charm.cooldown(Charm.HASTE.bit(), 0) == 0, "recharge");
        for (var book : Grimoires.ALL) for (var spell : book.spells) for (int mask : List.of(Charm.IMPETUS.bit(), Charm.THRIFT.bit(), all)) {
            int cost = Charm.cost(mask, spell.mana());
            check(cost <= Progression.MAX_MANA && (cost > 0 || spell.mana() == 0), "every technique can still be cast: " + spell.name());
        }
        check(Charm.shielded(Charm.AEGIS.bit(), 20, 100) == 5 && Charm.shieldCost(5) == 10, "aegis");
        check(Charm.shielded(Charm.AEGIS.bit(), 20, 3) == 1.5F && Charm.shielded(Charm.AEGIS.bit(), 20, 0) == 0 && Charm.shielded(none, 20, 100) == 0, "aegis without mana");

        var data = new Progression();
        data.wear(Charm.RESERVE.bit());
        data.restoreMana(1000);
        check(data.mana == 140 && data.save().getInt("mana_max") == 140, "a larger reserve");
        var restored = new Progression();
        restored.wear(Charm.RESERVE.bit());
        restored.load(data.save());
        check(restored.mana == 140, "the larger reserve survives a reload");
        data.wear(none);
        check(data.mana == 100, "taking the amulet off");

        check(regenerated(none) == 70 && regenerated(Charm.SPRING.bit()) == 87, "regeneration over twenty seconds");
        System.out.println("Verificados los anillos y amuletos.");
    }

    private static int regenerated(int mask) {
        var data = new Progression();
        data.wear(mask);
        data.mana = 0;
        for (int pulse = 1; pulse <= 40; pulse++) data.regenerate(pulse % 4 == 0 ? 1 : 2);
        return data.mana;
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
