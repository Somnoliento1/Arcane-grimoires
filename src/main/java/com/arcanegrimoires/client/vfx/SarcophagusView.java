package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals.IceCue;
import com.arcanegrimoires.net.ArcaneVisuals.IceEffect;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

import static com.arcanegrimoires.magic.GlacialSarcophagus.*;

/** The jaws and crystal are visual voxels. Only the server moves the captives. */
final class SarcophagusView {
    private record Scene(Vec3 center, float yaw, int start, double lift) {}
    private record Anchor(int caster,Vec3 base,double height) {}
    private static final Map<Integer,Anchor> anchors = new HashMap<>();
    private static final Map<Integer,Scene> scenes = new HashMap<>();
    private static final RenderType ICE = RenderType.entityTranslucent(
            ResourceLocation.withDefaultNamespace("textures/block/ice.png"));

    static void receive(IceCue cue,int tick) {
        if (cue.effect()==IceEffect.SARCOPHAGUS_ANCHOR) {
            int caster = (int)cue.to().x;
            if (cue.to().y<0) anchors.computeIfPresent(cue.player(),(id,a) -> a.caster==caster ? null : a);
            else anchors.put(cue.player(),new Anchor(caster,cue.from(),cue.to().y));
            return;
        }
        int age = (int)cue.to().y;
        if (age<0) scenes.remove(cue.player());
        else scenes.put(cue.player(),new Scene(cue.from(),(float)cue.to().x,tick-age,cue.to().z));
    }

    static void clear() { scenes.clear(); anchors.clear(); }
    static boolean visible() { return !scenes.isEmpty(); }
    static void tick(ClientLevel level,int tick) {
        scenes.values().removeIf(s -> tick-s.start>=IMPACT+14);
        // Match both interpolation endpoints to the shell clock. Vanilla's remote
        // entity smoothing would otherwise trail the crystal by several ticks.
        anchors.entrySet().removeIf(entry -> {
            Anchor a = entry.getValue();
            Scene s = scenes.get(a.caster);
            if (s==null || tick-s.start<CLOSE || tick-s.start>=IMPACT) return true;
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity e) || !e.isAlive()) return true;
            int age = tick-s.start;
            Vec3 prev = anchor(a.base,s.center,a.height,age,s.lift);
            Vec3 next = anchor(a.base,s.center,a.height,age+1,s.lift);
            if (!level.noBlockCollision(e,e.getBoundingBox().move(next.subtract(e.position())))) return false;
            e.setDeltaMovement(Vec3.ZERO);
            e.resetFallDistance();
            if (e!=Minecraft.getInstance().player)
                e.lerpTo(next.x,next.y,next.z,e.getYRot(),e.getXRot(),0);
            e.setPos(next);
            e.xo = e.xOld = prev.x;
            e.yo = e.yOld = prev.y;
            e.zo = e.zOld = prev.z;
            return false;
        });
    }

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh light, Vec3 eye,float time) {
        for (Scene s : scenes.values()) {
            if (eye.distanceToSqr(s.center)>80*80) continue;
            double age = Math.max(0,time-s.start);
            stack.pushPose();
            stack.translate(s.center.x,s.center.y,s.center.z);
            stack.mulPose(Axis.YP.rotation(s.yaw));
            double lift = elevation(age,s.lift);
            double fade = 1-ease((age-IMPACT)/7);
            if (fade>0) {
                arm(stack,buffers,-1,age,lift,fade);
                arm(stack,buffers,1,age,lift,fade);
            }
            if (age>=IMPACT) {
                burst(stack,buffers,light,(age-IMPACT)/14);
            } else {
                if (age<CLOSE) light.circle(new Vec3(0,.055,0),RADIUS*(1-closure(age)),age*.05,
                        48,0xBDEBFF,.58F);
                if (age>15) shell(stack,buffers,age,lift,eye.distanceToSqr(s.center.add(0,lift+1.4,0))<6);
            }
            stack.popPose();
        }
    }

    private static void arm(PoseStack stack,MultiBufferSource buffers,int sign,double age,double lift,double fade) {
        double close = closure(age);
        double grow = ease((age-(sign<0 ? 0 : 1))/10);
        double root = RADIUS+.65-close*2.15;
        double palm = RADIUS+.23-close*4.26;
        double top = lift+1.48+(1-close)*.93;
        double sweep = sign*.72*(1-close);
        // A bowed, buttressed trunk runs from a fixed foot to the moving wrist.
        // Index from the wrist so new segments grow out of the ground without
        // moving the existing spurs or swapping their materials between frames.
        double armLength = 5+lift;
        for (int i=0;i<=Math.ceil(armLength);i++) {
            double t = Math.max(0,1-i/armLength);
            double bow = Math.sin(t*Math.PI);
            double x = root+(palm-root)*t+(1.28+.25*sign)*bow;
            double y = -.34+top*t+bow*.25;
            double z = sweep*t+.47*Math.sin(t*5+sign);
            double size = fade*ease((grow-t*.53)/.47)*ease(armLength+1-i);
            double w = 1.44-.38*t;
            block(stack,buffers,sign*x,y,z,w,1.25,1.65,size,i%3!=1);
            block(stack,buffers,sign*(x+.5),y+.14,z+.91*sign,.87,1.04,.85,size,i%2==0);
            if ((i&1)==0) {
                block(stack,buffers,sign*(x+.95),y+.36,z-.43*sign,.87,1.04,.86,size,false);
                block(stack,buffers,sign*(x+1.31),y+.95,z-.43*sign,.49,.77,.52,size,true);
            }
        }
        double grip = fade*ease((grow-.39)/.61);
        block(stack,buffers,sign*palm,top,sweep,1.53,1.86,2.54,grip,true);
        // Three split prongs reach over the shell; a shorter opposing claw hooks underneath.
        for (int finger=-1;finger<=1;finger++) {
            int length = finger==0 ? 5 : (finger==sign ? 4 : 3);
            for (int k=0;k<length;k++) {
                double u = (double)k/(length-1);
                double inward = .12*k+u*u*(1.45*close-.8);
                double y = top+.89+k*.79-u*u*close*1.29;
                double z = sweep+finger*(.97+u*.68)-sign*u*.32;
                double w = 1.12-.52*u;
                block(stack,buffers,sign*(palm-inward),y,z,w,1.08-u*.28,w,
                        fade*ease((grow-.44-u*.36)/.20),(k+finger)%3!=0);
            }
        }
        for (int k=0;k<3;k++) {
            block(stack,buffers,sign*(palm-.56*k),top-.82-.32*k,sweep-sign*.59,
                    1.1-.13*k,.94,.91,grip,k!=1);
        }
    }

    private static void block(PoseStack pose,MultiBufferSource buffers,double x,double y,double z,
                              double w,double h,double d,double scale,boolean blue) {
        if (scale<.01) return;
        pose.pushPose();
        pose.translate(x,y,z);
        pose.scale((float)(scale*w),(float)(scale*h),(float)(scale*d));
        pose.translate(-.5,-.5,-.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                (blue ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(),pose,buffers,
                LightTexture.pack(12,15),OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static boolean crystal(int x,int y,int z) {
        int limit = switch (y) {
            case -2 -> 2;
            case -1,0 -> 5;
            case 1 -> 4;
            case 2 -> 2;
            default -> -1;
        };
        return x*x+z*z<=limit || (y==1 && x==-2 && z==1) || (y==3 && x==1 && z==0);
    }

    // Only outer faces, so the middle stays clear enough to see the group.
    private static void shell(PoseStack pose,MultiBufferSource buffers,double age,double lift,boolean inside) {
        var out = buffers.getBuffer(ICE);
        for (int y=-2;y<=3;y++) {
            double growth = ease((age-15-(y+2))/4);
            if (growth<=0) continue;
            for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
                if (!crystal(x,y,z)) continue;
                int tint = inside ? 0x32BDEBFF : Math.abs(y)>=2 ? 0xDE87C9FF
                        : ((x+y+z)&1)==0 ? 0x98BDEBFF : 0x79E2FAFF;
                pose.pushPose();
                pose.translate(x*.89, lift+1.55+y*.89, z*.89);
                float size = (float)(.89*growth);
                pose.scale(size,size,size);
                for (var dir : net.minecraft.core.Direction.values()) {
                    if (crystal(x+dir.getStepX(),y+dir.getStepY(),z+dir.getStepZ())) continue;
                    pose.pushPose();
                    switch (dir) {
                        case NORTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
                        case EAST -> pose.mulPose(Axis.YP.rotationDegrees(90));
                        case WEST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
                        case UP -> pose.mulPose(Axis.XP.rotationDegrees(-90));
                        case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(90));
                        default -> {}
                    }
                    for (int k=0;k<4;k++) {
                        int u = k>=2 ? 1 : 0, v = k==0 || k==3 ? 0 : 1;
                        out.addVertex(pose.last().pose(),u-.5F,.5F-v,.5F).setColor(tint).setUv(u,v)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                                .setNormal(pose.last(),0,0,1);
                    }
                    pose.popPose();
                }
                pose.popPose();
            }
        }
    }

    private static void burst(PoseStack pose,MultiBufferSource buffers,ArcaneMesh light,double progress) {
        double t = Math.min(1,progress);
        light.circle(new Vec3(0,.13,0),BLAST*(1-(1-t)*(1-t)),0,56,0xBDEBFF,(float)(1-t));
        for (int i=0;i<44;i++) {
            double angle = i*2.399963, r = .66+t*(3.4+i%5*.7);
            pose.pushPose();
            pose.translate(Math.sin(angle)*r,.35+(1-t)*(i%4)*.5+4*t*(1-t)*(1+i%6*.68),Math.cos(angle)*r);
            pose.mulPose(Axis.YP.rotation((float)angle));
            pose.mulPose(Axis.XP.rotation((float)(i+t*7)));
            block(pose,buffers,0,0,0,.24,.42+i%4*.19,.27,1-t*t,(i&1)==0);
            pose.popPose();
        }
    }
}
