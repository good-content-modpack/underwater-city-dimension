package com.goodcontent.underwatercity.planning;

import java.util.*;
import java.util.function.IntPredicate;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;
import static com.goodcontent.underwatercity.planning.MetropolisLayout.*;

/** Indexed candidate geometry. Not promoted to the production dimension until native review. */
public final class MetropolisBlueprint {
    public enum Phase { FOUNDATION, SHELL, STRUCTURE, OPENING, INTERIOR, APERTURE, DETAIL }
    public record Port(String id, Point floor, Facing facing, int width, int headroom) {}
    public record SupportInterface(String id, Box bearing) {}
    public record Piece(String id, String purpose, Box bounds, List<Port> ports,
                        List<SupportInterface> supports, List<Box> clearance) {
        public Piece { ports=List.copyOf(ports); supports=List.copyOf(supports); clearance=List.copyOf(clearance); }
    }
    public record PublicRoom(String id, String pieceId, Point standing, String purpose) {}
    public record WayfindingSign(String id, Point position, Material facing, List<String> lines) {
        public WayfindingSign { lines=List.copyOf(lines); if(lines.size()!=4) throw new IllegalArgumentException("Sign needs four lines: "+id); }
    }
    public record ChunkColumn(int x,int z) {}
    private record Staged(Phase phase, Placement placement) {}
    @FunctionalInterface interface RunSink { void accept(int start, int end); }

    /** Coalesce signed columns into ordered half-open ranges; no world coordinate is a sentinel. */
    static void columnRuns(int min, int max, IntPredicate includes, RunSink sink) {
        int start=min;
        boolean open=false;
        for (int x=min;x<max;x++) {
            if (includes.test(x)) {
                if (!open) { start=x;open=true; }
            } else if (open) {
                sink.accept(start,x);
                open=false;
            }
        }
        if (open) sink.accept(start,max);
    }
    /** Original panel bounds retained for architectural-delta audits, never placed. */
    private final List<Placement> roofPanelSources,stairClearanceSources,stanchionPanelSources,colonnadePanelSources,shedPanelSources;
    /** Exact original general hollow AIR, retained before gallery-floor colonnade authoring. */
    private final List<Placement> galleryAirSources;
    public List<Placement> galleryAirSources() { return galleryAirSources; }
    public List<Placement> shedPanelSources() { return shedPanelSources; }
    public List<Placement> colonnadePanelSources() { return colonnadePanelSources; }
    public List<Placement> stanchionPanelSources() { return stanchionPanelSources; }
    public List<Placement> roofPanelSources() { return roofPanelSources; }
    public List<Placement> stairClearanceSources() { return stairClearanceSources; }
    private final Layout layout;
    private final List<Placement> placements;
    private final List<Piece> pieces;
    private final List<PublicRoom> rooms;
    private final List<WayfindingSign> signs;
    private final Map<Long,List<Placement>> index;
    private final Map<Long,int[]> ordinals;
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources) {
        this(layout,staged,pieces,rooms,signs,roofPanelSources,List.of());
    }
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources,List<Placement> stairClearanceSources) {
        this(layout,staged,pieces,rooms,signs,roofPanelSources,stairClearanceSources,List.of());
    }
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources,List<Placement> stairClearanceSources,List<Placement> stanchionPanelSources) {
        this(layout,staged,pieces,rooms,signs,roofPanelSources,stairClearanceSources,stanchionPanelSources,List.of());
    }
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources,List<Placement> stairClearanceSources,List<Placement> stanchionPanelSources,List<Placement> colonnadePanelSources) {
        this(layout,staged,pieces,rooms,signs,roofPanelSources,stairClearanceSources,stanchionPanelSources,colonnadePanelSources,List.of());
    }
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources,List<Placement> stairClearanceSources,List<Placement> stanchionPanelSources,List<Placement> colonnadePanelSources,List<Placement> shedPanelSources) {
        this(layout,staged,pieces,rooms,signs,roofPanelSources,stairClearanceSources,stanchionPanelSources,colonnadePanelSources,shedPanelSources,List.of());
    }
    private MetropolisBlueprint(Layout layout,List<Staged> staged,List<Piece> pieces,List<PublicRoom> rooms,List<WayfindingSign> signs,List<Placement> roofPanelSources,List<Placement> stairClearanceSources,List<Placement> stanchionPanelSources,List<Placement> colonnadePanelSources,List<Placement> shedPanelSources,List<Placement> galleryAirSources) {
        this.galleryAirSources=List.copyOf(galleryAirSources);
        this.shedPanelSources=List.copyOf(shedPanelSources);
        this.colonnadePanelSources=List.copyOf(colonnadePanelSources);
        this.roofPanelSources=List.copyOf(roofPanelSources);
        this.stairClearanceSources=List.copyOf(stairClearanceSources);
        this.stanchionPanelSources=List.copyOf(stanchionPanelSources);
        this.layout=layout;
        placements=staged.stream().sorted(Comparator.comparing(Staged::phase)).map(Staged::placement).toList();
        this.pieces=List.copyOf(pieces); this.rooms=List.copyOf(rooms); this.signs=List.copyOf(signs);
        Map<Long,List<Integer>> mutable=new HashMap<>();
        for(int ordinal=0;ordinal<placements.size();ordinal++) {
            Placement p=placements.get(ordinal);
            for(int z=Math.floorDiv(p.box().z0(),16);z<=Math.floorDiv(p.box().z1()-1,16);z++)
                for(int x=Math.floorDiv(p.box().x0(),16);x<=Math.floorDiv(p.box().x1()-1,16);x++)
                    mutable.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(ordinal);
        }
        Map<Long,List<Placement>> byChunk=new HashMap<>();Map<Long,int[]> byOrdinal=new HashMap<>();
        mutable.forEach((k,v)->{
            byChunk.put(k,v.stream().map(placements::get).toList());
            byOrdinal.put(k,v.stream().mapToInt(Integer::intValue).toArray());
        });
        index=Collections.unmodifiableMap(new HashMap<>(Map.copyOf(byChunk)));
        ordinals=Collections.unmodifiableMap(byOrdinal);
    }
    private static long key(int x,int z) { return ((long)x<<32)^(z&0xffffffffL); }
    public Layout layout() { return layout; }
    public List<Placement> placements() { return placements; }
    public List<Piece> pieces() { return pieces; }
    public List<PublicRoom> rooms() { return rooms; }
    public List<WayfindingSign> signs() { return signs; }
    public List<WayfindingSign> signsInChunk(int cx,int cz) { return signs.stream().filter(s->Math.floorDiv(s.position().x(),16)==cx&&Math.floorDiv(s.position().z(),16)==cz).toList(); }
    public List<ChunkColumn> columns() { return index.keySet().stream().map(k->new ChunkColumn((int)(k>>32),(int)(long)k)).sorted(Comparator.comparingInt(ChunkColumn::z).thenComparingInt(ChunkColumn::x)).toList(); }
    public int indexedColumns() { return index.size(); }
    public ChunkPlan chunk(int x,int z) { return new ChunkPlan(index.getOrDefault(key(x,z),List.of())); }
    public Optional<Material> materialAt(int x,int y,int z) {
        var ps=index.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());
        for(int i=ps.size()-1;i>=0;i--) if(ps.get(i).box().contains(x,y,z)) return Optional.of(ps.get(i).material());
        return Optional.empty();
    }
    public City city() {
        return new City(layout.id(),layout.regionX(),layout.regionZ(),layout.center(),"underwater-industrial-metropolis",
            placements,layout.parcels().stream().map(p->new Building(p.id(),p.bounds(),List.of(p.entrance()),p.damaged())).toList(),
            layout.routes().stream().map(r->new Connection(r.id(),r.from(),r.to(),r.kind())).toList());
    }
    public static MetropolisBlueprint build(Layout layout) { return new Writer(layout).build(); }
    static List<Placement> loadingShedRidges(List<Placement> all) {
        return all.stream().filter(p->p.material()==Material.FRAME&&p.id().contains("/roof/loading_shed/ridge/")).toList();
    }
    private static final int[] EMPTY_ORDINALS=new int[0];
    static List<Placement> axisVicinity(MetropolisBlueprint baseline,int x,int z) {
        return axisVicinity(baseline.placements(),(cx,cz)->baseline.ordinals.getOrDefault(key(cx,cz),EMPTY_ORDINALS),x,z);
    }
    static List<Placement> axisVicinity(List<Placement> all,java.util.function.BiFunction<Integer,Integer,int[]> chunk,int x,int z) {
        int minX=x-1,maxX=x+1,minZ=z-1,maxZ=z+1;
        java.util.function.Predicate<Placement> intersects=p->p.box().x0()<=maxX&&p.box().x1()>minX&&p.box().z0()<=maxZ&&p.box().z1()>minZ;
        // Preserve the prior signed-int endpoint rule for synthetic extreme coordinates.
        if(minX>maxX||minZ>maxZ) return all.stream().filter(intersects).toList();
        int cx=minX>>4,cz=minZ>>4,lastX=maxX>>4,lastZ=maxZ>>4;
        if(cx==lastX&&cz==lastZ) return Arrays.stream(chunk.apply(cx,cz)).mapToObj(all::get).filter(intersects).toList();
        // Deduplicate the same original entry across chunks, not distinct equal placements.
        var candidates=new TreeSet<Integer>();
        for(int iz=cz;iz<=lastZ;iz++) for(int ix=cx;ix<=lastX;ix++)
            for(int ordinal:chunk.apply(ix,iz)) if(intersects.test(all.get(ordinal))) candidates.add(ordinal);
        return candidates.stream().map(all::get).toList();
    }
    private static Placement foundationWinner(List<Placement> column,int x,int y,int z) {
        for(int i=column.size()-1;i>=0;i--)if(column.get(i).box().contains(x,y,z))return column.get(i);return null;
    }
    // Package-visible so destructive synthetic tests exercise the ACTUAL whole
    // axis guard, not a test-only approximation or a shortened beam rule.
    static boolean atriumUnderpinClear(String owner,Box candidate,List<Piece> pieces,Map<Long,List<Box>> masks,java.util.function.BiFunction<Integer,Integer,List<Placement>> chunk) {
        List<Piece> vicinity=pieces.stream().filter(p->p.bounds().x0()<candidate.x1()&&p.bounds().x1()>candidate.x0()&&p.bounds().z0()<candidate.z1()&&p.bounds().z1()>candidate.z0()).toList();
        for(int y=candidate.y0();y<candidate.y1();y++)for(int z=candidate.z0();z<candidate.z1();z++)for(int x=candidate.x0();x<candidate.x1();x++) {
            for(Box mask:masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))if(mask.contains(x,y,z))return false;
            Placement prior=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,y,z);
            if(prior!=null&&prior.material()==Material.FRAME)continue; // No voxel delta, never an AIR/clearance waiver.
            if(prior!=null)return false; // Only unauthored ocean may become new steel.
            for(Piece piece:vicinity)if(!piece.id().equals(owner)&&piece.bounds().contains(x,y,z))return false;
            for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
                Placement p=foundationWinner(chunk.apply(Math.floorDiv(x+dx,16),Math.floorDiv(z+dz,16)),x+dx,y+dy,z+dz);
                if(p!=null&&(p.material()==Material.GLASS||p.material()==Material.INDUSTRIAL_GLAZING||p.material()==Material.PALE_INFILL))return false;
            }
        }
        return true;
    }
    private static boolean galleryFloor(Placement p,String owner) {
        return p!=null&&p.material()==Material.FRAME&&(p.id().startsWith(owner+"/gallery/")||p.id().startsWith(owner+"/gallery-link/")||p.id().equals(owner+"/gallery-landing"));
    }
    // Stable pre-gallery snapshot only: a rejected late cell cannot leave an admitted fragment.
    static boolean galleryColumnClear(String owner,Box shell,Box column,List<Piece> pieces,Map<Long,List<Box>> masks,java.util.function.BiFunction<Integer,Integer,List<Placement>> chunk) {
        int x=column.x0(),z=column.z0(),base=shell.y0();
        if(column.x1()!=x+1||column.z1()!=z+1||column.y0()!=base+1||column.y1()!=base+8||x<shell.x0()||x>=shell.x1()||z<shell.z0()||z>=shell.z1())return false;
        if((Math.floorMod(x-shell.x0(),4)!=0&&x!=shell.x1()-1)||(Math.floorMod(z-shell.z0(),4)!=0&&z!=shell.z1()-1))return false;
        Placement floor=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,base,z);
        if(floor==null||floor.material()!=Material.WALL||!floor.id().equals(owner+"/shell")||!galleryFloor(foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,base+8,z),owner))return false;
        for(int y=-48;y<base;y++){Placement p=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,y,z);if(p==null||p.material()!=Material.FRAME)return false;}
        for(int y=column.y0();y<column.y1();y++) {
            for(Box mask:masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))if(mask.contains(x,y,z))return false;
            Placement prior=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,y,z);
            if(prior!=null&&prior.material()==Material.FRAME)continue;
            if(prior==null||prior.material()!=Material.AIR||!prior.id().equals(owner+"/air"))return false;
            for(Piece piece:pieces)if(!piece.id().equals(owner)&&piece.bounds().contains(x,y,z))return false;
            for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
                Placement p=foundationWinner(chunk.apply(Math.floorDiv(x+dx,16),Math.floorDiv(z+dz,16)),x+dx,y+dy,z+dz);
                if(p!=null&&(p.material()==Material.GLASS||p.material()==Material.INDUSTRIAL_GLAZING||p.material()==Material.PALE_INFILL))return false;
            }
        }
        return true;
    }
    // Upward contact geometry only. Native attachment/carrying capacity is independently tested.
    static boolean upperLampHangerClear(String owner,Box shell,Placement light,Box gap,List<Piece> pieces,Map<Long,List<Box>> masks,java.util.function.BiFunction<Integer,Integer,List<Placement>> chunk) {
        int x=gap.x0(),z=gap.z0(),base=shell.y0();
        if(!owner.endsWith("/public-atrium")||gap.x1()!=x+1||gap.z1()!=z+1||gap.y0()!=base+15||gap.y1()!=base+16)return false;
        Box lampBox=new Box(x,base+14,z,x+1,base+15,z+1);
        if(light.material()!=Material.LIGHT||!light.id().equals(owner+"/lamp/"+x+"/"+z)||!light.box().equals(lampBox)||!light.equals(foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,base+14,z)))return false;
        Box air=new Box(shell.x0()+1,base+1,shell.z0()+1,shell.x1()-1,shell.y1()-1,shell.z1()-1);
        if(!air.contains(x,base+15,z)||shell.y1()!=base+17)return false;
        Placement roof=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,base+16,z);
        if(roof==null||roof.material()!=Material.WALL||!roof.id().equals(owner+"/shell")||!roof.box().equals(shell))return false;
        for(Box mask:masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))if(mask.contains(x,base+15,z))return false;
        Placement prior=foundationWinner(chunk.apply(Math.floorDiv(x,16),Math.floorDiv(z,16)),x,base+15,z);
        if(prior==null||prior.material()!=Material.AIR||!prior.id().equals(owner+"/air")||!prior.box().equals(air))return false;
        for(Piece piece:pieces)if(!piece.id().equals(owner)&&piece.bounds().contains(x,base+15,z))return false;
        for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
            Placement p=foundationWinner(chunk.apply(Math.floorDiv(x+dx,16),Math.floorDiv(z+dz,16)),x+dx,base+15+dy,z+dz);
            if(p!=null&&(p.material()==Material.GLASS||p.material()==Material.INDUSTRIAL_GLAZING||p.material()==Material.PALE_INFILL))return false;
        }
        return true;
    }
    static boolean foundationAxisClear(Parcel parcel,int x,int z,List<Placement> column,List<Piece> pieces,List<Box> masks) {
        Box c=parcel.bounds();
        if(c.y0()<=-48||x<c.x0()||x>=c.x1()||z<c.z0()||z>=c.z1()||Math.floorMod(x-c.x0(),4)!=0||Math.floorMod(z-c.z0(),4)!=0)return false;
        for(int y=-48;y<c.y0();y++) {
            for(Box guard:masks)if(guard.contains(x,y,z))return false;
            Placement p=foundationWinner(column,x,y,z);
            if(p!=null&&(Writer.furnishing(p)||!Writer.solidFloor(p.material())))return false;
            // Existing identical steel has no voxel delta. Every changed cell
            // is forbidden inside ANY other piece, including lower-band hulls.
            if(p==null||p.material()!=Material.FRAME)for(Piece piece:pieces)if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))return false;
        }
        return true;
    }
    static boolean monitorAxisClear(Parcel parcel,int x,int z,int top,List<Placement> column,List<Piece> pieces,List<Box> masks) {
        Box c=parcel.bounds();if(top<=c.y1()||x<c.x0()||x>=c.x1()||z<c.z0()||z>=c.z1())return false;
        for(int y=-48;y<top;y++) {
            for(Box guard:masks)if(guard.contains(x,y,z))return false;
            Placement p=foundationWinner(column,x,y,z);
            if(y>=c.y1()&&(p==null||p.material()!=Material.FRAME))return false;
            if(p==null&&y>=c.y0())return false;
            if(p!=null&&(Writer.furnishing(p)||(!Writer.solidFloor(p.material())&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/"))))))return false;
            if(p==null||p.material()!=Material.FRAME)for(Piece piece:pieces)if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))return false;
        }
        return true;
    }
    private static boolean[] glassNeighborLayers(List<Placement> vicinity,int x,int z,int top) {
        boolean[] layers=new boolean[top+50]; // Inclusive halo Y=-49..top.
        for(int y=-49;y<=top;y++)for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){Placement p=foundationWinner(vicinity,x+dx,y,z+dz);if(p!=null&&(p.material()==Material.GLASS||p.material()==Material.INDUSTRIAL_GLAZING))layers[y+49]=true;}
        return layers;
    }
    static boolean monitorColonnadeAxisClear(Parcel parcel,int x,int z,int top,List<Placement> vicinity,List<Piece> pieces,List<Box> masks) {
        boolean[] glassLayers=null;
        Box c=parcel.bounds();if(top<=c.y1()||x<c.x0()||x>=c.x1()||z<c.z0()||z>=c.z1())return false;
        for(int y=-48;y<top;y++) {
            for(Box guard:masks)if(guard.contains(x,y,z))return false;
            Placement p=foundationWinner(vicinity,x,y,z);
            boolean ownVoid=p!=null&&p.material()==Material.AIR&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void");
            if(y>=c.y1()&&(p==null||!(p.material()==Material.FRAME||ownVoid)))return false;
            if(p==null&&y>=c.y0())return false;
            if(p!=null&&(Writer.furnishing(p)||(!Writer.solidFloor(p.material())&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/")||ownVoid)))))return false;
            if(p==null||p.material()!=Material.FRAME) {
                for(Piece piece:pieces)if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))return false;
                // No changed state anywhere in any original glazing cell's
                // 26-neighborhood: this is NOT an effective-strength collar.
                if(glassLayers==null)glassLayers=glassNeighborLayers(vicinity,x,z,top);
                int layer=y+49;if(glassLayers[layer-1]||glassLayers[layer]||glassLayers[layer+1])return false;
            }
        }
        return true;
    }
    static boolean shedAxisClear(Parcel parcel,int x,int z,int top,List<Placement> vicinity,List<Piece> pieces,List<Box> masks) {
        Box c=parcel.bounds();if(top<=c.y1()+1||x<c.x0()||x>=c.x1()||z<c.z0()||z>=c.z1())return false;
        for(int y=-48;y<top;y++) {
            for(Box guard:masks)if(guard.contains(x,y,z))return false;
            Placement p=foundationWinner(vicinity,x,y,z);
            boolean cap=p!=null&&p.material()==Material.INDUSTRIAL_CLADDING&&y==c.y1()&&p.id().equals(parcel.id()+"/roof/loading_shed/shed");
            if(y==c.y1()&&!cap)return false;
            if(y>c.y1()&&(p==null||p.material()!=Material.FRAME))return false;
            if(p==null&&y>=c.y0())return false;
            if(p!=null&&(Writer.furnishing(p)||(!Writer.solidFloor(p.material())&&!cap&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/"))))))return false;
            if(p==null||p.material()!=Material.FRAME) {
                for(Piece piece:pieces)if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))return false;
                for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){Placement q=foundationWinner(vicinity,x+dx,y+dy,z+dz);if(q!=null&&(q.material()==Material.GLASS||q.material()==Material.INDUSTRIAL_GLAZING||q.material()==Material.PALE_INFILL))return false;}
            }
        }
        return true;
    }
    private static final class Writer {
        private final List<Placement> roofPanelSources=new ArrayList<>();
        private final Layout layout;
        private final List<Staged> staged=new ArrayList<>();
        private final List<Piece> pieces=new ArrayList<>();
        private final List<PublicRoom> rooms=new ArrayList<>();
        private final List<WayfindingSign> signs=new ArrayList<>();
        private final List<Box> routeClearance=new ArrayList<>();
        private final Map<Long,List<Box>> clearanceIndex=new HashMap<>();
        Writer(Layout layout) { this.layout=layout; }
        void box(Phase phase,String id,int x,int y,int z,int dx,int dy,int dz,Material m) {
            if(dx<=0||dy<=0||dz<=0) throw new IllegalArgumentException("Empty geometry "+id);
            staged.add(new Staged(phase,new Placement(id,new Box(x,y,z,x+dx,y+dy,z+dz),m)));
        }
        void box(Phase phase,String id,Box b,Material m) { staged.add(new Staged(phase,new Placement(id,b,m))); }
        private static Box corridorBounds(Route r) {
            return new Box(Math.min(r.from().x(),r.to().x())-3,r.from().y(),Math.min(r.from().z(),r.to().z())-3,
                Math.max(r.from().x(),r.to().x())+4,r.from().y()+7,Math.max(r.from().z(),r.to().z())+4);
        }
        private static Box corridorAir(Route r) {
            return new Box(Math.min(r.from().x(),r.to().x())-2,r.from().y()+1,Math.min(r.from().z(),r.to().z())-2,
                Math.max(r.from().x(),r.to().x())+3,r.from().y()+6,Math.max(r.from().z(),r.to().z())+3);
        }
        boolean reserved(int x,int y,int z) {
            for(Box b:clearanceIndex.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of())) if(b.contains(x,y,z)) return true;
            return false;
        }
        void column(String id,int x,int top,int z) {
            // Split against explicit circulation reservations BEFORE placement, never restore obstructing historical ribs.
            int start=-48;
            for(int y=-48;y<=top;y++) {
                boolean end=y==top||reserved(x,y,z);
                if(end&&start<y) box(Phase.STRUCTURE,id+"/"+start,x,start,z,1,y-start,1,Material.FRAME);
                if(end) start=y+1;
            }
        }
        MetropolisBlueprint build() {
            for(Route r:layout.routes()) if(!r.kind().equals("stairs")) routeClearance.add(corridorAir(r));
            for(Box b:routeClearance) for(int cz=Math.floorDiv(b.z0(),16);cz<=Math.floorDiv(b.z1()-1,16);cz++)
                for(int cx=Math.floorDiv(b.x0(),16);cx<=Math.floorDiv(b.x1()-1,16);cx++)
                    clearanceIndex.computeIfAbsent(key(cx,cz),k->new ArrayList<>()).add(b);
            for(Route r:layout.routes()) if(!r.kind().equals("stairs")) corridor(r);
            for(Parcel p:layout.parcels()) building(p);
            for(District district:layout.districts()) publicAtrium(district);
            for(Point shaft:layout.verticalShafts()) { transitHub(shaft); tower(shaft); }
            // Resolve all existing phases first: neither a later opening nor furnishing may
            // silently invalidate the finite load grid. This is geometry, not stronger physics.
            var union = new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources);
            // An overlapping hall can carve away the corridor ceiling. Do not leave
            // a suspended lamp in its open air or add a post through the walkway.
            staged.removeIf(s -> {
                Placement p = s.placement();
                if (p.material() != Material.LIGHT || !p.id().contains("/light/")) return false;
                Box b = p.box();
                return union.materialAt(b.x0(), b.y1(), b.z0()).orElse(null) == Material.AIR;
            });
            continuousPiers(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            crownBearings(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            roofLoadPosts(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            partitionServiceGaps(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            // Coffers must observe the final continuous steel caps, not the old slab breaks.
            cofferedJoists(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            // Resolve original coffers first: engineering the stair rail zone must
            // not silently expand the old coffer/pier rosters into reserved AIR.
            List<Placement> stairSources=stairSupports(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources));
            foundationPiles(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources));
            List<Placement> monitorSources=monitorStanchions(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources));
            List<Placement> colonnadeSources=monitorBearings(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources,monitorSources),true);
            List<Placement> shedSources=shedBearings(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources,monitorSources,colonnadeSources));
            atriumUnderpin(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources,monitorSources,colonnadeSources,shedSources));
            List<Placement> gallerySources=galleryColonnade(new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources,monitorSources,colonnadeSources,shedSources));
            return new MetropolisBlueprint(layout,staged,pieces,rooms,signs,roofPanelSources,stairSources,monitorSources,colonnadeSources,shedSources,gallerySources);
        }
        private static void indexMask(Map<Long,List<Box>> index,Box b) {
            for(int cz=Math.floorDiv(b.z0(),16);cz<=Math.floorDiv(b.z1()-1,16);cz++)
                for(int cx=Math.floorDiv(b.x0(),16);cx<=Math.floorDiv(b.x1()-1,16);cx++)
                    index.computeIfAbsent(key(cx,cz),k->new ArrayList<>()).add(b);
        }
        private static boolean protectedAt(Map<Long,List<Box>> masks,int x,int y,int z) {
            for(Box b:masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))
                if(b.contains(x,y,z)) return true;
            return false;
        }
        private Map<Long,List<Box>> mandatoryMasks(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=new HashMap<>();
            for(Piece piece:pieces) for(Box b:piece.clearance()) indexMask(masks,b);
            for(Placement p:baseline.placements())
                if(p.material()==Material.AIR&&!p.id().contains("/interior/")) indexMask(masks,p.box());
            return masks;
        }
        private static Placement winning(MetropolisBlueprint baseline,int x,int y,int z) {
            var ps=baseline.index.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());
            for(int i=ps.size()-1;i>=0;i--) if(ps.get(i).box().contains(x,y,z)) return ps.get(i);
            return null;
        }
        private static boolean furnishing(Placement p) {
            return p.id().contains("/furnish/")||(p.id().contains("/program/")&&!p.id().contains("/suite-wall/"));
        }
        private static boolean accessFixture(Placement p) {
            return furnishing(p)||switch(p.material()) {
                case CRAFTING_TABLE,BOOKSHELF,SMITHING_TABLE,STONECUTTER,BED_HEAD_NORTH,BED_FOOT_NORTH -> true;
                default -> false;
            };
        }
        private static boolean solidFloor(Material m) {
            return m==Material.FRAME||m==Material.WALL||m==Material.INDUSTRIAL_WALL||m==Material.PALE_INFILL;
        }
        private static void reserveAccess(MetropolisBlueprint baseline,Map<Long,List<Box>> masks,Placement fixture) {
            reserveAccess(baseline,fixture,box->indexMask(masks,box));
        }
        private static void reserveAccess(MetropolisBlueprint baseline,Placement fixture,java.util.function.Consumer<Box> accept) {
            Box b=fixture.box();int y=b.y0();
            // Tall bookcases and other usable fixtures still need bottom-level access.
            // Reserve only already walkable adjacent body space. Never inflate a
            // fixture into a historical wall/post and accidentally erase its bearing.
            for(int z=b.z0()-1;z<=b.z1();z++) for(int x=b.x0()-1;x<=b.x1();x++) {
                boolean beside=(x>=b.x0()&&x<b.x1()&&(z==b.z0()-1||z==b.z1()))
                    ||(z>=b.z0()&&z<b.z1()&&(x==b.x0()-1||x==b.x1()));
                if(beside&&baseline.materialAt(x,y,z).orElse(null)==Material.AIR
                    &&baseline.materialAt(x,y+1,z).orElse(null)==Material.AIR
                    &&solidFloor(baseline.materialAt(x,y-1,z).orElse(null)))
                    accept.accept(new Box(x,y,z,x+1,y+2,z+1));
            }
        }

        private enum GuardKind { ALWAYS, PIECE, AIR, STEP_HEADROOM }
        private enum GuardPass { STAIR, MONITOR, COLONNADE, GALLERY }
        private record Guard(Box box,GuardKind kind,String id) {}
        private final class ClearanceSnapshot {
            private final Map<Long,List<Guard>> bins=new HashMap<>();
            private final Map<String,List<Placement>> parcelContents=new HashMap<>();
            private final GuardPass pass;
            ClearanceSnapshot(MetropolisBlueprint baseline,GuardPass pass) {
                this.pass=pass;
                for(Piece piece:baseline.pieces()) {
                    for(Box box:piece.clearance()) add(box,GuardKind.PIECE,piece.id());
                    if(pass==GuardPass.GALLERY) for(Port port:piece.ports()) {
                        Point p=port.floor();int r=port.width()/2;
                        add((port.facing()==Facing.EAST||port.facing()==Facing.WEST)
                                ?new Box(p.x(),p.y()+1,p.z()-r,p.x()+1,p.y()+1+port.headroom(),p.z()+r+1)
                                :new Box(p.x()-r,p.y()+1,p.z(),p.x()+r+1,p.y()+1+port.headroom(),p.z()+1));
                    }
                }
                for(Parcel p:layout.parcels()) {
                    parcelContents.put(p.id(),new ArrayList<>());
                    Box b=p.bounds();int mid=(b.z0()+b.z1()-1)/2;
                    add(new Box(b.x0(),b.y0()+1,mid-2,b.x1(),b.y1()-1,mid+3));
                }
                for(PublicRoom room:baseline.rooms()) {Point s=room.standing();add(new Box(s.x(),s.y(),s.z(),s.x()+1,s.y()+2,s.z()+1));}
                for(Placement p:baseline.placements()) {
                    String id=p.id();Box b=p.box();
                    int parcel=id.indexOf("/parcel-");
                    if(parcel>=0) {
                        int end=id.indexOf('/',parcel+1);
                        if(end>0) {
                            var content=parcelContents.get(id.substring(0,end));
                            if(content!=null) content.add(p);
                        }
                    }
                    if(p.material()==Material.AIR&&!(pass==GuardPass.STAIR&&id.contains("/interior/"))) add(b,GuardKind.AIR,id);
                    if(accessFixture(p)) {
                        if(pass==GuardPass.GALLERY)add(b);
                        reserveAccess(baseline,p,this::add);
                    }
                    boolean flight=id.contains("/stair/")&&(pass==GuardPass.STAIR||!id.endsWith("/stair-stringer"));
                    if(flight||id.contains("/stair-landing/")||id.contains("/next-flight-approach/")) {
                        Box headroom=new Box(b.x0(),b.y1(),b.z0(),b.x1(),b.y1()+2,b.z1());
                        if(pass==GuardPass.GALLERY)add(headroom);else add(headroom,GuardKind.STEP_HEADROOM,id);
                    }
                    if(pass==GuardPass.GALLERY) {
                        if(p.material()==Material.LIGHT||p.material().name().startsWith("SIGN_"))add(b);
                        if(id.contains("/gallery-step/")||id.endsWith("/gallery-landing"))add(new Box(b.x0(),b.y0(),b.z0(),b.x1(),b.y1()+2,b.z1()));
                        if(id.endsWith("/gallery-landing")) {
                            int mid=(b.z0()+b.z1()-1)/2;
                            add(new Box(b.x0()-2,b.y1(),Math.min(b.z0(),mid-2),b.x0(),b.y1()+2,Math.max(b.z1(),mid+3)));
                        }
                        if(id.endsWith("/gallery-step/0"))add(new Box(b.x0()-2,b.y0(),b.z0()-1,b.x0(),b.y0()+2,b.z1()+1));
                    }
                }
            }
            private void add(Box box) { add(box,GuardKind.ALWAYS,""); }
            private void add(Box b,GuardKind kind,String id) {
                var guard=new Guard(b,kind,id);
                for(int z=b.z0()>>4;z<=(b.z1()-1)>>4;z++)for(int x=b.x0()>>4;x<=(b.x1()-1)>>4;x++)
                    bins.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(guard);
            }
            List<Placement> contents(String owner) {return parcelContents.getOrDefault(owner,List.of());}
            private boolean include(Guard g,String owner,Set<Box> owned) {
                String id=g.id();
                return switch(g.kind()) {
                    case ALWAYS -> true;
                    case PIECE -> !id.equals(owner)||!owned.contains(g.box());
                    case STEP_HEADROOM -> id.startsWith(owner+"/");
                    case AIR -> pass==GuardPass.GALLERY?!id.equals(owner+"/air"):
                            !id.startsWith(owner+"/stair-clearance/")
                            &&!(pass!=GuardPass.STAIR&&id.startsWith(owner+"/interior/"))
                            &&!(pass==GuardPass.COLONNADE&&id.startsWith(owner+"/roof/")&&id.contains("/monitor-void"));
                };
            }
            List<Box> guards(String owner,Set<Box> owned,int cx,int cz) {
                return bins.getOrDefault(key(cx,cz),List.of()).stream().filter(g->include(g,owner,owned)).map(Guard::box).toList();
            }
            Map<Long,List<Box>> galleryColumns(String owner,Box bounds) {
                Map<Long,List<Box>> local=new HashMap<>();
                for(int z=bounds.z0()>>4;z<=(bounds.z1()-1)>>4;z++)for(int x=bounds.x0()>>4;x<=(bounds.x1()-1)>>4;x++)
                    local.put(key(x,z),guards(owner,Set.of(),x,z));
                return local;
            }
        }
        private static boolean pierAxisClear(MetropolisBlueprint baseline,Map<Long,List<Box>> masks,Box parcel,int x,int z) {
            for(Box mask:masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))
                if(x>=mask.x0()&&x<mask.x1()&&z>=mask.z0()&&z<mask.z1()&&mask.y0()<parcel.y1()&&mask.y1()>-48) return false;
            for(int y=-48;y<parcel.y1();y++) {
                Placement prior=winning(baseline,x,y,z);
                if(prior==null) {
                    if(y>=parcel.y0()) return false; // Unauthored ocean is permitted only for foundations.
                    continue;
                }
                if(furnishing(prior)) return false;
                Material m=prior.material();
                if(!solidFloor(m)&&!(m==Material.AIR&&prior.id().contains("/interior/"))) return false;
            }
            return true;
        }
        private Map<Long,List<Box>> pierMasks(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=mandatoryMasks(baseline);
            for(Parcel p:layout.parcels()) {
                Box b=p.bounds();int midZ=(b.z0()+b.z1()-1)/2;
                indexMask(masks,new Box(b.x0(),b.y0()+1,midZ-2,b.x1(),b.y1()-1,midZ+3));
            }
            for(Placement p:baseline.placements()) if(accessFixture(p)) reserveAccess(baseline,masks,p);
            for(PublicRoom room:baseline.rooms()) {
                Point s=room.standing();
                indexMask(masks,new Box(s.x(),s.y(),s.z(),s.x()+1,s.y()+2,s.z()+1));
            }
            return masks;
        }
        private void continuousPiers(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=pierMasks(baseline);
            for(Parcel p:layout.parcels()) {
                Box b=p.bounds();Set<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();
                for(int x=b.x0();x<b.x1();x+=8)xs.add(x);xs.add(b.x1()-1);
                for(int z=b.z0();z<b.z1();z+=8)zs.add(z);zs.add(b.z1()-1);
                Set<Long> emitted=new HashSet<>();
                for(int cx:xs) for(int cz:zs) {
                    Placement center=winning(baseline,cx,b.y0()+1,cz);
                    // Do not resurrect an intentionally absent aisle/stair post.
                    if(center==null||center.material()!=Material.FRAME||!center.id().contains("/column/")
                        ||!pierAxisClear(baseline,masks,b,cx,cz)) continue;
                    for(int z=Math.max(b.z0(),cz-1);z<Math.min(b.z1(),cz+2);z++)
                        for(int x=Math.max(b.x0(),cx-1);x<Math.min(b.x1(),cx+2);x++)
                            if(!emitted.contains(key(x,z))&&pierAxisClear(baseline,masks,b,x,z)) {
                                emitted.add(key(x,z));
                                box(Phase.DETAIL,p.id()+"/load-pier/"+cx+"/"+cz+"/"+x+"/"+z,x,-48,z,1,b.y1()+48,1,Material.FRAME);
                            }
                }
                // Secondary edge-midpoint posts shorten finite paths to grounded
                // columns. Never fill bay centers or widen these single-block axes.
                for(int z=b.z0();z<b.z1();z+=4) for(int x=b.x0();x<b.x1();x+=4) {
                    int dx=(x-b.x0())%8,dz=(z-b.z0())%8;
                    if(!((dx==4&&dz==0)||(dx==0&&dz==4))||emitted.contains(key(x,z))) continue;
                    if(pierAxisClear(baseline,masks,b,x,z)) {
                        emitted.add(key(x,z));
                        box(Phase.DETAIL,p.id()+"/load-pier/secondary/"+x+"/"+z,x,-48,z,1,b.y1()+48,1,Material.FRAME);
                    }
                }
            }
        }
        private void crownBearings(MetropolisBlueprint baseline) {
            // A hollow crown's filled base alone is not a load path. Use only its
            // actual vertical FRAME walls, at corners and wall midpoints, and
            // reject the entire grounded axis on any protected cell, including
            // above-roof voids. No glazing/roof-light or arbitrary roof infill.
            Map<Long,List<Box>> masks=pierMasks(baseline);
            for(Parcel parcel:layout.parcels()) {
                Box b=parcel.bounds();Set<Long> emitted=new HashSet<>();
                for(Placement shell:baseline.placements()) {
                    String id=shell.id();Box c=shell.box();
                    if(shell.material()!=Material.FRAME||c.y0()!=b.y1()||!id.startsWith(parcel.id()+"/roof/")
                        ||!(id.endsWith("/clock-core")||id.endsWith("/monitor")||id.endsWith("/cap")||id.contains("/flue/"))) continue;
                    int[] xs={c.x0(),(c.x0()+c.x1()-1)/2,c.x1()-1};
                    int[] zs={c.z0(),(c.z0()+c.z1()-1)/2,c.z1()-1};
                    for(int x:xs) for(int z:zs) {
                        if(x!=c.x0()&&x!=c.x1()-1&&z!=c.z0()&&z!=c.z1()-1) continue;
                        if(emitted.contains(key(x,z))||baseline.materialAt(x,b.y1(),z).orElse(null)!=Material.FRAME
                            ||baseline.materialAt(x,b.y1()+1,z).orElse(null)!=Material.FRAME) continue;
                        int top=b.y1()+2;
                        while(top<c.y1()&&baseline.materialAt(x,top,z).orElse(null)==Material.FRAME) top++;
                        Box axis=new Box(b.x0(),b.y0(),b.z0(),b.x1(),top,b.z1());
                        if(!pierAxisClear(baseline,masks,axis,x,z)) continue;
                        emitted.add(key(x,z));
                        box(Phase.DETAIL,parcel.id()+"/crown-bearing/"+x+"/"+z,x,-48,z,1,top+48,1,Material.FRAME);
                    }
                }
            }
        }
        private void roofLoadPosts(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=pierMasks(baseline);
            // Panel redesign does not waive any independent access/clearance mask.
            Map<Long,List<Box>> roofGuards=new HashMap<>();
            for(Piece piece:pieces) for(Box air:piece.clearance()) indexMask(roofGuards,air);
            for(Placement p:baseline.placements()) {
                if(p.material()==Material.AIR&&!p.id().contains("/interior/")&&!p.id().contains("/roof/")) indexMask(roofGuards,p.box());
                if(accessFixture(p)) reserveAccess(baseline,roofGuards,p);
            }
            for(PublicRoom room:rooms) {Point s=room.standing();indexMask(roofGuards,new Box(s.x(),s.y(),s.z(),s.x()+1,s.y()+2,s.z()+1));}
            Map<String,Set<Long>> cuts=new HashMap<>();List<Placement> posts=new ArrayList<>();
            for(Parcel parcel:layout.parcels()) {
                Box b=parcel.bounds();
                for(Placement shell:baseline.placements()) {
                    String id=shell.id();Box c=shell.box();
                    if(shell.material()!=Material.FRAME||c.y0()!=b.y1()||!id.startsWith(parcel.id()+"/roof/")
                        ||!(id.endsWith("/monitor")||id.endsWith("/cap"))) continue;
                    String owner=id.substring(0,id.lastIndexOf('/')+1);
                    for(int z=c.z0();z<c.z1();z++) for(int x=c.x0();x<c.x1();x++) {
                        boolean gx=Math.floorMod(x-b.x0(),4)==0,gz=Math.floorMod(z-b.z0(),4)==0;
                        boolean ex=x==c.x0()||x==c.x1()-1,ez=z==c.z0()||z==c.z1()-1;
                        if(!((gx&&gz)||(ex&&gz)||(ez&&gx)||(ex&&ez))||!pierAxisClear(baseline,masks,b,x,z)) continue;
                        boolean clear=true;
                        for(int y=b.y1();y<c.y1();y++) {
                            Placement prior=winning(baseline,x,y,z);
                            if(protectedAt(roofGuards,x,y,z)||prior==null||!prior.id().startsWith(owner)
                                ||!(prior.material()==Material.FRAME||prior.material()==Material.AIR||prior.material()==Material.INDUSTRIAL_GLAZING)) {clear=false;break;}
                            for(Piece piece:pieces) for(Box air:piece.clearance()) if(air.contains(x,y,z)) clear=false;
                            for(PublicRoom room:rooms) if(room.standing().x()==x&&room.standing().z()==z&&y>=room.standing().y()&&y<room.standing().y()+2) clear=false;
                        }
                        if(!clear) continue;
                        cuts.computeIfAbsent(owner,k->new HashSet<>()).add(key(x,z));
                        posts.add(new Placement(parcel.id()+"/roof-load-post/"+x+"/"+z,new Box(x,-48,z,x+1,c.y1(),z+1),Material.FRAME));
                    }
                }
            }
            // Re-author only owned void/glazing panels around actual posts before
            // appending them. Keep phase/order; coalesce uncut east-west runs.
            List<Staged> panels=new ArrayList<>();
            for(Staged s:staged) {
                Placement p=s.placement();Box c=p.box();Set<Long> axes=null;
                if(p.material()==Material.AIR||p.material()==Material.INDUSTRIAL_GLAZING)
                    for(var cut:cuts.entrySet()) if(p.id().startsWith(cut.getKey())) {axes=cut.getValue();break;}
                boolean intersects=false;
                if(axes!=null) for(int z=c.z0();z<c.z1();z++) for(int x=c.x0();x<c.x1();x++) if(axes.contains(key(x,z))) intersects=true;
                if(!intersects) {panels.add(s);continue;}
                roofPanelSources.add(p);
                Set<Long> panelCuts=axes;
                for(int z=c.z0();z<c.z1();z++) {
                    int row=z;
                    columnRuns(c.x0(),c.x1(),x -> !panelCuts.contains(key(x,row)),(start,end) ->
                        panels.add(new Staged(s.phase(),new Placement(p.id()+"/panel/"+start+"/"+row,
                            new Box(start,c.y0(),row,end,c.y1(),row+1),p.material()))));
                }
            }
            staged.clear();staged.addAll(panels);
            for(Placement p:posts) staged.add(new Staged(Phase.DETAIL,p));
        }
        private void partitionServiceGaps(MetropolisBlueprint baseline) {
            // Shortening nonbearing suite walls can reveal old frontage rib stubs
            // which the original full-height infill had already overwritten below.
            // Remove only those obsolete single-level fragments, never real posts.
            for(Placement wall:baseline.placements()) if(wall.id().contains("/suite-wall/")) {
                Box b=wall.box();int gap=b.y1(),z=b.z0();
                columnRuns(b.x0(),b.x1(),x -> {
                    Placement prior=winning(baseline,x,gap,z);
                    if(prior==null||prior.material()==Material.AIR) return false;
                    boolean grounded=prior.material()==Material.FRAME;
                    for(int y=-48;y<=gap&&grounded;y++) if(baseline.materialAt(x,y,z).orElse(null)!=Material.FRAME) grounded=false;
                    if(grounded) return false;
                    if(prior.material()!=Material.FRAME||!prior.id().contains("/frontage/")||!prior.id().contains("/rib/")
                        ||baseline.placements().indexOf(prior)>=baseline.placements().indexOf(wall))
                        throw new IllegalStateException("Unexpected nonbearing partition service-gap obstruction: "+prior);
                    return true;
                },(start,end) -> box(Phase.APERTURE,wall.id()+"/partition-service-gap/"+start,start,gap,z,end-start,1,1,Material.AIR));
            }
        }
        private List<Placement> monitorStanchions(MetropolisBlueprint baseline) { return monitorBearings(baseline,false); }
        private List<Placement> monitorBearings(MetropolisBlueprint baseline,boolean interior) {
            List<Placement> posts=new ArrayList<>(),sources=new ArrayList<>();Map<String,List<Box>> panels=new HashMap<>();
            var clearance=new ClearanceSnapshot(baseline,interior?GuardPass.COLONNADE:GuardPass.MONITOR);
            for(Parcel parcel:layout.parcels()) {
                var contents=clearance.contents(parcel.id());
                Box c=parcel.bounds();List<Placement> shells=contents.stream().filter(p->p.id().startsWith(parcel.id()+"/roof/")&&p.id().endsWith("/monitor")&&p.material()==Material.FRAME&&p.box().y0()==c.y1()).toList();if(shells.isEmpty())continue;
                List<Placement> owned=contents.stream().filter(p->p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/stair-clearance/")||(interior&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void")))).toList();Set<Box> ownBoxes=new HashSet<>();owned.forEach(p->ownBoxes.add(p.box()));
                Map<Long,List<Box>> localGuards=new HashMap<>();
                List<Placement> local=new ArrayList<>();int mid=(c.z0()+c.z1()-1)/2;
                for(Placement shell:shells) {
                    List<Integer> axes=new ArrayList<>();if(interior){for(int x=shell.box().x0()+4;x<shell.box().x1()-1;x+=4)axes.add(x);}else{axes.add(shell.box().x0());axes.add(shell.box().x1()-1);}
                    for(int x:axes)for(int z:new int[]{mid-3,mid+3}) {
                        List<Placement> column;
                        if(interior)column=axisVicinity(baseline,x,z);else column=baseline.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements();
                        int cx=x>>4,cz=z>>4;
                        List<Box> guards=localGuards.computeIfAbsent(key(cx,cz),k->clearance.guards(parcel.id(),ownBoxes,cx,cz));
                        boolean allowed=interior?monitorColonnadeAxisClear(parcel,x,z,shell.box().y1(),column,pieces,guards):monitorAxisClear(parcel,x,z,shell.box().y1(),column,pieces,guards);
                        if(allowed)local.add(new Placement(parcel.id()+(interior?"/monitor-colonnade/":"/monitor-stanchion/")+x+"/"+z,new Box(x,-48,z,x+1,shell.box().y1(),z+1),Material.FRAME));
                    }
                }
                posts.addAll(local);
                for(Placement original:owned){List<Box> remaining=new ArrayList<>(List.of(original.box()));for(Placement support:local){List<Box> next=new ArrayList<>();for(Box b:remaining)next.addAll(subtract(b,support.box()));remaining=next;}if(!remaining.equals(List.of(original.box()))){sources.add(original);panels.put(original.id(),List.copyOf(remaining));}}
            }
            List<Staged> rewritten=new ArrayList<>();for(Staged s:staged){var replacement=panels.get(s.placement().id());if(replacement==null)rewritten.add(s);else for(int i=0;i<replacement.size();i++)rewritten.add(new Staged(s.phase(),new Placement(s.placement().id()+(interior?"/colonnade-panel/":"/stanchion-panel/")+i,replacement.get(i),Material.AIR)));}
            for(int i=0;i<pieces.size();i++){Piece p=pieces.get(i);List<Box> clear=new ArrayList<>();for(Box b:p.clearance()){Placement source=sources.stream().filter(s->s.id().startsWith(p.id()+"/")&&s.box().equals(b)).findFirst().orElse(null);if(source==null)clear.add(b);else clear.addAll(panels.get(source.id()));}pieces.set(i,new Piece(p.id(),p.purpose(),p.bounds(),p.ports(),p.supports(),clear));}
            staged.clear();staged.addAll(rewritten);for(Placement p:posts)staged.add(new Staged(Phase.DETAIL,p));return List.copyOf(sources);
        }
        private List<Placement> shedBearings(MetropolisBlueprint baseline) {
            List<Placement> posts=new ArrayList<>(),sources=new ArrayList<>();Map<String,List<Box>> panels=new HashMap<>();
            var clearance=new ClearanceSnapshot(baseline,GuardPass.MONITOR);
            for(Parcel parcel:layout.parcels()) {
                var contents=clearance.contents(parcel.id());
                Box c=parcel.bounds();List<Placement> ridges=loadingShedRidges(contents).stream().filter(p->p.id().startsWith(parcel.id()+"/roof/loading_shed/ridge/")&&p.box().y0()==c.y1()+1).toList();if(ridges.isEmpty())continue;
                List<Placement> owned=contents.stream().filter(p->(p.material()==Material.AIR&&p.id().startsWith(parcel.id()+"/stair-clearance/"))||(p.material()==Material.INDUSTRIAL_CLADDING&&p.id().equals(parcel.id()+"/roof/loading_shed/shed"))).toList();Set<Box> ownAir=new HashSet<>();for(Placement p:owned)if(p.material()==Material.AIR)ownAir.add(p.box());
                Map<Long,List<Box>> localGuards=new HashMap<>();
                List<Placement> local=new ArrayList<>();int mid=(c.z0()+c.z1()-1)/2;
                for(Placement ridge:ridges)for(int x:new int[]{ridge.box().x0(),ridge.box().x1()-1})for(int z:new int[]{mid-3,mid+3}) {
                    List<Placement> vicinity=axisVicinity(baseline,x,z);
                    int cx=x>>4,cz=z>>4;
                    var guards=localGuards.computeIfAbsent(key(cx,cz),k->clearance.guards(parcel.id(),ownAir,cx,cz));
                    if(shedAxisClear(parcel,x,z,ridge.box().y1(),vicinity,pieces,guards))local.add(new Placement(parcel.id()+"/shed-bearing/"+x+"/"+z,new Box(x,-48,z,x+1,ridge.box().y1(),z+1),Material.FRAME));
                }
                posts.addAll(local);for(Placement original:owned){List<Box> remaining=new ArrayList<>(List.of(original.box()));for(Placement support:local){List<Box> next=new ArrayList<>();for(Box b:remaining)next.addAll(subtract(b,support.box()));remaining=next;}if(!remaining.equals(List.of(original.box()))){sources.add(original);panels.put(original.id(),List.copyOf(remaining));}}
            }
            List<Staged> rewritten=new ArrayList<>();for(Staged s:staged){var replacement=panels.get(s.placement().id());if(replacement==null)rewritten.add(s);else for(int i=0;i<replacement.size();i++)rewritten.add(new Staged(s.phase(),new Placement(s.placement().id()+"/shed-panel/"+i,replacement.get(i),s.placement().material())));}
            for(int i=0;i<pieces.size();i++){Piece p=pieces.get(i);List<Box> clear=new ArrayList<>();for(Box b:p.clearance()){Placement source=sources.stream().filter(s->s.material()==Material.AIR&&s.id().startsWith(p.id()+"/stair-clearance/")&&s.box().equals(b)).findFirst().orElse(null);if(source==null)clear.add(b);else clear.addAll(panels.get(source.id()));}pieces.set(i,new Piece(p.id(),p.purpose(),p.bounds(),p.ports(),p.supports(),clear));}
            staged.clear();staged.addAll(rewritten);for(Placement p:posts)staged.add(new Staged(Phase.DETAIL,p));return List.copyOf(sources);
        }
        private void atriumUnderpin(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=pierMasks(baseline);
            for(Placement p:baseline.placements()) {
                if(p.material()==Material.AIR||accessFixture(p))indexMask(masks,p.box());
                if((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/")) {
                    Box c=p.box();indexMask(masks,new Box(c.x0(),c.y1(),c.z0(),c.x1(),c.y1()+2,c.z1()));
                }
            }
            for(Piece piece:pieces)for(Port port:piece.ports()) {
                Point p=port.floor();int r=port.width()/2;
                Box body=(port.facing()==Facing.EAST||port.facing()==Facing.WEST)?new Box(p.x(),p.y()+1,p.z()-r,p.x()+1,p.y()+1+port.headroom(),p.z()+r+1):new Box(p.x()-r,p.y()+1,p.z(),p.x()+r+1,p.y()+1+port.headroom(),p.z()+1);
                indexMask(masks,body);
            }
            java.util.function.BiFunction<Integer,Integer,List<Placement>> chunk=(x,z)->baseline.chunk(x,z).placements();
            for(Piece hall:pieces)if(hall.purpose().equals("district-atrium")) {
                List<Placement> shells=baseline.placements().stream().filter(p->p.id().equals(hall.id()+"/shell")&&p.material()==Material.WALL).toList();
                if(shells.size()!=1)throw new IllegalStateException("Ambiguous atrium floor "+hall.id());
                Box c=shells.get(0).box();List<Integer> xs=new ArrayList<>(),zs=new ArrayList<>();
                for(int x=c.x0();x<c.x1();x+=4)xs.add(x);if(xs.get(xs.size()-1)!=c.x1()-1)xs.add(c.x1()-1);
                for(int z=c.z0();z<c.z1();z+=4)zs.add(z);if(zs.get(zs.size()-1)!=c.z1()-1)zs.add(c.z1()-1);
                List<Placement> additions=new ArrayList<>();Set<Long> grounded=new HashSet<>();List<Box> beams=new ArrayList<>();
                for(int z:zs)for(int x:xs) {
                    Box axis=new Box(x,-48,z,x+1,c.y0(),z+1);
                    if(atriumUnderpinClear(hall.id(),axis,pieces,masks,chunk)) {
                        grounded.add(key(x,z));boolean identical=true;
                        for(int y=-48;y<c.y0();y++){Placement p=winning(baseline,x,y,z);if(p==null||p.material()!=Material.FRAME){identical=false;break;}}
                        if(!identical)additions.add(new Placement(hall.id()+"/atrium-underpin/pile/"+x+"/"+z,axis,Material.FRAME));
                    }
                }
                for(int x:xs){Box line=new Box(x,c.y0()-1,c.z0(),x+1,c.y0(),c.z1());if(atriumUnderpinClear(hall.id(),line,pieces,masks,chunk)){beams.add(line);additions.add(new Placement(hall.id()+"/atrium-underpin/girder-x/"+x,line,Material.FRAME));}}
                for(int z:zs){Box line=new Box(c.x0(),c.y0()-1,z,c.x1(),c.y0(),z+1);if(atriumUnderpinClear(hall.id(),line,pieces,masks,chunk)){beams.add(line);additions.add(new Placement(hall.id()+"/atrium-underpin/girder-z/"+z,line,Material.FRAME));}}
                // Connection is an architectural invariant, NOT a claim of native carrying capacity.
                int w=c.x1()-c.x0(),d=c.z1()-c.z0();boolean[][] plane=new boolean[d][w],seen=new boolean[d][w];ArrayDeque<Point> queue=new ArrayDeque<>();
                for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++) {
                    Placement p=winning(baseline,x,c.y0()-1,z);boolean frame=p!=null&&p.material()==Material.FRAME;
                    for(Box line:beams)if(line.contains(x,c.y0()-1,z)){frame=true;break;}
                    if(grounded.contains(key(x,z)))frame=true;plane[z-c.z0()][x-c.x0()]=frame;
                    if(!frame)continue;boolean full=grounded.contains(key(x,z));
                    if(!full){full=true;for(int y=-48;y<c.y0();y++){p=winning(baseline,x,y,z);if(p==null||p.material()!=Material.FRAME){full=false;break;}}}
                    if(full){seen[z-c.z0()][x-c.x0()]=true;queue.add(new Point(x,0,z));}
                }
                while(!queue.isEmpty()){Point p=queue.remove();for(int[] v:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){int x=p.x()+v[0]-c.x0(),z=p.z()+v[1]-c.z0();if(x>=0&&x<w&&z>=0&&z<d&&plane[z][x]&&!seen[z][x]){seen[z][x]=true;queue.add(new Point(x+c.x0(),0,z+c.z0()));}}}
                for(Box line:beams)for(int z=line.z0();z<line.z1();z++)for(int x=line.x0();x<line.x1();x++)if(!seen[z-c.z0()][x-c.x0()])throw new IllegalStateException("Ungrounded whole atrium girder "+hall.id()+" "+line);
                for(Placement p:additions)staged.add(new Staged(Phase.DETAIL,p));
            }
        }
        private List<Placement> galleryColonnade(MetropolisBlueprint baseline) {
            List<Placement> sources=new ArrayList<>(),posts=new ArrayList<>(),hangers=new ArrayList<>();Map<String,List<Box>> replacements=new HashMap<>();
            var clearance=new ClearanceSnapshot(baseline,GuardPass.GALLERY);
            java.util.function.BiFunction<Integer,Integer,List<Placement>> chunk=(x,z)->baseline.chunk(x,z).placements();
            for(Piece hall:pieces)if(hall.purpose().equals("district-atrium")) {
                List<Placement> shells=baseline.placements().stream().filter(p->p.id().equals(hall.id()+"/shell")&&p.material()==Material.WALL).toList();
                List<Placement> airs=baseline.placements().stream().filter(p->p.id().equals(hall.id()+"/air")&&p.material()==Material.AIR).toList();
                if(shells.size()!=1||airs.size()!=1)throw new IllegalStateException("Ambiguous original gallery shell/AIR "+hall.id());
                Box c=shells.get(0).box();Placement air=airs.get(0);List<Placement> local=new ArrayList<>();Map<Long,List<Box>> masks=clearance.galleryColumns(hall.id(),c);
                List<Integer> xs=new ArrayList<>(),zs=new ArrayList<>();for(int x=c.x0();x<c.x1();x+=4)xs.add(x);if(xs.get(xs.size()-1)!=c.x1()-1)xs.add(c.x1()-1);for(int z=c.z0();z<c.z1();z+=4)zs.add(z);if(zs.get(zs.size()-1)!=c.z1()-1)zs.add(c.z1()-1);
                for(int z:zs)for(int x:xs)if(galleryFloor(winning(baseline,x,c.y0()+8,z),hall.id())){Box column=new Box(x,c.y0()+1,z,x+1,c.y0()+8,z+1);if(galleryColumnClear(hall.id(),c,column,pieces,masks,chunk))local.add(new Placement(hall.id()+"/gallery-colonnade/column/"+x+"/"+z,column,Material.FRAME));}
                Set<Long> plane=new HashSet<>(),seen=new HashSet<>();ArrayDeque<Point> queue=new ArrayDeque<>();for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++)if(galleryFloor(winning(baseline,x,c.y0()+8,z),hall.id()))plane.add(key(x,z));
                for(Placement p:local){Point n=new Point(p.box().x0(),0,p.box().z0());if(seen.add(key(n.x(),n.z())))queue.add(n);}
                while(!queue.isEmpty()){Point p=queue.remove();for(int[] v:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){int x=p.x()+v[0],z=p.z()+v[1];if(plane.contains(key(x,z))&&seen.add(key(x,z)))queue.add(new Point(x,0,z));}}
                if(!seen.containsAll(plane))throw new IllegalStateException("Unanchored original gallery "+hall.id()); // Connectivity, never native carrying capacity.
                // Hangers are deliberately NOT grounded gallery posts or graph anchors.
                List<Placement> lampHangers=new ArrayList<>();
                for(Placement light:baseline.placements())if(light.material()==Material.LIGHT&&light.id().startsWith(hall.id()+"/lamp/")) {
                    Box b=light.box(),gap=new Box(b.x0(),c.y0()+15,b.z0(),b.x0()+1,c.y0()+16,b.z0()+1);
                    if(upperLampHangerClear(hall.id(),c,light,gap,pieces,masks,chunk))lampHangers.add(new Placement(light.id()+"/steel-hanger",gap,Material.FRAME));
                }
                List<Box> panels=new ArrayList<>(List.of(air.box()));for(Placement p:local){List<Box> next=new ArrayList<>();for(Box panel:panels)next.addAll(subtract(panel,p.box()));panels=next;}
                for(Placement p:lampHangers){List<Box> next=new ArrayList<>();for(Box panel:panels)next.addAll(subtract(panel,p.box()));panels=next;}
                sources.add(air);replacements.put(air.id(),List.copyOf(panels));posts.addAll(local);hangers.addAll(lampHangers);
            }
            List<Staged> rewritten=new ArrayList<>();for(Staged s:staged){List<Box> panels=replacements.get(s.placement().id());if(panels==null)rewritten.add(s);else for(int i=0;i<panels.size();i++)rewritten.add(new Staged(s.phase(),new Placement(s.placement().id()+"/gallery-air-panel/"+i,panels.get(i),s.placement().material())));}
            staged.clear();staged.addAll(rewritten);for(Placement p:posts)staged.add(new Staged(Phase.DETAIL,p));for(Placement p:hangers)staged.add(new Staged(Phase.DETAIL,p));return List.copyOf(sources);
        }
        private void foundationPiles(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> guards=pierMasks(baseline);
            // No interior exception: a lower occupied band must never become a
            // foundation merely because this parcel starts above it.
            for(Placement p:baseline.placements())if(p.material()==Material.AIR)indexMask(guards,p.box());
            for(Parcel parcel:layout.parcels()) {
                Box c=parcel.bounds();
                for(int z=c.z0();z<c.z1();z+=4)for(int x=c.x0();x<c.x1();x+=4) {
                    List<Placement> column=new ArrayList<>();
                    for(Placement p:baseline.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements())if(p.box().x0()<=x&&p.box().x1()>x&&p.box().z0()<=z&&p.box().z1()>z&&p.box().y0()<c.y0()&&p.box().y1()>-48)column.add(p);
                    if(!foundationAxisClear(parcel,x,z,column,pieces,guards.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of())))continue;
                    boolean identical=true;
                    for(int y=-48;y<c.y0();y++){Placement p=foundationWinner(column,x,y,z);if(p==null||p.material()!=Material.FRAME){identical=false;break;}}
                    if(!identical)staged.add(new Staged(Phase.DETAIL,new Placement(parcel.id()+"/foundation-pile/"+x+"/"+z,new Box(x,-48,z,x+1,c.y0(),z+1),Material.FRAME)));
                }
            }
        }
        private static List<Box> subtract(Box b,Box cut) {
            int x0=Math.max(b.x0(),cut.x0()),x1=Math.min(b.x1(),cut.x1()),y0=Math.max(b.y0(),cut.y0()),y1=Math.min(b.y1(),cut.y1()),z0=Math.max(b.z0(),cut.z0()),z1=Math.min(b.z1(),cut.z1());
            if(x0>=x1||y0>=y1||z0>=z1)return List.of(b);
            List<Box> out=new ArrayList<>();
            if(b.x0()<x0)out.add(new Box(b.x0(),b.y0(),b.z0(),x0,b.y1(),b.z1()));
            if(x1<b.x1())out.add(new Box(x1,b.y0(),b.z0(),b.x1(),b.y1(),b.z1()));
            if(b.y0()<y0)out.add(new Box(x0,b.y0(),b.z0(),x1,y0,b.z1()));
            if(y1<b.y1())out.add(new Box(x0,y1,b.z0(),x1,b.y1(),b.z1()));
            if(b.z0()<z0)out.add(new Box(x0,y0,b.z0(),x1,y1,z0));
            if(z1<b.z1())out.add(new Box(x0,y0,z1,x1,y1,b.z1()));
            return out;
        }
        private List<Placement> stairSupports(MetropolisBlueprint baseline) {
            List<Placement> sources=new ArrayList<>(),supports=new ArrayList<>();Map<String,List<Box>> panels=new HashMap<>();
            var clearance=new ClearanceSnapshot(baseline,GuardPass.STAIR);
            for(Parcel parcel:layout.parcels()) {
                Box b=parcel.bounds();if(parcel.floors()<2)continue;
                var contents=clearance.contents(parcel.id());
                List<Placement> air=contents.stream().filter(p->p.id().startsWith(parcel.id()+"/stair-clearance/")).toList();
                Set<Box> owned=new HashSet<>();air.forEach(p->owned.add(p.box()));
                Map<Long,List<Box>> masks=new HashMap<>();
                // Local views retain all flights, landings and approaches on every floor of this parcel.
                for(int z=b.z0()>>4;z<=(b.z1()-1)>>4;z++)for(int x=b.x0()>>4;x<=(b.x1()-1)>>4;x++)
                    masks.put(key(x,z),clearance.guards(parcel.id(),owned,x,z));
                int mid=(b.z0()+b.z1()-1)/2,z=mid+7,first=b.x0()+3,last=b.x0()+parcel.floorHeight()+2;
                List<Integer> xs=new ArrayList<>();List<Placement> local=new ArrayList<>();
                for(int x=first;x<=last;x++)if(x==first||x==last||Math.floorMod(x-b.x0(),4)==0) {
                    boolean clear=true;
                    for(int y=-48;y<b.y1();y++) {
                        Placement p=winning(baseline,x,y,z);
                        if(protectedAt(masks,x,y,z)||(p==null&&y>=b.y0())){clear=false;break;}
                        if(p!=null&&(furnishing(p)||(!solidFloor(p.material())&&!(p.material()==Material.AIR&&(p.id().contains("/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/")))))){clear=false;break;}
                    }
                    if(clear){xs.add(x);local.add(new Placement(parcel.id()+"/stair-load-post/"+x+"/"+z,new Box(x,-48,z,x+1,b.y1(),z+1),Material.FRAME));}
                }
                if(xs.isEmpty())throw new IllegalStateException("Unserved stair core "+parcel.id());
                for(int i=1;i<xs.size();i++)if(xs.get(i)-xs.get(i-1)>4)throw new IllegalStateException("Stair post gap exceeds four "+parcel.id());
                for(Placement step:contents)if(step.id().startsWith(parcel.id()+"/stair/")&&step.material()==Material.STEP_EAST) {
                    int x=step.box().x0(),y=step.box().y0();
                    if(xs.stream().mapToInt(px->Math.abs(px-x)).min().orElseThrow()>4||protectedAt(masks,x,y,z))throw new IllegalStateException("Unserved/protected stair stringer "+step.id());
                    Placement p=winning(baseline,x,y,z);
                    if(p==null||furnishing(p)||(!solidFloor(p.material())&&!(p.material()==Material.AIR&&p.id().startsWith(parcel.id()+"/stair-clearance/"))))throw new IllegalStateException("Unexpected stair stringer material "+p);
                    local.add(new Placement(step.id()+"/stair-stringer",new Box(x,y,z,x+1,y+1,z+1),Material.FRAME));
                }
                supports.addAll(local);
                for(Placement original:air) {
                    List<Box> remaining=new ArrayList<>(List.of(original.box()));
                    for(Placement support:local){List<Box> next=new ArrayList<>();for(Box c:remaining)next.addAll(subtract(c,support.box()));remaining=next;}
                    sources.add(original);panels.put(original.id(),List.copyOf(remaining));
                }
            }
            List<Staged> rewritten=new ArrayList<>();
            for(Staged s:staged) {
                var replacement=panels.get(s.placement().id());
                if(replacement==null)rewritten.add(s);
                else for(int i=0;i<replacement.size();i++)rewritten.add(new Staged(s.phase(),new Placement(s.placement().id()+"/panel/"+i,replacement.get(i),Material.AIR)));
            }
            for(int i=0;i<pieces.size();i++) {
                Piece piece=pieces.get(i);List<Box> clear=new ArrayList<>();
                for(Box c:piece.clearance()) {
                    Placement source=sources.stream().filter(p->p.id().startsWith(piece.id()+"/stair-clearance/")&&p.box().equals(c)).findFirst().orElse(null);
                    if(source==null)clear.add(c);else clear.addAll(panels.get(source.id()));
                }
                pieces.set(i,new Piece(piece.id(),piece.purpose(),piece.bounds(),piece.ports(),piece.supports(),clear));
            }
            staged.clear();staged.addAll(rewritten);for(Placement p:supports)staged.add(new Staged(Phase.DETAIL,p));
            return List.copyOf(sources);
        }
        private static boolean bearingCell(MetropolisBlueprint baseline,Map<Long,List<Box>> masks,int x,int y,int z) {
            if(protectedAt(masks,x,y,z)) return false;
            Material slab=baseline.materialAt(x,y+1,z).orElse(null);
            // Only actual full floor/roof slabs count, not an absent double-height nave.
            if(slab!=Material.WALL&&slab!=Material.INDUSTRIAL_WALL&&slab!=Material.FRAME) return false;
            Material prior=baseline.materialAt(x,y,z).orElse(null);
            return prior==null||prior==Material.AIR||prior==Material.WALL
                ||prior==Material.INDUSTRIAL_WALL||prior==Material.FRAME||prior==Material.PALE_INFILL;
        }
        private void cofferedJoists(MetropolisBlueprint baseline) {
            Map<Long,List<Box>> masks=mandatoryMasks(baseline);
            for(Parcel p:layout.parcels()) {
                Box b=p.bounds();
                for(int f=0;f<=p.floors();f++) {
                    int y=b.y0()+f*p.floorHeight()-1;
                    int width=b.x1()-b.x0(),depth=b.z1()-b.z0();
                    boolean[][] valid=new boolean[depth][width];
                    for(int dz=0;dz<depth;dz++) for(int dx=0;dx<width;dx++)
                        if(dx%4==0||dz%4==0||dx==width-1||dz==depth-1)
                            valid[dz][dx]=bearingCell(baseline,masks,b.x0()+dx,y,b.z0()+dz);
                    // Emit long east-west girders, then the remaining north-south
                    // runs. Intersections are emitted once, not as thousands of points.
                    for(int dz=0;dz<depth;dz++) if(dz%4==0||dz==depth-1) {
                        int start=-1;
                        for(int dx=0;dx<=width;dx++) {
                            boolean present=dx<width&&valid[dz][dx];
                            if(present) {if(start<0)start=dx;valid[dz][dx]=false;}
                            if(!present&&start>=0) {
                                box(Phase.DETAIL,p.id()+"/load-grid/"+f+"/x/"+dz+"/"+start,b.x0()+start,y,b.z0()+dz,dx-start,1,1,Material.FRAME);start=-1;
                            }
                        }
                    }
                    for(int dx=0;dx<width;dx++) {
                        int start=-1;
                        for(int dz=0;dz<=depth;dz++) {
                            boolean present=dz<depth&&valid[dz][dx];
                            if(present&&start<0)start=dz;
                            if(!present&&start>=0) {
                                box(Phase.DETAIL,p.id()+"/load-grid/"+f+"/z/"+dx+"/"+start,b.x0()+dx,y,b.z0()+start,1,1,dz-start,Material.FRAME);start=-1;
                            }
                        }
                    }
                }
            }
            // Ceiling lights hang one block below their old position; a finite steel
            // bracket fills that old position so lighting never severs a joist.
            for(Placement lamp:baseline.placements()) if(lamp.material()==Material.LIGHT&&lamp.id().contains("/parcel-")&&lamp.id().contains("/lamp/")) {
                Box b=lamp.box();int x=b.x0(),y=b.y0(),z=b.z0();
                if(baseline.materialAt(x,y,z).orElse(null)!=Material.LIGHT) continue;
                if(protectedAt(masks,x,y,z)||!bearingCell(baseline,masks,x,y+1,z))
                    throw new IllegalStateException("Ceiling lamp lacks clear finite backing: "+lamp.id());
                box(Phase.DETAIL,lamp.id()+"/steel-bracket",x,y+1,z,1,1,1,Material.FRAME);
            }
        }
        private static Facing outward(Point at,Point other) {
            if(at.x()!=other.x()) return at.x()<other.x()?Facing.WEST:Facing.EAST;
            return at.z()<other.z()?Facing.NORTH:Facing.SOUTH;
        }
        void sign(String id,int x,int y,int z,Material facing,String a,String b,String c,String d) {
            box(Phase.DETAIL,id,x,y,z,1,1,1,facing);
            List<String> lines=List.of(a,b,c,d).stream().map(line->line.length()>15?line.substring(0,15):line).toList();
            signs.add(new WayfindingSign(id,new Point(x,y,z),facing,lines));
        }
        void corridor(Route r) {
            Box b=corridorBounds(r),air=corridorAir(r); String id=r.id();
            box(Phase.SHELL,id+"/shell",b,Material.WALL);
            box(Phase.OPENING,id+"/clearance",air,Material.AIR);
            // Glazing is inset between end piers; geometry is later opened at real union junctions.
            if(r.from().x()!=r.to().x()) {
                for(int x=b.x0()+4;x<b.x1()-3;x+=8) for(int z:new int[]{b.z0(),b.z1()-1})
                    box(Phase.SHELL,id+"/view/"+x+"/"+z,x,b.y0()+2,z,Math.min(3,b.x1()-1-x),2,1,Material.GLASS);
                for(int x=b.x0();x<b.x1();x+=8) for(int z:new int[]{b.z0(),b.z1()-1}) corridorPier(id,x,b.y0(),z);
                for(int x=b.x0()+2;x<b.x1()-2;x+=12) box(Phase.DETAIL,id+"/light/"+x,x,b.y0()+5,(b.z0()+b.z1()-1)/2,1,1,1,Material.LIGHT);
            } else {
                for(int z=b.z0()+4;z<b.z1()-3;z+=8) for(int x:new int[]{b.x0(),b.x1()-1})
                    box(Phase.SHELL,id+"/view/"+x+"/"+z,x,b.y0()+2,z,1,2,Math.min(3,b.z1()-1-z),Material.GLASS);
                for(int z=b.z0();z<b.z1();z+=8) for(int x:new int[]{b.x0(),b.x1()-1}) corridorPier(id,x,b.y0(),z);
                for(int z=b.z0()+2;z<b.z1()-2;z+=12) box(Phase.DETAIL,id+"/light/"+z,(b.x0()+b.x1()-1)/2,b.y0()+5,z,1,1,1,Material.LIGHT);
            }
            pieces.add(new Piece(id,r.kind(),b,List.of(new Port(id+"/a",r.from(),outward(r.from(),r.to()),5,4),new Port(id+"/b",r.to(),outward(r.to(),r.from()),5,4)),List.of(new SupportInterface(id+"/floor",new Box(b.x0(),b.y0(),b.z0(),b.x1(),b.y0()+1,b.z1()))),List.of(air)));
        }
        void corridorPier(String id,int x,int y,int z) {
            column(id+"/foot/"+x+"/"+z,x,y,z);
            // Route unions remove intermediate walls; do not place a support into their reserved volume.
            for(int h=0;h<7;h++) if(!reserved(x,y+h,z)) box(Phase.STRUCTURE,id+"/rib/"+x+"/"+z+"/"+h,x,y+h,z,1,1,1,Material.FRAME);
        }
        void building(Parcel p) {
            Box b=p.bounds(); String id=p.id(); int width=b.x1()-b.x0(),depth=b.z1()-b.z0();
            int midZ=(b.z0()+b.z1()-1)/2;
            List<Box> clearance=new ArrayList<>();
            List<SupportInterface> supports=new ArrayList<>();
            ArchitecturalProgram program=ArchitecturalProgram.of(p.purpose());
            Material wall=(p.purpose()==Purpose.HOUSING||p.purpose()==Purpose.CIVIC_HALL||p.purpose()==Purpose.EXCHANGE_HALL)?Material.WALL:Material.INDUSTRIAL_WALL;
            // Continuous frame is authored first and floors shell around it; no decorative block is credited as a bearing.
            Set<Integer> px=new TreeSet<>(),pz=new TreeSet<>();
            for(int x=b.x0();x<b.x1();x+=8) px.add(x); px.add(b.x1()-1);
            for(int z=b.z0();z<b.z1();z+=8) pz.add(z); pz.add(b.z1()-1);
            for(int x:px) for(int z:pz) {
                column(id+"/foundation/"+x+"/"+z,x,b.y0(),z);
                supports.add(new SupportInterface(id+"/footing/"+x+"/"+z,new Box(x,b.y0()-1,z,x+1,b.y0(),z+1)));
            }
            for(int f=0;f<p.floors();f++) {
                int fy=b.y0()+f*p.floorHeight(),fh=p.floorHeight();
                box(Phase.SHELL,id+"/floor/"+f,b.x0(),fy,b.z0(),width,1,depth,wall);
                box(Phase.SHELL,id+"/ceiling/"+f,b.x0(),fy+fh,b.z0(),width,1,depth,wall);
                for(int z:new int[]{b.z0(),b.z1()-1}) box(Phase.SHELL,id+"/wall-z/"+f+"/"+z,b.x0(),fy+1,z,width,fh-1,1,wall);
                for(int x:new int[]{b.x0(),b.x1()-1}) box(Phase.SHELL,id+"/wall-x/"+f+"/"+x,x,fy+1,b.z0(),1,fh-1,depth,wall);
                // The interior volume is explicit air, not absence (which means exterior ocean).
                box(Phase.SHELL,id+"/interior/"+f,b.x0()+1,fy+1,b.z0()+1,width-2,fh-1,depth-2,Material.AIR);
                for(int x:px) for(int z:pz) {
                    // Public central aisle and stairs are reserved; internal posts are not restored through them.
                    boolean aisle=Math.abs(z-midZ)<=2;
                    boolean stair=x>=b.x0()+2&&x<=b.x0()+fh+5&&z>=midZ+3&&z<=midZ+7;
                    if(!aisle&&!stair) box(Phase.INTERIOR,id+"/column/"+f+"/"+x+"/"+z,x,fy+1,z,1,fh-1,1,Material.FRAME);
                }
                // Repeated facade BAYS, not random block noise; crowns and plinths remain continuous.
                for(int x=b.x0()+3;x<b.x1()-4;x+=8) for(int z:new int[]{b.z0(),b.z1()-1})
                    box(Phase.SHELL,id+"/window/"+f+"/"+x+"/"+z,x,fy+2,z,3,Math.min(3,fh-3),1,Material.GLASS);
                for(int z=b.z0()+3;z<b.z1()-4;z+=8) for(int x:new int[]{b.x0(),b.x1()-1})
                    box(Phase.SHELL,id+"/window-side/"+f+"/"+x+"/"+z,x,fy+2,z,1,Math.min(3,fh-3),3,Material.GLASS);
                for(int x=b.x0()+5;x<b.x1()-3;x+=8) for(int z:new int[]{midZ-6,midZ+8})
                    box(Phase.DETAIL,id+"/lamp/"+f+"/"+x+"/"+z,x,fy+fh-2,z,1,1,1,Material.LIGHT);
                // Two purpose-bearing occupied zones each floor, outside all circulation.
                for(int side:new int[]{-1,1}) {
                    int x=b.x0()+5,z=midZ+(side<0?-6:9);
                    rooms.add(new PublicRoom(id+"/room/"+f+"/"+side,id,new Point(x,fy+1,z),f==0?program.groundRoom():program.upperRoom()));
                }
                rooms.add(new PublicRoom(id+"/lobby/"+f,id,new Point(b.x0()+3,fy+1,midZ),"circulation"));
                furnish(p,f,fy,midZ);
                roomGrammar(p,f,fy,midZ);
                if(f>0&&program.centralHall()) box(Phase.OPENING,id+"/double-height-nave/"+f,b.x0()+10,fy,midZ-2,width-18,1,5,Material.AIR);
                if(f<p.floors()-1) {
                    Box stairAir=new Box(b.x0()+2,fy+1,midZ+3,b.x0()+fh+6,fy+fh+4,midZ+8);
                    clearance.add(stairAir);
                    box(Phase.OPENING,id+"/stair-clearance/"+f,stairAir,Material.AIR);
                    for(int s=0;s<fh;s++) box(Phase.INTERIOR,id+"/stair/"+f+"/"+s,b.x0()+3+s,fy+1+s,midZ+4,1,1,3,Material.STEP_EAST);
                    box(Phase.INTERIOR,id+"/stair-landing/"+f,b.x0()+3+fh,fy+fh,midZ+3,3,1,5,Material.FRAME);
                    box(Phase.INTERIOR,id+"/next-flight-approach/"+f,b.x0()+2,fy+fh,midZ+3,1,1,5,Material.FRAME);
                }
            }
            Point entrance=p.entrance();
            Box aperture=new Box(entrance.x(),entrance.y(),entrance.z()-1,entrance.x()+1,entrance.y()+4,entrance.z()+2);
            clearance.add(aperture); box(Phase.OPENING,id+"/entrance",aperture,Material.AIR);
            for(int side:new int[]{-2,2}) box(Phase.APERTURE,id+"/door-jamb/"+side,entrance.x(),b.y0()+1,midZ+side,1,4,1,Material.FRAME);
            box(Phase.APERTURE,id+"/door-lintel",entrance.x(),b.y0()+5,midZ-2,1,1,5,Material.FRAME);
            // Roof cap and a shallow observation crown vary massing without unsupported appendages.
            box(Phase.DETAIL,id+"/roof-cap",b.x0(),b.y1()-1,b.z0(),width,1,depth,Material.INDUSTRIAL_WALL);
            facade(p,program); roof(p,program);
            int sx=p.facing()==Facing.WEST?b.x0()-1:b.x1();
            sign(id+"/building-sign",sx,b.y0()+2,midZ+2,p.facing()==Facing.WEST?Material.SIGN_WEST:Material.SIGN_EAST,
                p.purpose().name().replace('_',' '),"PUBLIC ENTRY","TRANSIT: RING","CITY "+layout.regionX()+":"+layout.regionZ());
            if(p.damaged()) quarantine(p,px,pz);
            Box complete=new Box(b.x0()-1,b.y0(),b.z0()-1,b.x1()+1,b.y1()+program.crownHeight()+1,b.z1()+1);
            pieces.add(new Piece(id,p.purpose().name(),complete,List.of(new Port(id+"/entrance",new Point(p.facing()==Facing.WEST?b.x0()-1:b.x1(),b.y0(),entrance.z()),p.facing(),3,4)),supports,clearance));
        }
        void furnish(Parcel p,int f,int y,int midZ) {
            Box b=p.bounds(); String id=p.id()+"/furnish/"+f;
            int x=b.x1()-5,z=b.z0()+3;
            switch(p.purpose()) {
                case HOUSING -> {
                    for(int bedX:new int[]{b.x0()+4,b.x1()-5}) {
                        box(Phase.DETAIL,id+"/bed-head/"+bedX,bedX,y+1,z,1,1,1,Material.BED_HEAD_NORTH);
                        box(Phase.DETAIL,id+"/bed-foot/"+bedX,bedX,y+1,z+1,1,1,1,Material.BED_FOOT_NORTH);
                    }
                    box(Phase.DETAIL,id+"/table",x,y+1,b.z1()-4,1,1,1,Material.CRAFTING_TABLE);
                }
                case WORKSHOP,FACTORY_HALL,MAINTENANCE_DEPOT -> {
                    for(int fx=b.x0()+4;fx<b.x1()-4;fx+=8) box(Phase.DETAIL,id+"/bench/"+fx,fx,y+1,z,2,1,1,Material.SMITHING_TABLE);
                    box(Phase.DETAIL,id+"/cutting",x,y+1,b.z1()-4,1,1,1,Material.STONECUTTER);
                }
                case CIVIC_HALL,EXCHANGE_HALL,STATION,PUBLIC_CONCOURSE -> {
                    for(int fx=b.x0()+4;fx<b.x1()-4;fx+=8) box(Phase.DETAIL,id+"/seating/"+fx,fx,y+1,z,3,1,1,Material.STEP_EAST);
                }
                case WAREHOUSE -> {
                    for(int fx=b.x0()+4;fx<b.x1()-4;fx+=8) box(Phase.DETAIL,id+"/rack/"+fx,fx,y+1,z,2,3,2,Material.FRAME);
                }
                case UTILITY_PLANT,SERVICE_TOWER -> {
                    for(int fx=b.x0()+4;fx<b.x1()-4;fx+=8) box(Phase.DETAIL,id+"/static-conduit/"+fx,fx,y+1,z,1,p.floorHeight()-2,1,Material.FRAME);
                }
                case OBSERVATION_GALLERY -> box(Phase.DETAIL,id+"/display",x,y+1,z,1,1,1,Material.BOOKSHELF);
            }
        }
        void roomGrammar(Parcel p,int f,int y,int midZ) {
            Box b=p.bounds();String id=p.id()+"/program/"+f;int h=p.floorHeight()-1;
            if(p.purpose()==Purpose.HOUSING) {
                if(p.floorHeight()<7) throw new IllegalStateException("Housing needs a three-high door, lintel and service gap: "+p.id());
                // Nonbearing suite partitions stop below the structural coffer:
                // retain the three-high doorway and lintel, with an AIR transom
                // separating weak infill from the floor's finite steel framing.
                int partitionHeight=p.floorHeight()-3;
                for(int side:new int[]{-1,1}) {
                    int z=midZ+side*3;
                    // Brace the long partition bay from inside the suite, clear of
                    // the central aisle, landing and the two three-wide doors.
                    if(f==0 && side==1) {
                        int post=b.x0()+21;
                        column(id+"/partition-foot",post,y,z+1);
                        box(Phase.INTERIOR,id+"/partition-post",post,y,z+1,1,p.floors()*p.floorHeight(),1,Material.FRAME);
                    }
                    box(Phase.INTERIOR,id+"/suite-wall/"+side,b.x0()+1,y+1,z,b.x1()-b.x0()-2,partitionHeight,1,Material.PALE_INFILL);
                    for(int x:new int[]{b.x0()+4,b.x1()-7}) box(Phase.APERTURE,id+"/suite-door/"+side+"/"+x,x,y+1,z,3,3,1,Material.AIR);
                }
                box(Phase.DETAIL,id+"/reading-shelf",b.x1()-5,y+1,b.z1()-5,2,2,1,Material.BOOKSHELF);
            }
            if(p.purpose()==Purpose.CIVIC_HALL) {
                for(int x=b.x0()+12;x<b.x1()-5;x+=8) box(Phase.DETAIL,id+"/records/"+x,x,y+1,b.z1()-4,3,3,1,Material.BOOKSHELF);
                if(f>0) box(Phase.DETAIL,id+"/council-dais",b.x1()-8,y+1,b.z0()+4,3,1,5,Material.INDUSTRIAL_CLADDING);
            }
            if(p.purpose()==Purpose.WAREHOUSE) {
                for(int x=b.x0()+12;x<b.x1()-4;x+=8) for(int z:new int[]{midZ-7,midZ+8}) {
                    box(Phase.DETAIL,id+"/rack-post/"+x+"/"+z,x,y+1,z,1,3,2,Material.FRAME);
                    box(Phase.DETAIL,id+"/rack-shelf/"+x+"/"+z,x,y+3,z,3,1,2,Material.INDUSTRIAL_CLADDING);
                }
            }
            if(p.purpose()==Purpose.UTILITY_PLANT) {
                if(f==0) for(int x:new int[]{b.x0()+12,b.x1()-6}) {
                    box(Phase.DETAIL,id+"/vessel/"+x,x,y+1,b.z0()+4,3,h-1,3,Material.FRAME);
                    box(Phase.DETAIL,id+"/vessel-gauge/"+x,x+1,y+3,b.z0()+3,1,2,1,Material.INDUSTRIAL_GLAZING);
                } else box(Phase.DETAIL,id+"/control-desk",b.x1()-7,y+1,b.z0()+4,4,1,2,Material.SIGNAGE_CYAN);
            }
            if(p.purpose()==Purpose.EXCHANGE_HALL) {
                for(int x=b.x0()+12;x<b.x1()-5;x+=8) {
                    box(Phase.DETAIL,id+"/stall/"+x,x,y+1,b.z1()-6,4,1,2,Material.PALE_INFILL);
                    box(Phase.DETAIL,id+"/stall-column/"+x,x,y+2,b.z1()-6,1,3,1,Material.FRAME);
                    box(Phase.DETAIL,id+"/stall-end/"+x,x+3,y+1,b.z1()-5,1,3,1,Material.FRAME);
                    box(Phase.DETAIL,id+"/stall-canopy/"+x,x,y+4,b.z1()-6,4,1,2,Material.INDUSTRIAL_CLADDING);
                }
            }
            if(p.purpose()==Purpose.OBSERVATION_GALLERY) {
                for(int x=b.x0()+2;x<b.x1()-2;x++) if(Math.floorMod(x-b.x0(),8)!=0)
                    box(Phase.DETAIL,id+"/panorama/"+x,x,y+2,b.z1()-1,1,Math.min(4,h-1),1,Material.GLASS);
                box(Phase.DETAIL,id+"/survey-desk",b.x1()-7,y+1,b.z1()-5,3,1,1,Material.CRAFTING_TABLE);
            }
            // Adjacent floor loads reach the strip; thin decorative cladding crushes here.
            if(p.purpose()==Purpose.SERVICE_TOWER) box(Phase.DETAIL,id+"/instrument-strip",b.x1()-4,y+1,b.z0()+3,1,3,3,Material.FRAME);
            if(p.purpose()==Purpose.FACTORY_HALL) for(int x=b.x0()+12;x<b.x1()-6;x+=8) {
                box(Phase.DETAIL,id+"/assembly-plinth/"+x,x,y+1,b.z1()-6,3,1,3,Material.FRAME);
                box(Phase.DETAIL,id+"/static-assembly/"+x,x+1,y+2,b.z1()-5,1,2,1,Material.INDUSTRIAL_CLADDING);
            }
            if(p.purpose()==Purpose.MAINTENANCE_DEPOT) box(Phase.DETAIL,id+"/parts-wall",b.x1()-5,y+1,b.z1()-6,2,3,2,Material.BOOKSHELF);
            if(p.purpose()==Purpose.PUBLIC_CONCOURSE&&f>0) box(Phase.DETAIL,id+"/meeting-desk",b.x1()-7,y+1,b.z0()+4,3,1,2,Material.CRAFTING_TABLE);
        }
        void facade(Parcel p,ArchitecturalProgram program) {
            Box b=p.bounds();String id=p.id()+"/facade";
            Material finish=p.purpose()==Purpose.HOUSING||p.purpose()==Purpose.CIVIC_HALL?Material.PALE_INFILL:Material.INDUSTRIAL_CLADDING;
            for(int f=0;f<p.floors();f++) {
                int y=b.y0()+f*p.floorHeight();
                for(int x=b.x0();x<b.x1();x+=program.facadeBay()) for(int z:new int[]{b.z0()-1,b.z1()})
                    // Leave clearance at the load grid and keep trim off the breached bay.
                    if(!(p.damaged() && z==b.z0()-1 && x>=b.x1()-11))
                        box(Phase.DETAIL,id+"/fin/"+f+"/"+x+"/"+z,x,y+1,z,1,p.floorHeight()-2,1,finish);
                // Attached, backed patches: core and required routes never turn into decay holes.
                if(Math.floorMod(p.id().hashCode()+f,5)==0) {
                    Material age=p.damaged()?Material.RUSTED_TRIM:Math.floorMod(p.id().hashCode(),2)==0?Material.MOSSY_INFILL:Material.CRACKED_INFILL;
                    box(Phase.DETAIL,id+"/age/"+f,b.x0()+6,y+2,b.z0()-1,2,2,1,age);
                }
            }
        }
        void roof(Parcel p,ArchitecturalProgram program) {
            Box b=p.bounds();String id=p.id()+"/roof/"+program.roof().name().toLowerCase(Locale.ROOT);
            int x=b.x0(),z=b.z0(),y=b.y1(),w=b.x1()-x,d=b.z1()-z,h=program.crownHeight();
            switch(program.roof()) {
                case TERRACED -> {
                    for(int side:new int[]{0,1}) box(Phase.DETAIL,id+"/terrace/"+side,x+3,y,z+3+side*(d-8),w-6,2,2,Material.PALE_INFILL);
                    box(Phase.DETAIL,id+"/vent",x+w/2-1,y,z+d/2-1,3,3,3,Material.INDUSTRIAL_CLADDING);
                }
                case SAWTOOTH -> {
                    for(int bx=x+3;bx<x+w-4;bx+=6) {
                        for(int rise=0;rise<4;rise++) box(Phase.DETAIL,id+"/tooth/"+bx+"/"+rise,bx+rise,y,z+3,1,rise+1,d-6,Material.INDUSTRIAL_CLADDING);
                        box(Phase.DETAIL,id+"/tooth-glazing/"+bx,bx+3,y+1,z+3,1,2,d-6,Material.INDUSTRIAL_GLAZING);
                    }
                }
                case MONITOR,STATION_LANTERN,ATRIUM_LANTERN -> {
                    box(Phase.DETAIL,id+"/monitor",x+6,y,z+5,w-12,h,d-10,Material.FRAME);
                    box(Phase.DETAIL,id+"/monitor-void",x+7,y+1,z+6,w-14,h-2,d-12,Material.AIR);
                    box(Phase.DETAIL,id+"/monitor-front",x+7,y+1,z+5,w-14,h-2,1,Material.INDUSTRIAL_GLAZING);
                    // Retain a continuous header above the back glazing.
                    box(Phase.DETAIL,id+"/monitor-back",x+7,y+1,z+d-6,w-14,h-3,1,Material.INDUSTRIAL_GLAZING);
                }
                case LOADING_SHED -> {
                    box(Phase.DETAIL,id+"/shed",x+3,y,z+3,w-6,1,d-6,Material.INDUSTRIAL_CLADDING);
                    for(int bx=x+4;bx<x+w-4;bx+=8) box(Phase.DETAIL,id+"/ridge/"+bx,bx,y+1,z+3,2,2,d-6,Material.FRAME);
                }
                case TWIN_FLUES -> {
                    for(int bx:new int[]{x+4,x+w-7}) {
                        box(Phase.DETAIL,id+"/flue/"+bx,bx,y,z+4,3,h,3,Material.FRAME);
                        box(Phase.DETAIL,id+"/rust-band/"+bx,bx,y+h-3,z+3,3,2,1,Material.RUSTED_TRIM);
                    }
                }
                case SERVICE_CANOPY -> {
                    box(Phase.DETAIL,id+"/canopy",x+2,y,z+2,w-4,1,d/2,Material.INDUSTRIAL_CLADDING);
                    box(Phase.DETAIL,id+"/vent",x+w-6,y,z+d-6,3,3,3,Material.FRAME);
                }
                case ARCADE -> {
                    for(int bx=x+3;bx<x+w-5;bx+=6) box(Phase.DETAIL,id+"/arch/"+bx,bx,y,z+3,3,h-1,d-6,Material.PALE_INFILL);
                    for(int bx=x+4;bx<x+w-5;bx+=6) box(Phase.DETAIL,id+"/arch-infill/"+bx,bx,y+1,z+3,1,h-2,d-6,Material.INDUSTRIAL_GLAZING);
                }
                case CLOCK_CROWN -> {
                    int cx=x+w/2-3,cz=z+d/2-3;
                    box(Phase.DETAIL,id+"/clock-core",cx,y,cz,7,h,7,Material.FRAME);
                    box(Phase.DETAIL,id+"/clock-void",cx+1,y+1,cz+1,5,h-2,5,Material.AIR);
                    box(Phase.DETAIL,id+"/clock-face",cx+1,y+h-5,cz-1,5,5,1,Material.PALE_INFILL);
                    box(Phase.DETAIL,id+"/clock-hand-a",cx+3,y+h-4,cz-2,1,3,1,Material.SIGNAGE_CYAN);
                    box(Phase.DETAIL,id+"/clock-hand-b",cx+3,y+h-3,cz-2,2,1,1,Material.SIGNAGE_CYAN);
                }
                case PANORAMIC -> {
                    box(Phase.DETAIL,id+"/roof-light",x+3,y,z+3,w-6,2,d-6,Material.GLASS);
                    for(int bx=x+3;bx<x+w-3;bx+=8) box(Phase.DETAIL,id+"/rib/"+bx,bx,y,z+4,1,3,d-8,Material.FRAME);
                }
                case LOUVRED_TOWER -> {
                    box(Phase.DETAIL,id+"/cap",x+4,y,z+4,w-8,h,d-8,Material.FRAME);
                    box(Phase.DETAIL,id+"/cap-void",x+5,y+1,z+5,w-10,h-2,d-10,Material.AIR);
                    for(int yy=1;yy<h;yy+=2) box(Phase.DETAIL,id+"/louvre/"+yy,x+5,y+yy,z+3,w-10,1,1,Material.INDUSTRIAL_GLAZING);
                }
            }
        }
        void quarantine(Parcel p,Set<Integer> px,Set<Integer> pz) {
            Box b=p.bounds();String id=p.id()+"/quarantine";int y=b.y0(),x0=b.x1()-11,x1=b.x1()-1,z0=b.z0()+1,z1=b.z0()+9,h=p.floorHeight()-1;
            box(Phase.DETAIL,id+"/inner-bulkhead",x0,y+1,z0,1,h,z1-z0+1,Material.GLASS);
            box(Phase.DETAIL,id+"/view-bulkhead",x0,y+1,z1,x1-x0,h,1,Material.GLASS);
            for(int x=x0+1;x<x1;x++) for(int z=z0;z<z1;z++) if(!(px.contains(x)&&pz.contains(z)))
                box(Phase.DETAIL,id+"/water/"+x+"/"+z,x,y+1,z,1,h,1,Material.SEA_WATER);
            box(Phase.DETAIL,id+"/external-breach",b.x1()-5,y+2,b.z0(),2,2,1,Material.SEA_WATER);
            sign(id+"/warning",x0-1,y+2,z1-1,Material.SIGN_WEST,"FLOODED BAY","BULKHEAD CLOSED","USE PUBLIC AISLE","DO NOT BREACH");
        }
        void publicAtrium(District district) {
            Point c=district.center();String id=district.id()+"/public-atrium";int x=c.x(),y=c.y(),z=c.z();
            Box b=new Box(x-18,y,z-28,x+19,y+17,z+29);
            box(Phase.SHELL,id+"/shell",b,Material.WALL);
            Box air=new Box(x-17,y+1,z-27,x+18,y+16,z+28);box(Phase.OPENING,id+"/air",air,Material.AIR);
            for(int px:new int[]{x-18,x-10,x+10,x+18}) for(int pz:new int[]{z-28,z-20,z+20,z+28}) {
                column(id+"/foundation/"+px+"/"+pz,px,y,pz);
                box(Phase.INTERIOR,id+"/post/"+px+"/"+pz,px,y+1,pz,1,15,1,Material.FRAME);
            }
            // Transfer the stacked route loads through the hall outside the five-wide crossing.
            for(int dx:new int[]{-10,-3,3,10}) for(int dz=-27;dz<=27;dz+=4) {
                if(Math.abs(dz)<=2 || (dx==10 && dz==-15)) continue;
                int px=x+dx,pz=z+dz;
                // The outer rows terminate against the existing x-axis underpin girders.
                column(id+"/roof-bearing/foot/"+px+"/"+pz,px,Math.abs(dx)==10?y-1:y,pz);
                box(Phase.INTERIOR,id+"/roof-bearing/post/"+px+"/"+pz,px,y+1,pz,1,15,1,Material.FRAME);
            }
            for(int pz:new int[]{z-28,z+28}) for(int px=x-15;px<=x+15;px++) if(px!=x-10&&px!=x+10) {
                int bottom=Math.abs(px-x)<=2?y+6:y+3;
                box(Phase.DETAIL,id+"/panorama/"+px+"/"+pz,px,bottom,pz,1,y+11-bottom,1,Material.GLASS);
            }
            // A continuous raised side gallery, with an authored half-step stair and landing.
            for(int px:new int[]{x-16,x+13}) box(Phase.INTERIOR,id+"/gallery/"+px,px,y+8,z-26,4,1,53,Material.FRAME);
            for(int pz:new int[]{z-26,z+23}) box(Phase.INTERIOR,id+"/gallery-link/"+pz,x-16,y+8,pz,33,1,4,Material.FRAME);
            for(int step=0;step<8;step++) box(Phase.INTERIOR,id+"/gallery-step/"+step,x-15+step,y+1+step,z+17,1,1,3,Material.STEP_EAST);
            box(Phase.INTERIOR,id+"/gallery-landing",x-7,y+8,z+17,2,1,10,Material.FRAME);
            // Portal cuts are explicit and do not rely on placement order at a route intersection.
            for(int px:new int[]{x-18,x+18}) box(Phase.OPENING,id+"/portal-x/"+px,px,y+1,z-2,1,5,5,Material.AIR);
            for(int pz:new int[]{z-28,z+28}) box(Phase.OPENING,id+"/portal-z/"+pz,x-2,y+1,pz,5,5,1,Material.AIR);
            box(Phase.DETAIL,id+"/floor-mark",x-1,y,z-25,3,1,51,Material.SIGNAGE_CYAN);
            // Human-scale light, not a gamma/night-vision crutch. Steel below the
            // floor carries the plate independently of the inset luminous tiles.
            for(int px:new int[]{x-12,x-4,x+4,x+12}) box(Phase.STRUCTURE,id+"/underfloor-x/"+px,px,y-1,z-26,1,1,53,Material.FRAME);
            for(int pz:new int[]{z-20,z-12,z-4,z+4,z+12,z+20}) box(Phase.STRUCTURE,id+"/underfloor-z/"+pz,x-16,y-1,pz,33,1,1,Material.FRAME);
            for(int px:new int[]{x-12,x-4,x+4,x+12}) for(int pz:new int[]{z-20,z-12,z-4,z+4,z+12,z+20}) {
                column(id+"/light-grid-foot/"+px+"/"+pz,px,y,pz);
                box(Phase.DETAIL,id+"/floor-light/"+px+"/"+pz,px,y,pz,1,1,1,Material.LIGHT);
            }
            for(int px:new int[]{x-14,x+14}) for(int pz:new int[]{z-22,z+22}) box(Phase.DETAIL,id+"/lamp/"+px+"/"+pz,px,y+14,pz,1,1,1,Material.LIGHT);
            Material identity=switch(district.kind()) {case CIVIC,RESIDENTIAL->Material.PALE_INFILL;case MANUFACTURING,UTILITIES->Material.INDUSTRIAL_CLADDING;case EXCHANGE->Material.AGED_INFILL;case EXTERIOR_WORKS->Material.RUSTED_TRIM;};
            box(Phase.DETAIL,id+"/district-installation",x+8,y+1,z-18,3,4,3,identity);
            box(Phase.DETAIL,id+"/district-installation-back",x+8,y+1,z-15,3,4,1,Material.FRAME);
            sign(id+"/district-sign",x-17,y+2,z+4,Material.SIGN_EAST,district.kind().name().replace('_',' '),"PUBLIC ATRIUM","TRANSIT: SPINES","DEPTH "+(SEA-y)+"m");
            rooms.add(new PublicRoom(id+"/arrival",id,new Point(x-12,y+1,z),"arrival vestibule"));
            rooms.add(new PublicRoom(id+"/public-hall",id,new Point(x+5,y+1,z-12),"district assembly and discovery"));
            rooms.add(new PublicRoom(id+"/upper-gallery",id,new Point(x-14,y+9,z-20),"ocean-view public gallery"));
            pieces.add(new Piece(id,"district-atrium",new Box(x-19,y,z-28,x+19,y+17,z+29),List.of(new Port(id+"/entrance",new Point(x-19,y,z),Facing.WEST,5,5)),List.of(),List.of(new Box(x-17,y+1,z-2,x+18,y+5,z+3),new Box(x-2,y+1,z-27,x+3,y+5,z+28))));
        }
        void transitHub(Point origin) {
            int x=origin.x(),z=origin.z(),y=-32;String id=layout.id()+"/transit-hub/"+x;
            Box b=new Box(x-25,y,z-17,x+26,y+10,z+4);
            box(Phase.SHELL,id+"/shell",b,Material.INDUSTRIAL_WALL);
            Box air=new Box(x-24,y+1,z-16,x+25,y+9,z+3);box(Phase.OPENING,id+"/air",air,Material.AIR);
            for(int px=x-25;px<=x+25;px+=5) for(int pz:new int[]{z-17,z+3}) {
                column(id+"/foot/"+px+"/"+pz,px,y,pz);
                if(pz<z) box(Phase.INTERIOR,id+"/post/"+px,px,y+1,pz,1,8,1,Material.FRAME);
            }
            for(int px:new int[]{x-25,x+25}) box(Phase.OPENING,id+"/rail-portal/"+px,px,y+1,z-2,1,5,5,Material.AIR);
            // Leave the rail portal clear; tie the platform to the piers above without
            // inserting a weak stripe of concrete into the load path.
            for(int dx:new int[]{-21,-17,-13,-9,-7,-3,3,5,9,11,15,19,23}) for(int dz:new int[]{-11,-3}) {
                int px=x+dx,pz=z+dz;
                column(id+"/bearing/"+px+"/"+pz,px,y,pz);
                box(Phase.INTERIOR,id+"/bearing/"+px+"/"+pz,px,y+1,pz,1,8,1,Material.FRAME);
            }
            for(int dx=-23;dx<=23;dx++) if(dx%2==0 || Math.abs(dx)==1)
                box(Phase.DETAIL,id+"/platform-edge/"+dx,x+dx,y,z-3,1,1,1,Material.SIGNAGE_YELLOW);
            for(int px=x-20;px<=x+20;px+=8) {
                box(Phase.DETAIL,id+"/bench/"+px,px,y+1,z-13,3,1,1,Material.STEP_EAST);
                box(Phase.DETAIL,id+"/lamp/"+px,px,y+8,z-8,1,1,1,Material.LIGHT);
            }
            column(id+"/board-light-foot",x,y,z-15);
            box(Phase.DETAIL,id+"/board-light",x,y,z-15,1,1,1,Material.LIGHT);
            box(Phase.DETAIL,id+"/sign-backing-foot",x-3,y,z-18,7,1,1,Material.FRAME);
            box(Phase.DETAIL,id+"/sign-backing",x-3,y+1,z-18,7,4,1,Material.INDUSTRIAL_WALL);
            sign(id+"/east-sign",x+2,y+2,z-17,Material.SIGN_SOUTH,"EASTBOUND >>>","NEXT CITY "+(layout.regionX()+1),"BOARD AT RAIL","RETURN: SAME");
            sign(id+"/west-sign",x-2,y+2,z-17,Material.SIGN_SOUTH,"<<< WESTBOUND","NEXT CITY "+(layout.regionX()-1),"SPINES TO CITY","LEVELS 0/64/128");
            rooms.add(new PublicRoom(id+"/boarding",id,new Point(x,y+1,z-4),"safe boarding platform"));
            rooms.add(new PublicRoom(id+"/waiting",id,new Point(x+5,y+1,z-9),"station waiting concourse"));
            pieces.add(new Piece(id,"transit-hub",new Box(x-26,b.y0(),z-18,b.x1(),b.y1(),b.z1()),List.of(new Port(id+"/entrance",new Point(x-26,y,z),Facing.WEST,5,5)),List.of(),List.of(new Box(x-24,y+1,z-2,x+25,y+5,z+3))));
        }
        void tower(Point origin) {
            int x=origin.x(),z=origin.z()+8; String id=layout.id()+"/spine/"+x;
            Box bounds=new Box(x-3,-32,z-3,x+38,231,z+8);
            box(Phase.SHELL,id+"/shell",bounds,Material.INDUSTRIAL_WALL);
            Box interior=new Box(x-2,-31,z-2,x+37,230,z+7);
            box(Phase.OPENING,id+"/air",interior,Material.AIR);
            // Switchback flights, all six major entries and intermediate resting landings.
            for(int y=-32;y<=224;y+=32) {
                int flight=(y+32)/32;
                box(Phase.INTERIOR,id+"/landing/"+y,x-2,y,z-2,39,1,9,Material.FRAME);
                int lane=flight%2==0?z-1:z+3;
                if(y<224) for(int s=0;s<32;s++) {
                    int sx=x+(flight%2==0?s:31-s);
                    box(Phase.INTERIOR,id+"/step/"+y+"/"+s,sx,y+s,lane,1,1,3,flight%2==0?Material.STEP_EAST:Material.STEP_WEST);
                }
                if(y>-32) {
                    int incoming=flight-1,inLane=incoming%2==0?z-1:z+3;
                    int edge=x+(incoming%2==0?29:0);
                    box(Phase.INTERIOR,id+"/arrival-aperture/"+y,edge,y,inLane,3,1,3,Material.AIR);
                    box(Phase.INTERIOR,id+"/terminal-step/"+y,x+(incoming%2==0?32:-1),y,inLane,1,1,3,incoming%2==0?Material.STEP_EAST:Material.STEP_WEST);
                }
                if(y==-32||y==0||y==64||y==128) {
                    box(Phase.SHELL,id+"/entry-vestibule/"+y,x-2,y,origin.z()+2,5,7,5,Material.INDUSTRIAL_WALL);
                    box(Phase.OPENING,id+"/entry/"+y,x-1,y+1,origin.z()-2,3,4,9,Material.AIR);
                    box(Phase.INTERIOR,id+"/entry-floor/"+y,x-1,y,origin.z()-2,3,1,9,Material.FRAME);
                }
                box(Phase.DETAIL,id+"/lamp/"+y,x+36,y+5,z+1,1,1,1,Material.LIGHT);
                if(y==-32||y==0||y==64||y==128||y==224)
                    sign(id+"/wayfinding/"+y,x+34,y+2,z+6,Material.SIGN_NORTH,"STAIR SPINE","Y: "+y,"DOWN: TRANSIT","UP: SURFACE");
            }
            for(int px=x-3;px<=x+37;px+=8) for(int pz:new int[]{z-3,z+7}) column(id+"/support/"+px+"/"+pz,px,231,pz);
            // The strip between switchback flights is outside both stair lanes.
            for(int px=x+2;px<=x+34;px+=4) {
                column(id+"/flight-foot/"+px,px,-32,z+2);
                box(Phase.INTERIOR,id+"/flight-post/"+px,px,-32,z+2,1,262,1,Material.FRAME);
            }
            // A real outside destination, not a reachable point behind a sealed roof.
            box(Phase.OPENING,id+"/surface-door",x+37,225,z-1,1,3,3,Material.AIR);
            box(Phase.INTERIOR,id+"/surface-deck",x+37,224,z-3,9,1,11,Material.FRAME);
            column(id+"/deck-middle",x+45,224,z+2);
            for(int pz:new int[]{z-3,z+7}) {
                column(id+"/deck-support/"+pz,x+45,224,pz);
                box(Phase.DETAIL,id+"/deck-rail/"+pz,x+38,225,pz,8,1,1,Material.GLASS);
            }
            box(Phase.DETAIL,id+"/deck-end-rail",x+45,225,z-3,1,1,11,Material.GLASS);
            rooms.add(new PublicRoom(id+"/surface-overlook",id,new Point(x+40,225,z+1),"surface-overlook"));
            pieces.add(new Piece(id,"vertical-circulation",new Box(bounds.x0(),bounds.y0(),bounds.z0(),x+46,bounds.y1(),bounds.z1()),List.of(),List.of(),List.of(interior)));
        }
    }
}
