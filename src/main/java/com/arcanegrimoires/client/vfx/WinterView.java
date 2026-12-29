package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.IceSpells;
import com.arcanegrimoires.magic.IceCrown;
import com.arcanegrimoires.magic.Blizzard;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;
import com.arcanegrimoires.client.vfx.GaleLayer.Wind;
import com.arcanegrimoires.net.ArcaneVisuals.IceCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class WinterView {
    private static final Map<Integer,Integer> crowns = new HashMap<>();
    private static final Map<Integer,Pulse> trapped = new HashMap<>();

    public static boolean holdShot(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof net.minecraft.world.entity.projectile.Projectile)) return false;
        var pulse = trapped.get(entity.getId());
        if (pulse==null) return false;
        entity.setPos(pulse.cue.from());
        entity.setOldPosAndRot();
        return true;
    }

    private static int sculptor = -1, sculptEnd;

    public static boolean canRaisePillar(net.minecraft.client.player.LocalPlayer player) {
        if (player.getId()!=sculptor || !player.isAlive() || player.isSpectator()) return false;
        var book = com.arcanegrimoires.client.ArcaneClient.activeBook();
        return book!=null && book.id.equals("eternal_winter");
    }

    private static final RenderType ICE = RenderType.entityTranslucentEmissive(
            ArcaneGrimoires.id("textures/entity/eternal_winter.png"));
    private static final RenderType SHELL = RenderType.entityTranslucent(
            ResourceLocation.withDefaultNamespace("textures/block/ice.png"));
    private static final DustParticleOptions FROST = new DustParticleOptions(new Vector3f(185/255F,235/255F,1),.92F);
    private record Front(IceCue cue,int start,Vec3 launch) {}
    private static final List<Front> fronts = new ArrayList<>();
    private static int rimeEnd, victim = -1;
    private static final List<Pulse> waves = new ArrayList<>();
    private static final Map<Integer,Integer> frozen = new HashMap<>();
    private record Pulse(IceCue cue,int start) {}
    private static final Map<Integer,Integer> shields = new HashMap<>();
    private static final Map<BlockPos,Integer> tiles = new HashMap<>();
    private static final List<Pulse> flashes = new ArrayList<>();
    private static final List<IceCue> pending = new ArrayList<>(), shots = new ArrayList<>();
    private static final Vec3 UP = new Vec3(0,1,0);

    static void receive(IceCue cue,int tick) {
        switch (cue.effect()) {
            case ICE_AGE -> IceAgeView.receive(cue,tick);
            case SARCOPHAGUS, SARCOPHAGUS_ANCHOR -> SarcophagusView.receive(cue,tick);
            case BLIZZARD -> {
                var caster = Minecraft.getInstance().level.getEntity(cue.player());
                Vec3 launch = caster == null ? cue.from().add(cue.to().scale(1.8)).add(0,1.62,0)
                        : caster.getEyePosition().add(caster.getLookAngle().scale(1.8));
                fronts.add(new Front(cue,tick,launch));
            }
            case RIME -> {
                rimeEnd = tick+Blizzard.TICKS;
                victim = cue.player();
            }
            case NOVA -> waves.add(new Pulse(cue,tick));
            case FROZEN -> frozen.merge(cue.player(),tick+(int)cue.to().y,Math::max);
            case ICICLE -> pending.add(cue);
            case FLASH, ICE_SPARK -> flashes.add(new Pulse(cue,tick));
            case MIRROR -> shields.put(cue.player(),tick+Math.min(15,150-(int)cue.to().y));
            case FROST_SHOT -> trapped.put(cue.player(),new Pulse(cue,tick));
            case CROWN -> {
                if (cue.to().y<=0) crowns.remove(cue.player());
                else crowns.put(cue.player(),tick+(int)cue.to().y);
            }
            case SCULPT -> {
                sculptor = cue.to().x>0 ? cue.player() : -1;
                sculptEnd = tick+(int)cue.to().y;
            }
            case BRIDGE -> tiles.put(BlockPos.containing(cue.from()).below(),tick+(int)cue.to().y);
        }
    }

    static void clear() {
        sculptor = -1;
        IceAgeView.clear();
        SarcophagusView.clear();
        crowns.clear();
        trapped.clear();
        fronts.clear();
        victim = -1;
        frozen.clear();
        waves.clear();
        shields.clear();
        tiles.clear();
        flashes.clear();
        shots.clear();
        pending.clear();
    }

    static void update(ClientLevel level,int tick) {
        if (tick>=sculptEnd) sculptor = -1;
        IceAgeView.tick(level,tick);
        SarcophagusView.tick(level,tick);
        crowns.values().removeIf(end -> end<=tick);
        trapped.values().removeIf(pulse -> tick-pulse.start>=pulse.cue.to().y);
        var cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int id : crowns.keySet()) {
            var owner = level.getEntity(id);
            if (owner==null || !owner.isAlive() || owner.distanceToSqr(cameraPos)>44*44) continue;
            // Uniform disk plus a sparse outer rim. Leave breathing room near the camera.
            for (int i=0;i<7;i++) {
                double a = level.random.nextDouble()*2*Math.PI;
                double r = IceCrown.OUTER*(i==0 ? .97 : Math.sqrt(level.random.nextDouble()));
                double x = owner.getX()+r*Math.cos(a), z = owner.getZ()+r*Math.sin(a);
                double dx = x-cameraPos.x, dz = z-cameraPos.z;
                if (dx*dx+dz*dz<1.45) continue;
                double y = owner.getY()+2.8+level.random.nextDouble()*3.5;
                if (level.getBlockState(BlockPos.containing(x,y,z)).isAir())
                    level.addParticle(ParticleTypes.SNOWFLAKE,x,y,z,-.035*Math.sin(a),
                            -.19-level.random.nextDouble()*.12,.035*Math.cos(a));
            }
        }
        fronts.removeIf(front -> tick-front.start>Blizzard.TICKS);
        for (var front : fronts) snowstorm(level,front,tick-front.start);
        var client = Minecraft.getInstance();
        if (tick<rimeEnd && client.player!=null && client.player.getId()==victim && client.player.isAlive()) {
            var camera = client.gameRenderer.getMainCamera();
            Vec3 origin = camera.getPosition().add(new Vec3(camera.getLookVector()).scale(.83));
            for (int i=0;i<3;i++) {
                double a = tick*.21+i*2.09;
                Vec3 p = origin.add(new Vec3(camera.getLeftVector()).scale(.72*Math.cos(a)))
                        .add(new Vec3(camera.getUpVector()).scale(.46*Math.sin(a)));
                level.addParticle(ParticleTypes.SNOWFLAKE,p.x,p.y,p.z,0,-.02,0);
            }
        }
        waves.removeIf(w -> tick-w.start>IceSpells.WAVE_TICKS);
        for (var w : waves) breeze(level,w.cue.from(),tick-w.start);
        frozen.entrySet().removeIf(entry -> {
            if (tick<entry.getValue()) return false;
            var target = level.getEntity(entry.getKey());
            if (target!=null && target.isAlive()) {
                var box = target.getBoundingBox();
                var shards = new BlockParticleOption(ParticleTypes.BLOCK,Blocks.ICE.defaultBlockState());
                var random = level.random;
                for (int i=0;i<36;i++) {
                    double a = i*Math.PI/18, dx = Math.cos(a), dz = Math.sin(a);
                    level.addParticle(i%4==0 ? ParticleTypes.SNOWFLAKE : shards,
                            box.getCenter().x+dx*(box.getXsize()*.5+.1), box.minY+random.nextDouble()*box.getYsize(),
                            box.getCenter().z+dz*(box.getZsize()*.5+.1),dx*.26,random.nextDouble()*.33,dz*.26);
                }
            }
            return true;
        });
        shields.values().removeIf(end -> end<=tick);
        tiles.entrySet().removeIf(tile -> {
            if (tile.getValue()>tick) return false;
            Vec3 p = Vec3.atBottomCenterOf(tile.getKey().above());
            if (client.player==null || client.player.distanceToSqr(p)>32*32) return true;
            for (int i=0;i<3;i++) {
                double a = i*Math.TAU/9;
                level.addParticle(ParticleTypes.SNOWFLAKE,p.x+.32*Math.cos(a),p.y+.04,p.z+.32*Math.sin(a),
                        .13*Math.cos(a),.08+level.random.nextDouble()*.13,.13*Math.sin(a));
            }
            return true;
        });
        flashes.removeIf(f -> tick-f.start>=9);
        shots.clear();
        shots.addAll(pending);
        pending.clear();
    }

    static boolean visible() {
        return !IceAgeView.scenes().isEmpty() || SarcophagusView.visible() || !crowns.isEmpty() || !trapped.isEmpty() || !fronts.isEmpty() || !frozen.isEmpty() || !shields.isEmpty() || !tiles.isEmpty() || !shots.isEmpty() || !flashes.isEmpty();
    }

    static void render(PoseStack pose, MultiBufferSource buffers, ArcaneMesh glow, ClientLevel level,
                       Vec3 eye,int tick,float partial) {
        if (!visible() || level==null) return;
        SarcophagusView.render(pose,buffers,glow,eye,tick+partial);
        for (int id : frozen.keySet()) {
            var target = level.getEntity(id);
            if (target==null || !target.isAlive() || target.distanceToSqr(eye)>64*64) continue;
            var box = target.getBoundingBox();
            Vec3 center = box.getCenter().add(target.getPosition(partial).subtract(target.position()));
            boolean inside = box.inflate(.12).contains(eye);
            pose.pushPose();
            pose.translate(center.x,center.y,center.z);
            pose.scale((float)box.getXsize()+.24F,(float)box.getYsize()+.18F,(float)box.getZsize()+.24F);
            var out = buffers.getBuffer(SHELL);
            for (int face=0;face<6;face++) {
                pose.pushPose();
                if (face<4) pose.mulPose(Axis.YP.rotationDegrees(90*face));
                else pose.mulPose(Axis.XP.rotationDegrees(face==4 ? 90 : -90));
                for (int corner=0;corner<4;corner++) {
                    int u = corner>=2 ? 1 : 0, v = corner==0 || corner==3 ? 0 : 1;
                    out.addVertex(pose.last().pose(),u-.5F,.5F-v,.5F)
                            .setColor(inside ? 0x29BDEBFF : 0xA9E1FAFF).setUv(u,v)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(pose.last(),0,0,1);
                }
                pose.popPose();
            }
            pose.popPose();
        }
        Wind ice = new Wind(pose,buffers,ICE);
        for (int id : crowns.keySet()) {
            var owner = level.getEntity(id);
            if (owner==null || !owner.isAlive() || owner.distanceToSqr(eye)>64*64) continue;
            float time = tick+partial;
            Vec3 top = owner.getPosition(partial).add(0,owner.getBbHeight()+.15+.035*Math.sin(time*.11),0);
            if (top.distanceToSqr(eye)<.64) continue;
            pose.pushPose();
            pose.translate(top.x,top.y,top.z);
            pose.mulPose(Axis.YP.rotation(time*.035F));
            for (int i=0;i<12;i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(i*30));
                // A continuous sapphire band with a pale lip and stepped crystal points.
                ice.box(0,0,.432,.244,.098,.079,false,1,0x539BEB);
                ice.box(0,-.046,.438,.245,.028,.089,true,1,0xBDEBFF);
                pose.translate(0,.025,.438);
                pose.mulPose(Axis.XP.rotationDegrees(12));
                double h = i%3==0 ? .39 : .20;
                for (int k=0;k<4;k++) {
                    double w = .166-.041*k;
                    ice.box(0,(k+.5)*h/4,0,w,h/4+.005,w*.72,k==3,1,k<2?0x77C6FF:0xBDEBFF);
                }
                ice.box(0,.035,.065,.063,.087,.026,true,1,0xD8F6FF);
                pose.popPose();
            }
            pose.popPose();
        }
        for (var pulse : trapped.values()) {
            Vec3 p = pulse.cue.from();
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(Axis.ZP.rotationDegrees(25));
            ice.box(0,0,0,.48,.58,.48,false,.59,0xBDEBFF);
            ice.box(0,.32,0,.19,.16,.19,true,.83);
            pose.popPose();
        }
        for (var front : fronts) drawFront(ice,front,tick-front.start+partial);
        for (var cue : shots) {
            Vec3 v = cue.to().subtract(cue.from());
            Vec3 p = cue.from().lerp(cue.to(),partial);
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(Axis.YP.rotation((float)Math.atan2(v.x,v.z)));
            pose.mulPose(Axis.XP.rotation((float)-Math.atan2(v.y,v.horizontalDistance())));
            pose.mulPose(Axis.ZP.rotation((tick+partial)*.31F));
            pose.scale(1.3F,1.3F,1.3F);
            for (int i=0;i<7;i++) {
                double w = .08+.055*i;
                ice.box(0,0,-.125-.25*i,w,w,.26,false,.82);
                ice.box(0,0,-.125-.25*i,w*.55,w*.55,.27,true,1);
            }
            for (int i=0;i<4;i++) {
                pose.mulPose(Axis.ZP.rotationDegrees(90));
                ice.box(.207,0,-1.34,.21,.074,.68,true,.92);
                ice.box(.33,0,-1.62,.15,.07,.54,false,.9);
                ice.box(.43,0,-1.82,.09,.05,.34,true,.85);
            }
            pose.popPose();
        }
        tiles.forEach((pos,end) -> {
            Vec3 p = Vec3.atBottomCenterOf(pos.above());
            if (eye.distanceToSqr(p)>48*48) return;
            var base = level.getBlockState(pos);
            if (!base.is(Blocks.PACKED_ICE) && !base.is(Blocks.BLUE_ICE)) return;
            var snow = level.getBlockState(pos.above());
            if (snow.is(Blocks.SNOW)) p = p.add(0,snow.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS)/8.,0);
            double a = Math.min(1,(end-tick-partial)/8.);
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (tiles.containsKey(pos.relative(dir))) continue;
                pose.pushPose();
                pose.translate(p.x,p.y,p.z);
                pose.mulPose(Axis.YP.rotationDegrees(-dir.toYRot()));
                ice.box(0,.013,.446,1,.032,.108,false,.95*a);
                ice.box(0,.033,.477,1,.018,.04,true,.86*a);
                for (int k=-1;k<=1;k++) ice.box(k*.32,.012,.36,.055,.03,.13,true,.72*a);
                pose.popPose();
            }
        });
        for (int id : shields.keySet()) {
            var player = level.getEntity(id);
            if (player==null || !player.isAlive()) continue;
            boolean local = Minecraft.getInstance().getCameraEntity()==player
                    && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            float yaw = player.getViewYRot(partial);
            Vec3 p = player.getEyePosition(partial).add(Vec3.directionFromRotation(0,yaw).scale(.93)).add(0,-.4,0);
            pose.pushPose();
            pose.translate(p.x,p.y,p.z);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            mirror(ice,local,tick+partial);
            pose.popPose();
        }
        for (Pulse flash : flashes) {
            float t = (tick+partial-flash.start)/9F;
            Vec3 p=flash.cue.from(), side=UP.cross(flash.cue.to());
            if (flash.cue.effect()==com.arcanegrimoires.net.ArcaneVisuals.IceEffect.ICE_SPARK) {
                float fade = Math.max(0,1-2*t);
                if (fade>0) glow.sphere(p,.18+.65*t,t*4,0x55BFFF,0xBDEBFF,fade);
                continue;
            }
            for (int i=0;i<2;i++)
                glow.ring(p,side,UP,.12+t*(1.32+i*.68),t*2,24,.108*(1-t),i==0?0xFFFFFF:0xBDEBFF,1-t);
            glow.sphere(p,.32*(1-t),t*3,0xBDEBFF,0xFFFFFF,1-t);
        }
    }

    private static void snowstorm(ClientLevel level,Front pulse,int age) {
        Vec3 dir = pulse.cue.to();
        Vec3 path = pulse.cue.from().add(dir.scale(Blizzard.distance(age)));
        Vec3 center = pulse.launch.lerp(path,Math.clamp((age-1)/7.,0,1));
        var random = level.random;
        for (int i=0;i<34;i++) {
            double x = (random.nextDouble()*2-1)*Blizzard.HALF_WIDTH;
            double height = random.nextDouble()*2.7;
            double curl = Math.sin(age*.32+x*.9+height)*.42;
            Vec3 p = center.add(-dir.z*x,height+.08,dir.x*x).add(dir.scale(curl));
            double speed = .15+random.nextDouble()*.29;
            level.addParticle(i%15==0 ? ParticleTypes.GUST : i%4==0 ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE,
                    p.x,p.y,p.z,dir.x*speed,.055+curl*.16,dir.z*speed);
            if (i%6==0) level.addParticle(FROST,p.x,p.y,p.z,dir.x*.24,.02,dir.z*.24);
        }
    }

    private static void drawFront(Wind ice,Front pulse,float age) {
        Vec3 dir = pulse.cue.to();
        Vec3 center = pulse.cue.from().add(dir.scale(Blizzard.distance(age)));
        var pose = ice.pose;
        pose.pushPose();
        pose.translate(center.x,center.y,center.z);
        pose.mulPose(Axis.YP.rotation((float)Math.atan2(dir.x,dir.z)));
        double fade = Math.clamp(Math.min((age+1)/5,(Blizzard.TICKS+1-age)/6),0,1);
        // Broken, rolling crests curl over the leading edge of the moving front.
        for (int row=0;row<7;row++) {
            double phase = age*.29+row*Math.TAU/7;
            for (int i=0;i<24;i++) {
                double x = (i-11.5)/3;
                double a = phase+.63*Math.sin(x*1.2+age*.13);
                double y = 1.42+1.16*Math.sin(a)+.12*Math.sin(2*x-age*.18);
                double z = .86*Math.cos(a)-x*x*.038;
                double light = .5+.5*Math.cos(x*1.8+phase);
                pose.pushPose();
                pose.translate(x,y,z);
                pose.mulPose(Axis.XP.rotation((float)-a));
                pose.mulPose(Axis.ZP.rotation((float)(.41*Math.cos(x*1.2+age*.13))));
                ice.box(0,0,0,.42,.37+.32*light,.18,false,fade*(.19+.32*light),0xBDEBFF);
                if (light>.31) ice.box(0,.19,.085,.39,.072,.076,true,fade*.82);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void breeze(ClientLevel level,Vec3 center,int age) {
        double radius = age*(double)IceSpells.NOVA_RADIUS/IceSpells.WAVE_TICKS;
        int count = 10+(int)(radius*3);
        for (int i=0;i<count;i++) {
            double a = i*Math.TAU/count + age*.47;
            double dx = Math.cos(a), dz = Math.sin(a);
            double x = center.x+radius*dx, z = center.z+radius*dz;
            double y = center.y;
            BlockPos column = BlockPos.containing(x,y,z);
            for (int h=1;h>=-3;h--) {
                var pos = column.above(h);
                var shape = level.getBlockState(pos).getCollisionShape(level,pos);
                if (!shape.isEmpty()) {
                    y = pos.getY()+shape.max(Direction.Axis.Y);
                    break;
                }
            }
            y += .08+level.random.nextDouble()*.26;
            level.addParticle(ParticleTypes.SNOWFLAKE,x,y,z,dx*.26,.07,dz*.26);
            if (i%2==0) level.addParticle(FROST,x,y,z,dx*.14,.035,dz*.14);
            if (i%4==0) level.addParticle(ParticleTypes.CLOUD,x,y,z,dx*.14,.015,dz*.14);
            if (i%8==0) level.addParticle(ParticleTypes.GUST,x,y,z,dx*.18,.02,dz*.18);
        }
    }

    private static void mirror(Wind ice,boolean local,float time) {
        double rim = local ? .5 : .98;
        ice.box(0,0,0,1.51,1.65,.085,false,local?.025:.34);
        for (int s : new int[]{-1,1}) {
            ice.box(s*.825,0,0,.19,1.68,.19,false,rim);
            ice.box(s*.925,0,0,.055,1.42,.21,true,rim);
            for (int i=0;i<3;i++) {
                ice.box(0,s*(.88+i*.126),0,1.57-i*.41,.145,.19,false,rim);
                ice.box(0,s*(.94+i*.126),0,1.57-i*.41,.037,.202,true,rim);
            }
            for (int i=-1;i<=1;i++) {
                double y=i*.55;
                double light=rim*(.85+.14*Math.sin(time*.16+i));
                ice.box(s*.825,y,0,.036,.31,.22,true,light);
                for (int k=1;k<=2;k++)
                    ice.box(s*(.825-k*.047),y+.11-k*.054,0,.06,.067,.225,true,light);
            }
            for (int k=0;k<5;k++)
                ice.box(s*(.54-.1*k),-.41-.087*k,0,.11,.1,.142,true,rim*.78);
        }
        for (int k=-2;k<=2;k++)
            ice.box(0,-.54+k*.083,0,.42-.154*Math.abs(k),.084,.19,true,rim);
    }
}
