package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

final class ThornBarkTextures {
    static final ResourceLocation ARMOR = ArcaneGrimoires.id("textures/entity/thorn_beast_armor.png");
    private static final ResourceLocation GEMS = ArcaneGrimoires.id("dynamic/thorn_beast_gems");
    // NativeImage packs channels as ABGR. These are the exact flat colors in the export.
    private static final int BARK_PIXEL = 0xFF33516B;
    private static final int GEM_LIGHT = 0xFF2EA900;
    private static final int GEM_DARK = 0xFF187B00;
    private static final Map<AbstractClientPlayer, Sample> SAMPLES = new WeakHashMap<>();
    private static final Map<Woods, ResourceLocation> TEXTURES = new HashMap<>();
    private static boolean gemsReady;

    private record Woods(ThornWoodSpecies primary, ThornWoodSpecies secondary) {}
    private record Sample(Woods woods, long expires) {}
    record Skin(ResourceLocation primary, ResourceLocation secondary, ResourceLocation torso) {}

    private ThornBarkTextures() {}

    static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() { return ArcaneGrimoires.id("thorn_beast_textures"); }

            @Override
            public void onResourceManagerReload(ResourceManager resources) {
                var manager = Minecraft.getInstance().getTextureManager();
                TEXTURES.values().stream().filter(id -> !id.equals(ARMOR)).forEach(manager::release);
                TEXTURES.clear();
                SAMPLES.clear();
                if (gemsReady) manager.release(GEMS);
                gemsReady = false;
            }
        });
    }

    static Skin texture(AbstractClientPlayer player) {
        long now = player.level().getGameTime();
        var sample = SAMPLES.get(player);
        if (sample == null || now >= sample.expires()) {
            var blend = ThornWoodSpecies.detectBlend(player.level(), player.position());
            sample = new Sample(new Woods(blend.primary().species(), blend.secondary().species()), now + 12);
            SAMPLES.put(player, sample);
        }
        var woods = sample.woods();
        var primary = TEXTURES.computeIfAbsent(new Woods(woods.primary(), woods.primary()), ThornBarkTextures::generate);
        if (woods.primary() == woods.secondary()) return new Skin(primary, primary, primary);
        var secondary = TEXTURES.computeIfAbsent(new Woods(woods.secondary(), woods.secondary()), ThornBarkTextures::generate);
        var torso = TEXTURES.computeIfAbsent(woods, ThornBarkTextures::generate);
        return new Skin(primary, secondary, torso);
    }

    static ResourceLocation gems() { return gemsReady ? GEMS : null; }

    private static ResourceLocation generate(Woods woods) {
        var client = Minecraft.getInstance();
        var file = ResourceLocation.withDefaultNamespace("textures/block/" + woods.primary().log() + ".png");
        var secondaryFile = ResourceLocation.withDefaultNamespace("textures/block/" + woods.secondary().log() + ".png");
        var id = ArcaneGrimoires.id("dynamic/thorn_beast/" + woods.primary().log()
                + (woods.primary() == woods.secondary() ? "" : "_" + woods.secondary().log()));
        var resources = client.getResourceManager();
        try (var armorSource = resources.open(ARMOR); var barkSource = resources.open(file);
             var secondarySource = resources.open(secondaryFile); NativeImage armor = NativeImage.read(armorSource);
             NativeImage bark = NativeImage.read(barkSource); NativeImage secondary = NativeImage.read(secondarySource)) {
            if (!gemsReady) {
                var gems = new NativeImage(armor.getWidth(), armor.getHeight(), false);
                for (int y = 0; y < armor.getHeight(); y++) {
                    for (int x = 0; x < armor.getWidth(); x++) {
                        int pixel = armor.getPixelRGBA(x, y);
                        gems.setPixelRGBA(x, y, pixel == GEM_LIGHT || pixel == GEM_DARK ? pixel : 0);
                    }
                }
                client.getTextureManager().register(GEMS, new DynamicTexture(gems));
                gemsReady = true;
            }
            var atlas = new NativeImage(armor.getWidth(), armor.getHeight(), false);
            for (int y = 0; y < armor.getHeight(); y++) {
                for (int x = 0; x < armor.getWidth(); x++) {
                    int pixel = armor.getPixelRGBA(x, y);
                    NativeImage wood = secondaryTorsoPixel(x, y) ? secondary : bark;
                    atlas.setPixelRGBA(x, y, pixel == BARK_PIXEL
                            ? wood.getPixelRGBA(x % wood.getWidth(), y % Math.min(wood.getWidth(), wood.getHeight()))
                            : pixel);
                }
            }
            client.getTextureManager().register(id, new DynamicTexture(atlas));
            return id;
        } catch (IOException error) {
            LoggerFactory.getLogger(ThornBarkTextures.class).warn("Could not load thorn beast bark {}", file, error);
            return ARMOR;
        }
    }

    /** UV islands of the positive-X torso supports/tails and alternating cross-braces. */
    private static boolean secondaryTorsoPixel(int x, int y) {
        return inside(x, y, 98, 0, 108, 13) // right of the central spine in model space
                || inside(x, y, 26, 14, 52, 27)
                || inside(x, y, 0, 63, 24, 75)
                || inside(x, y, 0, 0, 28, 14)
                || inside(x, y, 52, 24, 82, 31)
                || inside(x, y, 52, 38, 82, 45)
                || inside(x, y, 46, 83, 52, 87)
                || inside(x, y, 33, 76, 38, 81)
                || inside(x, y, 42, 76, 47, 81)
                || inside(x, y, 33, 81, 43, 83)
                || inside(x, y, 43, 81, 47, 83);
    }

    private static boolean inside(int x, int y, int left, int top, int right, int bottom) {
        return x >= left && x < right && y >= top && y < bottom;
    }
}
