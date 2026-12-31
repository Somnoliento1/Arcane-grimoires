package com.arcanegrimoires.secret;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * Which forbidden pages a bearer has read, and which ninth techniques the relics have taught. They belong to each
 * grimoire and survive any later ritual. What Stellar Void taught before is still kept apart, in the progression.
 */
public final class SecretLedger {
    private final Set<Secret> read = EnumSet.noneOf(Secret.class), learned = EnumSet.noneOf(Secret.class);
    private final int[] cooldowns = new int[Secret.values().length];

    public boolean read(Secret secret) { return secret != null && read.contains(secret); }
    /** @return whether it was not known yet */
    public boolean open(Secret secret) { return read.add(secret); }
    public boolean learned(Secret secret) { return secret != null && learned.contains(secret); }
    public void learn(Secret secret) { learned.add(secret); }

    public void forget(Secret secret) {
        read.remove(secret);
        learned.remove(secret);
        cooldowns[secret.ordinal()] = 0;
    }

    public int cooldown(Secret secret) { return cooldowns[secret.ordinal()]; }
    public void recharge(Secret secret, int ticks) { cooldowns[secret.ordinal()] = Math.max(0, ticks); }

    public boolean charging() { return Arrays.stream(cooldowns).anyMatch(ticks -> ticks > 0); }
    public void clearCooldowns() { Arrays.fill(cooldowns, 0); }

    /** @return whether any of them has just ended */
    public boolean tick() {
        boolean ended = false;
        for (int i = 0; i < cooldowns.length; i++) { if (cooldowns[i] > 0) { ended |= --cooldowns[i] == 0; } }
        return ended;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (Secret secret : Secret.values()) {
            if (!read(secret) && !learned(secret) && cooldown(secret) == 0) { continue; }
            CompoundTag entry = new CompoundTag();
            entry.putBoolean("read", read(secret));
            entry.putBoolean("learned", learned(secret));
            entry.putInt("cooldown", cooldown(secret));
            tag.put(secret.book, entry);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        for (Secret secret : Secret.values()) {
            forget(secret);
            CompoundTag entry = tag.getCompound(secret.book);
            if (entry.getBoolean("read")) { open(secret); }
            if (entry.getBoolean("learned")) { learn(secret); }
            recharge(secret, Mth.clamp(entry.getInt("cooldown"), 0, secret.cooldown()));
        }
    }
}
