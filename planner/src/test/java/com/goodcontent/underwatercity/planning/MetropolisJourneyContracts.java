package com.goodcontent.underwatercity.planning;

import java.util.*;

/** Standalone pure intent contracts, NOT native traversal evidence. Root runs only in an approved slot. */
public final class MetropolisJourneyContracts {
    private static int checks;
    private static void check(boolean result,String message) {checks++;if(!result)throw new AssertionError(message);}
    static void checkEastNeighborAdmission() {
        var planner=new MetropolisPlanner(7182);
        var city=planner.blueprint(0,0);
        check(MetropolisJourneyPlan.rail(city,planner.blueprint(1,0)).size()==9,"adjacent east itinerary retained");
        for(var region:List.of(new int[]{2,0},new int[]{1,1})) {
            try {
                MetropolisJourneyPlan.rail(city,planner.blueprint(region[0],region[1]));
            } catch(IllegalArgumentException expected) {
                check(expected.getMessage().contains("immediately adjacent east region"),"correct non-neighbor diagnostic");
                continue;
            }
            throw new AssertionError("accepted nonneighbor "+Arrays.toString(region));
        }
    }
    public static void main(String[] args) {
        checkEastNeighborAdmission();
        var expected=List.of("spine-central","band-0","district-manufacturing","district-utilities","spine-west","band-64","district-civic","district-exchange","spine-central-upper","band-128","district-residential","district-exterior_works","spine-east","surface-overlook");
        for(long seed:new long[]{7182,0,-1,Long.MIN_VALUE,Long.MAX_VALUE}) {
            var planner=new MetropolisPlanner(seed);var city=planner.blueprint(0,0);var neighbor=planner.blueprint(1,0);var c=city.layout().center();
            var walk=MetropolisJourneyPlan.walk(city);
            check(walk.stream().map(MetropolisJourneyPlan.Goal::id).distinct().count()==walk.size(),"Unique goals");
            check(walk.stream().filter(g->!g.milestone().isEmpty()).map(MetropolisJourneyPlan.Goal::milestone).toList().equals(expected),"All ordered actual district/band/spine milestones");
            check(walk.get(0).x()==c.x()+.5&&walk.get(0).y()==-31&&walk.get(0).z()==c.z()+.5,"Standing transit entry");
            check(walk.stream().filter(g->g.id().startsWith("flight-")).count()==8,"Eight actual32m switchback flights");
            for(int i=0;i<walk.size();i++) {
                var goal=walk.get(i);check(goal.kind().equals("WALK"),"No relocation intentions");
                check(Math.abs(goal.x()-c.x())<400&&Math.abs(goal.z()-c.z())<400&&goal.y()>=-31&&goal.y()<=225,"Bounded city intentions");
                if(i>0){var previous=walk.get(i-1);double dx=goal.x()-previous.x(),dy=goal.y()-previous.y(),dz=goal.z()-previous.z();check(dx*dx+dy*dy+dz*dz<=2500&&Math.abs(dy)<=32,"Loaded-only local search segments");}
            }
            for(var district:city.layout().districts()) {
                var room=city.rooms().stream().filter(r->r.pieceId().equals(district.id()+"/public-atrium")&&r.purpose().equals("district assembly and discovery")).findFirst().orElseThrow();var point=room.standing();String name="district-"+district.kind().name().toLowerCase(Locale.ROOT);
                var actual=walk.stream().filter(g->g.milestone().equals(name)).findFirst().orElseThrow();check(actual.x()==point.x()+.5&&actual.y()==point.y()&&actual.z()==point.z()+.5,"Actual public assembly, not bounding centre fiction");
            }
            var rail=MetropolisJourneyPlan.rail(city,neighbor);check(rail.size()==9,"Two complete ordinary rail legs");
            check(rail.get(2).kind().equals("BOARD")&&rail.get(6).kind().equals("BOARD"),"Two native item carts");
            check(rail.get(3).kind().equals("EAST")&&rail.get(7).kind().equals("WEST"),"Actual bidirectional itinerary");
            check(rail.get(3).x()-rail.get(2).x()>880&&rail.get(6).x()-rail.get(7).x()>880,"Actual intercity ocean separation");
            check(rail.get(8).kind().equals("DISMOUNT"),"Natural final dismount");
        }
        System.out.println("PASS pure metropolis journey intentions checks="+checks+" native_traversal=false");
    }
}
