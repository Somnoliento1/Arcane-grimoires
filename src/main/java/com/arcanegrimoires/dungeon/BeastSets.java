package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.duel.BeastCall;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** The armour of the ten beasts, and what each one gives to whoever wears it whole. */
final class BeastSets {
    /** Protection of the four pieces, durability and toughness for each rarity. */
    private static final int[][] GUARD = {{2, 7, 6, 2, 28}, {3, 8, 6, 3, 33}, {3, 8, 6, 3, 38}, {3, 8, 6, 3, 42}};
    private static final float[] TOUGH = {1, 2, 3, 3.5F};
    /** Longer than the wait between two reminders, and night vision blinks when it has less than ten seconds left. */
    private static final int REMINDER = 40, LASTS = 260;
    private static final int HASTE = 40;

    private BeastSets() {}

    static List<DungeonGear.Piece> pieces(DungeonKind kind) {
        int tier = kind.beast.tier.ordinal();
        int[] guard = GUARD[tier];
        Supplier<Ingredient> repair = () -> Ingredient.of(mends(kind));
        var material = DungeonGear.material(kind.beast.id + "_set", guard[0], guard[1], guard[2], guard[3], 15 + 2 * tier,
                tier > 1 ? SoundEvents.ARMOR_EQUIP_NETHERITE : SoundEvents.ARMOR_EQUIP_DIAMOND, repair, TOUGH[tier], tier == 3 ? .1F : 0);
        return List.of(DungeonGear.piece(kind.beast.id + "_helmet", material, ArmorItem.Type.HELMET, kind, guard[4]),
                DungeonGear.piece(kind.beast.id + "_chestplate", material, ArmorItem.Type.CHESTPLATE, kind, guard[4]),
                DungeonGear.piece(kind.beast.id + "_leggings", material, ArmorItem.Type.LEGGINGS, kind, guard[4]),
                DungeonGear.piece(kind.beast.id + "_boots", material, ArmorItem.Type.BOOTS, kind, guard[4]));
    }

    private static Item mends(DungeonKind kind) {
        return switch (kind) {
            case SALAMANDER -> Items.MAGMA_CREAM;
            case ROC -> Items.FEATHER;
            case TITAN -> Items.HONEYCOMB;
            case LEVIATHAN -> Items.PRISMARINE_SHARD;
            case BEHEMOTH -> Items.COPPER_INGOT;
            case HYDRA -> Items.SLIME_BALL;
            case DRAGON -> Items.BLUE_ICE;
            case WOLF -> Items.AMETHYST_SHARD;
            case SPHINX -> Items.GOLD_INGOT;
            default -> Items.POPPED_CHORUS_FRUIT;
        };
    }

    /** The beast whose whole armour someone wears, or null. */
    private static DungeonKind worn(LivingEntity wearer) {
        return wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem() instanceof DungeonGear.Piece piece && piece.kind.beast != null
                && DungeonGear.complete(wearer, piece.kind) ? piece.kind : null;
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % REMINDER != 0) return;
            for (var player : server.getPlayerList().getPlayers()) {
                var kind = worn(player);
                if (kind == null || !player.isAlive()) continue;
                boolean hurt = player.getHealth() <= player.getMaxHealth() / 2;
                switch (kind) {
                    case SALAMANDER -> give(player, MobEffects.FIRE_RESISTANCE, 0);
                    case ROC -> give(player, MobEffects.JUMP, 1);
                    case TITAN -> { if (hurt) give(player, MobEffects.DAMAGE_RESISTANCE, 0); }
                    case LEVIATHAN -> { give(player, MobEffects.WATER_BREATHING, 0); give(player, MobEffects.DOLPHINS_GRACE, 0); }
                    // Shorter than the others: it would beat without end if it started again every time.
                    case HYDRA -> { if (hurt && !player.hasEffect(MobEffects.REGENERATION)) player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false, true)); }
                    case WOLF -> { give(player, MobEffects.NIGHT_VISION, 0); give(player, MobEffects.MOVEMENT_SPEED, 0); }
                    case SOVEREIGN -> give(player, MobEffects.DAMAGE_RESISTANCE, 0);
                    default -> {}
                }
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
                !(source.is(DamageTypeTags.IS_FALL) && victim instanceof ServerPlayer player && worn(player) == DungeonKind.ROC));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
            if (!(source.getEntity() instanceof ServerPlayer player) || player == victim || !victim.isAlive()) return;
            var kind = worn(player);
            if (kind == DungeonKind.BEHEMOTH) victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), player);
            if (kind == DungeonKind.DRAGON) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), player);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
            if (source.getEntity() instanceof ServerPlayer player && player != victim && worn(player) == DungeonKind.SPHINX) BeastCall.hasten(player, HASTE);
        });
    }

    private static void give(ServerPlayer player, Holder<MobEffect> effect, int power) { player.addEffect(new MobEffectInstance(effect, LASTS, power, true, false, true)); }
}
