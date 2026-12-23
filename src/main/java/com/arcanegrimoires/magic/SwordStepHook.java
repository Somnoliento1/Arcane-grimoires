package com.arcanegrimoires.magic;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Called on the server once Paso de Espada has carried its caster to the planted sword.
 * Register another hook here to add an effect without touching the ability itself.
 */
@FunctionalInterface
public interface SwordStepHook {
    double ENEMY_RADIUS = 4;
    float DUELIST_DAMAGE = 5;
    int DUELIST_TICKS = 80;

    List<SwordStepHook> HOOKS = new ArrayList<>(List.of(SwordStepHook::duelistEdge));

    /** @param nearbyEnemy the closest enemy within {@link #ENEMY_RADIUS} blocks of the sword, or null */
    void onSwordPlanted(Cast cast, Vec3 point, LivingEntity nearbyEnemy);

    /** Filo del Duelista: planting next to an enemy strengthens the next basic attack. */
    private static void duelistEdge(Cast cast, Vec3 point, LivingEntity nearbyEnemy) {
        if (nearbyEnemy == null) { return; }
        SpellEffects.mark(cast.player, SpellEffects.Mark.DUELIST_EDGE, DUELIST_TICKS);
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, cast.player.position(), .9F, 1.7F);
        com.arcanegrimoires.net.ArcaneNetwork.tell(cast.player, "Filo del Duelista: tu próximo ataque hace +5 de daño.");
    }
}
