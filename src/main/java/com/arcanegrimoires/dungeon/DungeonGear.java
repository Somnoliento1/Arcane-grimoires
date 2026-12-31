package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.mob.YetiMantle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;

/** What the bosses leave at the end of their dungeons: a whole set of armour each, and a weapon. */
public final class DungeonGear {
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Pieces for each victory. Nobody receives one twice until they have them all. */
    private static final int SPOILS = 2;
    static final float DODGE = .15F;

    public static Item GLADIUS;
    public static Piece YETI_HELMET, YETI_LEGGINGS, YETI_BOOTS;
    public static Piece CHAMPION_HELMET, CHAMPION_CHESTPLATE, CHAMPION_LEGGINGS, CHAMPION_BOOTS;
    public static Piece RUPTURE_HELMET, RUPTURE_CHESTPLATE, RUPTURE_LEGGINGS, RUPTURE_BOOTS;

    private static final Map<DungeonKind, List<Piece>> BEASTS = new java.util.EnumMap<>(DungeonKind.class);

    private DungeonGear() {}

    static void register() {
        Supplier<Ingredient> hide = () -> Ingredient.of(item("yeti_hide"));
        var yeti = material("yeti_set", 3, 8, 6, 3, 15, SoundEvents.ARMOR_EQUIP_LEATHER, hide, 2, 0);
        var champion = material("champion", 3, 8, 6, 3, 22, SoundEvents.ARMOR_EQUIP_GOLD, () -> Ingredient.of(Items.GOLD_INGOT), 2.5F, 0);
        var rupture = material("rupture", 3, 8, 6, 3, 18, SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(Items.CRYING_OBSIDIAN), 3.5F, .1F);
        YETI_HELMET = piece("yeti_helmet", yeti, ArmorItem.Type.HELMET, DungeonKind.YETI, 36);
        YETI_LEGGINGS = piece("yeti_leggings", yeti, ArmorItem.Type.LEGGINGS, DungeonKind.YETI, 36);
        YETI_BOOTS = piece("yeti_boots", yeti, ArmorItem.Type.BOOTS, DungeonKind.YETI, 36);
        CHAMPION_HELMET = piece("champion_helmet", champion, ArmorItem.Type.HELMET, DungeonKind.GLADIATOR, 38);
        CHAMPION_CHESTPLATE = piece("champion_chestplate", champion, ArmorItem.Type.CHESTPLATE, DungeonKind.GLADIATOR, 38);
        CHAMPION_LEGGINGS = piece("champion_leggings", champion, ArmorItem.Type.LEGGINGS, DungeonKind.GLADIATOR, 38);
        CHAMPION_BOOTS = piece("champion_boots", champion, ArmorItem.Type.BOOTS, DungeonKind.GLADIATOR, 38);
        RUPTURE_HELMET = piece("rupture_helmet", rupture, ArmorItem.Type.HELMET, DungeonKind.HERALD, 42);
        RUPTURE_CHESTPLATE = piece("rupture_chestplate", rupture, ArmorItem.Type.CHESTPLATE, DungeonKind.HERALD, 42);
        RUPTURE_LEGGINGS = piece("rupture_leggings", rupture, ArmorItem.Type.LEGGINGS, DungeonKind.HERALD, 42);
        RUPTURE_BOOTS = piece("rupture_boots", rupture, ArmorItem.Type.BOOTS, DungeonKind.HERALD, 42);
        for (var beast : DungeonKind.values()) if (beast.beast != null) BEASTS.put(beast, BeastSets.pieces(beast));
        BeastSets.register();
        GLADIUS = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("champion_gladius"), new ChampionGladius());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
            pieces().forEach(entries::accept);
            entries.accept(GLADIUS);
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
            if (victim instanceof ServerPlayer player && source.getEntity() instanceof LivingEntity attacker && attacker != player && complete(player, DungeonKind.YETI))
                attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), player);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer player) || player == victim || !complete(player, DungeonKind.GLADIATOR)) return;
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 120, 0));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0));
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
            if (!(victim instanceof ServerPlayer player) || source.getEntity() == null || source.getEntity() == player || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                    || player.invulnerableTime > 10 || !complete(player, DungeonKind.HERALD) || player.getRandom().nextFloat() >= DODGE) return true;
            var level = player.serverLevel();
            // The rift swallows the whole blow, and whatever comes right behind it.
            player.invulnerableTime = 20;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY(.5), player.getZ(), 40, .4, .8, .4, .1);
            level.playSound(null, player, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, .8F, 1.5F);
            return false;
        });
    }

    private static Item item(String name) { return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id(name)); }

    static Holder<ArmorMaterial> material(String name, int head, int chest, int legs, int feet, int enchanting, Holder<SoundEvent> sound,
                                                  Supplier<Ingredient> repair, float toughness, float steadiness) {
        var id = ArcaneGrimoires.id(name);
        return Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, id, new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, head, ArmorItem.Type.CHESTPLATE, chest,
                ArmorItem.Type.LEGGINGS, legs, ArmorItem.Type.BOOTS, feet, ArmorItem.Type.BODY, 0), enchanting, sound, repair, List.of(new ArmorMaterial.Layer(id)), toughness, steadiness));
    }

    static Piece piece(String name, Holder<ArmorMaterial> material, ArmorItem.Type type, DungeonKind kind, int durability) {
        boolean epic = kind == DungeonKind.HERALD || kind.beast != null && kind.beast.tier.ordinal() > 1;
        var properties = new Item.Properties().rarity(epic ? Rarity.EPIC : Rarity.RARE).durability(type.getDurability(durability));
        return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(name), new Piece(material, type, epic || kind == DungeonKind.SALAMANDER ? properties.fireResistant() : properties, kind));
    }

    public static List<Piece> pieces() {
        var all = new ArrayList<>(List.of(YETI_HELMET, YETI_LEGGINGS, YETI_BOOTS, CHAMPION_HELMET, CHAMPION_CHESTPLATE, CHAMPION_LEGGINGS, CHAMPION_BOOTS,
                RUPTURE_HELMET, RUPTURE_CHESTPLATE, RUPTURE_LEGGINGS, RUPTURE_BOOTS));
        BEASTS.values().forEach(all::addAll);
        return all;
    }

    /** The five things of each boss, the weapon last. */
    static List<Item> spoils(DungeonKind kind) {
        return switch (kind) {
            case YETI -> List.of(YETI_HELMET, item("yeti_mantle"), YETI_LEGGINGS, YETI_BOOTS, item("glacier_breaker"));
            case GLADIATOR -> List.of(CHAMPION_HELMET, CHAMPION_CHESTPLATE, CHAMPION_LEGGINGS, CHAMPION_BOOTS, GLADIUS);
            // Its glaive falls by itself.
            case HERALD -> List.of(RUPTURE_HELMET, RUPTURE_CHESTPLATE, RUPTURE_LEGGINGS, RUPTURE_BOOTS);
            default -> {
                List<Item> all = new ArrayList<>(BEASTS.get(kind));
                all.add(com.arcanegrimoires.duel.BeastCall.fang(kind.beast));
                yield all;
            }
        };
    }

    /** Which pieces to give to someone who already has those of the mask. */
    static List<Integer> choose(int owned, int size, Random random) {
        var missing = new ArrayList<Integer>();
        for (int i = 0; i < size; i++) if ((owned & 1 << i) == 0) missing.add(i);
        if (missing.isEmpty()) return List.of(random.nextInt(size));
        Collections.shuffle(missing, random);
        return List.copyOf(missing.subList(0, Math.min(SPOILS, missing.size())));
    }

    static void award(ServerPlayer player, DungeonKind kind, DungeonLedger ledger) {
        var spoils = spoils(kind);
        int shift = kind.ordinal() * 5, owned = 0;
        var all = ledger.gear.computeIfAbsent(player.getUUID(), id -> new java.util.BitSet());
        for (int i = 0; i < 5; i++) if (all.get(shift + i)) owned |= 1 << i;
        for (int index : choose(owned, spoils.size(), new Random(player.getRandom().nextLong()))) {
            all.set(shift + index);
            var level = player.serverLevel();
            var drop = new ItemEntity(level, player.getX(), player.getY() + 1.2, player.getZ(), spoils.get(index).getDefaultInstance());
            drop.setTarget(player.getUUID());
            drop.setUnlimitedLifetime();
            drop.setInvulnerable(true);
            drop.setGlowingTag(true);
            drop.setPickUpDelay(20);
            level.addFreshEntity(drop);
        }
        ledger.setDirty();
    }

    /** Whether someone wears the four pieces of a boss. */
    public static boolean complete(LivingEntity wearer, DungeonKind kind) {
        for (var slot : WORN) {
            var item = wearer.getItemBySlot(slot).getItem();
            if (!(item instanceof Piece piece && piece.kind == kind || kind == DungeonKind.YETI && item instanceof YetiMantle)) return false;
        }
        return true;
    }

    public static final class Piece extends ArmorItem {
        public final DungeonKind kind;

        private Piece(Holder<ArmorMaterial> material, Type type, Properties properties, DungeonKind kind) {
            super(material, type, properties);
            this.kind = kind;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            tooltip(lines, kind);
        }
    }

    public static void tooltip(List<Component> lines, DungeonKind kind) {
        lines.add(Component.translatable("tooltip.arcane_grimoires.set." + kind.getSerializedName()).withStyle(style -> style.withColor(kind.color)));
        lines.add(Component.translatable("tooltip.arcane_grimoires.set." + kind.getSerializedName() + ".bonus").withStyle(ChatFormatting.GRAY));
    }
}