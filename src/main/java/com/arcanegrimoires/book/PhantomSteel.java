package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.BladeStorm;
import com.arcanegrimoires.magic.InfiniteForge;
import com.arcanegrimoires.magic.RoyalArsenal;
import com.arcanegrimoires.magic.SteelSpells;
import com.arcanegrimoires.magic.SwordDance;
import net.minecraft.core.particles.ParticleTypes;

final class PhantomSteel extends AbstractGrimoire {
    PhantomSteel() {
        super("phantom_steel", "Acero Fantasmal", Rarity.EPIC, 0xD6DDF7, ParticleTypes.CRIT,
                spell("Daga Voladora", 8, 2, SteelSpells::dagger),
                spell("Paso de Espada", 12, 8, SteelSpells::swordStep),
                spell("Danza de Espadas", 19, 25, SwordDance::start),
                spell("Guillotina Espectral", 24, 16, SteelSpells::guillotine),
                spell("Lluvia de Mil Hojas", 32, 26, BladeStorm::start),
                spell("Arsenal del Rey", 43, 45, RoyalArsenal::start),
                spell("Veredicto del Horizonte", 55, 38, SteelSpells::horizon),
                spell("Dominio de la Forja Infinita", 80, 95, InfiniteForge::start));
    }
}
