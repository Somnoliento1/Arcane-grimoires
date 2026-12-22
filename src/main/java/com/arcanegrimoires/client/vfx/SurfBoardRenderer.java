package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class SurfBoardRenderer extends EntityRenderer<SurfBoardEntity> {
    public SurfBoardRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius=.35F; }
    @Override public ResourceLocation getTextureLocation(SurfBoardEntity board) { return SurfModels.BOARD; }
    @Override public void render(SurfBoardEntity board,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        float emergence = board.emergence();
        float angle = Mth.rotLerp(partial,board.yRotO,board.getYRot());
        float age=board.tickCount+partial, bank=board.bank(partial), pitch=board.pitch(partial);
        if (emergence>0) {
            float progress = ProceduralPlayerPose.outCubic((12-emergence+partial)/12F);
            var mesh=new ArcaneMesh(stack,buffers.getBuffer(RenderType.lightning())).twoSided();
            RunicSeal.draw(mesh,Grimoires.get("abyssal_tides"),new Vec3(0,.025,0),new Vec3(1,0,0),new Vec3(0,0,1),
                    1.5,age*.13F,Math.min(1,(1-progress)*2+.20F));
            SurfModels.board(stack,buffers,new Vec3(0,-.48*(1-progress)+.11,0),angle-210*(1-progress),0,0,SurfModels.BOARD_SCALE);
        } else {
            SurfModels.board(stack,buffers,new Vec3(0,.11,0),angle,bank,pitch,SurfModels.BOARD_SCALE);
        }
        super.render(board,yaw,partial,stack,buffers,light);
    }
}


