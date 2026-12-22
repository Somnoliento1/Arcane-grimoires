package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.Chronostasis;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class ChronostasisTrackingMixin {
    @Shadow @Final private Entity entity;

    @WrapOperation(method = "broadcast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerPlayerConnection;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void arcane$retainTemporalMotion(ServerPlayerConnection connection, Packet<?> packet, Operation<Void> send) {
        if (!Chronostasis.retain(connection.getPlayer(), entity, packet)) { send.call(connection, packet); }
    }
}
