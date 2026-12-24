package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Independent six-neighbor oracle, including completely unauthored water-side chunks and seams. */
public final class FluidInterfaceContracts {
    private static long key(int x,int z) {return ((long)x<<32)^(z&0xffffffffL);}
    private static boolean source(byte m,int y) {return m==Material.SEA_WATER.ordinal()||(m<0&&y>OCEAN_FLOOR&&y<SEA);}
    public static void main(String[] args) {
        int assertions=0;
        for(int cx:new int[]{-3,0,5})for(int cz:new int[]{-2,0,7})for(int seed=0;seed<4;seed++) {
            Map<Long,byte[]> region=new HashMap<>();
            for(int x=cx-1;x<=cx+1;x++)for(int z=cz-1;z<=cz+1;z++) {byte[] v=new byte[256*(MAX_Y-MIN_Y)];Arrays.fill(v,(byte)-1);region.put(key(x,z),v);}
            Random random=new Random(seed);
            for(int i=0;i<350;i++) {
                int x=cx*16-1+random.nextInt(18),z=cz*16-1+random.nextInt(18),y=OCEAN_FLOOR-2+random.nextInt(SEA-OCEAN_FLOOR+5);
                byte[] v=region.get(key(Math.floorDiv(x,16),Math.floorDiv(z,16)));
                v[index(Math.floorMod(x,16),y,Math.floorMod(z,16))]=(byte)new Material[]{Material.AIR,Material.FRAME,Material.GLASS,Material.SEA_WATER}[i%4].ordinal();
            }
            byte[] self=region.get(key(cx,cz));int[] lookups={0};
            BitSet actual=FluidInterfaces.sources(cx,cz,self,(x,z)->{lookups[0]++;return region.get(key(x,z));});
            BitSet expected=new BitSet(self.length);
            int[][] directions={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
            for(int at=0;at<self.length;at++) {
                int x=cx*16+at%16,z=cz*16+(at/16)%16,y=MIN_Y+at/256;
                if(!source(self[at],y))continue;
                if(self[at]==Material.SEA_WATER.ordinal()) {expected.set(at);continue;}
                for(int[] d:directions) {
                    int nx=x+d[0],ny=y+d[1],nz=z+d[2];if(ny<MIN_Y||ny>=MAX_Y)continue;
                    byte v=region.get(key(Math.floorDiv(nx,16),Math.floorDiv(nz,16)))[index(Math.floorMod(nx,16),ny,Math.floorMod(nz,16))];
                    if(v>=0&&v!=Material.SEA_WATER.ordinal()){expected.set(at);break;}
                }
            }
            if(!actual.equals(expected))throw new AssertionError("Fluid activation seam oracle mismatch "+cx+":"+cz+" seed="+seed);
            if(lookups[0]!=4)throw new AssertionError("Unexpected nonlocal planner lookup count "+lookups[0]);
            assertions+=2;
        }
        byte[] empty=new byte[256*(MAX_Y-MIN_Y)];Arrays.fill(empty,(byte)-1);
        if(!FluidInterfaces.sources(0,0,empty,(x,z)->empty).isEmpty())throw new AssertionError("Open ordinary ocean should not schedule a whole-ocean tick storm");
        System.out.println("PASS fluid-interface selection: "+(++assertions)+" assertions; independent source/seam oracle; no whole-ocean ticking");
    }
}
