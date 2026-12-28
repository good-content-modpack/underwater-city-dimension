package com.goodcontent.underwatercity.planning;

import java.util.*;

/** Pure bounded planning. No Minecraft objects, random state, caches, or neighbor chunk reads. */
public class CityPlanner {
    public static final int VERSION = 11, REGION = 1024, MIN_Y = -64, MAX_Y = 320, SEA = 192, OCEAN_FLOOR = -48;
    public enum Material { AIR, STONE, FRAME, WALL, GLASS, LIGHT, STEP_EAST, STEP_WEST, RAIL_EAST, RAIL_SOUTH, INDUSTRIAL_WALL, POWER, CRAFTING_TABLE, BOOKSHELF, SMITHING_TABLE, STONECUTTER, BED_HEAD_NORTH, BED_FOOT_NORTH, FOUNDATION_CORE, FRAME_CORE, SHELL_CORE, WALKWAY_CORE, INDUSTRIAL_CLADDING, PALE_INFILL, AGED_INFILL, INDUSTRIAL_GLAZING, RUSTED_TRIM, MOSSY_INFILL, CRACKED_INFILL, SIGNAGE_YELLOW, SIGNAGE_CYAN, SIGN_NORTH, SIGN_SOUTH, SIGN_EAST, SIGN_WEST, SEA_WATER }
    public record Point(int x, int y, int z) {}
    public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        public Box {
            if (x0 >= x1 || y0 >= y1 || z0 >= z1 || y0 < MIN_Y || y1 > MAX_Y)
                throw new IllegalArgumentException("Invalid half-open box");
        }
        public boolean contains(int x, int y, int z) {
            return x >= x0 && x < x1 && y >= y0 && y < y1 && z >= z0 && z < z1;
        }
        public boolean intersectsChunk(int x, int z) {
            return x0 < x + 16 && x1 > x && z0 < z + 16 && z1 > z;
        }
    }
    public record Placement(String id, Box box, Material material) {}
    public record Building(String id, Box envelope, List<Point> entrances, boolean damaged) {
        public Building { entrances = List.copyOf(entrances); }
    }
    public record Connection(String id, Point from, Point to, String kind) {}
    public record City(String id, int regionX, int regionZ, Point center, String identity,
                       List<Placement> placements, List<Building> buildings, List<Connection> connections) {
        public City {
            placements = List.copyOf(placements); buildings = List.copyOf(buildings); connections = List.copyOf(connections);
        }
    }
    public enum ChunkBorder {
        WEST(-1,0), EAST(1,0), NORTH(0,-1), SOUTH(0,1);
        final int dx,dz;
        ChunkBorder(int dx,int dz) { this.dx=dx;this.dz=dz; }
        int x(int t) { return dx == 0 ? t : dx < 0 ? 0 : 15; }
        int z(int t) { return dz == 0 ? t : dz < 0 ? 0 : 15; }
        ChunkBorder opposite() { return switch(this) {case WEST -> EAST;case EAST -> WEST;case NORTH -> SOUTH;case SOUTH -> NORTH;}; }
    }
    public record ChunkPlan(List<Placement> placements) {
        public ChunkPlan { placements = List.copyOf(placements); }
        /** Palette buffer for exactly one chunk; later placements override earlier ones. */
        public byte[] rasterize(int chunkX, int chunkZ) {
            return rasterizeWindow(Math.multiplyExact(chunkX,16),Math.multiplyExact(chunkZ,16),16,16);
        }
        /** Same final palette bytes as a full chunk raster, indexed only by y - MIN_Y. */
        public byte[] rasterizeColumn(int x, int z) {
            return rasterizeWindow(x, z, 1, 1);
        }
        /** Same placement stream and unplanned background, compacted to one horizontal edge. */
        public byte[] rasterizeBorder(int chunkX,int chunkZ,ChunkBorder border) {
            return rasterizeWindow(Math.multiplyExact(chunkX,16)+border.x(0),Math.multiplyExact(chunkZ,16)+border.z(0),
                border.dx == 0 ? 16 : 1,border.dz == 0 ? 16 : 1);
        }
        private byte[] rasterizeWindow(int x0,int z0,int width,int depth) {
            byte[] data = new byte[width * depth * (MAX_Y - MIN_Y)];
            Arrays.fill(data, (byte) -1);
            for (Placement p : placements) {
                Box b = p.box;
                int lowX=Math.max(x0,b.x0),highX=Math.min(x0+width,b.x1);
                int lowZ=Math.max(z0,b.z0),highZ=Math.min(z0+depth,b.z1);
                if(lowX>=highX||lowZ>=highZ)continue;
                for (int y = b.y0; y < b.y1; y++)
                    for (int z = lowZ; z < highZ; z++)
                        for (int x = lowX; x < highX; x++)
                            data[((y-MIN_Y)*depth+z-z0)*width+x-x0] = (byte) p.material.ordinal();
            }
            return data;
        }
    }
    public static int index(int x,int y,int z) { return ((y-MIN_Y)*16+z)*16+x; }
    private final long seed;
    public CityPlanner(long seed) { this.seed = seed; }
    public int version() { return VERSION; }
    private static long tile(int x,int z) { return ((long)x<<32)^(z&0xffffffffL); }
    private long hash(int x,int z,int salt) {
        long v=seed ^ ((long)x*0x9E3779B97F4A7C15L) ^ ((long)z*0xC2B2AE3D27D4EB4FL) ^ salt;
        v=(v^(v>>>30))*0xBF58476D1CE4E5B9L; v=(v^(v>>>27))*0x94D049BB133111EBL;
        return v^(v>>>31);
    }
    public Point center(int rx,int rz) {
        long h=hash(rx,rz,1);
        return new Point(Math.addExact(Math.multiplyExact(rx,REGION),512+(int)Math.floorMod(h,65)-32),
                -32, Math.addExact(Math.multiplyExact(rz,REGION),512+(int)Math.floorMod(hash(0,rz,2),65)-32));
    }
    private static final class Builder {
        final List<Placement> out=new ArrayList<>();
        final List<Placement> circulationClearance=new ArrayList<>();
        final Set<String> circulationPrefixes=new LinkedHashSet<>();
        final String prefix;
        final Material wall;
        Builder(String prefix) { this(prefix,Material.WALL); }
        Builder(String prefix,Material wall) { this.prefix=prefix; this.wall=wall; }
        void box(String name,int x,int y,int z,int dx,int dy,int dz,Material m) {
            out.add(new Placement(prefix+"/"+name,new Box(x,y,z,x+dx,y+dy,z+dz),m));
        }
        void shell(String name,int x,int y,int z,int dx,int dy,int dz) {
            box(name+"/shell",x,y,z,dx,dy,dz,wall);
            box(name+"/air",x+1,y+1,z+1,dx-2,dy-2,dz-2,Material.AIR);
            // Corridor ribs must be on BOTH actual outer walls. A four-cell
            // grid put the far rib inside the air union, which erased it and
            // left a fully sampled upper promenade wall unsupported.
            if(dx==7||dz==7) {
                if(dx>=dz) for(int px=x;px<x+dx;px+=4)
                    for(int pz:new int[]{z,z+dz-1}) box(name+"/post-"+px+"-"+pz,px,y,pz,1,dy,1,Material.FRAME);
                else for(int pz=z;pz<z+dz;pz+=4)
                    for(int px:new int[]{x,x+dx-1}) box(name+"/post-"+px+"-"+pz,px,y,pz,1,dy,1,Material.FRAME);
            } else for(int px=x;px<x+dx;px+=4) for(int pz=z;pz<z+dz;pz+=4)
                if((dx==25&&dz==25)||px==x||pz==z||px>=x+dx-4||pz>=z+dz-4)
                    box(name+"/post-"+px+"-"+pz,px,y,pz,dx==41&&dz==10?3:1,dy,dx==41&&dz==10?3:1,Material.FRAME);
        }
        void finish() {
            List<Placement> lights=out.stream().filter(p->p.material==Material.LIGHT).toList();
            // Union routes may not sever live ribs or upper-band columns.
            // Resolve explicit overwrites as well: circulation shells may not
            // erase earlier ribs, but intentional tower/stair/breach carving
            // remains final. Never blindly restore historical frame boxes.
            Set<Point> candidates=new LinkedHashSet<>();
            for(Placement post:out) if(post.material==Material.FRAME&&(post.id.contains("/post-")||post.id.contains("/column-")))
                for(Placement air:circulationClearance) {
                    Box p=post.box,a=air.box;
                    int x0=Math.max(p.x0,a.x0),y0=Math.max(p.y0,a.y0),z0=Math.max(p.z0,a.z0);
                    int x1=Math.min(p.x1,a.x1),y1=Math.min(p.y1,a.y1),z1=Math.min(p.z1,a.z1);
                    for(int x=x0;x<x1;x++) for(int y=y0;y<y1;y++) for(int z=z0;z<z1;z++) candidates.add(new Point(x,y,z));
                }
            List<Placement> ribs=new ArrayList<>();
            if(!candidates.isEmpty()) {
                Map<Long,List<Placement>> relevant=new HashMap<>();
                for(Point point:candidates) relevant.computeIfAbsent(tile(point.x>>4,point.z>>4),k->new ArrayList<>());
                for(Placement placement:out) {
                    Box b=placement.box;
                    for(int z=b.z0>>4;z<=(b.z1-1)>>4;z++) for(int x=b.x0>>4;x<=(b.x1-1)>>4;x++) {
                        var bucket=relevant.get(tile(x,z));
                        if(bucket!=null) bucket.add(placement);
                    }
                }
                for(Point point:candidates) {
                    var bucket=relevant.get(tile(point.x>>4,point.z>>4));
                    for(int i=bucket.size()-1;i>=0;i--) {
                        Placement finalPlacement=bucket.get(i);
                        if(!finalPlacement.box.contains(point.x,point.y,point.z)) continue;
                        boolean circulationOverwrite=circulationPrefixes.stream().anyMatch(finalPlacement.id::startsWith);
                        if(finalPlacement.material==Material.FRAME||circulationOverwrite) ribs.add(new Placement(prefix+"/route-rib-"+point.x+"-"+point.y+"-"+point.z,
                                new Box(point.x,point.y,point.z,point.x+1,point.y+1,point.z+1),Material.FRAME));
                        break;
                    }
                }
            }
            out.addAll(circulationClearance);
            out.addAll(ribs);
            // Union carving must not erase the authored ceiling fixtures.
            out.addAll(lights);
        }
        void corridor(String name,Point a,Point b) {
            if(a.y!=b.y || (a.x!=b.x && a.z!=b.z)) throw new IllegalArgumentException("Axis-aligned corridor required");
            int x=Math.min(a.x,b.x), z=Math.min(a.z,b.z);
            int dx=Math.abs(a.x-b.x)+1, dz=Math.abs(a.z-b.z)+1;
            if(dx==1 && dz==1) { x-=3; z-=3; dx=7; dz=7; }
            else if(dx==1) { x-=3; dx=7; } else { z-=3; dz=7; }
            circulationPrefixes.add(prefix+"/"+name+"/");
            shell(name,x,a.y,z,dx,6,dz);
            // Union corridor interiors after composing shells: intersecting routes must not wall each other off.
            circulationClearance.add(new Placement(prefix+"/"+name+"/clearance",
                    new Box(x+1,a.y+1,z+1,x+dx-1,a.y+5,z+dz-1),Material.AIR));
            // Open only endpoints; connected shells share the same dry interior.
            if(a.x!=b.x) {
                box(name+"/open-a",x,a.y+1,z+1,1,3,dz-2,Material.AIR);
                box(name+"/open-b",x+dx-1,a.y+1,z+1,1,3,dz-2,Material.AIR);
            } else {
                box(name+"/open-a",x+1,a.y+1,z,dx-2,3,1,Material.AIR);
                box(name+"/open-b",x+1,a.y+1,z+dz-1,dx-2,3,1,Material.AIR);
            }
            circulationClearance.addAll(out.subList(out.size()-2,out.size()));
            List<Point> footings=new ArrayList<>();
            if(dx>=dz) for(int px=x;px<x+dx;px+=4)
                for(int pz:new int[]{z,z+dz-1}) footings.add(new Point(px,a.y,pz));
            else for(int pz=z;pz<z+dz;pz+=4)
                for(int px:new int[]{x,x+dx-1}) footings.add(new Point(px,a.y,pz));
            for(Point footing:footings) {
                int px=footing.x,pz=footing.z;
                // Keep the wider foundation within the shell footprint.
                int fx=Math.min(px,x+dx-2),fz=Math.min(pz,z+dz-2);
                box(name+"/foundation-"+px+"-"+pz,fx,-48,fz,2,Math.min(48,a.y+48),2,Material.FRAME);
                if(a.y>0) box(name+"/column-"+px+"-"+pz,px,0,pz,1,a.y,1,Material.FRAME);
            }
            // Twelve-cell spacing keeps long inhabited routes readable without
            // changing ambient gamma or adding new aesthetic blocks.
            if(dx>=dz) for(int px=x+1;px<x+dx-1;px+=12)
                box(name+"/lamp-"+px,px,a.y+4,z+dz/2,1,1,1,Material.LIGHT);
            else for(int pz=z+1;pz<z+dz-1;pz+=12)
                box(name+"/lamp-"+pz,x+dx/2,a.y+4,pz,1,1,1,Material.LIGHT);
        }
    }
    public City city(int rx,int rz) {
        Point c=center(rx,rz); String id="city:"+VERSION+":"+rx+":"+rz;
        boolean industrial=((rx+rz+(hash(0,0,9)&1))&1)==0;
        Builder b=new Builder(id,industrial?Material.INDUSTRIAL_WALL:Material.WALL);
        List<Building> buildings=new ArrayList<>(); List<Connection> links=new ArrayList<>();
        for(int band=0;band<3;band++) {
            int y=band*64;
            b.corridor("street-x-"+band,new Point(c.x-80,y,c.z),new Point(c.x+80,y,c.z));
            b.corridor("street-z-"+band,new Point(c.x,y,c.z-80),new Point(c.x,y,c.z+80));
            links.add(new Connection(id+"/band-"+band,new Point(c.x-80,y+1,c.z),new Point(c.x+80,y+1,c.z),"promenade"));
            for(int n=0;n<4;n++) {
                int sx=(n%2==0?-1:1), sz=(n<2?-1:1);
                int x=c.x+sx*56-12,z=c.z+sz*56-12;
                int floors=2+(int)Math.floorMod(hash(rx,rz,100+band*4+n),2);
                String name="building-"+band+"-"+n;
                for(int f=0;f<floors;f++) {
                    int fy=y+f*6;
                    b.shell(name+"/floor-"+f,x,fy,z,25,7,25);
                    // Framed windows and room partitions; door apertures remain navigable.
                    b.box(name+"/window-"+f,x+5,fy+2,z,3,2,1,Material.GLASS);
                    // Residential paired dormitory rooms versus an open
                    // industrial workshop with transverse upper offices.
                    // All infill/doorways fit between supporting bay ribs.
                    if(!industrial) {
                        for(int pz=1;pz<24;pz++) if(pz%4!=0)
                            b.box(name+"/partition-"+f+"-"+pz,x+12,fy+1,z+pz,1,5,1,Material.WALL);
                        b.box(name+"/door-"+f,x+12,fy+1,z+9,1,3,3,Material.AIR);
                        for(int bx:new int[]{2,22}) {
                            b.box(name+"/bed-head-"+f+"-"+bx,x+bx,fy+1,z+2,1,1,1,Material.BED_HEAD_NORTH);
                            b.box(name+"/bed-foot-"+f+"-"+bx,x+bx,fy+1,z+3,1,1,1,Material.BED_FOOT_NORTH);
                        }
                        b.box(name+"/domestic-table-"+f,x+2,fy+1,z+22,1,1,1,Material.CRAFTING_TABLE);
                    } else {
                        if(f>0) {
                            for(int px=1;px<24;px++) if(px%4!=0)
                                b.box(name+"/office-partition-"+f+"-"+px,x+px,fy+1,z+12,1,5,1,Material.INDUSTRIAL_WALL);
                            b.box(name+"/office-door-"+f,x+9,fy+1,z+12,3,3,1,Material.AIR);
                        }
                        b.box(name+"/smithing-bench-"+f,x+2,fy+1,z+2,1,1,1,Material.SMITHING_TABLE);
                        b.box(name+"/cutting-bench-"+f,x+22,fy+1,z+2,1,1,1,Material.STONECUTTER);
                    }
                    b.box(name+"/shelf-"+f,x+22,fy+1,z+22,1,1,1,Material.BOOKSHELF);
                    for(int lx:new int[]{6,18}) for(int lz:new int[]{6,22})
                        b.box(name+"/light-"+f+"-"+lx+"-"+lz,x+lx,fy+5,z+lz,1,1,1,Material.LIGHT);
                    for(int lx:new int[]{2,22}) for(int lz:new int[]{2,22})
                        b.box(name+"/furnishing-light-"+f+"-"+lx+"-"+lz,x+lx,fy+5,z+lz,1,1,1,Material.LIGHT);
                }
                // Straight internal stairs climb six blocks to each successive floor.
                for(int f=0;f<floors-1;f++) {
                    b.box(name+"/stairwell-"+f,x+2,y+f*6+1,z+16,8,12,3,Material.AIR);
                    for(int step=0;step<6;step++) b.box(name+"/step-"+f+"-"+step,x+3+step,y+f*6+1+step,z+16,1,1,3,Material.STEP_EAST);
                    // The clearance extends one cell past the top stair. Bridge
                    // it with a supported landing, not a walk-through-air gap.
                    b.box(name+"/internal-landing-"+f,x+9,y+(f+1)*6,z+16,1,1,3,Material.FRAME);
                }
                for(int px=x;px<=x+24;px+=4) for(int pz=z;pz<=z+24;pz+=4)
                    {
                        b.box(name+"/foundation-"+px+"-"+pz,px,-48,pz,2,48,2,Material.FRAME);
                        if(y>0) b.box(name+"/column-"+px+"-"+pz,px,0,pz,1,y,1,Material.FRAME);
                    }
                // Offset the entrance into a real bay, not through the x+12
                // load-bearing rib. The three-cell aperture fits between ribs.
                Point door=new Point(c.x+sx*56+2,y,c.z+sz*56);
                b.corridor(name+"/access",new Point(door.x,y,c.z),door);
                // Restore ground-floor doorway after access materialisation.
                int nearZ=sz<0?z+24:z;
                b.box(name+"/entrance",door.x-1,y+1,nearZ,3,3,1,Material.AIR);
                // The access shell traverses the ground floor: connect BOTH
                // occupied rooms through side doors between supporting ribs.
                b.box(name+"/room-access",x+11,y+1,z+9,7,3,3,Material.AIR);
                boolean damaged=band==1&&n==3;
                if(damaged) b.box(name+"/breach",x+20,y+2,z+24,3,3,1,Material.AIR);
                buildings.add(new Building(id+"/"+name,new Box(x,y,z,x+25,y+floors*6+1,z+25),
                        List.of(new Point(door.x,y+1,nearZ)),damaged));
            }
        }
        // A vertical circulation spine is useful at every depth, not a decorative shaft.
        b.shell("tower",c.x-4,-33,c.z+4,41,260,10);
        for(int px=c.x-4;px<=c.x+36;px+=4)
            for(int pz:new int[]{c.z+4,c.z+13}) b.box("tower-foundation-"+px+"-"+pz,px,-48,pz,3,15,3,Material.FRAME);
        for(int i=0;i<256;i++) {
            int flight=i/32,s=i%32,y=-32+i;
            int x=c.x+2+(flight%2==0?s:31-s);
            b.box("tower-step-"+i,x,y,c.z+(flight%2==0?6:10),1,1,3,flight%2==0?Material.STEP_EAST:Material.STEP_WEST);
        }
        // Landings connect both ends of each staircase flight and each occupied band.
        for(int y=-32;y<=224;y+=32) {
            b.box("landing-"+y,c.x-3,y,c.z+5,39,1,8,Material.FRAME);
            if(y>-32) {
                int incoming=(y+32)/32-1;
                b.box("landing-stair-aperture-"+y,c.x+(incoming%2==0?31:2),y,c.z+(incoming%2==0?6:10),3,1,3,Material.AIR);
                // Complete the final rise with a real half-step, not a full
                // one-block landing lip requiring a jump every flight.
                b.box("landing-terminal-step-"+y,c.x+(incoming%2==0?34:1),y,c.z+(incoming%2==0?6:10),1,1,3,
                        incoming%2==0?Material.STEP_EAST:Material.STEP_WEST);
            }
            b.box("landing-door-"+y,c.x-1,y+1,c.z+4,3,3,1,Material.AIR);
            b.corridor("landing-access-"+y,new Point(c.x,y,c.z),new Point(c.x,y,c.z+7));
            links.add(new Connection(id+"/landing-"+y,new Point(c.x,y+1,c.z),new Point(c.x+2,y+1,c.z+7),"stairs"));
        }
        b.box("surface-hatch",c.x,225,c.z+7,6,2,6,Material.AIR);
        b.corridor("station",new Point(c.x-24,-32,c.z),new Point(c.x+24,-32,c.z));
        b.finish();
        return new City(id,rx,rz,c,industrial?"industrial-civic":"residential",b.out,buildings,links);
    }
    /** Only east-owned intercity edges have authored backing, headroom and usable rails. */
    public List<Placement> transport(int rx,int rz,boolean east) {
        if(!east) throw new IllegalArgumentException("Only east intercity transit is supported");
        Point a=center(rx,rz),b=center(rx+1,rz);
        Builder out=new Builder("edge:"+rx+":"+rz+":east");
        out.corridor("leg-x",a,b);
        for(int x=Math.min(a.x,b.x);x<=Math.max(a.x,b.x);x++) {
            out.box("rail-power-"+x,x,-32,a.z,1,1,1,Material.POWER);
            out.box("rail-x-"+x,x,-31,a.z,1,1,1,Material.RAIL_EAST);
        }
        out.finish();
        // Rails are placed after the corridor interior is carved.
        List<Placement> rails=out.out.stream().filter(p->p.material==Material.RAIL_EAST||p.material==Material.RAIL_SOUTH).toList();
        out.out.addAll(rails);
        return List.copyOf(out.out);
    }
    /** Same shell/corridor vocabulary exposed as small authored native test fixtures. */
    public List<Placement> structuralModule(String kind) {
        Builder b=new Builder("module:"+kind);
        if(kind.equals("bridge")) b.corridor("bridge",new Point(0,0,0),new Point(32,0,0));
        else {
            int width=kind.equals("tower")?41:25;
            int height=switch(kind) { case "room" -> 7; case "stack", "elevated" -> 19; case "tower" -> 260; default -> throw new IllegalArgumentException("Unknown module"); };
            int base=kind.equals("elevated")?128:0;
            b.shell(kind,0,base,0,width,height,kind.equals("tower")?10:25);
            int depth=kind.equals("tower")?10:25;
            for(int x=0;x<width;x+=4) for(int z=0;z<depth;z+=4)
                if(width==25||x==0||z==0||x>=width-4||z>=depth-4)
                    {
                        b.box("foundation-"+x+"-"+z,x,-48,z,kind.equals("tower")?3:2,48,kind.equals("tower")?3:2,Material.FRAME);
                        if(base>0) b.box("column-"+x+"-"+z,x,0,z,1,base,1,Material.FRAME);
                    }
            if(kind.equals("stack")||kind.equals("elevated")) for(int y:new int[]{6,12}) b.box("floor-"+y,0,base+y,0,width,1,depth,Material.WALL);
            b.box("window",5,base+2,0,3,2,1,Material.GLASS);
        }
        b.finish();
        return List.copyOf(b.out);
    }
    private static boolean rail(Placement p) { return p.material==Material.RAIL_EAST||p.material==Material.RAIL_SOUTH; }
    static boolean transitOverlayCell(Placement p) { return rail(p)||p.material==Material.POWER; }
    static List<Placement> uniqueTransitWrites(List<Placement> edge) {
        Set<Placement> seen=new HashSet<>();List<Placement> result=new ArrayList<>(edge.size());
        for(int i=edge.size()-1;i>=0;i--) {
            Placement p=edge.get(i);
            if(!transitOverlayCell(p)||seen.add(p)) result.add(p);
        }
        Collections.reverse(result);return result;
    }
    static void appendTransitOverlay(List<Placement> result,List<Placement> track,String headroom) {
        // Each cell is independent; duplicate authoring keeps the final writer and its relative order.
        Map<Box,Placement> last=new LinkedHashMap<>();
        for(Placement p:track) {last.remove(p.box);last.put(p.box,p);}
        result.addAll(last.values());
        for(Placement p:last.values()) if(rail(p)) {
            Box b=p.box;
            result.add(new Placement(p.id+headroom,new Box(b.x0,b.y1,b.z0,b.x1,b.y1+2,b.z1),Material.AIR));
        }
    }
    public ChunkPlan chunk(int chunkX,int chunkZ) {
        int x=Math.multiplyExact(chunkX,16),z=Math.multiplyExact(chunkZ,16);
        int rx=Math.floorDiv(x,REGION),rz=Math.floorDiv(z,REGION);
        List<Placement> edges=new ArrayList<>(),cities=new ArrayList<>();
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int px=rx+dx,pz=rz+dz;
            for(Placement p:uniqueTransitWrites(transport(px,pz,true)))
                if(p.box.intersectsChunk(x,z)) edges.add(p);
            Point c=center(px,pz);
            if(Math.abs((long)c.x-x)<144&&Math.abs((long)c.z-z)<144)
                for(Placement p:city(px,pz).placements) if(p.box.intersectsChunk(x,z)) cities.add(p);
        }
        // City interiors override incoming transit shells; no order-dependent writes.
        List<Placement> rails=edges.stream().filter(CityPlanner::transitOverlayCell).toList();
        edges.addAll(cities);
        // Restore backing, rail and clear headroom after all city writes.
        appendTransitOverlay(edges,rails,"/headroom");
        return new ChunkPlan(edges);
    }
}
