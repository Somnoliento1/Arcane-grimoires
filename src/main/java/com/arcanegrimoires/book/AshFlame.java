package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.FireSpells;
import net.minecraft.core.particles.ParticleTypes;

final class AshFlame extends AbstractGrimoire {
    AshFlame() {
        super("ash_flame", "Llama Ceniza", Rarity.COMMON, 0xF26E3C, ParticleTypes.FLAME,
                spell("Chispa Incendiaria", 8, 2, FireSpells::spark),
                spell("Impulso Térmico", 12, 8, FireSpells::boost),
                spell("Muro de Brasas", 19, 18, FireSpells::wall),
                spell("Látigo de Magma", 24, 16, FireSpells::lash),
                spell("Lluvia de Escoria", 32, 26, FireSpells::rain),
                spell("Manto del Fénix", 43, 50, FireSpells::phoenix),
                spell("Pilar Solar", 55, 38, FireSpells::solar),
                spell("Supernova de Ceniza", 80, 95, FireSpells::supernova));
    }
}
