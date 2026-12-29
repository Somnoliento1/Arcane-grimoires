package com.arcanegrimoires.page;

import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** The forbidden pages of a bearer. They belong to each grimoire and survive any later ritual. */
public final class PageLedger {
    public enum Stage { NONE, TRIAL, ORIGINAL, FORBIDDEN }

    private static final int UNREAD = -1;
    private final int[] feats = new int[ForbiddenPage.values().length];
    /** Mastered pages whose technique the bearer prefers to cast in its original form. */
    private final boolean[] closed = new boolean[feats.length];

    public PageLedger() { Arrays.fill(feats, UNREAD); }

    public Stage stage(ForbiddenPage page) {
        if (page == null || feats[page.ordinal()] == UNREAD) { return Stage.NONE; }
        if (feats[page.ordinal()] < page.feats) { return Stage.TRIAL; }
        return closed[page.ordinal()] ? Stage.ORIGINAL : Stage.FORBIDDEN;
    }

    public boolean mastered(ForbiddenPage page) { return stage(page).ordinal() >= Stage.ORIGINAL.ordinal(); }
    public int feats(ForbiddenPage page) { return page == null ? 0 : Math.max(0, feats[page.ordinal()]); }

    public void open(ForbiddenPage page) {
        if (stage(page) == Stage.NONE) { feats[page.ordinal()] = 0; }
    }

    /** @return whether this was the feat that mastered the page */
    public boolean advance(ForbiddenPage page, int amount) {
        if (stage(page) != Stage.TRIAL || amount <= 0) { return false; }
        feats[page.ordinal()] = Math.min(page.feats, feats[page.ordinal()] + amount);
        return mastered(page);
    }

    public boolean toggle(ForbiddenPage page) {
        if (!mastered(page)) { return false; }
        closed[page.ordinal()] ^= true;
        return true;
    }

    public void forget(ForbiddenPage page) {
        feats[page.ordinal()] = UNREAD;
        closed[page.ordinal()] = false;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (ForbiddenPage page : ForbiddenPage.values()) {
            if (stage(page) == Stage.NONE) { continue; }
            CompoundTag entry = new CompoundTag();
            entry.putInt("feats", feats[page.ordinal()]);
            entry.putBoolean("closed", closed[page.ordinal()]);
            tag.put(page.book, entry);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        for (ForbiddenPage page : ForbiddenPage.values()) {
            forget(page);
            if (!tag.contains(page.book)) { continue; }
            CompoundTag entry = tag.getCompound(page.book);
            feats[page.ordinal()] = Mth.clamp(entry.getInt("feats"), 0, page.feats);
            closed[page.ordinal()] = entry.getBoolean("closed");
        }
    }
}
