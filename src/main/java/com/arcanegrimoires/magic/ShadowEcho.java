package com.arcanegrimoires.magic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import java.util.UUID;

public final class ShadowEcho extends Zombie {
    private static final EntityDataAccessor<Boolean> DECOY = SynchedEntityData.defineId(ShadowEcho.class, EntityDataSerializers.BOOLEAN);
    private UUID caster;

    public ShadowEcho(EntityType<? extends Zombie> type, Level level) { super(type, level); }

    public void setCaster(ServerPlayer player) {
        caster = player.getUUID();
        SpellEffects.ownSummon(player, this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DECOY, false);
    }

    public void makeDecoy(ServerPlayer owner) {
        setCaster(owner);
        entityData.set(DECOY, true);
        setNoAi(true);
        setHealth(4);
    }

    public boolean isDecoy() { return entityData.get(DECOY); }

    public boolean ownedBy(Entity entity) { return entity.getUUID().equals(caster); }

    @Override
    public boolean isAlliedTo(Entity entity) { return ownedBy(entity) || super.isAlliedTo(entity); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.14, true));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected boolean isSunSensitive() { return false; }
}
