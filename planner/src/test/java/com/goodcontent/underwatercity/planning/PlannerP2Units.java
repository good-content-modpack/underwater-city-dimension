package com.goodcontent.underwatercity.planning;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Exact ordered planner and output-boundary units, no runtime or evidence export. */
public final class PlannerP2Units {
    public static void main(String[] args) throws Exception {
        MetropolisSupportContracts.checkIndexMutations();
        var legacy = new CityPlanner(7182);
        var metro = new MetropolisPlanner(7182);
        require(golden(legacy).equals("cb7d808a0fdc3c194a338bd1ce2aa2c2c3bb05a055c7fb761054238cdd9c4667"), "legacy v11 placement golden");
        require(golden(metro).equals("9ee8cc32997ec809b4f207508d805a896137c2c0efbdf25bbd0096979a2e5ee8"), "v12 full pre-index placement list");
        for (var planner : List.of(legacy,metro)) {
            int cz=planner.center(0,0).z()>>4;
            for (int cx : new int[]{32,33,34,64}) {
                var center=planner.center(0,0);
                int z=Math.floorMod(center.z(),16);
                var chunk=planner.chunk(cx,cz);
                for (int x=0;x<16;x++) if(cx*16+x>=center.x()-2) {
                    byte[] raster=chunk.rasterizeColumn(cx*16+x,cz*16+z);
                    require(raster[-32-MIN_Y]==(byte)Material.POWER.ordinal(), "rail backing");
                    require(raster[-31-MIN_Y]==(byte)Material.RAIL_EAST.ordinal(), "east rail");
                    require(raster[-30-MIN_Y]==(byte)Material.AIR.ordinal()&&raster[-29-MIN_Y]==(byte)Material.AIR.ordinal(), "clear transit headroom");
                }
            }
        }
        var a=new Placement("x",new Box(15,-31,0,16,-30,1),Material.RAIL_EAST);
        var b=new Placement("z",a.box(),Material.RAIL_SOUTH);
        var backing=new Placement("power",new Box(15,-32,0,16,-31,1),Material.POWER);
        var overlay=new ArrayList<Placement>();
        appendTransitOverlay(overlay,List.of(backing,a,b,a,b),"/test-headroom");
        require(overlay.size()==3&&overlay.get(0).equals(backing)&&overlay.get(1).equals(b)
                &&overlay.get(2).material()==Material.AIR,"single last-writer overlay including cross-direction overlap");
        var temp=Files.createTempDirectory("metro-review-claim-unit");
        var claim=temp.resolve("parent/candidate");
        MetropolisReview.claimDestination(claim);
        var later=Files.writeString(claim.resolve("plan.json"),"previous evidence");
        try {
            MetropolisReview.claimDestination(claim);
            throw new AssertionError("existing destination was accepted");
        } catch (FileAlreadyExistsException expected) {
            require(Files.readString(later).equals("previous evidence"),"prior report stays unchanged");
            try(var paths=Files.list(claim)) { require(paths.count()==1,"no partial files"); }
        }
        System.out.println("Planner P2 units passed: ordered neighborhood bounds and duplicates, v11/v12 placement goldens, transit backing/rail/headroom and exclusive review claim");
    }
    private static String golden(CityPlanner planner) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(planner.city(0,0).placements().toString().getBytes(StandardCharsets.UTF_8)));
    }
    private static void require(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
}
