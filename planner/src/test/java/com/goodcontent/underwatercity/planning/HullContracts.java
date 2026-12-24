package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Whole authored dry-air envelope, not just chosen goals. Native activated-fluid proof remains separate. */
public final class HullContracts {
    private static final int[][] DIR={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static boolean water(byte m,int y) {return m==Material.SEA_WATER.ordinal()||(m<0&&y>OCEAN_FLOOR&&y<SEA);}
    private static boolean thin(byte m) {return m==Material.AIR.ordinal()||m==Material.SEA_WATER.ordinal()||m==Material.RAIL_EAST.ordinal()||m==Material.RAIL_SOUTH.ordinal()||m>=Material.SIGN_NORTH.ordinal()&&m<=Material.SIGN_WEST.ordinal();}
    public static void main(String[] args) {
        long checked=0;
        for(long seed:new long[]{0,1,7,42,7182,8675309,-1,-7182}) {
            var planner=new MetropolisPlanner(seed);var b=planner.blueprint(0,0);
            Map<Long,byte[]> cache=new LinkedHashMap<>(160,.75f,true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Long,byte[]> e) {return size()>160;}
            };
            class Voxels {
                byte at(int x,int y,int z) {
                    if(y<MIN_Y||y>=MAX_Y)return -1;
                    int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);long key=((long)cx<<32)^(cz&0xffffffffL);
                    byte[] data=cache.computeIfAbsent(key,k->planner.chunk(cx,cz).rasterize(cx,cz));
                    return data[index(Math.floorMod(x,16),y,Math.floorMod(z,16))];
                }
            }
            var v=new Voxels();long dry=0;
            for(var c:b.columns()) {
                byte[] data=planner.chunk(c.x(),c.z()).rasterize(c.x(),c.z());
                for(int at=0;at<data.length;at++) {
                    if(data[at]!=Material.AIR.ordinal())continue;
                    int x=c.x()*16+at%16,z=c.z()*16+(at/16)%16,y=MIN_Y+at/256;
                    for(int[] d:DIR)if(water(v.at(x+d[0],y+d[1],z+d[2]),y+d[1]))
                        throw new AssertionError("Authored dry envelope open to source water seed="+seed+" at "+new Point(x,y,z)+" face="+Arrays.toString(d));
                    dry++;
                }
            }
            for(var s:b.signs()) {
                var p=s.position();int dx=0,dz=0;
                switch(s.facing()) {case SIGN_NORTH->dz=1;case SIGN_SOUTH->dz=-1;case SIGN_EAST->dx=-1;case SIGN_WEST->dx=1;default->throw new AssertionError("Non-sign facing");}
                if(thin(v.at(p.x()+dx,p.y(),p.z()+dz)))throw new AssertionError("Wayfinding sign lacks full backing "+s.id());
                for(int[] d:DIR)if(water(v.at(p.x()+d[0],p.y()+d[1],p.z()+d[2]),p.y()+d[1]))throw new AssertionError("Dry sign exposed to waterlogging "+s.id());
                if(s.lines().stream().allMatch(String::isBlank)||s.lines().stream().anyMatch(line->line.length()>15))throw new AssertionError("Unreadable sign payload contract "+s.id());
            }
            if(dry<100000)throw new AssertionError("Unexpectedly incomplete dry envelope");
            checked+=dry;
            System.out.println("PASS authored hull seed="+seed+" dry_air="+dry+" signs="+b.signs().size()+" cache_columns="+cache.size()+"; NOT native fluid acceptance");
        }
        System.out.println("PASS complete dry-envelope adjacency: "+checked+" air cells, six faces; eight frozen showcase seeds");
    }
}
