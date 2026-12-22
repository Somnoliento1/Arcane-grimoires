package com.arcanegrimoires.mixin;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerDataMixin implements GrimoireHolder {
    @Unique private final Progression arcane$progression = new Progression();

    @Unique private final com.arcanegrimoires.storage.DimensionalStorage arcane$storage = new com.arcanegrimoires.storage.DimensionalStorage();

    @Override public com.arcanegrimoires.storage.DimensionalStorage arcane$storage() { return arcane$storage; }

    @Override
    public Progression arcane$progression() { return arcane$progression; }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void arcane$save(CompoundTag tag, CallbackInfo ci) {
        tag.put("arcane_grimoires", arcane$progression.save());
        tag.put("arcane_grimoires_dimensional_storage", arcane$storage.save(((Player)(Object)this).registryAccess()));
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void arcane$load(CompoundTag tag, CallbackInfo ci) {
        arcane$storage.load(tag.getCompound("arcane_grimoires_dimensional_storage"), ((Player)(Object)this).registryAccess());
        if (tag.contains("arcane_grimoires")) {
            arcane$progression.load(tag.getCompound("arcane_grimoires"));
        }
    }
}
