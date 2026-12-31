package com.arcanegrimoires.data;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.charm.Charm;
import com.arcanegrimoires.magic.PhoenixMantle;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import java.util.Arrays;

public final class Progression {
    public static final int MAX_LEVEL = 100;
    public static final int MAX_MANA = 100;
    public String first = "";
    public String second = "";
    public int active;
    public int level = 1;
    public int xp;
    private record Rank(int level, int xp) {}
    private final java.util.Map<String, Rank> ranks = new java.util.HashMap<>();

    private final java.util.Map<String, SpiritBond> bonds = new java.util.HashMap<>();
    public SpiritBond bond(String id) { return bonds.computeIfAbsent(id, key -> SpiritBond.random()); }
    public SpiritBond bond() { return bond(activeBook().id); }
    public boolean fullBond(String id) {
        return assigned() && !binding && activeBook().id.equals(id) && bond().full();
    }

    private void rememberRank() {
        if (assigned()) ranks.put(activeBook().id, new Rank(level, xp));
    }

    public void swapBook() {
        if (!dual()) return;
        rememberRank();
        active = 1 - active;
        Rank rank = ranks.getOrDefault(activeBook().id, new Rank(1, 0));
        level = rank.level();
        xp = rank.xp();
    }
    public int mana = MAX_MANA;
    /** Mask of the rings and amulets worn, kept by {@link com.arcanegrimoires.charm.CharmSlots}. */
    private int charms;
    private float spareMana;
    public boolean binding;
    public boolean manifested;
    // Ephemeral, never copied to saved progression.
    public int spiritId, spiritCast;
    public boolean playmate;
    public net.minecraft.world.phys.Vec3 retreatOrigin;
    public double retreatDistance;
    /** Reserved for the Phantasmal Steel affinity progression. */
    public boolean phantomSteelMaxAffinity;
    /** 0 = both bound books; 1/2 = the last successfully cast book, not merely the selected HUD tab. */
    public int manifestFocus;
    public String lastAppearance = "";
    public int lastVisualFlags = -1;
    public boolean flightLease;
    /** Standing on the blocks of Vuelo Gravitacional. It is not saved. */
    public boolean lifted;
    public int phoenixTicks;
    public int phoenixStartedAt = -1;
    /** Separate from the sixteen ordinary spell slots, including personal rewind. */
    public int synchronyCooldown;
    public int oxygenPersonalCooldown, oxygenAllyCooldown;
    /** Learned once from its relic and kept through any later ritual. */
    public boolean realityRift;
    public int realityRiftCooldown;
    /** The forbidden pages of the bosses and the ninth techniques that came from them. */
    public final com.arcanegrimoires.secret.SecretLedger secrets = new com.arcanegrimoires.secret.SecretLedger();
    /** Whether the ninth technique of a grimoire has been learned, whatever taught it. */
    public boolean knows(com.arcanegrimoires.secret.Secret secret) {
        return secret == com.arcanegrimoires.secret.Secret.STELLAR_VOID ? realityRift : secrets.learned(secret);
    }
    public int secretCooldown(com.arcanegrimoires.secret.Secret secret) {
        return secret == null ? 0 : secret == com.arcanegrimoires.secret.Secret.STELLAR_VOID ? realityRiftCooldown : secrets.cooldown(secret);
    }
    public final com.arcanegrimoires.page.PageLedger pages = new com.arcanegrimoires.page.PageLedger();
    /** Grimoires whose guardian, or Saber, this bearer has defeated. */
    public final java.util.Set<String> duelsWon = new java.util.TreeSet<>();
    public long excaliburReadyAt;
    public boolean cooldownBypass;
    public final int[] cooldowns = new int[16];

    private final java.util.Map<String, SpellSets> sets = new java.util.HashMap<>();

    public SpellSets sets() {
        return sets.getOrDefault(active == 1 ? second : first, SpellSets.DEFAULT);
    }

    public void setLayout(SpellSets layout) {
        if (assigned() && !binding) sets.put(activeBook().id, layout);
    }

    public boolean assigned() { return !first.isEmpty(); }
    public boolean dual() { return !second.isEmpty(); }
    public AbstractGrimoire activeBook() { return Grimoires.get(active == 1 && dual() ? second : first); }

    public void toggleManifest() {
        manifested = !manifested;
        manifestFocus = 0;
    }

    public void focusCast(AbstractGrimoire book) {
        if (spiritId != 0 && book != null && book == activeBook()) spiritCast++;
        if (!manifested || !dual() || book == null) return;
        if (book.id.equals(first)) manifestFocus = 1;
        else if (book.id.equals(second)) manifestFocus = 2;
    }

    public boolean bookManifested(int lane) {
        return manifested && !binding && assigned() && (lane == 0 || lane == 1 && dual())
                && (manifestFocus == 0 || manifestFocus == lane + 1);
    }

    // Only the books drawn by the command start fresh, even on a repeat draw.
    public void reroll(Grimoires.Selection selection) {
        choose(selection);
        level = 1;
        xp = 0;
        ranks.put(first, new Rank(1, 0));
        bonds.put(first, SpiritBond.random());
        if (dual()) {
            ranks.put(second, new Rank(1, 0));
            bonds.put(second, SpiritBond.random());
        }
    }

    public void bind(Grimoires.Selection selection) {
        bonds.computeIfAbsent(selection.first().id, key -> SpiritBond.forBinding());
        if (selection.second()!=null)
            bonds.computeIfAbsent(selection.second().id, key -> SpiritBond.forBinding());
        choose(selection);
    }

    public void choose(Grimoires.Selection selection) {
        rememberRank();
        String previousFirst = first;
        String previousSecond = second;
        int[] previousCooldowns = cooldowns.clone();
        first = selection.first().id;
        second = selection.second() == null ? "" : selection.second().id;
        active = 0;
        // Progress follows book identity, never the occupied slot.
        bond(first);
        if (dual()) bond(second);
        Rank primary = ranks.computeIfAbsent(first, key -> new Rank(1, 0));
        level = primary.level();
        xp = primary.xp();
        if (dual()) ranks.putIfAbsent(second, new Rank(1, 0));
        Arrays.fill(cooldowns, 0);
        retainCooldowns(first, 0, previousFirst, previousSecond, previousCooldowns);
        if (dual()) { retainCooldowns(second, 8, previousFirst, previousSecond, previousCooldowns); }
        if(!"abyssal_tides".equals(first)&&!"abyssal_tides".equals(second))oxygenPersonalCooldown=oxygenAllyCooldown=0;
        binding = true;
        manifested = false;
        manifestFocus = 0;
    }

    private void retainCooldowns(String book, int offset, String previousFirst, String previousSecond, int[] previous) {
        if (book.equals(previousFirst)) {
            System.arraycopy(previous, 0, cooldowns, offset, 8);
        } else if (book.equals(previousSecond)) {
            System.arraycopy(previous, 8, cooldowns, offset, 8);
        }
    }

    public static int nextLevelXp(int level) {
        return 50 + level * 11;
    }

    public boolean train(String id, long gameTime) {
        if (binding || !assigned() || !(first.equals(id) || second.equals(id)) || !bond(id).train(gameTime)) return false;
        if (activeBook().id.equals(id)) {
            award(2);
        } else {
            // A delayed impact still belongs to the book that cast it.
            Rank rank = ranks.getOrDefault(id, new Rank(1, 0));
            int lv = rank.level(), progress = rank.xp() + 2;
            if (lv < MAX_LEVEL && progress >= nextLevelXp(lv)) {
                progress -= nextLevelXp(lv++);
                restoreMana(10);
            }
            ranks.put(id, new Rank(lv, lv == MAX_LEVEL ? 0 : progress));
        }
        return true;
    }

    public void award(int amount) {
        if (level == MAX_LEVEL || amount <= 0) {
            return;
        }
        xp += amount;
        while (level < MAX_LEVEL && xp >= nextLevelXp(level)) {
            xp -= nextLevelXp(level);
            level++;
            restoreMana(10);
        }
        if (level == MAX_LEVEL) {
            xp = 0;
        }
    }

    public void restoreMana(int amount) {
        mana += Mth.clamp(amount, 0, Math.max(0, maxMana() - mana));
    }

    public int charms() { return charms; }
    public int maxMana() { return Charm.maxMana(charms); }

    /** Taking off an amulet loses the mana that no longer fits. */
    public void wear(int mask) {
        charms = mask;
        mana = Math.min(mana, maxMana());
    }

    /** The natural pulse. Fractions wait for the next one. */
    public void regenerate(int amount) {
        spareMana += amount * Charm.regeneration(charms);
        int whole = (int) spareMana;
        spareMana -= whole;
        restoreMana(whole);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("grimoire_id_1", first);
        tag.putString("grimoire_id_2", second);
        tag.putBoolean("is_dual_wielder", dual());
        tag.putInt("active_grimoire", active);
        CompoundTag layouts = new CompoundTag();
        sets.forEach((id, layout) -> layouts.putLong(id, layout.packed()));
        tag.put("spell_sets", layouts);
        rememberRank();
        CompoundTag savedRanks = new CompoundTag();
        ranks.forEach((id, rank) -> savedRanks.putIntArray(id, new int[]{rank.level(), rank.xp()}));
        tag.put("book_ranks", savedRanks);
        CompoundTag savedBonds = new CompoundTag();
        bonds.forEach((id,bond) -> savedBonds.put(id,bond.save()));
        tag.put("spirit_bonds", savedBonds);
        tag.putInt("grimoire_level", level);
        tag.putInt("grimoire_xp", xp);
        tag.putInt("mana_current", mana);
        tag.putInt("mana_max", maxMana());
        tag.putBoolean("binding_pending", binding);
        tag.putBoolean("manifested", manifested);
        tag.putBoolean("phantom_steel_max_affinity", phantomSteelMaxAffinity);
        tag.putInt("manifest_focus", manifested && dual() ? manifestFocus : 0);
        tag.putBoolean("spell_flight", flightLease);
        tag.putInt("phoenix_ticks", phoenixTicks);
        tag.putIntArray("cooldowns", cooldowns);
        tag.putInt("synchrony_cooldown", synchronyCooldown);
        tag.putInt("oxygen_personal_cooldown", oxygenPersonalCooldown);
        tag.putInt("oxygen_ally_cooldown", oxygenAllyCooldown);
        tag.putBoolean("reality_rift", realityRift);
        tag.putInt("reality_rift_cooldown", realityRiftCooldown);
        tag.put("forbidden_pages", pages.save());
        tag.put("secrets", secrets.save());
        tag.putString("duels_won", String.join(",", duelsWon));
        tag.putLong("excalibur_ready_at", excaliburReadyAt);
        tag.putBoolean("cooldown_bypass", cooldownBypass);
        return tag;
    }

    public void load(CompoundTag tag) {
        sets.clear();
        CompoundTag layouts = tag.getCompound("spell_sets");
        for (var book : Grimoires.ALL) {
            if (layouts.contains(book.id, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC))
                sets.put(book.id, new SpellSets(layouts.getLong(book.id)));
        }
        String savedFirst = tag.getString("grimoire_id_1");
        String savedSecond = tag.getString("grimoire_id_2");
        first = Grimoires.get(savedFirst) != null ? savedFirst : "";
        second = assigned() && Grimoires.get(savedSecond) != null && !savedSecond.equals(first) ? savedSecond : "";
        active = dual() && tag.getInt("active_grimoire") == 1 ? 1 : 0;
        level = Mth.clamp(tag.getInt("grimoire_level"), 1, MAX_LEVEL);
        xp = level < MAX_LEVEL ? Mth.clamp(tag.getInt("grimoire_xp"), 0, nextLevelXp(level) - 1) : 0;
        ranks.clear();
        bonds.clear();
        var savedBonds = tag.getCompound("spirit_bonds");
        for (var book : Grimoires.ALL) {
            if (savedBonds.contains(book.id)) bonds.put(book.id,SpiritBond.load(savedBonds.getCompound(book.id)));
        }
        if (assigned()) bond(first);
        if (dual()) bond(second);
        CompoundTag savedRanks = tag.getCompound("book_ranks");
        for (var book : Grimoires.ALL) {
            int[] pair = savedRanks.getIntArray(book.id);
            if (pair.length != 2) continue;
            int lv = Mth.clamp(pair[0], 1, MAX_LEVEL);
            ranks.put(book.id, new Rank(lv, lv == MAX_LEVEL ? 0 : Mth.clamp(pair[1], 0, nextLevelXp(lv)-1)));
        }
        // Legacy saves shared both books' progress. Preserve earned unlocks on both.
        if (assigned()) ranks.putIfAbsent(first, new Rank(level, xp));
        if (dual()) ranks.putIfAbsent(second, new Rank(level, xp));
        int savedMax = Mth.clamp(tag.getInt("mana_max"), MAX_MANA, 397);
        int savedMana = tag.contains("mana_current") ? Mth.clamp(tag.getInt("mana_current"), 0, savedMax) : savedMax;
        mana = (savedMana * maxMana() + savedMax / 2) / savedMax;
        binding = assigned() && tag.getBoolean("binding_pending");
        manifested = assigned() && tag.getBoolean("manifested");
        duelsWon.clear();
        for (String book : tag.getString("duels_won").split(",")) { if (Grimoires.get(book) != null) { duelsWon.add(book); } }
        phantomSteelMaxAffinity = tag.getBoolean("phantom_steel_max_affinity");
        manifestFocus = manifested && dual() && !binding ? Mth.clamp(tag.getInt("manifest_focus"), 0, 2) : 0;
        flightLease = tag.getBoolean("spell_flight");
        phoenixTicks = Mth.clamp(tag.getInt("phoenix_ticks"), 0, PhoenixMantle.DURATION);
        synchronyCooldown = Mth.clamp(tag.getInt("synchrony_cooldown"), 0,
                com.arcanegrimoires.magic.TimeSpells.SYNCHRONY_COOLDOWN_TICKS);
        oxygenPersonalCooldown=Mth.clamp(tag.getInt("oxygen_personal_cooldown"),0,com.arcanegrimoires.magic.WaterShell.OXYGEN_COOLDOWN);
        oxygenAllyCooldown=Mth.clamp(tag.getInt("oxygen_ally_cooldown"),0,com.arcanegrimoires.magic.WaterShell.OXYGEN_COOLDOWN);
        realityRift = tag.getBoolean("reality_rift");
        realityRiftCooldown = Mth.clamp(tag.getInt("reality_rift_cooldown"), 0, com.arcanegrimoires.magic.RealityRift.COOLDOWN);
        pages.load(tag.getCompound("forbidden_pages"));
        secrets.load(tag.getCompound("secrets"));
        excaliburReadyAt = Math.max(0, tag.getLong("excalibur_ready_at"));
        cooldownBypass = tag.getBoolean("cooldown_bypass");
        phoenixStartedAt = -1;
        int[] saved = tag.getIntArray("cooldowns");
        for (int i = 0; i < cooldowns.length; i++) {
            cooldowns[i] = i < saved.length ? Mth.clamp(saved[i], 0, 12000) : 0;
        }
    }
}
