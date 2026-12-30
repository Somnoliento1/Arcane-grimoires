package com.arcanegrimoires.mob;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.charm.Charm;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class MimicChecks {
    private static final String ASSETS = "/assets/arcane_grimoires/";

    private MimicChecks() {}

    public static void verify() throws IOException {
        int reserve = Charm.maxMana(1 << Charm.RESERVE.ordinal());
        check(GrimoireMimicEntity.theft(100, 100, false) == 15 && GrimoireMimicEntity.theft(100, 100, true) == 30, "theft from a plain reserve");
        check(GrimoireMimicEntity.theft(reserve, reserve, false) == 21 && GrimoireMimicEntity.theft(reserve, reserve, true) == 42, "theft follows the amulet");
        check(GrimoireMimicEntity.theft(100, 4, true) == 4 && GrimoireMimicEntity.theft(100, 0, false) == 0, "never more than what is left");
        for (var book : Grimoires.ALL) for (String end : new String[]{".png", "_glowmask.png"})
            check(MimicChecks.class.getResource(ASSETS + "textures/entity/grimoire_mimic/" + book.id + end) != null, "skin of " + book.id + end);
        try (var in = MimicChecks.class.getResourceAsStream(ASSETS + "animations/grimoire_mimic.animation.json")) {
            var clips = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animations");
            for (String clip : new String[]{"disguise", "reveal", "settle", "idle", "walk", "bite", "death"})
                check(clips.has("animation.grimoire_mimic." + clip), "clip " + clip);
        }
        System.out.println("Verificado el mímico de grimorio.");
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
