package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.IceSpells;
import net.minecraft.core.particles.ParticleTypes;

final class EternalWinter extends AbstractGrimoire {
    EternalWinter() {
        super("eternal_winter", "Invierno Eterno", Rarity.EPIC, 0xBDEBFF, ParticleTypes.SNOWFLAKE,
                spell("Estaca Glacial", 8, 2, AdvancedSpells::icicle),
                spell("Espejo de Hielo", 14, 14, IceSpells::mirror),
                spell("Nova de Cero Absoluto", 20, 16, IceSpells::nova),
                spell("Ventisca Cegadora", 26, 22, IceSpells::blizzard),
                spell("Puente, Muro y Estalagmitas de Escarcha", 34, 30, IceSpells::bridge),
                spell("Corona de la Reina Helada", 43, 45, IceSpells::crown),
                spell("Sarcófago Glacial", 55, 38, IceSpells::sarcophagus),
                spell("Edad de Hielo", 80, 95, IceSpells::iceAge));
    }
}
