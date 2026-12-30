package com.arcanegrimoires.magic;

import net.minecraft.world.entity.LivingEntity;

/**
 * Whoever the corruption left with a grimoire. They do not harm each other, and {@link Cast} takes their spells. No method of the game can be
 * declared here: the finished JAR renames it in the game and not in this interface.
 */
public interface GrimoireMage {
    /** Whether its spells look for this creature. */
    boolean spellEnemy(LivingEntity entity);
}
