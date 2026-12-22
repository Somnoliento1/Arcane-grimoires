package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;

/** Each theme is painted against the same Blockbench UV layout, with a separate
 * emission mask rather than lighting the entire book at full brightness. */
public record GrimoireVisualTheme(String id,int leather,int metal,int paper,int emblem,int gem) {
    private static final Map<String,GrimoireVisualTheme> THEMES=Map.ofEntries(
            entry("ash_flame",0x211B1D,0xC79849,0xF3D59C,0xFF5500,0xFFAA00),
            entry("cutting_gale",0x284A40,0xB5D7AB,0xEAE6C6,0x70D5A4,0xD2FFCF),
            entry("primordial_stone",0x49362C,0xB68046,0xDEC49A,0xC89145,0xFFD27A),
            entry("abyssal_tides",0x152E48,0x74B9CC,0xDCE4D2,0x35B7D9,0xA1F4FF),
            entry("crimson_lightning",0x3D1C2A,0xD28D94,0xEBD2B9,0xE63659,0xFFBBC5),
            entry("thornwood",0x303C23,0xAF8D4F,0xDFD3A7,0x75AB3D,0xCFEA79),
            entry("eternal_winter",0x233B54,0xBEDCE7,0xE1EEF2,0x79C7F2,0xE6FFFF),
            entry("phantom_steel",0x292F3B,0xB8B9BD,0xE4D8BD,0x8FA8D5,0xFBE4A7),
            entry("shadow_eclipse",0x21182E,0x73618C,0xC6B8D2,0x833AB7,0xCD8DFF),
            entry("stellar_void",0x171D40,0x8298D0,0xD2D9F3,0x557DFF,0xA1DEFF),
            entry("eternal_clock",0x453B29,0xD3B46E,0xF0DBAA,0xCDA65A,0xFFF3C3),
            entry("sovereign_gravity",0x32243D,0xBB8DCC,0xDECFE6,0xA25AC9,0xF6B7FF));
    private static Map.Entry<String,GrimoireVisualTheme> entry(String id,int leather,int metal,int paper,int emblem,int gem) {
        return Map.entry(id,new GrimoireVisualTheme(id,leather,metal,paper,emblem,gem));
    }
    public static GrimoireVisualTheme of(AbstractGrimoire book) { return THEMES.getOrDefault(book.id,THEMES.get("ash_flame")); }
    public ResourceLocation texture() { return ResourceLocation.fromNamespaceAndPath("arcane_grimoires","textures/entity/grimoire/"+id+".png"); }
    public ResourceLocation glow() { return ResourceLocation.fromNamespaceAndPath("arcane_grimoires","textures/entity/grimoire/"+id+"_glow.png"); }
}
