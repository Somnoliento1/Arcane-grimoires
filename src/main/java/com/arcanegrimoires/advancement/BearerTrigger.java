package com.arcanegrimoires.advancement;

import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.page.ForbiddenPage;
import com.arcanegrimoires.page.PageLedger;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/** What a bearer has already become. Every number is a minimum, and an empty condition only asks for a grimoire. */
public final class BearerTrigger extends SimpleCriterionTrigger<BearerTrigger.Condition> {
    public record Condition(Optional<ContextAwarePredicate> player, int level, int duels, int pagesOpened, int pagesMastered,
                            int charms, boolean dual, boolean realityRift) implements SimpleInstance {
        public static final Codec<Condition> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Condition::player),
                Codec.INT.optionalFieldOf("level", 1).forGetter(Condition::level),
                Codec.INT.optionalFieldOf("duels", 0).forGetter(Condition::duels),
                Codec.INT.optionalFieldOf("pages_opened", 0).forGetter(Condition::pagesOpened),
                Codec.INT.optionalFieldOf("pages_mastered", 0).forGetter(Condition::pagesMastered),
                Codec.INT.optionalFieldOf("charms", 0).forGetter(Condition::charms),
                Codec.BOOL.optionalFieldOf("dual", false).forGetter(Condition::dual),
                Codec.BOOL.optionalFieldOf("reality_rift", false).forGetter(Condition::realityRift)).apply(fields, Condition::new));

        public boolean met(Progression data) {
            return data.assigned() && !data.binding && data.level >= level && data.duelsWon.size() >= duels
                    && Integer.bitCount(data.charms()) >= charms && (!dual || data.dual()) && (!realityRift || data.realityRift)
                    && pages(data, PageLedger.Stage.TRIAL) >= pagesOpened && pages(data, PageLedger.Stage.ORIGINAL) >= pagesMastered;
        }

        private static long pages(Progression data, PageLedger.Stage from) {
            return Arrays.stream(ForbiddenPage.values()).filter(page -> data.pages.stage(page).compareTo(from) >= 0).count();
        }
    }

    @Override public Codec<Condition> codec() { return Condition.CODEC; }

    void trigger(ServerPlayer player, Progression data) { trigger(player, condition -> condition.met(data)); }
}
