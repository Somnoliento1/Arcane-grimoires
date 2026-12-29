package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** A tapered tube swept along the growing root. Transport the section frame around bends
 *  so that the bark grain, ridges and sap seams do not flip at vertical tangents. */
final class BriarMesh {
    private static final RenderType BARK = RenderType.entityCutoutNoCull(
            ArcaneGrimoires.id("textures/entity/strangling_roots.png"));
    private static final int SIDES = 8;
    private final PoseStack.Pose pose;
    private final VertexConsumer bark;
    private final ArcaneMesh light;
    private final Vec3[][] rings = new Vec3[2][SIDES];
    private final Vec3[][] normals = new Vec3[2][SIDES];

    BriarMesh(PoseStack stack, MultiBufferSource buffers, ArcaneMesh light) {
        pose = stack.last();
        bark = buffers.getBuffer(BARK);
        this.light = light;
    }

    void draw(Vec3[] path, int count, double radius, int tint, double seed, float pulse) {
        if (count < 2 || radius < .003) return;
        Vec3 axis = new Vec3(0, 1, 0);
        for (int i = 0; i < count; i++) {
            Vec3 p = path[i];
            Vec3 dir = path[Math.min(i+1, count-1)].subtract(path[Math.max(0, i-1)]).normalize();
            if (Math.abs(axis.dot(dir)) > .999) axis = Math.abs(dir.x) < .9 ? new Vec3(1,0,0) : new Vec3(0,0,1);
            Vec3 side = dir.cross(axis).normalize();
            axis = side.cross(dir).normalize();
            double r = radius * (1 + .115*Math.sin(i*1.65+seed) + (i%5==2 ? .18 : 0))
                    * Math.min(1, (count-i-1)*.41+.025);
            Vec3[] ring = rings[i&1], ns = normals[i&1];
            for (int j = 0; j < SIDES; j++) {
                double a = j*Math.PI/4 + seed + i*.115;
                ns[j] = axis.scale(Math.cos(a)).add(side.scale(Math.sin(a)));
                ring[j] = p.add(ns[j].scale(r * (j%2==0 ? 1.08 : .93)));
            }
            if (i == 0) continue;
            Vec3[] prev = rings[1-(i&1)], pn = normals[1-(i&1)];
            float v = ((i-1)%8)/8f;
            for (int j = 0; j < SIDES; j++) {
                int k = (j+1)%SIDES;
                float u = j/8f;
                vertex(prev[j],pn[j],tint,u,v);
                vertex(prev[k],pn[k],tint,u+.125f,v);
                vertex(ring[k],ns[k],tint,u+.125f,v+.125f);
                vertex(ring[j],ns[j],tint,u,v+.125f);
                if (j%4==0) {
                    Vec3 a = prev[j].add(pn[j].scale(.005)), b = ring[j].add(ns[j].scale(.005));
                    light.line(a,b,ns[j],radius*(.14+.26*pulse),0x19FF85,.48f+.5f*pulse);
                    if (pulse > .02) light.line(a,b,ns[j],radius*.1,0xDDFF94,pulse);
                    if (i%5==2) light.line(a,ring[k],ns[j],radius*.12,0x48FF97,.55f+.4f*pulse);
                }
            }
            if (i%4==2 && i<count-2) {
                int j = (i*3/4 + (int)Math.abs(seed*3)) % SIDES;
                Vec3 n = ns[j];
                if (n.y < -.4) n = n.scale(-1);
                thorn(p, n, dir, r, tint);
            }
        }
    }

    private void thorn(Vec3 p, Vec3 n, Vec3 dir, double r, int tint) {
        Vec3 root = p.add(n.scale(r*.78)), edge = dir.cross(n);
        Vec3 joint = root.add(n.scale(r*.97)).subtract(dir.scale(r*.19));
        Vec3 tip = joint.add(n.scale(r*.82)).subtract(dir.scale(r*.88));
        Vec3[] corners = {dir,edge,dir.scale(-1),edge.scale(-1)};
        for (int j=0;j<4;j++) {
            Vec3 a=corners[j], b=corners[(j+1)%4], normal=a.add(b).normalize();
            Vec3 midA=joint.add(a.scale(r*.26)), midB=joint.add(b.scale(r*.26));
            vertex(root.add(a.scale(r*.6)), normal,tint,0,0);
            vertex(root.add(b.scale(r*.6)), normal,tint,.16f,0);
            vertex(midB,normal,tint,.16f,.23f);
            vertex(midA,normal,tint,0,.23f);
            vertex(midA,normal,0xFFFFDB95,0,.23f);
            vertex(midB,normal,0xFFFFDB95,.16f,.23f);
            vertex(tip,n,0xFFFFF5BC,.08f,.37f);
            vertex(tip,n,0xFFFFF5BC,.08f,.37f);
        }
    }

    private void vertex(Vec3 p, Vec3 n, int color, float u, float v) {
        bark.addVertex(pose.pose(),(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose,(float)n.x,(float)n.y,(float)n.z);
    }
}
