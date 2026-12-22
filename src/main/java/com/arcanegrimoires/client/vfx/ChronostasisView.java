package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** start is the freeze boundary (not the beginning of the 80-tick visual invocation). */
record ChronostasisView(long id,Vec3 center,Vec3 facing,int caster,Vec3 origin,int start,boolean confirmed) {
    float age(int tick,float partial){float age=tick-start+partial;return confirmed?age:Math.min(-.001F,age);}

    void render(PoseStack stack,MultiBufferSource buffers,ArcaneMesh glow,ArcaneMesh dark,ClientLevel world,
                Vec3 eye,float age,float partial){
        ChronostasisArchitecture.render(id,center,facing,caster,origin,stack,buffers,glow,dark,world,eye,age,partial);
    }
}