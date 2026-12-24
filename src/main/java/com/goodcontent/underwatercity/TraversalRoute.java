package com.goodcontent.underwatercity;

import java.util.*;
import com.goodcontent.underwatercity.planning.CityPlanner;
import net.minecraft.world.phys.Vec3;

/** Authored semantic destinations, not teleports or fixture chunk preparation. */
public final class TraversalRoute {
    public enum Kind { WALK, BOARD, RIDE, DISMOUNT }
    public record Goal(String id,Vec3 feet,Kind kind,boolean capture) {}
    private TraversalRoute() {}
    public static List<Goal> create(long seed) {
        var planner=new CityPlanner(seed); List<Goal> goals=new ArrayList<>();
        city(planner,6,goals);
        var c=planner.center(6,7); var next=planner.center(7,7);
        goals.add(new Goal("rail-board-city-6",new Vec3(c.x()+16.5,-31,c.z()+.5),Kind.BOARD,true));
        goals.add(new Goal("rail-journey-city-7",new Vec3(next.x()-20.5,-31,next.z()+.5),Kind.RIDE,true));
        goals.add(new Goal("rail-disembark-city-7",new Vec3(next.x()-20.5,-31,next.z()+.5),Kind.DISMOUNT,true));
        city(planner,7,goals);
        return List.copyOf(goals);
    }
    public static Vec3 entry(long seed) {
        var c=new CityPlanner(seed).center(6,7);
        return new Vec3(c.x()-20.5,-31,c.z()+.5);
    }
    private static void city(CityPlanner planner,int rx,List<Goal> goals) {
        var city=planner.city(rx,7); var c=city.center(); String prefix="city-"+rx;
        goals.add(new Goal(prefix+"-station",new Vec3(c.x()-.5,-31,c.z()+.5),Kind.WALK,true));
        int step=0;
        for(int band=0;band<3;band++) {
            int until=32+band*64;
            for(;step<until;step++) if(step%4==0||step==until-1) stair(c,step,prefix+"-ascent-",goals);
            terminal(c,band*64,prefix+"-band-"+band+"-landing",goals);
            goals.add(new Goal(prefix+"-band-"+band+"-intersection",new Vec3(c.x()+.5,band*64+1,c.z()+.5),Kind.WALK,true));
            for(var building:city.buildings()) if(building.envelope().y0()==band*64) {
                var box=building.envelope(); var door=building.entrances().get(0);
                String name=prefix+"-"+building.id().substring(building.id().lastIndexOf('/')+1);
                goals.add(new Goal(name+"-entrance",new Vec3(door.x()+.5,door.y(),door.z()+.5),Kind.WALK,true));
                int floor=0;
                for(int y=box.y0()+1;y<box.y1()-1;y+=6,floor++) {
                    if(floor>0) goals.add(new Goal(name+"-stair-landing-"+floor,new Vec3(box.x0()+9.5,y,box.z0()+17.5),Kind.WALK,true));
                    goals.add(new Goal(name+"-floor-"+floor+"-left",new Vec3(box.x0()+3.5,y,box.z0()+5.5),Kind.WALK,true));
                    goals.add(new Goal(name+"-floor-"+floor+"-right",new Vec3(box.x0()+21.5,y,box.z0()+19.5),Kind.WALK,true));
                }
                goals.add(new Goal(name+"-exit",new Vec3(door.x()+.5,door.y(),door.z()+.5),Kind.WALK,false));
                goals.add(new Goal(name+"-street-return",new Vec3(c.x()+.5,band*64+1,c.z()+.5),Kind.WALK,false));
            }
            goals.add(new Goal(prefix+"-band-"+band+"-return",new Vec3(c.x()+.5,band*64+1,c.z()+.5),Kind.WALK,false));
        }
        for(;step<256;step++) if(step%4==0||step==255) stair(c,step,prefix+"-surface-ascent-",goals);
        terminal(c,224,prefix+"-surface-landing",goals);
        goals.add(new Goal(prefix+"-surface-hatch",new Vec3(c.x()+2.5,225,c.z()+9.5),Kind.WALK,true));
        for(step=255;step>=0;step--) {
            // Reach the incoming stair's terminal before descending each flight.
            if(step%32==31) terminal(c,-32+(step/32+1)*32,prefix+"-descent-terminal-"+step,goals);
            if(step%4==0||step%32==31) stair(c,step,prefix+"-descent-",goals);
        }
        goals.add(new Goal(prefix+"-station-return",new Vec3(c.x()+.5,-31,c.z()+.5),Kind.WALK,true));
    }
    private static void stair(CityPlanner.Point c,int step,String prefix,List<Goal> goals) {
        int flight=step/32,s=step%32;
        int x=c.x()+2+(flight%2==0?s:31-s);
        goals.add(new Goal(prefix+step,new Vec3(x+.5,-31+step,c.z()+(flight%2==0?7.5:11.5)),Kind.WALK,step%32==31));
    }
    private static void terminal(CityPlanner.Point c,int y,String id,List<Goal> goals) {
        int incoming=(y+32)/32-1;
        goals.add(new Goal(id,new Vec3(c.x()+(incoming%2==0?34.5:1.5),y+1,c.z()+(incoming%2==0?7.5:11.5)),Kind.WALK,true));
    }
}
