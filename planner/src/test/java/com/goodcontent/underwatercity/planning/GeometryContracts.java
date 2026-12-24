package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Conservative full-voxel walkability. Native stair shapes remain a separate integration gate. */
public final class GeometryContracts {
    private static final int WIDTH=192, HEIGHT=288, LOW=-40;
    private final int x0,z0;
    private final byte[] blocks=new byte[WIDTH*WIDTH*HEIGHT];
    private final BitSet reached=new BitSet(blocks.length);
    private GeometryContracts(City city) {
        x0=city.center().x()-96; z0=city.center().z()-96;
        Arrays.fill(blocks,(byte)-1);
        for(Placement p:city.placements()) {
            Box b=p.box();
            for(int y=Math.max(LOW,b.y0());y<Math.min(LOW+HEIGHT,b.y1());y++)
                for(int z=Math.max(z0,b.z0());z<Math.min(z0+WIDTH,b.z1());z++)
                    for(int x=Math.max(x0,b.x0());x<Math.min(x0+WIDTH,b.x1());x++)
                        blocks[index(x,y,z)]=(byte)p.material().ordinal();
        }
    }
    private int index(int x,int y,int z) { return ((y-LOW)*WIDTH+(z-z0))*WIDTH+(x-x0); }
    private boolean bounds(int x,int y,int z) { return x>=x0&&x<x0+WIDTH&&z>=z0&&z<z0+WIDTH&&y>LOW&&y<LOW+HEIGHT-1; }
    private boolean air(byte b) { return b==Material.AIR.ordinal()||b==Material.RAIL_EAST.ordinal()||b==Material.RAIL_SOUTH.ordinal(); }
    private boolean walkable(int x,int y,int z) {
        if(!bounds(x,y,z)) return false;
        byte floor=blocks[index(x,y-1,z)];
        return air(blocks[index(x,y,z)])&&air(blocks[index(x,y+1,z)])&&floor>=0&&!air(floor);
    }
    private void search(Point origin) {
        if(!walkable(origin.x(),origin.y(),origin.z())) throw new AssertionError("Station not walkable: "+origin);
        int[] queue=new int[blocks.length]; int head=0,tail=0;
        int start=index(origin.x(),origin.y(),origin.z()); reached.set(start); queue[tail++]=start;
        int[] dx={1,-1,0,0},dz={0,0,1,-1};
        while(head<tail) {
            int at=queue[head++],x=x0+at%WIDTH,z=z0+(at/WIDTH)%WIDTH,y=LOW+at/(WIDTH*WIDTH);
            for(int d=0;d<4;d++) for(int dy=-1;dy<=1;dy++) {
                int nx=x+dx[d],ny=y+dy,nz=z+dz[d];
                if(!walkable(nx,ny,nz)) continue;
                // An ascent also requires head clearance at the departure position.
                if(dy>0&&!air(blocks[index(x,y+2,z)])) continue;
                // A descent cannot pass through the side of a wall.
                if(dy<0&&!air(blocks[index(nx,y+1,nz)])) continue;
                int next=index(nx,ny,nz);
                if(!reached.get(next)) { reached.set(next); queue[tail++]=next; }
            }
        }
    }
    private void requireReachable(Point p,String name) {
        if(!bounds(p.x(),p.y(),p.z())||!reached.get(index(p.x(),p.y(),p.z()))) {
            for(int z=p.z()-18;z<=p.z()+10;z++) {
                StringBuilder line=new StringBuilder();
                for(int x=p.x()-18;x<=p.x()+10;x++) {
                    if(!bounds(x,p.y(),z)) { line.append('?'); continue; }
                    int at=index(x,p.y(),z);
                    line.append(reached.get(at)?'+':walkable(x,p.y(),z)?'.':air(blocks[at])?'o':'#');
                }
                System.err.println(line);
            }
            throw new AssertionError("Unreachable "+name+" at "+p+" (voxel="+(bounds(p.x(),p.y(),p.z())?blocks[index(p.x(),p.y(),p.z())]:-99)+")");
        }
    }
    public static void verify() {
        for(int seed=0;seed<32;seed++) {
            City city=new CityPlanner(seed).city(0,0);
            GeometryContracts g=new GeometryContracts(city);
            g.search(new Point(city.center().x(),-31,city.center().z()));
            for(Building b:city.buildings()) {
                for(Point entrance:b.entrances()) g.requireReachable(entrance,"seed="+seed+" "+b.id()+" entrance");
                Box box=b.envelope();
                for(int y=box.y0()+1;y<box.y1()-1;y+=6) {
                    // Real occupied space on BOTH sides of the partition; x+17
                    // is now the access shell wall, not an interior floor point.
                    g.requireReachable(new Point(box.x0()+6,y,box.z0()+6),"seed="+seed+" "+b.id()+" left room");
                    g.requireReachable(new Point(box.x0()+18,y,box.z0()+15),"seed="+seed+" "+b.id()+" right room");
                    g.requireReachable(new Point(box.x0()+3,y,box.z0()+5),"seed="+seed+" "+b.id()+" left furnishing view");
                    g.requireReachable(new Point(box.x0()+21,y,box.z0()+19),"seed="+seed+" "+b.id()+" right furnishing view");
                    if(y>box.y0()+1) g.requireReachable(new Point(box.x0()+9,y,box.z0()+17),"seed="+seed+" "+b.id()+" supported stair-edge view");
                }
            }
            for(int y:new int[]{0,64,128,224}) g.requireReachable(new Point(city.center().x(),y+1,city.center().z()),"seed="+seed+" elevation="+y);
        }
        System.out.println("PASS voxel reachability: 32 seeds, all entrances/floors, station, three occupied bands and surface landing");
    }
    public static void main(String[] args) { verify(); }
}
