package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Pure intentions only. These points are NOT evidence of native movement or reachability. */
public final class MetropolisJourneyPlan {
    public record Goal(String id,String kind,double x,double y,double z,String milestone) {}
    private final List<Goal> goals=new ArrayList<>();
    private final MetropolisBlueprint city;
    private int serial;
    private MetropolisJourneyPlan(MetropolisBlueprint city) { this.city=city; }
    private void add(String id,String kind,double x,double y,double z,String milestone) {
        goals.add(new Goal(id,kind,x,y,z,milestone));
    }
    private Goal last() { return goals.get(goals.size()-1); }
    private void flat(double x,double y,double z) {
        Goal from=last();
        if(Math.abs(from.y()-y)>.001)throw new IllegalArgumentException("Nonflat ordinary corridor intention");
        int n=Math.max(1,(int)Math.ceil(Math.max(Math.abs(x-from.x()),Math.abs(z-from.z()))/16));
        for(int i=1;i<=n;i++) add("walk-"+(serial++),"WALK",from.x()+(x-from.x())*i/n,y,from.z()+(z-from.z())*i/n,"");
    }
    private void mark(String name) { var p=last();add(name,"WALK",p.x(),p.y(),p.z(),name); }
    private void district(DistrictKind kind) {
        var district=city.layout().districts().stream().filter(d->d.kind()==kind).findFirst().orElseThrow();
        var c=district.center();var origin=city.layout().center();
        flat(c.x()+.5,c.y()+1,origin.z()+.5);flat(c.x()+.5,c.y()+1,c.z()+.5);
        var room=city.rooms().stream().filter(r->r.pieceId().equals(district.id()+"/public-atrium")&&r.purpose().equals("district assembly and discovery")).findFirst().orElseThrow();var p=room.standing();
        flat(p.x()+.5,p.y(),p.z()+.5);mark("district-"+kind.name().toLowerCase(Locale.ROOT));
        flat(c.x()+.5,c.y()+1,c.z()+.5);flat(c.x()+.5,c.y()+1,origin.z()+.5);
    }
    private void spine(int offset,int bottom,int top,String name,boolean surface) {
        var c=city.layout().center();double x=c.x()+offset,z=c.z();
        flat(x+.5,bottom+1,z+.5);flat(x+.5,bottom+1,z+6.5);
        for(int floor=bottom;floor<top;floor+=32) {
            boolean east=((floor+32)/32)%2==0;double start=x+(east?-1.5:33.5),end=x+(east?33.5:-1.5),lane=z+(east?8.5:12.5);
            flat(start,floor+1,z+6.5);flat(start,floor+1,lane);
            add("flight-"+name+"-"+floor,"WALK",end,floor+33,lane,"");
            flat(end,floor+33,z+6.5);
        }
        mark("spine-"+name);
        if(surface) {
            flat(x+35.5,top+1,z+6.5);flat(x+35.5,top+1,z+9.5);
            var room=city.rooms().stream().filter(r->r.pieceId().equals(city.layout().id()+"/spine/"+(int)x)&&r.purpose().equals("surface-overlook")).findFirst().orElseThrow();var p=room.standing();
            flat(p.x()+.5,p.y(),p.z()+.5);mark("surface-overlook");
        } else {flat(x+.5,top+1,z+6.5);flat(x+.5,top+1,z+.5);mark("band-"+top);}
    }
    public static List<Goal> walk(MetropolisBlueprint city) {
        var plan=new MetropolisJourneyPlan(city);var c=city.layout().center();
        plan.add("transit-entry","WALK",c.x()+.5,-31,c.z()+.5,"");
        plan.spine(0,-32,0,"central",false);
        plan.district(DistrictKind.MANUFACTURING);plan.district(DistrictKind.UTILITIES);
        plan.spine(-224,0,64,"west",false);
        plan.district(DistrictKind.CIVIC);plan.district(DistrictKind.EXCHANGE);
        // The central spine has two visits, so give the second a unique milestone name.
        plan.spine(0,64,128,"central-upper",false);
        plan.district(DistrictKind.RESIDENTIAL);plan.district(DistrictKind.EXTERIOR_WORKS);
        plan.spine(224,128,224,"east",true);
        return List.copyOf(plan.goals);
    }
    public static List<Goal> rail(MetropolisBlueprint city,MetropolisBlueprint neighbor) {
        var origin=city.layout();var destination=neighbor.layout();
        var a=origin.center();var b=destination.center();
        if(destination.regionZ()!=origin.regionZ()||(long)destination.regionX()-origin.regionX()!=1
                ||a.z()!=b.z()||(long)b.x()-a.x()<900)
            throw new IllegalArgumentException("Expected the immediately adjacent east region for transit");
        return List.of(new Goal("rail-entry","WALK",a.x()+.5,-31,a.z()-3.5,"city-0"),
            new Goal("east-board-edge","WALK",a.x()+.5,-31,a.z()-1.5,""),
            new Goal("board-east","BOARD",a.x()+.5,-31,a.z()+.5,""),
            new Goal("ride-east","EAST",b.x()-12+.5,-31,b.z()+.5,"city-1"),
            new Goal("dismount-east","DISMOUNT",b.x()-12+.5,-31,b.z()+.5,""),
            new Goal("west-board-edge","WALK",b.x()+.5,-31,b.z()-1.5,""),
            new Goal("board-west","BOARD",b.x()+.5,-31,b.z()+.5,""),
            new Goal("ride-west","WEST",a.x()+12+.5,-31,a.z()+.5,"city-0-return"),
            new Goal("dismount-west","DISMOUNT",a.x()+12+.5,-31,a.z()+.5,""));
    }
}
