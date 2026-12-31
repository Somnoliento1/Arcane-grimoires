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
        checkCare();
        var drawn = new Progression();
        var pair = new Grimoires.Selection(Grimoires.get("thornwood"), Grimoires.get("eternal_clock"));
        var training = new Progression();
        training.choose(pair);
        training.binding = false;
        int affinity = training.bond().hundredths();
        check(training.train(training.first, 100) && training.xp == 2);
        check(training.bond().hundredths() == affinity + 15 && !training.train(training.first, 100));
        training.swapBook();
        check(training.train(training.second, 101) && training.xp == 2);
        var loaded = new Progression();
        loaded.load(training.save());
        check(!loaded.train(loaded.first, 399) && loaded.train(loaded.first, 400));
        check(loaded.xp == 2);
        loaded.swapBook();
        check(loaded.xp == 4 && loaded.bond().hundredths() == affinity + 30);
        drawn.choose(pair);
        drawn.binding=false;
        drawn.award(59399);
        var previous=drawn.bond();
        drawn.swapBook();
        drawn.award(59400);
        drawn.reroll(pair);
        check(drawn.level==1 && drawn.xp==0 && drawn.bond()!=previous);
        drawn.binding=false;
        drawn.award(70);
        drawn.swapBook();
        check(drawn.level==1 && drawn.xp==0);
        drawn.swapBook();
        check(drawn.level==2 && drawn.xp==9);
        drawn.reroll(new Grimoires.Selection(Grimoires.get("ash_flame"),null));
        check(drawn.level==1 && drawn.xp==0);
        drawn.choose(pair);
        check(drawn.level==2 && drawn.xp==9);
        var xp=new Progression();
        xp.award(59399);
        check(xp.level==99 && xp.xp==1138);
        xp.award(1);
        check(xp.level==100 && xp.xp==0);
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
                    SpellSets.DEFAULT,false,0, PageLedger.Stage.NONE,0,false,nature,9025,true,true,15,83);
            var bytes=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try {
                State.CODEC.encode(bytes,packet);
                var received=State.CODEC.decode(bytes);
                check(received.fullness()==15 && received.mood()==83);
                check(received.nature()==nature && received.affinity()==90 && received.affinityHundredths()==9025 && received.utilityEnabled() && !bytes.isReadable());
            } finally { bytes.release(); }
            var b=new SpiritBond(nature);
            for (int gain:new int[]{10,25,50,125}) check(b.feed(gain)==(gain==125));
            check(b.hundredths()==(nature==Nature.HUNGRY?1527:1485));
            for (int i=0;i<81;i++) b.tick(60,100,false,false);
            check(!b.feed(300));
            int before=b.hundredths();
            check(before==1700);
            b.pet();
            b.pet();
            check(b.hundredths()==before+50);
        }
        var window=new SpiritBond(Nature.PROUD);
        window.feed(300);
        window.pet();
        window=SpiritBond.load(window.save());
        for(int i=1;i<6000;i++) {
            window.tick(50,100,true,false);
            if(i==1799 || i==1800) window.pet();
            if(i==1799) check(window.hundredths()==1850);
        }
        window.feed(300);
        check(window.hundredths()==1900);
        window.tick(50,100,true,false);
        window.feed(300);
        check(window.hundredths()==2200);
        var hungry=new SpiritBond(Nature.HUNGRY);
        hungry.feed(25);
        hungry=SpiritBond.load(hungry.save());
        hungry.feed(25);
        check(hungry.hundredths()==1575);
        var early=new SpiritBond(Nature.CURIOUS);
        early.cast(0,19); early.cast(1,19);
        check(early.hundredths()==1550);
        var c=new SpiritBond(Nature.CURIOUS);
        c.cast(0,20); c.cast(4,20); check(c.value()==15); c.cast(1,20);
        check(c.hundredths()==1550);
        for(int n=0;n<4;n++) c.cast(1,20);
        check(c.hundredths()==1500);
        var shy=new SpiritBond(Nature.SHY);
        shy.discover("minecraft:plains");
        shy=SpiritBond.load(shy.save());
        shy.discover("minecraft:plains");
        check(shy.hundredths()==1600);
        shy.attacked(false); shy.attacked(false); shy.attacked(false);
        check(shy.hundredths()==1500);
        var storm=new SpiritBond(Nature.STORMY);
        storm.cast(1,20); storm.cast(2,20); storm.cast(4,20);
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
        check(bold.hundredths()==1540);
        for(int n=0;n<4;n++) {
            for (int i=0;i<61;i++) bold.tick(50,100,true,false);
            bold.attack(false);
        }
        check(bold.hundredths()==1490);
        var playful=new SpiritBond(Nature.PLAYFUL);
        for (int i=0;i<400;i++) playful.tick(50,100,true,true);
        check(playful.hundredths()==1525);
        for (int i=0;i<7200;i++) playful.tick(50,100,false,false);
        check(playful.hundredths()==1475);
        var proud=new SpiritBond(Nature.PROUD);
        proud.attacked(true);
        check(proud.fleeing());
        proud.fled();
        check(!proud.fleeing() && proud.hundredths()==1350);
        proud.died(); check(proud.hundredths()==1000);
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
    private static void checkCare() {
        for (Nature n : Nature.values()) {
            var b = new SpiritBond(n);
            for (int i=0; i<12000; i++) b.tick(50,100,false,false);
            check(b.care.fullness()==(n==Nature.HUNGRY ? 67 : 84));
            check(b.care.mood()==(n==Nature.CURIOUS || n==Nature.PLAYFUL || n==Nature.STORMY ? 50 : 75));
        }
        var b = new SpiritBond(Nature.PROUD);
        for (int i=0; i<40800; i++) b.tick(50,100,false,false);
        check(b.care.mood()==15 && b.care.wantsAttention());
        var warning = SpiritBond.load(b.save());
        for(int i=0;i<2400;i++) warning.tick(50,100,false,false);
        check(warning.care.mood()==10 && warning.hundredths()==1500);
        var dancer = new SpiritBond(Nature.PLAYFUL);
        for(int i=0;i<4800;i++) dancer.tick(50,100,true,false);
        dancer.dance();
        check(dancer.care.mood()==92 && dancer.hundredths()==1525);
        dancer=SpiritBond.load(dancer.save());
        dancer.dance();
        check(!dancer.canDance() && dancer.care.mood()==92 && dancer.hundredths()==1525);
        dancer.attack(true);
        check(dancer.inCombat());
        for(int i=0;i<1200;i++) dancer.tick(50,100,true,false);
        check(!dancer.inCombat() && dancer.canDance());
        b.care.notified();
        check(!b.care.wantsAttention());
        b=SpiritBond.load(b.save());
        check(b.care.mood()==15 && b.care.fullness()==44);
        b.pet();
        check(b.care.mood()==45);
        b.care.explore();
        b.cast(0,1);
        b.cast(1,10);
        check(b.care.mood()==54);
        for (int i=40800;i<72000;i++) b.tick(50,100,false,false);
        check(b.care.fullness()==0 && b.care.hungry());
        int before=b.hundredths();
        for (int i=0;i<2400;i++) b.tick(50,100,false,false);
        check(b.hundredths()==before-50);
        for (int gain : new int[]{10,25,50,125,300}) {
            var copy=SpiritBond.load(b.save());
            copy.feed(gain);
            check(!copy.care.hungry() && copy.care.fullness()<=100);
        }
        check(SpiritBond.load(new net.minecraft.nbt.CompoundTag()).care.fullness()==100);
    }

    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
