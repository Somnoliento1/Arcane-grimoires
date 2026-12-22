package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.EarthSpells;
import net.minecraft.core.particles.ParticleTypes;

final class PrimordialStone extends AbstractGrimoire {
    PrimordialStone() {
        super("primordial_stone", "Roca Primordial", Rarity.COMMON, 0xCBA46D, ParticleTypes.POOF,
                spell("Proyectil de Esquisto", 8, 2, EarthSpells::shale),
                spell("Salto Sísmico", 12, 8, EarthSpells::leap),
                spell("Piel de Granito", 19, 18, EarthSpells::skin),
                spell("Estalagmitas Ascendentes", 24, 16, EarthSpells::spikes),
                spell("Prisión Tectónica", 32, 26, EarthSpells::prison),
                spell("Coloso de Terracota", 43, 45, EarthSpells::golem),
                spell("Martillo de Montaña", 55, 38, EarthSpells::hammer),
                spell("Falla Continental", 80, 95, EarthSpells::fault));
    }
}
