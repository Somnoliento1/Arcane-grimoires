package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.data.SpellSets;
import com.arcanegrimoires.magic.BladeStorm;
import com.arcanegrimoires.magic.Cast;
import com.arcanegrimoires.magic.ForbiddenForms;
import com.arcanegrimoires.magic.InfiniteForge;
import com.arcanegrimoires.magic.MagicRuntime;
import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.RealityRift;
import com.arcanegrimoires.magic.StoneHammer;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.magic.SurfMagic;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.SpatialSpells;
import com.arcanegrimoires.magic.GravitySpells;
import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.magic.TwinBlades;
import com.arcanegrimoires.magic.WaterShell;
import com.arcanegrimoires.magic.WindBarrage;
import com.arcanegrimoires.page.ForbiddenPage;
import com.arcanegrimoires.page.ForbiddenPages;
import com.arcanegrimoires.page.PageLedger;
import com.arcanegrimoires.ritual.Rituals;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import com.arcanegrimoires.magic.SpiritAffinity;
import com.arcanegrimoires.data.SpiritBond;

public final class ArcaneNetwork {
    public static final int ACCEPT = 0, CAST = 1, SWAP = 2, JUMP = 3, TRAVERSE = 4, SURFACE = 5, SHADOW_STEP = 6,
            MANIFEST = 7, RELEASE_METEORS = 8, RELEASE_SUPERNOVA = 9, CANCEL_SUPERNOVA = 10, START_SURF = 11, RELEASE_SURF = 12, CANCEL_SURF = 13, SURF_INPUT = 14, PRESS_MANIFEST = 15, RELEASE_MANIFEST = 16, CANCEL_MANIFEST = 17;
    public static final int SYNC_REWIND = 18, PRESS_SHELL=19, RELEASE_SHELL=20, CANCEL_SHELL=21, ALLY_OXYGEN=22;
    public static final int THORN_LASH = 23, WYVERN_INPUT = 24, WYVERN_ATTACK = 25,
            RELEASE_BLADES = 26, CANCEL_BLADES = 27, TWIN_SWING = 28, THORN_LEAP = 29, VINE_RELEASE = 30, WIND_VOLLEY = 31, ICE_PILLAR = 32, SECRET = 36, PAGE = 37, RELEASE_HAMMER = 38, SPIRIT = 39, UTILITY_TOGGLE = 40, UTILITY_USE = 41;

    public static final int TOGGLE_SET = 34, ASSIGN_SLOT = 35;

    private ArcaneNetwork() {}

    public record Action(int action, int slot) implements CustomPacketPayload {
        public static final Type<Action> ID = new Type<>(ArcaneGrimoires.id("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC =
                StreamCodec.of((buf, value) -> {
                    buf.writeByte(value.action);
                    buf.writeByte(value.slot);
                }, buf -> new Action(buf.readUnsignedByte(), buf.readUnsignedByte()));
        @Override public Type<Action> type() { return ID; }
    }

    public record State(String first, String second, int active, int level, int xp, int mana, int manaMax,
                        boolean binding, int movementFlags, int[] cooldowns, SpellSets sets, boolean secret, int charms,
                        PageLedger.Stage page, int feats, boolean duelWon, SpiritBond.Nature nature, int affinityHundredths, boolean utilityEnabled, boolean secretPage, int fullness, int mood) implements CustomPacketPayload {
        public int affinity() { return affinityHundredths/100; }
        public static final Type<State> ID = new Type<>(ArcaneGrimoires.id("state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeUtf(value.first, 40);
            buf.writeUtf(value.second, 40);
            buf.writeByte(value.active);
            buf.writeVarInt(value.level);
            buf.writeVarInt(value.xp);
            buf.writeVarInt(value.mana);
            buf.writeVarInt(value.manaMax);
            buf.writeBoolean(value.binding);
            buf.writeByte(value.movementFlags);
            buf.writeLong(value.sets.packed());
            for (int cooldown : value.cooldowns) {
                buf.writeVarInt(cooldown);
            }
            buf.writeBoolean(value.secret);
            buf.writeVarInt(value.charms);
            buf.writeEnum(value.page);
            buf.writeVarInt(value.feats);
            buf.writeBoolean(value.duelWon);
            buf.writeEnum(value.nature);
            buf.writeShort(value.affinityHundredths);
            buf.writeBoolean(value.utilityEnabled);
            buf.writeBoolean(value.secretPage);
            buf.writeByte(value.fullness);
            buf.writeByte(value.mood);
        }, buf -> {
            String first = buf.readUtf(40), second = buf.readUtf(40);
            int active = buf.readUnsignedByte(), level = buf.readVarInt(), xp = buf.readVarInt();
            int mana = buf.readVarInt(), manaMax = buf.readVarInt();
            boolean binding = buf.readBoolean();
            int movementFlags = buf.readUnsignedByte();
            var sets = new SpellSets(buf.readLong());
            int[] cooldowns = new int[8];
            for (int i = 0; i < cooldowns.length; i++) {
                cooldowns[i] = buf.readVarInt();
            }
            return new State(first, second, active, level, xp, mana, manaMax, binding, movementFlags, cooldowns, sets, buf.readBoolean(), buf.readVarInt(),
                    buf.readEnum(PageLedger.Stage.class), buf.readVarInt(), buf.readBoolean(), buf.readEnum(SpiritBond.Nature.class), buf.readUnsignedShort(), buf.readBoolean(), buf.readBoolean(), buf.readUnsignedByte(), buf.readUnsignedByte());
        });
        @Override public Type<State> type() { return ID; }
    }

    public record Flash(int ticks, int color) implements CustomPacketPayload {
        public static final Type<Flash> ID = new Type<>(ArcaneGrimoires.id("flash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Flash> CODEC =
                StreamCodec.of((buf, value) -> { buf.writeVarInt(value.ticks); buf.writeInt(value.color); },
                        buf -> new Flash(buf.readVarInt(), buf.readInt()));
        @Override public Type<Flash> type() { return ID; }
    }

    public record Cooldowns(int[] ticks,int oxygenPersonal,int oxygenAlly,int secretFirst,int secretSecond) implements CustomPacketPayload {
        public static final Type<Cooldowns> ID = new Type<>(ArcaneGrimoires.id("cooldowns"));
        private static final int SLOTS = Spell.REQUIRED_LEVELS.length * 2;
        public static final StreamCodec<RegistryFriendlyByteBuf, Cooldowns> CODEC = StreamCodec.of((buf, value) -> {
            for (int ticks : value.ticks) { buf.writeVarInt(ticks); }
            buf.writeVarInt(value.oxygenPersonal);buf.writeVarInt(value.oxygenAlly);buf.writeVarInt(value.secretFirst);buf.writeVarInt(value.secretSecond);
        }, buf -> {
            int[] ticks = new int[SLOTS];
            for (int i = 0; i < ticks.length; i++) { ticks[i] = buf.readVarInt(); }
            return new Cooldowns(ticks,buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt());
        });
        @Override public Type<Cooldowns> type() { return ID; }
    }

    public static void registerServer() {
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Flash.ID, Flash.CODEC);
        PayloadTypeRegistry.playS2C().register(Cooldowns.ID, Cooldowns.CODEC);
        ArcaneVisuals.register();
        UltimateChannel.register();
        com.arcanegrimoires.duel.ScribeClash.register();
        ServerPlayNetworking.registerGlobalReceiver(Action.ID,
                (payload, context) -> handle(context.player(), payload));
    }

    private static void handle(ServerPlayer player, Action action) {
        if (action.action == WYVERN_INPUT || action.action == WYVERN_ATTACK) {
            if (player.getVehicle() instanceof com.arcanegrimoires.experimental.WyvernEntity wyvern
                    && player.isAlive() && !player.isSpectator() && !player.isChangingDimension()) {
                if (action.action == WYVERN_INPUT) wyvern.setRideControls(player, action.slot);
                else if (action.slot == 0) wyvern.requestAttack(player, com.arcanegrimoires.experimental.WyvernRiding.Attack.BITE);
                else if (action.slot == 1) wyvern.requestAttack(player, com.arcanegrimoires.experimental.WyvernRiding.Attack.BREATH);
            }
            return;
        }
        if (action.action == VINE_RELEASE) { com.arcanegrimoires.magic.GrapplingVine.release(player, action.slot); return; }
        if (action.action == THORN_LEAP) { com.arcanegrimoires.magic.ThornBeast.leap(player); return; }
        if (action.action == THORN_LASH) { com.arcanegrimoires.magic.ThornBeast.lash(player); return; }
        // Reject stale or forged technique requests, but always allow releasing a held spell.
        int requested = switch (action.action) {
            case CAST, SYNC_REWIND -> action.slot;
            case UltimateChannel.REQUEST -> com.arcanegrimoires.magic.ChannelTrial.SLOT;
            case PRESS_SHELL, ALLY_OXYGEN -> WaterShell.SLOT;
            case START_SURF -> SurfMagic.SLOT;
            case WIND_VOLLEY -> WindBarrage.SLOT;
            default -> -1;
        };
        if (requested >= 0 && !GrimoireHolder.of(player).sets().equipped(requested)) return;
        if(action.action==PRESS_SHELL){WaterShell.press(player);return;}
        if(action.action==RELEASE_SHELL){WaterShell.release(player);return;}
        if(action.action==CANCEL_SHELL){WaterShell.cancelPress(player);return;}
        if(action.action==ALLY_OXYGEN){WaterShell.cancelPress(player);castOxygen(player,true);return;}
        if (action.action == PRESS_MANIFEST) { com.arcanegrimoires.storage.DimensionalAccess.press(player); return; }
        if (action.action == RELEASE_MANIFEST) { com.arcanegrimoires.storage.DimensionalAccess.release(player); return; }
        if (action.action == CANCEL_MANIFEST) { com.arcanegrimoires.storage.DimensionalAccess.cancel(player); return; }
        if (action.action == START_SURF) { SurfMagic.start(player); return; }
        if (action.action == RELEASE_SURF || action.action == CANCEL_SURF) {
            SurfMagic.release(player, action.action == RELEASE_SURF); return;
        }
        if (action.action == SURF_INPUT) { SurfMagic.input(player, action.slot); return; }
        if (action.action == RELEASE_METEORS) {
            MeteorShower.release(player);
            return;
        }
        if (action.action == RELEASE_BLADES || action.action == CANCEL_BLADES) {
            BladeStorm.release(player, action.action == RELEASE_BLADES);
            return;
        }
        if (action.action == RELEASE_HAMMER) { StoneHammer.release(player); return; }
        if (action.action == RELEASE_SUPERNOVA || action.action == CANCEL_SUPERNOVA) {
            Supernova.release(player, action.action == RELEASE_SUPERNOVA);
            return;
        }
        if (player.containerMenu instanceof com.arcanegrimoires.storage.DimensionalStorageMenu) return;
        if (!player.isAlive() || player.isSpectator() || player.isChangingDimension()) {
            return;
        }
        Progression data = GrimoireHolder.of(player);
        if (action.action == TOGGLE_SET || action.action == ASSIGN_SLOT) {
            if (!data.assigned() || data.binding || UltimateChannel.active(player)) return;
            var previous = data.sets();
            if (action.action == TOGGLE_SET) {
                data.setLayout(previous.toggle());
            } else {
                // One byte: bound book lane, global slot (0..7), technique (0..7).
                if ((action.slot >>> 6) != data.active) return;
                data.setLayout(previous.assign((action.slot >>> 3) & 7, action.slot & 7, data.level));
            }
            if (!previous.equals(data.sets())) send(player);
            return;
        }
        if (action.action == ACCEPT) {
            Rituals.accept(player);
            return;
        }
        if (action.action == SYNC_REWIND && action.slot == TimeSpells.REWIND_SLOT) {
            cast(player, action.slot, false, true);
            return;
        }
        if (!data.assigned() || data.binding || !SpellEffects.canAttack(player)) {
            return;
        }
        if (action.action == UTILITY_TOGGLE || action.action == UTILITY_USE) {
            if (action.slot != data.active) return;
            if (action.action == UTILITY_TOGGLE) {
                data.bond().toggleUtility();
                send(player);
            } else com.arcanegrimoires.magic.BookUtility.use(player);
            return;
        }
        if (action.action == SPIRIT) {
            com.arcanegrimoires.magic.BoundSpirit.toggle(player, data);
            return;
        }
        if (action.action == UltimateChannel.REQUEST) {
            cast(player, com.arcanegrimoires.magic.ChannelTrial.SLOT, false, false, false, true);
        } else if (action.action == ICE_PILLAR) {
            if (action.slot == 4 && "eternal_winter".equals(data.activeBook().id))
                com.arcanegrimoires.magic.FrostSculpture.pillar(player);
        } else if (action.action == TWIN_SWING) {
            TwinBlades.swing(player);
        } else if (action.action == SECRET) {
            castSecret(player);
        } else if (action.action == PAGE) {
            ForbiddenPages.toggle(player);
        } else if (action.action == MANIFEST) {
            data.toggleManifest();
            send(player);
        } else if (action.action == SWAP && data.dual() && !UltimateChannel.active(player)) {
            WaterShell.cancelPress(player);
            MeteorShower.release(player);
            Supernova.release(player, false);
            BladeStorm.stop(player);
            StoneHammer.release(player);
            com.arcanegrimoires.magic.LeviathanDeluge.cancelInvocation(player);
            SurfMagic.release(player, false);
            data.swapBook();
            send(player);
        } else if (action.action == WIND_VOLLEY && action.slot <= 1 && WindBarrage.isSpell(data.activeBook(),WindBarrage.SLOT)) {
            cast(player,WindBarrage.SLOT,false,false,action.slot==1);
        } else if (action.action == CAST && action.slot < 8 && action.slot >= 0) {
            // Explicit input mode avoids a quick Shift press/release racing the crouch packet.
            cast(player, action.slot, false, false);
        } else if (action.action == JUMP) {
            MagicRuntime.windJump(player);
        } else if (action.action == TRAVERSE) {
            SpatialSpells.tryPhase(player);
        } else if (action.action == SURFACE) {
            GravitySpells.surface(player, action.slot);
        } else if (action.action == SHADOW_STEP) {
            SpatialSpells.eclipseBlink(player);
        }
    }

    public static boolean cast(ServerPlayer player, int slot) { return cast(player,slot,false); }
    public static boolean cast(ServerPlayer player, int slot, boolean boardMode) {
        return cast(player, slot, boardMode, !boardMode && player.isShiftKeyDown() && slot == TimeSpells.REWIND_SLOT
                && GrimoireHolder.of(player).assigned() && "eternal_clock".equals(GrimoireHolder.of(player).activeBook().id));
    }
    private static boolean cast(ServerPlayer player, int slot, boolean boardMode, boolean synchrony) {
        return cast(player,slot,boardMode,synchrony,player.isShiftKeyDown());
    }

    private static boolean cast(ServerPlayer player, int slot, boolean boardMode, boolean synchrony, boolean plant) {
        return cast(player, slot, boardMode, synchrony, plant, false);
    }

    private static boolean cast(ServerPlayer player, int slot, boolean boardMode, boolean synchrony, boolean plant, boolean nodes) {
        if (UltimateChannel.active(player)) return false;
        Progression data = GrimoireHolder.of(player);
        if (player.containerMenu instanceof com.arcanegrimoires.storage.DimensionalStorageMenu || !player.isAlive() || player.isSpectator() || player.isChangingDimension() || !data.assigned()
                || data.binding || slot < 0 || slot >= Spell.REQUIRED_LEVELS.length) {
            return false;
        }
        if (!SpellEffects.canAttack(player)) {
            if (synchrony && "eternal_clock".equals(data.activeBook().id)) {
                tell(player, com.arcanegrimoires.magic.Chronostasis.invoking(player)
                        ? "message.arcane_grimoires.sync.wait"
                        : "message.arcane_grimoires.sync.unavailable");
            }
            return false;
        }
        if (com.arcanegrimoires.magic.SolarPillar.channeling(player)) {
            tell(player, "message.arcane_grimoires.solar.active");
            return false;
        }
        if (Supernova.charging(player) || com.arcanegrimoires.magic.LeviathanDeluge.invoking(player)) { return false; }
        var book = data.activeBook();
        if (!synchrony && !boardMode && slot == 2 && "thornwood".equals(book.id)
                && com.arcanegrimoires.magic.ThornBeast.active(player)) {
            tell(player, "message.arcane_grimoires.cocoon.transformed");
            return false;
        }
        if (!synchrony && !boardMode && slot == com.arcanegrimoires.magic.ThornBeast.SLOT && "thornwood".equals(book.id)
                && com.arcanegrimoires.magic.ThornBeast.active(player)) {
            return com.arcanegrimoires.magic.ThornBeast.lash(player);
        }
        // Repeating the key acts on the running ability, so it must not wait for the cooldown or the cast gate.
        if (!synchrony && !boardMode && slot == 6 && "cutting_gale".equals(book.id)
                && com.arcanegrimoires.magic.HurricaneLance.detonate(player)) return false;
        if (!synchrony && !boardMode && com.arcanegrimoires.magic.TectonicPrison.press(player, book, slot)) return false;
        if (!synchrony && !boardMode && "crimson_lightning".equals(book.id)
                && com.arcanegrimoires.magic.LightningSpells.press(player, slot)) return false;
        if (!synchrony && !boardMode && BladeStorm.isSpell(book, slot) && BladeStorm.active(player)) {
            BladeStorm.stop(player);
            return false;
        }
        if (!synchrony && !boardMode && com.arcanegrimoires.magic.EdenGarden.press(player, book, slot)) return false;
        if (!synchrony && !boardMode && InfiniteForge.isSpell(book, slot) && InfiniteForge.active(player)) {
            return InfiniteForge.pronounce(player);
        }
        if (!synchrony && !boardMode && InfiniteForge.isSpell(book, slot) && TwinBlades.active(player)) {
            return TwinBlades.press(player);
        }
        if (!synchrony && !boardMode && com.arcanegrimoires.magic.StoneOrbit.press(player, book, slot)) { return false; }
        if (synchrony) {
            if (boardMode || slot != TimeSpells.REWIND_SLOT || !"eternal_clock".equals(book.id)) return false;
            return castSynchrony(player, data);
        }
        if (Supernova.isSpell(book, slot) && MeteorShower.heldCooldown(player) >= 0) { return false; }
        if (boardMode && !SurfMagic.isSpell(book, slot)) return false;
        if (slot==1 && "thornwood".equals(book.id) && com.arcanegrimoires.magic.GrapplingVine.active(player)) return false;
        boolean volley = WindBarrage.isSpell(book,slot);
        if (volley && WindBarrage.heldCooldown(player) >= 0) return WindBarrage.repeat(player,book,plant);
        Spell spell = book.spells.get(slot);
        int mana = com.arcanegrimoires.mob.YetiMantle.manaCost(player, book, spell);
        int cooldown = data.active * 8 + slot;
        if (data.cooldowns[cooldown] != 0 || !MagicRuntime.beginCast(player)) {
            return false;
        }
        if (data.level < Spell.REQUIRED_LEVELS[slot]) {
            tell(player, "message.arcane_grimoires.level_required", Spell.REQUIRED_LEVELS[slot]);
        } else if (data.mana < mana) {
            data.bond().insufficient(); com.arcanegrimoires.magic.BoundSpirit.warn(player,"mana");
            tell(player, "message.arcane_grimoires.mana");
        } else {
            // Holding Shift for the wave or the volley picks another technique, which no page rewrites.
            var page = boardMode || volley && plant ? null : ForbiddenPages.wielded(player, book, slot);
            if (page != null && !ForbiddenPages.affordable(player, page)) {
                tell(player, "message.arcane_grimoires.page.life", page.title());
                return false;
            }
            if (nodes) {
                UltimateChannel.begin(player, cast -> execute(cast, slot, false, false, null));
                return false;
            }
            return execute(new Cast(player, book, slot), slot, boardMode, volley && plant, page);
        }
        return false;
    }

    private static boolean execute(Cast cast, int slot, boolean boardMode, boolean plantedVolley, ForbiddenPage page) {
        var player = cast.player;
        var book = cast.book;
        var data = GrimoireHolder.of(player);
        Spell spell = book.spells.get(slot);
        int mana = com.arcanegrimoires.mob.YetiMantle.manaCost(player, book, spell);
        int cooldown = data.active * 8 + slot;
        if (!SpiritAffinity.allow(player,mana)) return false;
        if (page != null) ForbiddenForms.cast(cast, page);
        else if (boardMode) SurfMagic.summon(cast);
        else if (plantedVolley) WindBarrage.start(cast,true);
        else spell.effect().accept(cast);
        if (cast.successful()) {
            data.mana = Math.max(0, data.mana - mana);
            data.cooldowns[cooldown] = data.cooldownBypass ? 0 : SpellEffects.cooldown(player, spell.cooldownSeconds() * 20);
            data.bond().cast(slot,data.level);
            if (slot == com.arcanegrimoires.magic.ChannelTrial.SLOT) com.arcanegrimoires.magic.BoundSpirit.warn(player,"ultimate");
            data.focusCast(book);
            ArcaneVisuals.cast(cast, slot);
            if (page != null) ForbiddenPages.pay(player, page, book.color);
            send(player);
            return true;
        }
        return false;
    }

    /** Alternate modes are deliberately not routed through the ordinary slot cooldown. */
    public static boolean castOxygen(ServerPlayer player,boolean ally){
        if(!WaterShell.validCaster(player))return false;
        var data=GrimoireHolder.of(player);
        if(data.level<Spell.REQUIRED_LEVELS[WaterShell.SLOT]){
            tell(player,"message.arcane_grimoires.shell.level");return false;
        }
        // Dismissing an existing personal bubble is free and works during its cooldown.
        if(!ally&&WaterShell.dismissPersonal(player))return true;
        var book=data.activeBook();
        var cast=new Cast(player,book,WaterShell.SLOT);
        ServerPlayer target=ally?WaterShell.aimedAlly(cast):player;
        if(target==null){tell(player,"message.arcane_grimoires.oxygen.range");return false;}
        if(WaterShell.oxygenActive(target)){tell(player,"message.arcane_grimoires.oxygen.active");return false;}
        int cooldown=ally?data.oxygenAllyCooldown:data.oxygenPersonalCooldown;
        if(cooldown>0){
            tell(player,ally ? "message.arcane_grimoires.oxygen.ally" : "message.arcane_grimoires.oxygen.self", String.format(java.util.Locale.ROOT,"%.1f",cooldown/20.0));
            return false;
        }
        var spell=book.spells.get(WaterShell.SLOT);
        int mana=com.arcanegrimoires.mob.YetiMantle.manaCost(player,book,spell);
        if(data.mana<mana){data.bond().insufficient(); com.arcanegrimoires.magic.BoundSpirit.warn(player,"mana");tell(player,"message.arcane_grimoires.mana");return false;}
        if(!MagicRuntime.beginCast(player))return false;
        if(!SpiritAffinity.allow(player,mana) || !WaterShell.oxygen(cast,target,ally))return false;
        data.mana=Math.max(0,data.mana-mana);
        int recharge=data.cooldownBypass?0:WaterShell.OXYGEN_COOLDOWN;
        if(ally)data.oxygenAllyCooldown=recharge;
        else data.oxygenPersonalCooldown=recharge;
        data.bond().cast(WaterShell.SLOT,data.level);
        data.focusCast(book);
        cast.focusVisual(target.getEyePosition());ArcaneVisuals.cast(cast,WaterShell.SLOT);
        send(player);
        return true;
    }

    /** The secret technique has no slot: it answers only to a bearer who learned the one of the active grimoire from its relic. */
    public static boolean castSecret(ServerPlayer player) {
        Progression data = GrimoireHolder.of(player);
        if (player.containerMenu instanceof com.arcanegrimoires.storage.DimensionalStorageMenu || !player.isAlive()
                || player.isSpectator() || player.isChangingDimension() || !data.assigned() || data.binding
                || !SpellEffects.canAttack(player) || UltimateChannel.active(player) || Supernova.charging(player)
                || com.arcanegrimoires.magic.SolarPillar.channeling(player)
                || com.arcanegrimoires.magic.LeviathanDeluge.invoking(player)) { return false; }
        var book = data.activeBook();
        var secret = com.arcanegrimoires.secret.Secret.of(book);
        if (!data.knows(secret)) { return false; }
        boolean rift = RealityRift.belongsTo(book);
        int waiting = data.secretCooldown(secret);
        if (waiting > 0) {
            tell(player, "message.arcane_grimoires.rift.cooldown", secret.title(),
                    String.format(java.util.Locale.ROOT, "%.1f", waiting / 20.0));
            return false;
        }
        int mana = SpiritBond.discount(data.bond().value(), com.arcanegrimoires.charm.Charm.cost(data.charms(), rift ? RealityRift.MANA : com.arcanegrimoires.secret.Secret.MANA));
        if (data.mana < mana) {
            data.bond().insufficient(); com.arcanegrimoires.magic.BoundSpirit.warn(player,"mana");
            tell(player, "message.arcane_grimoires.mana");
            return false;
        }
        if (rift && !RealityRift.ready(player) || !MagicRuntime.beginCast(player)) { return false; }
        if (!SpiritAffinity.allow(player,mana)) return false;
        com.arcanegrimoires.magic.SecretArts.cast(new Cast(player, book), secret);
        data.bond().cast(8,data.level);
        data.mana = Math.max(0, data.mana - mana);
        int recharge = data.cooldownBypass ? 0 : SpellEffects.cooldown(player, secret.cooldown());
        if (rift) { data.realityRiftCooldown = recharge; } else { data.secrets.recharge(secret, recharge); }
        data.focusCast(book);
        send(player);
        return true;
    }

    private static boolean castSynchrony(ServerPlayer player, Progression data) {
        int slot = TimeSpells.REWIND_SLOT;
        var book = data.activeBook();
        Spell spell = book.spells.get(slot);
        if (data.level < Spell.REQUIRED_LEVELS[slot]) {
            tell(player, "message.arcane_grimoires.sync.level", Spell.REQUIRED_LEVELS[slot]);
            return false;
        }
        if (data.synchronyCooldown > 0) {
            tell(player, "message.arcane_grimoires.sync.cooldown", String.format(java.util.Locale.ROOT, "%.1f", data.synchronyCooldown / 20.0));
            return false;
        }
        int mana = com.arcanegrimoires.mob.YetiMantle.manaCost(player, book, spell);
        if (data.mana < mana) {
            data.bond().insufficient(); com.arcanegrimoires.magic.BoundSpirit.warn(player,"mana");
            tell(player, "message.arcane_grimoires.sync.mana");
            return false;
        }
        Cast cast = new Cast(player, book, slot);
        if (!SpiritAffinity.allow(player,mana) || !TimeSpells.synchronize(cast)) return false;
        data.bond().cast(slot,data.level);
        // Only after all domain and target checks succeed: use its own fixed cooldown, not slot 1.
        data.mana = Math.max(0, data.mana - mana);
        data.synchronyCooldown = data.cooldownBypass ? 0 : SpiritBond.discount(data.bond().value(), TimeSpells.SYNCHRONY_COOLDOWN_TICKS);
        data.focusCast(book);
        tell(player, data.cooldownBypass ? "message.arcane_grimoires.sync.bypass" : "message.arcane_grimoires.sync.freed");
        send(player);
        return true;
    }

    public static void tick(ServerPlayer player) {
        com.arcanegrimoires.storage.DimensionalAccess.tick(player);
        SurfMagic.tick(player);
        PhoenixMantle.tick(player);
        Rituals.tick(player);
        Progression data = GrimoireHolder.of(player);
        SpiritAffinity.tick(player,data);
        com.arcanegrimoires.magic.BookUtility.tick(player,data);
        if (data.synchronyCooldown > 0) data.synchronyCooldown--;
        boolean oxygenChanged=data.oxygenPersonalCooldown>0||data.oxygenAllyCooldown>0||data.realityRiftCooldown>0||data.secrets.charging();
        boolean oxygenEnded=false;
        if(data.oxygenPersonalCooldown>0)oxygenEnded|=--data.oxygenPersonalCooldown==0;
        if(data.oxygenAllyCooldown>0)oxygenEnded|=--data.oxygenAllyCooldown==0;
        boolean landing = GravitySpells.land(player);
        if (data.realityRiftCooldown > 0) { oxygenEnded |= --data.realityRiftCooldown == 0; }
        oxygenEnded |= data.secrets.tick();
        if (data.flightLease && (SpellEffects.movementFlags(player) & 3) == 0) {
            SpellEffects.releaseFlight(player);
        }
        // The caster's client has to hold back the fall from the very first moment.
        if (landing) { send(player); }
        if (!data.assigned() || data.binding) {
            UltimateChannel.tick(player);
            WaterShell.cancelPress(player);return;
        }
        if (player.isAlive()) { SpellEffects.track(player); }
        int heldCooldown = MeteorShower.heldCooldown(player);
        int supernovaCooldown = Supernova.heldCooldown(player);
        int bladesCooldown = BladeStorm.heldCooldown(player);
        int forgeCooldown = TwinBlades.heldCooldown(player);
        int vineCooldown = com.arcanegrimoires.magic.GrapplingVine.heldCooldown(player);
        int volleyCooldown = WindBarrage.heldCooldown(player);
        boolean cooldownsChanged = false;
        boolean cooldownEnded = false;
        if (data.cooldownBypass && zeroCooldowns(data, heldCooldown, supernovaCooldown, bladesCooldown, forgeCooldown, vineCooldown, volleyCooldown)) {
            cooldownsChanged = cooldownEnded = true;
        }
        for (int i = 0; i < data.cooldowns.length; i++) {
            if (data.cooldowns[i] > 0 && i != heldCooldown && i != supernovaCooldown && i != bladesCooldown
                    && i != forgeCooldown && i != vineCooldown && i != volleyCooldown) {
                cooldownsChanged = true;
                cooldownEnded |= --data.cooldowns[i] == 0;
            }
        }
        if (player.tickCount % 10 == 0) {
            // Four half-second pulses restore a total of seven mana every two seconds.
            data.regenerate(player.tickCount % 40 == 0 ? 1 : 2);
            send(player);
        } else if ((cooldownsChanged||oxygenChanged) && (cooldownEnded||oxygenEnded|| player.tickCount % 2 == 0)) {
            sendCooldowns(player, data, heldCooldown, supernovaCooldown, bladesCooldown, forgeCooldown, vineCooldown, volleyCooldown);
        }
        WaterShell.tickInput(player);
        UltimateChannel.tick(player);
    }

    public static void send(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, State.ID)) {
            return;
        }
        Progression data = GrimoireHolder.of(player);
        String first = data.binding ? "" : data.first;
        String second = data.binding ? "" : data.second;
        int[] cooldowns = new int[8];
        System.arraycopy(data.cooldowns, data.active * 8, cooldowns, 0, cooldowns.length);
        int volley = WindBarrage.heldCooldown(player);
        if (volley == data.active*8+WindBarrage.SLOT) cooldowns[WindBarrage.SLOT] = 0;
        var page = ForbiddenPage.of(data.binding ? null : data.activeBook());
        var secret = com.arcanegrimoires.secret.Secret.of(data.binding ? null : data.activeBook());
        ServerPlayNetworking.send(player, new State(first, second, data.active, data.level, data.xp, data.mana,
                data.maxMana(), data.binding, SpellEffects.movementFlags(player), cooldowns, data.binding ? SpellSets.DEFAULT : data.sets(),
                secret != null && data.knows(secret), data.charms(), data.pages.stage(page), data.pages.feats(page),
                data.assigned() && data.duelsWon.contains(data.activeBook().id),
                data.assigned() ? data.bond().nature : SpiritBond.Nature.PROUD,
                data.assigned() ? data.bond().hundredths() : 1500, data.assigned() && data.bond().enabled(), data.secrets.read(secret),
                data.assigned() ? data.bond().care.fullness() : 100, data.assigned() ? data.bond().care.mood() : 100));
        sendCooldowns(player, data, MeteorShower.heldCooldown(player), Supernova.heldCooldown(player), BladeStorm.heldCooldown(player),
                TwinBlades.heldCooldown(player), com.arcanegrimoires.magic.GrapplingVine.heldCooldown(player), volley);
        ArcaneVisuals.sync(player);
    }

    /** Resets every recharge at once, except for abilities still being held. */
    public static void clearCooldowns(ServerPlayer player) {
        Progression data = GrimoireHolder.of(player);
        zeroCooldowns(data, MeteorShower.heldCooldown(player), Supernova.heldCooldown(player), BladeStorm.heldCooldown(player),
                TwinBlades.heldCooldown(player), com.arcanegrimoires.magic.GrapplingVine.heldCooldown(player), WindBarrage.heldCooldown(player));
        data.excaliburReadyAt = 0;
        player.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.get(ArcaneGrimoires.id("excalibur")));
        for (var guardian : com.arcanegrimoires.duel.Guardian.values()) { player.getCooldowns().removeCooldown(com.arcanegrimoires.duel.Duels.relic(guardian)); }
        player.getCooldowns().removeCooldown(com.arcanegrimoires.duel.HeraldCall.GLAIVE);
        for (var beast : com.arcanegrimoires.duel.Beast.values()) { player.getCooldowns().removeCooldown(com.arcanegrimoires.duel.BeastCall.fang(beast)); }
        send(player);
    }

    private static boolean zeroCooldowns(Progression data, int... held) {
        boolean any = data.synchronyCooldown > 0 || data.oxygenPersonalCooldown > 0 || data.oxygenAllyCooldown > 0
                || data.realityRiftCooldown > 0 || data.secrets.charging();
        data.secrets.clearCooldowns();
        data.synchronyCooldown = data.oxygenPersonalCooldown = data.oxygenAllyCooldown = data.realityRiftCooldown = 0;
        for (int i = 0; i < data.cooldowns.length; i++) {
            int slot = i;
            if (data.cooldowns[i] != 0 && java.util.Arrays.stream(held).noneMatch(kept -> kept == slot)) {
                data.cooldowns[i] = 0;
                any = true;
            }
        }
        return any;
    }

    private static void sendCooldowns(ServerPlayer player, Progression data, int... held) {
        if (!ServerPlayNetworking.canSend(player, Cooldowns.ID)) { return; }
        int[] ticks = data.binding ? new int[Cooldowns.SLOTS] : data.cooldowns.clone();
        for (int slot : held) { if (slot >= 0) { ticks[slot] = 0; } }
        ServerPlayNetworking.send(player, new Cooldowns(ticks,data.binding?0:data.oxygenPersonalCooldown,data.binding?0:data.oxygenAllyCooldown,
                data.binding ? 0 : data.secretCooldown(com.arcanegrimoires.secret.Secret.of(data.first)),
                data.binding ? 0 : data.secretCooldown(com.arcanegrimoires.secret.Secret.of(data.second))));
    }

    public static void tell(ServerPlayer player, String message, Object... args) {
        player.displayClientMessage(Component.translatable(message, args), true);
    }

    public static void flash(ServerPlayer player, int ticks, int color) {
        if (ServerPlayNetworking.canSend(player, Flash.ID)) {
            ServerPlayNetworking.send(player, new Flash(ticks, color));
        }
    }

    public static void resetScreenEffects(ServerPlayer player) {
        flash(player, 0, 0);
    }
}








