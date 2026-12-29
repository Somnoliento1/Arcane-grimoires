package com.arcanegrimoires.mixin;

import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(QuadrupedModel.class)
public interface QuadrupedParts {
    @Accessor("head") ModelPart arcane$head();
    @Accessor("body") ModelPart arcane$body();
    @Accessor("rightHindLeg") ModelPart arcane$rightHindLeg();
    @Accessor("leftHindLeg") ModelPart arcane$leftHindLeg();
    @Accessor("rightFrontLeg") ModelPart arcane$rightFrontLeg();
    @Accessor("leftFrontLeg") ModelPart arcane$leftFrontLeg();
}
