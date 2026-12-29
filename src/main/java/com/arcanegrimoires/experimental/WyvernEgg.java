package com.arcanegrimoires.experimental;

import com.arcanegrimoires.advancement.Advancements;
import com.arcanegrimoires.advancement.Deed;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A wild egg stays dormant. Only the player who places a collected shell starts its clock. */
public final class WyvernEgg extends Entity {
    private static final EntityDataAccessor<Integer> ELEMENT = SynchedEntityData.defineId(WyvernEgg.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CRACKS = SynchedEntityData.defineId(WyvernEgg.class, EntityDataSerializers.INT);
    private static final String KEY = "message.arcane_grimoires.wyvern.";
    private UUID owner;
    private BlockPos nest;
    // Absolute server time keeps incubation independent of TPS, chunk loading and /time.
    private long hatchAt;

    private long remainingMillis() {
        return Math.clamp(hatchAt - System.currentTimeMillis(), 0L, WyvernBrood.INCUBATION_MS);
    }

    public WyvernEgg(EntityType<? extends WyvernEgg> type, Level world) { super(type, world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(ELEMENT, 0);
        data.define(CRACKS, 0);
    }

    public WyvernVariant variant() { return WyvernVariant.byIndex(entityData.get(ELEMENT)); }
    public int cracks() { return entityData.get(CRACKS); }
    @Override public boolean isPickable() { return isAlive(); }
    @Override public boolean isAttackable() { return level().isClientSide() || nest != null; }

    @Override public boolean hurt(DamageSource source, float damage) {
        // Only wild eggs can be broken. Breaking never also awards the collectible item.
        if (!(level() instanceof ServerLevel world) || nest == null || !isAlive() || damage <= 0
                || !(source.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !SpellEffects.canAttack(player) || !world.mayInteract(player, blockPosition())) return false;
        WyvernFlocks.eggDisturbed(world, nest, player);
        playSound(SoundEvents.SNIFFER_EGG_CRACK, 1F, .75F);
        world.sendParticles(ParticleTypes.CRIT, getX(), getY() + .5, getZ(), 12, .25, .3, .25, .06);
        discard();
        return true;
    }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public ItemStack getPickResult() { return new ItemStack(WyvernContent.EGGS.get(variant())); }

    static boolean place(ServerLevel world, BlockPos floor, WyvernVariant variant, BlockPos nest, Player player) {
        BlockPos pos = floor.above();
        if (!world.getWorldBorder().isWithinBounds(pos) || world.isOutsideBuildHeight(pos)
                || !world.getBlockState(floor).isFaceSturdy(world, floor, Direction.UP)) return false;
        var egg = WyvernContent.EGG.create(world);
        if (egg == null) return false;
        egg.moveTo(Vec3.atBottomCenterOf(pos), world.random.nextFloat() * 360, 0);
        if (!world.noCollision(egg) || world.containsAnyLiquid(egg.getBoundingBox())
                || !world.getEntitiesOfClass(WyvernEgg.class, egg.getBoundingBox()).isEmpty()) return false;
        egg.entityData.set(ELEMENT, variant.ordinal());
        egg.nest = nest;
        egg.owner = player == null ? null : player.getUUID();
        if (player != null) egg.hatchAt = System.currentTimeMillis() + WyvernBrood.INCUBATION_MS;
        if (!world.addFreshEntity(egg)) return false;
        if (player != null) {
            egg.playSound(SoundEvents.SNIFFER_EGG_PLOP, 1, .8F);
            egg.status(player);
        }
        return true;
    }

    private void status(Player player) {
        if (owner == null) player.displayClientMessage(Component.translatable(KEY + "steal"), true);
        else if (remainingMillis() == 0) player.displayClientMessage(Component.translatable(KEY + "more_space"), true);
        else player.displayClientMessage(Component.translatable(KEY + "incubating",
                (remainingMillis() + 999) / 1000), true);
    }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isAlive() || player.isSpectator() || !SpellEffects.canAttack(player)
                || !level().mayInteract(player, blockPosition())) return InteractionResult.FAIL;
        if (!(level() instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        if (owner != null && !owner.equals(player.getUUID())) {
            player.displayClientMessage(Component.translatable(KEY + "not_owner"), true);
        } else if (!player.isShiftKeyDown()) {
            status(player);
        } else if (player.getInventory().getFreeSlot() < 0 || !player.addItem(getPickResult())) {
            player.displayClientMessage(Component.translatable(KEY + "full"), true);
        } else {
            if (nest != null && player instanceof ServerPlayer thief) WyvernFlocks.eggDisturbed(world, nest, thief);
            player.displayClientMessage(Component.translatable(KEY + (owner == null ? "stolen" : "recovered")), true);
            playSound(SoundEvents.ITEM_PICKUP, .8F, .7F);
            discard();
        }
        return InteractionResult.CONSUME;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) return;
        // Follow the support if the bale is broken. Snow layers are valid nest cover.
        if (!onGround() || tickCount % 20 == 0) {
            double speed = Math.max(-1, getDeltaMovement().y - .08);
            move(MoverType.SELF, new Vec3(0, speed, 0));
            setDeltaMovement(0, onGround() ? 0 : speed, 0);
        }
        if (owner == null || !onGround() || isInWater()) return;
        long remaining = remainingMillis();
        int stage = (int) ((WyvernBrood.INCUBATION_MS - remaining) * 3 / WyvernBrood.INCUBATION_MS);
        boolean changed = stage != cracks();
        if (changed) {
            entityData.set(CRACKS, stage);
            playSound(SoundEvents.SNIFFER_EGG_CRACK, .85F, .85F + stage * .1F);
        }
        if (remaining > 0) {
            if (tickCount % 40 == 0) world.sendParticles(ParticleTypes.GLOW, getX(), getY() + .55,
                    getZ(), 2 + cracks(), .22, .28, .22, .015);
            return;
        }
        if (!changed && tickCount != 1 && tickCount % 20 != 0) return;

        var young = WyvernContent.TYPE.create(world);
        if (young == null) return;
        young.moveTo(position(), getYRot(), 0);
        young.finalizeSpawn(world, world.getCurrentDifficultyAt(blockPosition()), MobSpawnType.BREEDING, null);
        young.hatch(variant(), owner);
        if (!world.noCollision(young) || world.containsAnyLiquid(young.getBoundingBox()) || !world.addFreshEntity(young)) return;
        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + .5, getZ(), 18, .4, .3, .4, .035);
        playSound(SoundEvents.SNIFFER_EGG_HATCH, 1, 1.1F);
        Player player = world.getPlayerByUUID(owner);
        if (player != null) {
            player.displayClientMessage(Component.translatable(KEY + "hatched"), true);
            Advancements.done(player, Deed.HATCH);
        }
        discard();
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Element", variant().id);
        if (nest != null) tag.putLong("Nest", nest.asLong());
        if (owner != null) tag.putUUID("PlacedBy", owner);
        if (owner != null) tag.putLong("WyvernHatchAt", hatchAt);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(ELEMENT, WyvernVariant.fromId(tag.getString("Element")).ordinal());
        owner = tag.hasUUID("PlacedBy") ? tag.getUUID("PlacedBy") : null;
        nest = tag.contains("Nest") ? BlockPos.of(tag.getLong("Nest")) : null;
        hatchAt = owner == null ? 0 : WyvernBrood.hatchTime(tag, System.currentTimeMillis());
    }

    static final class Shell extends Item {
        private final WyvernVariant element;
        Shell(WyvernVariant variant) {
            super(new Item.Properties().stacksTo(1).fireResistant());
            element = variant;
        }

        @Override public InteractionResult useOn(UseOnContext use) {
            Player player = use.getPlayer();
            Level world = use.getLevel();
            var floor = use.getClickedPos();
            if (world.getBlockState(floor).is(Blocks.SNOW)) floor = floor.below();
            if (use.getClickedFace() != Direction.UP || player == null || !player.mayBuild()
                    || player.isSpectator() || !world.mayInteract(player, floor.above())) return InteractionResult.FAIL;
            if (world instanceof ServerLevel server) {
                if (!place(server, floor, element, null, player)) {
                    player.displayClientMessage(Component.translatable(KEY + "more_space"), true);
                    return InteractionResult.FAIL;
                }
                use.getItemInHand().consume(1, player);
            }
            return InteractionResult.sidedSuccess(world.isClientSide());
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            lines.add(Component.translatable(KEY + "egg_tip"));
        }
    }
}
