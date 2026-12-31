package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.data.SpiritBond;
import com.arcanegrimoires.data.SpiritBond.Nature;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

/** Server-side events and transient bonuses of the selected book, independent of cosmetic visibility. */
public final class SpiritAffinity {
    private SpiritAffinity() {}

    private static boolean active(ServerPlayer p) {
        var d = GrimoireHolder.of(p);
        return d.assigned() && !d.binding && !p.isSpectator();
    }

    static boolean opponent(ServerPlayer p, LivingEntity other) {
        return other != p && !p.isAlliedTo(other) && (other instanceof Enemy || other instanceof Malakor || other instanceof com.arcanegrimoires.boss.SaberBossEntity ||
                other instanceof ServerPlayer rival && !rival.isSpectator() && !rival.isCreative() && p.canHarmPlayer(rival));
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target,source,amount) -> {
            if (!(target instanceof ServerPlayer p) || !active(p)) return true;
            var d = GrimoireHolder.of(p);
            return !(source.is(DamageTypeTags.IS_FIRE) && d.fullBond("ash_flame")
                    || source.is(DamageTypes.FREEZE) && d.fullBond("eternal_winter"));
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target,source,base,amount,blocked) -> {
            if (blocked || amount <= 0) return;
            if (target instanceof ServerPlayer p && active(p)) {
                var d = GrimoireHolder.of(p);
                boolean critical = p.getHealth() <= .3F*p.getMaxHealth()
                        && source.getEntity() instanceof LivingEntity attacker && opponent(p,attacker);
                d.bond().attacked(critical);
                if (critical) {
                    d.retreatOrigin=source.getEntity().position();
                    d.retreatDistance=p.position().distanceTo(d.retreatOrigin);
                }
            }
            if (source.getEntity() instanceof ServerPlayer p && active(p) && opponent(p,target))
                GrimoireHolder.of(p).bond().attack(p.distanceToSqr(target)<=25);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((target,source) -> {
            if (target instanceof ServerPlayer p && active(p)) {
                var b = GrimoireHolder.of(p).bond();
                b.died();
            }
            if (!(target instanceof Malakor) && source.getEntity() instanceof ServerPlayer p && active(p) && opponent(p,target)) {
                boolean major=target.getMaxHealth()>=100 || target instanceof com.arcanegrimoires.boss.SaberBossEntity
                        || target instanceof com.arcanegrimoires.mob.GladiatorChampionEntity
                        || target instanceof com.arcanegrimoires.mob.HornedYetiEntity
                        || target instanceof com.arcanegrimoires.coliseum.ColossusEntity
                        || target instanceof com.arcanegrimoires.duel.HeraldEntity;
                if (target instanceof ServerPlayer || target.getMaxHealth()>=35)
                    BoundSpirit.victory(p);
                var b = GrimoireHolder.of(p).bond();
                if (b.nature == Nature.PROUD && (major || target instanceof ServerPlayer || target.getMaxHealth()>=35))
                    b.reward(major ? 180 : 80);
            }
        });
    }

    static void malakorVictory(ServerPlayer p) {
        if (p!=null) BoundSpirit.victory(p);
        if (p != null && active(p) && GrimoireHolder.of(p).bond().nature == Nature.PROUD)
            GrimoireHolder.of(p).bond().reward(180);
    }

    public static void dodge(ServerPlayer p) {
        if (active(p) && GrimoireHolder.of(p).bond().nature == Nature.BOLD)
            GrimoireHolder.of(p).bond().reward(80);
    }

    public static void tick(ServerPlayer p, Progression d) {
        if (!active(p) || !p.isAlive()) {
            passives(p,"");
            return;
        }
        var b = d.bond();
        boolean playing = false, present = false;
        if (p.level().getEntity(d.spiritId) instanceof BoundSpirit s
                && s.ownerId()==p.getId() && s.bookId().equals(d.activeBook().id) && s.mood()!=BoundSpirit.Mood.RETURN) {
            present = true;
            if (b.nature == Nature.PLAYFUL && p.tickCount % 20 == 0)
                d.playmate = !p.level().getEntitiesOfClass(BoundSpirit.class,p.getBoundingBox().inflate(6),
                        other -> other.ownerId()!=p.getId()).isEmpty();
            playing = d.playmate || s.mood()==BoundSpirit.Mood.FOLLOW || !p.onGround() && p.getDeltaMovement().y>0;
        }
        b.tick(d.mana,d.maxMana(),present,playing);
        if (b.care.wantsAttention() && p.tickCount % 10 == 0) BoundSpirit.requestCare(p, d);
        if (b.fleeing() && d.retreatOrigin!=null && p.getHealth()<=p.getMaxHealth()*.3 &&
                p.position().distanceTo(d.retreatOrigin)>d.retreatDistance+12) b.fled();
        if (p.tickCount%40==0 && p.level().isInWorldBounds(p.blockPosition())) {
            var world = p.serverLevel();
            if (b.nature==Nature.SHY)
                world.getBiome(p.blockPosition()).unwrapKey().ifPresent(k -> b.discover(k.location().toString()));
            if (b.nature==Nature.CURIOUS) {
                for (var start:world.structureManager().startsForStructure(p.chunkPosition(), structure -> true)) {
                    if (!start.getBoundingBox().isInside(p.blockPosition())) continue;
                    var id = world.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
                    if (id!=null) b.discover(id.toString());
                }
            }
        }
        passives(p,b.full() ? d.activeBook().id : "");
    }

    private record Bonus(String book, Holder<Attribute> stat, AttributeModifier modifier) {
        Bonus(String book, String id, Holder<Attribute> stat, double amount, AttributeModifier.Operation op) {
            this(book,stat,new AttributeModifier(ArcaneGrimoires.id("bond_"+id),amount,op));
        }
        void apply(ServerPlayer p, boolean enabled) {
            var instance=p.getAttribute(stat);
            if (instance==null || instance.hasModifier(modifier.id())==enabled) return;
            if (enabled) instance.addTransientModifier(modifier);
            else instance.removeModifier(modifier.id());
        }
    }

    private static final Bonus[] BONUSES = {
        new Bonus("abyssal_tides","swim",Attributes.WATER_MOVEMENT_EFFICIENCY,1,ADD_VALUE),
        new Bonus("cutting_gale","jump",Attributes.JUMP_STRENGTH,.22,ADD_MULTIPLIED_TOTAL),
        new Bonus("cutting_gale","glide",Attributes.GRAVITY,-.75,ADD_MULTIPLIED_TOTAL),
        new Bonus("eternal_winter","skate",Attributes.MOVEMENT_SPEED,.22,ADD_MULTIPLIED_TOTAL),
        new Bonus("primordial_stone","anchor",Attributes.KNOCKBACK_RESISTANCE,.30,ADD_VALUE),
        new Bonus("primordial_stone","plate",Attributes.ARMOR,3,ADD_VALUE),
        new Bonus("crimson_lightning","speed",Attributes.MOVEMENT_SPEED,.2,ADD_MULTIPLIED_TOTAL),
        new Bonus("sovereign_gravity","light",Attributes.GRAVITY,-.35,ADD_MULTIPLIED_TOTAL),
        new Bonus("phantom_steel","edge",Attributes.ATTACK_DAMAGE,3,ADD_VALUE),
        new Bonus("shadow_eclipse","haste",Attributes.ATTACK_SPEED,.20,ADD_MULTIPLIED_TOTAL),
        new Bonus("stellar_void","reach",Attributes.ENTITY_INTERACTION_RANGE,1,ADD_VALUE)
    };

    private static void passives(ServerPlayer p,String id) {
        boolean snow=false;
        switch (id) {
            case "ash_flame" -> { if (p.isOnFire()) p.clearFire(); }
            case "abyssal_tides" -> { if (p.isUnderWater()) p.setAirSupply(p.getMaxAirSupply()); }
            case "eternal_winter" -> {
                if (p.getTicksFrozen()>0) p.setTicksFrozen(0);
                var floor=p.level().getBlockState(p.getOnPos());
                var feet=p.level().getBlockState(p.blockPosition());
                snow=floor.is(BlockTags.ICE) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW)
                        || feet.is(Blocks.SNOW) || feet.is(Blocks.POWDER_SNOW);
            }
            case "cutting_gale" -> { if (!p.onGround()) p.fallDistance=0; }
            case "thornwood" -> { if (p.tickCount%80==0 && p.getHealth()<p.getMaxHealth()) p.heal(1); }
        }
        for (Bonus bonus:BONUSES) {
            boolean enable=bonus.book.equals(id);
            if (bonus.book.equals("eternal_winter")) enable &= snow;
            if (bonus.book.equals("cutting_gale") && bonus.stat==Attributes.GRAVITY)
                enable &= !p.onGround() && p.getDeltaMovement().y<=0 && !p.isInWater() && !p.isFallFlying();
            bonus.apply(p,enable);
        }
    }

    /** Roll once for a paid cast, never on subsequent ticks, hits or releases. */
    public static boolean allow(ServerPlayer p, int cost) {
        var d=GrimoireHolder.of(p);
        var b=d.bond();
        if (b.failure()==0) return true;
        boolean fail=p.getRandom().nextInt(100)<b.failure();
        if (b.value()<15) punish(p,d);
        if (!fail) return p.isAlive();
        d.mana=Math.max(0,d.mana-Math.min(2,cost));
        var level=p.serverLevel();
        var pos=p.position().add(0,1,0);
        if (level.getEntity(d.spiritId) instanceof BoundSpirit s) pos=s.position().add(0,.25,0);
        level.sendParticles(d.activeBook().particle,pos.x,pos.y,pos.z,7,.18,.18,.18,.04);
        level.playSound(null,p.blockPosition(),SoundEvents.ALLAY_HURT,SoundSource.PLAYERS,.65F,.8F);
        ArcaneNetwork.tell(p,"bond.arcane_grimoires.fail",pName(d));
        ArcaneNetwork.send(p);
        return false;
    }

    private static net.minecraft.network.chat.Component pName(Progression d) {
        return net.minecraft.network.chat.Component.translatable("spirit.arcane_grimoires."+d.activeBook().id);
    }

    private static void punish(ServerPlayer p,Progression d) {
        switch (d.activeBook().id) {
            case "ash_flame" -> p.setRemainingFireTicks(Math.max(50,p.getRemainingFireTicks()));
            case "eternal_winter" -> {
                p.setTicksFrozen(Math.max(190,p.getTicksFrozen()));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50,1));
            }
            case "crimson_lightning" -> {
                p.hurt(p.damageSources().lightningBolt(),2);
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,50,1));
            }
            case "cutting_gale" -> p.addEffect(new MobEffectInstance(MobEffects.LEVITATION,50,0));
            case "shadow_eclipse","stellar_void" -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,50,0));
            case "thornwood" -> p.addEffect(new MobEffectInstance(MobEffects.POISON,50,0));
            case "phantom_steel" -> p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,50,0));
            case "abyssal_tides" -> p.addEffect(new MobEffectInstance(MobEffects.CONFUSION,50,0));
            default -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50,2));
        }
        p.serverLevel().sendParticles(d.activeBook().particle,p.getX(),p.getY()+1,p.getZ(),12,.35,.55,.35,.05);
        ArcaneNetwork.tell(p,"bond.arcane_grimoires.backlash",pName(d));
    }
}
