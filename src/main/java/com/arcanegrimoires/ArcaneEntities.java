package com.arcanegrimoires;

import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.magic.ShadowEcho;
import com.arcanegrimoires.magic.BoundSpirit;
import com.arcanegrimoires.magic.CarnivorousPlantEntity;
import com.arcanegrimoires.mob.GnomeEngineerEntity;
import com.arcanegrimoires.mob.HornedYetiEntity;
import com.arcanegrimoires.mob.SkeletonGladiatorEntity;
import com.arcanegrimoires.worldgen.GoblinEntity;
import com.arcanegrimoires.worldgen.GoblinShamanEntity;
import com.arcanegrimoires.magic.CorruptedMageEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ArcaneEntities {
    public static final EntityType<CorruptedMageEntity> CORRUPTED_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("corrupted_mage"), EntityType.Builder.of(CorruptedMageEntity::new,MobCategory.MONSTER)
                    .sized(.6F,1.95F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID+":corrupted_mage"));
    public static final EntityType<com.arcanegrimoires.magic.AshMageEntity> ASH_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("ash_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.AshMageEntity::new, MobCategory.MONSTER)
                    .sized(.65F, 2).fireImmune().clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":ash_mage"));
    public static final EntityType<com.arcanegrimoires.magic.StoneMageEntity> STONE_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("stone_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.StoneMageEntity::new, MobCategory.MONSTER)
                    .sized(.95F, 2.4F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":stone_mage"));
    public static final EntityType<com.arcanegrimoires.magic.ThunderMageEntity> THUNDER_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("thunder_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.ThunderMageEntity::new, MobCategory.MONSTER)
                    .sized(.6F, 2.05F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":thunder_mage"));
    public static final EntityType<com.arcanegrimoires.magic.GaleMageEntity> GALE_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("gale_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.GaleMageEntity::new, MobCategory.MONSTER)
                    .sized(.6F, 2).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":gale_mage"));
    public static final EntityType<com.arcanegrimoires.magic.ThornMageEntity> THORN_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("thorn_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.ThornMageEntity::new, MobCategory.MONSTER)
                    .sized(.75F, 2.2F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":thorn_mage"));
    public static final EntityType<com.arcanegrimoires.magic.FrostMageEntity> FROST_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("frost_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.FrostMageEntity::new, MobCategory.MONSTER)
                    .sized(.7F, 2.2F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":frost_mage"));
    public static final EntityType<com.arcanegrimoires.magic.ShadowMageEntity> SHADOW_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("shadow_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.ShadowMageEntity::new, MobCategory.MONSTER)
                    .sized(.65F, 2.1F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":shadow_mage"));
    public static final EntityType<com.arcanegrimoires.magic.SteelMageEntity> STEEL_MAGE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("steel_mage"), EntityType.Builder.of(com.arcanegrimoires.magic.SteelMageEntity::new, MobCategory.MONSTER)
                    .sized(.75F, 2.1F).clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":steel_mage"));
    public static final EntityType<GoblinEntity> GOBLIN = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("goblin"), EntityType.Builder.of(GoblinEntity::new, MobCategory.MONSTER)
                    .sized(.55F, 1.15F).clientTrackingRange(8).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":goblin"));
    public static final EntityType<GoblinShamanEntity> GOBLIN_SHAMAN = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("goblin_shaman"), EntityType.Builder.of(GoblinShamanEntity::new, MobCategory.MONSTER)
                    .sized(.6F, 1.35F).eyeHeight(.95F).clientTrackingRange(8).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":goblin_shaman"));
    public static final EntityType<SaberBossEntity> SABER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("saber"), EntityType.Builder.of(SaberBossEntity::new, MobCategory.MONSTER)
                    .sized(.6F, 1.85F).clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":saber"));
    public static final EntityType<GrimoireRitualEntity> RITUAL = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("grimoire_ritual"),
            EntityType.Builder.<GrimoireRitualEntity>of(GrimoireRitualEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F).noSave().noSummon().clientTrackingRange(12).updateInterval(20)
                    .build(ArcaneGrimoires.ID + ":grimoire_ritual"));
    public static final EntityType<ShadowEcho> SHADOW = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("shadow_echo"),
            EntityType.Builder.<ShadowEcho>of(ShadowEcho::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).noSave().noSummon().clientTrackingRange(8)
                    .build(ArcaneGrimoires.ID + ":shadow_echo"));

    public static final EntityType<com.arcanegrimoires.magic.SurfBoardEntity> SURF_BOARD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("surf_board"),
            EntityType.Builder.<com.arcanegrimoires.magic.SurfBoardEntity>of(com.arcanegrimoires.magic.SurfBoardEntity::new, MobCategory.MISC)
                    .sized(1.05F,.20F).noSummon().clientTrackingRange(12).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":surf_board"));

    public static final EntityType<BoundSpirit> SPIRIT = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("bound_spirit"), EntityType.Builder.<BoundSpirit>of(BoundSpirit::new, MobCategory.MISC)
                    .sized(.58F, .62F).noSave().noSummon().clientTrackingRange(8).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":bound_spirit"));
    public static final EntityType<CarnivorousPlantEntity> CARNIVOROUS_PLANT = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("carnivorous_plant"), EntityType.Builder.<CarnivorousPlantEntity>of(CarnivorousPlantEntity::new, MobCategory.MISC)
                    .sized(1.68F, 2).noSave().noSummon().clientTrackingRange(12).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":carnivorous_plant"));

    public static final EntityType<SkeletonGladiatorEntity> SKELETON_GLADIATOR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("skeleton_gladiator"), EntityType.Builder.of(SkeletonGladiatorEntity::new, MobCategory.MONSTER)
                    .sized(.7F, 2.1F).eyeHeight(1.8F).clientTrackingRange(8)
                    .build(ArcaneGrimoires.ID + ":skeleton_gladiator"));

    public static final EntityType<GnomeEngineerEntity> GNOME_ENGINEER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("gnome_engineer"), EntityType.Builder.of(GnomeEngineerEntity::new, MobCategory.CREATURE)
                    .sized(.7F, 1.4F).eyeHeight(.97F).clientTrackingRange(8)
                    .build(ArcaneGrimoires.ID + ":gnome_engineer"));

    public static final EntityType<HornedYetiEntity> HORNED_YETI = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("horned_yeti"), EntityType.Builder.of(HornedYetiEntity::new, MobCategory.MONSTER)
                    .sized(2.8F, 4.4F).eyeHeight(3).immuneTo(net.minecraft.world.level.block.Blocks.POWDER_SNOW).clientTrackingRange(10)
                    .build(ArcaneGrimoires.ID + ":horned_yeti"));

    public static final EntityType<com.arcanegrimoires.magic.TerracottaColossus> TERRACOTTA_COLOSSUS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("terracotta_colossus"), EntityType.Builder.<com.arcanegrimoires.magic.TerracottaColossus>of(
                    com.arcanegrimoires.magic.TerracottaColossus::new, MobCategory.MISC)
                    .sized(1.5F, 2.95F).eyeHeight(2.7F).noSave().noSummon().fireImmune().clientTrackingRange(10).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":terracotta_colossus"));

    public static final EntityType<com.arcanegrimoires.mob.GladiatorChampionEntity> GLADIATOR_CHAMPION = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("gladiator_champion"), EntityType.Builder.of(com.arcanegrimoires.mob.GladiatorChampionEntity::new, MobCategory.MONSTER)
                    .sized(.9F, 2.8F).eyeHeight(2.4F).clientTrackingRange(10)
                    .build(ArcaneGrimoires.ID + ":gladiator_champion"));

    public static final EntityType<com.arcanegrimoires.coliseum.GladiatorNetEntity> GLADIATOR_NET = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("gladiator_net"),
            EntityType.Builder.<com.arcanegrimoires.coliseum.GladiatorNetEntity>of(com.arcanegrimoires.coliseum.GladiatorNetEntity::new, MobCategory.MISC)
                    .sized(.8F, .5F).noSave().noSummon().clientTrackingRange(8).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":gladiator_net"));

    public static final EntityType<com.arcanegrimoires.workshop.GearGrenadeEntity> GEAR_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("gear_grenade"),
            EntityType.Builder.<com.arcanegrimoires.workshop.GearGrenadeEntity>of(com.arcanegrimoires.workshop.GearGrenadeEntity::new, MobCategory.MISC)
                    .sized(.3F, .3F).noSave().noSummon().clientTrackingRange(4).updateInterval(10)
                    .build(ArcaneGrimoires.ID + ":gear_grenade"));

    public static final EntityType<com.arcanegrimoires.workshop.GrappleHookEntity> GRAPPLE_HOOK = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("grapple_hook"),
            EntityType.Builder.<com.arcanegrimoires.workshop.GrappleHookEntity>of(com.arcanegrimoires.workshop.GrappleHookEntity::new, MobCategory.MISC)
                    .sized(.3F, .3F).noSave().noSummon().clientTrackingRange(6).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":grapple_hook"));

    public static final EntityType<com.arcanegrimoires.workshop.PocketTurretEntity> POCKET_TURRET = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("pocket_turret"),
            EntityType.Builder.<com.arcanegrimoires.workshop.PocketTurretEntity>of(com.arcanegrimoires.workshop.PocketTurretEntity::new, MobCategory.MISC)
                    .sized(.7F, 1.1F).eyeHeight(.84F).noSave().noSummon().clientTrackingRange(6).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":pocket_turret"));

    /** A guardian belongs to its duel: it is not saved, and without a challenger it leaves. */
    public static final EntityType<com.arcanegrimoires.duel.GuardianEntity> GUARDIAN = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("guardian"), EntityType.Builder.<com.arcanegrimoires.duel.GuardianEntity>of(com.arcanegrimoires.duel.GuardianEntity::new, MobCategory.MONSTER)
                    .sized(.8F, 2.3F).eyeHeight(2).noSave().noSummon().fireImmune().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":guardian"));

    public static final EntityType<com.arcanegrimoires.duel.HeraldEntity> RUPTURE_HERALD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("rupture_herald"), EntityType.Builder.of(com.arcanegrimoires.duel.HeraldEntity::new, MobCategory.MONSTER)
                    .sized(1.7F, 4.8F).eyeHeight(4.1F).fireImmune().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":rupture_herald"));

    public static final EntityType<com.arcanegrimoires.duel.ScribeEntity> CORRUPTED_SCRIBE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("corrupted_scribe"), EntityType.Builder.of(com.arcanegrimoires.duel.ScribeEntity::new, MobCategory.MONSTER)
                    .sized(.75F, 2.3F).eyeHeight(2).fireImmune().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":corrupted_scribe"));

    public static final EntityType<com.arcanegrimoires.duel.ScribeEchoEntity> SCRIBE_ECHO = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("scribe_echo"), EntityType.Builder.<com.arcanegrimoires.duel.ScribeEchoEntity>of(com.arcanegrimoires.duel.ScribeEchoEntity::new, MobCategory.MONSTER)
                    .sized(.9F, 2).eyeHeight(1.4F).noSave().noSummon().fireImmune().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":scribe_echo"));

    public static final EntityType<com.arcanegrimoires.duel.DuelBoltEntity> DUEL_BOLT = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("duel_bolt"), EntityType.Builder.<com.arcanegrimoires.duel.DuelBoltEntity>of(com.arcanegrimoires.duel.DuelBoltEntity::new, MobCategory.MISC)
                    .sized(.4F, .4F).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":duel_bolt"));

    public static final EntityType<com.arcanegrimoires.coliseum.ColossusEntity> COLOSSUS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("colossus"), EntityType.Builder.of(com.arcanegrimoires.coliseum.ColossusEntity::new, MobCategory.MONSTER)
                    .sized(3.8F, 7).eyeHeight(5).fireImmune().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":colossus"));

    public static final EntityType<com.arcanegrimoires.coliseum.ColossusPartEntity> COLOSSUS_PART = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("colossus_part"),
            EntityType.Builder.<com.arcanegrimoires.coliseum.ColossusPartEntity>of(com.arcanegrimoires.coliseum.ColossusPartEntity::new, MobCategory.MISC)
                    .sized(2.5F, 2.3F).fireImmune().noSave().noSummon().clientTrackingRange(10).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":colossus_part"));

    public static final EntityType<com.arcanegrimoires.coliseum.ColossusBoulderEntity> COLOSSUS_BOULDER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("colossus_boulder"),
            EntityType.Builder.<com.arcanegrimoires.coliseum.ColossusBoulderEntity>of(com.arcanegrimoires.coliseum.ColossusBoulderEntity::new, MobCategory.MISC)
                    .sized(1.7F, 1.7F).noSave().noSummon().clientTrackingRange(8).updateInterval(1)
                    .build(ArcaneGrimoires.ID + ":colossus_boulder"));

    public static final EntityType<com.arcanegrimoires.mob.GrimoireMimicEntity> GRIMOIRE_MIMIC = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("grimoire_mimic"), EntityType.Builder.of(com.arcanegrimoires.mob.GrimoireMimicEntity::new, MobCategory.MONSTER)
                    .sized(.95F, .9F).eyeHeight(.6F).clientTrackingRange(8)
                    .build(ArcaneGrimoires.ID + ":grimoire_mimic"));

    /** The ten beasts share a body. */
    public static final java.util.Map<com.arcanegrimoires.duel.Beast, EntityType<com.arcanegrimoires.duel.BeastEntity>> BEASTS = beasts();

    private static java.util.Map<com.arcanegrimoires.duel.Beast, EntityType<com.arcanegrimoires.duel.BeastEntity>> beasts() {
        var types = new java.util.EnumMap<com.arcanegrimoires.duel.Beast, EntityType<com.arcanegrimoires.duel.BeastEntity>>(com.arcanegrimoires.duel.Beast.class);
        for (var beast : com.arcanegrimoires.duel.Beast.values()) {
            types.put(beast, Registry.register(BuiltInRegistries.ENTITY_TYPE, ArcaneGrimoires.id(beast.id),
                    EntityType.Builder.<com.arcanegrimoires.duel.BeastEntity>of((type, level) -> new com.arcanegrimoires.duel.BeastEntity(type, level, beast), MobCategory.MONSTER)
                            .sized(beast.width, beast.height).eyeHeight(beast.height * .8F).fireImmune().clientTrackingRange(10).updateInterval(1)
                            .build(ArcaneGrimoires.ID + ":" + beast.id)));
        }
        return types;
    }

    private ArcaneEntities() {}

    static void register() {
        // Loading the holder registers the entity during the Fabric entrypoint.
    }
}

