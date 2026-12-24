package com.goodcontent.underwatercity.planning;

import java.util.*;

/** Candidate v12 planner: bounded immutable blueprints and indexed east-west transit. */
public final class MetropolisPlanner extends CityPlanner {
    public static final int GENERATOR_VERSION=12;
    public static final int CITY_CACHE_LIMIT=4, EDGE_CACHE_LIMIT=12;
    private final long seed;
    private record Region(int x,int z) {}
    private final Map<Region,MetropolisBlueprint> cities=new LinkedHashMap<>(8,0.75f,true);
    private final Map<Region,Map<Long,List<Placement>>> edges=new LinkedHashMap<>(16,0.75f,true);
    public MetropolisPlanner(long seed) { super(seed);this.seed=seed; }
    @Override public int version() { return GENERATOR_VERSION; }
    private static long key(int x,int z) { return ((long)x<<32)^(z&0xffffffffL); }
    public synchronized MetropolisBlueprint blueprint(int rx,int rz) {
        Region region=new Region(rx,rz); MetropolisBlueprint found=cities.get(region);
        if(found!=null) return found;
        MetropolisBlueprint made=MetropolisBlueprint.build(new MetropolisLayout(seed).plan(rx,rz,center(rx,rz)));
        cities.put(region,made);
        if(cities.size()>CITY_CACHE_LIMIT) cities.remove(cities.keySet().iterator().next());
        return made;
    }
    @Override public City city(int rx,int rz) { return blueprint(rx,rz).city(); }
    private synchronized List<Placement> edgeChunk(int rx,int rz,int cx,int cz) {
        Region region=new Region(rx,rz); Map<Long,List<Placement>> found=edges.get(region);
        if(found==null) {
            Map<Long,List<Placement>> mutable=new HashMap<>();
            for(Placement p:transport(rx,rz,true)) for(int z=Math.floorDiv(p.box().z0(),16);z<=Math.floorDiv(p.box().z1()-1,16);z++)
                for(int x=Math.floorDiv(p.box().x0(),16);x<=Math.floorDiv(p.box().x1()-1,16);x++)
                    mutable.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(p);
            Map<Long,List<Placement>> frozen=new HashMap<>();mutable.forEach((k,v)->frozen.put(k,List.copyOf(v)));
            found=Map.copyOf(frozen);edges.put(region,found);
            if(edges.size()>EDGE_CACHE_LIMIT) edges.remove(edges.keySet().iterator().next());
        }
        return found.getOrDefault(key(cx,cz),List.of());
    }
    public List<MetropolisBlueprint.WayfindingSign> signs(int chunkX,int chunkZ) {
        int x=Math.multiplyExact(chunkX,16),z=Math.multiplyExact(chunkZ,16),rx=Math.floorDiv(x,REGION),rz=Math.floorDiv(z,REGION);
        List<MetropolisBlueprint.WayfindingSign> result=new ArrayList<>();
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            Point c=center(rx+dx,rz+dz);
            if(x<c.x()+MetropolisLayout.HALF_WIDTH+1&&x+16>c.x()-MetropolisLayout.HALF_WIDTH
                &&z<c.z()+MetropolisLayout.HALF_WIDTH+1&&z+16>c.z()-MetropolisLayout.HALF_WIDTH)
                result.addAll(blueprint(rx+dx,rz+dz).signsInChunk(chunkX,chunkZ));
        }
        return List.copyOf(result);
    }
    public synchronized int cachedCities() { return cities.size(); }
    public synchronized int cachedEdges() { return edges.size(); }
    @Override public ChunkPlan chunk(int chunkX,int chunkZ) {
        int x=Math.multiplyExact(chunkX,16),z=Math.multiplyExact(chunkZ,16),rx=Math.floorDiv(x,REGION),rz=Math.floorDiv(z,REGION);
        List<Placement> result=new ArrayList<>(),rails=new ArrayList<>();
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int px=rx+dx,pz=rz+dz;Point c=center(px,pz),end=center(px+1,pz);
            // Reject the edge bounding box before constructing its geometry.
            if(x<end.x()+4&&x+16>c.x()-3&&z<c.z()+4&&z+16>c.z()-3) {
                List<Placement> edge=edgeChunk(px,pz,chunkX,chunkZ);result.addAll(edge);
                for(Placement p:edge) if(p.material()==Material.POWER||p.material()==Material.RAIL_EAST||p.material()==Material.RAIL_SOUTH) rails.add(p);
            }
            if(x<c.x()+MetropolisLayout.HALF_WIDTH+1&&x+16>c.x()-MetropolisLayout.HALF_WIDTH
                    &&z<c.z()+MetropolisLayout.HALF_WIDTH+1&&z+16>c.z()-MetropolisLayout.HALF_WIDTH)
                result.addAll(blueprint(px,pz).chunk(chunkX,chunkZ).placements());
        }
        result.addAll(rails);
        for(Placement rail:rails) if(rail.material()==Material.RAIL_EAST||rail.material()==Material.RAIL_SOUTH) {
            Box b=rail.box();result.add(new Placement(rail.id()+"/reserved-headroom",new Box(b.x0(),b.y1(),b.z0(),b.x1(),b.y1()+2,b.z1()),Material.AIR));
        }
        return new ChunkPlan(result);
    }
}
