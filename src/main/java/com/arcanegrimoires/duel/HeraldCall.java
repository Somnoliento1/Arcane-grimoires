package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The horn that calls the Herald, and the glaive that it leaves. */
public final class HeraldCall {
    public static final Item ITEM = new Horn();
    public static final Item GLAIVE = new Glaive();
    private static final int RECHARGE = 40;

    private HeraldCall() {}

    static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.RUPTURE_HERALD, HeraldEntity.createAttributes());
        Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("rupture_horn"), ITEM);
        Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("relic_heraldo"), GLAIVE);
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(ITEM));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(GLAIVE));
    }

    /** Null when it is on its way, or the reason why it is not. */
    public static String summon(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL) { return "peaceful"; }
        if (!level.getEntitiesOfClass(HeraldEntity.class, player.getBoundingBox().inflate(128), HeraldEntity::isAlive).isEmpty()) { return "busy"; }
        HeraldEntity herald = ArcaneEntities.RUPTURE_HERALD.create(level);
        if (herald == null) { return "no_space"; }
        float yaw = Mth.wrapDegrees(player.getYRot() + 180);
        herald.moveTo(player.getX(), player.getY(), player.getZ(), yaw, 0);
        var magic = new DuelMagic(herald, null, living -> false);
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
        for (double distance : new double[]{9, 11, 7}) {
            for (int turn : new int[]{0, 1, -1, 2, -2, 3, -3, 4}) {
                Vec3 at = magic.standing(herald, player.position().add(ahead.yRot((float) (Math.PI / 4 * turn)).scale(distance)));
                if (at == null) { continue; }
                Vec3 face = player.position().subtract(at);
                herald.moveTo(at.x, at.y, at.z, (float) Math.toDegrees(Mth.atan2(-face.x, face.z)), 0);
                herald.arrive();
                return level.addFreshEntity(herald) ? null : "no_space";
            }
        }
        return "no_space";
    }

    /** One that is about to come out of its rift, still outside the world. */
    public static HeraldEntity raise(ServerLevel level, Vec3 at, float yaw) {
        HeraldEntity herald = ArcaneEntities.RUPTURE_HERALD.create(level);
        if (herald == null) { return null; }
        herald.moveTo(at.x, at.y, at.z, yaw, 0);
        herald.arrive();
        return herald;
    }

    /** For testing: the closest Herald does this next. */
    public static boolean perform(ServerPlayer player, String move) {
        return player.serverLevel().getEntitiesOfClass(HeraldEntity.class, player.getBoundingBox().inflate(64)).stream().anyMatch(herald -> herald.perform(move));
    }

    public static List<String> moves() { return HeraldMoves.ALL.stream().map(HeraldMoves.Move::name).toList(); }

    private static final class Horn extends Item {
        private Horn() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()); }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
            if (player.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
            // Looking for a sanctuary far away takes the server a moment.
            player.getCooldowns().addCooldown(this, 100);
            boolean woken = com.arcanegrimoires.dungeon.Dungeons.wake(player);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(6).value(), SoundSource.PLAYERS, 4, .7F);
            if (woken) { stack.consume(1, player); }
            return InteractionResultHolder.consume(stack);
        }

        @Override public boolean isFoil(ItemStack stack) { return true; }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.arcane_grimoires.rupture_horn.lore").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            lines.add(Component.translatable("item.arcane_grimoires.rupture_horn.use").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Its right click cuts the world twice over the same line, for no mana. */
    private static final class Glaive extends SwordItem {
        private Glaive() {
            super(Tiers.NETHERITE, new Properties().rarity(Rarity.EPIC).fireResistant().attributes(SwordItem.createAttributes(Tiers.NETHERITE, 7, -2.6F)));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND) { return InteractionResultHolder.pass(stack); }
            if (user.getCooldowns().isOnCooldown(this) || !SpellEffects.canAttack(user)) { return InteractionResultHolder.fail(stack); }
            if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
            var magic = new DuelMagic(player, null, living -> SpellEffects.validTarget(player, living) && !(living instanceof net.minecraft.world.entity.decoration.ArmorStand));
            Vec3 aim = Vec3.directionFromRotation(0, player.getYRot());
            magic.wound(player.position(), player.position().add(aim.scale(18)), 1.3, 5, 20);
            magic.sound(magic.voice(), player.position(), 1.2F, .8F);
            if (!GrimoireHolder.of(player).cooldownBypass) { player.getCooldowns().addCooldown(this, RECHARGE * 20); }
            player.swing(hand, true);
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable("item.arcane_grimoires.relic_heraldo.use").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.arcane_grimoires.relic.recharge", RECHARGE).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
