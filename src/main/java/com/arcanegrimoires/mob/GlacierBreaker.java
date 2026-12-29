package com.arcanegrimoires.mob;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.metallurgy.Metallurgy;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** A slow maul made from the yeti's horn. Its right click is the yeti's own leaping slam, paid with grimoire mana. */
public final class GlacierBreaker extends SwordItem {
    static final int MANA = 20;
    static final int COOLDOWN_TICKS = 200;
    static final double RADIUS = 5;
    static final float SLAM_DAMAGE = 14;
    private static final int LEAP_LIMIT = 100;
    private static final Tier TIER = new Tier() {
        @Override public int getUses() { return 1600; }
        @Override public float getSpeed() { return 8; }
        @Override public float getAttackDamageBonus() { return 4; }
        @Override public TagKey<Block> getIncorrectBlocksForDrops() { return BlockTags.INCORRECT_FOR_DIAMOND_TOOL; }
        @Override public int getEnchantmentValue() { return 14; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(Metallurgy.STEEL); }
    };
    /** When each leap began. Only the server uses it. */
    private static final Map<UUID, Long> LEAPS = new HashMap<>();

    GlacierBreaker() {
        super(TIER, new Item.Properties().rarity(Rarity.EPIC).attributes(SwordItem.createAttributes(TIER, 6, -3.1F)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (!player.onGround() || player.isInWater() || player.isPassenger() || !SpellEffects.canAttack(player)) return InteractionResultHolder.fail(stack);
        if (!(player instanceof ServerPlayer caster)) return InteractionResultHolder.consume(stack);
        var data = GrimoireHolder.of(caster);
        if (!data.assigned() || data.binding) return refuse(caster, stack, "message.arcane_grimoires.glacier_breaker.grimoire");
        if (data.mana < MANA) return refuse(caster, stack, "message.arcane_grimoires.glacier_breaker.mana");
        data.mana -= MANA;
        ArcaneNetwork.send(caster);
        if (!data.cooldownBypass) caster.getCooldowns().addCooldown(this, SpellEffects.cooldown(caster, COOLDOWN_TICKS));
        LEAPS.put(caster.getUUID(), level.getGameTime());
        Vec3 front = Vec3.directionFromRotation(0, caster.getYRot());
        caster.setDeltaMovement(front.x * .95, .85, front.z * .95);
        caster.hurtMarked = true;
        level.playSound(null, caster, SoundEvents.GOAT_LONG_JUMP, SoundSource.PLAYERS, 1.4F, .6F);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> refuse(ServerPlayer player, ItemStack stack, String reason) {
        player.displayClientMessage(Component.translatable(reason, MANA), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(level instanceof ServerLevel server) || !(holder instanceof ServerPlayer player)) return;
        Long start = LEAPS.get(player.getUUID());
        if (start == null) return;
        long flown = level.getGameTime() - start;
        if (flown < 0 || flown > LEAP_LIMIT || !player.isAlive() || player.isInWater() || player.isPassenger()
                || !SpellEffects.canAttack(player)) {
            LEAPS.remove(player.getUUID());
            return;
        }
        player.resetFallDistance();
        // It takes a round trip for the player's own client to leave the ground.
        if (flown < 8 || !player.onGround()) return;
        LEAPS.remove(player.getUUID());
        // Changing to another item in the air gives up the blow, not the soft landing.
        if (selected && player.getMainHandItem() == stack) slam(server, player, stack);
    }

    private static void slam(ServerLevel level, ServerPlayer player, ItemStack stack) {
        player.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, player, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, .8F);
        level.playSound(null, player, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.4F, .5F);
        BlockPos below = player.getOnPos();
        var ground = level.getBlockState(below);
        for (double radius : new double[]{RADIUS * .5, RADIUS}) for (int i = 0; i < 48; i++) {
            double angle = Mth.TWO_PI * i / 48;
            double x = player.getX() + Math.cos(angle) * radius, z = player.getZ() + Math.sin(angle) * radius;
            if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, player.getY() + .15, z, 2, .2, .1, .2, .15);
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, player.getY() + .3, z, 2, .2, .2, .2, .06);
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RADIUS, 1.5, RADIUS),
                candidate -> SpellEffects.validTarget(player, candidate) && player.hasLineOfSight(candidate))) {
            Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1);
            float damage = damageAt(away.length());
            if (damage <= 0 || !target.hurt(player.damageSources().playerAttack(player), damage)) continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2), player);
            target.knockback(.8, -away.x, -away.z);
        }
        stack.hurtAndBreak(2, player, EquipmentSlot.MAINHAND);
    }

    /** Full strength underfoot, 40 % at the rim, nothing beyond. */
    static float damageAt(double distance) {
        return distance > RADIUS ? 0 : (float) (SLAM_DAMAGE * (1 - .6 * distance / RADIUS));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("item.arcane_grimoires.glacier_breaker.slam", MANA, COOLDOWN_TICKS / 20).withStyle(ChatFormatting.AQUA));
    }
}
