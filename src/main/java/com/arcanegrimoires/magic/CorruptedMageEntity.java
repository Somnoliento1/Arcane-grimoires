package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

public final class CorruptedMageEntity extends Monster implements GeoEntity, GrimoireMage {
    public static final double ATTACK_RANGE = 20;
    public static final float SPELL_DAMAGE_SCALE = .35F;
    private static final int OPEN_TICKS = 40, CLOSE_TICKS = 24;
    public enum BookPhase { CLOSED, OPENING, OPEN, CLOSING }
    private static final BookPhase[] BOOK_PHASES = BookPhase.values();
    private static final EntityDataAccessor<Integer> BOOK_PHASE = SynchedEntityData.defineId(CorruptedMageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARSENAL = SynchedEntityData.defineId(CorruptedMageEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK_COMBAT = RawAnimation.begin().thenLoop("walk_combat");
    private static final RawAnimation IDLE_COMBAT = RawAnimation.begin().thenLoop("idle_combat");
    private static final RawAnimation OPEN = RawAnimation.begin().thenPlayAndHold("abrir_grimorio");
    private static final RawAnimation CHANNEL = RawAnimation.begin().thenLoop("grimorio_abierto");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlayAndHold("cerrar_grimorio");
    private static final DustParticleOptions ELITE_WATER = new DustParticleOptions(new Vector3f(.15F,.92F,1), .9F);
    private static final DustParticleOptions ELITE_GOLD = new DustParticleOptions(new Vector3f(1,.79F,.28F), .72F);
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final int[] cooldowns = new int[8];
    private int phaseTicks, recovery, castPose, lastSpell = -1;

    public CorruptedMageEntity(EntityType<? extends CorruptedMageEntity> type, Level level) {
        super(type, level);
        xpReward = 9;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 45).add(Attributes.MOVEMENT_SPEED, .28)
                .add(Attributes.FOLLOW_RANGE, ATTACK_RANGE);
    }

    public static boolean spawnAtNight(EntityType<CorruptedMageEntity> type, ServerLevelAccessor level,
                                       MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            long clock = Math.floorMod(level.getLevel().getDayTime(), 24000);
            if (level.getLevel().dimension() != Level.OVERWORLD || clock < 13000 || clock >= 23000) return false;
        }
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BOOK_PHASE, BookPhase.CLOSED.ordinal());
        data.define(ARSENAL, 0);
    }

    public BookPhase bookPhase() { return BOOK_PHASES[entityData.get(BOOK_PHASE)]; }
    public int arsenal() { return entityData.get(ARSENAL); }
    public boolean elite() { return (arsenal() & MageArsenal.ULTIMATE) != 0; }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData group) {
        ensureArsenal();
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    private void ensureArsenal() {
        if (!MageArsenal.valid(arsenal())) entityData.set(ARSENAL, MageArsenal.roll(random));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new RangedCombat());
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this,.65));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this,Player.class,8));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this,GrimoireMage.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this,Player.class,true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this,IronGolem.class,true));
    }

    @Override public boolean isAlliedTo(Entity entity) {
        return entity instanceof GrimoireMage || super.isAlliedTo(entity);
    }

    @Override
    public boolean spellEnemy(LivingEntity entity) {
        if (entity == this || !entity.isAlive() || entity.level() != level() || entity.isSpectator()
                || isAlliedTo(entity) || entity.isAlliedTo(this)) return false;
        if (entity instanceof Player player) return !player.isCreative();
        return entity instanceof IronGolem || entity == getTarget() || entity instanceof Mob mob && mob.getTarget() == this;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || !isAlive()) return;
        ensureArsenal();
        for(int i=0;i<cooldowns.length;i++)if(cooldowns[i]>0)cooldowns[i]--;
        if (recovery>0) recovery--;
        if (castPose>0) castPose--;
        if (isNoAi() || !SpellEffects.canAttack(this)) return;
        LivingEntity target=getTarget();
        if(target!=null&&!spellEnemy(target)){setTarget(null);target=null;}
        updateBook(target!=null);
        if(elite()&&bookPhase()==BookPhase.OPEN&&tickCount%2==0)eliteAura(world);
        if(bookPhase()!=BookPhase.OPEN||target==null||recovery>0||SurfMagic.mageDashing(this)||LeviathanDeluge.invoking(this))return;
        if(distanceToSqr(target)>ATTACK_RANGE*ATTACK_RANGE||!getSensing().hasLineOfSight(target))return;
        castNext(target);
    }

    private void updateBook(boolean engaged) {
        switch (bookPhase()) {
            case CLOSED -> { if(engaged){changeBook(BookPhase.OPENING,OPEN_TICKS);playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.8F,.8F);} }
            case OPENING -> { if(--phaseTicks<=0)changeBook(BookPhase.OPEN,0); }
            case OPEN -> { if(!engaged&&!LeviathanDeluge.invoking(this)){changeBook(BookPhase.CLOSING,CLOSE_TICKS);playSound(SoundEvents.BOOK_PUT,.7F,.9F);} }
            case CLOSING -> { if(--phaseTicks<=0)changeBook(BookPhase.CLOSED,0); }
        }
    }

    private void changeBook(BookPhase phase,int ticks) {
        phaseTicks=ticks;
        entityData.set(BOOK_PHASE,phase.ordinal());
    }

    private void castNext(LivingEntity target) {
        var book=Grimoires.get("abyssal_tides");
        int considered=0;
        for(int attempt=0;attempt<3;attempt++) {
            int best=-1;
            double bestScore=Double.NEGATIVE_INFINITY;
            for(int slot=0;slot<8;slot++) {
                int bit=1<<slot;
                if((arsenal()&bit)==0||(considered&bit)!=0||cooldowns[slot]>0)continue;
                double score=spellScore(slot,target);
                if(Double.isFinite(score))score+=random.nextFloat()*1.5-(slot==lastSpell?2:0);
                if(score>bestScore){bestScore=score;best=slot;}
            }
            if(best<0)break;
            considered|=1<<best;
            var spell=book.spells.get(best);
            var cast=new Cast(this,target,book);
            spell.effect().accept(cast);
            if(!cast.successful())continue;
            cooldowns[best]=spell.cooldownSeconds()*20;
            recovery=22;
            castPose=10;
            lastSpell=best;
            return;
        }
        recovery=5;
    }

    private double spellScore(int slot, LivingEntity target) {
        double range=distanceTo(target);
        float health=getHealth()/getMaxHealth();
        return switch(slot) {
            case 0 -> 6;
            case 1 -> range<=6 ? 12 : Double.NEGATIVE_INFINITY;
            case 2 -> !WaterShell.bodyActive(this)&&health<.85 ? 10+(1-health)*6 : Double.NEGATIVE_INFINITY;
            case 3 -> BubblePrison.active(target)?Double.NEGATIVE_INFINITY:8;
            case 4 -> range<=LeviathanBite.REACH ? 9 : Double.NEGATIVE_INFINITY;
            case 5 -> SpellEffects.remainingWard(this,SpellEffects.Ward.MIST)==0&&(health<.65||range<7)?11:Double.NEGATIVE_INFINITY;
            case 6 -> 9.5;
            case 7 -> 15;
            default -> Double.NEGATIVE_INFINITY;
        };
    }

    private void eliteAura(ServerLevel world) {
        Vec3 forward=Vec3.directionFromRotation(0,getYRot());
        Vec3 side=new Vec3(-forward.z,0,forward.x);
        Vec3 center=position().add(0,1.35,0).add(forward.scale(.65)).add(side.scale(-.27));
        for(int i=0;i<4;i++){
            double angle=tickCount*.19+i*Math.TAU/4;
            Vec3 at=center.add(side.scale(Math.cos(angle)*.48)).add(0,Math.sin(angle)*.32,0).add(forward.scale(Math.sin(angle*.7)*.18));
            world.sendParticles(i%2==0?ELITE_WATER:ELITE_GOLD,at.x,at.y,at.z,1,.035,.03,.035,.012);
        }
    }

    private final class RangedCombat extends Goal {
        private int repath;
        RangedCombat(){setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse(){return getTarget()!=null&&getTarget().isAlive();}
        @Override public boolean canContinueToUse(){return canUse();}
        @Override public void stop(){getNavigation().stop();}
        @Override public boolean requiresUpdateEveryTick(){return true;}
        @Override public void tick(){
            LivingEntity target=getTarget();if(target==null)return;
            if(SurfMagic.mageDashing(CorruptedMageEntity.this)||LeviathanDeluge.invoking(CorruptedMageEntity.this)){
                getNavigation().stop();return;
            }
            getLookControl().setLookAt(target,30,30);
            if(bookPhase()!=BookPhase.OPEN||castPose>0){getNavigation().stop();return;}
            if(--repath>0)return;
            repath=12;
            double range=distanceToSqr(target);
            if(range>15*15||!getSensing().hasLineOfSight(target))getNavigation().moveTo(target,1);
            else if(range<5*5){
                Vec3 away=DefaultRandomPos.getPosAway(CorruptedMageEntity.this,6,3,target.position());
                if(away!=null)getNavigation().moveTo(away.x,away.y,away.z,1);
            }else getNavigation().stop();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this,"body",4,state->state.setAndContinue(bookPhase()==BookPhase.CLOSED
                ? (state.isMoving()?WALK:IDLE) : (state.isMoving()?WALK_COMBAT:IDLE_COMBAT))));
        controllers.add(new AnimationController<>(this,"book",0,state->switch(bookPhase()){
            case CLOSED -> software.bernie.geckolib.animation.PlayState.STOP;
            case OPENING -> state.setAndContinue(OPEN);
            case OPEN -> state.setAndContinue(CHANNEL);
            case CLOSING -> state.setAndContinue(CLOSE);
        }));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return animations;}

    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("TidesArsenal",arsenal());
        tag.putIntArray("TidesCooldowns",cooldowns);
        if(LeviathanDeluge.invoking(this))tag.putBoolean("NoGravity",false);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        int mask=tag.getInt("TidesArsenal");
        if(MageArsenal.valid(mask))entityData.set(ARSENAL,mask);
        else entityData.set(ARSENAL,0);
        int[] saved=tag.getIntArray("TidesCooldowns");
        var spells=Grimoires.get("abyssal_tides").spells;
        for(int i=0;i<cooldowns.length;i++)cooldowns[i]=i<saved.length?Mth.clamp(saved[i],0,spells.get(i).cooldownSeconds()*20):0;
    }
}
