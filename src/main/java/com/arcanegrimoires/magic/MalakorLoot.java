package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class MalakorLoot {
    private MalakorLoot() {}
    private static final Item STONE=item(Rarity.EPIC,64);
    private static final Item SEAL=item(Rarity.EPIC,1);
    public static final Item GAUNTLET=item(Rarity.RARE,1);
    private static final DustParticleOptions JADE=new DustParticleOptions(new Vector3f(.06f,1,.48f),1.15f);

    private static Item item(Rarity rarity,int limit){
        return new Item(new Item.Properties().rarity(rarity).stacksTo(limit).fireResistant()){
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
                lines.add(Component.translatable(getDescriptionId()+".desc").withStyle(ChatFormatting.GRAY));
            }
        };
    }

    static void register(){
        Registry.register(BuiltInRegistries.ITEM,ArcaneGrimoires.id("primordial_magic_stone"),STONE);
        Registry.register(BuiltInRegistries.ITEM,ArcaneGrimoires.id("arcane_seal_fragment_i"),SEAL);
        Registry.register(BuiltInRegistries.ITEM,ArcaneGrimoires.id("malakor_runic_gauntlet"),GAUNTLET);
        ServerTickEvents.END_WORLD_TICK.register(level->{
            for(var player:level.players()) if(equipped(player) && player.tickCount%4==0) assist(player);
        });
    }

    static void award(ServerLevel world,Vec3 at,java.util.UUID id){
        var winner=world.getServer().getPlayerList().getPlayer(id);
        SpiritAffinity.malakorVictory(winner);
        deliver(world,at,id,winner,STONE);
        if(MalakorMoves.sealRoll(world.random.nextInt(100))) deliver(world,at,id,winner,SEAL);
        if(MalakorMoves.gauntletRoll(world.random.nextInt(100))) deliver(world,at,id,winner,GAUNTLET);
    }

    private static void deliver(ServerLevel world,Vec3 at,java.util.UUID id,ServerPlayer winner,Item item){
        var stack=new ItemStack(item);
        if(winner!=null && winner.isAlive() && !winner.isRemoved() && !winner.hasDisconnected()
                && (winner.getInventory().getFreeSlot()>=0 || winner.getInventory().getSlotWithRemainingSpace(stack)>=0)
                && winner.getInventory().add(stack)){
            winner.inventoryMenu.broadcastChanges();
            return;
        }
        if(!stack.isEmpty()) save(world,at,id,stack);
    }

    static boolean save(ServerLevel world,Vec3 at,java.util.UUID id,ItemStack stack){
        var entity=new ItemEntity(world,at.x,at.y,at.z,stack,0,.08,0);
        entity.setTarget(id);
        entity.setInvulnerable(true);
        entity.setUnlimitedLifetime();
        entity.setDefaultPickUpDelay();
        return world.addFreshEntity(entity);
    }

    private static boolean equipped(ServerPlayer p){
        return p.isAlive() && !p.isSpectator() && p.getOffhandItem().is(GAUNTLET)
                && !MalakorDomain.stunned(p) && SpellEffects.canAttack(p);
    }

    private static boolean valid(ServerPlayer p,LivingEntity e){
        return e!=null && e.isAlive() && p.level()==e.level() && e.isAttackable() && !e.isInvulnerable()
                && !p.isAlliedTo(e) && SpellEffects.canHarm(p,e) && p.distanceToSqr(e)<=144
                && p.hasLineOfSight(e);
    }

    private static void assist(ServerPlayer p){
        if(p.getCooldowns().isOnCooldown(GAUNTLET)) return;
        LivingEntity target=p.getLastHurtMob();
        if(p.tickCount-p.getLastHurtMobTimestamp()>60 || !valid(p,target)){
            target=p.serverLevel().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(10),
                    e->e instanceof Enemy && p.distanceToSqr(e)<=100 && valid(p,e))
                    .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        }
        if(target==null) return;
        p.getCooldowns().addCooldown(GAUNTLET,48);
        fire(p,target);
    }

    private static void fire(ServerPlayer p,LivingEntity target){
        var level=p.serverLevel();
        Vec3 start=p.position().add(new Vec3(-.68,p.getEyeHeight()-.12,-.44).yRot(-p.yBodyRot*Mth.DEG_TO_RAD));
        Vec3 end=target.getBoundingBox().getCenter();
        level.playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.8f,.77f);
        MagicRuntime.schedule(p,6,t->{
            if(!equipped(p) || !valid(p,target)) return false;
            for(int i=0;i<6;i++){
                double f=(t*6+i+1)/36.;
                Vec3 pos=start.lerp(end,f).add(0,.55*Math.sin(f*Math.PI),0);
                level.sendParticles(JADE,pos.x,pos.y,pos.z,1,.035,.035,.035,0);
            }
            if(t==5 && target.getBoundingBox().inflate(.75).contains(end)){
                target.hurt(level.damageSources().indirectMagic(p,p),6);
                level.sendParticles(JADE,end.x,end.y,end.z,16,.28,.32,.28,.09);
            }
            return true;
        });
    }
}
