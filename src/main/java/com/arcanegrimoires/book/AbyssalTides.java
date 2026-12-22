package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.WaterSpells;
import net.minecraft.core.particles.ParticleTypes;

final class AbyssalTides extends AbstractGrimoire {
    AbyssalTides() {
        super("abyssal_tides", "Mareas Abisales", Rarity.RARE, 0x2BADD2, ParticleTypes.SPLASH,
                spell("Ráfaga Abisal", 8, 2, AdvancedSpells::pressure),
                spell("Deslizamiento de Ola", 12, 8, WaterSpells::surf),
                spell("Esfera de Contención", 19, 18, WaterSpells::shell),
                spell("Prisión de Burbuja", 24, 16, WaterSpells::bubble),
                spell("Fauces del Leviatán", 32, 26, WaterSpells::dragon),
                spell("Manto de Neblina", 43, 45, WaterSpells::mist),
                spell("Vorágine Abisal", 55, 38, WaterSpells::vortex),
                spell("Diluvio del Leviatán", 80, 95, WaterSpells::flood));
    }
}
