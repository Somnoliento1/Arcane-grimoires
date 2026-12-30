package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.GravityCollapse;
import com.arcanegrimoires.magic.GravitySpells;
import com.arcanegrimoires.magic.GravityWell;
import com.arcanegrimoires.magic.Imbue;
import com.arcanegrimoires.magic.Plunge;
import com.arcanegrimoires.magic.RaisedGround;
import com.arcanegrimoires.magic.StoneOrbit;
import com.arcanegrimoires.magic.Weight;
import net.minecraft.core.particles.ParticleTypes;

final class SovereignGravity extends AbstractGrimoire {
    SovereignGravity() {
        super("sovereign_gravity", "Gravedad Soberana", Rarity.LEGENDARY, 0xAE78ED, ParticleTypes.REVERSE_PORTAL,
                spell("Pulso de Peso", 8, 8, Weight::pulse),
                spell("Vuelo Gravitacional", 12, 8, GravitySpells::flight),
                spell("Órbita Defensiva", 19, 18, StoneOrbit::start),
                spell("Inversión de Gravedad", 24, 16, RaisedGround::cast),
                spell("Presión de 100G", 32, 26, Plunge::cast),
                spell("Singularidad Personal", 43, 45, GravityWell::start),
                spell("Puño Soberano", 55, 38, Imbue::start),
                spell("Colapso Gravitacional Supremo", 80, 95, GravityCollapse::cast));
    }
}
