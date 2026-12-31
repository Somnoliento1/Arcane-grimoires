package com.arcanegrimoires;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork.State;
import com.arcanegrimoires.data.SpellSets;
import com.arcanegrimoires.page.PageLedger;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import com.arcanegrimoires.data.SpiritBond;
import com.arcanegrimoires.data.SpiritBond.Nature;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class SpiritBondChecks {
    static void verify() throws IOException {
        var d=new Progression();
        d.choose(new Grimoires.Selection(Grimoires.get("thornwood"),Grimoires.get("eternal_clock")));
        d.binding=false;
        var first=d.bond();
        var rng=new java.util.Random(42);
        for(int roll=0;roll<100;roll++) {
            int n=SpiritBond.initial(roll,rng);
            check(roll<85 ? n==15 : roll<95 ? n>=40 && n<=45 : n>=16 && n<40);
        }
        first.change(30-first.value());
        check(first.value()==30 && first.enabled() && first.utilityActive());
        first.change(-1);
        check(first.enabled() && !first.utilityActive());
        first.change(1);
        check(first.utilityActive());
        first.toggleUtility();
        check(!first.enabled() && !first.utilityActive());
        first.change(60);
        d.swapBook();
        check(d.bond().enabled() && !d.fullBond("thornwood"));
        d.bond().change(14-d.bond().value());
        var save=d.save();
        var restored=new Progression();
        restored.load(save);
        check(restored.bond().value()==14 && restored.bond().nature==d.bond().nature);
        restored.swapBook();
        check(restored.bond().value()==90 && restored.bond().nature==first.nature);
        check(!restored.bond().enabled() && !restored.bond().utilityActive());
        var oldBond = restored.bond().save();
        oldBond.remove("utility_off");
        check(SpiritBond.load(oldBond).enabled());
        save.remove("spirit_bonds");
        restored.load(save);
        check(restored.bond().value()>=15 && restored.bond().value()<=45);
        restored.swapBook();
        check(restored.bond().value()>=15 && restored.bond().value()<=45);
        for (int i=-1;i<=101;i++) {
            var b=new SpiritBond(Nature.PROUD);
            b.change(i-15);
            check(b.full()==(i>=90) && b.utilityActive()==(i>=30));
            check(b.value()==Math.clamp(i,0,100));
            check(b.failure()==(i<15?45:i<40?25:0));
            check(b.power()==(i<15?.65F:i<40?.8F:1F));
            check(SpiritBond.discount(i,80)==(i>=90?72:80));
        }
        for (Nature nature : Nature.values()) {
            var packet=new State("eternal_clock","thornwood",0,12,43,57,100,false,0,new int[8],
                    SpellSets.DEFAULT,false,0, PageLedger.Stage.NONE,0,false,nature,9025,true);
            var bytes=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try {
                State.CODEC.encode(bytes,packet);
                var received=State.CODEC.decode(bytes);
                check(received.nature()==nature && received.affinity()==90 && received.affinityHundredths()==9025 && received.utilityEnabled() && !bytes.isReadable());
            } finally { bytes.release(); }
            var b=new SpiritBond(nature);
            for (int gain:new int[]{50,100,200,400}) check(b.feed(gain)==(gain==400));
            check(b.hundredths()==(nature==Nature.HUNGRY?3000:1650));
            for (int i=0;i<81;i++) b.tick(60,100,false,false);
            check(!b.feed(700));
            int before=b.hundredths();
            check(before==(nature==Nature.HUNGRY?4400:2350));
            b.pet();
            b.pet();
            check(b.hundredths()==before+100);
        }
        var c=new SpiritBond(Nature.CURIOUS);
        c.cast(0); c.cast(4); c.cast(1);
        check(c.hundredths()==1540);
        c.cast(1); c.cast(1); c.cast(1);
        check(c.hundredths()==1440);
        var shy=new SpiritBond(Nature.SHY);
        shy.discover("minecraft:plains");
        shy=SpiritBond.load(shy.save());
        shy.discover("minecraft:plains");
        check(shy.hundredths()==1560);
        shy.attacked(false); shy.attacked(false); shy.attacked(false);
        check(shy.hundredths()==1360);
        var storm=new SpiritBond(Nature.STORMY);
        storm.cast(1); storm.cast(2); storm.cast(4);
        check(storm.hundredths()==1540);
        var serene=new SpiritBond(Nature.SERENE);
        serene.tick(95,100,false,false);
        serene.tick(100,100,false,false);
        check(serene.hundredths()==1525);
        for (int n=0;n<3;n++) {
            for (int i=0;i<10;i++) serene.tick(0,100,false,false);
            serene.insufficient();
        }
        check(serene.hundredths()==1325);
        var bold=new SpiritBond(Nature.BOLD);
        bold.attack(true);
        bold=SpiritBond.load(bold.save());
        for(int n=0;n<300;n++) {
            bold.attack(true);
            bold.tick(50,100,true,false);
        }
        check(bold.hundredths()==1525);
        for(int n=0;n<3;n++) {
            for (int i=0;i<61;i++) bold.tick(50,100,true,false);
            bold.attack(false);
        }
        check(bold.hundredths()==1425);
        var playful=new SpiritBond(Nature.PLAYFUL);
        for (int i=0;i<400;i++) playful.tick(50,100,true,true);
        check(playful.hundredths()==1525);
        for (int i=0;i<2400;i++) playful.tick(50,100,false,false);
        check(playful.hundredths()==1425);
        var proud=new SpiritBond(Nature.PROUD);
        proud.attacked(true);
        check(proud.fleeing());
        proud.fled();
        check(!proud.fleeing() && proud.hundredths()==1200);
        for(String lang:new String[]{"en_us","es_ar","es_es"}) {
            var words=JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/arcane_grimoires/lang/"+lang+".json"))).getAsJsonObject();
            for(var n:Nature.values()) {
                check(words.has("bond.arcane_grimoires.nature."+n.key()));
                check(words.has("bond.arcane_grimoires.hint."+n.key()));
            }
            for(var book:Grimoires.ALL) {
                check(words.has("bond.arcane_grimoires.passive."+book.id));
                for(String ending:new String[]{"",".short",".desc"})
                    check(words.has("utility.arcane_grimoires."+book.id+ending));
            }
            for(String action:new String[]{"on","off","paused","threshold"})
                check(words.has("utility.arcane_grimoires."+action));
            for(int i:new int[]{0,15,30,40,90}) {
                check(words.has("bond.arcane_grimoires.stage."+SpiritBond.stage(i)));
                check(words.has("bond.arcane_grimoires.effect."+SpiritBond.stage(i)));
            }
        }
        System.out.println("Spirit bonds: dual saves, migration, affinity tiers, care, spells and localization verified.");
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
