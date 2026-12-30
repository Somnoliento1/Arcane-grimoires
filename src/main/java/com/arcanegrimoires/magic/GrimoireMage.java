package com.arcanegrimoires.magic;

import net.minecraft.world.entity.LivingEntity;

/** Whoever the corruption left with a grimoire. They do not harm each other, and {@link Cast} takes their spells. */
public interface GrimoireMage {
    LivingEntity getTarget();

    /** Whether its spells look for this creature. */
    boolean spellEnemy(LivingEntity entity);
}
