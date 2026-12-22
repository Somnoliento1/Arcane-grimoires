package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.ShadowSpells;
import net.minecraft.core.particles.ParticleTypes;

final class ShadowEclipse extends AbstractGrimoire {
    ShadowEclipse() {
        super("shadow_eclipse", "Eclipse Sombrío", Rarity.EPIC, 0x9E6ECD, ParticleTypes.SQUID_INK,
                spell("Corte Oscuro", 8, 2, AdvancedSpells::darkSlash),
                spell("Fusión con la Sombra", 12, 8, ShadowSpells::fusion),
                spell("Manto Nocturno", 19, 18, ShadowSpells::mantle),
                spell("Cadenas del Abismo", 24, 16, ShadowSpells::chains),
                spell("Agujero Negro Menor", 32, 26, ShadowSpells::blackHole),
                spell("Clon de Sombra", 43, 45, ShadowSpells::clone),
                spell("Dimensión Cortante", 55, 38, ShadowSpells::dimension),
                spell("Eclipse Total", 80, 95, ShadowSpells::eclipse));
    }
}
