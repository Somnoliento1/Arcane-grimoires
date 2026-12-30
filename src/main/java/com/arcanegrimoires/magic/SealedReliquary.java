package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

public final class SealedReliquary extends BaseEntityBlock {
    private static final MapCodec<SealedReliquary> CODEC = simpleCodec(SealedReliquary::new);
    public static final SealedReliquary BLOCK = new SealedReliquary(Properties.of().strength(1,3600000)
            .noOcclusion().lightLevel(s -> 10).pushReaction(PushReaction.BLOCK).noLootTable());
    public static final BlockEntityType<Display> DISPLAY = FabricBlockEntityTypeBuilder.create(Display::new,BLOCK).build();
    public static final EntityType<Malakor> BOSS = EntityType.Builder.of(Malakor::new,MobCategory.MONSTER)
            .sized(1.55f,3.95f).clientTrackingRange(10).updateInterval(1).noSave().build("arcane_grimoires:malakor");
    private static final Item RELIC = new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    public static ItemStack reward() { return RELIC.getDefaultInstance(); }

    private SealedReliquary(Properties props) { super(props); }
    protected MapCodec<SealedReliquary> codec() { return CODEC; }
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Display(pos,state); }
    public static final class Display extends BlockEntity {
        public boolean spent,open;
        public float gateYaw;
        void portal(boolean active,float yaw){
            open=active;
            gateYaw=yaw;
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        void claim(){
            spent=true;
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
            super.saveAdditional(tag,registries);
            tag.putBoolean("Claimed",spent);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
            super.loadAdditional(tag,registries);
            spent=tag.getBoolean("Claimed");
            open=tag.getBoolean("Portal");
            gateYaw=tag.getFloat("PortalYaw");
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){ var tag=saveWithoutMetadata(registries);
            tag.putBoolean("Portal",open);
            tag.putFloat("PortalYaw",gateYaw);
            return tag; }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        public Display(BlockPos p, BlockState state) { super(DISPLAY,p,state); }
    }

    public static void register() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(
                com.arcanegrimoires.net.MalakorCapture.ID,com.arcanegrimoires.net.MalakorCapture.CODEC);
        MalakorLoot.register();
        var id = ArcaneGrimoires.id("sealed_reliquary");
        Registry.register(BuiltInRegistries.BLOCK,id,BLOCK);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,DISPLAY);
        var altar = Registry.register(BuiltInRegistries.ITEM,id,new BlockItem(BLOCK,new Item.Properties()));
        Registry.register(BuiltInRegistries.ITEM,ArcaneGrimoires.id("arcane_relic"),RELIC);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,ArcaneGrimoires.id("malakor"),BOSS);
        FabricDefaultAttributeRegistry.register(BOSS,Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MalakorMoves.HEALTH)
                .add(Attributes.ARMOR,6).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.FOLLOW_RANGE,40));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> e.accept(altar));
        PlayerBlockBreakEvents.BEFORE.register((world,player,pos,state,be) -> {
            if (state.is(BLOCK)) {
                if(be instanceof Display display && display.spent) return true;
                if (player instanceof ServerPlayer p) MalakorDomain.begin(p,pos);
                return false;
            }
            return !MalakorDomain.inside(world,pos);
        });
        UseBlockCallback.EVENT.register((player,level,hand,hit) -> {
            var pos=hit.getBlockPos();
            if (player.isSpectator()) return InteractionResult.PASS;
            if (level.getBlockState(pos).is(BLOCK)) {
                if (player instanceof ServerPlayer p) MalakorDomain.begin(p,pos);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return MalakorDomain.inside(level,pos.relative(hit.getDirection())) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount) -> !MalakorDomain.stunned(entity));
        AttackEntityCallback.EVENT.register((p,w,h,e,hit) -> MalakorDomain.stunned(p)?InteractionResult.FAIL:InteractionResult.PASS);
        UseItemCallback.EVENT.register((p,w,h) -> MalakorDomain.stunned(p)
                ? net.minecraft.world.InteractionResultHolder.fail(p.getItemInHand(h))
                : net.minecraft.world.InteractionResultHolder.pass(p.getItemInHand(h)));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server) ->
                MalakorDomain.disconnect(handler.player));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler,sender,server) ->
                MalakorDomain.recover(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(MalakorDomain::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(MalakorDomain::stop);
    }
}
