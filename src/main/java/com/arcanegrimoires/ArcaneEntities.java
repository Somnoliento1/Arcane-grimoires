package com.arcanegrimoires;

import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.magic.ShadowEcho;
import com.arcanegrimoires.magic.CarnivorousPlantEntity;
import com.arcanegrimoires.mob.GnomeEngineerEntity;
import com.arcanegrimoires.mob.HornedYetiEntity;
import com.arcanegrimoires.mob.SkeletonGladiatorEntity;
import com.arcanegrimoires.worldgen.GoblinEntity;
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
    public static final EntityType<GoblinEntity> GOBLIN = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("goblin"), EntityType.Builder.of(GoblinEntity::new, MobCategory.MONSTER)
                    .sized(.55F, 1.15F).clientTrackingRange(8).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":goblin"));
    public static final EntityType<SaberBossEntity> SABER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("saber"), EntityType.Builder.of(SaberBossEntity::new, MobCategory.MONSTER)
                    .sized(.6F, 1.85F).clientTrackingRange(10).updateInterval(2)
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

    private ArcaneEntities() {}

    static void register() {
        // Loading the holder registers the entity during the Fabric entrypoint.
    }
}

