package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import java.util.List;

public final class EssenceExtractor extends BaseEntityBlock {
    private static final MapCodec<EssenceExtractor> CODEC=simpleCodec(EssenceExtractor::new);
    public static final EssenceExtractor BLOCK=new EssenceExtractor(Properties.of().strength(4,9)
            .sound(SoundType.GLASS).noOcclusion().lightLevel(s->7).pushReaction(PushReaction.BLOCK));
    public static final BlockEntityType<Vessel> TYPE=FabricBlockEntityTypeBuilder.create(Vessel::new,BLOCK).build();
    public record Batch(String id,int amount){
        public Item stone(){return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id(id));}
    }
    public static final List<Batch> BATCHES=List.of(new Batch("low_magic_stone",1),
            new Batch("medium_magic_stone",3),new Batch("high_magic_stone",8),new Batch("primordial_magic_stone",20));
    public static final int TIME=80;
    private EssenceExtractor(Properties p){super(p);}
    @Override protected MapCodec<EssenceExtractor> codec(){return CODEC;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,net.minecraft.util.RandomSource random){
        if(level.getBlockEntity(pos) instanceof Vessel v && v.running())
            for(int i=0;i<4;i++){
                double a=random.nextDouble()*Math.TAU;
                level.addParticle(ParticleTypes.END_ROD,pos.getX()+.5+.23*Math.cos(a),pos.getY()+.27,
                        pos.getZ()+.5+.23*Math.sin(a),0,.022,0);
            }
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Vessel(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level.isClientSide?null:createTickerHelper(type,TYPE,Vessel::tick);
    }
    public static void register(){
        var id=ArcaneGrimoires.id("essence_extractor");
        Registry.register(BuiltInRegistries.BLOCK,id,BLOCK);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,TYPE);
        var item=Registry.register(BuiltInRegistries.ITEM,id,new BlockItem(BLOCK,new Item.Properties()){
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
                lines.add(Component.translatable("tooltip.arcane_grimoires.extractor"));
                lines.add(Component.translatable("tooltip.arcane_grimoires.rates"));
            }
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e->e.accept(item));
    }
    private static int yieldOf(ItemStack stack){
        for(var batch:BATCHES) if(stack.is(batch.stone())) return batch.amount();
        return 0;
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
            Player player,InteractionHand hand,BlockHitResult hit){
        if(!(level.getBlockEntity(pos) instanceof Vessel v)) return ItemInteractionResult.FAIL;
        int slot=stack.is(Items.GLASS_BOTTLE)?1:yieldOf(stack)>0?0:-1;
        if(slot<0) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(!level.isClientSide){
            if(v.items.get(slot).isEmpty() && v.items.get(2).isEmpty()){
                v.items.set(slot,stack.copyWithCount(1));
                stack.consume(1,player);
                v.sync();
                level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.7f,1.1f);
            }
            v.report(player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof Vessel v){
            int slot=!v.items.get(2).isEmpty()?2:v.running()?-1:!v.stone().isEmpty()?0:1;
            if(slot>=0 && !v.items.get(slot).isEmpty()){
                var result=v.items.set(slot,ItemStack.EMPTY);
                v.sync();
                player.getInventory().placeItemBackInInventory(result);
            }else v.report(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!level.isClientSide && !state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof Vessel v)
            Containers.dropContents(level,pos,v.items);
        super.onRemove(state,level,pos,next,moving);
    }
    public static final class Vessel extends BlockEntity {
        private final NonNullList<ItemStack> items=NonNullList.withSize(3,ItemStack.EMPTY);
        private int progress;
        Vessel(BlockPos p,BlockState s){super(TYPE,p,s);}
        public ItemStack stone(){return items.get(0);}
        public ItemStack display(){return items.get(2).isEmpty()?stone():items.get(2);}
        public boolean running(){return !stone().isEmpty() && !items.get(1).isEmpty() && items.get(2).isEmpty();}
        void report(Player p){
            p.displayClientMessage(running()?Component.translatable("message.arcane_grimoires.distilling",progress*100/TIME,yieldOf(stone())):
                Component.translatable(!items.get(2).isEmpty()?"message.arcane_grimoires.collect":
                stone().isEmpty()?"message.arcane_grimoires.insert_stone":"message.arcane_grimoires.insert_bottle"),true);
        }
        void sync(){
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        static void tick(Level level,BlockPos pos,BlockState state,Vessel v){
            if(!v.running() || !(level instanceof ServerLevel world)) return;
            if(++v.progress%20==1) world.playSound(null,pos,SoundEvents.BREWING_STAND_BREW,SoundSource.BLOCKS,.38f,1.25f);
            v.setChanged();
            if(v.progress<TIME) return;
            int amount=yieldOf(v.stone());
            if(amount==0) return;
            v.items.set(0,ItemStack.EMPTY);
            v.items.set(1,ItemStack.EMPTY);
            v.items.set(2,new ItemStack(CampLootItems.ARCANE,amount));
            v.progress=0;
            v.sync();
            world.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,12,.2,.2,.2,.03);
            world.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1,1.6f);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.saveAdditional(tag,lookup);
            ContainerHelper.saveAllItems(tag,items,lookup);
            tag.putInt("Progress",progress);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.loadAdditional(tag,lookup);
            items.clear();
            ContainerHelper.loadAllItems(tag,items,lookup);
            progress=tag.getInt("Progress");
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
}
