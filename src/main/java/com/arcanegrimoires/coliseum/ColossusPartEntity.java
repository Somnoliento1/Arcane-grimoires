package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneEntities;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An invisible hitbox that follows a part of the colossus. It is a living entity so that every spell can find it. */
public final class ColossusPartEntity extends LivingEntity {
    enum Kind {
        HAND(2.5F, 2.3F), FOREARM(2.1F, 2.3F), HEAD(3.3F, 3.5F), CORE(2.9F, 2.7F), BODY(3.7F, 4.4F);

        final EntityDimensions size;
        Kind(float width, float height) { size = EntityDimensions.scalable(width, height); }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(ColossusPartEntity.class, EntityDataSerializers.INT);
    /** Whether it can be hit, and whether it is firm enough to stand on. */
    private static final EntityDataAccessor<Boolean> SOLID = SynchedEntityData.defineId(ColossusPartEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FIRM = SynchedEntityData.defineId(ColossusPartEntity.class, EntityDataSerializers.BOOLEAN);

    private ColossusEntity owner;
    /** 1 for the right arm, -1 for the left one, 0 for the rest. */
    int side;

    public ColossusPartEntity(EntityType<? extends ColossusPartEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    ColossusPartEntity(ColossusEntity owner, Kind kind, int side) {
        this(ArcaneEntities.COLOSSUS_PART, owner.level());
        this.owner = owner;
        this.side = side;
        entityData.set(KIND, kind.ordinal());
        refreshDimensions();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, 0);
        builder.define(SOLID, false);
        builder.define(FIRM, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    Kind kind() { return Kind.values()[entityData.get(KIND)]; }
    public ColossusEntity owner() { return owner; }

    void set(boolean solid, boolean firm) {
        entityData.set(SOLID, solid);
        entityData.set(FIRM, firm);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && (owner == null || owner.isRemoved())) discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !level().isClientSide() && owner != null && entityData.get(SOLID) && owner.hurtPart(this, source, amount);
    }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) { return kind().size; }
    @Override public boolean isPickable() { return entityData.get(SOLID); }
    @Override public boolean canBeCollidedWith() { return entityData.get(FIRM); }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override protected void pushEntities() {}
    @Override public void push(double x, double y, double z) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public void travel(net.minecraft.world.phys.Vec3 input) {}
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean isAffectedByPotions() { return false; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean isInWall() { return false; }
    @Override public Iterable<ItemStack> getArmorSlots() { return List.of(); }
    @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return ItemStack.EMPTY; }
    @Override public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}
    @Override public HumanoidArm getMainArm() { return HumanoidArm.RIGHT; }
    @Override protected net.minecraft.network.chat.Component getTypeName() { return owner != null ? owner.getName() : ArcaneEntities.COLOSSUS.getDescription(); }
}
