package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.SpatialSpells;
import net.minecraft.core.particles.ParticleTypes;

final class StellarVoid extends AbstractGrimoire {
    StellarVoid() {
        super("stellar_void", "Vacío Estelar", Rarity.LEGENDARY, 0x977FFF, ParticleTypes.PORTAL,
                spell("Ruptura Espacial", 8, 2, AdvancedSpells::rupture),
                spell("Portal Bidireccional", 12, 8, SpatialSpells::portals),
                spell("Desvío Dimensional", 19, 18, SpatialSpells::deflect),
                spell("Gravedad Cero", 24, 16, SpatialSpells::zeroGravity),
                spell("Destierro Breve", 32, 26, SpatialSpells::exile),
                spell("Cuerpo Etéreo", 43, 45, SpatialSpells::ethereal),
                spell("Colapso de Singularidad", 55, 38, SpatialSpells::singularity),
                spell("Big Bang / Fin del Espacio", 80, 95, SpatialSpells::bigBang));
    }
}
