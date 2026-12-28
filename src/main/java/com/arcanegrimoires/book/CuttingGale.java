package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.WindSpells;
import com.arcanegrimoires.magic.WindBarrage;
import net.minecraft.core.particles.ParticleTypes;

final class CuttingGale extends AbstractGrimoire {
    CuttingGale() {
        super("cutting_gale", "Vendaval Cortante", Rarity.COMMON, 0xB9EBD1, ParticleTypes.GUST,
                spell("Filo de Aire", 8, 2, WindSpells::blade),
                spell("Torbellino Repulsor", 13, 14, WindSpells::repulse),
                spell("Paso Ligero", 20, 18, WindSpells::step),
                spell("Ciclón Atrapador", 24, 16, WindSpells::cyclone),
                spell("Ráfaga de Mil Cortes", 32, 26, WindBarrage::start),
                spell("Armadura de Presión", 43, 45, WindSpells::armor),
                spell("Lanza Huracanada", 55, 38, WindSpells::lance),
                spell("Tempestad del Cielo Vacío", 80, 95, WindSpells::tempest));
    }
}
