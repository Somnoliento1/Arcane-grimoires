package com.arcanegrimoires.boss;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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

import java.util.List;

public final class ExcaliburItem extends SwordItem {
    private static final int USE_TICKS = 72000;
    public static final int MIN_CHARGE = 8;
    public static final int FULL_CHARGE = 40;
    public static final int COOLDOWN_TICKS = 2400;

    ExcaliburItem() {
        super(Tiers.NETHERITE, new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 4, -2.4F)));
    }

    public static boolean isCharging(Player player) {
        return player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND
                && player.getUseItem().getItem() instanceof ExcaliburItem;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (!SpellEffects.canAttack(player) || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (syncCooldown(serverPlayer)) return InteractionResultHolder.fail(stack);
            sound(serverPlayer, SoundEvents.BEACON_POWER_SELECT, 1, .85F);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return USE_TICKS;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel) || !(user instanceof ServerPlayer player)) return;
        if (!SpellEffects.canAttack(player) || player.isSpectator()) {
            player.stopUsingItem();
            return;
        }
        int held = USE_TICKS - remaining;
        if (held == MIN_CHARGE) sound(player, SoundEvents.BEACON_ACTIVATE, 1.4F, .85F);
        if (held > MIN_CHARGE && held < FULL_CHARGE && held % 6 == 0) sound(player, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, .6F + .9F * held / FULL_CHARGE);
        // The foot comes down.
        if (held == 29) sound(player, SoundEvents.GENERIC_EXPLODE.value(), .5F, 1.3F);
        if (held == FULL_CHARGE) sound(player, SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.3F, .7F);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player)
                || !isCharging(player) || !player.isAlive() || player.isSpectator() || !SpellEffects.canAttack(player)
                || !player.getMainHandItem().is(this)) return;
        int held = USE_TICKS - remaining;
        if (held < MIN_CHARGE || syncCooldown(player)) return;

        if (!GrimoireHolder.of(player).cooldownBypass) {
            GrimoireHolder.of(player).excaliburReadyAt = clock(player) + COOLDOWN_TICKS;
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
        float power = Mth.clamp((held - MIN_CHARGE) / (float) (FULL_CHARGE - MIN_CHARGE), 0, 1);
        float damage = Mth.lerp(power, 12, ExcaliburBeam.FULL_DAMAGE);
        Vec3 from = player.getEyePosition().add(0, -.18, 0);
        Vec3 aim = player.getLookAngle().normalize();
        var scar = ExcaliburBeam.release(server, player, ArcaneVisuals.SaberEffect.PLAYER_BEAM, from, aim);
        Vec3 end = scar.end();
        double length = from.distanceTo(end);
        if (length < .1) return;
        var source = player.damageSources().indirectMagic(player, player);
        for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, ExcaliburBeam.bounds(from, end),
                candidate -> SpellEffects.validTarget(player, candidate))) {
            double along = target.getBoundingBox().getCenter().subtract(from).dot(aim);
            if (along >= 0 && along <= length
                    && ExcaliburBeam.reaches(target, from, scar) && target.hurt(source, damage)) {
                target.knockback(1.15, -aim.x, -aim.z);
            }
        }
    }

    /** Also for whoever holds it: the sounds that a player makes on the server are only for the others. */
    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, player.getSoundSource(), volume, pitch);
    }

    boolean syncCooldown(ServerPlayer player) {
        long remaining = GrimoireHolder.of(player).excaliburReadyAt - clock(player);
        if (remaining <= 0) return false;
        if (!player.getCooldowns().isOnCooldown(this)) {
            player.getCooldowns().addCooldown(this, (int) Math.min(remaining, COOLDOWN_TICKS));
        }
        return true;
    }

    private static long clock(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.arcane_grimoires.excalibur.beam"));
    }
}
