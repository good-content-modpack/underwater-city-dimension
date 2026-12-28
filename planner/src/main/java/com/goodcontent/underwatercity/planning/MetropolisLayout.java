package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Versioned, Minecraft-free city topology. Geometry consumes these exact parcels and routes. */
public final class MetropolisLayout {
    public static final int SCHEMA = 1, HALF_WIDTH = 352;
    public enum DistrictKind { CIVIC, RESIDENTIAL, MANUFACTURING, UTILITIES, EXCHANGE, EXTERIOR_WORKS }
    public enum Purpose { HOUSING, WORKSHOP, FACTORY_HALL, WAREHOUSE, UTILITY_PLANT, MAINTENANCE_DEPOT,
        EXCHANGE_HALL, CIVIC_HALL, STATION, OBSERVATION_GALLERY, SERVICE_TOWER, PUBLIC_CONCOURSE }
    public enum Facing { EAST, WEST, NORTH, SOUTH }
    public record Parcel(String id, String districtId, Purpose purpose, Facing facing, Box bounds,
                         int floors, int floorHeight, boolean damaged) {
        public Parcel {
            if(facing!=Facing.WEST&&facing!=Facing.EAST)
                throw new IllegalArgumentException("Parcel entrances are authored only on east and west faces");
        }
        public Point entrance() {
            return new Point(facing == Facing.WEST ? bounds.x0() : bounds.x1()-1,
                    bounds.y0()+1, (bounds.z0()+bounds.z1()-1)/2);
        }
    }
    public record District(String id, DistrictKind kind, Point center, Box bounds, List<Parcel> parcels) {
        public District { parcels=List.copyOf(parcels); }
    }
    /** Floor-level centerline; endpoints are split at every same-level junction. */
    public record Route(String id, Point from, Point to, String kind) {
        public Route {
            int axes=(from.x()!=to.x()?1:0)+(from.y()!=to.y()?1:0)+(from.z()!=to.z()?1:0);
            if(axes!=1) throw new IllegalArgumentException("Non-orthogonal or empty route "+id);
        }
    }
    public record Layout(String id, int regionX, int regionZ, Point center, Box bounds,
                         List<District> districts, List<Route> routes, List<Point> verticalShafts) {
        public Layout { districts=List.copyOf(districts); routes=List.copyOf(routes); verticalShafts=List.copyOf(verticalShafts); }
        public List<Parcel> parcels() { return districts.stream().flatMap(d->d.parcels().stream()).toList(); }
    }
    private final long seed;
    public MetropolisLayout(long seed) { this.seed=seed; }
    private long keyed(int rx,int rz,int key) {
        long v=seed^((long)rx*0x9E3779B97F4A7C15L)^((long)rz*0xC2B2AE3D27D4EB4FL)^key;
        v=(v^(v>>>30))*0xBF58476D1CE4E5B9L; v=(v^(v>>>27))*0x94D049BB133111EBL;
        return v^(v>>>31);
    }
    private static void route(List<Route> out,String id,Point a,Point b,String kind) {
        if(!a.equals(b)) out.add(new Route(id,a,b,kind));
    }
    private static Point p(Point c,int x,int y,int z) { return new Point(c.x()+x,y,c.z()+z); }
    public Layout plan(int rx,int rz,Point c) {
        String id="metropolis:"+SCHEMA+":"+rx+":"+rz;
        List<District> districts=new ArrayList<>(); List<Route> raw=new ArrayList<>();
        int[] xs={-320,-224,0,224,320}; int[] zs={-288,0,288};
        for(int y:new int[]{0,64,128}) {
            for(int z:zs) for(int i=0;i<xs.length-1;i++) route(raw,id+"/primary-x/"+y+"/"+z+"/"+i,p(c,xs[i],y,z),p(c,xs[i+1],y,z),"primary");
            for(int x:xs) for(int i=0;i<zs.length-1;i++) route(raw,id+"/primary-z/"+y+"/"+x+"/"+i,p(c,x,y,zs[i]),p(c,x,y,zs[i+1]),"primary");
        }
        DistrictKind[] kinds=DistrictKind.values();
        Purpose[][] vocabulary={
            {Purpose.CIVIC_HALL,Purpose.STATION,Purpose.PUBLIC_CONCOURSE,Purpose.OBSERVATION_GALLERY},
            {Purpose.HOUSING,Purpose.HOUSING,Purpose.PUBLIC_CONCOURSE,Purpose.WORKSHOP},
            {Purpose.FACTORY_HALL,Purpose.WORKSHOP,Purpose.WAREHOUSE,Purpose.MAINTENANCE_DEPOT},
            {Purpose.UTILITY_PLANT,Purpose.SERVICE_TOWER,Purpose.MAINTENANCE_DEPOT,Purpose.WAREHOUSE},
            {Purpose.EXCHANGE_HALL,Purpose.WAREHOUSE,Purpose.PUBLIC_CONCOURSE,Purpose.OBSERVATION_GALLERY},
            {Purpose.OBSERVATION_GALLERY,Purpose.MAINTENANCE_DEPOT,Purpose.SERVICE_TOWER,Purpose.WORKSHOP}
        };
        int[] bands={64,128,0,0,64,128};
        for(int d=0;d<6;d++) {
            int dx=(d%3-1)*224,dz=d<3?-144:144,y=bands[d];
            Point dc=p(c,dx,y,dz); String did=id+"/"+kinds[d].name().toLowerCase(Locale.ROOT);
            List<Parcel> parcels=new ArrayList<>();
            int[] rowZ={-60,-20,20,60};
            for(int n=0;n<8;n++) {
                int side=n<4?-1:1,row=n%4;
                Purpose purpose=vocabulary[d][Math.floorMod(n+(int)Math.floorMod(keyed(rx,rz,300+d),4),4)];
                // Dedicated front parcels retain the three landmarks across every seed.
                if(n==0&&d==0) purpose=Purpose.CIVIC_HALL;
                if(n==1&&d==0) purpose=Purpose.STATION;
                if(n==0&&d==3) purpose=Purpose.UTILITY_PLANT;
                if(n==6&&d==0) purpose=Purpose.CIVIC_HALL;
                if(n==3&&d==3) purpose=Purpose.UTILITY_PLANT;
                if(n==0&&d==5) purpose=Purpose.OBSERVATION_GALLERY;
                int width=switch(purpose) { case CIVIC_HALL,FACTORY_HALL,EXCHANGE_HALL -> 41; case HOUSING -> 33; default -> 25; };
                int depth=25+(int)Math.floorMod(keyed(rx,rz,1000+d*16+n),2)*4;
                int floors=switch(purpose) { case SERVICE_TOWER -> 5; case FACTORY_HALL,UTILITY_PLANT,CIVIC_HALL,EXCHANGE_HALL -> 2; default -> 2+(int)Math.floorMod(keyed(rx,rz,2000+d*16+n),2); };
                int fh=switch(purpose) { case FACTORY_HALL,UTILITY_PLANT,CIVIC_HALL,EXCHANGE_HALL -> 9; default -> 7; };
                int x=dc.x()+side*42-width/2,z=dc.z()+rowZ[row]-depth/2;
                Parcel parcel=new Parcel(did+"/parcel-"+n,did,purpose,side<0?Facing.WEST:Facing.EAST,
                        new Box(x,y,z,x+width,y+floors*fh+1,z+depth),floors,fh,d==5&&n==7);
                parcels.add(parcel);
                Point door=parcel.entrance();
                route(raw,parcel.id()+"/frontage",new Point(dc.x()+side*72,y,door.z()),new Point(door.x(),y,door.z()),"frontage");
            }
            for(int side:new int[]{-1,1}) route(raw,did+"/ring-side-"+side,p(dc,side*72,y,-80),p(dc,side*72,y,80),"district");
            for(int z:new int[]{-80,0,80}) route(raw,did+"/ring-cross-"+z,p(dc,-72,y,z),p(dc,72,y,z),z==0?"concourse":"district");
            route(raw,did+"/public-axis",p(dc,0,y,-80),p(dc,0,y,80),"public-axis");
            // Independently connected inner and outer access: no district bridge is a graph cut.
            route(raw,did+"/inner",p(dc,0,y,dz<0?80:-80),p(c,dx,y,0),"district-access");
            route(raw,did+"/outer",p(dc,0,y,dz<0?-80:80),p(c,dx,y,dz<0?-288:288),"district-access");
            districts.add(new District(did,kinds[d],dc,new Box(dc.x()-80,y,dc.z()-88,dc.x()+81,y+48,dc.z()+89),parcels));
        }
        // Distributed spines connect all bands and transit. Shafts sit in reserved central medians.
        List<Point> shafts=new ArrayList<>();
        for(int x:new int[]{-224,0,224}) {
            Point shaft=p(c,x,-32,0); shafts.add(shaft);
            for(int y:new int[]{-32,0,64,128}) {
                int top=y==-32?0:y==128?224:y+64;
                route(raw,id+"/vertical/"+x+"/"+y,p(c,x,y,0),p(c,x,top,0),"stairs");
            }
        }
        route(raw,id+"/transit-platform",p(c,-224,-32,0),p(c,224,-32,0),"station");
        return new Layout(id,rx,rz,c,new Box(c.x()-HALF_WIDTH,-48,c.z()-HALF_WIDTH,c.x()+HALF_WIDTH+1,240,c.z()+HALF_WIDTH+1),districts,split(raw),shafts);
    }
    private static boolean on(Point p,Route r) {
        return p.x()>=Math.min(r.from.x(),r.to.x())&&p.x()<=Math.max(r.from.x(),r.to.x())
            &&p.y()>=Math.min(r.from.y(),r.to.y())&&p.y()<=Math.max(r.from.y(),r.to.y())
            &&p.z()>=Math.min(r.from.z(),r.to.z())&&p.z()<=Math.max(r.from.z(),r.to.z());
    }
    private static List<Route> split(List<Route> raw) {
        Set<Point> junctions=new HashSet<>();
        for(Route r:raw) { junctions.add(r.from); junctions.add(r.to); }
        for(Route a:raw) for(Route b:raw) {
            if(a.from.y()!=a.to.y()||b.from.y()!=b.to.y()||a.from.y()!=b.from.y()) continue;
            Point cross=new Point(b.from.x(),a.from.y(),a.from.z());
            if(on(cross,a)&&on(cross,b)) junctions.add(cross);
        }
        Map<String,Route> edges=new TreeMap<>();
        for(Route r:raw) {
            List<Point> points=junctions.stream().filter(p->on(p,r)).sorted(Comparator.comparingInt(Point::x).thenComparingInt(Point::y).thenComparingInt(Point::z)).toList();
            for(int i=1;i<points.size();i++) {
                Point a=points.get(i-1),b=points.get(i);
                String key=a.x()+","+a.y()+","+a.z()+":"+b.x()+","+b.y()+","+b.z();
                edges.putIfAbsent(key,new Route(r.id()+"/segment-"+(i-1),a,b,r.kind));
            }
        }
        return List.copyOf(edges.values());
    }
}
