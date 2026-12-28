package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals.Vine;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

final class GrappleView {
    private record Link(Vine cue, long start) {}
    private static final Map<Integer,Link> links = new HashMap<>();
    private static ClientLevel world;

    private static void select(ClientLevel level) {
        if (level != world) {
            links.clear();
            world = level;
        }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Vine.ID, (cue, ctx) -> {
            select(ctx.client().level);
            if (world == null) return;
            if (cue.age() < 0) links.remove(cue.player());
            else links.put(cue.player(), new Link(cue, world.getGameTime()-cue.age()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world != null) links.values().removeIf(link ->
                    world.getGameTime()-link.start >= 160 || world.getEntity(link.cue.player()) == null);
        });
    }

    static boolean visible() { return !links.isEmpty(); }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, float partial) {
        if (!visible()) return;
        var mesh = new BriarMesh(stack,buffers,glow);
        for (Link link : links.values()) {
            Vine cue = link.cue;
            var player = world.getEntity(cue.player());
            if (player == null || player.distanceToSqr(eye)>96*96) continue;
            var target = cue.target()<0 ? null : world.getEntity(cue.target());
            Vec3 end = target == null ? cue.point() : target.getPosition(partial).add(0,target.getBbHeight()*.5,0);
            Vec3 look = player.getViewVector(partial);
            Vec3 side = Vec3.directionFromRotation(0,player.getViewYRot(partial)+90);
            var mc = Minecraft.getInstance();
            boolean local = player==mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            Vec3 hand = local ? eye.add(look.scale(.49)).add(side.scale(.29)).add(look.cross(side).scale(.24))
                    : player.getEyePosition(partial).add(side.scale(.34)).add(0,-.52,0).add(look.scale(.28));
            double age = world.getGameTime()-link.start+partial;
            double progress = Math.clamp(age/3,0,1);
            Vec3 tip = hand.lerp(end,progress);
            double length = tip.distanceTo(hand);
            if (length < .15) continue;
            Vec3 dir = tip.subtract(hand).normalize();
            Vec3 u = dir.cross(Math.abs(dir.y)>.98 ? new Vec3(1,0,0) : new Vec3(0,1,0)).normalize();
            Vec3 v = dir.cross(u);
            int tint = IronwoodLayer.tint(cue.wood());
            int n = Math.clamp((int)Math.ceil(length*6),8,144);
            Vec3[] strand = new Vec3[n+1];
            for (int sign : new int[]{-1,1}) {
                for (int i=0;i<=n;i++) {
                    double t = (double)i/n, a = t*length*4.2;
                    Vec3 radial = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(sign);
                    Vec3 center = hand.lerp(tip,t).add(0,-Math.sin(Math.PI*t)*Math.min(.28,length*.036),0);
                    Vec3 p = center.add(radial.scale(.049));
                    strand[i] = p;
                    if (i>2 && i<n-2 && i%10==(sign+1)*2) {
                        Vec3 edge = radial.cross(dir).scale(.075);
                        Vec3 mid = p.add(radial.scale(.15)).subtract(dir.scale(.09));
                        Vec3 leaf = p.lerp(mid,2);
                        glow.quad(p,mid.add(edge),leaf,mid.subtract(edge),0x46AB36,.85f);
                        glow.line(p,leaf,edge.normalize(),.012,0xADFA52,.75f);
                    }
                }
                mesh.draw(strand,n+1,.058,tint,sign,.08f);
            }
            Vec3 base = tip.subtract(dir.scale(.42));
            for (Vec3 axis : new Vec3[]{u,v,u.scale(-1),v.scale(-1)}) {
                double spread = .19+.11*(1-progress);
                Vec3[] claw = {base,base.add(axis.scale(spread*.72)).add(dir.scale(.08)),
                        base.add(axis.scale(spread)).add(dir.scale(.22)),
                        tip.add(axis.scale(spread*.8)).subtract(dir.scale(.05)),
                        tip.add(axis.scale(.035)).add(dir.scale(.055))};
                mesh.draw(claw,claw.length,.093,tint,2,.36f);
            }
        }
    }
}
