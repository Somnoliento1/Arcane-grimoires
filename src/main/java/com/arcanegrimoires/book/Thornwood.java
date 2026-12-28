package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.PlantSpells;
import com.arcanegrimoires.magic.ThornBeast;
import net.minecraft.core.particles.ParticleTypes;

final class Thornwood extends AbstractGrimoire {
    Thornwood() {
        super("thornwood", "Bosque Espinado", Rarity.RARE, 0x82CB52, ParticleTypes.SPORE_BLOSSOM_AIR,
                spell("Dardos de Espina", 8, 2, AdvancedSpells::thorns),
                spell("Liana Gancho", 11, 8, PlantSpells::grapple),
                spell("Capullo Regenerador", 19, 18, PlantSpells::cocoon),
                spell("Armadura de Madera Férrea", 30, 32, PlantSpells::ironwood),
                spell("Esporas Alucinógenas", 32, 26, PlantSpells::spores),
                spell("Raíces Estranguladoras", 42, 22, PlantSpells::roots),
                spell("Encarnación de la Bestia Espinada", 55, 80, ThornBeast::transform),
                spell("Jardín del Edén Perdido", 80, 95, PlantSpells::eden));
    }
}
