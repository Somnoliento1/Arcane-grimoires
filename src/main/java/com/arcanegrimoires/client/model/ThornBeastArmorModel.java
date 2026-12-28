package com.arcanegrimoires.client.model;

// Thorn colossus on the original Blockbench rig.
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ThornBeast.Strike;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ThornBeastArmorModel<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(ArcaneGrimoires.id("thorn_beast_armor"), "main");
	private final ModelPart body;
	private final ModelPart right_arm;
	private final ModelPart left_arm;
	private final ModelPart whip_right;
	private final ModelPart whip_left;
	private final ModelPart right_leg;
	private final ModelPart left_leg;
	private final ModelPart[] tails;
	private final ModelPart[] rightVine, leftVine;

	public ThornBeastArmorModel(ModelPart root) {
		this.body = root.getChild("body");
		this.right_arm = root.getChild("right_arm");
		this.whip_right = right_arm.getChild("whip_right");
		this.left_arm = root.getChild("left_arm");
		this.whip_left = left_arm.getChild("whip_left");
		this.right_leg = root.getChild("right_leg");
		this.left_leg = root.getChild("left_leg");
		this.tails = new ModelPart[]{body.getChild("tail_root_r2_r1"), body.getChild("tail_root_r1_r1"),
				body.getChild("tail_root_c2_r1"), body.getChild("tail_root_c1_r1"),
				body.getChild("tail_root_l2_r1"), body.getChild("tail_root_l1_r1")};
		this.rightVine = new ModelPart[]{whip_right.getChild("l_whip_7_r1"), whip_right.getChild("l_whip_8_r1"),
				whip_right.getChild("l_whip_tip_r1")};
		this.leftVine = new ModelPart[]{whip_left.getChild("r_whip_6_r1"), whip_left.getChild("r_whip_7_r1"),
				whip_left.getChild("r_whip_tip_r1")};
	}

    // Each patch describes a box net in the 128 px atlas. Deform the box, not its UVs.
    // EAST and EAST_ROOT lie inside the secondary wood islands used by ThornBarkTextures.
    private record Patch(int u, int v, int w, int h, int d) {}
    private static final Patch EAST = new Patch(0, 0, 7, 8, 6);
    private static final Patch EAST_ROOT = new Patch(26, 14, 5, 9, 4);
    private static final Patch EAST_TAIL = new Patch(0, 63, 4, 8, 4);
    private static final Patch TRUNK = new Patch(50, 104, 10, 17, 7);
    private static final Patch WEST = new Patch(0, 46, 7, 8, 6);
    private static final Patch ROOT = new Patch(32, 0, 5, 9, 4);
    private static final Patch BURL = new Patch(54, 0, 9, 12, 8);
    private static final Patch LIMB = new Patch(90, 16, 8, 16, 8);
    private static final Patch MOSS = new Patch(88, 42, 8, 7, 7);
    private static final Patch THORN = new Patch(90, 58, 5, 9, 5);
    private static final Patch IVORY = new Patch(112, 58, 3, 6, 3);
    private static final Patch VINE = new Patch(8, 91, 4, 12, 4);
    private static final Patch TWINE = new Patch(28, 91, 3, 8, 3);
    private static final Patch SAP = new Patch(45, 91, 3, 8, 3);
    private static final Patch HEART = new Patch(60, 91, 9, 9, 4);
    private static final Patch HUSK = new Patch(88, 91, 9, 9, 5);
    private static final Patch KNOT = new Patch(40, 49, 7, 8, 7);

    private static PartDefinition group(PartDefinition parent, String name, PartPose pose) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), pose);
    }

    private static PartDefinition box(PartDefinition parent, String name, Patch p,
            double x, double y, double z, double width, double height, double depth,
            double pitch, double yaw, double roll) {
        var size = new CubeDeformation((float)(width-p.w)/2, (float)(height-p.h)/2, (float)(depth-p.d)/2);
        var cube = CubeListBuilder.create().texOffs(p.u, p.v)
                .addBox(-p.w/2F, -p.h/2F, -p.d/2F, p.w, p.h, p.d, size);
        return parent.addOrReplaceChild(name, cube, PartPose.offsetAndRotation((float)x, (float)y, (float)z,
                (float)pitch, (float)yaw, (float)roll));
    }

    // Align the local Y axis (wood grain) with the branch. End points are local to its animated parent.
    private static void root(PartDefinition parent, String name, Patch p, double size,
            double x, double y, double z, double endX, double endY, double endZ) {
        double dx = endX-x, dy = endY-y, dz = endZ-z, xy = Math.hypot(dx,dy);
        box(parent, name, p, (x+endX)/2, (y+endY)/2, (z+endZ)/2, size, Math.hypot(xy,dz)+.14, size,
                Math.atan2(dz,xy), 0, Math.atan2(-dx,dy));
    }

    private static void thorn(PartDefinition parent, String name, double size,
            double x, double y, double z, double dx, double dy, double dz) {
        root(parent, name, THORN, size, x,y,z, x+.66*dx,y+.66*dy,z+.66*dz);
        root(parent, name+"_point", IVORY, size*.47, x+.54*dx,y+.54*dy,z+.54*dz, x+dx,y+dy,z+dz);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        var suit = mesh.getRoot();
        var body = group(suit, "body", PartPose.offset(0.0F, 0.0F, 0.0F));
        var right = group(suit, "right_arm", PartPose.offset(-5.0F, 2.0F, 0.0F));
        var left = group(suit, "left_arm", PartPose.offset(5.0F, 2.0F, 0.0F));
        var rightWhip = group(right, "whip_right", PartPose.offset(-2.0F, 16.0F, 3.0F));
        var leftWhip = group(left, "whip_left", PartPose.offset(2.0F, 16.0F, 3.0F));
        var rightLeg = group(suit, "right_leg", PartPose.offset(-1.9F, 12.0F, 0.0F));
        var leftLeg = group(suit, "left_leg", PartPose.offset(1.9F, 12.0F, 0.0F));
        trunk(body);
        canopy(body);
        arms(right, -1);
        arms(left, 1);
        feet(rightLeg, -1);
        feet(leftLeg, 1);
        briar(rightWhip, -1);
        briar(leftWhip, 1);
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static void trunk(PartDefinition body) {
        // Leave a socket for the pilot above the collar. The girdle overlaps both hip joints.
        box(body,"heartwood",TRUNK, 0,6.55,.38, 9.3,10.35,6.8, -.04,.08,.03);
        box(body,"girdle",BURL, 0,10.76,.12, 8.42,3.43,6.36, .08,-.15,-.08);
        for (int s : new int[]{-1,1}) {
            Patch bark = s < 0 ? WEST : EAST, grain = s < 0 ? ROOT : EAST_ROOT;
            root(body,"collar"+s,bark,3.3, s*5.1,.76,-.6, s*2.18,3.1,-2.87);
            root(body,"ribs"+s,grain,2.35, s*5.25,3.18,-1.71, s*3.62,6.18,-3.14);
            root(body,"rib_hook"+s,bark,1.65, s*3.69,6.11,-3.28, s*.78,8.25,-3.89);
            root(body,"rib_sap"+s,SAP,.36, s*3.7,5.74,-4.14, s*1.24,7.69,-4.78);
            root(body,"oblique"+s,grain,2.04, s*4.77,6.14,-1.44, -s*.3,10.59,-3.15+s*.45);
            root(body,"bark_belt"+s,bark,1.43, s*4.56,9.15,-1.93, -s*1.5,11.36,-3.04-s*.36);
            root(body,"hip"+s,grain,2.29, s*3.36,8.91,.3, s*5.29,12.4,-.27);
            for (int i=0; i<4; i++) {
                double x=s*(1.36+i*1.05), z=-3.35+i*.62, drop=13.6+(i*3+(s+1))%4*.62;
                root(body,"fringe"+s+"_"+i,i%2==0?grain:VINE,1.08, x,10.46,z, x+s*.8,drop,z-1.28);
                root(body,"fray"+s+"_"+i,TWINE,.54, x+s*.8,drop-.3,z-1.28, x+s*.49,drop+1,z-1.48);
            }
        }
        box(body,"seed_case",HUSK, 0,4.92,-3.67, 4.75,4.75,1.65,0,0,.7854);
        var core = group(body,"sap_heart",PartPose.offset(0,4.92F,-4.64F));
        box(core,"amber",HEART, 0,0,0, 3.38,3.38,1.13,0,0,.7854);
        box(core,"ember",SAP, 0,0,-.61, .78,2.04,.31,0,0,0);
        for (int s : new int[]{-1,1}) {
            root(body,"mandible"+s,ROOT,.83, s*2.38,5.1,-4.69,s*.06,7.92,-4.61);
            root(body,"crown"+s,ROOT,.9, s*2.51,4.97,-4.63,s*.88,2.18,-4.61);
        }
    }

    private static void canopy(PartDefinition body) {
        box(body,"hump",BURL, 0,3.69,4.74, 9.25,7.9,5.6, .19,.05,0);
        for (int s : new int[]{-1,1}) {
            Patch grain = s < 0 ? ROOT : EAST_ROOT;
            root(body,"mantle"+s,grain,3.27, s*3.9,.31,2.16, s*2.01,2.23,6.5);
            root(body,"mantle_braid"+s,grain,2.09,s*4.11,1.76,5.69,-s*.46,8.11,6.19+s*.62);
            root(body,"mantle_moss"+s,MOSS,1.74,s*4.02,-.49,3.09,s*2.85,.05,6.33);
            thorn(body,"antler"+s,1.85,s*3.5,.27,4.69,s*1.26,-2.35,3.54);
            root(body,"haunch"+s,grain,2.7,s*3.71,6.72,4.8,s*3.16,13.53,3.61);
        }
        for (int i=0;i<4;i++) {
            double y=.81+i*2.13;
            thorn(body,"spine"+i,1.85-i*.18,0,y,6.29,0,-2.92+i*.6,4.07-i*.26);
        }
        tail(body,"tail_root_r2_r1",PartPose.offsetAndRotation(4.5F, 8.0F, 7.0F, 0.0F, 0.384F, 0.0F),10,true);
        tail(body,"tail_root_r1_r1",PartPose.offsetAndRotation(3.0F, 14.0F, 3.0F, 0.9599F, 0.3142F, 0.0F),9,true);
        tail(body,"tail_root_l2_r1",PartPose.offsetAndRotation(-4.5F, 8.0F, 7.0F, 0.0F, -0.384F, 0.0F),10,false);
        tail(body,"tail_root_l1_r1",PartPose.offsetAndRotation(-3.0F, 14.0F, 3.0F, 0.9599F, -0.3142F, 0.0F),9,false);
        tail(body,"tail_root_c2_r1",PartPose.offsetAndRotation(0.0F, 8.0F, 7.0F, -0.7854F, -0.1396F, 0.0F),11,true);
        tail(body,"tail_root_c1_r1",PartPose.offsetAndRotation(0.0F, 14.0F, 3.0F, 0.9599F, 0.0F, 0.0F),9,false);
    }

    private static void tail(PartDefinition body, String id, PartPose pose, double length, boolean east) {
        var tail = group(body,id,pose);
        root(tail,"stem",east?EAST_TAIL:ROOT,2.12,0,-1,-2,0,-1,length*.61);
        root(tail,"tendril",VINE,1.38,0,-1,length*.53,.6,-.45,length);
        thorn(tail,"hook",.83,.6,-.45,length-.6,.38,-.84,1.84);
        thorn(tail,"barb",.87,.33,-1.66,3.3,.2,-1.56,1.05);
    }

    private static void arms(PartDefinition arm, int s) {
        // The striking arm carries a heavier burl; keep both wrist sockets at their original anchors.
        double mass = s < 0 ? 1 : .24;
        box(arm,"shoulder",BURL, s*2.34,.12,.49,7.52+mass,6.88,7.9,.1,s*.08,s*.15);
        box(arm,"moss_cap",MOSS, s*2.54,-2.65,.87,6.69,1.87,6.48,.08,.13,s*.18);
        root(arm,"yoke",ROOT,2.56,s*.15,-1.36,-2.58,s*5.51,.5,-3.34);
        root(arm,"yoke_sap",SAP,.41,s*.28,-.47,-3.96,s*4.89,1.17,-4.62);
        root(arm,"pauldron",KNOT,3,s*5.46,.21,-2.73,s*5.52,1.87,2.93);
        thorn(arm,"shoulder_horn",2.11,s*4.22,-2.06,.77,s*3.85,-2.16,2.03);
        thorn(arm,"shoulder_fang",1.67,s*5.37,-.19,-2.65,s*2.85,-1.73,-.94);
        thorn(arm,"shoulder_rear",1.58,s*3.21,-.74,3.02,s*1.27,-1.6,3.77);
        root(arm,"upper",LIMB,4.63,s*1.7,2,.27,s*2.91,9.74,2.29);
        root(arm,"biceps",ROOT,2.34,s*1.13,3.05,-1.86,s*4.2,8.96,.07);
        root(arm,"triceps",ROOT,2.15,s*4.41,2.42,1.84,s*2.29,9.47,3.58);
        // Counter-offset the original geometry so the neutral mesh and UVs stay identical.
        var joint = group(arm,"elbow_joint",PartPose.offset(s*3,8.86F,2.32F));
        arm = group(joint,"forearm",PartPose.offset(-s*3,-8.86F,-2.32F));
        box(arm,"elbow",KNOT,s*3,8.86,2.32,5.72,4.11,5.6,.42,0,s*.06);
        thorn(arm,"elbow_hook",1.64,s*3.77,8.22,4.59,s*1.58,-1.53,3.48);
        box(arm,"fist",LIMB,s*2.63,13.08,2.81,5.69+mass,8.39,6.34+mass,.13,-s*.08,s*.08);
        root(arm,"gauntlet",BURL,3.11,s*4.89,9.36,.97,s*5.27,15.46,3.13);
        root(arm,"gauntlet_wrap",ROOT,1.94,s*.22,10.42,.19,s*4.93,15.84,-.11);
        root(arm,"gauntlet_braid",VINE,1.29,s*4.81,10.49,-.52,s*.21,15.16,-.84);
        box(arm,"burl",KNOT,s*2.71,13.02,-1.17,3.72,3.29,.89,0,0,s*.58);
        box(arm,"resin",HEART,s*2.71,13.02,-1.67,1.4,1.4,.52,0,0,s*.58);
        for (int i=0;i<(s<0?3:2);i++) {
            thorn(arm,"bracer"+i,1.81-i*.23,s*5.99,10.22+i*2.19,1.63+i*.73,s*(2.91-i*.35),-1.52,1.34);
        }
        for (int i=-1;i<=1;i++) {
            double x=s*(2.44+i*1.81), y=18.81-Math.abs(i)*.71;
            root(arm,"knuckle"+i,ROOT,1.66,x,15.27,.7,x+s*.15*i,y,.05);
            thorn(arm,"claw"+i,1.38,x+s*.15*i,y-.43,.11,-s*.26,1.73,1.81);
        }
        thorn(arm,"thumb",1.93,-s*.03,15.04,2.81,-s*.58,3.51,-1.04);
    }

    private static void feet(PartDefinition leg, int s) {
        box(leg,"thigh",LIMB,s*.44,1.97,0,4.88,7.38,5.36,-.11,s*.03,0);
        root(leg,"thigh_braid",ROOT,1.69,s*2.18,-.47,-1.2,s*.68,5.32,-2.41);
        var knee = group(leg,"knee_joint",PartPose.offset(s*.78F,5.86F,0));
        leg = group(knee,"shin_root",PartPose.offset(-s*.78F,-5.86F,0));
        box(leg,"calf",BURL,s*.78,7.98,.23,5.08,6.77,5.43,.12,s*.12,-s*.08);
        box(leg,"knee",KNOT,s*.83,5.86,-2.62,3.79,3.91,2.08,-.13,0,s*.48);
        root(leg,"shin",ROOT,1.83,s*1.35,6.99,-2.71,s*.37,10.32,-3.63);
        thorn(leg,"spur",1.24,s*2.79,6.34,-.57,s*1.55,-1.81,-1.04);
        box(leg,"ankle",MOSS,s*.71,9.67,.15,5.36,1.83,5.55,-.08,s*.07,.12);
        box(leg,"stump",BURL,s*.77,10.74,-.71,5.26,2.44,7.18,0,s*.03,0);
        for (int i=-1;i<=1;i++) {
            double x=s*(.83+i*1.6), reach=7.14-Math.abs(i)*1.25;
            root(leg,"foot_root"+i,ROOT,1.69,x,9.49,-2.02,x+s*i*.55,11.08,-reach);
            root(leg,"foot_tip"+i,THORN,1.04,x+s*i*.55,11.08,-reach+.31,x+s*i,11.37,-reach-1.8);
        }
        root(leg,"side_root",ROOT,1.58,s*2.07,8.48,0,s*5.22,11.16,-2.08);
        root(leg,"heel",ROOT,1.84,s*1.23,8.95,1.73,s*1.82,11.01,4.51);
    }

    private static void briar(PartDefinition whip, int s) {
        // A flexible cuff bridges the wrist and the first moving segment (local Y = 5).
        double x = -s*.5;
        root(whip,"grip",VINE,2.37,0,-.66,0,x,5.23,1.14);
        root(whip,"grip_wrap",ROOT,1.25,s,0,1.33,x-s,5.01,1.41);
        thorn(whip,"guard",1.16,x+s*.63,3.35,.34,s*1.74,1.4,-.53);
        if (s < 0) {
            braid(whip,"l_whip_7_r1", PartPose.offsetAndRotation(0.5F, 6.0F, 1.0F, -0.0873F, -0.1745F, 0.0F),s,0);
            braid(whip,"l_whip_8_r1", PartPose.offsetAndRotation(-0.8F, 6.0F, 6.0F, 0.0F, -0.3142F, 0.0F),s,1);
            braid(whip,"l_whip_tip_r1", PartPose.offsetAndRotation(-2.8F, 6.0F, 15.0F, 0.0F, -0.384F, 0.0F),s,2);
        } else {
            braid(whip,"r_whip_6_r1", PartPose.offsetAndRotation(-0.5F, 6.0F, 1.0F, -0.0873F, 0.1745F, 0.0F),s,0);
            braid(whip,"r_whip_7_r1", PartPose.offsetAndRotation(0.8F, 6.0F, 6.0F, 0.0F, 0.3142F, 0.0F),s,1);
            braid(whip,"r_whip_tip_r1", PartPose.offsetAndRotation(2.8F, 6.0F, 15.0F, 0.0F, 0.384F, 0.0F),s,2);
        }
    }

    private static void braid(PartDefinition whip, String id, PartPose pose, int s, int index) {
        var link = group(whip,id,pose);
        boolean tip = index==2;
        double cx=tip?s*.5:0, cy=tip?-.5:-1, end=index==0?6.05:tip?4.62:8.15;
        double radius=1-index*.22;
        root(link,"pith",VINE,1.85*radius,cx,cy,-.68,cx,cy,end);
        for (int i=0;i<4;i++) {
            double a=i*Math.PI*.5, z0=i*end/4, z1=(i+1)*end/4;
            double x=radius*Math.cos(a), y=radius*Math.sin(a);
            for (int sign : new int[]{-1,1}) {
                root(link,"strand"+sign+"_"+i,sign<0?ROOT:TWINE,.89*radius,
                        cx+sign*x,cy+sign*y,z0,cx-sign*y,cy+sign*x,z1);
            }
            root(link,"barb"+i,THORN,.79*radius,cx+x*.85,cy+y*.85,z0,cx+x*2.04,cy+y*2.04,z0+.81);
        }
        if (tip) root(link,"sting",SAP,.74,cx,cy,4.23,cx,cy,6);
    }

    private void pulseSap(float age) {
        var core = body.getChild("sap_heart");
        float beat = .5F + .5F * Mth.sin(age * .24F);
        core.xScale = core.yScale = core.zScale = 1F + .085F * beat * beat * beat;
    }

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        float weight = Mth.clamp(limbSwingAmount, 0, 1);
        float run = entity.isSprinting() ? weight : 0;
        float sway = (.09F + .04F * run) * weight * Mth.sin(limbSwing);
        body.x += sway * 8;
        body.y += .43F + (.42F + .26F * run) * weight * Mth.cos(limbSwing * 2) + .32F * run;
        lean(.245F + .07F * weight + .36F * run);
        body.yRot += (.16F + .16F * run) * weight * Mth.sin(limbSwing - .34F);
        body.zRot += sway;
        alignShoulders();
        stride(-1, limbSwing, weight, run);
        stride(1, limbSwing, weight, run);
    }

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		renderUpperBody(poseStack, vertexConsumer, packedLight, packedOverlay, color);
		renderLegs(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}

    public void renderUpperBody(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        body.render(stack, vertices, light, overlay, color);
        renderArms(stack, vertices, light, overlay, color);
    }

    public void renderLegs(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        right_leg.render(stack, vertices, light, overlay, color);
        left_leg.render(stack, vertices, light, overlay, color);
    }

    public void follow(PlayerModel<?> player) {
        resetJoints();
        body.copyFrom(player.body);
        right_arm.copyFrom(player.rightArm);
        left_arm.copyFrom(player.leftArm);
        right_leg.copyFrom(player.rightLeg);
        left_leg.copyFrom(player.leftLeg);
    }

    public ModelPart arm(float side) {
        return side < 0 ? right_arm : left_arm;
    }

    public ModelPart leg(float side) {
        return side < 0 ? right_leg : left_leg;
    }

    public ModelPart torso() {
        return body;
    }

    private ModelPart elbow(float side) {
        return arm(side).getChild("elbow_joint");
    }

    private ModelPart knee(float side) {
        return leg(side).getChild("knee_joint");
    }

    public void bendElbow(float side, float angle, float weight) {
        ModelPart joint = elbow(side);
        joint.xRot = Mth.lerp(weight, joint.xRot, angle);
    }

    // Whips remain direct children of their arms. Rotate the socket around the elbow
    // without rotating the independently aimed vine or accumulating motion between frames.
    private void followWrist(ModelPart whip, float side) {
        var joint = elbow(side);
        whip.resetPose();
        float dy = whip.y - joint.y, dz = whip.z - joint.z;
        float sin = Mth.sin(joint.xRot), cos = Mth.cos(joint.xRot);
        whip.y = joint.y + dy * cos - dz * sin;
        whip.z = joint.z + dy * sin + dz * cos;
    }

    public void resetJoints() {
        elbow(-1).resetPose();
        elbow(1).resetPose();
        knee(-1).resetPose();
        knee(1).resetPose();
    }

    public void alignShoulders() {
        placeShoulder(right_arm, -1);
        placeShoulder(left_arm, 1);
    }

    private void placeShoulder(ModelPart arm, float side) {
        var joint = new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot)
                .transform(new Vector3f(side * 5, 2, 0));
        arm.setPos(body.x + joint.x, body.y + joint.y, body.z + joint.z);
    }

    // Lean from the hips; both the pilot and the rendered shell run the same pose.
    private void lean(float angle) {
        body.y += 11 * (Mth.cos(body.xRot) - Mth.cos(angle));
        body.z += 11 * (Mth.sin(body.xRot) - Mth.sin(angle));
        body.xRot = angle;
    }

    private void stride(float side, float phase, float weight, float run) {
        var arm = arm(side);
        var leg = leg(side);
        float step = side * Mth.sin(phase) * weight;
        float lift = Math.max(0, side * Mth.cos(phase)) * weight;
        float swing = side * Mth.sin(phase - .26F);
        float recover = Math.max(0, -side * Mth.cos(phase - .26F));
        float forward = weight * (.27F + .36F * run) * swing;
        arm.xRot = -.32F - .08F * weight - forward + .24F * run;
        arm.yRot = body.yRot - side * (.09F + .10F * run);
        arm.zRot = body.zRot - side * (.14F + .09F * run);
        elbow(side).xRot = -.05F - (.18F * weight + .54F * run) * recover * recover;
        leg.x = body.x * .62F + side * 1.95F;
        leg.y -= .38F + lift * lift * .82F - Math.abs(step) * .30F;
        leg.z -= .15F;
        float bend = .12F + (.34F + .46F * run) * lift + .16F * run;
        knee(side).xRot = bend;
        leg.xRot = (.62F + .17F * run) * step + .035F - bend * .54F;
        leg.zRot = body.zRot * .46F - side * .045F;
    }

    public void leapPose(float raised, float contact) {
        float blend = raised + contact;
        lean(Mth.lerp(blend, body.xRot, .13F) + .61F * contact);
        body.y += 1.18F * contact;
        body.zRot *= 1 - blend;
        body.yRot *= 1 - blend;
        for (int side = -1; side <= 1; side += 2) {
            var arm = arm(side);
            var leg = leg(side);
            arm.xRot = Mth.lerp(blend, arm.xRot, -.62F) - 2.15F * raised;
            arm.yRot = Mth.lerp(blend, arm.yRot, -side * .11F);
            arm.zRot = Mth.lerp(blend, arm.zRot, -side * .22F) - side * .18F * raised;
            elbow(side).xRot = Mth.lerp(blend, elbow(side).xRot, -.13F) - .28F * raised;
            leg.xRot = Mth.lerp(blend, leg.xRot, -.48F) - (.30F + side * .18F) * raised;
            knee(side).xRot = Mth.lerp(blend, knee(side).xRot, .82F) + .37F * raised;
            leg.y += .74F * contact;
        }
        alignShoulders();
    }

    public void braceLegs(float weight) {
        knee(-1).xRot *= 1 - weight;
        knee(1).xRot *= 1 - weight;
        left_leg.x = Mth.lerp(weight, left_leg.x, 2.1F);
        left_leg.y = Mth.lerp(weight, left_leg.y, 11.63F);
        left_leg.z = Mth.lerp(weight, left_leg.z, -1.5F);
        left_leg.xRot = Mth.lerp(weight, left_leg.xRot, .025F);
        left_leg.yRot = Mth.lerp(weight, left_leg.yRot, -.10F);
        left_leg.zRot = Mth.lerp(weight, left_leg.zRot, -.045F);

        right_leg.x = Mth.lerp(weight, right_leg.x, -2.35F);
        right_leg.y = Mth.lerp(weight, right_leg.y, 11.7F);
        right_leg.z = Mth.lerp(weight, right_leg.z, 1.45F);
        right_leg.xRot = Mth.lerp(weight, right_leg.xRot, -.12F);
        right_leg.yRot = Mth.lerp(weight, right_leg.yRot, .13F);
        right_leg.zRot = Mth.lerp(weight, right_leg.zRot, .045F);
    }

    public void animateTails(float age, float walk, float stride, float turn) {
        pulseSap(age);
        float drag = Mth.clamp(turn * .021F + body.yRot * .38F, -.33F, .33F);
        for (int i = 0; i < tails.length; i++) {
            ModelPart tail = tails[i];
            tail.resetPose();
            float phase = i * .54F;
            tail.xRot += .035F * Mth.sin(age * .13F + phase) + stride * .19F * Mth.sin(walk - phase - .8F);
            tail.yRot += .045F * Mth.sin(age * .17F - phase) + drag * (.65F + i * .05F)
                    - stride * .10F * Mth.sin(walk - phase);
            tail.zRot += .035F * Mth.cos(walk * .65F + phase) * stride;
        }
    }

    public void renderArms(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        right_arm.render(stack, vertices, light, overlay, color);
        left_arm.render(stack, vertices, light, overlay, color);
    }

    public record WhipSwing(float age, float blend, float extension, float yaw, float pitch, Strike strike) {}

    public void animateWhip(float side, float clock, float drag, WhipSwing swing, boolean firstPerson) {
        ModelPart arm = arm(side);
        ModelPart whip = side < 0 ? whip_right : whip_left;
        followWrist(whip, side);
        float extension = swing == null ? 0 : swing.extension();
        arm.yScale = 1 + .13F * extension;
        arm.zScale = 1 + .05F * extension;
        float sway = .045F * Mth.sin(clock * .15F + side) + drag * .12F;
        // Fan the cuff out sideways on the supporting knuckle so the briar clears the floor.
        float wristY = arm.y + new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot)
                .transform(new Vector3f(whip.x, whip.y * arm.yScale, whip.z * arm.zScale)).y;
        float plant = firstPerson ? 0 : ramp(wristY, 15F, 21F);
        var direction = new Quaternionf().rotationYXZ(Mth.PI - side * (.24F + sway),
                -.17F + sway + .78F * plant, side * 1.34F * plant);
        if (swing != null) direction.slerp(new Quaternionf().rotationYXZ(Mth.PI + swing.yaw(), swing.pitch(),
                side * .14F), swing.blend());
        // Bring the desired direction into the arm's local frame before posing its children.
        setRotation(whip, new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).invert().mul(direction));
        poseVine(side < 0 ? rightVine : leftVine, side, sway, swing,
                Mth.lerp(extension, .77F, firstPerson ? 3.5F : 2.24F));
    }

    private static void poseVine(ModelPart[] vine, float side, float sway, WhipSwing swing, float length) {
        var orientation = new Quaternionf();
        var joint = new Vector3f();
        for (int i = 0; i < vine.length; i++) {
            ModelPart segment = vine[i];
            segment.resetPose();
            if (i == 0) joint.set(segment.x, segment.y - 1F, segment.z);
            // The bend travels down each local joint while its origin stays attached to the preceding joint.
            float yaw = side * (.10F + sway);
            float pitch = .10F + sway;
            if (swing != null) {
                float delayed = swing.age() - i * .76F;
                float coil = ramp(delayed, 0, 3.1F) * (1 - ramp(delayed, 3.4F, 6.6F));
                float followThrough = ramp(delayed, 5, 7.8F) * (1 - ramp(delayed, 8, 12.7F));
                float bend = (coil * .74F - followThrough * .55F) * swing.blend();
                yaw += side * bend * switch (swing.strike()) {
                    case THRUST -> .24F;
                    case SWEEP -> 1F;
                    case SPIN -> 1.08F;
                };
                pitch += bend * switch (swing.strike()) {
                    case THRUST -> .55F;
                    case SWEEP -> .32F;
                    case SPIN -> .72F;
                };
            }
            var bindRotation = new Quaternionf().rotationZYX(segment.zRot, segment.yRot, segment.xRot);
            orientation.rotateYXZ(yaw, pitch, 0);
            var rotation = new Quaternionf(orientation).mul(bindRotation);
            boolean tip = i == vine.length - 1;
            var center = rotation.transform(new Vector3f(tip ? side * .5F : 0, tip ? -.5F : -1F, 0));
            segment.setPos(joint.x - center.x, joint.y - center.y, joint.z - center.z);
            segment.zScale = length;
            setRotation(segment, rotation);
            // Advance inside the preceding wooden link, keeping overlap through tight bends.
            joint.add(rotation.transform(new Vector3f(0, 0, length * (i == 0 ? 5.7F : 7.8F))));
        }
    }

    private static float ramp(float age, float from, float to) {
        float t = Mth.clamp((age - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void setRotation(ModelPart part, Quaternionf rotation) {
        // ModelPart rebuilds its rotation as Rz * Ry * Rx. Extract that order from the matrix.
        var matrix = new Matrix3f().rotation(rotation);
        float horizontal = (float) Math.hypot(matrix.m00(), matrix.m01());
        part.yRot = (float) Math.atan2(-matrix.m02(), horizontal);
        if (horizontal > 1.0e-5F) {
            part.xRot = (float) Math.atan2(matrix.m12(), matrix.m22());
            part.zRot = (float) Math.atan2(matrix.m01(), matrix.m00());
        } else {
            part.xRot = 0;
            part.zRot = (float) Math.atan2(-matrix.m10(), matrix.m11());
        }
    }

    public Vec3 whipTip(PoseStack stack, float side) {
        stack.pushPose();
        arm(side).translateAndRotate(stack);
        (side < 0 ? whip_right : whip_left).translateAndRotate(stack);
        (side < 0 ? rightVine[2] : leftVine[2]).translateAndRotate(stack);
        var point = stack.last().pose().transformPosition(new Vector3f(side / 32, -.5F / 16, 6F / 16));
        stack.popPose();
        return new Vec3(point.x, point.y, point.z);
    }
}
