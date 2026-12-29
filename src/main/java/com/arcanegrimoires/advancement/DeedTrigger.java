package com.arcanegrimoires.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

public final class DeedTrigger extends SimpleCriterionTrigger<DeedTrigger.Condition> {
    public record Condition(Optional<ContextAwarePredicate> player, Deed deed) implements SimpleInstance {
        public static final Codec<Condition> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Condition::player),
                Deed.CODEC.fieldOf("deed").forGetter(Condition::deed)).apply(fields, Condition::new));
    }

    @Override public Codec<Condition> codec() { return Condition.CODEC; }

    void trigger(ServerPlayer player, Deed deed) { trigger(player, condition -> condition.deed == deed); }
}
