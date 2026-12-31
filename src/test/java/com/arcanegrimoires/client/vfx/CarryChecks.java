package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;

public final class CarryChecks {
    private CarryChecks(){}
    public static void verify(){
        verifyLinked();
        verifyShapes();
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
    /** Every grimoire has its files, no two alike, and its parts hang from parts already read. */
    private static void verifyShapes(){
        var kinds=java.util.Set.of("swing","page","open","wake","spin","sway","bob","halo","orbit","rise","flame","grow","pulse","flicker");
        var seen=new java.util.HashSet<String>();
        for(var book:Grimoires.ALL){
            String root="/assets/arcane_grimoires/";
            for(String end:new String[]{".png","_glow.png"})
                require(CarryChecks.class.getResource(root+"textures/entity/grimoire/"+book.id+end)!=null,"texture of "+book.id+end);
            try(var in=CarryChecks.class.getResourceAsStream(root+"grimoire/"+book.id+".json")){
                require(in!=null,"shape of "+book.id);
                String text=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
                require(seen.add(text),"own shape for "+book.id);
                var names=new java.util.HashSet<String>();
                for(var element:com.google.gson.JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("parts")){
                    var part=element.getAsJsonObject();
                    require(!part.has("parent")||names.contains(part.get("parent").getAsString()),"parent of a part of "+book.id);
                    require(names.add(part.get("name").getAsString()),"one name for each part of "+book.id);
                    if(part.has("moves"))for(var move:part.getAsJsonArray("moves"))
                        require(kinds.contains(move.getAsJsonArray().get(0).getAsString()),"known movements in "+book.id);
                }
            }catch(java.io.IOException error){throw new AssertionError(error);}
        }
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