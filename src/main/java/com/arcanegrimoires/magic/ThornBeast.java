package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.ThornLeap.Phase;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;

public final class ThornBeast {
    public static final int SLOT = 6;
    public static final int DURATION = 800;
    public static final int LASH_COOLDOWN = 16;
    public static final int IMPACT = 7;
    public static final double REACH = 9;
    public static final float HEAD_DROP = .30F;
    private static final int COMBO_TIMEOUT = 50;
    private static final float HEIGHT_SCALE = 4F / 1.8F;
    private static final float WIDTH_SCALE = 2.4F;
    private static final int GROW_TICKS = 10;
    private static final ResourceLocation FORM = ArcaneGrimoires.id("thorn_beast");
    private static final Map<ServerPlayer, Form> FORMS = new IdentityHashMap<>();
    private static final int LEAP_COOLDOWN = 140;
    private static final double SLAM_RADIUS = 4.5;
    private static final float SLAM_DAMAGE = 14F;
    private static final Map<ServerPlayer, Form> LEAPS = new IdentityHashMap<>();
    private static boolean reflecting;

    public enum Strike {
        THRUST(11, 1.28F), SWEEP(12, 1.10F), SPIN(15, .84F);

        private final int damage;
        private final float pitch;

        Strike(int damage, float pitch) {
            this.damage = damage;
            this.pitch = pitch;
        }

        Strike next() {
            return switch (this) {
                case THRUST -> SWEEP;
                case SWEEP -> SPIN;
                case SPIN -> THRUST;
            };
        }

        public static Strike fromPacket(int phase) {
            return switch (phase) {
                case 1 -> SWEEP;
                case 2 -> SPIN;
                default -> THRUST;
            };
        }
    }

    private static final class Form {
        private final long end;
        private long nextLash;
        private long nextLeap;
        private long comboUntil;
        private Strike nextStrike = Strike.THRUST;
        private MobEffectInstance speed;
        private MobEffectInstance jump;

        private Form(long end) { this.end = end; }
    }

    private ThornBeast() {}

    public static boolean active(Player player) {
        return player instanceof ServerPlayer server
                ? FORMS.containsKey(server)
                : sizeModifier(player) != null;
    }

    private static AttributeModifier sizeModifier(Player player) {
        if (player.getAttributes() == null) return null;
        var scale = player.getAttribute(Attributes.SCALE);
        return scale == null ? null : scale.getModifier(FORM);
    }

    public static float growth(Player player) {
        var modifier = sizeModifier(player);
        return modifier == null ? 0 : (float) (modifier.amount() / (HEIGHT_SCALE - 1));
    }

    public static float widthCorrection(Player player) {
        var modifier = sizeModifier(player);
        if (modifier == null) return 1;
        double growth = modifier.amount() / (HEIGHT_SCALE - 1);
        return (float) ((1 + (WIDTH_SCALE - 1) * growth) / (1 + modifier.amount()));
    }

    public static void transform(Cast cast) {
        ServerPlayer player = cast.player;
        var fullSize = player.getDimensions(Pose.STANDING).scale(WIDTH_SCALE, HEIGHT_SCALE)
                .makeBoundingBox(player.position());
        if (!cast.level.noBlockCollision(player, fullSize)) {
            cast.fail("message.arcane_grimoires.beast.space");
            return;
        }
        Form form = new Form(cast.level.getGameTime() + DURATION);
        FORMS.put(player, form);
        size(player, .001);
        player.getAttribute(Attributes.ARMOR).addTransientModifier(new AttributeModifier(FORM, 11,
                AttributeModifier.Operation.ADD_VALUE));
        player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).addTransientModifier(new AttributeModifier(FORM, 2.5,
                AttributeModifier.Operation.ADD_VALUE));
        form.speed = grant(player, MobEffects.MOVEMENT_SPEED);
        form.jump = grant(player, MobEffects.JUMP);
        cast.fx(player.position().add(0, .9, 0), 24);
        cast.sound(SoundEvents.VINE_BREAK, player.position(), 1, .72F);
        MagicRuntime.schedule(player, DURATION - 1, age -> {
            if (FORMS.get(player) != form) return false;
            if (age < GROW_TICKS) {
                double t = (age + 1.0) / GROW_TICKS;
                size(player, (HEIGHT_SCALE - 1) * t * t * (3 - 2 * t));
            }
            return true;
        }, () -> {
            if (FORMS.get(player) != form) return;
            if (player.isAlive() && !player.hasDisconnected() && player.serverLevel() == cast.level
                    && cast.level.getGameTime() >= form.end) {
                dissolve(player);
                removeForm(player);
            } else clear(player);
        }, false);
    }

    private static void dissolve(ServerPlayer player) {
        var level = player.serverLevel();
        Vec3 origin = player.position();
        var palette = ThornWoodSpecies.detectBlend(level, origin);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.WOOD_BREAK, SoundSource.PLAYERS, 1.2F, .58F);
        int divisor = palette.mixed() ? 2 : 1;
        dissolveWood(player, palette.primary().species(), divisor);
        if (palette.mixed()) dissolveWood(player, palette.secondary().species(), divisor);
    }

    private static void dissolveWood(ServerPlayer player, ThornWoodSpecies wood, int divisor) {
        var level = player.serverLevel();
        Vec3 origin = player.position();
        double height = player.getBbHeight();
        var leaves = new BlockParticleOption(ParticleTypes.BLOCK,
                BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(wood.foliage())).defaultBlockState());
        var bark = new BlockParticleOption(ParticleTypes.BLOCK,
                BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(wood.log())).defaultBlockState());
        var falling = switch (wood) {
            case CRIMSON -> ParticleTypes.CRIMSON_SPORE;
            case WARPED -> ParticleTypes.WARPED_SPORE;
            default -> ParticleTypes.FALLING_SPORE_BLOSSOM;
        };
        var spores = wood.netherWood() ? falling : ParticleTypes.SPORE_BLOSSOM_AIR;
        level.sendParticles(leaves, origin.x, origin.y + height * .68, origin.z, 44 / divisor, .90, .72, .90, .17);
        level.sendParticles(falling, origin.x, origin.y + height * .77, origin.z, 42 / divisor, .94, .62, .94, .12);
        level.sendParticles(spores, origin.x, origin.y + height * .52, origin.z, 26 / divisor, .88, .63, .88, .12);
        level.sendParticles(bark, origin.x, origin.y + height * .48, origin.z, 50 / divisor, .79, .79, .79, .20);
    }

    private static void size(ServerPlayer player, double factor) {
        var scale = player.getAttribute(Attributes.SCALE);
        scale.removeModifier(FORM);
        scale.addTransientModifier(new AttributeModifier(FORM, factor, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static void clear(ServerPlayer player) {
        LEAPS.remove(player);
        removeForm(player);
    }

    private static void removeForm(ServerPlayer player) {
        Form form = FORMS.remove(player);
        if (form == null) return;
        player.getAttribute(Attributes.SCALE).removeModifier(FORM);
        player.getAttribute(Attributes.ARMOR).removeModifier(FORM);
        player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).removeModifier(FORM);
        removeOwnedEffect(player, form.speed, form.end);
        removeOwnedEffect(player, form.jump, form.end);
    }

    private static MobEffectInstance grant(ServerPlayer player, Holder<MobEffect> effect) {
        var applied = new MobEffectInstance(effect, DURATION, 0);
        boolean hadEffect = player.hasEffect(effect);
        return player.addEffect(applied) && !hadEffect ? applied : null;
    }

    private static void removeOwnedEffect(ServerPlayer player, MobEffectInstance applied, long end) {
        if (applied != null && player.getEffect(applied.getEffect()) == applied && applied.getAmplifier() == 0
                && applied.getDuration() <= Math.max(0, end - player.serverLevel().getGameTime()) + 1) {
            player.removeEffect(applied.getEffect());
        }
    }

    public static boolean leaping(LivingEntity entity) {
        return entity instanceof ServerPlayer player && LEAPS.containsKey(player);
    }

    public static boolean interrupted(Player player) {
        return !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping()
                || player.isFallFlying() || player.getAbilities().flying || player.isInWaterOrBubble()
                || player.isInLava() || player.onClimbable();
    }

    public static void leap(ServerPlayer player) {
        var level = player.serverLevel();
        long now = level.getGameTime();
        var form = FORMS.get(player);
        if (form == null || now >= form.end || now < form.nextLeap || leaping(player)
                || player.onGround() || interrupted(player) || player.isChangingDimension()
                || player.containerMenu != player.inventoryMenu || !SpellEffects.canAttack(player)) return;

        // The client requests a jump only. Direction, velocity, cooldown and contact are authoritative here.
        form.nextLeap = now + LEAP_COOLDOWN;
        LEAPS.put(player, form);
        Vec3 facing = Vec3.directionFromRotation(0, player.getYRot());
        player.setDeltaMovement(facing.scale(.98).add(0, 1.14, 0));
        player.hurtMarked = true;
        player.resetFallDistance();
        ArcaneVisuals.thornLeap(player, Phase.RISE);
        player.playSound(SoundEvents.WARDEN_STEP, 1F, .8F);
        level.sendParticles(ParticleTypes.COMPOSTER, player.getX(), player.getY(), player.getZ(), 18, .6, .18, .6, .05);

        // A jump started just before the form expires still gets a safe landing.
        MagicRuntime.schedule(player, DURATION + 200, age -> {
            if (LEAPS.get(player) != form || interrupted(player) || player.isChangingDimension()) return false;
            player.resetFallDistance();
            if (!player.onGround()) return true;
            // Don't accept an airborne ground flag as an impact.
            if (level.noBlockCollision(player, player.getBoundingBox().move(0, -.08, 0))
                    || !SpellEffects.canAttack(player)) return false;
            LEAPS.remove(player);
            ArcaneVisuals.thornLeap(player, Phase.SLAM);
            slam(player, facing);
            return false;
        }, () -> {
            if (LEAPS.remove(player, form) && !player.hasDisconnected() && player.serverLevel() == level) {
                ArcaneVisuals.thornLeap(player, Phase.CANCEL);
            }
        }, false);
    }

    private static void slam(ServerPlayer player, Vec3 facing) {
        var level = player.serverLevel();
        Vec3 feet = player.position();
        var source = player.damageSources().playerAttack(player);
        AABB area = new AABB(feet, feet).inflate(SLAM_RADIUS, 2.2, SLAM_RADIUS);
        for (var target : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> SpellEffects.validTarget(player, e) && !player.isAlliedTo(e))) {
            var delta = target.position().subtract(feet).multiply(1, 0, 1);
            if (delta.lengthSqr() > SLAM_RADIUS * SLAM_RADIUS || !player.hasLineOfSight(target)
                    || !Cast.spellHit(player, "thornwood", target, source, SLAM_DAMAGE * com.arcanegrimoires.charm.Charms.power(player))) continue;
            Vec3 away = delta.lengthSqr() < 1e-6 ? facing : delta.normalize();
            target.push(away.x * .54, .38, away.z * .54);
            target.hurtMarked = true;
        }
        level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.6F, .63F);
        level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1.4F, .68F);
        var earth = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        var roots = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState());
        level.sendParticles(earth, feet.x, feet.y + .15, feet.z, 40, 1.2, .15, 1.2, .21);
        for (int i = 0; i < 24; i++) {
            double angle = Math.TAU * i / 24;
            double radius = SLAM_RADIUS * (i % 2 == 0 ? .55 : .93);
            double x = feet.x + Math.cos(angle) * radius, z = feet.z + Math.sin(angle) * radius;
            level.sendParticles(roots, x, feet.y + .18, z, 4, .29, .12, .29, .15);
            level.sendParticles(ParticleTypes.COMPOSTER, x, feet.y + .24, z, 2, .2, .13, .2, .06);
        }
    }

    public static boolean lash(ServerPlayer player) {
        Form form = FORMS.get(player);
        long now = player.serverLevel().getGameTime();
        if (form == null || now < form.nextLash || !player.isAlive() || player.isSpectator()
                || player.isChangingDimension() || player.containerMenu != player.inventoryMenu
                || !SpellEffects.canAttack(player)) return false;

        Strike strike = now > form.comboUntil ? Strike.THRUST : form.nextStrike;
        form.nextStrike = strike.next();
        form.comboUntil = now + COMBO_TIMEOUT;
        form.nextLash = now + LASH_COOLDOWN;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        ArcaneVisuals.thornLash(player, strike, forward);
        player.playSound(SoundEvents.VINE_BREAK, .85F, strike.pitch);
        MagicRuntime.schedule(player, IMPACT + 1, age -> {
            if (FORMS.get(player) != form) return false;
            if (age == IMPACT - 1 && SpellEffects.canAttack(player)) impact(player, forward, strike);
            return true;
        }, () -> {}, false);
        return true;
    }

    private static void impact(ServerPlayer player, Vec3 forward, Strike strike) {
        var world = player.serverLevel();
        Vec3 origin = player.position().add(0, player.getBbHeight() * .52, 0);
        Vec3 end = origin.add(forward.scale(REACH));
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, .85F, strike.pitch);
        player.playSound(SoundEvents.GRASS_HIT, 1, .82F);
        int samples = strike == Strike.SPIN ? 12 : 4;
        for (int i = 1; i <= samples; i++) {
            double angle = i * Math.TAU / samples;
            Vec3 point = strike == Strike.SPIN
                    ? origin.add(Math.cos(angle) * REACH * .82, -.8, Math.sin(angle) * REACH * .82)
                    : origin.lerp(end, i / (double) samples);
            world.sendParticles(strike == Strike.SWEEP ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.SPORE_BLOSSOM_AIR,
                    point.x, point.y, point.z, 3, strike == Strike.THRUST ? .42 : .85, .26, .42, .06);
            world.sendParticles(ParticleTypes.COMPOSTER, point.x, point.y, point.z, 2, .36, .15, .36, .08);
        }
        var source = player.damageSources().indirectMagic(player, player);
        for (LivingEntity target : world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(REACH, 3, REACH), entity -> SpellEffects.validTarget(player, entity))) {
            AABB bounds = target.getBoundingBox();
            Vec3 delta = bounds.getCenter().subtract(origin);
            double along = delta.dot(forward);
            double lateral = Math.abs(delta.dot(side));
            boolean hit = switch (strike) {
                case THRUST -> along >= 0 && along <= REACH && lateral <= .95 + target.getBbWidth() * .5;
                case SWEEP -> along >= delta.horizontalDistance() * .48 && delta.horizontalDistanceSqr() <= REACH * REACH;
                case SPIN -> delta.horizontalDistanceSqr() <= REACH * REACH;
            };
            if (!hit || Math.abs(delta.y) > 2.8 || !player.hasLineOfSight(target) || !Cast.spellHit(player, "thornwood", target, source, strike.damage * com.arcanegrimoires.charm.Charms.power(player))) continue;
            if (strike != Strike.THRUST) {
                Vec3 outward = delta.multiply(1, 0, 1).normalize();
                if (outward.lengthSqr() == 0) outward = forward;
                Vec3 motion = strike == Strike.SPIN ? outward.scale(.74).add(0, .23, 0) : outward.scale(-.36);
                target.push(motion.x, motion.y, motion.z);
                target.hurtMarked = true;
            }
            poison(player, target);
        }
    }

    public static void afterDamage(LivingEntity victim, DamageSource source, float base, float damage, boolean blocked) {
        if (reflecting || blocked || damage <= 0 || !(victim instanceof ServerPlayer player) || !active(player)
                || !(source.getEntity() instanceof LivingEntity attacker) || !SpellEffects.validTarget(player, attacker)) return;
        reflecting = true;
        try {
            Cast.spellHit(player, "thornwood", attacker, player.damageSources().indirectMagic(player, player), 4);
            poison(player, attacker);
        } finally {
            reflecting = false;
        }
    }

    private static void poison(ServerPlayer player, LivingEntity target) {
        if (player.getRandom().nextFloat() < .30F) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 2), player);
        }
    }
}
