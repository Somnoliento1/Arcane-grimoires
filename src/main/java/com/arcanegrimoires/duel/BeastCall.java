package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** How a beast comes into the world, and the weapon that each one leaves. */
public final class BeastCall {
    private static final Map<Beast, Fang> FANGS = new EnumMap<>(Beast.class);

    private BeastCall() {}

    static void register() {
        for (Beast beast : Beast.values()) {
            var type = ArcaneEntities.BEASTS.get(beast);
            FabricDefaultAttributeRegistry.register(type, BeastEntity.createAttributes(beast));
            Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(beast.id + "_spawn_egg"), new SpawnEggItem(type, beast.color, 0x241C2E, new Item.Properties()));
            Fang fang = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("fang_" + beast.id), new Fang(beast));
            FANGS.put(beast, fang);
            ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));
            ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(fang));
        }
    }

    public static Item fang(Beast beast) { return FANGS.get(beast); }

    /** One that is about to rise, still outside the world. */
    public static BeastEntity raise(ServerLevel level, Beast beast, Vec3 at, float yaw) {
        BeastEntity body = ArcaneEntities.BEASTS.get(beast).create(level);
        if (body != null) { body.moveTo(at.x, at.y, at.z, yaw, 0); }
        return body;
    }

    /** Takes this long off every recharge of a bearer. */
    public static void hasten(ServerPlayer player, int ticks) { Relics.hasten(player, ticks); }

    private static Beast named(String id) { return Arrays.stream(Beast.values()).filter(beast -> beast.id.equals(id)).findFirst().orElse(null); }

    /** For testing. */
    public static boolean summon(ServerPlayer player, String id) {
        Beast beast = named(id);
        ServerLevel level = player.serverLevel();
        if (beast == null || level.getDifficulty() == Difficulty.PEACEFUL) { return false; }
        Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(11));
        BeastEntity body = raise(level, beast, at, Mth.wrapDegrees(player.getYRot() + 180));
        return body != null && level.addFreshEntity(body);
    }

    /** For testing: the beasts around do this next. */
    public static boolean perform(ServerPlayer player, String move) {
        return player.serverLevel().getEntitiesOfClass(BeastEntity.class, player.getBoundingBox().inflate(64)).stream().anyMatch(beast -> beast.perform(move));
    }

    public static List<String> moves(String id) {
        Beast beast = named(id);
        return beast == null ? List.of() : BeastMoves.of(beast).stream().map(BeastMoves.Move::name).toList();
    }

    /** The weapon of a beast. Its right click repeats one of its blows, for no mana. */
    private static final class Fang extends SwordItem {
        private static final int[] RECHARGE = {18, 24, 30, 36};
        private final Beast beast;

        private Fang(Beast beast) {
            super(Tiers.NETHERITE, new Properties().rarity(beast.tier.ordinal() > 1 ? Rarity.EPIC : Rarity.RARE).fireResistant()
                    .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3 + beast.tier.ordinal(), beast == Beast.TITAN ? -2.8F : beast == Beast.WOLF ? -2 : -2.4F)));
            this.beast = beast;
        }

        private int recharge() { return RECHARGE[beast.tier.ordinal()]; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND) { return InteractionResultHolder.pass(stack); }
            if (user.getCooldowns().isOnCooldown(this) || !SpellEffects.canAttack(user)) { return InteractionResultHolder.fail(stack); }
            if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
            var magic = new DuelMagic(player, beast.style, living -> SpellEffects.validTarget(player, living) && !(living instanceof net.minecraft.world.entity.decoration.ArmorStand));
            strike(magic, player);
            magic.sound(magic.voice(), player.position(), 1.2F, .8F);
            if (!GrimoireHolder.of(player).cooldownBypass) { player.getCooldowns().addCooldown(this, recharge() * 20); }
            player.swing(hand, true);
            return InteractionResultHolder.consume(stack);
        }

        /** Under whoever is being looked at, or where the look meets the ground. */
        private static Vec3 under(ServerPlayer player, DuelMagic magic, double reach) {
            var target = Relics.aimed(player, magic, reach);
            return target == null ? Relics.aimedFloor(player, magic, reach) : magic.ground(target.position());
        }

        private void strike(DuelMagic magic, ServerPlayer player) {
            Vec3 feet = player.position(), aim = Vec3.directionFromRotation(0, player.getYRot());
            switch (beast) {
                case SALAMANDER -> {
                    magic.line(feet, feet.add(aim.scale(12)), 1.2, 4, 10);
                    for (int i = 1; i <= 3; i++) { magic.zone(feet.add(aim.scale(i * 3.6)), 1.6, 6, 60, 2); }
                }
                case ROC -> magic.fan(player.getEyePosition().add(aim.scale(.6)), player.getLookAngle(), 5, .13, 1.3, 0, 7, Relics.aimed(player, magic, 24));
                case TITAN -> {
                    magic.circle(feet.add(aim.scale(3)), 3.2, 5, 12);
                    magic.wave(feet.add(aim.scale(3)), 9, 6, 6);
                }
                case LEVIATHAN -> magic.line(feet, feet.add(aim.scale(16)), 2.4, 7, 14);
                case BEHEMOTH -> Relics.dash(magic, player, aim, 10);
                case HYDRA -> {
                    Vec3 at = under(player, magic, 20);
                    magic.circle(at, 3.2, 6, 10, hit -> magic.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 50, 5));
                    magic.zone(at, 3.2, 8, 80, 3);
                }
                case DRAGON -> { for (int i = -1; i <= 1; i++) { magic.line(feet, feet.add(aim.yRot(i * .3F).scale(15)), 1.2, 5, 15); } }
                case WOLF -> {
                    var target = Relics.aimed(player, magic, 20);
                    if (target != null && magic.blink(player, target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(2)))) {
                        Vec3 way = target.position().subtract(player.position());
                        player.connection.teleport(player.getX(), player.getY(), player.getZ(), (float) Math.toDegrees(Mth.atan2(-way.x, way.z)), 0);
                        magic.sweep(way.multiply(1, 0, 1).normalize(), 5, 17);
                    } else { magic.sweep(aim, 5, 17); }
                }
                case SPHINX -> {
                    Vec3 at = under(player, magic, 22);
                    for (int i = 0; i < 6; i++) { magic.circle(at.add(new Vec3(3.4, 0, 0).yRot((float) (Math.PI / 3 * i))), 1.6, 4 + i * 2, 11); }
                    magic.circle(at, 3, 20, 18);
                    Relics.hasten(player, 60);
                }
                case SOVEREIGN -> {
                    Vec3 at = under(player, magic, 22);
                    magic.pull(at, 9, 24, .09);
                    magic.circle(at, 5, 26, 22);
                }
            }
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable("item.arcane_grimoires.fang_" + beast.id + ".use").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.arcane_grimoires.relic.recharge", recharge()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
