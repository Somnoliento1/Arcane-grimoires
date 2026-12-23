package com.arcanegrimoires.experimental;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Server-side care clock. One growth tick consumes exactly one tick of food. */
final class WyvernBrood {
    static final int MINUTE = 1200;
    static final long INCUBATION_MS = 20 * 60_000L;
    static final int MEAL = 3 * MINUTE;
    static final int JUVENILE = 35 * MINUTE;
    static final int ADULT = JUVENILE + 30 * MINUTE;
    static final int GRACE = 2 * MINUTE;
    static final int CHILD = 0, TEEN = 1, GROWN = 2;

    // Saves from the original 6 + 9 minute care cycle have no version field.
    private static final int OLD_JUVENILE = 6 * MINUTE;
    private static final int OLD_ADULT = 15 * MINUTE;

    int age = ADULT;
    int food;
    int hungry;
    float build = 1F;

    static long hatchTime(CompoundTag tag, long now) {
        if (tag.contains("WyvernHatchAt")) return tag.getLong("WyvernHatchAt");
        int oldDuration = 5 * MINUTE;
        int elapsed = Mth.clamp(tag.getInt("Incubated"), 0, oldDuration);
        return now + INCUBATION_MS * (oldDuration - elapsed) / oldDuration;
    }

    static int eggs(int parents, int roll) {
        if (parents < 2 || roll >= 20) return 0;
        return parents == 4 && roll < 5 ? 2 : 1;
    }

    static boolean meat(ItemStack stack) {
        return stack.is(Items.BEEF) || stack.is(Items.COOKED_BEEF) || stack.is(Items.CHICKEN)
                || stack.is(Items.COOKED_CHICKEN) || stack.is(Items.PORKCHOP) || stack.is(Items.COOKED_PORKCHOP)
                || stack.is(Items.MUTTON) || stack.is(Items.COOKED_MUTTON) || stack.is(Items.RABBIT)
                || stack.is(Items.COOKED_RABBIT);
    }

    static int stage(int age) { return age < JUVENILE ? CHILD : age < ADULT ? TEEN : GROWN; }
    static float size(int stage) { return stage == CHILD ? .24F : stage == TEEN ? .54F : 1F; }

    void randomizeSize(RandomSource random) { build = .92F + random.nextFloat() * .16F; }

    boolean feed() {
        if (age >= ADULT || food > MEAL || food >= ADULT - age) return false;
        food = Math.min(ADULT - age, food + MEAL);
        hungry = 0;
        return true;
    }

    boolean tick() {
        if (age >= ADULT) return false;
        if (food > 0) {
            food--;
            age++;
        } else {
            hungry++;
            return age < JUVENILE && hungry > GRACE && hungry % 100 == 0;
        }
        return false;
    }

    void save(CompoundTag tag) {
        tag.putInt("WyvernGrowthVersion", 1);
        tag.putInt("WyvernAge", age);
        tag.putInt("WyvernFood", food);
        tag.putInt("WyvernHunger", hungry);
        tag.putFloat("WyvernSize", build);
    }

    void load(CompoundTag tag) {
        age = tag.contains("WyvernAge") ? Mth.clamp(tag.getInt("WyvernAge"), 0, ADULT) : ADULT;
        if (!tag.contains("WyvernGrowthVersion")) {
            // Preserve progress within the current stage, including already adult mounts.
            if (age >= OLD_ADULT) age = ADULT;
            else if (age >= OLD_JUVENILE)
                age = JUVENILE + (age - OLD_JUVENILE) * (ADULT - JUVENILE) / (OLD_ADULT - OLD_JUVENILE);
            else age = age * JUVENILE / OLD_JUVENILE;
        }
        food = Mth.clamp(tag.getInt("WyvernFood"), 0, 2 * MEAL);
        hungry = Mth.clamp(tag.getInt("WyvernHunger"), 0, GRACE + 100);
        build = tag.contains("WyvernSize") ? Mth.clamp(tag.getFloat("WyvernSize"), .92F, 1.08F) : 1F;
    }
}
