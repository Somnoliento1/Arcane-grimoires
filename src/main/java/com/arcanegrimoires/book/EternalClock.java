package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.TimeSpells;
import net.minecraft.core.particles.ParticleTypes;

final class EternalClock extends AbstractGrimoire {
    EternalClock() {
        super("eternal_clock", "Reloj Eterno", Rarity.LEGENDARY, 0xE8C475, ParticleTypes.WAX_ON,
                spell("Rayo de Envejecimiento", 8, 2, AdvancedSpells::ageRay),
                spell("Rebobinar Posición", 12, 8, TimeSpells::rewind),
                spell("Aceleración Temporal", 19, 18, TimeSpells::acceleration),
                spell("Estasis Localizada", 24, 16, TimeSpells::stasis),
                spell("Paradoja Curativa", 32, 26, TimeSpells::paradox),
                spell("Previsión del Futuro", 43, 45, TimeSpells::foresight),
                spell("Cadenas del Tiempo", 55, 38, TimeSpells::erase),
                spell("Cronostasis Absoluta", 80, 95, TimeSpells::chronostasis));
    }
}
