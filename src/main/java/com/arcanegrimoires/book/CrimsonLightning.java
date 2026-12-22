package com.arcanegrimoires.book;

import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.LightningSpells;
import net.minecraft.core.particles.ParticleTypes;

final class CrimsonLightning extends AbstractGrimoire {
    CrimsonLightning() {
        super("crimson_lightning", "Relámpago Carmesí", Rarity.RARE, 0xFF4757, ParticleTypes.ELECTRIC_SPARK,
                spell("Descarga en Cadena", 8, 2, AdvancedSpells::chain),
                spell("Destello Instantáneo", 12, 8, LightningSpells::blink),
                spell("Campo Electromagnético", 19, 18, LightningSpells::shield),
                spell("Lanzas de Trueno", 24, 16, LightningSpells::javelins),
                spell("Sobrecarga Neural", 32, 26, LightningSpells::overload),
                spell("Modo Dios del Trueno", 43, 45, LightningSpells::thunderGod),
                spell("Juicio Celestial", 55, 38, LightningSpells::judgment),
                spell("Tormenta Apocalíptica", 80, 95, LightningSpells::storm));
    }
}
