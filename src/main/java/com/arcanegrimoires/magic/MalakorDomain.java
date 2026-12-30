package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

import net.minecraft.world.phys.*;

public final class MalakorDomain {
    private static final ResourceKey<Level> VOID=ResourceKey.create(Registries.DIMENSION,ArcaneGrimoires.id("malakor_void"));
    private static final List<MalakorDomain> ACTIVE=new ArrayList<>();
    private static final String RETURN="arcane_malakor_return/";
    private static final int R=MalakorArena.EXTENT, TOP=MalakorArena.HEIGHT;
    final ServerLevel source, arena;
    final BlockPos origin, cell;
    // During the intro this is the activator. In combat it is the current QTE/attack target.
    ServerPlayer player;
    private record ReturnPoint(Vec3 back,boolean gravity,String tag){}
    private final Map<UUID,ReturnPoint> returns=new HashMap<>();
    private final Map<UUID,ServerPlayer> members=new LinkedHashMap<>();
    private final Set<UUID> participants=new LinkedHashSet<>();
    private float gateYaw;
    final Vec3 entry;
    private final boolean gravityBefore;
    private final String returnTag;
    private final AABB bounds;
    private final List<BlockPos> barriers=new ArrayList<>();
    private Malakor boss;
    private boolean transferred,won;

    private MalakorDomain(ServerPlayer p,BlockPos pos,ServerLevel target) {
        player=p;
        source=p.serverLevel();
        arena=target;
        entry=p.position();
        origin=pos.immutable();
        gravityBefore=p.isNoGravity();
        returnTag=RETURN+source.dimension().location()+";"+entry.x+";"+entry.y+";"+entry.z+";"+gravityBefore;
        Set<BlockPos> used=new HashSet<>();
        for(var d:ACTIVE) used.add(d.cell);
        BlockPos candidate=new BlockPos(0,96,0);
        while(used.contains(candidate)) candidate=candidate.offset(512,0,0);
        cell=candidate;
        bounds=new AABB(Vec3.atLowerCornerOf(cell.offset(-R,-1,-R)),Vec3.atLowerCornerOf(cell.offset(R+1,TOP+1,R+1)));
        boss=new Malakor(SealedReliquary.BOSS,source);
    }

    public static boolean inVoid(Level level){return level.dimension().equals(VOID);}
    static boolean inside(Level w,BlockPos pos) { return inVoid(w); }

    // The shell is writable only during construction and after removal from ACTIVE.
    public static boolean protectedBlock(Level level,BlockPos pos){
        if(level.isClientSide || ACTIVE.isEmpty()) return false;
        if(!inVoid(level)){
            for(var d:ACTIVE) if(level==d.source && d.origin.equals(pos)) return true;
            return false;
        }
        for(var d:ACTIVE) if(d.transferred && level==d.arena && d.bounds.contains(pos.getCenter())){
            int x=pos.getX()-d.cell.getX(), y=pos.getY()-d.cell.getY(), z=pos.getZ()-d.cell.getZ();
            return MalakorArena.block(x,y,z)!=null;
        }
        return false;
    }

    private void rescue(ServerPlayer player){
        player.stopRiding();
        Vec3 safe=Vec3.atBottomCenterOf(cell);
        player.connection.teleport(safe.x,safe.y+.05,safe.z,player.getYRot(),0);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked=true;
        player.fallDistance=0;
        arena.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                safe.x,safe.y+1,safe.z,32,.48,.73,.48,.02);
    }
    public static boolean stunned(Entity p) {
        return p instanceof ServerPlayer && ACTIVE.stream().anyMatch(d->d.transferred ? d.members.containsValue(p) && d.boss.cinematic() : d.player==p);
    }
    public static boolean answer(ServerPlayer p, com.arcanegrimoires.net.ChannelPacket packet) {
        for (var d : ACTIVE) if (d.transferred && p.level()==d.arena && d.members.containsValue(p))
            return d.boss.answer(p,packet);
        return false;
    }
    static boolean ambushed(ServerPlayer p) {
        for (var d : ACTIVE) if (d.player==p && d.boss.evading() || d.boss.cutting(p)) return true;
        return false;
    }
    static void begin(ServerPlayer p,BlockPos pos) {
        if(!SpellEffects.canAttack(p)||!p.isAlive()||p.isSpectator()||p.isPassenger()||p.distanceToSqr(pos.getCenter())>49
                || inside(p.level(),pos) || !p.serverLevel().mayInteract(p,pos)
                || ACTIVE.stream().anyMatch(d->d.player==p || d.source==p.level() && d.origin.equals(pos))) return;
        var target=p.serverLevel().getServer().getLevel(VOID);
        if(target==null || !(p.level().getBlockEntity(pos) instanceof SealedReliquary.Display display) || display.spent){
            p.displayClientMessage(Component.translatable("malakor.arcane_grimoires.space"),true);
            return;
        }
        var d=new MalakorDomain(p,pos,target);
        d.boss.start(d);
        if(d.source.addFreshEntity(d.boss)){
            ACTIVE.add(d);
            p.addTag(d.returnTag);
            p.setNoGravity(true);
            p.setDeltaMovement(Vec3.ZERO);
            p.stopUsingItem();
            p.connection.teleport(d.entry.x,d.entry.y,d.entry.z,d.boss.heading()+180,0);
        }
    }

    // Only create the shell in the dedicated empty level. Never lease or replace the original room.
    private boolean enter() {
        if(!(source.getBlockEntity(origin) instanceof SealedReliquary.Display display)||display.spent) return false;
        var leases=TerrainLeases.of(arena);
        for(int x:new int[]{-R,R}) for(int z:new int[]{-R,R}) arena.getChunkAt(cell.offset(x,0,z));
        for(var pos:BlockPos.betweenClosed(cell.offset(-R,-1,-R),cell.offset(R,TOP,R))){
            var delta=pos.subtract(cell);
            var material=MalakorArena.block(delta.getX(),delta.getY(),delta.getZ());
            if(material==null) continue;
            if(!arena.getBlockState(pos).isAir() || !leases.glacier(arena,pos,material.defaultBlockState(),TerrainLeases.DOMAIN)) return false;
            barriers.add(pos.immutable());
        }
        var next=new Malakor(SealedReliquary.BOSS,arena);
        next.resume(this,90f*Math.round(boss.heading()/90f));
        if(!arena.addFreshEntity(next)) return false;
        gateYaw=boss.heading();
        boss.endIntro();
        boss.discard();
        boss=next;
        transferred=true;
        Vec3 landing=boss.center().add(boss.worldOffset(new Vec3(0,0,9)));
        player.setNoGravity(gravityBefore);
        player.teleportTo(arena,landing.x,landing.y,landing.z,boss.heading()+180,0);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance=0;
        if(player.level()!=arena) return false;
        admit(player,entry,gravityBefore);
        portal(true);
        return true;
    }

    void victory(){ won=true; }

    Collection<ServerPlayer> fighters(){return members.values();}
    ServerPlayer rotate(ServerPlayer current,int offset){
        if(members.isEmpty()) return current;
        var order=List.copyOf(fighters());
        return order.get(Math.floorMod(order.indexOf(current)+offset,order.size()));
    }
    private Vec3 dropPoint(){
        var outward=entry.subtract(Vec3.atBottomCenterOf(origin)).multiply(1,0,1).normalize();
        if(outward.lengthSqr()<.1) outward=new Vec3(0,0,1).yRot(-gateYaw*net.minecraft.util.Mth.DEG_TO_RAD);
        Vec3 drop=Vec3.atBottomCenterOf(origin).add(outward.scale(1.15)).add(0,.3,0);
        return source.noCollision(new AABB(drop,drop).inflate(.22))?drop:entry.add(0,.3,0);
    }
    private void portal(boolean open){
        source.getChunkAt(origin);
        if(source.getBlockEntity(origin) instanceof SealedReliquary.Display display && display.open!=open)
            display.portal(open,gateYaw);
    }
    private boolean touches(ServerPlayer p){
        Vec3 local=p.getBoundingBox().getCenter().subtract(Vec3.atBottomCenterOf(origin))
                .yRot(gateYaw*net.minecraft.util.Mth.DEG_TO_RAD);
        double y=(local.y-3.3)/4.43;
        return Math.abs(local.z)<.34+p.getBbWidth()*.5 && Math.abs(y)<1
                && Math.abs(local.x)<3.62*(1-y*y)+p.getBbWidth()*.5;
    }
    private boolean live(ServerPlayer p){
        return p.isAlive() && !p.isRemoved() && !p.hasDisconnected() && !p.isSpectator();
    }
    private void admit(ServerPlayer p,Vec3 back,boolean gravity){
        UUID id=p.getUUID();
        if(members.putIfAbsent(id,p)!=null) return;
        participants.add(id);
        String tag=RETURN+source.dimension().location()+";"+back.x+";"+back.y+";"+back.z+";"+gravity;
        returns.put(id,new ReturnPoint(back,gravity,tag));
        p.addTag(tag);
        boss.watch(p);
    }
    private void leave(ServerPlayer p,boolean disconnect){
        if(!members.remove(p.getUUID(),p)) return;
        var point=returns.remove(p.getUUID());
        boss.unwatch(p);
        if(!disconnect){
            p.removeTag(point.tag);
            p.setNoGravity(point.gravity);
            if(p.isDeadOrDying() && !won) boss.playerFell(p);
            if(!p.isRemoved() && p.isAlive() && p.level()==arena) sendBack(p,point.back);
        }
        if(player==p && !members.isEmpty()){
            player=members.values().iterator().next();
            boss.retarget(player);
        }
    }
    private void sendBack(ServerPlayer p,Vec3 back){
        p.stopRiding();
        p.teleportTo(source,back.x,back.y,back.z,p.getYRot(),0);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
    }
    private void reinforcements(){
        if(boss.action()==MalakorMoves.DEFEAT || !boss.isAlive()) return;
        if(source.getGameTime()%20==0) portal(true);
        for(var p:List.copyOf(source.players())){
            if(!live(p) || p.isPassenger() || !touches(p)
                    || ACTIVE.stream().anyMatch(d->d.player==p || d.members.containsKey(p.getUUID()))) continue;
            Vec3 back=p.position();
            boolean gravity=p.isNoGravity();
            double angle=members.size()*2.399963;
            Vec3 at=Vec3.atBottomCenterOf(cell).add(Math.cos(angle)*8,.1,Math.sin(angle)*8);
            p.teleportTo(arena,at.x,at.y,at.z,(float)Math.toDegrees(angle)+90,0);
            if(p.level()!=arena) continue;
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance=0;
            admit(p,back,gravity);
        }
        // /tp bypasses the gate. Match the closest live cell, never another group's roster.
        for(var p:List.copyOf(arena.players())){
            if(!live(p) || members.containsKey(p.getUUID())) continue;
            var nearest=ACTIVE.stream().filter(d->d.arena==arena && d.transferred && d.boss.isAlive())
                    .min(Comparator.comparingDouble(d->p.distanceToSqr(Vec3.atBottomCenterOf(d.cell)))).orElse(null);
            if(nearest!=this || ACTIVE.stream().anyMatch(d->d.members.containsKey(p.getUUID()))) continue;
            if(!bounds.contains(p.position())) rescue(p);
            admit(p,entry,p.isNoGravity());
        }
    }
    static void tick(MinecraftServer server) {
        for(var d:List.copyOf(ACTIVE)){
            if(d.source.getServer()!=server) continue;
            if(!d.transferred){
                var p=d.player;
                if(d.boss.isRemoved() || !d.live(p) || p.level()!=d.source) d.finish(false);
                else if(d.boss.age()>=Malakor.INTRO-1 && !d.enter()){
                    p.displayClientMessage(Component.translatable("malakor.arcane_grimoires.space"),true);
                    d.finish(false);
                }
                continue;
            }
            d.reinforcements();
            for(var p:List.copyOf(d.fighters())){
                if(!d.live(p) || p.level()!=d.arena) d.leave(p,p.hasDisconnected());
                else if(p.getY()<d.cell.getY() || !d.bounds.contains(p.position())) d.rescue(p);
            }
            if(d.won || d.boss.isRemoved() || d.members.isEmpty()) d.finish(false);
            else d.boss.scaleParty(d.members.size());
        }
    }
    static void disconnect(ServerPlayer p) {
        for(var d:List.copyOf(ACTIVE)){
            if(!d.transferred && d.player==p) d.finish(true);
            else if(d.transferred && d.members.containsKey(p.getUUID())){
                d.leave(p,true);
                if(d.members.isEmpty()) d.finish(true);
                else d.boss.scaleParty(d.members.size());
            }
        }
    }
    static void stop(MinecraftServer server) {
        for(var d:List.copyOf(ACTIVE)) if(d.source.getServer()==server) d.finish(false);
    }

    // A disconnected player can be saved in the void. Restore them after login, before normal play.
    static void recover(ServerPlayer p) {
        for(String tag:List.copyOf(p.getTags())){
            if(!tag.startsWith(RETURN)) continue;
            var data=tag.substring(RETURN.length()).split(";");
            if(data.length!=5) continue;
            var id=ResourceLocation.tryParse(data[0]);
            if(id==null) continue;
            var dest=p.serverLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,id));
            if(dest!=null) try {
                var back=new Vec3(Double.parseDouble(data[1]),Double.parseDouble(data[2]),Double.parseDouble(data[3]));
                if(!dest.isInWorldBounds(BlockPos.containing(back))) continue;
                p.setNoGravity(Boolean.parseBoolean(data[4]));
                p.teleportTo(dest,back.x,back.y,back.z,p.getYRot(),0);
                p.removeTag(tag);
            } catch(NumberFormatException ignored) { }
        }
    }

    public static void deathDrop(ServerPlayer victim,ItemEntity item){
        if(item==null || item.isRemoved() || item.getItem().isEmpty() || !victim.isDeadOrDying()) return;
        for(var d:ACTIVE) if(victim.level()==d.arena && d.members.containsValue(victim)){
            d.source.getChunkAt(d.origin);
            if(MalakorLoot.save(d.source,d.dropPoint(),victim.getUUID(),item.getItem().copy())) item.discard();
            return;
        }
    }

    private void finish(boolean disconnect) {
        if(!ACTIVE.remove(this)) return;
        if(boss.action()==MalakorMoves.DEFEAT) won=true;
        if(!transferred){
            boss.endIntro();
            player.setNoGravity(gravityBefore);
            if(!disconnect){
                player.removeTag(returnTag);
                if(live(player) && player.level()==source) sendBack(player,entry);
            }
        } else {
            portal(false);
            Vec3 drop=dropPoint();
            for(var p:List.copyOf(fighters())) leave(p,p.hasDisconnected());
            for(var item:arena.getEntitiesOfClass(ItemEntity.class,bounds.inflate(3))){
                if(item.isRemoved() || item.getItem().isEmpty()) continue;
                if(MalakorLoot.save(source,drop,null,item.getItem().copy())) item.discard();
            }
            if(won && source.getBlockEntity(origin) instanceof SealedReliquary.Display display && !display.spent){
                display.claim();
                for(UUID id:participants) MalakorLoot.award(source,drop,id);
            }
        }
        boss.discard();
        var leases=TerrainLeases.of(arena);
        for(var pos:barriers) leases.thawGlacier(arena,pos,TerrainLeases.DOMAIN);
    }
}
