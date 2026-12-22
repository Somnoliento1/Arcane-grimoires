package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.IceSpells;
import net.minecraft.core.particles.ParticleTypes;

final class EternalWinter extends AbstractGrimoire {
    EternalWinter() {
        super("eternal_winter", "Invierno Eterno", Rarity.EPIC, 0xBDEBFF, ParticleTypes.SNOWFLAKE,
                spell("Estaca Glacial", 8, 2, AdvancedSpells::icicle),
                spell("Puente de Escarcha", 12, 8, IceSpells::bridge),
                spell("Espejo de Hielo", 19, 18, IceSpells::mirror),
                spell("Nova de Cero Absoluto", 24, 16, IceSpells::nova),
                spell("Ventisca Cegadora", 32, 26, IceSpells::blizzard),
                spell("Corona de la Reina Helada", 43, 45, IceSpells::crown),
                spell("Sarcófago Glacial", 55, 38, IceSpells::sarcophagus),
                spell("Edad de Hielo", 80, 95, IceSpells::iceAge));
    }
}
