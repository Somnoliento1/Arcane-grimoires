package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;

/** Clips the baked textured faces against the opening of the original world-space seal.
 * ModelPart submits complete vertices in groups of four. Normals, UVs, light and color
 * remain those of the export; partial faces are triangulated into degenerate quads.
 */
final class LeviathanPortalClip implements VertexConsumer {
    private record Vertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
        Vertex between(Vertex b,float t) {
            return new Vertex(x+(b.x-x)*t,y+(b.y-y)*t,z+(b.z-z)*t,color,
                    u+(b.u-u)*t,v+(b.v-v)*t,overlay,light,nx,ny,nz);
        }
        void emit(VertexConsumer out,boolean softBack) {
            // Keep the exact requested ARGB for the visible surface of every cube.
            // Opposite-facing water surfaces are still visible, but transmit more light
            // so the stacked cheeks, jaw and teeth do not build an opaque solid core.
            float facing = -(x*nx + y*ny + z*nz);
            int argb = softBack && facing < -.0001F ? (Math.round((color>>>24)*.22F)<<24)|(color&0xFFFFFF) : color;
            out.addVertex(x,y,z,argb,u,v,overlay,light,nx,ny,nz);
        }
    }
    private record Plane(Vector3f position,Vector3f normal){
        Plane(Matrix4f matrix,Vec3 origin,Vec3 facing){
            this(matrix.transformPosition((float)origin.x,(float)origin.y,(float)origin.z,new Vector3f()),
                    matrix.transformDirection((float)facing.x,(float)facing.y,(float)facing.z,new Vector3f()).normalize());
        }
        float distance(Vertex p){
            return (p.x-position.x)*normal.x+(p.y-position.y)*normal.y+(p.z-position.z)*normal.z;
        }
    }
    private final VertexConsumer out;
    private final Plane portal,wall;
    private final boolean softBack;
    private final Vertex[] quad=new Vertex[4],clipped=new Vertex[8],wallClipped=new Vertex[8];
    private int count;

    LeviathanPortalClip(VertexConsumer out,Matrix4f modelView,Vec3 origin,Vec3 forward){
        this(out,modelView,origin,forward,null,null,true);
    }
    LeviathanPortalClip(VertexConsumer out,Matrix4f modelView,Vec3 origin,Vec3 forward,Vec3 wallPoint,Vec3 wallNormal){
        this(out,modelView,origin,forward,wallPoint,wallNormal,true);
    }
    LeviathanPortalClip(VertexConsumer out,Matrix4f modelView,Vec3 origin,Vec3 forward,Vec3 wallPoint,Vec3 wallNormal,boolean softBack){
        this.out=out;this.softBack=softBack;portal=new Plane(modelView,origin,forward);
        wall=wallPoint==null?null:new Plane(modelView,wallPoint,wallNormal);
    }

    @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz){
        quad[count++]=new Vertex(x,y,z,color,u,v,overlay,light,nx,ny,nz);
        if(count==4){count=0;emitFace();}
    }
    private static int clip(Plane plane,Vertex[] from,int count,Vertex[] dest){
        if(count==0)return 0;
        int size=0;
        Vertex a=from[count-1];
        float da=plane.distance(a);
        for(int i=0;i<count;i++){
            Vertex b=from[i];
            float db=plane.distance(b);
            if((da>=0)!=(db>=0))dest[size++]=a.between(b,da/(da-db));
            if(db>=0)dest[size++]=b;
            a=b;da=db;
        }
        return size;
    }
    private void emitFace(){
        int size=clip(portal,quad,4,clipped);
        Vertex[] result=clipped;
        if(wall!=null){size=clip(wall,clipped,size,wallClipped);result=wallClipped;}
        if(size==4){for(int i=0;i<4;i++)result[i].emit(out,softBack);}
        else if(size>=3){for(int i=1;i<size-1;i++){
            result[0].emit(out,softBack);result[i].emit(out,softBack);result[i+1].emit(out,softBack);result[i+1].emit(out,softBack);
        }}
    }

    // The baked cube renderer uses the complete-vertex entry point exclusively.
    @Override public VertexConsumer addVertex(float x,float y,float z){throw new UnsupportedOperationException("ModelPart complete vertices only");}
    @Override public VertexConsumer setColor(int r,int g,int b,int a){throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv(float u,float v){throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv1(int u,int v){throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv2(int u,int v){throw new UnsupportedOperationException();}
    @Override public VertexConsumer setNormal(float x,float y,float z){throw new UnsupportedOperationException();}
}
