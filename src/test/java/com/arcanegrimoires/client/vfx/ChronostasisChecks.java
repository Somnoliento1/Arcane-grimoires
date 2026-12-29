package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.net.ArcaneVisuals;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.sounds.JOrbisAudioStream;

public final class ChronostasisChecks {
    public static void verify(){
        require(Chronostasis.DEPLOY_TICKS==80&&Chronostasis.DURATION==200&&Chronostasis.CRACK_AT==180
                &&Chronostasis.SHARD_TICKS==24&&Chronostasis.RADIUS==35,
                "80-tick prelude, 200-tick freeze, 35-block radius and unchanged shard window");
        require(ChronostasisArchitecture.animationTick(-80)==0&&ChronostasisArchitecture.animationTick(-40)==40,
                "independent visual clock advances in prelude");
        for(int age=0;age<Chronostasis.DURATION;age++)
            require(ChronostasisArchitecture.animationTick(age)==80&&ChronostasisArchitecture.visible(age),"clock models remain frozen");
        require(!ChronostasisArchitecture.visible(200)&&!ChronostasisArchitecture.visible(201),"architecture disappears at release tick");
        require(TemporalSpirals.motionTick(80,0)==80&&TemporalSpirals.motionTick(80,100)>80
                &&TemporalSpirals.motionTick(80,200)<90,"only Roman spirals move slowly during freeze");
        var waiting=new ChronostasisView(3,Vec3.ZERO,Vec3.ZERO,0,Vec3.ZERO,80,false);
        require(waiting.age(81,.9F)<0,"prelude cannot start sound or tint before server confirms freeze");
        var active=new ChronostasisView(3,Vec3.ZERO,Vec3.ZERO,0,Vec3.ZERO,80,true);
        require(active.age(80,0)==0&&active.age(260,0)==180&&active.age(280,0)==200,
                "freeze, cracks and complete release are synchronized");
        require(ChronostasisCamera.plane(0)==1&&ChronostasisCamera.plane(21.9F)==1&&ChronostasisCamera.plane(22)==2
                &&ChronostasisCamera.plane(55.9F)==2&&ChronostasisCamera.plane(56)==3&&ChronostasisCamera.plane(79.9F)==3,
                "exact cinematic plans");
        require(ChronostasisCamera.returnWeight(64)==0&&ChronostasisCamera.returnWeight(65)==0
                &&ChronostasisCamera.returnWeight(72.5F)>.49F&&ChronostasisCamera.returnWeight(72.5F)<.51F
                &&ChronostasisCamera.returnWeight(80)==1,"15-tick eased return to vanilla camera");
        require(TemporalSpirals.COUNT==5,"five distinct temporal Roman ribbons");
        require(ChronostasisArchitecture.PILLARS==8&&ChronostasisArchitecture.SKY_CLOCKS==4,"monumental structure count");
        for(int i=0;i<12;i++){
            float start=ChronostasisArchitecture.gateStart(i);
            require(ChronostasisArchitecture.gateAperture(start+2,i)>0
                    &&ChronostasisArchitecture.emergence(start+2,i)==0,"gate opens ahead of its own clock");
            require(ChronostasisArchitecture.emergence(65,i)==1&&ChronostasisArchitecture.gateAperture(80,i)==0,
                    "all structures complete and gates closed before freeze");
        }
        for(int age:new int[]{-80,0,179,180,199,200}){
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                var original=new ArcaneVisuals.ChronoZone(11,age,Vec3.ZERO,new Vec3(0,0,1),42,Vec3.ZERO);
                ArcaneVisuals.ChronoZone.CODEC.encode(buffer,original);
                require(ArcaneVisuals.ChronoZone.CODEC.decode(buffer).equals(original),"zone packet must preserve age "+age+" past byte limit");
            }finally{buffer.release();}
        }
        for(int remaining:new int[]{0,1,90}){
            int age=remaining==90?0:90-remaining;
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                var cue=new ArcaneVisuals.ChronoSynchrony(11,42,43,age,remaining,new Vec3(1,2,3));
                ArcaneVisuals.ChronoSynchrony.CODEC.encode(buffer,cue);
                require(ArcaneVisuals.ChronoSynchrony.CODEC.decode(buffer).equals(cue),"synchrony packet preserves ownership, ally, remaining time and hand position");
            }finally{buffer.release();}
        }
        var sync=new TemporalSynchronyView(new ArcaneVisuals.ChronoSynchrony(11,42,43,0,90,Vec3.ZERO),80,170);
        require(TemporalSynchronyView.ARRIVAL_TICKS==12&&!sync.finished(169)&&sync.finished(170),
                "Roman ribbon lasts 0.6 seconds and its floor seal ends with the 90 tick grant");
        verifyAudio();
        verifyChains();
        verifyAcceleration();
        verifyBubble();
        verifyWaterShell();
        verifyMistCurtain();
        verifyPressureBurst();
        verifyLeviathanBite();
        verifyLeviathanDeluge();
    }

    private static void verifyLeviathanDeluge(){
        var cue=new ArcaneVisuals.DelugeState(1,9,Vec3.ZERO,new Vec3(0,0,20),0);
        var view=new LeviathanDelugeView(cue,0);
        require(com.arcanegrimoires.magic.LeviathanDeluge.CINEMATIC_TICKS==90
                &&com.arcanegrimoires.magic.LeviathanDeluge.FLIGHT_TICKS==70
                &&com.arcanegrimoires.magic.LeviathanDeluge.DESCENT_TICKS==145
                &&com.arcanegrimoires.magic.LeviathanDeluge.FLOOD_TICKS==140
                &&com.arcanegrimoires.magic.LeviathanDeluge.RADIUS==18
                &&com.arcanegrimoires.magic.LeviathanDeluge.IMPACT_DAMAGE==34,"Original impact, flood and dive with 75-tick manifestation");
        require(LeviathanDelugeView.SEGMENTS==19&&LeviathanDelugeView.HEAD_SCALE==6.75F&&LeviathanDelugeView.MODEL_COLOR==0xE6FFFFFF,
                "Colossal full model with requested size and dense ARGB");
        require(view.pathLength()>LeviathanDelugeView.FULL_LENGTH+20,"The complete tail clears the portal before collision");
        require(LeviathanDelugeView.visibleSections(24)==0&&LeviathanDelugeView.visibleSections(35)==1
                &&LeviathanDelugeView.visibleSections(50)==4&&LeviathanDelugeView.visibleSections(74)==4
                &&LeviathanDelugeView.visibleSections(75)==19,"Progressive head then front body, followed by all nineteen sections");
        require(LeviathanDelugeView.emergence(50,view.pathLength())==LeviathanDelugeView.emergence(75,view.pathLength())
                &&LeviathanDelugeView.emergence(145,view.pathLength())==view.pathLength(),
                "The front half pauses at the seal and reaches the ground exactly at impact");
        require(LeviathanCinema.plane(24)==1&&LeviathanCinema.plane(25)==2&&LeviathanCinema.plane(75)==3
                &&LeviathanCinema.weight(70)==0&&Math.abs(LeviathanCinema.weight(76)-.5F)<.001
                &&LeviathanCinema.weight(82)==1,"Three camera planes and smooth twelve-tick return");
        require(LeviathanDelugeView.gape(59)>.9&&LeviathanDelugeView.gape(147)==0,"Rugido and impact jaw animation");
        var root=com.arcanegrimoires.client.model.LeviathanModel.createBodyLayer().bakeRoot();
        var model=new com.arcanegrimoires.client.model.LeviathanModel<net.minecraft.world.entity.Entity>(root,true);
        require(model.sectionCount()==19,"All exported joints included");
        var parts=root.getChild("leviathan");
        for(int i=1;i<=13;i++)require(parts.getChild("body_"+i).visible,"All thirteen body parts visible");
        for(int i=1;i<=4;i++)require(parts.getChild("tail_"+i).visible,"All four tail parts visible");
        model.animateDeluge(51,.8F,1,1,1);
        require(parts.getChild("head").getChild("jaw").xRot==.8F&&parts.getChild("body_8").yRot!=parts.getChild("body_2").yRot,
                "Jaw and phase-offset wave across exported joints");
    }

    private static void verifyLeviathanBite(){
        var p=com.arcanegrimoires.magic.LeviathanBite.Path.toward(Vec3.ZERO,new Vec3(0,0,15),new Vec3(0,0,1));
        for(float progress:new float[]{.05F,.22F,.58F,1F}){
            Vec3 correction=new Vec3(.05,-.1,.02);
            var curve=new LeviathanBiteView.Curve(p,progress,correction,12);
            require(curve.at(0).distanceToSqr(p.origin())<1e-8
                    &&curve.at(curve.length).distanceToSqr(p.position(progress).add(correction))<1e-8,
                    "Leviathan visual curve keeps exact portal and server impact endpoints");
            double available=curve.length-LeviathanBiteView.headReserve(curve.length);
            require(available>=0&&LeviathanBiteView.bodySpan(available,LeviathanBiteView.SCALE)*4+1e-6>=available,
                    "The four visible body sections can always reach the portal without a gap");
        }
        require(LeviathanBiteView.SCALE==1.45F&&LeviathanBiteView.COLOR==0x9EFFFFFF
                &&LeviathanBiteView.BODY_SECTIONS==4&&LeviathanBiteView.EXTRA_RINGS==2,
                "Requested scale, ARGB, four front sections and two additional rings");
        require(LeviathanBiteView.jawAngle(.9F,true,0)>.7
                &&LeviathanBiteView.jawAngle(.9F,false,1)==0,"Jaw rapidly closes on confirmed collision");
        var root=com.arcanegrimoires.client.model.LeviathanModel.createBodyLayer().bakeRoot();
        var model=new com.arcanegrimoires.client.model.LeviathanModel<net.minecraft.world.entity.Entity>(root);
        var parts=root.getChild("leviathan");
        for(int n=4;n<=13;n++)require(!parts.getChild("body_"+n).visible,"No rear body parts rendered");
        for(int n=1;n<=4;n++)require(!parts.getChild("tail_"+n).visible,"No tail parts rendered");
        for(String name:new String[]{"head","neck","body_1","body_2","body_3"})require(parts.getChild(name).visible,"All front parts preserved");
        model.animate(4,.8F);
        require(parts.getChild("head").getChild("jaw").xRot==.8F,"Exported jaw pivot animated");
        require(parts.getChild("body_1").getChild("arm_l").visible&&parts.getChild("body_1").getChild("arm_r2").visible,
                "Both original claws remain visible");

        // Clip a quad crossing the seal: exact intersections, no vertices behind it,
        // and no corruption of the original RGB, UVs, light or surface normals.
        class Recorder implements com.mojang.blaze3d.vertex.VertexConsumer {
            final java.util.List<Vec3> positions=new java.util.ArrayList<>();
            final java.util.List<Float> uv=new java.util.ArrayList<>();
            @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz){
                require(color==0x9EFFFFFF&&light==15728880&&nx==0&&ny==1&&nz==0,"Directional shading and ARGB retained by clipping");
                positions.add(new Vec3(x,y,z));uv.add(u);
            }
            public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x,float y,float z){throw new UnsupportedOperationException();}
            public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r,int g,int b,int a){throw new UnsupportedOperationException();}
            public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u,float v){throw new UnsupportedOperationException();}
            public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u,int v){throw new UnsupportedOperationException();}
            public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u,int v){throw new UnsupportedOperationException();}
            public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x,float y,float z){throw new UnsupportedOperationException();}
        }
        var out=new Recorder();
        var clip=new LeviathanPortalClip(out,new org.joml.Matrix4f(),Vec3.ZERO,new Vec3(0,0,1));
        for(float[] v:new float[][]{{-1,0,-1},{1,0,-1},{1,1,1},{-1,1,1}})
            clip.addVertex(v[0],0,v[2],0x9EFFFFFF,v[1],0,0,15728880,0,1,0);
        require(out.positions.size()==4&&out.positions.stream().noneMatch(v->v.z<0)
                &&out.positions.stream().filter(v->Math.abs(v.z)<1e-6).count()==2
                &&out.uv.stream().filter(v->Math.abs(v-.5F)<1e-6).count()==2,
                "Crossing face is precisely clipped and interpolates texture coordinates");
        for(int i=0;i<4;i++)clip.addVertex(i,0,-1,0x9EFFFFFF,0,0,0,15728880,0,1,0);
        require(out.positions.size()==4,"Fully hidden faces emit no geometry");
        var wallOut=new Recorder();
        var both=new LeviathanPortalClip(wallOut,new org.joml.Matrix4f(),Vec3.ZERO,new Vec3(0,0,1),
                new Vec3(0,0,.75),new Vec3(0,0,-1));
        for(float[] v:new float[][]{{-1,0,-1},{1,0,-1},{1,1,2},{-1,1,2}})
            both.addVertex(v[0],0,v[2],0x9EFFFFFF,v[1],0,0,15728880,0,1,0);
        require(wallOut.positions.size()==4&&wallOut.positions.stream().allMatch(v->v.z>=-1e-6&&v.z<=.750001),
                "Texture geometry stays between the seal and contacted solid wall");
    }

    private static void verifyPressureBurst(){
        require(com.arcanegrimoires.magic.PressureBurst.SHOTS==3&&com.arcanegrimoires.magic.PressureBurst.INTERVAL==2
                &&com.arcanegrimoires.magic.PressureBurst.DAMAGE*3==7.5F,"Three 2.5-point magic hits, two ticks apart");
        double remaining=com.arcanegrimoires.magic.PressureBurst.RANGE,covered=0;
        for(int i=0;i<com.arcanegrimoires.magic.PressureBurst.FLIGHT_STEPS;i++){
            double length=com.arcanegrimoires.magic.PressureBurst.stepLength(remaining);covered+=length;remaining-=length;
        }
        require(Math.abs(covered-29)<1e-8&&Math.abs(remaining)<1e-8,"The final pressure segment stops exactly at 29 blocks");
        require(com.arcanegrimoires.magic.PressureBurst.launchTick(0)==0&&com.arcanegrimoires.magic.PressureBurst.launchTick(1)==2
                &&com.arcanegrimoires.magic.PressureBurst.launchTick(2)==4,"Launch ticks zero, two and four");
        var cue=new ArcaneVisuals.PressureTrace(3,45,0,0,Vec3.ZERO,new Vec3(0,0,2.6),new Vec3(0,0,1),false,
                java.util.List.of(new Vec3(0,0,1),new Vec3(0,0,2)));
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try{ArcaneVisuals.PressureTrace.CODEC.encode(buf,cue);require(ArcaneVisuals.PressureTrace.CODEC.decode(buf).equals(cue),"Pressure packet preserves independent jet and every piercing contact");}
        finally{buf.release();}
        var view=new PressureBurstView();view.accept(cue,10);view.accept(cue,10);
        require(view.flightCount()==1&&view.ringCount()==2,"Every contact has one ring; duplicate packets do not duplicate effects");
        var f=new PressureBurstView.Flight(cue,10);
        require(f.head(.5F).distanceToSqr(new Vec3(0,0,1.3))<1e-8,"Pressure needle interpolates the server segment");
        var next=new ArcaneVisuals.PressureTrace(3,45,0,1,cue.to(),new Vec3(0,0,5.2),cue.direction(),false,java.util.List.of());
        require(f.sync(next,11)&&f.length(.5F)>=PressureBurstView.NEEDLE_LENGTH,"Continuous segments preserve the moving needle tail");
        view.update(20);require(!view.active(),"No floating remnants after pressure flight and rings expire");
    }

    private static void verifyMistCurtain(){
        var origin=new Vec3(2,70,-6);
        require(com.arcanegrimoires.magic.MistCurtain.DURATION==260&&com.arcanegrimoires.magic.MistCurtain.WANDER_INTERVAL==30
                &&com.arcanegrimoires.magic.MistCurtain.DODGE_CHANCE==.35F,"Mist retains the 13s duration, 35% evasion and 1.5s wander cadence");
        require(com.arcanegrimoires.magic.MistCurtain.contains(origin,origin.add(14,6,0))
                &&!com.arcanegrimoires.magic.MistCurtain.contains(origin,origin.add(14.01,3,0))
                &&!com.arcanegrimoires.magic.MistCurtain.contains(origin,origin.add(0,6.01,0))
                &&!com.arcanegrimoires.magic.MistCurtain.contains(origin,origin.add(10,2,10)),"Exact 14-block circular radius and 6-block height");
        require(MistCurtainClient.fogApplies(true,origin,origin.add(1,2,1))
                &&!MistCurtainClient.fogApplies(false,origin,origin.add(1,2,1))
                &&!MistCurtainClient.fogApplies(true,origin,origin.add(15,2,0)),"Only rival viewers inside the curtain receive fog");
        require(MistCurtainClient.envelope(0)==0&&MistCurtainClient.envelope(12)==1&&MistCurtainClient.envelope(260)==0
                &&MistCurtainClient.FOG_END==4.5F&&MistCurtainClient.NEAR_PUFFS==32&&MistCurtainClient.MAX_PARTICLES_PER_PULSE==12,"Bounded mist rendering with soft emergence and expiry");
        require(MistCurtainClient.outlineApplies(true,origin,origin.add(1,2,1))
                &&!MistCurtainClient.outlineApplies(false,origin,origin.add(1,2,1))
                &&!MistCurtainClient.outlineApplies(true,origin,origin.add(15,2,0))
                &&!MistCurtainClient.outlineApplies(true,origin,origin.add(0,7,0)),"Private outlines only for the caster and only within the zone volume");
        require(MistCurtainClient.OWNER_FOG_START>MistCurtainClient.FOG_END&&MistCurtainClient.OWNER_FOG_END>MistCurtainClient.OWNER_FOG_START,"Caster has a much milder fog than rivals");
        for(var cue:java.util.List.of(new ArcaneVisuals.MistZone(3,origin,45,true,false),new ArcaneVisuals.MistZone(3,origin,45,false,true),new ArcaneVisuals.MistZone(3,origin,45,false,false))){
            var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{ArcaneVisuals.MistZone.CODEC.encode(buf,cue);require(ArcaneVisuals.MistZone.CODEC.decode(buf).equals(cue),"Mist zone packet distinguishes caster, rival and ally");}
            finally{buf.release();}
        }
    }

    private static void verifyWaterShell(){
        require(!com.arcanegrimoires.magic.WaterShell.hold(9)&&com.arcanegrimoires.magic.WaterShell.hold(10)
                &&com.arcanegrimoires.magic.WaterShell.BODY_TICKS==220
                &&com.arcanegrimoires.magic.WaterShell.OXYGEN_COOLDOWN==64
                &&com.arcanegrimoires.magic.WaterShell.ALLY_REACH==12,"Three-mode input threshold and exact cooldown/ranges");
        var data=new com.arcanegrimoires.data.Progression();
        data.first="abyssal_tides";data.cooldowns[2]=301;data.oxygenPersonalCooldown=41;data.oxygenAllyCooldown=63;
        var saved=data.save();var restored=new com.arcanegrimoires.data.Progression();restored.load(saved);
        require(restored.cooldowns[2]==301&&restored.oxygenPersonalCooldown==41&&restored.oxygenAllyCooldown==63,
                "All three timers persist independently");
        saved.remove("oxygen_personal_cooldown");saved.remove("oxygen_ally_cooldown");restored.load(saved);
        require(restored.oxygenPersonalCooldown==0&&restored.oxygenAllyCooldown==0&&restored.cooldowns[2]==301,"Old save migration defaults only new cooldowns to ready");
        for(int mode=0;mode<3;mode++){
            var cue=new ArcaneVisuals.ShellCue(14,2,5,mode,15,new Vec3(1,2,3),new Vec3(2,3,4));
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{ArcaneVisuals.ShellCue.CODEC.encode(buffer,cue);require(ArcaneVisuals.ShellCue.CODEC.decode(buffer).equals(cue),"Shell packet roundtrip preserves mode/head target");}
            finally{buffer.release();}
        }
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try{
            var cd=new com.arcanegrimoires.net.ArcaneNetwork.Cooldowns(new int[16],41,63,907);
            com.arcanegrimoires.net.ArcaneNetwork.Cooldowns.CODEC.encode(buffer,cd);
            var decoded=com.arcanegrimoires.net.ArcaneNetwork.Cooldowns.CODEC.decode(buffer);
            require(decoded.oxygenPersonal()==41&&decoded.oxygenAlly()==63&&decoded.secret()==907,"Client receives independent oxygen and secret technique timers");
        }finally{buffer.release();}
        require(WaterShellView.BODY_WIDTH==1.45F&&WaterShellView.BODY_HEIGHT==1.6F&&WaterShellView.HEAD_SCALE==.62F
                &&WaterShellView.BODY_COLOR==0x587DD3FC&&WaterShellView.HEAD_COLOR==0x45A5F3FC,"Exact protective bubble scale and colors");
        require(WaterShellView.transfer(Vec3.ZERO,new Vec3(0,2,4),6).distanceToSqr(new Vec3(0,2,4))<1e-7,"Ally bubble reaches the exact head at tick six");
        var stack=new com.mojang.blaze3d.vertex.PoseStack();
        var head=new net.minecraft.client.model.geom.ModelPart(java.util.List.of(),java.util.Map.of());
        head.setPos(0,0,0);head.setRotation(.4F,-.6F,.1F);
        stack.translate(2,3,4);
        stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90)); // horizontal swimming root
        stack.scale(-1,-1,1);
        stack.pushPose();head.translateAndRotate(stack);
        var expected=stack.last().pose().transformPosition(new org.joml.Vector3f(0,-.25F,0));
        stack.popPose();
        var center=WaterShellView.headCenter(stack,head,Vec3.ZERO);
        require(center.distanceToSqr(new Vec3(expected.x,expected.y,expected.z))<1e-9,"Helmet follows rotated animated head within horizontal swimming root");
        WaterShellView.centerHead(stack,head);
        stack.scale(WaterShellView.HEAD_SCALE,WaterShellView.HEAD_SCALE,WaterShellView.HEAD_SCALE);
        stack.translate(0,-.75F,0);
        var modelPivot=stack.last().pose().transformPosition(new org.joml.Vector3f(0,.75F,0));
        require(center.distanceToSqr(new Vec3(modelPivot.x,modelPivot.y,modelPivot.z))<1e-9,"WaterBubble exported pivot is exactly compensated at head center");
        require(WaterShellVignette.edgeWidth(320,180)<=12&&WaterShellVignette.edgeWidth(1920,1080)==18,"First-person vignette stays within a narrow peripheral band");
    }

    private static void verifyBubble(){
        var cue=new ArcaneVisuals.BubbleCue(21,42,12,0,Vec3.ZERO,new Vec3(0,0,1),
                new Vec3(0,1,8),new Vec3(0,1.6,8),.6F,1.8F);
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try{
            ArcaneVisuals.BubbleCue.CODEC.encode(buffer,cue);
            require(ArcaneVisuals.BubbleCue.CODEC.decode(buffer).equals(cue),"bubble packet preserves caster, target, launch and hitbox");
        }finally{buffer.release();}
        var view=new BubblePrisonView(cue,0);
        require(!view.suspended(7)&&view.suspended(8)&&view.suspended(77)&&!view.suspended(78),
                "Client only blocks movement during the main capsule");
        require(BubblePrisonView.LAUNCH_COUNT==6&&Math.abs(BubblePrisonView.bodyScale(.6F,1.8F)-2.43F)<.001F,
                "Six launched models and dynamic capsule scaling");
        for(int lane=0;lane<6;lane++)
            require(BubblePrisonView.launchPoint(cue.origin(),cue.center(),new Vec3(1,0,0),new Vec3(0,1,0),1,lane)
                    .distanceToSqr(cue.center())<1e-8,"all six bubbles converge on victim");
    }

    private static void verifyAcceleration(){
        Vec3 a=new Vec3(0,.055,-1.4),b=new Vec3(1.2,.055,.7),c=new Vec3(-1.2,.055,.7);
        Vec3 chest=new Vec3(3,1.05,5);
        var normal=new ArcaneVisuals.Acceleration(9,22,9,false,a,b,c,chest);
        var support=new ArcaneVisuals.Acceleration(9,22,9,true,a,b,c,chest);
        var ally=new ArcaneVisuals.Acceleration(9,22,12,true,a,b,c,chest);
        for(var packet:new ArcaneVisuals.Acceleration[]{normal,support,ally}){
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                ArcaneVisuals.Acceleration.CODEC.encode(buffer,packet);
                require(ArcaneVisuals.Acceleration.CODEC.decode(buffer).equals(packet),"absorption packet preserves exact triangle, caster, recipient and mode");
            }finally{buffer.release();}
        }
        var n=new AccelerationAbsorption(normal,100);
        var s=new AccelerationAbsorption(support,100);
        var r=new AccelerationAbsorption(ally,100);
        require(n.risingClocks()==3&&n.flyingClocks()==3&&n.strength()==1,"normal rises and absorbs three clocks");
        require(s.risingClocks()==3&&s.flyingClocks()==1&&s.strength()==.5F,"tactical caster absorbs one clock at half brightness");
        require(r.risingClocks()==0&&r.flyingClocks()==2&&r.strength()==1&&r.firstFlyingClock()==1,"each ally receives two replicated clocks without duplicating seals");
        require(!n.finished(119)&&n.finished(120),"invocation ends after exactly twenty ticks independently of the buff");
        Vec3 from=a.add(0,1.5,0);
        require(AccelerationAbsorption.flightPoint(from,chest,0,true,1).distanceToSqr(from)<1e-8
                &&AccelerationAbsorption.flightPoint(from,chest,1,true,1).distanceToSqr(chest)<1e-8
                &&AccelerationAbsorption.flightPoint(from,chest,.5F,true,1).y>from.lerp(chest,.5).y,
                "ally clocks form a curved aerial journey ending at the actual chest");
    }

    private static void verifyChains(){
        for(var stage:ArcaneVisuals.LoopStage.values()){
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try{
                var packet=new ArcaneVisuals.LoopAnchor(21,42,12,stage,160,Vec3.ZERO,new Vec3(8,2,4));
                ArcaneVisuals.LoopAnchor.CODEC.encode(buffer,packet);
                require(ArcaneVisuals.LoopAnchor.CODEC.decode(buffer).equals(packet),"chain packet includes unsigned age 160, target, caster and anchor");
            }finally{buffer.release();}
        }
        Vec3 from=Vec3.ZERO,to=new Vec3(15,1,0);
        require(TemporalLoopView.chainPoint(from,to,.5,0).equals(from)
                &&TemporalLoopView.chainPoint(from,to,.5,1).equals(to)
                &&TemporalLoopView.chainPoint(from,to,.5,.5).y==0,"chain curvature keeps both ends attached");
        require(TemporalLoopView.linkCount(15)>=45 && TemporalLoopView.linkCount(0)==1,
                "thick interlocking links scale with the tether length");
        require(TemporalLoopView.linkCount(100)>300&&TemporalLoopView.linkCount(1000)>3000,
                "chain length is no longer capped to 56 links");
        int links=TemporalLoopView.linkCount(1000);
        var visible=TemporalLoopView.visibleLinks(Vec3.ZERO,new Vec3(1000,0,0),new Vec3(800,0,0),links,96);
        require(visible.first()>2000&&visible.end()>visible.first()&&visible.end()-visible.first()<650,
                "very distant viewers get exact local interlocking links with bounded geometry");
        var anchor=new ArcaneVisuals.LoopAnchor(21,42,12,ArcaneVisuals.LoopStage.ANCHOR,0,Vec3.ZERO,to);
        var view=new TemporalLoopView(anchor,0);
        require(!view.finished(159)&&!view.finished(163)&&view.finished(164),
                "anchor visual tracks the full 160-tick spell with the existing four-tick network grace");
    }

    private static void verifyAudio(){
        try(var input=ChronostasisChecks.class.getResourceAsStream("/assets/arcane_grimoires/sounds/chronostasis_tick.ogg");
            var audio=new JOrbisAudioStream(input)){
            require(audio.getFormat().getSampleRate()==44100&&audio.getFormat().getChannels()==1,"original mono clock sound");
            final float[] first={0},last={0};
            final int[] count={0};
            while(audio.readChunk(sample->{if(count[0]++==0)first[0]=sample;last[0]=sample;})){}
            require(count[0]>300000,"complete seven-second original sample for gapless static looping");
            float seam=Math.abs(first[0]-last[0]);
            System.out.println("Clock loop: "+count[0]+" samples; boundary delta "+seam);
            require(seam<.12F,"no large PCM click at the loop boundary");
        }catch(java.io.IOException e){throw new AssertionError("Unable to decode original clock sound",e);}
    }
    private static void require(boolean condition,String description){if(!condition)throw new AssertionError(description);}
}
