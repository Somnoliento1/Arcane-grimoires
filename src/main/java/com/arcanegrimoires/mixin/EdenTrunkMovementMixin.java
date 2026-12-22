package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.EdenTrunkCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(Entity.class)
abstract class EdenTrunkMovementMixin {
    @Inject(method = "collectColliders", at = @At("RETURN"), cancellable = true)
    private static void arcane$addEdenTrunks(Entity entity, Level level, List<VoxelShape> entities, AABB bounds,
                                           CallbackInfoReturnable<List<VoxelShape>> callback) {
        var vanilla = callback.getReturnValue();
        var shapes = EdenTrunkCollision.append(level, bounds, vanilla);
        if (shapes != vanilla) callback.setReturnValue(shapes);
    }
}
