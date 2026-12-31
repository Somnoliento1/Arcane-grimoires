package com.arcanegrimoires.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** One bond per bearer and book. Time is measured only while this book is active. */
public final class SpiritBond {
    public enum Nature {
        PROUD, SHY, STORMY, SERENE, CURIOUS, HUNGRY, BOLD, PLAYFUL;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public final Nature nature;
    public static final int UTILITY = 30, FULL = 90;
    // Hundredths of a percentage point, so fractional gains survive saves exactly.
    private int affinity = 1500;
    private int rewardDelay, petDelay;
    private boolean utilityEnabled = true;
    public boolean enabled() { return utilityEnabled; }
    public boolean utilityActive() { return utilityEnabled && value() >= UTILITY; }
    public void toggleUtility() { utilityEnabled = !utilityEnabled; }
    private final Set<String> discoveries = new HashSet<>();
    private int elapsed, lastMeal, lastSeen, lastFight, lastHurt;
    private int lastCast = -200, chain, variety, lastSlot = -1, repeats, dry, lastDry = -100;
    private int hits, distanceHits, stable, lastMana = -1, motion;
    private boolean hurtWhileLow;

    public SpiritBond(Nature nature) { this.nature = nature; }
    public static SpiritBond random() {
        var choices = Nature.values();
        var rng = ThreadLocalRandom.current();
        var b = new SpiritBond(choices[rng.nextInt(choices.length)]);
        b.affinity = initial(rng.nextInt(100), rng)*100;
        return b;
    }
    public static int initial(int roll, java.util.random.RandomGenerator rng) {
        if (roll < 85) return 15;
        return roll < 95 ? rng.nextInt(40,46) : rng.nextInt(16,40);
    }
    public int value() { return affinity/100; }
    public int hundredths() { return affinity; }
    private void adjust(int amount) { affinity=Mth.clamp(affinity+amount,0,10000); }
    public void reward(int points) {
        if (rewardDelay>0) return;
        adjust(points);
        rewardDelay=300;
    }
    public void change(int n) { adjust(n*100); }
    public boolean full() { return value() >= FULL; }
    public static String stage(int n) {
        return n >= FULL ? "full" : n >= 40 ? "stable" : n >= 15 ? "distrust" : "rejection";
    }
    public float power() { return value() < 15 ? .65F : value() < 40 ? .8F : 1F; }
    public int failure() { return value() < 15 ? 45 : value() < 40 ? 25 : 0; }
    public static int discount(int n, int base) {
        return n >= FULL && base > 0 ? Math.max(1, Math.round(base*.9F)) : base;
    }

    private final java.util.ArrayDeque<Integer> meals = new java.util.ArrayDeque<>();
    public boolean feed(int gainHundredths) {
        while (!meals.isEmpty() && meals.peekFirst() < elapsed - 80) meals.removeFirst();
        meals.addLast(elapsed);
        boolean burp = meals.size() >= 4;
        lastMeal = elapsed;
        adjust(nature == Nature.HUNGRY ? 2*gainHundredths : burp ? -200 : gainHundredths);
        return burp;
    }
    public void pet() {
        if (petDelay>0) return;
        petDelay=600;
        adjust(100);
    }
    public void discover(String key) {
        if (rewardDelay==0 && discoveries.add(key)) reward(60);
    }
    public void combo() {
        if (nature == Nature.STORMY) {
            reward(40);
            lastFight=elapsed;
        }
    }
    public void cast(int slot) {
        dry = 0;
        if (nature == Nature.STORMY) {
            chain = elapsed-lastCast <= 100 ? chain+1 : 1;
            if (chain >= 3) { reward(40); chain=0; }
        } else if (nature == Nature.CURIOUS) {
            repeats = slot == lastSlot ? repeats+1 : 1;
            lastSlot = slot;
            if (repeats >= 4) { change(-1); repeats=0; }
            if (elapsed-lastCast > 600) variety=0;
            variety |= 1 << slot;
            if (Integer.bitCount(variety) >= 3) { reward(40); variety=0; }
        }
        lastCast=elapsed;
    }
    public void insufficient() {
        if (nature != Nature.SERENE || elapsed-lastDry < 8) return;
        dry = elapsed-lastDry <= 160 ? dry+1 : 1;
        lastDry=elapsed;
        if (dry >= 3) { change(-2); dry=0; }
    }
    public void attacked(boolean low) {
        if (nature == Nature.SHY) {
            hits = elapsed-lastHurt < 80 ? hits+1 : 1;
            if (hits >= 3) { change(-2); hits=0; }
        }
        hurtWhileLow=low;
        lastFight=lastHurt=elapsed;
    }
    public void attack(boolean close) {
        lastFight=elapsed;
        if (nature != Nature.BOLD || rewardDelay>0) return;
        if (!close) rewardDelay=60;
        if (close) { distanceHits=0; reward(25); }
        else if (++distanceHits >= 3) { distanceHits=0; change(-1); }
    }
    public void tick(int mana, int max, boolean present, boolean playing) {
        elapsed++;
        if (rewardDelay>0) rewardDelay--;
        if (petDelay>0) petDelay--;
        switch (nature) {
            case PROUD -> { if (elapsed-lastHurt>200) hurtWhileLow=false; }
            case SHY -> { if (elapsed-lastHurt >= 1200) { reward(25); lastHurt=elapsed; hits=0; } }
            case STORMY -> { if (elapsed-lastFight >= 2400) { change(-1); lastFight=elapsed; } }
            case SERENE -> {
                if (mana==max && lastMana>=0 && lastMana<max) {
                    reward(25);
                }
                if (mana < max*.7 || mana<lastMana) stable=0;
                else if (++stable>=1200) { reward(25); stable=0; }
                lastMana=mana;
            }
            case HUNGRY -> { if (elapsed-lastMeal >= 3600) { change(-1); lastMeal=elapsed; } }
            case PLAYFUL -> {
                if (present) {
                    lastSeen=elapsed;
                    if (playing && ++motion>=400) { reward(25); motion=0; }
                } else if (elapsed-lastSeen>=2400) { change(-1); lastSeen=elapsed; }
            }
            default -> {}
        }
    }
    public boolean fleeing() { return nature==Nature.PROUD && hurtWhileLow; }
    public void fled() { hurtWhileLow=false; change(-3); }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("nature",nature.name());
        tag.putInt("affinity",value());
        tag.putInt("affinity_fraction",affinity%100);
        tag.putInt("reward_delay",rewardDelay);
        tag.putInt("pet_delay",petDelay);
        tag.putBoolean("utility_off",!utilityEnabled);
        tag.putInt("hunger",elapsed-lastMeal);
        tag.putInt("absence",elapsed-lastSeen);
        tag.putInt("peace",elapsed-lastFight);
        var visited = new ListTag();
        for (String s:discoveries) visited.add(StringTag.valueOf(s));
        tag.put("discovered",visited);
        return tag;
    }
    public static SpiritBond load(CompoundTag tag) {
        SpiritBond b;
        try { b = new SpiritBond(Nature.valueOf(tag.getString("nature"))); }
        catch (IllegalArgumentException invalid) { b = random(); }
        if (tag.contains("affinity")) b.affinity=Mth.clamp(tag.getInt("affinity"),0,100)*100;
        b.adjust(Mth.clamp(tag.getInt("affinity_fraction"),0,99));
        b.rewardDelay=Mth.clamp(tag.getInt("reward_delay"),0,300);
        b.petDelay=Mth.clamp(tag.getInt("pet_delay"),0,600);
        b.utilityEnabled=!tag.getBoolean("utility_off");
        b.lastMeal=-Mth.clamp(tag.getInt("hunger"),0,3600);
        b.lastSeen=-Mth.clamp(tag.getInt("absence"),0,2400);
        b.lastFight=-Mth.clamp(tag.getInt("peace"),0,2400);
        for (Tag s:tag.getList("discovered",Tag.TAG_STRING)) b.discoveries.add(s.getAsString());
        return b;
    }
}
