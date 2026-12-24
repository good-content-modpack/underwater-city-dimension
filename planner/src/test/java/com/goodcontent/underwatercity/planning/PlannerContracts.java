package com.goodcontent.underwatercity.planning;

import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Dependency-free, failing assertions even when JVM -ea is absent. */
public final class PlannerContracts {
    private static int checks;
    private static void require(boolean condition,String message) {
        checks++; if(!condition) throw new AssertionError(message);
    }
    private static String digest(ChunkPlan plan,int x,int z) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(plan.rasterize(x,z)));
    }
    public static void main(String[] args) throws Exception {
        for(int seed=0;seed<32;seed++) {
            CityPlanner p=new CityPlanner(seed);
            for(int rx:new int[]{-1,0,1}) {
                City a=p.city(rx,0),b=p.city(rx+1,0);
                require(a.equals(new CityPlanner(seed).city(rx,0)),"pure recomputation seed="+seed);
                require(a.buildings().size()==12,"three populated elevation bands");
                require(a.buildings().stream().map(v->v.envelope().y0()).distinct().count()==3,"layering");
                require(a.placements().stream().allMatch(v->v.box().y0()>=MIN_Y&&v.box().y1()<=MAX_Y),"height bounds");
                require(a.buildings().stream().allMatch(v->v.entrances().size()==1),"explicit entrances");
                require(a.connections().stream().filter(v->v.kind().equals("stairs")).count()==9,"vertical circulation");
                boolean industrial=a.identity().equals("industrial-civic");
                long beds=a.placements().stream().filter(v->v.material()==Material.BED_HEAD_NORTH).count();
                require(industrial?beds==0:beds>=48,"purposeful residential furnishings, not palette-only styles");
                require(a.placements().stream().anyMatch(v->v.material()==(industrial?Material.SMITHING_TABLE:Material.CRAFTING_TABLE)),"functional work/domestic spaces");
                require(a.placements().stream().anyMatch(v->v.id().contains(industrial?"/office-partition-":"/partition-")),"distinct upper-floor room layouts");
                if(industrial) require(a.placements().stream().noneMatch(v->v.id().contains("/office-partition-0-")),"industrial ground-floor open workshops");
                for(Placement bed:a.placements()) if(bed.material()==Material.BED_HEAD_NORTH)
                    require(a.placements().stream().anyMatch(v->v.material()==Material.BED_FOOT_NORTH&&v.box().contains(bed.box().x0(),bed.box().y0(),bed.box().z0()+1)),"complete north-facing bed pair");
                require(b.center().x()-a.center().x()>900,"ocean separates cities");
                for(int i=0;i<a.buildings().size();i++) for(int j=i+1;j<a.buildings().size();j++) {
                    Box x=a.buildings().get(i).envelope(),y=a.buildings().get(j).envelope();
                    require(x.x1()<=y.x0()||y.x1()<=x.x0()||x.z1()<=y.z0()||y.z1()<=x.z0()||x.y1()<=y.y0()||y.y1()<=x.y0(),"building overlap");
                }
            }
        }
        CityPlanner p=new CityPlanner(7182);
        Point c=p.center(0,0);
        List<int[]> chunks=new ArrayList<>();
        for(int z=-2;z<=2;z++) for(int x=-2;x<=2;x++) chunks.add(new int[]{Math.floorDiv(c.x(),16)+x,Math.floorDiv(c.z(),16)+z});
        Map<String,String> expected=new TreeMap<>();
        for(int[] q:chunks) expected.put(Arrays.toString(q),digest(p.chunk(q[0],q[1]),q[0],q[1]));
        Collections.reverse(chunks);
        for(int[] q:chunks) require(expected.get(Arrays.toString(q)).equals(digest(new CityPlanner(7182).chunk(q[0],q[1]),q[0],q[1])),"reverse generation");
        Collections.shuffle(chunks,new Random(123));
        ExecutorService pool=Executors.newFixedThreadPool(4);
        try {
            List<Future<Boolean>> jobs=new ArrayList<>();
            for(int[] q:chunks) jobs.add(pool.submit(()->expected.get(Arrays.toString(q)).equals(digest(p.chunk(q[0],q[1]),q[0],q[1]))));
            for(Future<Boolean> f:jobs) require(f.get(30,TimeUnit.SECONDS),"concurrent generation");
        } finally { pool.shutdownNow(); }
        // Chunk ownership and exact floor division on negative coordinates.
        for(int[] q:List.of(new int[]{-33,-33},new int[]{31,31},new int[]{32,32},new int[]{63,32})) {
            ChunkPlan cp=p.chunk(q[0],q[1]);
            for(Placement v:cp.placements()) require(v.box().intersectsChunk(q[0]*16,q[1]*16),"chunk clipping");
            byte[] raster=cp.rasterize(q[0],q[1]);
            require(raster.length==98304,"exact chunk-owned buffer");
            for(int y=MIN_Y;y<MAX_Y;y+=17) for(int z=0;z<16;z+=5) for(int x=0;x<16;x+=5) {
                byte value=-1;
                for(Placement v:cp.placements()) if(v.box().contains(q[0]*16+x,y,q[1]*16+z)) value=(byte)v.material().ordinal();
                require(value==raster[index(x,y,z)],"materialisation matches abstract plan");
            }
        }
        // Final composed voxels, not merely the transport placement list: city
        // foundations must not obstruct the actual powered line at either station.
        Map<String,byte[]> transitChunks=new HashMap<>();
        Point start=p.center(20,20),end=p.center(21,20);
        for(int x=start.x();x<=end.x();x++) {
            int cx=Math.floorDiv(x,16),cz=Math.floorDiv(start.z(),16);
            byte[] voxel=transitChunks.computeIfAbsent(cx+":"+cz,key->p.chunk(cx,cz).rasterize(cx,cz));
            int lx=Math.floorMod(x,16),lz=Math.floorMod(start.z(),16);
            require(voxel[index(lx,-31,lz)]==(byte)Material.RAIL_EAST.ordinal(),"final powered transit line");
            for(int y=-30;y<=-29;y++) require(voxel[index(lx,y,lz)]==(byte)Material.AIR.ordinal(),"final rail headroom across city foundations");
        }
        for(Placement light:p.city(20,20).placements()) if(light.material()==Material.LIGHT) {
            Box box=light.box(); int cx=Math.floorDiv(box.x0(),16),cz=Math.floorDiv(box.z0(),16);
            byte[] voxel=transitChunks.computeIfAbsent(cx+":"+cz,key->p.chunk(cx,cz).rasterize(cx,cz));
            require(voxel[index(Math.floorMod(box.x0(),16),box.y0(),Math.floorMod(box.z0(),16))]==(byte)Material.LIGHT.ordinal(),
                    "final city carving retained authored light "+light.id());
        }
        // Regression for the complete native scan's lost far-wall support:
        // both corridor ribs must survive final air carving and have footings.
        List<Placement> bridge=p.structuralModule("bridge");
        for(int x=0;x<=32;x+=4) for(int z:new int[]{-3,3}) {
            Material wall=null,foot=null;
            for(Placement placement:bridge) {
                if(placement.box().contains(x,1,z)) wall=placement.material();
                if(placement.box().contains(x,-1,z)) foot=placement.material();
            }
            require(wall==Material.FRAME,"both outer-wall ribs survive circulation union");
            require(foot==Material.FRAME,"both outer-wall ribs have real foundations");
        }
        for(Building building:p.city(20,20).buildings()) {
            Box box=building.envelope();
            for(int floor=0;floor<(box.y1()-box.y0()-1)/6;floor++) {
                int y=box.y0()+floor*6+1;
                if(floor>0) for(Placement light:p.city(20,20).placements()) if(light.material()==Material.LIGHT&&light.id().startsWith(building.id()+"/")) {
                    Box lamp=light.box();
                    boolean stairHeadroom=lamp.x0()>=box.x0()+2&&lamp.x0()<box.x0()+10&&lamp.z0()>=box.z0()+16&&lamp.z0()<box.z0()+19
                            &&lamp.y0()>=box.y0()+1&&lamp.y0()<box.y1()+6;
                    require(!stairHeadroom,"ceiling fixtures do not obstruct internal stair headroom");
                }
                for(int z=4;z<24;z+=4) {
                    int wx=box.x0()+12,wz=box.z0()+z;
                    int cx=Math.floorDiv(wx,16),cz=Math.floorDiv(wz,16);
                    byte[] voxel=transitChunks.computeIfAbsent(cx+":"+cz,key->p.chunk(cx,cz).rasterize(cx,cz));
                    require(voxel[index(Math.floorMod(wx,16),y,Math.floorMod(wz,16))]==(byte)Material.FRAME.ordinal(),
                            "room partition retains supporting bay ribs");
                }
            }
        }
        Point regression=p.center(6,7);
        int columnX=regression.x()-57,columnZ=regression.z();
        int columnCx=Math.floorDiv(columnX,16),columnCz=Math.floorDiv(columnZ,16);
        byte[] columnVoxel=p.chunk(columnCx,columnCz).rasterize(columnCx,columnCz);
        for(int y:new int[]{1,2,3,4,65,66,67,68,122})
            require(columnVoxel[index(Math.floorMod(columnX,16),y,Math.floorMod(columnZ,16))]==(byte)Material.FRAME.ordinal(),
                    "upper access column remains continuous across lower promenades");
        long routeLights=p.transport(20,20,true).stream().filter(v->v.material()==Material.LIGHT).count();
        require(routeLights>=80,"long transport route has periodic ceiling lights");
        boolean immutable=false;
        try { p.city(0,0).placements().clear(); } catch(UnsupportedOperationException e) { immutable=true; }
        require(immutable,"plans are immutable");
        System.out.println("PASS planner contracts: "+checks+" assertions; 32 seeds; serial/reverse/shuffled/concurrent chunks");
        GeometryContracts.verify();
    }
}
