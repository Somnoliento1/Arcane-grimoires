package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals.Dart;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

final class ThornDartView {
    private record Key(int caster, long sequence, int shot) {}
    private record Segment(Dart dart, long tick) {}
    private static final Map<Key, Segment> flying = new HashMap<>();
    private static final DustParticleOptions VENOM = new DustParticleOptions(new Vector3f(.48f,1,.075f),.64f);
    private static final BlockParticleOption LEAF = new BlockParticleOption(ParticleTypes.BLOCK,
            Blocks.AZALEA_LEAVES.defaultBlockState());
    private static ClientLevel world;

    private static void select(ClientLevel level) {
        if (world != level) {
            flying.clear();
            world = level;
        }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Dart.ID, (d, ctx) -> {
            select(ctx.client().level);
            if (world == null) return;
            long tick = world.getGameTime();
            flying.put(new Key(d.caster(),d.sequence(),d.shot()),new Segment(d,tick));
            Vec3 p = d.from().lerp(d.to(),.35);
            world.addParticle(VENOM,p.x,p.y,p.z,0,.01,0);
            if (d.impact() || (tick+d.shot())%3 == 0) {
                Vec3 q = d.impact() ? d.to() : d.from();
                world.addParticle(LEAF,q.x,q.y,q.z,0,.045,0);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world != null) flying.values().removeIf(s -> world.getGameTime()-s.tick >= (s.dart.impact()?3:2));
        });
    }

    static boolean visible() { return !flying.isEmpty(); }

    static void render(ArcaneMesh solid, ArcaneMesh bright, Vec3 eye, float partial) {
        if (!visible()) return;
        var bark = solid.twoSided();
        for (Segment s : flying.values()) {
            Dart d = s.dart;
            Vec3 tip = d.from().lerp(d.to(),world.getGameTime()==s.tick ? partial : 1);
            Vec3 axis = d.to().subtract(d.from()).normalize();
            if (axis.lengthSqr()<.5 || tip.distanceToSqr(eye)<.64) continue;
            Vec3 u = axis.cross(Math.abs(axis.y)>.98 ? new Vec3(1,0,0) : new Vec3(0,1,0)).normalize();
            Vec3 v = axis.cross(u);
            Vec3[] sides = {u,v,u.scale(-1),v.scale(-1)};
            Vec3 base = tip.subtract(axis.scale(.34));
            Vec3 tail = tip.subtract(axis.scale(.78));
            for (int i=0;i<4;i++) {
                Vec3 a = sides[i], b = sides[(i+1)%4];
                Vec3 ridge = base.add(a.scale(.099));
                Vec3 edge = base.add(b.scale(.099));
                bark.quad(tail.add(a.scale(.038)),tail.add(b.scale(.038)),edge,ridge,
                        i%2==0 ? 0x402315 : 0x784529,1);
                Vec3 barb = base.subtract(axis.scale(.19)).add(a.scale(.145));
                bark.quad(ridge,edge,base.subtract(axis.scale(.12)),barb,0xA46B37,1);
                Vec3 point = tip.subtract(axis.scale(.12));
                Vec3 x = point.add(a.scale(.041)), y = point.add(b.scale(.041));
                bark.quad(ridge,edge,y,x,i%2==0?0x22882D:0x56BA24,1);
                bright.quad(x,y,tip,tip,0xCBFF46,1);
                bright.line(ridge,tip,b,.018,0x95FF23,.9f);
                bright.line(tail,ridge,b,.009,0x91D838,.52f);
            }
            bright.cross(base,tip,.062,0x7FFF24,.65f);
        }
    }
}
