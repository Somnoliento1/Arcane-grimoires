package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.BlenderClip;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.PackType;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.metallurgy.Metallurgy;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.magic.BladeStorm;
import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.StoneHammer;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.client.vfx.ChannelHud;
import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.net.ChannelPacket;
import com.arcanegrimoires.net.UltimateChannel;
import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.magic.SurfMagic;
import com.arcanegrimoires.magic.WaterShell;
import com.arcanegrimoires.magic.ThornBeast;
import net.minecraft.client.gui.screens.Screen;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.arcanegrimoires.experimental.WyvernEntity;
import com.arcanegrimoires.client.vfx.SurfBoardRenderer;
import com.arcanegrimoires.ArcaneEntities;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;

public final class ArcaneClient implements ClientModInitializer {
    static ArcaneNetwork.State state;
    static int selected;
    private static ScreenFlash flash;
    private static LocalPlayer screenEffectsPlayer;
    private static int airborneTicks;
    private static boolean jumpWasDown, openedWelcome;
    private static WyvernEntity wyvernPressedMount;
    private static int wyvernPressedKeys;
    private static KeyMapping wyvernBite, wyvernBreath;
    private static ChannelKey channelKey;
    private static ManifestKey manifestKey;
    private static ShellKey shellKey;
    private record ShellKey(LocalPlayer player,int key,int scan,boolean mouse,boolean ally,int lane){}
    private record ManifestKey(LocalPlayer player,int key,int scan,boolean mouse,int start,boolean bound){}
    private record ChannelKey(String book, int slot, int key, int scan, boolean mouse) {}
    private record ScreenFlash(int start, int duration, int color) {}
    private static final String CATEGORY = "key.categories.arcane_grimoires";
    static KeyMapping manifest;
    static KeyMapping codex;
    static KeyMapping swap;
    static KeyMapping shadowStep;
    static KeyMapping secret;
    static KeyMapping toggleSet, spirit;
    static final KeyMapping[] SPELL_KEYS = new KeyMapping[com.arcanegrimoires.data.SpellSets.WIDTH];

    @Override
    public void onInitializeClient() {
        wyvernBite = key("key.arcane_grimoires.wyvern_bite", GLFW.GLFW_KEY_J);
        wyvernBreath = key("key.arcane_grimoires.wyvern_breath", GLFW.GLFW_KEY_U);
        manifest = key("key.arcane_grimoires.manifest", GLFW.GLFW_KEY_G);
        codex = key("key.arcane_grimoires.codex", GLFW.GLFW_KEY_K);
        swap = key("key.arcane_grimoires.swap_grimoire", GLFW.GLFW_KEY_B);
        spirit = key("key.arcane_grimoires.spirit", GLFW.GLFW_KEY_M);
        toggleSet = key("key.arcane_grimoires.toggle_set", GLFW.GLFW_KEY_H);
        shadowStep = key("key.arcane_grimoires.shadow_step", GLFW.GLFW_KEY_N);
        secret = key("key.arcane_grimoires.secret", GLFW.GLFW_KEY_O);
        int[] defaults = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V};
        for (int i = 0; i < defaults.length; i++) {
            SPELL_KEYS[i] = key("key.arcane_grimoires.slot_" + i, defaults[i]);
        }
        ArcaneScene.register();
        com.arcanegrimoires.client.vfx.MageView.register();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return ArcaneGrimoires.id("blender_clips"); }
            @Override public void onResourceManagerReload(ResourceManager resources) { BlenderClip.forget(); }
        });
        MalakorRenderer.register();
        ExtractorView.register();
        com.arcanegrimoires.client.vfx.SpellPose.register();
        com.arcanegrimoires.client.vfx.BangFlipbook.register();
        WyvernArmorRenderer.registerIcons();
        DungeonArmorRenderer.register();
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(com.arcanegrimoires.dungeon.Dungeons.PORTAL, net.minecraft.client.renderer.RenderType.translucent());
        com.arcanegrimoires.metallurgy.WyvernArmor.setTooltipPlayer(() -> net.minecraft.client.Minecraft.getInstance().player);
        net.minecraft.client.gui.screens.MenuScreens.register(Metallurgy.MENU, IndustrialFurnaceScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(com.arcanegrimoires.metallurgy.Draconic.MENU, CrucibleScreen::new);
        ColorProviderRegistry.ITEM.register((stack, layer) -> 0xFFABC1D4, Metallurgy.STEEL, Metallurgy.STRIP);
        ColorProviderRegistry.ITEM.register((stack, layer) -> 0xFF98ABD1, Metallurgy.COKE);
        ColorProviderRegistry.ITEM.register((stack, layer) -> 0xFFFFC278, Metallurgy.WAXED);
        Metallurgy.ARMOR.forEach(piece -> ColorProviderRegistry.ITEM.register(
                (stack, layer) -> layer == 0 ? 0xFFAA6936 : -1, piece));
        net.minecraft.client.gui.screens.MenuScreens.register(com.arcanegrimoires.storage.DimensionalStorageMenu.TYPE,DimensionalStorageScreen::new);

        com.arcanegrimoires.client.vfx.ProceduralPlayerPose.trackRituals();
        EntityRendererRegistry.register(ArcaneEntities.SPIRIT, BoundSpiritRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.RITUAL, GrimoireRitualRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.SHADOW, ShadowEchoRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.SABER, SaberRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.SKELETON_GLADIATOR, SkeletonGladiatorRenderer::gladiator);
        EntityRendererRegistry.register(ArcaneEntities.GLADIATOR_CHAMPION, SkeletonGladiatorRenderer::champion);
        EntityRendererRegistry.register(ArcaneEntities.GLADIATOR_NET, GladiatorNetRenderer::new);
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(com.arcanegrimoires.coliseum.Coliseum.ALTAR, net.minecraft.client.renderer.RenderType.cutout());
        EntityRendererRegistry.register(ArcaneEntities.COLOSSUS, ColossusRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.COLOSSUS_PART, net.minecraft.client.renderer.entity.NoopRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.COLOSSUS_BOULDER, ColossusRenderer.Boulder::new);
        ClientTickEvents.END_CLIENT_TICK.register(ColossusCinematic::tick);
        HudRenderCallback.EVENT.register((graphics, timer) -> ColossusCinematic.bars(graphics));
        ClientTickEvents.END_CLIENT_TICK.register(SaberCinematic::tick);
        HudRenderCallback.EVENT.register((graphics, timer) -> SaberCinematic.overlay(graphics, timer.getGameTimeDeltaPartialTick(true)));
        EntityRendererRegistry.register(ArcaneEntities.GNOME_ENGINEER, GnomeEngineerRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.POCKET_TURRET, PocketTurretRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.GRAPPLE_HOOK, GrappleHookRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.GEAR_GRENADE, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.HORNED_YETI, HornedYetiRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.GRIMOIRE_MIMIC, GrimoireMimicRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.GOBLIN, GoblinRenderer::guard);
        EntityRendererRegistry.register(ArcaneEntities.GOBLIN_SHAMAN, GoblinRenderer::shaman);
        EntityRendererRegistry.register(ArcaneEntities.CORRUPTED_MAGE, ElementalMageRenderer::tide);
        EntityRendererRegistry.register(ArcaneEntities.ASH_MAGE, ElementalMageRenderer::ash);
        EntityRendererRegistry.register(ArcaneEntities.STONE_MAGE, ElementalMageRenderer::stone);
        EntityRendererRegistry.register(ArcaneEntities.THUNDER_MAGE, ElementalMageRenderer::thunder);
        EntityRendererRegistry.register(ArcaneEntities.GALE_MAGE, ElementalMageRenderer::gale);
        EntityRendererRegistry.register(ArcaneEntities.THORN_MAGE, ElementalMageRenderer::thorn);
        EntityRendererRegistry.register(ArcaneEntities.FROST_MAGE, ElementalMageRenderer::frost);
        EntityRendererRegistry.register(ArcaneEntities.SHADOW_MAGE, ElementalMageRenderer::shadow);
        EntityRendererRegistry.register(ArcaneEntities.STEEL_MAGE, ElementalMageRenderer::steel);
        EntityRendererRegistry.register(com.arcanegrimoires.experimental.WyvernContent.TYPE, WyvernRenderer::new);
        EntityRendererRegistry.register(com.arcanegrimoires.experimental.WyvernContent.EGG, WyvernEggRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.CARNIVOROUS_PLANT, CarnivorousPlantRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.SURF_BOARD, SurfBoardRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.TERRACOTTA_COLOSSUS, com.arcanegrimoires.client.vfx.TerracottaColossusRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.GUARDIAN, GuardianRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.RUPTURE_HERALD, HeraldRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.CORRUPTED_SCRIBE, ScribeRenderer::new);
        EntityRendererRegistry.register(ArcaneEntities.SCRIBE_ECHO, ScribeEchoRenderer::new);
        ArcaneEntities.BEASTS.forEach((beast, type) -> EntityRendererRegistry.register(type, context -> new BeastRenderer(context, beast)));
        EntityRendererRegistry.register(ArcaneEntities.DUEL_BOLT, net.minecraft.client.renderer.entity.NoopRenderer::new);   // DuelView draws them.
        ClientPlayNetworking.registerGlobalReceiver(ArcaneNetwork.State.ID, (packet, context) -> {
            if (state != null && (!state.first().isEmpty() || state.binding())
                    && packet.first().isEmpty() && !packet.binding()) {
                openedWelcome = false;
            }
            state = packet;
            if ((packet.binding() || !packet.first().isEmpty())
                    && context.client().screen instanceof GrimoireSelectionScreen) {
                context.client().setScreen(null);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneNetwork.Flash.ID, (packet, context) -> {
            boolean alive = updateScreenEffectsPlayer(context.client());
            if (packet.ticks() <= 0) {
                clearScreenEffects();
            } else if (alive) {
                flash = new ScreenFlash(screenEffectsPlayer.tickCount, packet.ticks(), packet.color());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneNetwork.Cooldowns.ID,
                (packet, context) -> GrimoireHudOverlay.updateCooldowns(state, packet.ticks(),packet.oxygenPersonal(),packet.oxygenAlly(),packet.secretFirst(),packet.secretSecond()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientTickEvents.START_CLIENT_TICK.register(ArcaneClient::wyvernInput);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean alive = updateScreenEffectsPlayer(client);
            if(manifestKey!=null && (!alive || client.player!=manifestKey.player || client.screen!=null
                    || client.getOverlay()!=null || !client.isWindowActive() || !client.mouseHandler.isMouseGrabbed()
                    || !matches(manifest,manifestKey.key,manifestKey.scan,manifestKey.mouse))) {
                releaseManifest(client,false);
            }
            if(shellKey!=null&&(!alive||client.player!=shellKey.player||client.screen!=null||client.getOverlay()!=null
                    ||!client.isWindowActive()||!client.mouseHandler.isMouseGrabbed()||state==null||state.active()!=shellKey.lane
                    ||!WaterShell.isSpell(activeBook(),WaterShell.SLOT)
                    ||boundSpell(shellKey.key,shellKey.scan,shellKey.mouse) != WaterShell.SLOT)){
                releaseShell(client,false);
            }
            if (channelKey != null && (client.player == null || client.screen != null || client.getOverlay() != null
                    || !alive || !client.isWindowActive() || !client.mouseHandler.isMouseGrabbed() || boundSpell(channelKey.key, channelKey.scan, channelKey.mouse) != channelKey.slot || !hasChannelBinding(channelKey.slot) || !channelKey.book.equals(activeBook().id))) {
                releaseChannel(client, false);
            }
            if (alive && client.player.getVehicle() instanceof SurfBoardEntity board)
                board.setLocalBoost(client.screen==null && client.options.keySprint.isDown());
            if (alive && ArcaneScene.surfing(client.player) && client.player.tickCount%3==0) {
                int flags = (client.options.keyLeft.isDown()?4:0)|(client.options.keyRight.isDown()?8:0);
                send(ArcaneNetwork.SURF_INPUT,flags);
            }
            if (!alive || state == null) {
                return;
            }
            if (!openedWelcome && client.screen == null && !state.binding() && state.first().isEmpty()) {
                openedWelcome = true;
                client.setScreen(new GrimoireSelectionScreen());
            }
            while (manifest.consumeClick()) { /* Raw press/release owns G; never toggle on a repeat. */ }
            while (codex.consumeClick()) {
                if (!state.binding() && client.screen == null) {
                    client.setScreen(state.first().isEmpty() ? new GrimoireSelectionScreen() : new GrimoireBookScreen());
                }
            }
            while (spirit.consumeClick()) { if (client.screen == null) send(ArcaneNetwork.SPIRIT, 0); }
            while (toggleSet.consumeClick()) { if (client.screen == null) send(ArcaneNetwork.TOGGLE_SET, 0); }
            for (int i = 0; i < SPELL_KEYS.length; i++) {
                while (SPELL_KEYS[i].consumeClick()) {
                    int slot = state.sets().technique(i);
                    if (slot < 0) continue;
                    var book = activeBook();
                    if (client.screen == null && book != null && !holdSpell(book, slot) && !WaterShell.isSpell(book,slot)) {
                        sendSpell(client, slot);
                    }
                }
            }
            while (swap.consumeClick()) { if (client.screen == null) { send(ArcaneNetwork.SWAP, 0); } }
            boolean jumping = client.options.keyJump.isDown();
            if (jumping && client.screen==null && utilityActive("sovereign_gravity") && !client.player.onGround()
                    && !client.player.isInWater() && !client.player.isPassenger() && !client.player.isFallFlying()
                    && !client.player.getAbilities().flying && client.player.getDeltaMovement().y < -.09) {
                var v=client.player.getDeltaMovement();
                client.player.setDeltaMovement(v.x, Math.max(-.15,v.y*.45),v.z);
            }
            airborneTicks = client.player.onGround() ? 0 : Math.min(3, airborneTicks + 1);
            boolean ridingWyvern = client.player.getVehicle() instanceof WyvernEntity;
            if (!ridingWyvern && !ThornBeast.active(client.player) && jumping && !jumpWasDown && airborneTicks >= 3 && activeBook() != null
                    && activeBook().id.equals("cutting_gale")) {
                send(ArcaneNetwork.JUMP, 0);
            }
            if (jumping && !jumpWasDown && channelKey!=null && channelKey.slot==1 && "thornwood".equals(channelKey.book))
                send(ArcaneNetwork.VINE_RELEASE,1);
            jumpWasDown = jumping;
            while (shadowStep.consumeClick()) {
                if (client.screen == null && (state.movementFlags() & 4) != 0) { send(ArcaneNetwork.SHADOW_STEP, 0); }
            }
            while (secret.consumeClick()) { if (client.screen == null && knowsSecret()) { send(ArcaneNetwork.SECRET, 0); } }
            if (client.screen == null && !ridingWyvern) {
                movementInput(client);
            }
        });
        HudRenderCallback.EVENT.register((graphics, timer) -> { if (!ColossusCinematic.active() && !SaberCinematic.active()) renderHud(graphics, timer.getGameTimeDeltaPartialTick(true)); });
        ChannelHud.register();
    }

    private static void wyvernInput(Minecraft client) {
        WyvernFlightView.tick(client);
        if (client.player != null && client.player.isAlive() && client.player.getVehicle() instanceof WyvernEntity wyvern) {
            int controls = 0;
            if (client.screen == null && client.getOverlay() == null && client.isWindowActive() && client.mouseHandler.isMouseGrabbed()) {
                var keys = client.options;
                controls = (keys.keyUp.isDown() ? WyvernEntity.RIDE_FORWARD : 0)
                        | (keys.keyDown.isDown() ? WyvernEntity.RIDE_BACK : 0)
                        | (keys.keyLeft.isDown() ? WyvernEntity.RIDE_LEFT : 0)
                        | (keys.keyRight.isDown() ? WyvernEntity.RIDE_RIGHT : 0)
                        | (keys.keySprint.isDown() ? WyvernEntity.RIDE_BOOST : 0)
                        | (keys.keyJump.isDown() ? WyvernEntity.RIDE_JUMP : 0);
                if (wyvernPressedMount == wyvern) controls |= wyvernPressedKeys;
            }
            // Feed held keys before the vehicle's next simulation tick.
            wyvern.setRideControls(client.player, controls);
            send(ArcaneNetwork.WYVERN_INPUT, controls);
        }
        wyvernPressedMount = null;
        wyvernPressedKeys = 0;
    }

    private static void movementInput(Minecraft client) {
        var keys = client.options;
        int tick = client.player.tickCount;
        if ((state.movementFlags() & 1) != 0 && keys.keyUp.isDown() && tick % 5 == 0) {
            send(ArcaneNetwork.TRAVERSE, 0);
        }
        if ((state.movementFlags() & 2) != 0 && tick % 4 == 0) {
            int keysDown = (keys.keyUp.isDown() ? 1 : 0) | (keys.keyDown.isDown() ? 2 : 0)
                    | (keys.keyLeft.isDown() ? 4 : 0) | (keys.keyRight.isDown() ? 8 : 0)
                    | (keys.keyJump.isDown() ? 16 : 0) | (keys.keyShift.isDown() ? 32 : 0);
            if (keysDown != 0) { send(ArcaneNetwork.SURFACE, keysDown); }
        }
    }

    private static void reset() {
        state = null;
        selected = 0;
        flash = null;
        screenEffectsPlayer = null;
        openedWelcome = false;
        jumpWasDown = false;
        wyvernPressedMount = null;
        wyvernPressedKeys = 0;
        channelKey = null;
        manifestKey = null;
        shellKey=null;
        airborneTicks = 0;
        GrimoireHudOverlay.clearCooldowns();
        ArcaneScene.clear();
    }

    private static boolean updateScreenEffectsPlayer(Minecraft client) {
        var player = client.player;
        if (screenEffectsPlayer != player) {
            clearScreenEffects();
            screenEffectsPlayer = player;
        }
        if (player == null || !player.isAlive() || client.screen instanceof DeathScreen) {
            clearScreenEffects();
            return false;
        }
        return true;
    }

    private static void clearScreenEffects() {
        flash = null;
        if (screenEffectsPlayer != null) { ArcaneScene.clearPlayerScreenEffects(screenEffectsPlayer.getId()); }
    }

    private static KeyMapping key(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY));
    }

    private static int boundSpell(int key, int scan, boolean mouse) {
        if (state != null) {
            for (int i = 0; i < SPELL_KEYS.length; i++) {
                if (matches(SPELL_KEYS[i], key, scan, mouse)) return state.sets().technique(i);
            }
        }
        return -1;
    }

    private static boolean utilityActive(String book) {
        return state!=null && !state.binding() && state.affinity()>=com.arcanegrimoires.data.SpiritBond.UTILITY && state.utilityEnabled()
                && activeBook()!=null && book.equals(activeBook().id);
    }

    public static boolean useUtility(Minecraft client) {
        var p=client.player;
        if (p==null || !p.isShiftKeyDown() || p.isSpectator() || p.isUsingItem() || client.screen!=null) return false;
        var held=p.getMainHandItem();
        boolean chest=utilityActive("stellar_void") && (com.arcanegrimoires.magic.BookUtility.bookInHand(held)
                || com.arcanegrimoires.magic.BookUtility.bookInHand(p.getOffhandItem())
                || held.isEmpty() && ArcaneScene.manifested(p) && !ArcaneScene.grimoireStored(p,activeBook()));
        boolean cook=utilityActive("ash_flame") && client.hitResult!=null
                && client.hitResult.getType()==net.minecraft.world.phys.HitResult.Type.MISS
                && !com.arcanegrimoires.magic.BookUtility.smelt(p.level(),held).isEmpty();
        if (!chest && !cook) return false;
        send(ArcaneNetwork.UTILITY_USE,state.active());
        return true;
    }

    static void send(int action, int slot) {
        if (ClientPlayNetworking.canSend(ArcaneNetwork.Action.ID)) {
            if (action == ArcaneNetwork.CAST && slot == ChannelTrial.SLOT && ChannelHud.enabled()
                    && ClientPlayNetworking.canSend(ChannelPacket.ID)) action = UltimateChannel.REQUEST;
            ClientPlayNetworking.send(new ArcaneNetwork.Action(action, slot));
        }
    }

    private static void sendSpell(Minecraft client, int slot) {
        var book = activeBook();
        if (com.arcanegrimoires.magic.WindBarrage.isSpell(book,slot)) {
            send(ArcaneNetwork.WIND_VOLLEY, client.options.keyShift.isDown() ? 1 : 0);
            return;
        }
        boolean synchrony = slot == TimeSpells.REWIND_SLOT && book != null && "eternal_clock".equals(book.id)
                && client.player != null && (client.player.isShiftKeyDown() || client.options.keyShift.isDown());
        send(synchrony ? ArcaneNetwork.SYNC_REWIND : ArcaneNetwork.CAST, slot);
    }

    public static boolean binding() { return state != null && state.binding(); }

    public static AbstractGrimoire activeBook() {
        return state == null ? null : Grimoires.get(state.active() == 1 ? state.second() : state.first());
    }

    static boolean knowsSecret() {
        return state != null && state.secret() && !state.binding() && activeBook() != null;
    }

    public static boolean tryCombatBinding(Minecraft client, int key, int scan, int action, boolean mouse) {
        if(action==GLFW.GLFW_RELEASE&&shellKey!=null&&shellKey.key==key&&shellKey.scan==scan&&shellKey.mouse==mouse){
            releaseShell(client,true);return true;
        }
        if(action==GLFW.GLFW_RELEASE && manifestKey!=null && manifestKey.key==key
                && manifestKey.scan==scan && manifestKey.mouse==mouse) {
            releaseManifest(client,true);
            return true;
        }
        if (action == GLFW.GLFW_RELEASE && channelKey != null && channelKey.key == key
                && channelKey.scan == scan && channelKey.mouse == mouse) {
            releaseChannel(client, true);
            return false;
        }
        if (action == GLFW.GLFW_PRESS && client.player != null && client.player.getVehicle() instanceof WyvernEntity wyvern
                && client.screen == null && client.getOverlay() == null && client.mouseHandler.isMouseGrabbed()) {
            var keys = client.options;
            boolean bite = matches(wyvernBite, key, scan, mouse);
            if (bite || matches(wyvernBreath, key, scan, mouse)) {
                send(ArcaneNetwork.WYVERN_ATTACK, bite ? 0 : 1);
                return true;
            }
            int pressed = (matches(keys.keyUp, key, scan, mouse) ? WyvernEntity.RIDE_FORWARD : 0)
                    | (matches(keys.keyDown, key, scan, mouse) ? WyvernEntity.RIDE_BACK : 0)
                    | (matches(keys.keyLeft, key, scan, mouse) ? WyvernEntity.RIDE_LEFT : 0)
                    | (matches(keys.keyRight, key, scan, mouse) ? WyvernEntity.RIDE_RIGHT : 0)
                    | (matches(keys.keySprint, key, scan, mouse) ? WyvernEntity.RIDE_BOOST : 0)
                    | (matches(keys.keyJump, key, scan, mouse) ? WyvernEntity.RIDE_JUMP : 0);
            if (pressed != 0) {
                // Preserve taps that occur entirely between two client ticks.
                if (wyvernPressedMount != wyvern) wyvernPressedKeys = 0;
                wyvernPressedMount = wyvern;
                wyvernPressedKeys |= pressed;
                return false;
            }
        }
        if (action == GLFW.GLFW_RELEASE || client.screen != null || client.getOverlay() != null || client.player == null
                || state == null || state.binding() || !client.mouseHandler.isMouseGrabbed()) { return false; }
        boolean pressed = action == GLFW.GLFW_PRESS;
        // Check the state at the actual key edge, before vanilla can turn a ground jump into an airborne one.
        if (pressed && matches(client.options.keyJump, key, scan, mouse) && ThornBeast.active(client.player)
                && !client.player.onGround() && !ThornBeast.interrupted(client.player)) {
            send(ArcaneNetwork.THORN_LEAP, ThornBeast.SLOT);
            return true;
        }
        if (matches(manifest, key, scan, mouse)) {
            if(pressed && manifestKey==null && client.player.isAlive()){
                boolean bound=activeBook()!=null;
                manifestKey=new ManifestKey(client.player,key,scan,mouse,client.player.tickCount,bound);
                if(bound)send(ArcaneNetwork.PRESS_MANIFEST,0);
            }
            return true;
        }
        if (matches(codex, key, scan, mouse)) {
            if (pressed) { client.setScreen(activeBook() == null ? new GrimoireSelectionScreen() : new GrimoireBookScreen()); }
            return true;
        }
        if (activeBook() != null && matches(spirit, key, scan, mouse)) {
            if (pressed) send(ArcaneNetwork.SPIRIT, 0);
            return true;
        }
        if (activeBook() != null && matches(toggleSet, key, scan, mouse)) {
            if (pressed) send(ArcaneNetwork.TOGGLE_SET, 0);
            return true;
        }
        if (!state.second().isEmpty() && matches(swap, key, scan, mouse)) {
            if (pressed) { send(ArcaneNetwork.SWAP, 0); }
            return true;
        }
        if ((state.movementFlags() & 4) != 0 && matches(shadowStep, key, scan, mouse)) {
            if (pressed) { send(ArcaneNetwork.SHADOW_STEP, 0); }
            return true;
        }
        if (knowsSecret() && matches(secret, key, scan, mouse)) {
            if (pressed) { send(ArcaneNetwork.SECRET, 0); }
            return true;
        }
        int slot = boundSpell(key, scan, mouse);
        var book = activeBook();
        if (slot < 0 || book == null) return false;
        if (!pressed) return true;
        if (holdSpell(book, slot)) {
            if (channelKey == null) {
                channelKey = new ChannelKey(book.id, slot, key, scan, mouse);
                send(SurfMagic.isSpell(book, slot) ? ArcaneNetwork.START_SURF : ArcaneNetwork.CAST, slot);
            }
        } else if (WaterShell.isSpell(book, slot)) {
            if (shellKey == null && client.player.isAlive()) {
                boolean ally = Screen.hasControlDown();
                shellKey = new ShellKey(client.player, key, scan, mouse, ally, state.active());
                send(ally ? ArcaneNetwork.ALLY_OXYGEN : ArcaneNetwork.PRESS_SHELL, slot);
            }
        } else {
            sendSpell(client, slot);
        }
        return true;
    }

    private static void releaseShell(Minecraft client,boolean released){
        var held=shellKey;shellKey=null;
        if(held==null||held.ally||client.player==null)return;
        send(released?ArcaneNetwork.RELEASE_SHELL:ArcaneNetwork.CANCEL_SHELL,WaterShell.SLOT);
    }

    private static void releaseManifest(Minecraft client,boolean released){
        var held=manifestKey;manifestKey=null;
        if(held==null||client.player==null)return;
        if(held.bound)send(released?ArcaneNetwork.RELEASE_MANIFEST:ArcaneNetwork.CANCEL_MANIFEST,0);
        else if(released&&client.screen==null&&client.player==held.player
                &&client.player.tickCount-held.start<10&&activeBook()==null)
            client.setScreen(new GrimoireSelectionScreen());
    }

    private static boolean hasChannelBinding(int slot) {
        var book = activeBook();
        return state != null && !state.binding() && book != null && holdSpell(book, slot);
    }

    private static boolean holdSpell(AbstractGrimoire book, int slot) {
        return (slot==1 && "thornwood".equals(book.id)) || MeteorShower.isSpell(book, slot) || Supernova.isSpell(book, slot) || SurfMagic.isSpell(book,slot)
                || BladeStorm.isSpell(book, slot) || StoneHammer.isSpell(book, slot);
    }

    private static void releaseChannel(Minecraft client, boolean released) {
        var held = channelKey;
        int slot = held.slot;
        channelKey = null;
        if (client.player == null) { return; }
        if (slot==1 && "thornwood".equals(held.book)) send(ArcaneNetwork.VINE_RELEASE, released ? 0 : 2);
        else if (slot==SurfMagic.SLOT) { send(released ? ArcaneNetwork.RELEASE_SURF : ArcaneNetwork.CANCEL_SURF,0); }
        else if (slot == StoneHammer.SLOT) { send(ArcaneNetwork.RELEASE_HAMMER, 0); }
        else if (BladeStorm.isSpell(Grimoires.get(held.book), slot)) {
            send(released ? ArcaneNetwork.RELEASE_BLADES : ArcaneNetwork.CANCEL_BLADES, 0);
        } else if (slot == MeteorShower.SLOT) {
            ArcaneScene.releaseMeteorGate(client.player);
            send(ArcaneNetwork.RELEASE_METEORS, 0);
        } else {
            send(released ? ArcaneNetwork.RELEASE_SUPERNOVA : ArcaneNetwork.CANCEL_SUPERNOVA, 0);
        }
    }

    private static boolean matches(KeyMapping binding, int key, int scan, boolean mouse) {
        return binding != null && !binding.isUnbound() && (mouse ? binding.matchesMouse(key) : binding.matches(key, scan));
    }

    private static void renderHud(GuiGraphics graphics, float partial) {
        Minecraft client = Minecraft.getInstance();
        if (!updateScreenEffectsPlayer(client) || client.options.hideGui) {
            return;
        }
        if (flash != null) {
            int age = client.player.tickCount - flash.start;
            if (age < 0 || age >= flash.duration) {
                flash = null;
            } else {
                int alpha = (int) (188 * (1 - age / (float) flash.duration * 0.65F));
                graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | flash.color);
            }
        }
        if (client.screen == null) {
            WyvernFlightView.wind(graphics, client, partial);
            ArcaneScene.screen(graphics, client.player, partial);
            GrimoireHudOverlay.render(graphics, client);
        }
    }
}













