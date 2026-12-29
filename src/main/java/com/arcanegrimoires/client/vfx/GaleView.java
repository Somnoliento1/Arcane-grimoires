package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.GaleLayer.Wind;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.ArcaneVisuals.GaleVolley;
import com.arcanegrimoires.net.ArcaneVisuals.GaleStroke;
import com.arcanegrimoires.net.ArcaneVisuals.WindCue;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class GaleView {
    private record Current(WindCue cue, int start, int life) {}
    private static final List<Current> currents = new ArrayList<>();
    // Network updates may arrive on either side of a frame. Start interpolation
    // at a tick boundary so a fresh segment never renders at its endpoint first.
    private static final java.util.Map<Integer,WindCue> pending = new java.util.HashMap<>();
    private static final Vec3 UP = new Vec3(0,1,0);

    private static final java.util.Map<Integer,Integer> lances = new java.util.HashMap<>();

    static boolean spinning(Player player) {
        return player.isAlive() && !player.isSpectator() && lances.containsKey(player.getId());
    }

    private record Seals(GaleVolley packet, int refreshed) {}
    private static final java.util.Map<Integer,Seals> seals = new java.util.HashMap<>();
    private static final List<GaleStroke> incoming = new ArrayList<>(), flying = new ArrayList<>();

    static void volley(GaleVolley cue, int tick) {
        if (cue.seals()) {
            if (cue.strokes().isEmpty()) seals.remove(cue.owner());
            else seals.put(cue.owner(),new Seals(cue,tick));
        } else if (incoming.size()<320) {
            incoming.addAll(cue.strokes());
        }
    }

    static void receive(WindCue cue, int tick) {
        if (!Double.isFinite(cue.from().lengthSqr()+cue.to().lengthSqr())) return;
        switch (cue.effect()) {
            case TEMPEST, TEMPEST_COLLAPSE, TEMPEST_END -> TempestView.receive(cue,tick);
            case TEMPEST_RELEASE -> {
                TempestView.receive(cue,tick);
                add(cue,tick,13);
            }
            case LANCE -> lances.put(cue.player(),tick+12);
            case LANCE_END -> lances.remove(cue.player());
            case COMPRESS -> {
                lances.remove(cue.player());
                add(cue,tick,6);
            }
            case LANCE_BURST -> add(cue,tick,10);
            case BLADE -> pending.put(cue.player(), cue);
            case CYCLONE -> add(cue,tick,80);
            case REPULSE -> add(cue,tick,12);
            case JUMP -> add(cue,tick,10);
            case DEFLECT -> add(cue,tick,6);
        }
    }

    private static void add(WindCue cue, int tick, int life) {
        if (currents.size()>=128) currents.removeFirst();
        currents.add(new Current(cue,tick,life));
    }

    static void update(ClientLevel level, int tick) {
        TempestView.update(level,tick);
        lances.values().removeIf(expiry -> expiry <= tick);
        seals.values().removeIf(s -> tick-s.refreshed>30);
        flying.clear();
        flying.addAll(incoming);
        incoming.clear();
        currents.removeIf(c -> tick-c.start>=c.life ||
                c.cue.effect()==WindEffect.BLADE && pending.containsKey(c.cue.player()));
        for (WindCue cue : pending.values()) add(cue,tick,2);
        pending.clear();
        for (var current : currents) {
            if (current.cue.effect()==WindEffect.CYCLONE)
                debris(level,current.cue.from(),tick-current.start);
        }
    }

    static void clear() {
        TempestView.clear();
        lances.clear();
        seals.clear();
        incoming.clear();
        flying.clear();
        currents.clear();
        pending.clear();
    }
    static boolean visible() { return TempestView.visible() || !lances.isEmpty() || !currents.isEmpty() || !seals.isEmpty() || !flying.isEmpty(); }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, int tick, float partial) {
        if (!visible()) return;
        Wind wind = new Wind(stack,buffers);
        var client = Minecraft.getInstance();
        TempestView.render(client.level,wind,glow,eye,tick,partial);
        for (int id : lances.keySet()) {
            if (client.level == null || !(client.level.getEntity(id) instanceof Player p) || !spinning(p)) continue;
            Vec3 center = p.getPosition(partial).add(0,p.getBbHeight()*.5,0);
            stack.pushPose();
            stack.translate(center.x,center.y,center.z);
            orient(stack,p.getViewVector(partial));
            drill(wind,p.tickCount+partial,client.getCameraEntity()==p && client.options.getCameraType().isFirstPerson());
            stack.popPose();
        }
        for (var group : seals.values()) {
            int index = 0;
            for (var seal : group.packet.strokes()) {
                Vec3 n = seal.to();
                Vec3 u = UP.cross(n).normalize();
                if (u.lengthSqr()<.5) u = new Vec3(1,0,0);
                Vec3 v = n.cross(u);
                // Concentric, counter-rotating glyphs remain distinct when planting in place.
                double radius = .67+.14*index;
                double spin = (tick+partial)*(index%2==0 ? 1.8 : -1.8)+index*11;
                float opacity = (float)Math.min(.92,eye.distanceTo(seal.from())*.74);
                RunicSeal.draw(glow,Grimoires.get("cutting_gale"),seal.from(),u,v,radius,spin,opacity);
                index++;
            }
        }
        for (var cut : flying) {
            stack.pushPose();
            Vec3 p = cut.from();
            stack.translate(p.x,p.y,p.z);
            blade(wind,glow,cut.to().subtract(p),partial,cut.roll(),.69f);
            stack.popPose();
        }
        for (var current : currents) {
            var cue=current.cue;
            if (cue.from().distanceToSqr(eye)>96*96) continue;
            float age=tick-current.start+partial;
            float t=Math.min(1,age/current.life);
            stack.pushPose();
            Vec3 p=cue.from();
            stack.translate(p.x,p.y,p.z);
            switch (cue.effect()) {
                case BLADE -> blade(wind,glow,cue.to().subtract(p),age,.33f,1);
                case COMPRESS -> {
                    double radius = 1.55 - 1.04*t*t;
                    glow.sphere(Vec3.ZERO,radius,age*.63,0xB9EBD1,0xFFFFFF,.82F);
                    for (int i=0;i<3;i++) {
                        stack.pushPose();
                        stack.mulPose(Axis.ZP.rotation(i*1.0472F));
                        for (int k=0;k<12;k++) {
                            stack.mulPose(Axis.YP.rotation(.523599F));
                            stack.pushPose();
                            stack.mulPose(Axis.YP.rotation(age*.67F));
                            wind.box(0,0,radius,.42*radius,.13,.08,k%3==0,.64);
                            stack.popPose();
                        }
                        stack.popPose();
                    }
                }
                case TEMPEST_RELEASE -> {
                    wave(wind,t);
                    TempestView.launch(wind,glow,t);
                }
                case LANCE_BURST -> {
                    wave(wind,t);
                    glow.sphere(Vec3.ZERO,.5+5.5*t,age*.27,0xFFFFFF,0xB9EBD1,.66F*(1-t));
                }
                case CYCLONE -> cyclone(wind,age);
                case REPULSE -> wave(wind,t);
                case JUMP -> jump(wind,t);
                case DEFLECT -> flash(wind,glow,cue.to(),t);
            }
            stack.popPose();
        }
    }

    // Local +Z follows each actual segment, including a change of direction at a portal.
    private static void orient(PoseStack pose, Vec3 direction) {
        pose.mulPose(Axis.YP.rotation((float)Math.atan2(direction.x,direction.z)));
        pose.mulPose(Axis.XP.rotation((float)-Math.atan2(direction.y,direction.horizontalDistance())));
    }

    private static void drill(Wind wind, float age, boolean firstPerson) {
        PoseStack pose = wind.pose;
        // A broad broken rim curls down to a single point. Leave the pilot a clear sightline.
        for (int vane=0; vane<4; vane++) {
            for (int i=0; i<22; i++) {
                double t = i/21.0, r = 1.18*(1-t)+.055;
                double z = -1.35 + t*3.32;
                if (firstPerson && z > .78) continue;
                double alpha = Math.min(1,.2+t*4)*(firstPerson ? .23 : .77);
                pose.pushPose();
                pose.mulPose(Axis.ZP.rotation((float)(vane*Math.PI*.5 + age*.73 - t*5.4)));
                pose.translate(r,0,z);
                pose.mulPose(Axis.YP.rotation(-.34F));
                pose.mulPose(Axis.XP.rotation((float)Math.atan(1.63*r)));
                wind.box(0,0,0,.085+.09*r,.10+.33*r,.25+.4*r,false,alpha);
                wind.box(.046,.045+.12*r,0,.077,.05+.092*r,.26+.4*r,true,alpha*1.25);
                pose.popPose();
            }
        }
    }

    static void blade(Wind wind, ArcaneMesh glow, Vec3 delta, float age, float roll, float scale) {
        if (delta.lengthSqr()<.00001) return;
        var pose=wind.pose;
        Vec3 head=delta.scale(Math.min(1,age));
        pose.translate(head.x,head.y,head.z);
        orient(pose,delta);
        pose.mulPose(Axis.ZP.rotation(roll));
        pose.scale(scale,scale,scale);
        // Stepped leading edge, a deeper white spine and swept-back winglets.
        for (int i=-6;i<=6;i++) {
            double t=Math.abs(i)/6., z=-.63*t*t, x=i*.135, depth=.34-.25*t;
            wind.box(x,0,z-depth*.5,.144,.118-.076*t,depth,false,.91);
            wind.box(x,0,z-depth*.52,.135,.145-.121*t,depth*.35,true,1);
            if (i%2==0) {
                Vec3 p=new Vec3(x,0,z-depth);
                glow.line(p,p.add(x*.11,.025,-1.36+.74*t),UP,.036-.02*t,0xB9EBD1,.48f);
                wind.box(x,0,z-depth-.24,.06,.032,.41,false,.39);
            }
        }
    }

    // Follow the tangential pull with a rising stream of local terrain fragments.
    private static void debris(ClientLevel level, Vec3 origin, int age) {
        // Spawn along rising helices, with velocity tangent to each spiral.
        for (int stream=0;stream<3;stream++) {
            double h = ((age+stream*13)%39)/39.;
            double angle = age*.39+stream*2.094;
            double radius = .52+2.28*h*h+.76*h;
            double dx=Math.cos(angle), dz=Math.sin(angle);
            Vec3 cloud=origin.add(dx*radius,.12+h*5.4,dz*radius);
            level.addParticle(ParticleTypes.CLOUD,cloud.x,cloud.y,cloud.z,-dz*.13,.105,dx*.13);
            if ((age+stream*3)%8==0)
                level.addParticle(ParticleTypes.GUST,cloud.x,cloud.y,cloud.z,-dz*.1,.12,dx*.1);
        }
        double a = age * 2.4;
        double x = Math.cos(a), z = Math.sin(a);
        Vec3 foot = origin.add(x*1.05,.04,z*1.05);
        if (age % 3 == 0)
            level.addParticle(ParticleTypes.GUST,foot.x,foot.y+.15,foot.z,0,.08,0);
        BlockPos below = BlockPos.containing(foot.add(0,-.25,0));
        var floor = level.getBlockState(below);
        if (floor.getRenderShape() == RenderShape.MODEL) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,floor),
                    foot.x,foot.y,foot.z,-z*.21-x*.08,.29,x*.21-z*.08);
        }
        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.AZALEA_LEAVES.defaultBlockState()),
                foot.x,foot.y+.13,foot.z,-z*.16,.38,x*.16);
    }

    private static void cyclone(Wind w, float age) {
        double form = Math.min(1,Math.min((age+1)/6,(80-age)/8));
        double scale = form*(2-form);
        var pose = w.pose;
        // Staggered banks of voxels wrap around a narrow foot and flare into a broken rim.
        for (int strand=0;strand<10;strand++) {
            int layer = strand<5 ? 0 : strand<8 ? 1 : 2;
            int count = layer==0 ? 5 : layer==1 ? 3 : 2;
            double phase = -age*(.34+.105*layer) + strand*Math.PI*2/count;
            for (int i=0;i<44;i++) {
                double h = i/43.;
                double a = phase + h*(10.6+layer*1.8);
                double r = (.55 + 1.62*h + 1.03*h*h)*(1-.245*layer)*scale;
                double y = (.09+5.72*h)*scale;
                double sway = .23*h*Math.sin(age*.127+3*h);
                double width = .09+(.255+.042*layer)*r;
                double thickness = (.42+.43*h+.055*Math.sin(phase+i*.6))*scale;
                pose.pushPose();
                pose.translate(sway,y,.18*h*Math.cos(age*.127+3*h));
                pose.mulPose(Axis.YP.rotation((float)a));
                pose.translate(0,0,r);
                pose.mulPose(Axis.ZP.rotation((float)Math.atan2(.133*scale,width)));
                double opacity = form*(.44-.055*layer+.09*Math.sin(i*.73+strand));
                w.box(0,0,0,width*1.12,thickness,.21+.13*h,false,opacity);
                if (layer==0 && (i+strand*3)%9<6) {
                    w.box(0,thickness*.41,.106+h*.065,width*1.06,thickness*.24,.095,true,opacity);
                }
                if (i%7==2) {
                    w.box(-width*.45,-thickness*.65,.23,width*.68,.065,.074,true,form*.55);
                }
                pose.popPose();
            }
        }
        // Small flecks stay entrained in the moving column instead of drifting off.
        for (int i=0;i<40;i++) {
            double h=((age+i*7)%31)/31.;
            double r=(.71+1.68*h+1.2*h*h)*scale;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(i*2.4f-age*.41f));
            pose.translate(0,.18+5.45*h,r);
            pose.mulPose(Axis.ZP.rotation(-.46f));
            w.box(0,0,0,.16+.19*h,.066,.071,i%3==0,form*(1-h*.7));
            pose.popPose();
        }
        // Low sweeping vanes connect the loose debris to the funnel.
        for (int i=0;i<9;i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(-age*.34f+i*.69813f));
            pose.translate(0,.12+.06*(i%3),scale*(.76+.22*(i%3)));
            pose.mulPose(Axis.YP.rotation(.48f));
            w.box(0,0,0,.62*scale,.087,.19,i%3==0,.64*form);
            pose.popPose();
        }
    }

    private static void wave(Wind w, float t) {
        var pose=w.pose;
        double radius=.55+6.45*t;
        double fade=Math.min(1,(1-t)*4);
        for (int lane=0;lane<2;lane++) {
            for (int ray=0;ray<6;ray++) {
                double offset=ray*Math.PI/3+lane*.51+t*(lane==0?1.75:-1.35);
                for (int i=0;i<9;i++) {
                    double s=i/8., a=offset+s*.81, r=radius*(1-.13*lane-.09*s);
                    double y=lane==0?-.46+.45*s:.04+t*(.32+1.54*s);
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotation((float)a));
                    pose.translate(0,y,r);
                    pose.mulPose(Axis.ZP.rotation(lane==0?.11f:.38f));
                    w.box(0,0,0,r*.125,.055+.18*s,.073+.1*s,false,fade*(.25+.59*s));
                    if (i>=4) w.box(0,.022+.09*s,.017,r*.122,.033,.09,true,fade*.89);
                    pose.popPose();
                }
            }
        }
    }

    private static void jump(Wind w, float t) {
        for (int i=0;i<10;i++) {
            w.pose.pushPose();
            w.pose.mulPose(Axis.YP.rotation(i*.628319f+t*.48f));
            double r=.12+t*(i%2==0?1.18:.78);
            w.box(0,.07+.15*t,r,.23,.12,.32,false,.8*(1-t));
            w.box(0,.16+t*.27,r-.09,.13,.095,.23,true,.95*(1-t));
            w.box(0,.27+t*.54,r*.78,.05,.22,.05,false,.74*(1-t));
            w.pose.popPose();
        }
    }

    private static void flash(Wind w, ArcaneMesh glow, Vec3 normal, float t) {
        orient(w.pose,normal);
        float fade=1-t;
        for (int i=0;i<8;i++) {
            w.pose.pushPose();
            w.pose.mulPose(Axis.ZP.rotation(i*.7853982f+t*.32f));
            double r=.12+.48*t, length=(i%2==0?.38:.2)*fade;
            w.box(0,r,.16*t,.058,length,.06,i%2==0,fade);
            glow.line(new Vec3(0,r,0),new Vec3(0,r+length,.23*t),new Vec3(1,0,0),.031,0xB9EBD1,fade);
            w.pose.popPose();
        }
        glow.cross(new Vec3(0,-.24*fade,0),new Vec3(0,.24*fade,0),.16*fade,0xFFFFFF,fade);
    }
}
