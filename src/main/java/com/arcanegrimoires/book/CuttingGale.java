package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.WindSpells;
import net.minecraft.core.particles.ParticleTypes;

final class CuttingGale extends AbstractGrimoire {
    CuttingGale() {
        super("cutting_gale", "Vendaval Cortante", Rarity.COMMON, 0xB9EBD1, ParticleTypes.GUST,
                spell("Filo de Aire", 8, 2, WindSpells::blade),
                spell("Paso Ligero", 12, 8, WindSpells::step),
                spell("Torbellino Repulsor", 19, 18, WindSpells::repulse),
                spell("Ciclón Atrapador", 24, 16, WindSpells::cyclone),
                spell("Ráfaga de Mil Cortes", 32, 26, WindSpells::barrage),
                spell("Armadura de Presión", 43, 45, WindSpells::armor),
                spell("Lanza Huracanada", 55, 38, WindSpells::lance),
                spell("Tempestad del Cielo Vacío", 80, 95, WindSpells::tempest));
    }
}
