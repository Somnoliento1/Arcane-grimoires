package com.arcanegrimoires;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.book.Rarity;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.magic.RealityRift;
import com.arcanegrimoires.ritual.RitualOrder;
import com.arcanegrimoires.client.vfx.SpellVisual;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class GrimoireChecks {
    private GrimoireChecks() {}

    public static void main(String[] args) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        com.arcanegrimoires.metallurgy.TemperingChecks.verify();
        com.arcanegrimoires.magic.MalakorChecks.verify();
        verifyCatalogue();
        BoundSpiritChecks.verify();
        SpiritBondChecks.verify();
        verifyVisuals();
        verifyRitualOrder();
        RitualSequenceChecks.verify();
        verifySpellSets();
        verifyLottery();
        verifyPersistence();
        verifyRebinding();
        verifyManifestFocus();
        verifySecretTechnique();
        com.arcanegrimoires.magic.MechanicsChecks.verify();
        com.arcanegrimoires.magic.ExcaliburScarChecks.verify();
        com.arcanegrimoires.magic.PillarFallChecks.verify();
        com.arcanegrimoires.experimental.WyvernFlightChecks.verify();
        com.arcanegrimoires.experimental.WyvernNestChecks.verify();
        com.arcanegrimoires.worldgen.YetiCaveChecks.verify();
        com.arcanegrimoires.mob.YetiLootChecks.verify();
        com.arcanegrimoires.worldgen.ColiseumChecks.verify();
        com.arcanegrimoires.worldgen.CastleChecks.verify();
        com.arcanegrimoires.dungeon.DungeonChecks.verify();
        com.arcanegrimoires.coliseum.TrialChecks.verify();
        com.arcanegrimoires.worldgen.GnomeWorkshopChecks.verify();
        com.arcanegrimoires.workshop.WorkshopChecks.verify();
        com.arcanegrimoires.charm.CharmChecks.verify();
        com.arcanegrimoires.mob.MimicChecks.verify();
        com.arcanegrimoires.page.PageChecks.verify();
        com.arcanegrimoires.secret.SecretChecks.verify();
        com.arcanegrimoires.duel.DuelChecks.verify();
        com.arcanegrimoires.duel.HeraldChecks.verify();
        com.arcanegrimoires.duel.BeastChecks.verify();
        com.arcanegrimoires.duel.ScribeChecks.verify();
        com.arcanegrimoires.advancement.AdvancementChecks.verify();
        com.arcanegrimoires.worldgen.GoblinShamanChecks.verify();
        com.arcanegrimoires.client.vfx.OrbitChecks.verify();
        com.arcanegrimoires.client.vfx.ShockChecks.verify();
        com.arcanegrimoires.client.vfx.CarryChecks.verify();
        com.arcanegrimoires.client.vfx.ChronostasisChecks.verify();
        com.arcanegrimoires.client.vfx.BlenderClipChecks.verify();
        com.arcanegrimoires.magic.MageChecks.verify();
        System.out.println("Verificadas 96 técnicas, textos de interfaz, ritual de 12 tomos únicos, órbita ritual, portación doble, guardado, terreno y portales.");
    }

    private static void verifyRitualOrder() {
        var random = RandomSource.create(0x513EA1);
        var permutations = new HashSet<Long>();
        var first = Grimoires.ALL.get(5);
        var second = Grimoires.ALL.get(10);
        for (int draw = 0; draw < 40; draw++) {
            long order = RitualOrder.shuffle(random);
            permutations.add(order);
            var shown = new HashSet<>();
            int singleDiscards = 0, dualDiscards = 0, survivors = 0;
            for (int slot = 0; slot < RitualOrder.SIZE; slot++) {
                require(shown.add(RitualOrder.book(order, slot)), "A ritual cannot show a grimoire twice");
                if (RitualOrder.winner(order, slot, first, null) < 0) {
                    require(RitualOrder.discardRank(order, slot, first, null) == singleDiscards++, "Single eliminations must be sequential");
                }
                int lane = RitualOrder.winner(order, slot, first, second);
                if (lane < 0) {
                    require(RitualOrder.discardRank(order, slot, first, second) == dualDiscards++, "Dual eliminations must be sequential");
                } else {
                    survivors |= 1 << lane;
                }
            }
            require(shown.size() == 12 && shown.containsAll(Grimoires.ALL), "Exactly the real catalog must appear");
            require(singleDiscards == 11 && dualDiscards == 10 && survivors == 3, "Only winners survive their ritual");
        }
        require(permutations.size() > 30, "The positions must be shuffled independently of the winners");
    }

    private static void verifyVisuals() throws IOException {
        var shapes = new HashSet<Object>();
        JsonObject strings;
        try (var resource = GrimoireChecks.class.getResourceAsStream("/assets/arcane_grimoires/lang/en_us.json")) {
            require(resource != null, "Missing default spell descriptions");
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                strings = JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
        for (var book : Grimoires.ALL) {
            for (int slot = 0; slot < 8; slot++) {
                var visual = SpellVisual.get(book, slot);
                require(shapes.add(visual.shape()), "Repeated visual shape for " + book.id + " slot " + slot);
                require(visual.duration() > visual.charge(), "The cast needs an execution stage");
                String key = "spell.arcane_grimoires." + book.id + "." + slot;
                require(strings.has(key) && strings.has(key + ".short"), "Missing full or short description: " + key);
            }
        }
        require(shapes.size() == 96, "Every spell must have a visual profile");
    }

    private static void verifyCatalogue() {
        require(Grimoires.ALL.size() == 12, "The registry must contain 12 books");
        require(Grimoires.ALL.stream().flatMap(book -> book.spells.stream()).count() == 96, "96 spell slots expected");
        require(Grimoires.ALL.stream().flatMap(book -> book.spells.stream()).allMatch(spell -> spell.effect() != null),
                "All 96 spell slots must be playable");
        require(Arrays.equals(Spell.REQUIRED_LEVELS, new int[]{1, 10, 20, 35, 50, 65, 80, 100}), "Incorrect unlock levels");
        var phoenix = Grimoires.get("ash_flame").spells.get(5);
        require(phoenix.name().equals("Manto del Fénix") && Spell.REQUIRED_LEVELS[5] == 65
                && phoenix.mana() == 43 && phoenix.cooldownSeconds() == 50, "Incorrect Phoenix Mantle slot or costs");
        var chains = Grimoires.get("eternal_clock").spells.get(6);
        require(chains.name().equals("Cadenas del Tiempo") && Spell.REQUIRED_LEVELS[6] == 80
                && chains.mana() == 55 && chains.cooldownSeconds() == 38, "Temporal chains stay in the original saved slot");
        var acceleration = Grimoires.get("eternal_clock").spells.get(2);
        require(acceleration.name().equals("Aceleración Temporal") && Spell.REQUIRED_LEVELS[2] == 20
                && acceleration.mana() == 19 && acceleration.cooldownSeconds() == 18, "Acceleration keeps its original slot and base costs");
        var rewind = Grimoires.get("eternal_clock").spells.get(1);
        require(rewind.name().equals("Rebobinar Posición") && Spell.REQUIRED_LEVELS[1] == 10
                && rewind.mana() == 12 && rewind.cooldownSeconds() == 8, "Personal rewind keeps its slot and cooldown");
        var steel = Grimoires.get("phantom_steel").spells;
        require(steel.get(2).name().equals("Danza de Espadas") && steel.get(2).cooldownSeconds() == 25
                && steel.get(6).name().equals("Veredicto del Horizonte") && steel.get(6).cooldownSeconds() == 38,
                "Incorrect Acero Fantasmal names or cooldowns");
        for (var book : Grimoires.ALL) {
            int[] costs = {8, 12, 19, 24, 32, 43, 55, 80};
            if (book.id.equals("eternal_winter")) {
                costs[1]=14; costs[2]=20; costs[3]=26; costs[4]=34;
                String[] shapes = {"ICE_MIRROR","FREEZE_NOVA","BLIZZARD","ICE_BRIDGE"};
                int[] cooldowns = {14,16,22,30};
                for (int i=1;i<=4;i++) {
                    require(book.spells.get(i).cooldownSeconds()==cooldowns[i-1]
                            && shapes[i-1].equals(String.valueOf(SpellVisual.get(book,i).shape())), "Winter slot "+i);
                }
            }
            if (book.id.equals("cutting_gale")) {
                costs[1] = 13;
                costs[2] = 20;
                var wave = book.spells.get(1);
                var step = book.spells.get(2);
                require(Spell.REQUIRED_LEVELS[1] == 10 && wave.name().equals("Torbellino Repulsor")
                        && wave.cooldownSeconds() == 14 && "REPULSION".equals(String.valueOf(SpellVisual.get(book, 1).shape())), "Repulsion in C");
                require(Spell.REQUIRED_LEVELS[2] == 20 && step.name().equals("Paso Ligero")
                        && step.cooldownSeconds() == 18 && "SOMERSAULT".equals(String.valueOf(SpellVisual.get(book, 2).shape())), "Light Step in V");
            }
            if (book.id.equals("primordial_stone")) {
                // The pillars come first so the pillar combo is available from the second unlock.
                costs[1] = 12; costs[2] = 10; costs[3] = 19;
                String[] shapes = {"STALAGMITES", "SEISMIC", "ROCK_THROW", "GRANITE"};
                int[] cooldowns = {4, 8, 3, 18};
                for (int i = 0; i < 4; i++) {
                    require(book.spells.get(i).cooldownSeconds() == cooldowns[i]
                            && shapes[i].equals(String.valueOf(SpellVisual.get(book, i).shape())), "Stone slot " + i);
                }
            }
            if (book.id.equals("thornwood")) {
                costs[1] = 11;
                require(book.spells.get(1).cooldownSeconds() == 8, "Grapple cooldown");
                costs[3] = 30;
                costs[5] = 42;
                var armor = book.spells.get(3);
                var roots = book.spells.get(5);
                require(armor.name().equals("Armadura de Madera Férrea") && armor.cooldownSeconds() == 32
                        && "BARK_ROSES".equals(String.valueOf(SpellVisual.get(book, 3).shape())), "Ironwood in B");
                require(roots.name().equals("Raíces Estranguladoras") && roots.cooldownSeconds() == 22
                        && "ROOTS".equals(String.valueOf(SpellVisual.get(book, 5).shape())), "Roots in F");
            }
            require(Arrays.equals(book.spells.stream().mapToInt(Spell::mana).toArray(), costs),
                    "Incorrect rank costs for the fixed mana pool: " + book.id);
        }
        for (var rarity : Rarity.values()) {
            if (rarity != Rarity.MYTHIC) {
                require(Grimoires.ALL.stream().filter(book -> book.rarity == rarity).count() == 3, "Expected three books for " + rarity);
            }
        }
    }

    private static void verifyLottery() {
        final int draws = 100000;
        var random = RandomSource.create(0xA71CE);
        var counts = new EnumMap<Rarity, Integer>(Rarity.class);
        for (int i = 0; i < draws; i++) {
            var selection = Grimoires.select(random);
            boolean dual = selection.second() != null;
            require(!dual || selection.first() != selection.second(), "Dual books cannot repeat");
            counts.merge(dual ? Rarity.MYTHIC : selection.first().rarity, 1, Integer::sum);
        }
        for (var rarity : Rarity.values()) {
            int expected = draws * rarity.weight / 100;
            int observed = counts.getOrDefault(rarity, 0);
            require(Math.abs(observed - expected) < 6 * Math.sqrt(expected), "Unexpected frequency for " + rarity);
        }
    }

    private static void verifyPersistence() {
        var dual = new Progression();
        dual.choose(new Grimoires.Selection(Grimoires.ALL.get(0), Grimoires.ALL.get(1)));
        dual.award(64);
        dual.swapBook();
        require(dual.level == 1 && dual.xp == 0, "Secondary book must have separate XP");
        dual.award(163);
        var reloaded = new Progression();
        reloaded.load(dual.save());
        require(reloaded.level == 3 && reloaded.xp == 30, "Nectar progression");
        reloaded.swapBook();
        require(reloaded.level == 2 && reloaded.xp == 3, "Primary book XP survives a swap and reload");
        var shared = dual.save();
        shared.remove("book_ranks");
        reloaded.load(shared);
        reloaded.swapBook();
        require(reloaded.level == 3 && reloaded.xp == 30, "Legacy dual progression");

        var data = new Progression();
        data.choose(new Grimoires.Selection(Grimoires.ALL.get(2), Grimoires.ALL.get(7)));
        data.active = 1;
        data.mana = 27;
        data.award(61);
        data.cooldowns[10] = 83;
        data.cooldowns[1] = 120;
        data.synchronyCooldown = 381;
        data.phoenixTicks = 542;
        data.manifested = true;
        var saved = data.save();
        var restored = new Progression();
        restored.load(saved);
        require(restored.save().equals(saved), "The exact binding and progression must survive a save/load round trip");
        require(restored.synchronyCooldown == 381 && restored.cooldowns[1] == 120,
                "Personal rewind and tactical synchrony preserve independent saved timers");
        var oldSave = saved.copy();
        oldSave.remove("synchrony_cooldown");
        var legacy = new Progression();
        legacy.load(oldSave);
        require(legacy.synchronyCooldown == 0 && legacy.cooldowns[1] == 120,
                "Older saves gain a ready synchrony without changing the normal cooldown");
        require(restored.phoenixTicks == 542, "The remaining Phoenix Mantle time must survive a save");
        saved.remove("phoenix_ticks");
        restored.load(saved);
        require(restored.phoenixTicks == 0, "Old saves must not grant a Phoenix Mantle");
        require(restored.level == 2 && restored.mana == 37 && restored.activeBook() == Grimoires.ALL.get(7), "Incorrect level rewards or active book");
        restored.award(1000000);
        require(restored.level == 100 && restored.xp == 0 && restored.mana == 100 && restored.save().getInt("mana_max") == 100,
                "Progression must cap both mana and level at 100");
        saved.putString("grimoire_id_2", saved.getString("grimoire_id_1"));
        restored.load(saved);
        require(!restored.dual() && restored.active == 0, "A malformed save cannot produce a duplicate dual binding");
        saved.putInt("mana_max", 397);
        saved.putInt("mana_current", 198);
        restored.load(saved);
        require(restored.mana == 50 && restored.save().getInt("mana_max") == 100, "Old saves must preserve their mana percentage");
        restored.load(restored.save());
        require(restored.mana == 50, "A migrated save must not be rescaled again");
        restored.restoreMana(Integer.MAX_VALUE);
        require(restored.mana == 100, "Mana restoration must saturate even for unusually large refunds");
    }

    private static void verifySpellSets() {
        var data = new Progression();
        var a = Grimoires.ALL.get(0);
        var b = Grimoires.ALL.get(1);
        data.choose(new Grimoires.Selection(a, b));
        data.binding = false;
        var defaults = data.sets();
        for (int i = 0; i < 8; i++) {
            require(defaults.at(i) == i, "Default loadout");
            for (int spell = 0; spell < 8; spell++) {
                var layout = defaults.assign(i, spell, 100);
                require(layout.at(i) == spell && layout.active() == 0, "Assignment");
                for (int j = 0; j < 8; j++) if (j != i) require(layout.at(j) == (j == spell ? -1 : j), "Move without duplicates");
                require((i < 4 ? layout : layout.toggle()).technique(i % 4) == spell, "Cast resolution");
            }
        }
        require(defaults.assign(1, 7, 99).equals(defaults), "Locked ultimate");
        data.level = 100;
        data.cooldowns[7] = 113;
        data.setLayout(defaults.assign(0, 7, 100).assign(5, 7, 100).toggle());
        data.active = 1;
        require(data.sets().equals(defaults), "New grimoire must have default sets");
        data.setLayout(defaults.assign(2, 6, 100));
        var restored = new Progression();
        restored.load(data.save());
        require(restored.sets().technique(2) == 6 && restored.sets().active() == 0, "Secondary set");
        restored.active = 0;
        require(restored.sets().technique(1) == 7 && restored.sets().active() == 1, "Primary set");
        restored.setLayout(restored.sets().toggle());
        require(restored.sets().technique(0) == -1 && restored.sets().at(7) == -1
                && !restored.sets().equipped(-1) && restored.cooldowns[7] == 113, "Empty slots survive reload");
        restored.setLayout(restored.sets().assign(0, 7, 100));
        require(restored.sets().technique(0) == 7 && restored.sets().at(5) == -1
                && restored.cooldowns[7] == 113, "Moving back keeps cooldown");
        var legacy = new com.arcanegrimoires.data.SpellSets((int)defaults.toggle().packed() | 7);
        require(legacy.at(0) == -1 && legacy.at(7) == 7, "Prefer active set on migration");
        restored.choose(new Grimoires.Selection(b, a));
        require(restored.sets().technique(2) == 6, "Sets follow book identity");
        System.out.println("Spell sets: verified assignments, unlocks, persistence and shared cooldowns.");
    }

    private static void verifyRebinding() {
        var first = Grimoires.ALL.get(0);
        var second = Grimoires.ALL.get(1);
        var newBook = Grimoires.ALL.get(2);
        var data = new Progression();
        data.choose(new Grimoires.Selection(first, second));
        data.award(64);
        data.swapBook();
        data.award(64);
        data.mana = 71;
        data.bond().change(100);
        var originalNature=data.bond().nature;
        data.manifested = true;
        data.cooldowns[2] = 50;
        data.cooldowns[12] = 81;
        data.choose(new Grimoires.Selection(second, first));
        require(data.activeBook() == second && data.binding && !data.manifested, "Rebinding must start with the new primary book");
        require(data.level == 2 && data.xp == 3 && data.mana == 71, "Rebinding must preserve progression and mana");
        require(data.cooldowns[4] == 81 && data.cooldowns[10] == 50, "Cooldowns must follow retained books when their order changes");

        data.bind(new Grimoires.Selection(newBook, null));
        require(data.activeBook() == newBook && !data.dual(), "Rebinding to one book must drop the previous secondary book");
        require(Arrays.stream(data.cooldowns).allMatch(ticks -> ticks == 0), "A new book must not inherit the previous book's cooldowns");
        var resumed = new Progression();
        resumed.load(data.save());
        require(resumed.binding && resumed.activeBook() == newBook && resumed.level == 1 && resumed.xp == 0 && resumed.mana == 71,
                "New primary must start fresh after reload");
        require(resumed.bond().value()==15 || resumed.bond().value()>=40 && resumed.bond().value()<=45, "Fresh affinity");
        resumed.bind(new Grimoires.Selection(second, Grimoires.ALL.get(3)));
        require(resumed.level==2 && resumed.xp==3 && resumed.bond().nature==originalNature && resumed.bond().value()==100,"Restore primary by ID");
        resumed.binding=false;
        resumed.swapBook();
        require(resumed.level==1 && resumed.xp==0 && resumed.bond().value()<=45,"Fresh secondary");
        resumed.bind(new Grimoires.Selection(newBook,second));
        resumed.binding=false;
        resumed.swapBook();
        require(resumed.level==2 && resumed.xp==3 && resumed.bond().nature==originalNature && resumed.bond().value()==100,"Restore secondary by ID");
    }

    private static void verifyManifestFocus() {
        var fire = Grimoires.get("ash_flame");
        var water = Grimoires.get("abyssal_tides");
        var data = new Progression();
        data.choose(new Grimoires.Selection(fire,water));
        data.binding = false;
        data.toggleManifest();
        require(data.bookManifested(0)&&data.bookManifested(1),"G deploys both books");
        data.focusCast(fire);
        require(data.bookManifested(0)&&!data.bookManifested(1),"fire cast focuses fire");
        data.active=1;
        require(data.bookManifested(0)&&!data.bookManifested(1),"selection alone never changes focus");
        data.focusCast(water);
        require(!data.bookManifested(0)&&data.bookManifested(1),"water cast changes focus");
        var restored = new Progression();
        restored.load(data.save());
        require(!restored.bookManifested(0)&&restored.bookManifested(1),"focused appearance persists across sessions");
        restored.toggleManifest();
        require(!restored.bookManifested(0)&&!restored.bookManifested(1),"G off hides both");
        restored.toggleManifest();
        require(restored.bookManifested(0)&&restored.bookManifested(1),"G on resets focus");
        var legacy = restored.save();
        legacy.remove("manifest_focus");
        restored.load(legacy);
        require(restored.bookManifested(0)&&restored.bookManifested(1),"old saves retain initial dual deployment");
    }

    private static void verifySecretTechnique() {
        var stars = Grimoires.get(RealityRift.BOOK);
        require(stars != null && RealityRift.belongsTo(stars) && !RealityRift.belongsTo(Grimoires.get("ash_flame"))
                && !RealityRift.belongsTo(null), "Only Stellar Void holds the secret technique");
        var data = new Progression();
        data.choose(new Grimoires.Selection(stars, null));
        var untouched = data.save();
        untouched.remove("reality_rift");
        untouched.remove("reality_rift_cooldown");
        var legacy = new Progression();
        legacy.load(untouched);
        require(!legacy.realityRift && legacy.realityRiftCooldown == 0, "Older saves must not know the secret technique");
        data.realityRift = true;
        data.realityRiftCooldown = 777;
        var restored = new Progression();
        restored.load(data.save());
        require(restored.realityRift && restored.realityRiftCooldown == 777, "The secret technique and its recharge must survive a save");
        restored.choose(new Grimoires.Selection(Grimoires.get("ash_flame"), null));
        require(restored.realityRift, "A new ritual must not erase what the relic taught");

        require(RealityRift.opening(RealityRift.OPEN) == 0 && RealityRift.opening(RealityRift.CLOSED) == 0, "The seam starts and ends shut");
        require(Math.abs(RealityRift.opening(RealityRift.OPENED) - 1) < 1e-9 && RealityRift.opening(RealityRift.CLOSE - 1) == 1,
                "The halves must stay fully apart until they close");
        for (int age = RealityRift.OPEN; age < RealityRift.OPENED; age++) {
            require(RealityRift.opening(age + 1) >= RealityRift.opening(age), "The halves may only move apart while opening");
        }
        for (int age = RealityRift.OPEN; age < RealityRift.CLOSED; age++) {
            require(RealityRift.sinceBeat(age) < 3 || RealityRift.opening(age) == RealityRift.opening(age + .2)
                    || RealityRift.beat(age) != RealityRift.beat(age + .2), "The halves may only move on a beat");
            require(age < RealityRift.OPENED || RealityRift.opening(age + 1) <= RealityRift.opening(age), "The halves may not part again while closing");
        }
        for (int step = 0; step <= 100; step++) {
            double width = RealityRift.profile(step / 100.0);
            require(width >= 0 && width <= 1, "The strip cannot be wider than its half width");
        }
        double widest = RealityRift.NEAR + RealityRift.LENGTH * RealityRift.WIDEST;
        require(RealityRift.touches(widest, RealityRift.HALF_WIDTH - .1, 0, 1) && !RealityRift.touches(widest, RealityRift.HALF_WIDTH + .5, .3, 1),
                "Only what stands inside the strip is caught");
        require(!RealityRift.touches(0, 0, .3, 1) && !RealityRift.touches(-5, 0, .3, 1), "The caster and whoever stands behind are safe");
        require(!RealityRift.touches(widest, 3, .3, 0) && RealityRift.touches(widest, .2, .3, 0), "A shut seam only catches what stands on it");
    }

    private static void require(boolean condition, String message) {
        if (!condition) { throw new AssertionError(message); }
    }
}

