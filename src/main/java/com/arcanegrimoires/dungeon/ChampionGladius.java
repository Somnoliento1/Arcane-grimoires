package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Fast and short. Its right click spins the blade around everyone near, and the crowd loves it. */
final class ChampionGladius extends SwordItem {
    static final int RECHARGE = 12;
    private static final double REACH = 3.8;
    private static final float DAMAGE = 11;

    ChampionGladius() {
        super(Tiers.NETHERITE, new Item.Properties().rarity(Rarity.EPIC).attributes(SwordItem.createAttributes(Tiers.NETHERITE, 4, -2.1F)));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var stack = user.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (user.getCooldowns().isOnCooldown(this) || !SpellEffects.canAttack(user)) return InteractionResultHolder.fail(stack);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.consume(stack);
        var world = player.serverLevel();
        for (var target : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(REACH, 1, REACH),
                other -> SpellEffects.validTarget(player, other) && player.hasLineOfSight(other))) {
            Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1);
            if (away.length() > REACH + target.getBbWidth() / 2 || !target.hurt(player.damageSources().playerAttack(player), DAMAGE)) continue;
            target.knockback(.9, -away.x, -away.z);
        }
        for (int i = 0; i < 10; i++) {
            double angle = Mth.TWO_PI * i / 10;
            world.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX() + Math.cos(angle) * 2.4, player.getY(.55), player.getZ() + Math.sin(angle) * 2.4, 1, 0, 0, 0, 0);
        }
        world.playSound(null, player, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4F, .7F);
        world.playSound(null, player, SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.PLAYERS, .7F, 1.5F);
        if (!GrimoireHolder.of(player).cooldownBypass) player.getCooldowns().addCooldown(this, RECHARGE * 20);
        stack.hurtAndBreak(2, player, EquipmentSlot.MAINHAND);
        player.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("item.arcane_grimoires.champion_gladius.use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.arcane_grimoires.relic.recharge", RECHARGE).withStyle(ChatFormatting.DARK_GRAY));
    }
}