package com.arcanegrimoires.mixin;

import net.minecraft.client.model.AgeableListModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AgeableListModel.class)
public interface BabyProportions {
    @Accessor("scaleHead") boolean arcane$scaleHead();
    @Accessor("babyHeadScale") float arcane$babyHeadScale();
    @Accessor("babyBodyScale") float arcane$babyBodyScale();
}
