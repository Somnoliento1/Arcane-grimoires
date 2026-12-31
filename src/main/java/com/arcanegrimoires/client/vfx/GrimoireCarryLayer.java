package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.BoundSpirit;
import com.arcanegrimoires.magic.ThornBeast;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Dimensional rifts, shoulder levitation and the temporary hand pose for spirit projection. */
public final class GrimoireCarryLayer {
    private static final float HOVER_BOB=.028F;
    /** Seen from outside, the book stays small beside its bearer. First person has its own size. */
    private static final float OUTSIDE_SCALE=.60F;
    private static final float BOOK_DEPTH=-.34F;
    /** Half the thickness of an arm plus how far the open covers come back towards the bearer. */
    private static final float ARM_CLEARANCE=.33F;
    private static boolean firstPerson;
    private GrimoireCarryLayer(){}

    static void register(){
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context)->{
            if(renderer instanceof PlayerRenderer playerRenderer) {
                helper.register(new RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>(playerRenderer){
                    @Override public void render(PoseStack stack,MultiBufferSource buffers,int light,AbstractClientPlayer player,
                                                 float walk,float strength,float partial,float age,float yaw,float pitch){
                        var avatar=ArcaneScene.avatar(player);
                        if(ChronostasisGrade.capturing()||avatar==null||player.isSpectator()||!player.isAlive()||player.isInvisible())return;
                        drawThirdPerson(stack,buffers,light,player,getParentModel(),avatar,partial);
                    }
                });
            }
        });
    }

    static void tick(ArcaneScene.Avatar avatar,AbstractClientPlayer player){
        if (avatar.spirit != null && (avatar.spirit.isRemoved() || avatar.spirit.level()!=player.level()))
            avatar.spirit = null;
        if (avatar.open && avatar.spirit == null) {
            for (var s : player.level().getEntitiesOfClass(BoundSpirit.class,player.getBoundingBox().inflate(3))) {
                if (s.ownerId() == player.getId()) { avatar.spirit = s; break; }
            }
        }
        avatar.oldVisibility=avatar.visibility;
        avatar.visibility=Mth.lerp(.28F,avatar.visibility,avatar.open?1:0);
        boolean casting=ArcaneScene.carryCasting(player,avatar);
        GrimoireCarry.tickLinked(avatar.carry,avatar.first,avatar.second,player.isAlive(),avatar.open,avatar.focus,
                casting?avatar.cast.book:null);
        for(int lane=0;lane<2;lane++){
            var c=avatar.carry[lane];
            if(c.book==null)continue;
            if(c.summonSound&&player.isAlive()&&(lane==0||!avatar.carry[0].summonSound)){
                player.level().playLocalSound(player.getX(),player.getY()+1,player.getZ(),
                        SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.37F,1.45F,false);
            }
            if(c.sound&&player.isAlive()){
                player.level().playLocalSound(player.getX(),player.getY()+1,player.getZ(),
                        SoundEvents.BOOK_PUT,SoundSource.PLAYERS,.65F,1.08F+lane*.07F,false);
            }
            if(casting&&avatar.cast.book==c.book&&c.current.opening()>.7F&&c.book.id.equals("ash_flame")
                    &&(player.tickCount+lane)%4==0&&!player.isInvisible()){
                // Local cosmetic sparks near the book; no server entity or damage.
                var forward=Vec3.directionFromRotation(0,player.getYRot());
                var side=new Vec3(forward.z,0,-forward.x).scale(lane==0?.90:-.90);
                var p=c.renderedWorld!=null&&player.tickCount-c.renderedAt<=2?c.renderedWorld:player.position().add(0,1.58,0).add(forward.scale(.12)).add(side);
                var random=player.getRandom();
                var mc=Minecraft.getInstance();
                var spark=mc.particleEngine.createParticle(ParticleTypes.SMALL_FLAME,
                        p.x+(random.nextDouble()-.5)*.18,p.y+random.nextDouble()*.12,p.z+(random.nextDouble()-.5)*.18,0,.025,0);
                if(spark!=null)spark.scale(player==mc.player&&mc.options.getCameraType().isFirstPerson()?.35F:.60F);
            }
        }
    }

    public static boolean hasShield(Player player,boolean right) {
        boolean main=right==(player.getMainArm()==HumanoidArm.RIGHT);
        var item=main?player.getMainHandItem():player.getOffhandItem();
        return item.is(Items.SHIELD)||item.getUseAnimation()==UseAnim.BLOCK;
    }

    private static Quaternionf torsoRotation(ModelPart body){return new Quaternionf().rotationZYX(body.zRot,body.yRot,body.xRot);}
    private static Vec3 point(ModelPart part,float x,float y,float z){
        PoseStack local=new PoseStack();part.translateAndRotate(local);
        Vector3f value=local.last().pose().transformPosition(new Vector3f(x,y,z));
        return new Vec3(value.x,value.y,value.z);
    }
    /** Depth of the book, in the space of the torso: in front of the arm of its side whenever that arm reaches under it. */
    private static float ahead(ModelPart body,ModelPart arm,float side){
        Vec3 hand=point(arm,side*.06F,.62F,0);
        Vector3f local=torsoRotation(body).conjugate().transform(new Vector3f(
                (float)hand.x-body.x/16,(float)hand.y-body.y/16,(float)hand.z-body.z/16));
        float under=Mth.clamp((side*local.x-.36F)/.16F,0,1);
        return Mth.lerp(under*under*(3-2*under),BOOK_DEPTH,Math.min(BOOK_DEPTH,local.z-ARM_CLEARANCE));
    }
    private static float projection(ArcaneScene.Avatar avatar, GrimoireCarry carry, float partial) {
        var s = avatar.spirit;
        if (s == null || !s.bookId().equals(carry.book.id)) return 0;
        float t = s.age(partial);
        return switch (s.mood()) {
            case APPEAR -> BoundSpirit.smooth(t/5)*(1-BoundSpirit.smooth((t-9)/13));
            case RETURN -> BoundSpirit.smooth(t/5)*(1-BoundSpirit.smooth((t-6)/3));
            default -> 0;
        };
    }

    private static float opening(ArcaneScene.Avatar avatar, GrimoireCarry.Frame frame, float summon, float partial) {
        if(summon<=0 || avatar.spirit.mood()!=BoundSpirit.Mood.APPEAR) return frame.opening();
        // Fan the pages open even if this book was already hovering.
        float t=avatar.spirit.age(partial);
        return frame.opening()*(1-.60F*BoundSpirit.smooth(t/3)*(1-BoundSpirit.smooth((t-3)/5)));
    }
    private static float page(GrimoireCarry.Frame f,boolean cast,float age,int lane){
        return cast?.97F*Mth.sin(age*.34F+lane*.9F):.92F+.04F*Mth.sin(age*.065F+lane);
    }
    private static void drawRift(PoseStack stack,MultiBufferSource buffers,Vec3 center,Quaternionf rotation,
                                 float scale,GrimoireCarry carry,GrimoireCarry.Frame frame,float age){
        if(frame.rift()<.005F)return;
        stack.pushPose();stack.translate(center.x,center.y,center.z);stack.mulPose(rotation);
        stack.scale(scale,scale,scale);
        DimensionalRift.draw(stack,buffers,carry.book.color,frame.rift(),age);
        stack.popPose();
    }

    static void drawThirdPerson(PoseStack stack,MultiBufferSource buffers,int light,AbstractClientPlayer player,
                                PlayerModel<?> model,ArcaneScene.Avatar avatar,float partial){
        float age=player.tickCount+partial;
        boolean casting=ArcaneScene.carryCasting(player,avatar);
        boolean transformed=ThornBeast.active(player);
        float bookHeightCorrection=transformed?1/player.getScale():1;
        float bookWidthCorrection=transformed?bookHeightCorrection/ThornBeast.widthCorrection(player):1;
        for(int lane=0;lane<2;lane++){
            var carry=avatar.carry[lane];
            if(carry.book==null)continue;
            var frame=carry.frame(partial);
            if(frame.presence()<.005F&&frame.rift()<.005F)continue;
            float side=lane==0?1:-1;
            boolean shield=hasShield(player,lane==1);
            var torso=torsoRotation(model.body);
            // Lateral margin accommodates what floats around the book and the shield.
            float x=.88F+(shield?.16F:0),y=-.12F-(shield?.28F:0);
            float bob=HOVER_BOB*Mth.sin(age*.12F+lane*Mth.PI)*frame.travel();
            Vec3 shoulder=point(model.body,side*x,y+bob,ahead(model.body,lane==0?model.leftArm:model.rightArm,side));
            Vec3 portal=point(model.body,side*(x+.12F),y-.025F,.14F);
            drawRift(stack,buffers,portal,torso,.52F,carry,frame,age+lane*17F);
            if(frame.presence()<.005F)continue;
            float summon=projection(avatar,carry,partial);
            Vec3 center=portal.lerp(shoulder,frame.travel());
            if(summon>0) {
                Vec3 hand=point(lane==0?model.leftArm:model.rightArm,side*.21F,.58F,-.48F);
                center=center.lerp(hand,summon);
            }
            var relative=stack.last().pose().transformPosition(new Vector3f((float)center.x,(float)center.y,(float)center.z));
            var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            carry.renderedWorld=camera.add(relative.x,relative.y,relative.z);carry.renderedAt=player.tickCount;
            var closed=new Quaternionf(torso).rotateY(side*.15F).rotateZ(side*.10F);
            // Almost upright: the covers are seen from the front and the pages from behind.
            var open=new Quaternionf(torso).rotateX(.40F).rotateY(side*.24F)
                    .rotateZ(.035F*Mth.sin(age*.1F+lane)*frame.travel());
            stack.pushPose();stack.translate(center.x,center.y,center.z);
            // Keep the scaled shoulder anchor and undo the creature's scale before rotating the book.
            if(transformed)stack.scale(bookWidthCorrection,bookHeightCorrection,bookWidthCorrection);
            stack.mulPose(closed.slerp(open,frame.travel()));
            float size=frame.scale()*OUTSIDE_SCALE;stack.scale(size,size,size);
            ArcaneBookArt.centered(stack,buffers,carry.book,opening(avatar,frame,summon,partial),
                    page(frame,summon>0||casting&&avatar.cast.book==carry.book,age,lane),age,frame.presence(),
                    summon>0?LightTexture.FULL_BRIGHT:light,
                    Math.max(carry.awake(partial),summon),Math.max(carry.energy(partial),summon));
            stack.popPose();
        }
    }

    public static void beginFirstPerson(AbstractClientPlayer player,PoseStack stack,float partial){
        var avatar=ArcaneScene.avatar(player);
        firstPerson=false;
        if(avatar==null||!player.isAlive()||player.isInvisible())return;
        for(var carry:avatar.carry){
            var f=carry.frame(partial);
            if(carry.book!=null&&(f.presence()>.005F||f.rift()>.005F)){firstPerson=true;break;}
        }
    }
    public static boolean firstPersonActive(){return firstPerson;}

    public static void renderFirstPerson(AbstractClientPlayer player,PoseStack stack,MultiBufferSource buffers,float partial,int light){
        boolean active=firstPerson;firstPerson=false;
        var avatar=ArcaneScene.avatar(player);
        if(!active||avatar==null||player.isInvisible()||!player.isAlive()||player.isSpectator())return;
        float age=player.tickCount+partial;boolean casting=ArcaneScene.carryCasting(player,avatar);
        for(int lane=0;lane<2;lane++){
            var c=avatar.carry[lane];if(c.book==null)continue;
            var frame=c.frame(partial);if(frame.presence()<.005F&&frame.rift()<.005F)continue;
            float side=lane==0?-1:1;
            boolean shield=hasShield(player,lane==1);
            float baseScale=shield?.40F:.46F,size=frame.scale()*baseScale,full=GrimoireCarry.OPEN_SCALE*baseScale;
            var window=Minecraft.getInstance().getWindow();
            float aspect=window.getWidth()/(float)Math.max(1,window.getHeight());
            float depth=shield?1.30F:1.24F;
            float projectionX=Math.abs(RenderSystem.getProjectionMatrix().m00());
            float projectionY=Math.abs(RenderSystem.getProjectionMatrix().m11());
            float halfWidth=projectionX>.1F?(depth-.30F*full)/projectionX:.69F*depth*aspect;
            float lateral=Mth.clamp(halfWidth-1.16F*full-.05F,.31F,shield?1.02F:.96F);
            float targetY=(shield?.43F:.30F)+.018F*Mth.sin(age*.12F+lane*Mth.PI)*frame.travel();
            if(projectionY>.1F)targetY=Math.min(targetY,(depth-.38F*full)/projectionY-1.02F*full-.06F);
            Vec3 shoulder=new Vec3(side*lateral,targetY,-depth);
            Vec3 portal=new Vec3(side*(lateral+.045F),targetY+.025F,-depth-.16F);
            drawRift(stack,buffers,portal,new Quaternionf(),.48F,c,frame,age+lane*17F);
            if(frame.presence()<.005F)continue;
            float summon=projection(avatar,c,partial);
            Vec3 pos=portal.lerp(shoulder,frame.travel()).add(-side*.15*summon,.12*summon,.07*summon);
            var closed=new Quaternionf().rotationZ(Mth.PI).rotateY(-side*.12F);
            // Upright pages, leaning back and turned towards the eye, with room for what floats around.
            var open=new Quaternionf().rotationY(-side*.42F).rotateX(-.34F).rotateZ(Mth.PI);
            stack.pushPose();stack.translate(pos.x,pos.y,pos.z);
            stack.mulPose(closed.slerp(open,frame.travel()));stack.scale(size,size,size);
            ArcaneBookArt.centered(stack,buffers,c.book,opening(avatar,frame,summon,partial),page(frame,summon>0||casting&&avatar.cast.book==c.book,age,lane),
                    age,frame.presence(),LightTexture.FULL_BRIGHT,
                    Math.max(c.awake(partial),summon),Math.max(c.energy(partial),summon));
            stack.popPose();
        }
    }
}
