package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals.RootGrip;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import static com.arcanegrimoires.magic.StranglingRoots.*;

public final class StranglingRootsView {
    private record Key(int caster, int target, long cast) {}
    private static final Map<Key, StranglingRootsView> ACTIVE = new HashMap<>();
    private static final ArrayList<Sap> SAP = new ArrayList<>();
    private static ClientLevel world;
    private final RootGrip cue;
    private final Vec3[] ground;
    private final Vec3[] path;
    private final int travel;
    private final double seed;
    private long start;
    private long released = -1;
    private int lastDust = -1;
    private Vec3 feet;
    private float width, height;

    private static void select(ClientLevel level) {
        if (world != level) {
            ACTIVE.clear();
            SAP.clear();
            world = level;
        }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RootGrip.ID, (packet, ctx) -> {
            select(ctx.client().level);
            if (world == null) return;
            var key = new Key(packet.caster(), packet.target(), packet.sequence());
            var view = ACTIVE.get(key);
            long now = world.getGameTime();
            if (packet.age() < 0) {
                if (view != null) view.released = now;
                return;
            }
            var target = world.getEntity(packet.target());
            if (target == null || !Double.isFinite(packet.origin().lengthSqr())) return;
            if (view == null) {
                view = new StranglingRootsView(packet,target);
                ACTIVE.put(key,view);
            }
            // Re-lock to the authoritative drain tick rather than accumulating frame time.
            view.start = now - packet.age();
            if (packet.drained()) SAP.add(new Sap(target.getBoundingBox().getCenter(),packet.caster(),now,view.seed));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) return;
            long now = world.getGameTime();
            ACTIVE.values().removeIf(view -> view.tick(now));
            SAP.removeIf(sap -> now-sap.start >= 11 || world.getEntity(sap.caster)==null);
            for (var sap : SAP) sap.scatter(now);
        });
    }

    static boolean visible() { return !ACTIVE.isEmpty() || !SAP.isEmpty(); }

    public static boolean held(Entity entity) {
        if (entity == null || entity.level()!=world || ACTIVE.isEmpty()) return false;
        for (var view : ACTIVE.values()) {
            if (view.cue.target()==entity.getId() && view.released<0 && world.getGameTime()-view.start<DURATION)
                return true;
        }
        return false;
    }

    private StranglingRootsView(RootGrip cue, Entity target) {
        this.cue = cue;
        feet = target.position();
        width = target.getBbWidth();
        height = target.getBbHeight();
        seed = (target.getId()*2.39996) % (Math.PI*2);
        Vec3 delta = feet.subtract(cue.origin());
        travel = arrival(delta.length());
        int steps = Math.clamp((int)Math.ceil(delta.length()*4), 8, 48);
        ground = new Vec3[steps+1];
        path = new Vec3[Math.max(steps+1,36)];
        Vec3 side = new Vec3(-delta.z,0,delta.x).normalize();
        // Trace once at spawn, not per frame. Each root follows its own winding route.
        for (int i=0;i<=steps;i++) {
            double t=i/(double)steps;
            Vec3 p=cue.origin().lerp(feet,t).add(side.scale(Math.sin(Math.PI*t)*.46*Math.sin(seed+t*9)));
            var hit=world.clip(new ClipContext(p.add(0,1.1,0),p.add(0,-4,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,target));
            double y=hit.getType()==HitResult.Type.BLOCK ? hit.getLocation().y : p.y-.18;
            ground[i]=new Vec3(p.x,y+.038,p.z);
        }
    }

    private boolean tick(long now) {
        var target=world.getEntity(cue.target());
        if (released<0 && (target==null || !target.isAlive() || now-start>=DURATION)) released=now;
        if (released>=0) return now-released>=5;
        int age=(int)(now-start);
        if (age>=0 && age<=travel && lastDust!=age) {
            lastDust=age;
            Vec3 at=ground[(ground.length-1)*age/travel];
            var state=world.getBlockState(BlockPos.containing(at.add(0,-.08,0)));
            if (!state.isAir()) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,state),
                    at.x,at.y,at.z,0,.13,0);
            if (age%2==0) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.AZALEA_LEAVES.defaultBlockState()),
                    at.x,at.y+.06,at.z,.055*Math.cos(seed),.17,.055*Math.sin(seed));
        }
        return false;
    }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, float partial) {
        if (!visible() || world==null || world!=Minecraft.getInstance().level) return;
        long now=world.getGameTime();
        if (!ACTIVE.isEmpty()) {
            var mesh=new BriarMesh(stack,buffers,glow);
            for (var view:ACTIVE.values()) {
                if (view.cue.origin().distanceToSqr(eye)<72*72) view.draw(mesh,now,partial);
            }
        }
        for (var sap:SAP) sap.render(glow,now,partial);
    }

    private void draw(BriarMesh mesh, long now, float partial) {
        float age=now-start+partial;
        var target=world.getEntity(cue.target());
        if (target!=null && released<0) {
            feet=target.getPosition(partial);
            width=target.getBbWidth();
            height=target.getBbHeight();
        }
        double fade=released<0 ? 1 : Math.clamp(1-(now-released+partial)/5.,0.,1.);
        double beat=age%INTERVAL;
        double offset=age<INTERVAL/2. ? INTERVAL-age : Math.min(beat,INTERVAL-beat);
        float pulse=(float)Math.exp(-offset*offset*.34);
        int tint=IronwoodLayer.tint(cue.wood());
        double thickness=Math.clamp(width*.182,.068,.32)*fade;
        double tip=Math.clamp(age/travel,0,1)*(ground.length-1);
        int count=0;
        for(int i=0;i<=Math.ceil(tip);i++) {
            double t=Math.min(i,tip);
            int k=Math.min((int)t,ground.length-2);
            Vec3 p=ground[k].lerp(ground[k+1],t-k);
            double wave=.047*Math.sin(t*.85-age*.59+seed);
            path[count++]=p.add(wave,.045*Math.sin(t*.74-age*.28)+.08*Math.exp(t-tip),wave*.65);
        }
        mesh.draw(path,count,thickness*1.24,tint,seed,pulse);
        if (age<travel) return;
        boolean own=target==Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        double radius=width*(.64-.14*pulse)+thickness*.52;
        for (int strand=0;strand<3;strand++) {
            double angle=seed+strand*Math.PI*2/3;
            double growth=Math.clamp((age-travel-strand*.5)/5.0,0.,1.)*fade;
            if (growth<=0) continue;
            count=0;
            for (int i=0;i<=Math.ceil(30*growth);i++) {
                double t=Math.min(i/30.,growth);
                double turn=angle+(strand==2?-1:1)*t*(6.9+strand*.48)+.07*Math.sin(age*.26+t*8+strand);
                double reach=radius*(1+.074*Math.sin(13*t+angle)+.035*Math.sin(9*t-age*.24));
                double y=t*height*(own?.54:.86-strand*.065);
                Vec3 p=feet.add(Math.cos(turn)*reach,y,Math.sin(turn)*reach);
                path[count++]=ground[ground.length-1].lerp(p,Math.min(1,t*8));
            }
            mesh.draw(path,count,thickness*(1+.13*pulse-strand*.09),tint,angle,pulse);
        }
    }

    private record Sap(Vec3 origin, int caster, long start, double seed) {
        private static final net.minecraft.core.particles.DustParticleOptions DROP =
                new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.13F,1F,.42F),.57F);

        void scatter(long now) {
            var owner=world.getEntity(caster);
            double t=(now-start)/8.;
            if (owner==null || t<=0 || t>=1) return;
            Vec3 p=origin.lerp(owner.getBoundingBox().getCenter(),t);
            world.addParticle(DROP,p.x,p.y+.53*Math.sin(Math.PI*t),p.z,0,.012,0);
        }

        void render(ArcaneMesh glow, long now, float partial) {
            var owner=world.getEntity(caster);
            if (owner==null) return;
            Vec3 to=owner.getPosition(partial).add(0,owner.getBbHeight()*.56,0);
            for (int i=0;i<7;i++) {
                double t=(now-start+partial-i*.43)/8.;
                if (t<0 || t>1) continue;
                double arc=Math.sin(Math.PI*t), turn=seed+i*2.4+t*9;
                Vec3 p=origin.lerp(to,t).add(.23*arc*Math.cos(turn),arc*(.53+.22*Math.sin(turn)),0);
                Vec3 end=p.add(0,.055,0);
                glow.cross(p,end,.098,0x21FF74,.58F);
                glow.cross(p,end,.044,0xCCFFA6,.96F);
            }
        }
    }
}
