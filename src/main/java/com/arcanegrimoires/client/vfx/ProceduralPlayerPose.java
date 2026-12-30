package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import com.arcanegrimoires.ritual.RitualSequence;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import com.arcanegrimoires.magic.SurfBoardEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ProceduralPlayerPose {
    private record Pose(float torso, float twist, float lean, float right, float left, float spread,
                        float rightLeg, float leftLeg, float head) {
        static Pose lerp(Pose a, Pose b, float t) {
            return new Pose(Mth.lerp(t, a.torso, b.torso), Mth.lerp(t, a.twist, b.twist), Mth.lerp(t, a.lean, b.lean),
                    Mth.lerp(t, a.right, b.right), Mth.lerp(t, a.left, b.left), Mth.lerp(t, a.spread, b.spread),
                    Mth.lerp(t, a.rightLeg, b.rightLeg), Mth.lerp(t, a.leftLeg, b.leftLeg), Mth.lerp(t, a.head, b.head));
        }
    }

    private static final Pose[] IDLE = {
            new Pose(.21F,-.20F,.02F,-.75F,-.54F,.20F,.19F,-.14F,-.10F),
            new Pose(.19F,.30F,-.13F,-.18F,-.74F,.27F,.22F,-.12F,-.16F),
            new Pose(.29F,-.07F,0,-.32F,-.48F,.42F,.28F,.17F,-.17F),
            new Pose(.07F,.15F,.06F,-.44F,-.24F,.35F,.03F,-.10F,-.06F),
            new Pose(.33F,-.16F,-.10F,-.35F,.25F,.16F,.19F,-.26F,-.13F),
            new Pose(-.04F,.14F,.06F,-.26F,-.40F,.34F,-.13F,.12F,.11F),
            new Pose(-.06F,-.06F,.08F,-.47F,-.47F,.26F,.08F,.04F,.09F),
            new Pose(.12F,-.41F,.04F,-.72F,-.16F,.17F,.13F,-.20F,-.13F),
            new Pose(.39F,.20F,-.13F,-.22F,.18F,.18F,.29F,-.18F,-.23F),
            new Pose(-.14F,0,.02F,-.31F,-.31F,.54F,.00F,.00F,.10F),
            new Pose(.01F,.14F,-.04F,-.35F,-.88F,.22F,-.02F,.11F,-.10F),
            new Pose(.17F,-.08F,-.05F,-.49F,-.19F,.41F,.16F,.20F,-.09F)
    };

    /** Set while the first person hand is drawn: it shares the model, but not the standing pose of the body. */
    public static boolean firstPersonHand;

    private ProceduralPlayerPose() {}

    // Synced owner and second choice arrive after the entity enters the client world.
    private static final java.util.Set<GrimoireRitualEntity> rituals = new java.util.HashSet<>();

    public static void trackRituals() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof GrimoireRitualEntity ritual) rituals.add(ritual);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof GrimoireRitualEntity ritual) rituals.remove(ritual);
        });
    }

    private static GrimoireRitualEntity surprise(Player player, float partial) {
        for (var ritual : rituals) {
            if (ritual.level() != player.level() || ritual.ownerId() != player.getId() || ritual.second() == null) continue;
            float age = ritual.age(partial);
            if (age >= RitualSequence.SURPRISE && age < RitualSequence.SECOND_REVEAL + RitualSequence.BURST) return ritual;
        }
        return null;
    }

    private static float reaction(float t) {
        return RitualSequence.ease(t, 0, 6) * (1 - RitualSequence.ease(t,
                RitualSequence.SECOND_REVEAL - RitualSequence.SURPRISE + RitualSequence.FLIGHT, 25));
    }

    public static void apply(HumanoidModel<?> model, Player player, float walk, float strength, float partial) {
        var ritual = surprise(player, partial);
        if (ritual != null) {
            float t = ritual.age(partial) - RitualSequence.SURPRISE;
            float weight = reaction(t);
            float jump = Mth.sin(Math.min(1, t/11) * Mth.PI);
            model.head.yRot = Mth.lerp(weight, model.head.yRot, -.14F);
            model.head.xRot = Mth.lerp(weight, model.head.xRot, .43F * (1 - RitualSequence.ease(t, 5, 13)) - .16F*jump);
            model.body.xRot -= .15F*jump;
            float lift = -.72F - .37F*jump;
            model.rightArm.xRot = Mth.lerp(weight, model.rightArm.xRot, lift);
            model.leftArm.xRot = Mth.lerp(weight, model.leftArm.xRot, lift);
            model.rightArm.zRot += weight*.69F;
            model.leftArm.zRot -= weight*.69F;
            model.rightLeg.xRot += .28F*jump;
            model.leftLeg.xRot -= .31F*jump;
            return;
        }
        if (IceAgeView.pose(model,player,partial) || FaultCinema.pose(model, player, partial)) return;
        if (GaleView.spinning(player)) {
            model.body.setRotation(0,0,0);
            model.head.setRotation(-1.25F,0,0);
            model.rightArm.setRotation(-2.97F,0,.12F);
            model.leftArm.setRotation(-2.97F,0,-.12F);
            model.rightLeg.setRotation(.08F,0,.04F);
            model.leftLeg.setRotation(-.08F,0,-.04F);
            return;
        }
        var dash=ArcaneScene.surfDash(player);
        var board=player.getVehicle() instanceof SurfBoardEntity b ? b : null;
        if (dash!=null || board!=null) {
            surfPose(model,player,dash!=null?dash.bank(partial):board.bank(partial),partial);
            return;
        }
        var avatar = ArcaneScene.avatar(player);
        if (avatar == null || player.isSpectator() || player.isSleeping() || player.isFallFlying() || player.isSwimming()) { return; }
        var cast = avatar.cast;
        float poseAge = cast == null ? 0 : cast.poseAge(partial);
        boolean casting = cast != null && CastChoreography.active(cast, poseAge, partial);
        var book = casting ? cast.book : avatar.book();
        if (book == null || (!casting && (firstPersonHand || !avatar.open && avatar.visibility < .01F || player.isUsingItem()))) {
            return;
        }
        // The floating gale book has its own shoulder anchor. Keep vanilla locomotion
        // underneath the transient casting gestures, including the offhand item pose.
        boolean gale = "cutting_gale".equals(book.id);
        if (gale && !casting) return;
        int element = SpellVisual.get(book, 0).element();
        Pose base = IDLE[element];
        float swap = ArcaneScene.swapBlend(avatar, partial);
        if (swap < 1 && book == avatar.book()) {
            base = Pose.lerp(IDLE[SpellVisual.get(avatar.priorBook, 0).element()], base, swap);
        }
        float bodyX = model.body.xRot, bodyY = model.body.yRot, bodyZ = model.body.zRot;
        // Shield arms retain the vanilla carrying/blocking rotations even when
        // a spell is cast. At rest only the hand under a lone open book is raised.
        boolean shieldRight=GrimoireCarryLayer.hasShield(player,true),shieldLeft=GrimoireCarryLayer.hasShield(player,false);
        float rx=model.rightArm.xRot,ry=model.rightArm.yRot,rz=model.rightArm.zRot;
        float lx=model.leftArm.xRot,ly=model.leftArm.yRot,lz=model.leftArm.zRot;
        float moving = Mth.clamp(strength * 1.65F, 0, 1);
        float sprint = player.isSprinting() ? moving : 0;
        float breath = Mth.sin((player.tickCount + partial) * (.095F + element * .009F));
        float step = Mth.sin(walk * (.59F + element * .014F));
        float weight = Mth.lerp(partial, avatar.oldVisibility, avatar.visibility);
        if (casting) { weight = Math.max(weight, bookGesture(cast, partial)); }
        if (gale || firstPersonHand) weight = 0;
        float calm = Mth.lerp(partial, avatar.oldCalm, avatar.calm);
        add(model.body, base.torso + sprint * (.14F + (element % 3) * .025F), base.twist * (1 - moving * .5F) + moving * step * .12F,
                base.lean + breath * .015F, weight);
        add(model.head, base.head, -base.twist * .46F, -base.lean * .45F, weight);
        if(!shieldRight)
            add(model.rightArm, base.right * (1 - moving * .35F) + sprint * step * .19F, -base.twist * .35F, base.spread, weight * (1 - calm));
        if(!shieldLeft)
            add(model.leftArm, base.left * (1 - moving * .35F) - sprint * step * .19F, -base.twist * .35F, -base.spread, weight * (1 - calm));
        float reach = weight * calm * (1 - moving * .6F);
        raise(model, player, false, reach * lone(avatar, 0, partial), breath);
        raise(model, player, true, reach * lone(avatar, 1, partial), breath);
        add(model.rightLeg, base.rightLeg * (1 - moving) + sprint * .18F, .035F * (element - 5), .03F, weight);
        add(model.leftLeg, base.leftLeg * (1 - moving) + sprint * .18F, -.035F * (element - 5), -.03F, weight);
        // Fin del Espacio moves with its own animation, see SpellPose.
        if (casting && cast.visual.shape() != SpellVisual.Shape.BIG_BANG && !CrimsonScene.draws(cast.visual.shape())
                && (firstPersonHand || !TideGestures.draws(cast.visual.shape()))) {
            CastChoreography.paint(model, cast, poseAge, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT,
                    moving, !player.onGround(), partial);
        }
        if(shieldRight){model.rightArm.xRot=rx;model.rightArm.yRot=ry;model.rightArm.zRot=rz;}
        if(shieldLeft){model.leftArm.xRot=lx;model.leftArm.yRot=ly;model.leftArm.zRot=lz;}
        carry(model, bodyX, bodyY, bodyZ);
    }

    /** Head and limbs follow the torso from the rotation it had to the one it has now. */
    static void carry(HumanoidModel<?> model, float bodyX, float bodyY, float bodyZ) {
        var inverseBase = new Quaternionf().rotationZYX(bodyZ, bodyY, bodyX).conjugate();
        var torsoDelta = new Quaternionf().rotationZYX(model.body.zRot, model.body.yRot, model.body.xRot).mul(inverseBase);
        connect(model.head, model.body, torsoDelta);
        connect(model.rightArm, model.body, torsoDelta);
        connect(model.leftArm, model.body, torsoDelta);
        connect(model.rightLeg, model.body, torsoDelta);
        connect(model.leftLeg, model.body, torsoDelta);
    }

    /** How much the book of this lane is out by itself. With both out neither hand is raised. */
    private static float lone(ArcaneScene.Avatar avatar, int lane, float partial) {
        return avatar.carry[lane].frame(partial).travel() * (1 - avatar.carry[1 - lane].frame(partial).travel());
    }

    /** Holds an empty hand out under the book floating on its side: the first one on the left, the second on the right. */
    private static void raise(HumanoidModel<?> model, Player player, boolean right, float weight, float breath) {
        boolean main = right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        if (weight < .005F || !(main ? player.getMainHandItem() : player.getOffhandItem()).isEmpty()) return;
        if (main && model.attackTime > 0) return;
        var arm = right ? model.rightArm : model.leftArm;
        float side = right ? 1 : -1;
        arm.xRot = Mth.lerp(weight, arm.xRot, -.52F + breath * .02F);
        arm.yRot = Mth.lerp(weight, arm.yRot, 0);
        arm.zRot = Mth.lerp(weight, arm.zRot, side * .92F);
    }

    private static void surfPose(HumanoidModel<?> model,Player player,float bank,float partial) {
        float sway=Mth.sin((player.tickCount+partial)*.19F)*.045F;
        model.body.xRot=.13F+sway; model.body.yRot=.12F; model.body.zRot=-bank*.36F;
        model.head.xRot=-.10F; model.head.yRot=-.98F; model.head.zRot=bank*.18F;
        model.rightArm.xRot=-.24F+sway; model.rightArm.yRot=.22F; model.rightArm.zRot=1.22F+bank*.45F;
        model.leftArm.xRot=.13F-sway; model.leftArm.yRot=-.26F; model.leftArm.zRot=-1.26F+bank*.45F;
        model.rightLeg.xRot=-.26F; model.leftLeg.xRot=.28F;
        model.rightLeg.yRot=.13F; model.leftLeg.yRot=-.12F;
        model.rightLeg.zRot=.36F; model.leftLeg.zRot=-.32F;
    }

    public static void root(Player player, PoseStack stack, float yaw, float partial) {
        var ritual = surprise(player, partial);
        if (ritual != null) {
            float t = ritual.age(partial) - RitualSequence.SURPRISE;
            float jump = Mth.sin(Math.min(1, t/11) * Mth.PI);
            float turn = Mth.wrapDegrees(yaw - ritual.facing() + 31);
            stack.mulPose(Axis.YP.rotationDegrees(turn * reaction(t)));
            stack.translate(0, .22 * jump, .16 * jump);
            return;
        }
        if (FaultCinema.root(player, stack, yaw, partial)) { return; }
        if (GaleView.spinning(player)) {
            // Riptide silhouette without the vanilla collision attack or rolling the camera.
            stack.translate(0,.9,0);
            stack.mulPose(Axis.YP.rotationDegrees(yaw - player.getViewYRot(partial)));
            stack.mulPose(Axis.XP.rotationDegrees(-90 - player.getViewXRot(partial)));
            stack.mulPose(Axis.YP.rotationDegrees(-42 * (player.tickCount + partial)));
            stack.translate(0,-.9,0);
            return;
        }
        var dash=ArcaneScene.surfDash(player);
        var board=player.getVehicle() instanceof SurfBoardEntity b ? b : null;
        if (dash!=null || board!=null) {
            float bank=dash!=null? dash.bank(partial):board.bank(partial);
            float heading=board!=null?Mth.rotLerp(partial,board.yRotO,board.getYRot()):Mth.rotLerp(partial,player.yRotO,player.getYRot());
            if (dash!=null) stack.translate(0,dash.playerLift(player,partial),0);
            stack.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(yaw-heading)+70));
            stack.translate(0,.62,0);
            stack.mulPose(Axis.ZP.rotation(bank*.56F));
            stack.translate(0,-.62,0);
            return;
        }
        var avatar = ArcaneScene.avatar(player);
        if (avatar == null || player.isSpectator() || player.isSleeping() || player.isPassenger()) { return; }
        Vec3 surface = avatar.oldSurface.lerp(avatar.surface, partial);
        cling(stack, surface, yaw);
        if (avatar.lift != null) {
            avatar.lift.root(stack, yaw, ArcaneScene.now(), partial);
        }
        CasterGesture.root(player, stack, partial);
        var cast = avatar.cast;
        if (cast == null || TideGestures.draws(cast.visual.shape())) { return; }
        float age = cast.poseAge(partial);
        if (CastChoreography.active(cast, age, partial)) { CastChoreography.root(stack, cast, age, yaw, partial); }
    }

    /** Turns the feet towards the wall or ceiling they walk on. */
    static void cling(PoseStack stack, Vec3 surface, float yaw) {
        if (surface.lengthSqr() <= .005) { return; }
        Vec3 local = surface.yRot(yaw * Mth.DEG_TO_RAD);
        stack.translate(0, .72, 0);
        if (surface.y > .05) { stack.mulPose(Axis.ZP.rotationDegrees((float) (surface.y * 180))); }
        else {
            stack.mulPose(Axis.XP.rotationDegrees((float) (local.z * 88)));
            stack.mulPose(Axis.ZP.rotationDegrees((float) (-local.x * 88)));
        }
        // The body stands upright in the world, so a wall is nearer than the soles would reach.
        stack.translate(0, -.72 + .42 * surface.horizontalDistance(), 0);
    }

    /** The feet stay on the lifting blocks whatever the rest of the body is doing. Arms with something to do are left alone. */
    public static void stand(HumanoidModel<?> model, Player player, float partial) {
        var avatar = ArcaneScene.avatar(player);
        if (avatar == null || avatar.lift == null || player.isSpectator() || player.isSleeping() || player.isPassenger()) { return; }
        var cast = avatar.cast;
        float free = Math.min(cast == null ? 1 : 1 - bookGesture(cast, partial), 1 - CasterGesture.busy(player, partial)), swing = 1 - inOutSine(2 * (1 - Math.abs(2 * model.attackTime - 1)));
        boolean right = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT, using = player.isUsingItem();
        float rightArm = using || GrimoireCarryLayer.hasShield(player, true) ? 0 : right ? free * swing : free;
        float leftArm = using || GrimoireCarryLayer.hasShield(player, false) ? 0 : right ? free : free * swing;
        avatar.lift.pose(model, Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot), free, rightArm, leftArm, ArcaneScene.now(), partial);
    }

    static Vec3 surface(Player player, int flags) {
        if ((flags & 2) == 0 || player.onGround() || player.isSpectator()) { return Vec3.ZERO; }
        var level = player.level();
        var box = player.getBoundingBox();
        for (Vec3 normal : new Vec3[]{new Vec3(0,.34,0), new Vec3(.32,0,0), new Vec3(-.32,0,0),
                new Vec3(0,0,.32), new Vec3(0,0,-.32)}) {
            if (!level.noBlockCollision(player, box.move(normal))) { return normal.normalize(); }
        }
        return Vec3.ZERO;
    }

    static float bookGesture(ArcaneScene.CastView cast, float partial) {
        float age = cast.age(partial);
        if (cast.visual.shape() == SpellVisual.Shape.TEMPORAL_LOOP) { return 0; }
        if (cast.solar != null) {
            float open = outCubic(age / 4) * (1 - inOutSine((age - 8) / 16));
            float release = age - cast.visual.charge();
            return Math.max(open, outCubic((release + 2) / 4) * (1 - inOutSine((release - 7) / 16)));
        }
        if (cast.nova != null) {
            return outCubic(age / 9) * (1 - inOutSine((age - cast.visual.charge() - 2) / 15));
        }
        return outCubic(age / 4) * (1 - inOutSine((age - cast.visual.charge() - 6) / 16));
    }

    public static float cubic(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t < .5F ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    static float inOutSine(float value) {
        return (1 - Mth.cos(Mth.PI * Mth.clamp(value, 0, 1))) / 2;
    }

    static float outCubic(float value) {
        float remaining = 1 - Mth.clamp(value, 0, 1);
        return 1 - remaining * remaining * remaining;
    }

    public static float expo(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t == 0 || t == 1 ? t : 1 - (float) Math.pow(2, -10 * t);
    }

    private static void add(ModelPart part, float x, float y, float z, float mix) {
        part.xRot += x * mix;
        part.yRot += y * mix;
        part.zRot += z * mix;
    }

    private static void connect(ModelPart limb, ModelPart torso, Quaternionf rotation) {
        var socket = rotation.transform(new Vector3f(limb.x - torso.x, limb.y - torso.y, limb.z - torso.z));
        limb.setPos(torso.x + socket.x, torso.y + socket.y, torso.z + socket.z);
    }
}








