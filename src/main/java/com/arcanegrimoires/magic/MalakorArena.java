package com.arcanegrimoires.magic;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Cell-relative architecture. The X crossings at (+/-9,+/-9) stay inside the rim. */
final class MalakorArena {
    static final int RADIUS=13, EXTENT=15, HEIGHT=14;
    private static final int[][] PILLARS={{14,0},{12,7},{7,12},{0,14}};

    static Block block(int x,int y,int z) {
        int r=x*x+z*z;
        if(r>EXTENT*EXTENT && y<0) return null;
        int a=Math.abs(x), b=Math.abs(z);
        if(y==-1) {
            if(r<=3 || r>=130 && r<=152 || r>=35 && r<=44) return Blocks.POLISHED_BLACKSTONE;
            if(r==25 || r==100) return Blocks.OXIDIZED_CUT_COPPER;
            if(a==b || a==0 || b==0) return Blocks.POLISHED_DEEPSLATE;
            return r<35 || r>=153 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_TILES;
        }
        if(r<RADIUS*RADIUS) return y==HEIGHT ? Blocks.BARRIER : null;
        for(int[] post:PILLARS) {
            int dx=Math.abs(a-post[0]), dz=Math.abs(b-post[1]);
            if(dx>1 || dz>1) continue;
            int height=post[0]==0 || post[1]==0 ? 14 : 11;
            if(y>height) break;
            boolean shaft=dx+dz==0;
            if(y==0 || y==height-3) return Blocks.POLISHED_BLACKSTONE_BRICKS;
            if(y==height-2 || y==1) return dx+dz<2 ? Blocks.CHISELED_DEEPSLATE : Blocks.GILDED_BLACKSTONE;
            if(y==height-1 && shaft || y==3 && dx+dz==1) return Blocks.SEA_LANTERN;
            if(y==height && shaft) return Blocks.EMERALD_BLOCK;
            if(y<height-3 && dx+dz<2) return shaft ? Blocks.OBSIDIAN : Blocks.DEEPSLATE_BRICKS;
        }
        if(r<=210) return y==0 ? Blocks.POLISHED_BLACKSTONE : Blocks.BARRIER;
        return null;
    }
}
