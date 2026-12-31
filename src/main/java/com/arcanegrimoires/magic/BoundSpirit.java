package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.worldgen.CampLootItems;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import com.arcanegrimoires.data.SpiritBond;
import java.util.Comparator;

/** One short-lived projection per bearer. Only the server awards XP and chooses reactions. */
public final class BoundSpirit extends Entity implements GeoEntity {
    public enum Mood {
        APPEAR(32), RETURN(9), IDLE(0), FOLLOW(0), OFFER(0), ORBIT(64), WATCH(56), NAP(90),
        CAST(14), PET(23), JOY(18), BURP(21), SHIVER(28), VICTORY(22), GREET(48), EXPLORE(52), SULK(36);
        public final int duration;
        Mood(int duration) { this.duration = duration; }
    }

    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(BoundSpirit.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> BOOK = SynchedEntityData.defineId(BoundSpirit.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(BoundSpirit.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(BoundSpirit.class, EntityDataSerializers.LONG);
    private static final Mood[] MOODS = Mood.values();
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private static final EntityDataAccessor<Integer> BOND = SynchedEntityData.defineId(BoundSpirit.class, EntityDataSerializers.INT);
    private static final SpiritBond.Nature[] NATURES = SpiritBond.Nature.values();
    private void syncBond(SpiritBond b) { entityData.set(BOND, b.nature.ordinal()*128+b.value()); }
    public SpiritBond.Nature nature() { return NATURES[entityData.get(BOND) / 128]; }
    public boolean hostile() { return entityData.get(BOND)%128 < 30; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float damage) { return false; }
    @Override public boolean isAttackable() { return false; }
    private int lastCast, still, nextTrick = 80, side;
    private long interactAfter;
    private Vec3 returnFrom, watch, lastOwnerPosition;
    private int steps;
    private Vec3 destination;
    private float heading;

    public BoundSpirit(EntityType<? extends BoundSpirit> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(BOND, 50);
        data.define(OWNER, -1).define(BOOK, "ash_flame").define(ACTION, Mood.APPEAR.ordinal()).define(START, 0L);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean isPickable() {
        return mood() != Mood.RETURN && level().getEntity(ownerId()) instanceof Player p && invited(p);
    }
    public int ownerId() { return entityData.get(OWNER); }
    public String bookId() { return entityData.get(BOOK); }
    public Mood mood() { return MOODS[entityData.get(ACTION)]; }
    public float age(float partial) { return Math.max(0, level().getGameTime() - entityData.get(START) + partial); }
    public static float smooth(float v) {
        v = Mth.clamp(v, 0, 1);
        return v*v*(3-2*v);
    }
    @Override public Component getName() { return Component.translatable("spirit.arcane_grimoires." + bookId()); }

    public static void toggle(ServerPlayer p, Progression data) {
        if (!p.isAlive() || p.isSpectator() || data.activeBook() == null) return;
        if (p.level().getEntity(data.spiritId) instanceof BoundSpirit old && old.ownerId() == p.getId()) {
            old.recall();
            return;
        }
        BoundSpirit s = new BoundSpirit(ArcaneEntities.SPIRIT, p.level());
        s.entityData.set(OWNER, p.getId());
        s.entityData.set(BOOK, data.activeBook().id);
        s.side = data.active == 0 ? -1 : 1;
        s.syncBond(data.bond());
        s.act(Mood.APPEAR);
        s.moveTo(s.page(p), p.getYRot(), 0);
        if (!p.level().addFreshEntity(s)) return;
        if (!data.manifested) data.toggleManifest();
        data.focusCast(data.activeBook());
        data.spiritId = s.getId();
        s.lastCast = data.spiritCast;
        ArcaneNetwork.send(p);
        s.lastLevel=data.level;
        s.queue("summon",6);
        s.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);
    }

    private void act(Mood next) {
        entityData.set(ACTION, next.ordinal());
        entityData.set(START, level().getGameTime());
    }

    private void recall() {
        if (mood() == Mood.RETURN) return;
        returnFrom = position();
        act(Mood.RETURN);
    }

    private boolean linked(Progression data) {
        return data.spiritId == getId() && data.bookManifested(data.active)
                && data.activeBook() == Grimoires.get(bookId());
    }

    private static boolean food(ItemStack item) {
        return CampLootItems.isSpiritFood(item);
    }

    private static boolean invited(Player p) {
        return food(p.getMainHandItem()) || food(p.getOffhandItem())
                || p.isShiftKeyDown() && p.getMainHandItem().isEmpty();
    }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.getId() != ownerId() || mood() == Mood.RETURN || player.isSpectator()) return InteractionResult.PASS;
        ItemStack item = player.getItemInHand(hand);
        boolean pet = player.isShiftKeyDown() && item.isEmpty();
        if (!pet && !food(item)) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        Progression data = GrimoireHolder.of(p);
        long now = level().getGameTime();
        if (!linked(data) || !p.isAlive() || !p.canInteractWithEntity(this, 0) || !p.hasLineOfSight(this) || now < interactAfter)
            return InteractionResult.FAIL;
        if (pet) {
            data.bond().pet();
            queue("pet",1);
            act(Mood.PET);
            interactAfter = now + 14;
        } else {
            int rank = data.level;
            ItemStack bite = item.copyWithCount(1);
            // Feeding remains possible at the XP cap so a rejected book can recover.
            if (rank >= Progression.MAX_LEVEL) item.consume(1, p);
            else if (!item.getItem().use(level(), p, hand).getResult().consumesAction()) return InteractionResult.FAIL;

            puff(new ItemParticleOption(ParticleTypes.ITEM, bite), 8);
            puff(ParticleTypes.ENCHANT, 6);
            puff(dust(), 4);
            boolean burp = data.bond().feed(CampLootItems.affinityHundredths(bite));
            act(burp ? Mood.BURP : Mood.JOY);
            queue("eat",data.level>rank?32:4);
            interactAfter = now + (mood() == Mood.BURP ? 12 : 4);
            if (data.level > rank) {
                p.displayClientMessage(Component.translatable("spirit.arcane_grimoires.level", data.activeBook().title(), data.level), true);
                sound(SoundEvents.PLAYER_LEVELUP, 1.45F);
                for (int i=0; i<32; i++) {
                    double a = i * Math.PI / 8;
                    ((ServerLevel)level()).sendParticles(dust(), p.getX()+Math.cos(a)*.68, p.getY()+.2+i*.053,
                            p.getZ()+Math.sin(a)*.68, 1, .02, .03, .02, .01);
                }
            }
        }
        syncBond(data.bond());
        ArcaneNetwork.send(p);
        puff(ParticleTypes.HEART, 4);
        sound(SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 1.75F);
        return InteractionResult.CONSUME;
    }

    private DustParticleOptions dust() {
        int rgb = Grimoires.get(bookId()).color;
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255)/255F, (rgb >> 8 & 255)/255F, (rgb & 255)/255F), .78F);
    }
    private void puff(ParticleOptions type, int n) {
        ((ServerLevel)level()).sendParticles(type, getX(), getY()+.34, getZ(), n, .17, .14, .17, .035);
    }
    private void sound(SoundEvent event, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), event, SoundSource.PLAYERS, .55F, pitch);
    }

    private Vec3 page(Player p) {
        // Side and height match the selected lane of the animated grimoire.
        return p.getEyePosition().add(Vec3.directionFromRotation(0, p.yBodyRot + 90).scale(.59*side))
                .add(Vec3.directionFromRotation(0, p.yBodyRot).scale(.49)).add(0,-.7,0);
    }

    private int lastLevel, quietUntil, nextVisit, greetAfter, victoryUntil;
    private boolean low;
    private BoundSpirit partner;
    private static final java.util.Map<ServerPlayer,Long> speech = new java.util.WeakHashMap<>();
    private String pending;
    private int speakAt;

    public static void victory(ServerPlayer p) {
        if (p.level().getEntity(GrimoireHolder.of(p).spiritId) instanceof BoundSpirit s && s.ownerId()==p.getId())
            s.victoryUntil=s.tickCount+70;
    }
    public static void warn(ServerPlayer p,String event) {
        if (p.level().getEntity(GrimoireHolder.of(p).spiritId) instanceof BoundSpirit s && s.ownerId()==p.getId())
            s.queue(event,12);
    }
    private void queue(String event,int delay) {
        if (pending!=null && !event.equals("danger")) return;
        pending=event;
        speakAt=tickCount+delay;
    }
    private void speak(ServerPlayer p,SpiritBond bond) {
        if (pending==null || tickCount<speakAt) return;
        String event=pending;
        pending=null;
        long now=level().getGameTime();
        if (now<speech.getOrDefault(p,0L)) return;
        speech.put(p,now+340);
        String key="voice.arcane_grimoires.spirit.";
        String tone=bond.full()?"loyal":bond.value()>=40?"friendly":"wary";
        var line=Component.translatable(key+event+"."+tone);
        var style=Component.translatable(key+bond.nature.key());
        p.displayClientMessage(Component.translatable(key+"line",getName(),style,line),true);
        var voice=switch(bookId()) {
            case "abyssal_tides","eternal_winter" -> SoundEvents.ALLAY_AMBIENT_WITH_ITEM;
            case "ash_flame","crimson_lightning" -> SoundEvents.FIREWORK_ROCKET_TWINKLE;
            case "thornwood","cutting_gale" -> SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
            case "shadow_eclipse","stellar_void","sovereign_gravity" -> SoundEvents.AMETHYST_BLOCK_RESONATE;
            default -> SoundEvents.AMETHYST_BLOCK_CHIME;
        };
        p.playNotifySound(voice,SoundSource.PLAYERS,.42F,
                (event.equals("danger")?1.7F:1.25F)+(bookId().hashCode()&7)*.035F);
    }

    private boolean available() {
        return tickCount>=greetAfter && quietUntil<=tickCount && (mood()==Mood.IDLE || mood()==Mood.FOLLOW);
    }
    private boolean meet(ServerPlayer p) {
        if (!available() || tickCount%20!=0) return false;
        for (var other:level().getEntitiesOfClass(BoundSpirit.class,getBoundingBox().inflate(4))) {
            if (other.ownerId()==ownerId() || !other.available() || distanceToSqr(other)>=16 ||
                    !(level().getEntity(other.ownerId()) instanceof ServerPlayer q) || !q.isAlive()
                    || p.distanceToSqr(q)>=16 || !p.hasLineOfSight(q)) continue;
            greet(other,p);
            other.greet(this,q);
            return true;
        }
        return false;
    }
    private void greet(BoundSpirit friend,ServerPlayer owner) {
        partner=friend;
        greetAfter=tickCount+1200;
        act(Mood.GREET);
        var bond=GrimoireHolder.of(owner).bond();
        if (bond.nature==SpiritBond.Nature.PLAYFUL) bond.reward(25);
    }
    private boolean inspect(ServerPlayer p) {
        if (tickCount<nextVisit) return false;
        nextVisit=tickCount+100+random.nextInt(140);
        var ahead=p.position().add(Vec3.directionFromRotation(0,p.yBodyRot).scale(2.4));
        var base=net.minecraft.core.BlockPos.containing(ahead);
        for (var pos:net.minecraft.core.BlockPos.betweenClosed(base.offset(-2,-1,-2),base.offset(2,2,2))) {
            if (!level().hasChunkAt(pos) || !pos.closerToCenterThan(p.position(),4.6)) continue;
            var block=level().getBlockState(pos);
            if (!block.is(net.minecraft.tags.BlockTags.FLOWERS) && !block.is(ORES) && !switch(bookId()) {
                case "eternal_winter" -> block.is(net.minecraft.tags.BlockTags.ICE);
                case "abyssal_tides" -> block.is(net.minecraft.world.level.block.Blocks.WATER);
                case "ash_flame" -> block.is(net.minecraft.world.level.block.Blocks.LAVA);
                case "thornwood" -> block.is(net.minecraft.tags.BlockTags.SAPLINGS);
                default -> false;
            }) continue;
            if (!level().isEmptyBlock(pos.above())) continue;
            var point=pos.getCenter().add(0,.85,0);
            if (level().clip(new net.minecraft.world.level.ClipContext(position(),point,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this))
                    .getType()!=net.minecraft.world.phys.HitResult.Type.MISS) continue;
            watch=point;
            act(Mood.EXPLORE);
            return true;
        }
        return false;
    }
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> ORES=
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                    net.minecraft.resources.ResourceLocation.parse("c:ores"));

    private void choose(ServerPlayer p, Progression data) {
        boolean moving = lastOwnerPosition != null && lastOwnerPosition.distanceToSqr(p.position()) > .0009;
        lastOwnerPosition = p.position();
        if (p.hurtTime>0 || data.spiritCast!=lastCast || p.getLastHurtMob()!=null &&
                p.tickCount-p.getLastHurtMobTimestamp()<20) quietUntil=tickCount+100;
        boolean calm=tickCount>=quietUntil;
        still=moving || !calm ? 0 : still+1;
        if (data.level>lastLevel) victoryUntil=tickCount+70;
        lastLevel=data.level;
        boolean danger=p.getHealth()<=p.getMaxHealth()*.3F;
        if (danger && !low) queue("danger",1);
        low=danger;
        speak(p,data.bond());
        boolean busy = age(0) < mood().duration;
        if (busy && switch (mood()) {
            case APPEAR, PET, JOY, BURP, VICTORY -> true;
            case GREET -> calm && partner!=null && !partner.isRemoved() && partner.partner==this &&
                    partner.mood()==Mood.GREET && distanceToSqr(partner)<36;
            case EXPLORE -> calm && watch.distanceToSqr(p.position())<25 && !invited(p);
            case SULK -> calm && hostile() && !invited(p);
            default -> false;
        }) return;
        partner=null;
        if (mood()==Mood.GREET || mood()==Mood.EXPLORE || mood()==Mood.SULK) {
            act(Mood.IDLE);
            busy=false;
        }
        if (victoryUntil>tickCount) {
            victoryUntil=0;
            act(Mood.VICTORY);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME,1.85F);
        } else if (data.spiritCast != lastCast) {
            lastCast = data.spiritCast;
            act(Mood.CAST);
            puff(dust(), 12);
            puff(Grimoires.get(bookId()).particle, 3);
        } else if (busy && mood() == Mood.CAST) {
            return;
        } else if (invited(p)) {
            if (mood() != Mood.OFFER) act(Mood.OFFER);
        } else if (meet(p)) {
            return;
        } else if (still>240) {
            if (mood()!=Mood.NAP || !busy) act(Mood.NAP);
        } else if (calm && hostile() && tickCount>=nextTrick && random.nextInt(12)==0) {
            nextTrick=tickCount+160;
            act(Mood.SULK);
        } else if (moving && calm && inspect(p)) {
            return;
        } else if (moving) {
            if (mood() != Mood.FOLLOW) act(Mood.FOLLOW);
        } else if (!busy && still > 48 && tickCount >= nextTrick) {
            nextTrick = tickCount + 105 + random.nextInt(85);
            switch (nature()==SpiritBond.Nature.CURIOUS && random.nextBoolean() ? 2 : random.nextInt(3)) {
                case 0 -> act(Mood.ORBIT);
                case 1 -> act(hostile()?Mood.SULK:Mood.ORBIT);
                default -> {
                    watch = level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8), Mob::isAlive).stream()
                            .min(Comparator.comparingDouble(m -> distanceToSqr(m))).map(Mob::getEyePosition).orElse(null);
                    act(watch == null ? Mood.ORBIT : Mood.WATCH);
                }
            }
        } else if (!busy && mood() != Mood.IDLE) act(Mood.IDLE);
        if (tickCount % 30 == 0 && level().isRaining() && level().canSeeSky(blockPosition())) {
            if (level().getBiome(blockPosition()).value().coldEnoughToSnow(blockPosition())) {
                puff(ParticleTypes.SNOWFLAKE, 6);
                if (mood() == Mood.IDLE) act(Mood.SHIVER);
            } else if (bookId().equals("ash_flame")) puff(ParticleTypes.ELECTRIC_SPARK, 4);
            else puff(ParticleTypes.SPLASH, 3);
        }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (steps > 0) {
                setPos(position().lerp(destination, 1.0/steps));
                setYRot(Mth.rotLerp(1F/steps, getYRot(), heading));
                steps--;
            }
            return;
        }
        if (!(level().getEntity(ownerId()) instanceof ServerPlayer p) || p.isRemoved() || !p.isAlive() || p.isSpectator()) {
            discard();
            return;
        }
        Progression data = GrimoireHolder.of(p);
        if (!linked(data)) recall();
        if (mood() == Mood.RETURN) {
            setPos(returnFrom.lerp(page(p), smooth(age(0)/9)));
            if (age(0) >= 9) {
                puff(dust(), 10);
                if (data.spiritId == getId()) data.spiritId = 0;
                discard();
            }
            return;
        }
        syncBond(data.bond());
        if (hostile() && mood()==Mood.SULK && tickCount%5==0) puff(ParticleTypes.ELECTRIC_SPARK,2);
        if (data.bond().full() && tickCount%14==0) puff(dust(),2);
        choose(p, data);
        float t = age(0);
        Vec3 right = Vec3.directionFromRotation(0, p.yBodyRot + 90);
        Vec3 ahead = Vec3.directionFromRotation(0, p.yBodyRot);
        double bob = .055*Math.sin(tickCount*.14);
        Vec3 target = p.getEyePosition().add(right.scale(.79*side)).add(ahead.scale(-.27)).add(0,.12+bob,0);
        target = switch (nature()) {
            case PROUD -> target.add(0,.36,0);
            case SHY -> target.subtract(ahead.scale(.53)).add(0,-.28,0);
            case BOLD -> target.add(ahead.scale(.72)).add(right.scale(.22*side));
            case SERENE -> target.add(0,.04*Math.sin(tickCount*.055)-bob,0);
            case STORMY -> target.add(right.scale(.12*Math.sin(tickCount*.37))).add(0,.11*Math.sin(tickCount*.31),0);
            case CURIOUS -> target.add(ahead.scale(.22*Math.sin(tickCount*.09))).add(0,.12,0);
            case HUNGRY -> target.add(0,-.23,0);
            case PLAYFUL -> target.add(0,.12*Math.sin(tickCount*.21),0);
        };
        float yaw = p.getYHeadRot();
        switch (mood()) {
            case APPEAR -> {
                yaw=face(p.getEyePosition());
                target = page(p).lerp(target, smooth((t-3)/16));
                if (t == 7) {
                    puff(dust(), 26);
                    puff(ParticleTypes.END_ROD, 7);
                }
            }
            case ORBIT -> {
                double a = smooth(t/64)*Math.PI*2;
                target = p.getEyePosition().add(right.scale(side*Math.cos(a)*1.2)).add(ahead.scale(Math.sin(a)*1.2))
                        .add(0,.12+.32*Math.sin(2*a),0);
                yaw = p.yBodyRot + (float)Math.toDegrees(a)*side;
            }
            case VICTORY -> {
                if (tickCount%3==0) { puff(dust(),4); puff(Grimoires.get(bookId()).particle,2); }
            }
            case SULK -> yaw=face(p.getEyePosition())+180;
            case EXPLORE -> {
                yaw=face(watch);
                target=target.lerp(watch,smooth(t/16)*(1-smooth((t-35)/17)));
            }
            case GREET -> {
                if (partner!=null && level().getEntity(partner.ownerId()) instanceof Player friend) {
                    Vec3 mid=p.getEyePosition().lerp(friend.getEyePosition(),.5);
                    double a=Math.PI*2*smooth((t-7)/34)+(getId()<partner.getId()?0:Math.PI);
                    target=target.lerp(mid.add(.55*Math.cos(a),.38+.14*Math.sin(a),.55*Math.sin(a)),
                            smooth(t/9)*(1-smooth((t-39)/9)));
                    yaw=face(mid);
                    if (t%5==0) { puff(dust(),3); puff(ParticleTypes.NOTE,1); }
                    if (t==12 || t==26) sound(SoundEvents.AMETHYST_BLOCK_CHIME,getId()<partner.getId()?1.2F:1.6F);
                }
            }
            case WATCH -> yaw = face(watch);
            case NAP -> target = p.position().add(right.scale(1.03*side)).add(0,.35+bob,0);
            case OFFER, JOY, PET, BURP -> {
                Vec3 look = p.getLookAngle();
                Vec3 eye = p.getEyePosition();
                Vec3 hit = p.pick(1.95, 1, false).getLocation();
                double reach = Mth.clamp(eye.distanceTo(hit)-.42, .62, 1.5);
                target = eye.add(look.scale(reach)).add(0,-.29+.035*Math.sin(tickCount*.48),0);
                if (mood()==Mood.OFFER && nature()==SpiritBond.Nature.HUNGRY)
                    target=target.add(look.scale(.12*Math.sin(tickCount*.55)));
                if (mood() == Mood.BURP) {
                    target = target.add(look.scale(.28*Math.sin(Math.PI*smooth((t-5)/15))));
                    if (t == 7) {
                        sound(SoundEvents.PLAYER_BURP, 1.78F);
                        puff(ParticleTypes.POOF, 5);
                        puff(dust(), 14);
                    }
                }
                Vec3 hand = eye.add(right.scale(food(p.getOffhandItem()) ? -.24 : .24)).add(0,-.34,0);
                yaw = face(mood() == Mood.OFFER && !p.isShiftKeyDown() ? hand : eye);
            }
            case CAST -> target = target.add(ahead.scale(.53)).add(0,.22,0);
            default -> {}
        }
        setPos(distanceToSqr(target)>36 || mood()==Mood.APPEAR ? target :
                position().lerp(target, mood()==Mood.OFFER ? .52 : .36));
        setYRot(Mth.rotLerp(.34F, getYRot(), yaw));
    }

    private float face(Vec3 to) {
        return (float)Math.toDegrees(Math.atan2(getX()-to.x, to.z-getZ()));
    }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int count) {
        destination = new Vec3(x,y,z);
        heading = yaw;
        steps = distanceToSqr(destination)>36 ? 1 : 2;
    }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "flight", 4, state -> state.setAndContinue(
                mood() == Mood.FOLLOW || mood() == Mood.ORBIT || mood() == Mood.OFFER ? WALK : IDLE)));
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
