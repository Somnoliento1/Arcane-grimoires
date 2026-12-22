package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.SteelSpells;
import net.minecraft.core.particles.ParticleTypes;

final class PhantomSteel extends AbstractGrimoire {
    PhantomSteel() {
        super("phantom_steel", "Acero Fantasmal", Rarity.EPIC, 0xD6DDF7, ParticleTypes.CRIT,
                spell("Daga Voladora", 8, 2, AdvancedSpells::dagger),
                spell("Paso de Espada", 12, 8, SteelSpells::swordStep),
                spell("Danza de Escudos", 19, 18, SteelSpells::shields),
                spell("Guillotina Espectral", 24, 16, SteelSpells::guillotine),
                spell("Lluvia de Mil Hojas", 32, 26, SteelSpells::bladeRain),
                spell("Arsenal del Rey", 43, 45, SteelSpells::arsenal),
                spell("Juicio de la Excalibur", 55, 38, SteelSpells::excalibur),
                spell("Dominio de la Forja Infinita", 80, 95, SteelSpells::forge));
    }
}
