package com.arcanegrimoires.page;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.page.PageLedger.Stage;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

public final class PageChecks {
    private PageChecks() {}

    public static void verify() throws IOException {
        check(ForbiddenPage.values().length == Grimoires.ALL.size(), "one page for each grimoire");
        for (var book : Grimoires.ALL) {
            var page = ForbiddenPage.of(book);
            check(page != null && ForbiddenPage.of(book, page.slot) == page && ForbiddenPage.of(book, (page.slot + 1) % 8) == null, "a page rewrites one technique: " + book.id);
            check(page.life % 2 == 0 && page.life < 20 && !page.affordable(page.life) && page.affordable(page.life + .5F), "the price is whole hearts and never kills: " + book.id);
        }
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            try (var reader = new InputStreamReader(PageChecks.class.getResourceAsStream("/assets/arcane_grimoires/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
                var strings = JsonParser.parseReader(reader).getAsJsonObject();
                for (var page : ForbiddenPage.values()) {
                    String key = "page.arcane_grimoires." + page.book;
                    check(strings.has(key) && strings.has(key + ".effect"), "texts of " + key + " in " + language);
                }
            }
        }

        var data = new Progression();
        var page = ForbiddenPage.ASH_FLAME;
        check(data.pages.stage(page) == Stage.NONE && !data.pages.advance(page, 99) && !data.pages.toggle(page), "an unread page does nothing");
        data.pages.open(page);
        check(data.pages.stage(page) == Stage.TRIAL && !data.pages.advance(page, page.feats - 1) && !data.pages.toggle(page), "the trial comes first");
        var restored = reload(data);
        check(restored.pages.stage(page) == Stage.TRIAL && restored.pages.feats(page) == page.feats - 1, "the trial survives a reload");
        restored.pages.open(page);
        check(restored.pages.feats(page) == page.feats - 1, "reading it again does not restart the trial");
        check(restored.pages.advance(page, ForbiddenPage.BOSS_FEATS) && restored.pages.feats(page) == page.feats
                && restored.pages.stage(page) == Stage.FORBIDDEN && !restored.pages.advance(page, 1), "mastered once");
        check(restored.pages.toggle(page) && reload(restored).pages.stage(page) == Stage.ORIGINAL, "the chosen form survives a reload");
        restored.choose(new Grimoires.Selection(Grimoires.get("stellar_void"), null));
        check(restored.pages.mastered(page) && !restored.pages.mastered(ForbiddenPage.STELLAR_VOID), "pages stay with their grimoire through a new ritual");
        var old = data.save();
        old.remove("forbidden_pages");
        restored.load(old);
        check(restored.pages.stage(page) == Stage.NONE, "older saves have no pages");
        System.out.println("Verificadas las 12 páginas prohibidas.");
    }

    private static Progression reload(Progression data) {
        CompoundTag tag = data.save();
        var copy = new Progression();
        copy.load(tag);
        return copy;
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
