package com.arcanegrimoires.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Per-book, active time only. Store remaining ticks so swaps never round away decay. */
public final class SpiritCare {
    private static final int FOOD = 60 * 1200, FUN = 40 * 1200, PENALTY = 2 * 1200;
    public static final int CRITICAL = 15;
    private int food = FOOD, fun = FUN, starving, bored;
    private int variety, window, petRest, reminder;
    private boolean warnedFood, warnedFun;

    public int fullness() { return (food + FOOD/100 - 1) / (FOOD/100); }
    public int mood() { return (fun + FUN/100 - 1) / (FUN/100); }
    public boolean hungry() { return fullness() <= CRITICAL; }
    public boolean lonely() { return mood() <= CRITICAL; }

    int tick(SpiritBond.Nature nature) {
        food = Math.max(0, food - (nature == SpiritBond.Nature.HUNGRY ? 2 : 1));
        fun = Math.max(0, fun - switch (nature) {
            case PLAYFUL, CURIOUS, STORMY -> 2;
            default -> 1;
        });
        if (window > 0 && --window == 0) variety = 0;
        if (petRest > 0) petRest--;
        if (reminder > 0) reminder--;
        if (food > 0) starving = 0;
        if (!hungry()) warnedFood = false;
        if (fun > 0) bored = 0;
        if (!lonely()) warnedFun = false;
        int loss = 0;
        if (food == 0 && ++starving >= PENALTY) { starving = 0; loss += 25; }
        if (fun == 0 && ++bored >= PENALTY) { bored = 0; loss += 25; }
        return loss;
    }

    void eat(int gain) {
        int percent = switch (gain) {
            case 10 -> 20;
            case 25 -> 30;
            case 50 -> 45;
            case 125 -> 65;
            case 300 -> 100;
            default -> 0;
        };
        food = Math.min(FOOD, food + percent * (FOOD/100));
    }

    private void cheer(int percent) { fun = Math.min(FUN, fun + percent * (FUN/100)); }
    void pet() {
        if (petRest == 0) { cheer(30); petRest = 200; }
    }
    void dance() { cheer(12); }
    public void explore() { cheer(3); }
    void cast(int slot) {
        if (window == 0) window = 600;
        variety |= 1 << slot;
        if (Integer.bitCount(variety) >= 2) { cheer(6); variety = 0; window = 0; }
    }

    public boolean askFood() { return hungry() && !warnedFood; }
    public void snooze() {
        warnedFood = warnedFun = false;
        reminder = 1200;
    }
    public boolean wantsAttention() {
        return reminder == 0 && ((hungry() && !warnedFood) || (lonely() && !warnedFun));
    }
    public void notified() {
        if (hungry() && !warnedFood) warnedFood = true;
        else warnedFun = true;
        reminder = 200;
    }

    void save(CompoundTag tag) {
        tag.putInt("food_ticks", food);
        tag.putInt("fun_ticks", fun);
        tag.putInt("starving_ticks", starving);
        tag.putInt("bored_ticks", bored);
        tag.putInt("pet_rest", petRest);
        tag.putInt("care_reminder", reminder);
    }
    void load(CompoundTag tag) {
        if (tag.contains("food_ticks")) food = Mth.clamp(tag.getInt("food_ticks"), 0, FOOD);
        if (tag.contains("fun_ticks")) fun = Mth.clamp(tag.getInt("fun_ticks"), 0, FUN);
        starving = Mth.clamp(tag.getInt("starving_ticks"), 0, PENALTY-1);
        bored = Mth.clamp(tag.getInt("bored_ticks"), 0, PENALTY-1);
        petRest = Mth.clamp(tag.getInt("pet_rest"), 0, 200);
        reminder = Mth.clamp(tag.getInt("care_reminder"), 0, 1200);
    }
}
