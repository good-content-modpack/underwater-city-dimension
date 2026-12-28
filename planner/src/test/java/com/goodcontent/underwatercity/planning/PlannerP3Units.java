package com.goodcontent.underwatercity.planning;

import static com.goodcontent.underwatercity.planning.CityPlanner.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Targeted pure admission/diagram checks, no world generation or export. */
public final class PlannerP3Units {
    public static void main(String[] args) {
        MetropolisJourneyContracts.checkEastNeighborAdmission();
        var bounds = new Box(-20, 10, 4, -1, 22, 11);
        for (Facing facing : Facing.values()) {
            switch (facing) {
                case NORTH, SOUTH -> rejects(() -> parcel(facing,bounds), "only on east and west");
                case WEST -> require(parcel(facing,bounds).entrance().equals(new Point(-20,11,7)), "west non-square entrance");
                case EAST -> require(parcel(facing,bounds).entrance().equals(new Point(-2,11,7)), "east non-square entrance");
            }
        }
        for (int offset : new int[]{0,-1,1,-2,2}) {
            var shortBend = new CityPlanner(0) {
                @Override public Point center(int rx,int rz) { return new Point(rx*1024+rz*offset,-32,rz*1024); }
            };
            rejects(() -> shortBend.transport(0,0,false),"Only east intercity transit");
            var east=shortBend.transport(0,0,true);
            require(east.stream().anyMatch(p -> p.material()==Material.POWER),"east backing retained");
            require(east.stream().noneMatch(p -> p.material()==Material.RAIL_SOUTH),"no new south rails");
        }
        var planner=new CityPlanner(7182);
        var layout=new MetropolisLayout(7182).plan(0,0,planner.center(0,0));
        int width=layout.bounds().x1()-layout.bounds().x0();
        require(width==705&&MetropolisReview.svg(layout,0).contains(width+"-block reserved urban envelope"),"exclusive SVG extent");
        System.out.println("Planner P3 checks passed: adjacent-east itinerary, east-only transit and parcels, exclusive diagram extent");
    }
    private static Parcel parcel(Facing facing,Box bounds) {
        return new Parcel("test","test",Purpose.HOUSING,facing,bounds,1,7,false);
    }
    private static void rejects(Runnable action,String message) {
        try {action.run();} catch(IllegalArgumentException expected) {
            require(expected.getMessage().contains(message),"wrong admission failure: "+expected);
            return;
        }
        throw new AssertionError("unexpected admission");
    }
    private static void require(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
