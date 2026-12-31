package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.metallurgy.IndustrialFurnaceEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

/** Utility effects are separate from the full-bond combat bonuses. */
public final class BookUtility {
    private BookUtility() {}
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static final Map<BlockEntity, Long> EXTRA_TICKS = new WeakHashMap<>();
    private static final TagKey<Block> ORE_BLOCKS=TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:ores"));
    private static final TagKey<Item> RAW = TagKey.create(Registries.ITEM,ResourceLocation.parse("c:raw_materials"));
    private static final TagKey<Item> ORES = TagKey.create(Registries.ITEM,ResourceLocation.parse("c:ores"));

    private static final class Session {
        String book = "";
        int ticks, heat;
        ItemStack cooking = ItemStack.EMPTY;
        boolean main;
        Vec3 previous;
        MobEffectInstance haste, vision, dolphin;
        final List<BlockPos> machines = new ArrayList<>();
        BlockPos scanned;
        ResourceKey<Level> dimension;
    }

    public static boolean active(Entity entity, String book) {
        if (!(entity instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()) return false;
        var d=GrimoireHolder.of(p);
        return d.assigned() && !d.binding && d.activeBook().id.equals(book) && d.bond().utilityActive();
    }

    public static void register() {
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> {
            var p=handler.player;
            var s=SESSIONS.remove(p);
            if (s==null) return;
            effect(p,MobEffects.NIGHT_VISION,s.vision,false,230);
            effect(p,MobEffects.DIG_SPEED,s.haste,false,16);
            effect(p,MobEffects.DOLPHINS_GRACE,s.dolphin,false,16);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target,source,amount) ->
                !(source.is(DamageTypes.FREEZE) && active(target,"ash_flame"))
                && !(source.is(DamageTypeTags.IS_FALL) && active(target,"sovereign_gravity"))
                && !(source.getEntity() instanceof Bee && active(target,"thornwood")));
    }

    public static boolean dark(Player p) {
        return p.level().isNight() || p.level().getMaxLocalRawBrightness(p.blockPosition()) < 7;
    }

    public static boolean enchanted(ServerPlayer p, ItemStack stack, ResourceKey<Enchantment> key) {
        return EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(key),stack)>0;
    }

    public static boolean stone(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
                || state.is(ORE_BLOCKS)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }

    public static boolean bookInHand(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ArcaneGrimoires.id("grimoire_stellar_void"));
    }

    public static ItemStack smelt(Level world,ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged() || stack.isEnchanted()) return ItemStack.EMPTY;
        var input=new SingleRecipeInput(stack.copyWithCount(1));
        var match=world.getRecipeManager().getRecipeFor(RecipeType.SMELTING,input,world);
        if (match.isEmpty()) return ItemStack.EMPTY;
        ItemStack result=match.get().value().assemble(input,world.registryAccess());
        boolean food=result.has(DataComponents.FOOD);
        boolean mineral=stack.is(RAW) || stack.is(ORES) || stack.is(Items.RAW_IRON)
                || stack.is(Items.RAW_GOLD) || stack.is(Items.RAW_COPPER)
                || stack.is(Items.ANCIENT_DEBRIS)
                || stack.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().is(ORE_BLOCKS);
        return food || mineral ? result : ItemStack.EMPTY;
    }

    public static void use(ServerPlayer p) {
        if (!p.isShiftKeyDown() || p.containerMenu!=p.inventoryMenu) return;
        var d=GrimoireHolder.of(p);
        var held=p.getMainHandItem();
        if (active(p,"stellar_void") && (bookInHand(held) || bookInHand(p.getOffhandItem())
                || held.isEmpty() && d.bookManifested(d.active))) {
            p.openMenu(new SimpleMenuProvider((id,inv,player)->ChestMenu.threeRows(id,inv,player.getEnderChestInventory()),
                    Blocks.ENDER_CHEST.getName()));
        } else if (active(p,"ash_flame") && p.pick(p.blockInteractionRange(),1,false).getType()==HitResult.Type.MISS
                && !smelt(p.level(),held).isEmpty()) {
            var s=SESSIONS.computeIfAbsent(p,k->new Session());
            if (!s.main) {
                s.main=true;
                s.heat=0;
                s.cooking=held.copyWithCount(1);
            }
        }
    }

    private static void cook(ServerPlayer p, Session s) {
        if (s.main && !ItemStack.isSameItemSameComponents(s.cooking,p.getMainHandItem())) {
            s.main=false;
            s.heat=0;
        }
        var input=s.main?p.getMainHandItem():p.getOffhandItem();
        if (!ItemStack.isSameItemSameComponents(input,s.cooking)) {
            s.cooking=input.copyWithCount(1);
            s.heat=0;
        }
        if (input.isEmpty() || s.heat==0 && smelt(p.level(),input).isEmpty()) return;
        if (++s.heat%12==0) {
            var hand=p.getEyePosition().add(Vec3.directionFromRotation(0,p.yBodyRot+(s.main?45:-45)).scale(.53)).add(0,-.65,0);
            p.serverLevel().sendParticles(ParticleTypes.SMALL_FLAME,hand.x,hand.y,hand.z,2,.04,.04,.04,.003);
            p.serverLevel().sendParticles(ParticleTypes.SMOKE,hand.x,hand.y,hand.z,1,.04,.04,.04,.005);
        }
        if (s.heat<60) return;
        s.heat=0;
        var result=smelt(p.level(),input);
        if (result.isEmpty()) return;
        input.shrink(1);
        p.getInventory().placeItemBackInInventory(result);
    }

    private static void magnet(ServerPlayer p) {
        for (var e:p.level().getEntities(p,p.getBoundingBox().inflate(6),
                e-> e instanceof ExperienceOrb || e instanceof ItemEntity item && !item.hasPickUpDelay())) {
            if (p.distanceToSqr(e)>36 || !e.isAlive()) continue;
            Vec3 pull=p.position().add(0,.38,0).subtract(e.position());
            if (pull.lengthSqr()<.16) continue;
            e.setDeltaMovement(e.getDeltaMovement().scale(.78).add(pull.normalize().scale(.09)).add(0,.04,0));
            e.hasImpulse=true;
        }
    }

    private static void repair(ServerPlayer p,boolean rain) {
        if (rain) {
            var inventory=p.getInventory();
            for (int i=0;i<inventory.getContainerSize();i++) {
                var stack=inventory.getItem(i);
                if (stack.isDamaged() && enchanted(p,stack,Enchantments.MENDING))
                    stack.setDamageValue(stack.getDamageValue()-1);
            }
            return;
        }
        for (var stack:p.getAllSlots()) {
            if (!stack.isDamaged()) continue;
            if (stack.getItem() instanceof ArmorItem || stack.getItem() instanceof TieredItem ||
                    stack.getItem() instanceof ProjectileWeaponItem || stack.has(DataComponents.TOOL)
                    || stack.is(Items.TRIDENT) || stack.is(Items.MACE) || stack.is(Items.SHIELD)
                    || stack.is(Items.FISHING_ROD) || stack.is(Items.ELYTRA))
                stack.setDamageValue(stack.getDamageValue()-1);
        }
    }

    private static void garden(ServerPlayer p,boolean moving) {
        ServerLevel level=p.serverLevel();
        for (Bee bee:level.getEntitiesOfClass(Bee.class,p.getBoundingBox().inflate(16))) {
            if (bee.getTarget()==p || p.getUUID().equals(bee.getPersistentAngerTarget())) bee.stopBeingAngry();
        }
        if (!moving && !p.isShiftKeyDown()) return;
        var candidates=new ArrayList<BlockPos>();
        for (BlockPos pos:BlockPos.betweenClosed(p.blockPosition().offset(-4,-1,-4),p.blockPosition().offset(4,1,4))) {
            if (!pos.closerToCenterThan(p.position(),4) || !level.hasChunkAt(pos)) continue;
            BlockState state=level.getBlockState(pos);
            if ((state.is(BlockTags.CROPS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.FLOWERS))
                    && (state.is(BlockTags.SMALL_FLOWERS) || state.getBlock() instanceof BonemealableBlock plant
                    && plant.isValidBonemealTarget(level,pos,state))) candidates.add(pos.immutable());
        }
        if (candidates.isEmpty()) return;
        var pos=candidates.get(p.getRandom().nextInt(candidates.size()));
        var state=level.getBlockState(pos);
        if (state.is(BlockTags.FLOWERS)) {
            var dest=pos.offset(p.getRandom().nextInt(3)-1,0,p.getRandom().nextInt(3)-1);
            if (!state.is(BlockTags.SMALL_FLOWERS) || !level.isEmptyBlock(dest) ||
                    !dest.closerToCenterThan(p.position(),4) || !state.canSurvive(level,dest)) return;
            level.setBlockAndUpdate(dest,state);
        } else if (state.getBlock() instanceof BonemealableBlock plant && plant.isBonemealSuccess(level,level.random,pos,state)) {
            plant.performBonemeal(level,level.random,pos,state);
        } else return;
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,4,.2,.2,.2,0);
    }

    private static void frost(ServerPlayer p) {
        if (p.isInWater() || p.isInLava() || p.isFallFlying() || p.isPassenger()) return;
        var level=p.serverLevel();
        var base=BlockPos.containing(p.getX(),p.getY()-.12,p.getZ());
        for (var pos:BlockPos.betweenClosed(base.offset(-2,0,-2),base.offset(2,0,2))) {
            if (!pos.closerToCenterThan(p.position(),2.45) || !level.hasChunkAt(pos)) continue;
            var state=level.getBlockState(pos);
            if ((!state.is(Blocks.WATER) && !state.is(Blocks.LAVA)) || !state.getFluidState().isSource()
                    || !level.isEmptyBlock(pos.above())) continue;
            BlockState surface=(state.is(Blocks.WATER)?Blocks.FROSTED_ICE:Blocks.OBSIDIAN).defaultBlockState();
            if (level.isUnobstructed(surface,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()))
                TerrainLeases.of(level).replace(level,pos,surface,120,true);
        }
    }

    // Only inspect loaded block entities. Shared workstations get one extra tick, even in a party.
    private static void accelerate(ServerPlayer p,Session s) {
        var level=p.serverLevel();
        var at=p.blockPosition();
        if (s.scanned==null || !at.equals(s.scanned) || s.ticks%10==0 || s.dimension!=level.dimension()) {
            s.scanned=at;
            s.dimension=level.dimension();
            s.machines.clear();
            for(int x=(at.getX()-5)>>4;x<=(at.getX()+5)>>4;x++)
                for(int z=(at.getZ()-5)>>4;z<=(at.getZ()+5)>>4;z++) {
                    var chunk=level.getChunkSource().getChunkNow(x,z);
                    if (chunk==null) continue;
                    for(var be:chunk.getBlockEntities().values()) {
                        if (be.getBlockPos().distSqr(at)<=36 && (be instanceof AbstractFurnaceBlockEntity
                                || be instanceof BrewingStandBlockEntity || be instanceof HopperBlockEntity || be instanceof IndustrialFurnaceEntity))
                            s.machines.add(be.getBlockPos());
                    }
                }
        }
        for(var pos:s.machines) {
            if (pos.distToCenterSqr(p.position())>25 || !level.hasChunkAt(pos)) continue;
            var be=level.getBlockEntity(pos);
            if (be==null || be.isRemoved() || EXTRA_TICKS.getOrDefault(be,-1L)==level.getGameTime()) continue;
            EXTRA_TICKS.put(be,level.getGameTime());
            var state=be.getBlockState();
            if (be instanceof AbstractFurnaceBlockEntity furnace && (state.is(Blocks.FURNACE)
                    || state.is(Blocks.BLAST_FURNACE) || state.is(Blocks.SMOKER)))
                AbstractFurnaceBlockEntity.serverTick(level,pos,state,furnace);
            else if (be instanceof IndustrialFurnaceEntity industrial)
                IndustrialFurnaceEntity.tick(level,pos,state,industrial);
            else if (be instanceof BrewingStandBlockEntity stand)
                BrewingStandBlockEntity.serverTick(level,pos,state,stand);
            else if (be instanceof HopperBlockEntity hopper)
                HopperBlockEntity.pushItemsTick(level,pos,state,hopper);
        }
    }

    private record Boost(String book, Holder<Attribute> stat, AttributeModifier modifier) {
        Boost(String book,Holder<Attribute> stat,double amount,AttributeModifier.Operation op) {
            this(book,stat,new AttributeModifier(ArcaneGrimoires.id("utility_"+book),amount,op));
        }
        void apply(ServerPlayer p,boolean on) {
            var attr=p.getAttribute(stat);
            if (attr==null || attr.hasModifier(modifier.id())==on) return;
            if (on) attr.addTransientModifier(modifier);
            else attr.removeModifier(modifier.id());
        }
    }
    private static final Boost[] BOOSTS={
            new Boost("stellar_void",Attributes.BLOCK_INTERACTION_RANGE,2.5,ADD_VALUE),
            new Boost("sovereign_gravity",Attributes.JUMP_STRENGTH,.16,ADD_VALUE),
            new Boost("crimson_lightning",Attributes.MOVEMENT_SPEED,.20,ADD_MULTIPLIED_TOTAL),
            new Boost("abyssal_tides",Attributes.WATER_MOVEMENT_EFFICIENCY,.4,ADD_VALUE)
    };

    // A borrowed effect must never remove an existing potion when switching books.
    private static MobEffectInstance effect(ServerPlayer p,Holder<net.minecraft.world.effect.MobEffect> type,
                                             MobEffectInstance ours,boolean on,int duration) {
        var current=p.getEffect(type);
        if (!on) {
            if (current!=null && current==ours && current.getAmplifier()==0 && current.getDuration()<=duration && current.isAmbient()) p.removeEffect(type);
            return null;
        }
        if (current!=null && !current.isAmbient()) return null;
        if (current==null || current==ours && current.getDuration()<=duration-10 && current.getAmplifier()==0) {
            p.addEffect(new MobEffectInstance(type,duration,0,true,false,false));
            return p.getEffect(type);
        }
        return current==ours && current.getDuration()<=duration && current.getAmplifier()==0 ? ours : null;
    }

    public static void tick(ServerPlayer p, Progression d) {
        var id=d.assigned() && !d.binding && p.isAlive() && !p.isSpectator() && d.bond().utilityActive()
                ? d.activeBook().id : "";
        var s=SESSIONS.get(p);
        if (s==null && id.isEmpty()) return;
        if (s==null) { s=new Session(); SESSIONS.put(p,s); }
        if (!s.book.equals(id)) {
            if (!s.book.isEmpty()) {
                s.main=false;
                s.cooking=ItemStack.EMPTY;
                s.heat=0;
            }
            s.ticks=0;
            s.scanned=null;
            s.book=id;
        }
        for (var boost:BOOSTS) {
            // The existing full bond already supplies these two bonuses at 90%.
            boolean shared=id.equals("crimson_lightning") || id.equals("abyssal_tides");
            boost.apply(p,boost.book.equals(id) && !(shared && d.bond().full()));
        }
        s.haste=effect(p,MobEffects.DIG_SPEED,s.haste,id.equals("primordial_stone") && p.getY()<50,16);
        s.dolphin=effect(p,MobEffects.DOLPHINS_GRACE,s.dolphin,id.equals("abyssal_tides") && p.isSwimming(),16);
        s.vision=effect(p,MobEffects.NIGHT_VISION,s.vision,id.equals("shadow_eclipse") && p.isShiftKeyDown() && dark(p),230);
        if (id.isEmpty()) { SESSIONS.remove(p); return; }
        boolean moving=s.previous!=null && s.previous.subtract(p.position()).horizontalDistanceSqr()>.0001;
        s.previous=p.position();
        s.ticks++;
        switch(id) {
            case "ash_flame" -> cook(p,s);
            case "cutting_gale" -> magnet(p);
            case "abyssal_tides" -> { if(p.isUnderWater()) p.setAirSupply(p.getMaxAirSupply()); }
            case "crimson_lightning" -> {
                if (s.ticks%80==0 && (p.level().isRaining() || p.level().isThundering())) repair(p,true);
            }
            case "thornwood" -> { if (s.ticks%20==0) garden(p,moving); }
            case "eternal_winter" -> { if (moving || p.onGround() && s.ticks%5==0) frost(p); }
            case "phantom_steel" -> { if (s.ticks%200==0) repair(p,false); }
            case "eternal_clock" -> accelerate(p,s);
            case "sovereign_gravity" -> p.fallDistance=0;
        }
    }
}
