package com.goodcontent.underwatercity.planning;

import java.util.BitSet;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Candidate-only vanilla fluid postprocessing selection; no fluid simulation or native chunk reads. */
public final class FluidInterfaces {
    @FunctionalInterface public interface Lookup { byte[] raster(int chunkX,int chunkZ); }
    @FunctionalInterface public interface BorderLookup { byte[] raster(int chunkX,int chunkZ,ChunkBorder border); }
    private static final int HEIGHT=MAX_Y-MIN_Y;
    private FluidInterfaces() {}
    private static boolean water(byte material,int y) {
        return material==Material.SEA_WATER.ordinal()||(material<0&&y>OCEAN_FLOOR&&y<SEA);
    }
    private static boolean authoredDry(byte material) { return material>=0&&material!=Material.SEA_WATER.ordinal(); }
    // Reference path for full-raster planner contracts.
    public static BitSet sources(int cx,int cz,byte[] self,Lookup lookup) {
        return sourcesFromBorders(cx,cz,self,(x,z,border) -> {
            byte[] full=lookup.raster(x,z);
            if(full.length!=256*HEIGHT)throw new IllegalArgumentException("Neighbor raster height mismatch");
            byte[] compact=new byte[16*HEIGHT];
            for(int y=MIN_Y;y<MAX_Y;y++)for(int t=0;t<16;t++)
                compact[(y-MIN_Y)*16+t]=full[index(border.x(t),y,border.z(t))];
            return compact;
        });
    }
    public static BitSet sourcesFromBorders(int cx,int cz,byte[] self,BorderLookup lookup) {
        if(self.length!=256*HEIGHT)throw new IllegalArgumentException("Full column raster required");
        BitSet result=new BitSet(self.length);
        for(int at=0;at<self.length;at++) {
            if(self[at]==Material.SEA_WATER.ordinal()) { result.set(at); continue; }
            if(!authoredDry(self[at]))continue;
            int x=at%16,z=(at/16)%16,y=MIN_Y+at/256;
            if(x>0&&water(self[at-1],y))result.set(at-1);
            if(x<15&&water(self[at+1],y))result.set(at+1);
            if(z>0&&water(self[at-16],y))result.set(at-16);
            if(z<15&&water(self[at+16],y))result.set(at+16);
            if(y>MIN_Y&&water(self[at-256],y-1))result.set(at-256);
            if(y<MAX_Y-1&&water(self[at+256],y+1))result.set(at+256);
        }
        // The water side owns each mark, even when every cell in that chunk is ordinary ocean.
        for(ChunkBorder border:ChunkBorder.values()) {
            byte[] neighbor=lookup.raster(cx+border.dx,cz+border.dz,border.opposite());
            if(neighbor.length!=16*HEIGHT)throw new IllegalArgumentException("Neighbor border height mismatch");
            for(int y=MIN_Y;y<MAX_Y;y++)for(int t=0;t<16;t++) {
                int own=index(border.x(t),y,border.z(t));
                if(water(self[own],y)&&authoredDry(neighbor[(y-MIN_Y)*16+t]))result.set(own);
            }
        }
        return result;
    }
}
