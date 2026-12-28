package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.client.resources.PlayerSkin;

import java.util.WeakHashMap;

public final class IronwoodLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation ID = ArcaneGrimoires.id("ironwood");
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(ID, "main");
    private static final ResourceLocation BARK = ArcaneGrimoires.id("textures/entity/ironwood.png");
    private static final ResourceLocation SAP = ArcaneGrimoires.id("textures/entity/ironwood_sap.png");
    private record Sample(long time, ThornWoodSpecies.Blend woods) {}
    private final WeakHashMap<AbstractClientPlayer, Sample> samples = new WeakHashMap<>();
    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;

    public static boolean active(AbstractClientPlayer player) {
        var armor = player.getAttribute(Attributes.ARMOR);
        return armor != null && armor.getModifier(ID) != null && !ThornBeast.active(player);
    }

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(LAYER, IronwoodLayer::model);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player)
                helper.register(new IronwoodLayer(player, context.bakeLayer(LAYER)));
        });
    }

    private IronwoodLayer(PlayerRenderer player, ModelPart root) {
        super(player);
        head = root.getChild("head");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        collect(rightLeg, 10, -.88F);
        collect(leftLeg, 10.6F, -.88F);
        collect(body, 19, -.79F);
        collect(rightArm, 19.7F, .68F);
        collect(leftArm, 20.4F, .68F);
        collect(head, 26, 0);
    }

    private final java.util.List<Sprig> growthOrder = new java.util.ArrayList<>();
    private boolean growing;

    private void collect(ModelPart joint, float offset, float slope) {
        for (int i = 0; joint.hasChild("sprig_"+i); i++) {
            ModelPart part = joint.getChild("sprig_"+i);
            float start = offset + (joint == head ? i * .32F : part.y * slope);
            growthOrder.add(new Sprig(part, start, joint == head ? 2.2F : 3.1F));
        }
    }

    record Sprig(ModelPart part, float start, float duration) {
        void grow(float age) {
            float t = Math.clamp((age - start) / duration, 0F, 1F);
            part.visible = t > 0;
            part.yScale = t*t*(3-2*t);
            part.xScale = part.zScale = t * (2-t);
        }
    }

    static int tint(ThornWoodSpecies wood) {
        return switch (wood) {
            case OAK -> 0xFFF1BF89;
            case SPRUCE -> 0xFFB68B71;
            case BIRCH -> 0xFFFFEAC1;
            case JUNGLE -> 0xFFDAA37A;
            case ACACIA -> 0xFFEE9365;
            case DARK_OAK -> 0xFFA57A62;
            case CHERRY -> 0xFFE6A1AD;
            case MANGROVE -> 0xFFBE6961;
            case CRIMSON -> 0xFFCC567E;
            case WARPED -> 0xFF58D6CC;
        };
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float walk, float strength, float partial, float age, float yaw, float pitch) {
        if (player.isInvisible() || !active(player)) return;
        var parent = getParentModel();
        head.copyFrom(parent.head);
        body.copyFrom(parent.body);
        rightArm.copyFrom(parent.rightArm);
        leftArm.copyFrom(parent.leftArm);
        rightLeg.copyFrom(parent.rightLeg);
        leftLeg.copyFrom(parent.leftLeg);
        if (player.getSkin().model() == PlayerSkin.Model.SLIM) {
            rightArm.xScale *= .75F;
            leftArm.xScale *= .75F;
            rightArm.x += .25F;
            leftArm.x -= .25F;
        }
        float growth = ArcaneScene.ironwoodAge(player.getId(), partial);
        // Reset the shared model once when switching to a fully grown wearer.
        if (growth < 39 || growing) {
            for (var sprig : growthOrder) sprig.grow(growth);
            growing = growth < 39;
        }
        long now = player.level().getGameTime();
        var sample = samples.get(player);
        if (sample == null || now - sample.time >= 12 || now < sample.time) {
            sample = new Sample(now, ThornWoodSpecies.detectBlend(player.level(), player.position()));
            samples.put(player, sample);
        }
        int right = tint(sample.woods.primary().species()), left = tint(sample.woods.secondary().species());
        int center = net.minecraft.util.FastColor.ARGB32.lerp(.5F, right, left);
        var bark = buffers.getBuffer(RenderType.entityCutoutNoCull(BARK));
        int overlay = OverlayTexture.NO_OVERLAY;
        head.render(stack, bark, light, overlay, center);
        body.render(stack, bark, light, overlay, center);
        rightArm.render(stack, bark, light, overlay, right);
        rightLeg.render(stack, bark, light, overlay, right);
        leftArm.render(stack, bark, light, overlay, left);
        leftLeg.render(stack, bark, light, overlay, left);
        var sap = buffers.getBuffer(RenderType.eyes(SAP));
        body.render(stack, sap, LightTexture.FULL_BRIGHT, overlay);
        rightArm.render(stack, sap, LightTexture.FULL_BRIGHT, overlay);
        leftArm.render(stack, sap, LightTexture.FULL_BRIGHT, overlay);
    }

    // UV strips run lengthwise along the grain. Every point has its own local diameter.
    private record Net(int u, int v, int w, int h, int d) {}
    private static final Net OLD = new Net(0,0,7,15,7);
    private static final Net FIBRE = new Net(30,0,6,14,6);
    private static final Net TWIG = new Net(56,0,4,11,4);
    private static final Net VEIN = new Net(74,0,6,15,6);
    private static final Net BRIAR = new Net(100,0,5,12,5);
    private static final Net BARB = new Net(0,24,5,9,5);
    private static final Net TIP = new Net(22,24,3,7,3);
    private static final Net BUD = new Net(36,24,7,9,7);
    private static final Net LEAF = new Net(66,24,5,8,3);
    private static final Net CURL = new Net(84,24,6,12,6);

    private record Node(double x, double y, double z, double width) {}

    private static Node p(double x, double y, double z, double width) {
        return new Node(x,y,z,width);
    }

    // Built only when the layer is baked. The small overlaps keep the elbows of the
    // vines closed even where a branch changes direction around a limb.
    private static final class Vine {
        private final PartDefinition joint;
        private final boolean crown, arm;
        private int next;

        Vine(PartDefinition root, String name, float x, float y) {
            crown = name.equals("head");
            arm = name.endsWith("_arm");
            joint = root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x,y,0));
        }

        void link(Net uv, Node a, Node b) {
            double x = b.x-a.x, y = b.y-a.y, z = b.z-a.z;
            double xy = Math.hypot(x,y);
            float width = (float)((a.width+b.width)*.5);
            float length = (float)(Math.hypot(xy,z) + .32 * Math.min(a.width,b.width));
            float depth = uv == LEAF ? width * .38F : width * .91F;
            // Pivot at the emerging end, keeping the fully grown cube and its UVs unchanged.
            boolean reverse = !crown && uv != BARB && uv != TIP && uv != LEAF && (arm ? y < 0 : y > 0);
            Node anchor = reverse ? b : a;
            float midpoint = (float)Math.hypot(xy,z) * (reverse ? -.5F : .5F);
            var cube = CubeListBuilder.create().texOffs(uv.u,uv.v)
                    .addBox(-uv.w/2F,midpoint-uv.h/2F,-uv.d/2F,uv.w,uv.h,uv.d,
                            new CubeDeformation((width-uv.w)/2, (length-uv.h)/2, (depth-uv.d)/2));
            joint.addOrReplaceChild("sprig_"+next++, cube, PartPose.offsetAndRotation(
                    (float)anchor.x, (float)anchor.y, (float)anchor.z,
                    (float)Math.atan2(z,xy), 0, (float)Math.atan2(-x,y)));
        }

        void wind(Net uv, Node... path) {
            for (int i=1; i<path.length; i++) link(uv, path[i-1], path[i]);
        }

        void thorn(Node base, double x, double y, double z) {
            var elbow = p(base.x+x*.57,base.y+y*.40,base.z+z*.57,base.width*.62);
            link(BARB,base,elbow);
            link(TIP,elbow,p(base.x+x,base.y+y,base.z+z,.09));
        }

        void shoot(Node base, double side) {
            var fork = p(base.x+.39*side,base.y-.58,base.z,.24);
            link(TWIG,base,fork);
            link(LEAF,fork,p(fork.x+1.12*side,fork.y-.65,fork.z-.28,.78));
            link(LEAF,fork,p(fork.x-.32*side,fork.y-1.03,fork.z+.18,.52));
        }
    }

    static LayerDefinition model() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        wreath(new Vine(root,"head",0,0));
        trunk(new Vine(root,"body",0,0));
        arm(new Vine(root,"right_arm",-5,2),-1);
        arm(new Vine(root,"left_arm",5,2),1);
        leg(new Vine(root,"right_leg",-1.9F,12),-1);
        leg(new Vine(root,"left_leg",1.9F,12),1);
        return LayerDefinition.create(mesh,128,128);
    }

    private static void wreath(Vine v) {
        v.wind(BRIAR,p(-4.38,-6.3,1,1),p(-4.55,-6.9,-4.25,1.1),p(-2.4,-7.4,-4.62,.88),
                p(.6,-6.7,-4.58,.69),p(3.8,-7.5,-4.48,.92),p(4.55,-7,-3.7,1.02),
                p(4.48,-6.1,1.6,1.13),p(4.23,-6.7,4.44,.87),p(.72,-7.2,4.54,1.32),
                p(-3.9,-6.72,4.38,1),p(-4.47,-6.15,3,.9),p(-4.43,-6.3,.7,.69));
        v.wind(TWIG,p(-4.67,-5.1,1.4,.29),p(-4.83,-6.49,-4.54,.67),p(-3,-6.25,-4.8,.54),
                p(-.6,-7.36,-4.7,.47),p(2.8,-7.82,-4.42,.14));
        v.wind(CURL,p(4.46,-4.18,2.5,.15),p(4.78,-6.19,3.3,.77),p(4.75,-7.07,.45,.53),
                p(4.53,-6.42,-3.9,.23));
        v.thorn(p(-4.35,-6.88,-3.72,1.07),-1.45,-2,1.23);
        v.thorn(p(-4.34,-6.38,.43,.71),-1.12,-.66,1.52);
        v.thorn(p(4.39,-6.56,-1.8,.95),1.53,-1.3,1.78);
        v.thorn(p(2.9,-7.31,-4.39,.62),.6,-1.41,.25);
        v.shoot(p(-3.39,-7.2,-4.55,.36),-1);
    }

    private static void trunk(Vine v) {
        // One thick trunk climbs from the left hip, over the opposite shoulder
        // and back down the spine. The returning branch passes underneath it.
        v.wind(OLD,p(4.14,11.23,-.66,.85),p(3.83,10.14,-2.35,1.65),p(1.54,9.21,-2.69,1.88),
                p(-.32,7.49,-2.72,1.48),p(-3.87,6.56,-2.48,1.74),p(-4.19,5.81,1.99,1.26),
                p(-2.34,5.06,2.6,1.58),p(1.66,3.26,2.59,1.93),p(3.97,1.64,2.38,1.61),
                p(4.15,.71,-.64,1.11),p(3.63,1.05,-2.47,1.36),p(1.9,3.72,-2.78,1.78),
                p(-.89,5.25,-3.01,1.43),p(-3.72,8.86,-2.56,1.61),p(-4.15,10.65,1.96,1.22),
                p(-1.26,9.19,2.51,1.72),p(3.85,7.01,2.44,1.3),p(4.13,6.18,-1.86,.9),
                p(2.1,5.16,-2.67,.4));
        v.wind(VEIN,p(-3.56,3.5,2.72,.51),p(-3.62,-.19,1.99,1.03),p(-3.26,-.24,-2.18,1.2),
                p(-2.69,1.71,-2.85,1.36),p(.12,4.49,-3.49,1.02),p(2.22,5.61,-2.97,1.43),
                p(3.86,8.49,-2.5,.79),p(4.3,8.86,1.78,.41));
        v.wind(CURL,p(-3.63,11.46,-2.12,.23),p(-3.21,9.34,-3.04,.76),p(-1.32,8.37,-3.46,.64),
                p(.43,6.68,-3.45,.87),p(.21,4.28,-2.97,.84),p(2.77,2.1,-3.28,.54),
                p(3.65,.13,-2.12,.2));
        v.wind(BRIAR,p(-3.69,.65,2.15,.7),p(-1.45,2.53,2.61,1.05),p(-.67,5.56,3.04,1.4),
                p(1.33,7.32,2.93,1.1),p(2.19,10.22,2.55,.82),p(4.28,11.35,1.64,.35));
        v.wind(TWIG,p(-3.84,6.5,-2.94,.57),p(-3.64,4.37,-2.63,.75),p(-2.2,2.17,-3.06,.41),
                p(-.93,1.41,-2.54,.15));
        v.link(BUD,p(-2.79,1.75,-3.48,1.04),p(-1.91,3.64,-3.7,1.76));
        v.shoot(p(-2.67,2.03,-3.42,.41),-1);
        v.thorn(p(2.43,2.85,-2.92,.96),1.04,-1.07,-1.39);
        v.thorn(p(-3.48,8.58,-2.76,.91),-.57,-1.32,-1.16);
        v.thorn(p(2.78,9.47,-2.48,.64),.78,.82,-.87);
        v.wind(VEIN,p(-3.61,8.59,2.12,.22),p(-1.42,8.97,3.12,.58),p(.61,7.82,3.4,.68),
                p(2.05,5.62,2.85,.51),p(2.01,3.42,2.87,.29));
        v.shoot(p(1.9,4.58,2.89,.42),1);
        v.thorn(p(-.71,5.33,3.21,1.39),-.45,-1.48,2.81);
        v.thorn(p(1.33,7.31,3.01,.94),.87,-.56,1.87);
        v.thorn(p(-1.36,2.65,2.91,.77),-.81,-1.1,1.75);
    }

    // Follow the corners of the player's limbs rather than cutting chords through them.
    // Vary the pitch, distance from the skin and girth along each helix.
    private static void coil(Vine v, Net grain, double center, int side, int start, int turns,
                             double y, double endY, double girth, double offset) {
        Node last = null;
        for (int i=0; i<=Math.abs(turns); i++) {
            double t = i/(double)Math.abs(turns), angle = (start + i*Integer.signum(turns))*Math.PI/4;
            double dx = Math.sin(angle), dz = -Math.cos(angle);
            double radius = (2.37 + .13*Math.sin(i*1.39+side) + offset)/Math.max(Math.abs(dx),Math.abs(dz));
            double height = y + (endY-y)*t + .38*Math.sin(i*1.46)*Math.sin(Math.PI*t);
            double width = girth*(.72+.31*Math.sin(Math.PI*t)+.14*Math.cos(i*1.76));
            var node = p(center+side*dx*radius, height, dz*radius, width);
            if (last != null) v.link(grain,last,node);
            last = node;
        }
    }

    private static void arm(Vine v, int s) {
        boolean right = s < 0;
        coil(v,FIBRE,s,s,right?0:3,right?16:-13,-1.36,9.18,right?1.44:1.19,0);
        coil(v,BRIAR,s,s,right?1:2,right?15:-14,-1.68,9.37,.67,.21);
        v.wind(VEIN,p(s*3.48,9.34,-1.17,.25),p(s*3.76,7.01,-2.34,.78),
                p(s*1.45,5.21,-2.67,.89),p(-s*.89,4.52,-2.35,.34));
        v.wind(CURL,p(s*1.55,9.46,-2.27,.23),p(s*2.87,8.83,-2.61,.89),
                p(s*3.49,6.86,-2.2,1.09),p(s*3.42,5.44,.43,.68),p(s*3.2,5.17,2.23,.36));
        if (right) {
            v.wind(OLD,p(.47,-1.99,-1.92,.47),p(-1.92,-2.3,-1.57,1.31),
                    p(-3.55,-1.23,-.35,1.74),p(-3.35,1.75,1.06,.76));
            v.thorn(p(-3.4,-1.33,-.5,1.31),-2.01,-1.82,1.37);
            v.thorn(p(-3.55,6.67,-1.68,1.27),-2.36,-1.26,-.42);
            v.thorn(p(-3.22,8.76,.76,.87),-1.59,-.38,1.42);
            v.shoot(p(-3.5,1.56,.8,.31),-1);
        } else {
            v.wind(CURL,p(3.41,2.9,-2,.31),p(3.28,.52,-2.37,.83),
                    p(1.71,-1.68,-2.31,.99),p(-.52,-2.23,-1.57,.44));
            v.thorn(p(3.47,7.01,-2.01,1.08),1.93,-1.92,-1.15);
            v.thorn(p(1.74,5.39,-2.6,.88),.55,-1.35,-1.14);
            v.thorn(p(3.46,4.27,1.63,1.16),1.11,-1.01,2.27);
        }
    }

    private static void leg(Vine v, int s) {
        boolean right = s < 0;
        coil(v,FIBRE,0,s,right?1:0,right?-14:17,11.31,right?1.97:.85,1.23,0);
        coil(v,TWIG,0,s,right?0:1,right?-13:15,10.91,right?2.83:1.94,.64,.17);
        double knee = right?5.46:6.76;
        v.wind(BRIAR,p(s*1.46,11.25,-2.36,.37),p(s*.43,9.58,-2.63,1.05),
                p(-s*.48,knee+1.19,-2.75,1.28),p(s*1.68,knee,-2.57,1.14),
                p(s*2.46,knee-1.24,-1.45,.75),p(s*2.58,knee-2.14,1.27,.21));
        if (right) {
            v.wind(CURL,p(-2.41,2.87,2.24,.49),p(-2.61,3.27,-2.27,.96),
                    p(-1.52,4.83,-2.7,.91),p(1.14,5.55,-2.54,.28));
        } else {
            v.wind(BRIAR,p(2.39,1.14,-2.25,.81),p(2.63,3.62,-2.12,1.17),
                    p(.97,5.76,-2.63,.83),p(-1.38,6.56,-2.57,.27));
        }
        v.thorn(p(s*1.7,knee,-2.43,1.13),s*.87,-1.43,-1.89);
        v.thorn(p(s*.39,9.21,-2.68,.71),s*.8,-.34,-1.25);
        if (right) v.shoot(p(-2.4,4.27,-1.29,.41),-1);
        else v.thorn(p(2.31,5.21,-.58,.74),1.32,-1.27,.78);
    }
}
