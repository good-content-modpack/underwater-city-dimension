package com.goodcontent.underwatercity.planning;

import java.util.*;
import java.util.concurrent.*;
import java.security.MessageDigest;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Candidate gates, deliberately separate from legacy v11 and native collision/physics verdicts. */
public final class MetropolisContracts {
    public static final List<Long> SHOWCASE=GenerationSeeds.SHOWCASE;
    private static int checks;
    private static void require(boolean pass,String why) { checks++; if(!pass) throw new AssertionError(why); }
    public static List<Long> seeds() {
        return GenerationSeeds.all();
    }
    private static Layout layout(long seed,int rx,int rz) {
        return new MetropolisLayout(seed).plan(rx,rz,new CityPlanner(seed).center(rx,rz));
    }
    private static boolean overlap(Box a,Box b) {
        return a.x0()<b.x1()&&a.x1()>b.x0()&&a.y0()<b.y1()&&a.y1()>b.y0()&&a.z0()<b.z1()&&a.z1()>b.z0();
    }
    private static Set<Point> reachable(List<Route> routes,Point start,String exclude) {
        Map<Point,List<Point>> adj=new HashMap<>();
        for(Route r:routes) if(exclude==null||!r.id().contains(exclude)) {
            adj.computeIfAbsent(r.from(),p->new ArrayList<>()).add(r.to());
            adj.computeIfAbsent(r.to(),p->new ArrayList<>()).add(r.from());
        }
        Set<Point> visited=new HashSet<>(); ArrayDeque<Point> q=new ArrayDeque<>();q.add(start);visited.add(start);
        while(!q.isEmpty()) for(Point p:adj.getOrDefault(q.remove(),List.of())) if(visited.add(p)) q.add(p);
        return visited;
    }
    private static void topology(Layout l) {
        require(l.districts().size()==6,"six districts "+l.id());
        require(l.parcels().size()==48,"48 substantial parcels "+l.id());
        require(l.parcels().stream().map(Parcel::purpose).distinct().count()==12,"all twelve purposes "+l.id());
        require(l.districts().stream().map(d->d.center().y()).distinct().count()==3,"three inhabited bands");
        require(l.bounds().x1()-l.bounds().x0()>=640&&l.bounds().x1()-l.bounds().x0()<=768,"metropolitan envelope");
        Set<String> ids=new HashSet<>();
        for(Parcel a:l.parcels()) {
            require(ids.add(a.id()),"stable unique parcel ID "+a.id());
            for(Parcel b:l.parcels()) if(a!=b) require(!overlap(a.bounds(),b.bounds()),"parcel collision "+a.id()+" "+b.id());
            require(a.bounds().x0()>=l.bounds().x0()&&a.bounds().x1()<=l.bounds().x1(),"parcel x containment");
            require(a.bounds().z0()>=l.bounds().z0()&&a.bounds().z1()<=l.bounds().z1(),"parcel z containment");
        }
        Point origin=new Point(l.center().x(),-32,l.center().z());
        Set<Point> all=reachable(l.routes(),origin,null);
        for(Route r:l.routes()) require(all.contains(r.from())&&all.contains(r.to()),"disconnected route "+r.id());
        for(District d:l.districts()) for(String cut:new String[]{d.id()+"/inner",d.id()+"/outer"}) {
            Set<Point> reached=reachable(l.routes(),origin,cut);
            for(Parcel p:d.parcels()) require(reached.contains(new Point(p.entrance().x(),p.bounds().y0(),p.entrance().z())),"district loses access after "+cut+" "+p.id());
        }
        for(Point shaft:l.verticalShafts()) {
            String cut=l.id()+"/vertical/"+(shaft.x()-l.center().x())+"/";
            Set<Point> reached=reachable(l.routes(),origin,cut);
            for(Parcel p:l.parcels()) require(reached.contains(new Point(p.entrance().x(),p.bounds().y0(),p.entrance().z())),"required vertical access depends on one spine "+cut);
        }
        // Frontages terminate at a declared door. No other route is allowed to cut a parcel body.
        for(Route r:l.routes()) if(!r.kind().equals("stairs")) {
            Box centerline=new Box(Math.min(r.from().x(),r.to().x()),r.from().y(),Math.min(r.from().z(),r.to().z()),
                Math.max(r.from().x(),r.to().x())+1,r.from().y()+1,Math.max(r.from().z(),r.to().z())+1);
            for(Parcel p:l.parcels()) if(overlap(centerline,p.bounds())) {
                require(r.id().startsWith(p.id()+"/frontage"),"route through parcel "+r.id()+" "+p.id());
                int ix=Math.min(centerline.x1(),p.bounds().x1())-Math.max(centerline.x0(),p.bounds().x0());
                int iz=Math.min(centerline.z1(),p.bounds().z1())-Math.max(centerline.z0(),p.bounds().z0());
                require(ix*iz==1,"frontage must stop at outer door, not tunnel through occupied body "+r.id());
            }
        }
    }
    private static boolean air(byte b) { return b==Material.AIR.ordinal()||b==Material.RAIL_EAST.ordinal()||b==Material.RAIL_SOUTH.ordinal(); }
    private static final class Voxels {
        final MetropolisBlueprint b; final Map<Long,byte[]> cache=new HashMap<>();
        Voxels(MetropolisBlueprint b) { this.b=b; }
        byte at(int x,int y,int z) {
            if(y<MIN_Y||y>=MAX_Y) return -1;
            int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16); long key=((long)cx<<32)^(cz&0xffffffffL);
            byte material=cache.computeIfAbsent(key,k->b.chunk(cx,cz).rasterize(cx,cz))[index(Math.floorMod(x,16),y,Math.floorMod(z,16))];
            // Match generator background: absent voxels above the ocean are actual air, not unknown water.
            return material<0&&y>=SEA?(byte)Material.AIR.ordinal():material;
        }
        boolean walk(int x,int y,int z) {
            byte floor=at(x,y-1,z); return air(at(x,y,z))&&air(at(x,y+1,z))&&floor>=0&&!air(floor);
        }
    }
    private static void geometry(MetropolisBlueprint b,boolean fullWalk) {
        Voxels v=new Voxels(b);
        for (Placement lamp : b.placements()) if (lamp.material() == Material.LIGHT) {
            Box q = lamp.box();
            int x=q.x0(), y=q.y0(), z=q.z0();
            if (b.materialAt(x,y,z).orElse(null) != Material.LIGHT) continue;
            boolean attached = false;
            for (int[] d : new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
                var neighbor = b.materialAt(x+d[0], y+d[1], z+d[2]).orElse(Material.AIR);
                if (neighbor != Material.AIR && neighbor != Material.SEA_WATER && neighbor != Material.LIGHT) attached = true;
            }
            require(attached, "Floating native lamp: " + lamp);
        }
        if(fullWalk) {
            Set<Long> corners=new HashSet<>();
            for(Parcel parcel:b.layout().parcels()) for(int x:new int[]{parcel.bounds().x0(),parcel.bounds().x1()-1}) for(int z:new int[]{parcel.bounds().z0(),parcel.bounds().z1()-1}) {
                int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);long key=((long)cx<<32)^(cz&0xffffffffL);
                if(corners.add(key)) require(b.chunk(cx,cz).placements().equals(b.placements().stream().filter(p->p.box().intersectsChunk(cx*16,cz*16)).toList()),"index completeness and phase order at "+cx+","+cz);
            }
        }
        for(var room:b.rooms()) {
            Point p=room.standing(); require(v.walk(p.x(),p.y(),p.z()),"room has no usable floor/headroom "+room.id()+" at "+p);
        }
        for(Route r:b.layout().routes()) if(!r.kind().equals("stairs")) {
            int dx=Integer.compare(r.to().x(),r.from().x()),dz=Integer.compare(r.to().z(),r.from().z());
            int steps=Math.abs(r.to().x()-r.from().x())+Math.abs(r.to().z()-r.from().z());
            for(int s=0;s<=steps;s++) require(v.walk(r.from().x()+s*dx,r.from().y()+1,r.from().z()+s*dz),"blocked route "+r.id()+" step="+s);
        }
        if(fullWalk) for(Point shaft:b.layout().verticalShafts()) {
            Set<Point> reached=new HashSet<>();ArrayDeque<Point> queue=new ArrayDeque<>();
            Point start=new Point(shaft.x(),-31,shaft.z());queue.add(start);reached.add(start);
            int[] dx={1,-1,0,0},dz={0,0,1,-1};
            while(!queue.isEmpty()) {
                Point at=queue.remove();
                for(int d=0;d<4;d++) for(int dy=-1;dy<=1;dy++) {
                    int x=at.x()+dx[d],y=at.y()+dy,z=at.z()+dz[d];
                    if(x<shaft.x()-3||x>=shaft.x()+46||z<shaft.z()-2||z>=shaft.z()+16||y< -31||y>225||!v.walk(x,y,z)) continue;
                    if(dy>0&&!air(v.at(at.x(),at.y()+2,at.z()))) continue;
                    if(dy<0&&!air(v.at(x,y+1,z))) continue;
                    Point next=new Point(x,y,z);if(reached.add(next)) queue.add(next);
                }
            }
            for(int band:new int[]{0,64,128}) require(reached.contains(new Point(shaft.x(),band+1,shaft.z())),"unreachable actual spine landing band="+band+" shaft="+shaft);
            require(reached.contains(new Point(shaft.x()+40,225,shaft.z()+9)),"unreachable outside surface overlook "+shaft);
        }
        if(fullWalk) for(Parcel p:b.layout().parcels()) {
            Set<Point> reached=new HashSet<>();ArrayDeque<Point> q=new ArrayDeque<>();Point door=p.entrance();
            require(v.walk(door.x(),door.y(),door.z()),"door is walkable "+p.id()); reached.add(door);q.add(door);
            Box box=p.bounds(); int[] dx={1,-1,0,0},dz={0,0,1,-1};
            while(!q.isEmpty()) {
                Point at=q.remove();
                for(int d=0;d<4;d++) for(int dy=-1;dy<=1;dy++) {
                    int x=at.x()+dx[d],y=at.y()+dy,z=at.z()+dz[d];
                    if(x<box.x0()||x>=box.x1()||z<box.z0()||z>=box.z1()||y<=box.y0()||y>=box.y1()-1||!v.walk(x,y,z)) continue;
                    if(dy>0&&!air(v.at(at.x(),at.y()+2,at.z()))) continue;
                    if(dy<0&&!air(v.at(x,y+1,z))) continue;
                    Point next=new Point(x,y,z); if(reached.add(next)) q.add(next);
                }
            }
            for(var room:b.rooms()) if(room.pieceId().equals(p.id())) require(reached.contains(room.standing()),"unreachable occupied room "+room.id()+" at "+room.standing());
        }
    }
    private static String digest(ChunkPlan p,int x,int z) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(p.rasterize(x,z)));
    }
    public static void main(String[] args) throws Exception {
        long began=System.nanoTime();
        for(long seed:seeds()) for(int[] region:new int[][]{{0,0},{-1,-1},{1,-1}}) {
            Layout l=layout(seed,region[0],region[1]); topology(l);
            require(l.equals(layout(seed,region[0],region[1])),"deterministic layout seed="+seed);
        }
        Set<Long> showcase=new HashSet<>();for(long seed:SHOWCASE) showcase.add(seed);
        for(long seed:seeds()) {
            long t=System.nanoTime(); MetropolisBlueprint b=MetropolisBlueprint.build(layout(seed,0,0));
            geometry(b,showcase.contains(seed));
            System.out.printf(Locale.ROOT,"PASS candidate voxels seed=%d parcels=%d publicRooms=%d placements=%d columns=%d seconds=%.3f%n",seed,b.layout().parcels().size(),b.rooms().size(),b.placements().size(),b.indexedColumns(),(System.nanoTime()-t)/1e9);
        }
        MetropolisBlueprint b=MetropolisBlueprint.build(layout(7182,-1,-1)); geometry(b,false);
        List<int[]> chunks=new ArrayList<>();
        for(Parcel p:b.layout().parcels()) chunks.add(new int[]{Math.floorDiv(p.entrance().x(),16),Math.floorDiv(p.entrance().z(),16)});
        Map<String,String> expected=new HashMap<>();for(int[] c:chunks) expected.put(Arrays.toString(c),digest(b.chunk(c[0],c[1]),c[0],c[1]));
        Collections.shuffle(chunks,new Random(42)); ExecutorService pool=Executors.newFixedThreadPool(4);
        try {
            MetropolisPlanner cold=new MetropolisPlanner(7182);
            List<Future<Boolean>> jobs=new ArrayList<>();for(int[] c:chunks) jobs.add(pool.submit(()->expected.get(Arrays.toString(c)).equals(digest(cold.chunk(c[0],c[1]),c[0],c[1]))));
            for(Future<Boolean> job:jobs) require(job.get(30,TimeUnit.SECONDS),"shuffled concurrent cold planner/index output");
        } finally { pool.shutdownNow(); }
        for(int[] c:chunks) for(Placement p:b.chunk(c[0],c[1]).placements()) require(p.box().intersectsChunk(c[0]*16,c[1]*16),"indexed chunk owns only intersecting placements");
        require(b.chunk(100000,100000).placements().isEmpty(),"far query does not materialize metropolis");
        MetropolisPlanner candidate=new MetropolisPlanner(7182);
        MetropolisBlueprint retained=candidate.blueprint(0,0);
        require(retained==candidate.blueprint(0,0),"immutable city is reused, not rebuilt per chunk");
        Point start=candidate.center(-1,-1),end=candidate.center(0,-1);
        Map<Long,byte[]> integrated=new HashMap<>();
        for(int x=start.x();x<=end.x();x++) {
            int cx=Math.floorDiv(x,16),cz=Math.floorDiv(start.z(),16);long key=((long)cx<<32)^(cz&0xffffffffL);
            byte[] voxels=integrated.computeIfAbsent(key,k->candidate.chunk(cx,cz).rasterize(cx,cz));
            require(voxels[index(Math.floorMod(x,16),-31,Math.floorMod(start.z(),16))]==Material.RAIL_EAST.ordinal(),"v12 integrated transit rail");
            for(int y=-30;y<=-29;y++) require(voxels[index(Math.floorMod(x,16),y,Math.floorMod(start.z(),16))]==Material.AIR.ordinal(),"v12 integrated transit headroom");
        }
        for(int i=0;i<6;i++) candidate.blueprint(i,2);
        require(candidate.cachedCities()<=MetropolisPlanner.CITY_CACHE_LIMIT,"bounded city cache");
        require(retained.placements().equals(candidate.blueprint(0,0).placements()),"cache eviction/rebuild cannot alter city geometry");
        require(candidate.cachedEdges()<=MetropolisPlanner.EDGE_CACHE_LIMIT,"bounded transit cache");
        require(candidate.version()==12&&new CityPlanner(7182).version()==11,"explicit candidate versus baseline version");
        boolean immutable=false;try {b.placements().clear();} catch(UnsupportedOperationException e) {immutable=true;}require(immutable,"immutable blueprint");
        System.out.printf(Locale.ROOT,"PASS metropolis candidate: %d assertions, 40 seeds x 3 regions; 8 showcase voxel walks; %.3fs. NOT native collision/physics/visual acceptance.%n",checks,(System.nanoTime()-began)/1e9);
    }
}
