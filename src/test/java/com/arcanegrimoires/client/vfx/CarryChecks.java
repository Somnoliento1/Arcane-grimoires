package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;

public final class CarryChecks {
    private CarryChecks(){}
    public static void verify(){
        verifyLinked();
        verifyGems();
        var ash=new GrimoireCarry();var tides=new GrimoireCarry();
        ash.assign(Grimoires.get("ash_flame"));tides.assign(Grimoires.get("abyssal_tides"));
        require(ash.phase==GrimoireCarry.Phase.HIDDEN&&ash.current.presence()==0&&ash.current.rift()==0,"no book or portal at rest");
        ash.tick(true);
        require(ash.summonSound&&ash.current.rift()>0&&ash.current.presence()==0,"rift starts before the book");
        for(int i=1;i<7;i++)ash.tick(true);
        require(ash.phase==GrimoireCarry.Phase.EMERGE&&ash.current.presence()>0&&ash.current.opening()>0,"emerging through tick 7");
        ash.tick(true);
        require(ash.phase==GrimoireCarry.Phase.HOVER&&ash.current==GrimoireCarry.Frame.HOVER&&near(ash.current.scale(),GrimoireCarry.OPEN_SCALE),"fully open at tick 8");
        require(tides.phase==GrimoireCarry.Phase.HIDDEN,"second book independent");
        for(int i=0;i<3;i++)ash.tick(false);
        require(ash.current.travel()==1&&ash.current.rift()>0&&ash.current.opening()<1,"rift opens and book closes");
        ash.tick(false);ash.tick(false);
        require(ash.sound&&ash.current.opening()==0&&ash.current.travel()<1,"book put sound and return");
        for(int i=0;i<5;i++)ash.tick(false);
        require(ash.phase==GrimoireCarry.Phase.HIDDEN&&ash.current==GrimoireCarry.Frame.HIDDEN,"hidden at tick 10");
        for(int i=0;i<4;i++)ash.tick(true);
        float position=ash.current.travel();ash.tick(false);
        require(near(ash.current.travel(),position)&&ash.current.presence()>0,"smooth interrupted summon");
        for(int i=0;i<8;i++){ash.tick(true);tides.tick(true);}
        require(ash.phase==GrimoireCarry.Phase.HOVER&&tides.phase==GrimoireCarry.Phase.HOVER,"independent hovering books");
    }
    private static void verifyGems(){
        require(GemRing.SIZE==12,"one gem for each grimoire");
        var colors=new java.util.HashSet<Integer>();
        for(var book:Grimoires.ALL){
            int own=GemRing.index(book);
            require(colors.add(GemRing.color(book)),"every gem has its own color");
            for(int gem=0;gem<GemRing.SIZE;gem++){
                require(GemRing.light(gem,own,ArcaneBookArt.Lights.AWAKE)==(gem==own?1:0),"only the gem of "+book.id+" is awake");
                require(GemRing.light(gem,own,ArcaneBookArt.Lights.ASLEEP)==0,"every gem sleeps before the choice");
            }
        }
        var carry=new GrimoireCarry();carry.assign(Grimoires.get("thornwood"));
        for(int i=0;i<4;i++)carry.tick(true);
        require(carry.lights(1).own()<1,"the gem is still waking up while the book comes out");
        for(int i=0;i<6;i++)carry.tick(true);
        require(carry.lights(1).own()==1&&carry.lights(1).turn()==0,"awake gem and still ring while it floats");
    }
    private static void verifyLinked(){
        var fire=Grimoires.get("ash_flame");var water=Grimoires.get("abyssal_tides");
        var pair=new GrimoireCarry[]{new GrimoireCarry(),new GrimoireCarry()};
        for(int tick=1;tick<=8;tick++){
            GrimoireCarry.tickLinked(pair,fire,water,true,true,0,null);
            require(pair[0].current.equals(pair[1].current),"manual summon synchronized tick "+tick);
            if(tick<8)require(pair[0].current.rift()>0&&pair[1].current.rift()>0,"two concurrent rifts");
        }
        require(pair[0].phase==GrimoireCarry.Phase.HOVER&&pair[1].phase==GrimoireCarry.Phase.HOVER
                &&pair[0].book.color!=pair[1].book.color,"both books remain elemental and distinct");
        GrimoireCarry.tickLinked(pair,fire,water,true,true,1,fire);
        require(pair[0].phase==GrimoireCarry.Phase.HOVER&&pair[1].phase==GrimoireCarry.Phase.RETURN
                &&pair[1].current.rift()>0,"fire remains deployed, water opens return rift");
        for(int i=1;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,true,1,fire);
        require(pair[0].phase==GrimoireCarry.Phase.HOVER&&pair[1].phase==GrimoireCarry.Phase.HIDDEN,"only fire");
        for(int i=0;i<20;i++)GrimoireCarry.tickLinked(pair,fire,water,true,true,1,null);
        require(pair[0].phase==GrimoireCarry.Phase.HOVER&&pair[1].phase==GrimoireCarry.Phase.HIDDEN,"focus persists after casting ends");

        GrimoireCarry.tickLinked(pair,fire,water,true,true,2,water);
        require(pair[0].phase==GrimoireCarry.Phase.RETURN&&pair[1].phase==GrimoireCarry.Phase.EMERGE
                &&pair[0].current.rift()>0&&pair[1].current.rift()>0,"water emerges as fire returns on the same tick");
        for(int i=1;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,true,2,water);
        require(pair[0].phase==GrimoireCarry.Phase.HIDDEN&&pair[1].phase==GrimoireCarry.Phase.HOVER,"only water");

        GrimoireCarry.tickLinked(pair,fire,water,true,true,1,fire);
        require(pair[0].phase==GrimoireCarry.Phase.EMERGE&&pair[1].phase==GrimoireCarry.Phase.RETURN,"can alternate back to fire");
        for(int i=1;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,true,1,fire);
        for(int i=0;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,false,0,null);
        require(pair[0].phase==GrimoireCarry.Phase.HIDDEN&&pair[1].phase==GrimoireCarry.Phase.HIDDEN,"G returns last book to rest");
        for(int i=0;i<8;i++)GrimoireCarry.tickLinked(pair,fire,water,true,true,0,null);
        require(pair[0].phase==GrimoireCarry.Phase.HOVER&&pair[1].phase==GrimoireCarry.Phase.HOVER,"G reopens both again");

        for(int i=0;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,false,0,null);
        for(var cast:new com.arcanegrimoires.book.AbstractGrimoire[]{fire,water}){
            int lane=cast==fire?0:1;
            for(int i=0;i<8;i++)GrimoireCarry.tickLinked(pair,fire,water,true,false,0,cast);
            require(pair[lane].phase==GrimoireCarry.Phase.HOVER&&pair[1-lane].phase==GrimoireCarry.Phase.HIDDEN,"auto cast from rest brings only its own book");
            for(int i=0;i<10;i++)GrimoireCarry.tickLinked(pair,fire,water,true,false,0,null);
            require(pair[lane].phase==GrimoireCarry.Phase.HIDDEN,"auto return after cast");
        }
        GrimoireCarry.tickLinked(pair,fire,null,true,false,0,fire);
        require(pair[0].phase==GrimoireCarry.Phase.EMERGE&&pair[1].phase==GrimoireCarry.Phase.HIDDEN,"single grimoire still unchanged");
    }
    private static boolean near(float a,float b){return Math.abs(a-b)<.0001F;}
    private static void require(boolean ok,String description){if(!ok)throw new AssertionError("Dimensional carry: "+description);}
}