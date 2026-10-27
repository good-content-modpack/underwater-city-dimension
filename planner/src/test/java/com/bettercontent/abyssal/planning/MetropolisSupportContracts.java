package com.bettercontent.abyssal.planning;

import java.util.*;
import static com.bettercontent.abyssal.planning.CityPlanner.*;

/** Pure geometry/load-path intent only. This never substitutes for native finite physics. */
public final class MetropolisSupportContracts {
    private static long checks,cells,joists,brackets,lamps,piers,pierCells,eligibleCenters,accessCells;
    private static void require(boolean value,String message) { checks++;if(!value)throw new AssertionError(message); }
    private static long key(int x,int z) { return ((long)x<<32)^(z&0xffffffffL); }
    private static boolean added(Placement p) { return p.id().contains("/load-grid/")||p.id().endsWith("/steel-bracket"); }
    private static void index(Map<Long,List<Box>> masks,Box b) {
        for(int z=Math.floorDiv(b.z0(),16);z<=Math.floorDiv(b.z1()-1,16);z++)
            for(int x=Math.floorDiv(b.x0(),16);x<=Math.floorDiv(b.x1()-1,16);x++)
                masks.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(b);
    }
    private static boolean protectedAt(Map<Long,List<Box>> masks,int x,int y,int z) {
        return masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()).stream().anyMatch(b->b.contains(x,y,z));
    }
    private static Material baseline(MetropolisBlueprint b,int x,int y,int z) {
        var ps=b.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements();
        for(int i=ps.size()-1;i>=0;i--) {var p=ps.get(i);if(!added(p)&&p.box().contains(x,y,z))return p.material();}
        return null;
    }
    private static Placement beforePiers(MetropolisBlueprint b,int x,int y,int z) {
        var ps=b.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements();
        for(int i=ps.size()-1;i>=0;i--) {var p=ps.get(i);if(!added(p)&&!p.id().contains("/load-pier/")&&p.box().contains(x,y,z))return p;}
        return null;
    }
    private static boolean structural(Material m) {return m==Material.FRAME||m==Material.WALL||m==Material.INDUSTRIAL_WALL||m==Material.PALE_INFILL;}
    private static boolean fixture(Placement p) {return p.id().contains("/furnish/")||(p.id().contains("/program/")&&!p.id().contains("/suite-wall/"));}
    private static Material beforeMaterial(MetropolisBlueprint b,int x,int y,int z) {var p=beforePiers(b,x,y,z);return p==null?null:p.material();}
    private static boolean axisAllowed(MetropolisBlueprint b,Map<Long,List<Box>> masks,Box bounds,int x,int z) {
        for(int y=-48;y<bounds.y1();y++) {
            if(protectedAt(masks,x,y,z))return false;
            var p=beforePiers(b,x,y,z);
            if(p==null&&y>=bounds.y0())return false;
            if(p!=null&&(fixture(p)||(!structural(p.material())&&!(p.material()==Material.AIR&&p.id().contains("/interior/")))))return false;
        }
        return true;
    }
    private static void checkPiers(MetropolisBlueprint b,Map<Long,List<Box>> mandatory,long seed) {
        Map<Long,List<Box>> masks=new HashMap<>();mandatory.forEach((k,v)->masks.put(k,new ArrayList<>(v)));
        Map<String,MetropolisLayout.Parcel> parcels=new HashMap<>();
        for(var p:b.layout().parcels()) {parcels.put(p.id(),p);var c=p.bounds();int mid=(c.z0()+c.z1()-1)/2;index(masks,new Box(c.x0(),c.y0()+1,mid-2,c.x1(),c.y1()-1,mid+3));}
        for(var p:b.placements()) {
            boolean usable=fixture(p)||switch(p.material()){case CRAFTING_TABLE,BOOKSHELF,SMITHING_TABLE,STONECUTTER,BED_HEAD_NORTH,BED_FOOT_NORTH->true;default->false;};
            var c=p.box();int y=c.y0();if(!usable)continue;
            for(int z=c.z0()-1;z<=c.z1();z++)for(int x=c.x0()-1;x<=c.x1();x++) {
                boolean beside=(x>=c.x0()&&x<c.x1()&&(z==c.z0()-1||z==c.z1()))||(z>=c.z0()&&z<c.z1()&&(x==c.x0()-1||x==c.x1()));
                if(beside&&beforeMaterial(b,x,y,z)==Material.AIR&&beforeMaterial(b,x,y+1,z)==Material.AIR&&structural(beforeMaterial(b,x,y-1,z))) {
                    index(masks,new Box(x,y,z,x+1,y+2,z+1));accessCells+=2;
                    require(b.materialAt(x,y,z).orElse(null)==Material.AIR&&b.materialAt(x,y+1,z).orElse(null)==Material.AIR,"existing furnishing access retained "+p.id());
                }
            }
        }
        long local=0;
        for(var p:b.placements())if(p.id().contains("/load-pier/")) {
            local++;piers++;var c=p.box();var parcel=parcels.get(p.id().substring(0,p.id().indexOf("/load-pier/")));var bounds=parcel.bounds();
            require(c.x1()-c.x0()==1&&c.z1()-c.z0()==1&&c.y0()==-48&&c.y1()==bounds.y1(),"whole grounded axis/no hanging fragments "+p.id());
            require(c.x0()>=bounds.x0()&&c.x1()<=bounds.x1()&&c.z0()>=bounds.z0()&&c.z1()<=bounds.z1(),"clipped inside parcel "+p.id());
            String[] ids=p.id().substring(p.id().indexOf("/load-pier/")+11).split("/");int cx=Integer.parseInt(ids[0]),cz=Integer.parseInt(ids[1]);
            var original=beforePiers(b,cx,bounds.y0()+1,cz);
            require(original!=null&&original.material()==Material.FRAME&&original.id().contains("/column/")&&axisAllowed(b,masks,bounds,cx,cz),"eligible original center gates entire pier "+p.id());
            require(Math.abs(c.x0()-cx)<=1&&Math.abs(c.z0()-cz)<=1,"3x3 maximum section "+p.id());
            require(axisAllowed(b,masks,bounds,c.x0(),c.z0()),"entire axis rejects any mask/fixture conflict "+p.id());
            for(int y=-48;y<bounds.y1();y++) {pierCells++;require(b.materialAt(c.x0(),y,c.z0()).orElse(null)==Material.FRAME,"continuous final steel including slab caps "+p.id());}
            require(beforeMaterial(b,c.x0(),-49,c.z0())==null||structural(beforeMaterial(b,c.x0(),-49,c.z0())),"ground contact at background stone y-49 "+p.id());
        }
        for(var parcel:b.layout().parcels()) {var c=parcel.bounds();Set<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();for(int x=c.x0();x<c.x1();x+=8)xs.add(x);xs.add(c.x1()-1);for(int z=c.z0();z<c.z1();z+=8)zs.add(z);zs.add(c.z1()-1);
            for(int x:xs)for(int z:zs){var old=beforePiers(b,x,c.y0()+1,z);if(old!=null&&old.material()==Material.FRAME&&old.id().contains("/column/")&&axisAllowed(b,masks,c,x,z)){eligibleCenters++;for(int f=0;f<=parcel.floors();f++)require(b.materialAt(x,c.y0()+f*parcel.floorHeight(),z).orElse(null)==Material.FRAME,"eligible old axis caps are steel "+parcel.id());}}
        }
        require(local>0,"continuous load paths actually emitted");
        System.out.println("seed="+seed+" continuous_pier_axes="+local);
    }
    private static void check(long seed) {
        var planner=new MetropolisPlanner(seed);var b=planner.blueprint(0,0);
        Map<Long,List<Box>> masks=new HashMap<>();
        for(var piece:b.pieces()) for(Box c:piece.clearance())index(masks,c);
        for(var p:b.placements())if(p.material()==Material.AIR&&!p.id().contains("/interior/"))index(masks,p.box());
        checkPiers(b,masks,seed);
        Set<String> covered=new HashSet<>();long localCells=0,localJoists=0,localLamps=0;
        for(var p:b.placements()) {
            if(added(p)) {
                require(p.material()==Material.FRAME,"finite iron only "+p.id());
                require(p.box().y1()-p.box().y0()==1&&(p.box().z1()-p.box().z0()==1||p.box().x1()-p.box().x0()==1),"coalesced horizontal run "+p.id());
                if(p.id().contains("/load-grid/")) {joists++;localJoists++;covered.add(p.id().substring(0,p.id().indexOf("/load-grid/"))+p.id().substring(p.id().indexOf("/load-grid/")+11).split("/")[0]);}
                else brackets++;
                Box c=p.box();for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++) {
                    int y=c.y0();cells++;localCells++;
                    require(!protectedAt(masks,x,y,z),"mandatory AIR/clearance "+p.id());
                    Material above=baseline(b,x,y+1,z),prior=baseline(b,x,y,z);
                    require(above==Material.WALL||above==Material.INDUSTRIAL_WALL||above==Material.FRAME,"actual slab above / no absent nave "+p.id());
                    require(prior==null||prior==Material.AIR||prior==Material.WALL||prior==Material.INDUSTRIAL_WALL||prior==Material.FRAME||prior==Material.PALE_INFILL,"protected original material "+p.id()+" "+prior);
                    require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"final winning iron "+p.id());
                }
            }
            if(p.material()==Material.LIGHT&&p.id().contains("/parcel-")&&p.id().contains("/lamp/")) {
                Box c=p.box();if(b.materialAt(c.x0(),c.y0(),c.z0()).orElse(null)!=Material.LIGHT)continue;
                lamps++;localLamps++;
                require(!protectedAt(masks,c.x0(),c.y0(),c.z0()),"lowered light clear "+p.id());
                require(b.materialAt(c.x0(),c.y0()+1,c.z0()).orElse(null)==Material.FRAME,"each actual lamp steel backed "+p.id());
            }
        }
        for(var p:b.layout().parcels()) {
            require(p.floorHeight()>=7,"five clear blocks under ordinary joists");
            for(int f=0;f<=p.floors();f++)require(covered.contains(p.id()+f),"base/floor/main roof coverage "+p.id()+"/"+f);
        }
        if(seed==7182)require(b.materialAt(255,72,314).orElse(null)==Material.FRAME,"first genuine native-red point now backed");
        require(localJoists<localCells,"runs coalesced, not point-per-cell output");
        System.out.println("seed="+seed+" joist_runs="+localJoists+" added_cells="+localCells+" live_backed_lamps="+localLamps);
    }
    public static void main(String[] args) throws java.security.NoSuchAlgorithmException {
        require(new CityPlanner(7182).version()==11,"legacy v11 remains separate");
        // Golden captured from the unchanged pre-repair compiled v11 snapshot.
        String legacy=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(
            new CityPlanner(7182).city(0,0).placements().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        require(legacy.equals("cb7d808a0fdc3c194a338bd1ce2aa2c2c3bb05a055c7fb761054238cdd9c4667"),"legacy v11 placement golden unchanged");
        for(long seed:GenerationSeeds.SHOWCASE)check(seed);
        System.out.println("MetropolisSupportContracts PASS checks="+checks+" cells="+cells+" joist_runs="+joists+" brackets="+brackets+" lamps="+lamps+" pier_axes="+piers+" pier_cells="+pierCells+" eligible_centers="+eligibleCenters+" fixture_access_cells="+accessCells+" native_physics_acceptance=false");
    }
}
