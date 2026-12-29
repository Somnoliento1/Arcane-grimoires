package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.EarthSpells;
import com.arcanegrimoires.magic.GraniteSkin;
import com.arcanegrimoires.magic.SeismicLeap;
import com.arcanegrimoires.magic.TectonicPrison;
import net.minecraft.core.particles.ParticleTypes;

final class PrimordialStone extends AbstractGrimoire {
    PrimordialStone() {
        super("primordial_stone", "Roca Primordial", Rarity.COMMON, 0xCBA46D, ParticleTypes.POOF,
                spell("Estalagmitas Ascendentes", 8, 4, EarthSpells::spikes),
                spell("Salto Sísmico", 12, 8, SeismicLeap::cast),
                spell("Proyectil de Esquisto", 10, 3, EarthSpells::shale),
                spell("Piel de Granito", 19, 18, GraniteSkin::cast),
                spell("Prisión Tectónica", 32, 26, TectonicPrison::cast),
                spell("Coloso de Terracota", 43, 45, EarthSpells::colossus),
                spell("Martillo de Montaña", 55, 38, EarthSpells::hammer),
                spell("Falla Continental", 80, 95, EarthSpells::fault));
    }
}
