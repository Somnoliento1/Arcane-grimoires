package com.arcanegrimoires.client;

import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.worldgen.EssenceExtractor;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;

final class ExtractorView {
    static float ratio(ArcaneNetwork.State s){
        return s.level()>=100?1:(float)s.xp()/Progression.nextLevelXp(s.level());
    }
    static Component progress(ArcaneNetwork.State s){
        int n=(int)(ratio(s)*16);
        return Component.translatable("gui.arcane_grimoires.level",s.level()).append(" ")
            .append(Component.literal("|".repeat(n)).withStyle(net.minecraft.ChatFormatting.AQUA))
            .append(Component.literal("|".repeat(16-n)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY))
            .append(" ").append(s.level()>=100?Component.translatable("gui.arcane_grimoires.max_rank"):
                Component.translatable("gui.arcane_grimoires.xp",s.xp(),Progression.nextLevelXp(s.level())));
    }
    static Component bond(ArcaneNetwork.State s) {
        return Component.translatable("bond.arcane_grimoires.summary",
                Component.translatable("bond.arcane_grimoires.nature."+s.nature().key()),
                java.math.BigDecimal.valueOf(s.affinityHundredths(),2).stripTrailingZeros().toPlainString()+"%", Component.translatable("bond.arcane_grimoires.stage."+
                        com.arcanegrimoires.data.SpiritBond.stage(s.affinity())));
    }
    static void register(){
        ItemTooltipCallback.EVENT.register((stack,ctx,flag,lines)->{
            var s=ArcaneClient.state;
            var book=ArcaneClient.activeBook();
            if(s==null || book==null) return;
            var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
            if(id.getNamespace().equals("arcane_grimoires") && (id.getPath().equals("grimoire_"+book.id)
                    || id.getPath().equals("arcane_essence") || com.arcanegrimoires.worldgen.CampLootItems.isSpiritFood(stack))) {
                lines.add(book.title().copy().append(" · ").append(progress(s)));
                lines.add(bond(s));
            }
        });
        BlockRenderLayerMap.INSTANCE.putBlock(EssenceExtractor.BLOCK,RenderType.cutout());
        BlockEntityRenderers.register(EssenceExtractor.TYPE,ctx->(v,partial,pose,buffers,light,overlay)->{
            if(v.getLevel()==null || v.display().isEmpty()) return;
            float t=(v.getLevel().getGameTime()%7200)+partial;
            pose.pushPose();
            pose.translate(.5,.51+.036*Math.sin(t*.1),.5);
            pose.mulPose(Axis.YP.rotationDegrees(t*(v.running()?6:1)));
            pose.scale(.52f,.52f,.52f);
            Minecraft.getInstance().getItemRenderer().renderStatic(v.display(),ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT,overlay,pose,buffers,v.getLevel(),0);
            pose.popPose();
        });

    }
}
