package com.goodcontent.underwatercity.planning;

import java.util.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;

/** Pure geometry/load-path intent only. This never substitutes for native finite physics. */
public final class MetropolisSupportContracts {
    private static long checks,cells,joists,brackets,lamps,piers,pierCells,eligibleCenters,accessCells,secondaryAxes,secondaryCandidates,secondaryRefused;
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
    private static final Map<MetropolisBlueprint,Map<Long,List<Placement>>> preShed=new IdentityHashMap<>();
    private static boolean underpinPlacement(Placement p){return p.id().contains("/public-atrium/atrium-underpin/");}
    private static List<Placement> galleryExpectedSources(MetropolisBlueprint b){List<Placement> out=new ArrayList<>();Set<String> halls=new HashSet<>();for(var p:b.pieces())if(p.purpose().equals("district-atrium"))halls.add(p.id());for(var p:b.placements())if(p.material()==Material.WALL&&p.id().endsWith("/shell")&&halls.contains(p.id().substring(0,p.id().length()-6))){Box c=p.box();out.add(new Placement(p.id().substring(0,p.id().length()-6)+"/air",new Box(c.x0()+1,c.y0()+1,c.z0()+1,c.x1()-1,c.y1()-1,c.z1()-1),Material.AIR));}return out;}
    private static boolean gallerySourcesMatch(MetropolisBlueprint b,List<Placement> sources){return sources.size()==6&&sources.equals(galleryExpectedSources(b));}
    private static boolean galleryColumn(Placement p){return p.id().contains("/public-atrium/gallery-colonnade/column/")&&p.id().matches(".+/public-atrium/gallery-colonnade/column/-?\\d+/-?\\d+");}
    private static List<Placement> preGalleryPlacements(MetropolisBlueprint b){require(gallerySourcesMatch(b,b.galleryAirSources()),"six immutable original AIR sources independently equal actual own SHELL shrink, full fields/order");Map<String,Placement> sources=new HashMap<>();for(var p:b.galleryAirSources())sources.put(p.id(),p);Set<String> done=new HashSet<>();List<Placement> out=new ArrayList<>();for(var p:b.placements()){if(galleryColumn(p)||upperHanger(p))continue;int i=p.id().indexOf("/gallery-air-panel/");String id=i<0?"":p.id().substring(0,i);if(i<0||!sources.containsKey(id)||!p.id().substring(i+19).matches("\\d+"))out.add(p);else if(done.add(id))out.add(sources.get(id));}require(done.size()==6,"restore each original AIR once at its own first panel position");return out;}
    private static List<Placement> preUnderpinPlacements(MetropolisBlueprint b){return preGalleryPlacements(b).stream().filter(p->!underpinPlacement(p)).toList();}
    private static List<Placement> preShedPlacements(MetropolisBlueprint b){Map<String,Placement> sources=new HashMap<>();for(var p:b.shedPanelSources())sources.put(p.id(),p);Set<String> done=new HashSet<>();List<Placement> out=new ArrayList<>();for(var p:preUnderpinPlacements(b)){if(p.id().contains("/shed-bearing/"))continue;int i=p.id().indexOf("/shed-panel/");if(i<0)out.add(p);else{String id=p.id().substring(0,i);if(done.add(id))out.add(sources.get(id));}}return out;}
    private static List<Placement> preShedChunk(MetropolisBlueprint b,int x,int z){var index=preShed.computeIfAbsent(b,v->{Map<Long,List<Placement>> map=new HashMap<>();for(var p:preShedPlacements(b)){Box c=p.box();for(int zz=Math.floorDiv(c.z0(),16);zz<=Math.floorDiv(c.z1()-1,16);zz++)for(int xx=Math.floorDiv(c.x0(),16);xx<=Math.floorDiv(c.x1()-1,16);xx++)map.computeIfAbsent(key(xx,zz),k->new ArrayList<>()).add(p);}return map;});return index.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());}
    private record ActualRoles(List<Placement> roof,List<Placement> colonnade,List<Placement> shed) {}
    private static MetropolisBlueprint actualOwner,originalOwner;
    private static final Map<Long,ActualRoles> actualChunks=new HashMap<>();
    private static ActualRoles actualLast;
    private static long actualLastKey,originalLastKey;
    private static Map<Long,List<Placement>> originalCurrent;
    private static List<Placement> originalLast;
    private static ActualRoles filterActualRoles(List<Placement> actual){return new ActualRoles(actual.stream().filter(p->p.id().contains("/roof-load-post/")).toList(),actual.stream().filter(p->p.id().contains("/monitor-colonnade/")).toList(),actual.stream().filter(p->p.id().contains("/shed-bearing/")).toList());}
    private static ActualRoles actualRoles(MetropolisBlueprint b,int x,int z){
        if(actualOwner!=b){actualChunks.clear();actualLast=null;actualOwner=b;}
        long k=key(Math.floorDiv(x,16),Math.floorDiv(z,16));if(actualLast!=null&&actualLastKey==k)return actualLast;
        ActualRoles result=actualChunks.computeIfAbsent(k,ignored->filterActualRoles(b.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements()));actualLastKey=k;actualLast=result;return result;
    }
    private static boolean actualAt(List<Placement> actual,int x,int y,int z){for(var p:actual)if(p.box().contains(x,y,z))return true;return false;}
    private static boolean shedAt(MetropolisBlueprint b,int x,int y,int z){return actualAt(actualRoles(b,x,z).shed(),x,y,z);}
    private static final Map<MetropolisBlueprint,Map<Long,List<Placement>>> preColonnade=new IdentityHashMap<>();
    private static Map<Long,List<Placement>> preColonnadeIndex(MetropolisBlueprint b) {return preColonnade.computeIfAbsent(b,blueprint->{Map<Long,List<Placement>> map=new HashMap<>();for(var p:preColonnadePlacements(b)){Box c=p.box();for(int z=Math.floorDiv(c.z0(),16);z<=Math.floorDiv(c.z1()-1,16);z++)for(int x=Math.floorDiv(c.x0(),16);x<=Math.floorDiv(c.x1()-1,16);x++)map.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(p);}return map;});}
    private static List<Placement> preColonnadeChunk(MetropolisBlueprint b,int x,int z){return preColonnadeIndex(b).getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());}
    private static List<Placement> preColonnadePlacements(MetropolisBlueprint b){Map<String,Placement> sources=new HashMap<>();for(var p:b.colonnadePanelSources())sources.put(p.id(),p);Set<String> done=new HashSet<>();List<Placement> out=new ArrayList<>();for(var p:preShedPlacements(b)){if(p.id().contains("/monitor-colonnade/"))continue;int i=p.id().indexOf("/colonnade-panel/");if(i<0)out.add(p);else{String id=p.id().substring(0,i);if(done.add(id))out.add(sources.get(id));}}return out;}
    private static boolean colonnadeAt(MetropolisBlueprint b,int x,int y,int z){return actualAt(actualRoles(b,x,z).colonnade(),x,y,z);}
    private static Material baseline(MetropolisBlueprint b,int x,int y,int z) {
        var ps=preColonnadeChunk(b,x,z);
        for(int i=ps.size()-1;i>=0;i--) {var p=ps.get(i);if(!added(p)&&!p.id().contains("/foundation-pile/")&&!p.id().contains("/monitor-stanchion/")&&p.box().contains(x,y,z))return p.material();}
        return null;
    }
    private static final Map<MetropolisBlueprint,Map<Long,List<Placement>>> originals=new IdentityHashMap<>();
    // Frozen old reconstruction retained independently for once-per-seed index proof.
    private static Map<Long,List<Placement>> referenceOriginalIndex(MetropolisBlueprint b) {
        var chunks=originals.computeIfAbsent(b,blueprint->{
            Map<Long,List<Placement>> map=new HashMap<>();Set<String> restored=new HashSet<>();
            for(var placed:preColonnadePlacements(blueprint)) {
                Placement p=placed;
                if(p.id().contains("/roof-load-post/")||p.id().contains("/partition-service-gap/")||p.id().contains("/stair-load-post/")||p.id().endsWith("/stair-stringer")||p.id().contains("/foundation-pile/")||p.id().contains("/monitor-stanchion/"))continue;
                if(p.id().contains("/panel/")) {
                    String id=p.id().substring(0,p.id().indexOf("/panel/"));
                    if(!restored.add(id))continue;
                    p=java.util.stream.Stream.concat(blueprint.roofPanelSources().stream(),blueprint.stairClearanceSources().stream()).filter(v->v.id().equals(id)).findFirst().orElseThrow();
                }
                Box c=p.box();for(int cz=Math.floorDiv(c.z0(),16);cz<=Math.floorDiv(c.z1()-1,16);cz++)for(int cx=Math.floorDiv(c.x0(),16);cx<=Math.floorDiv(c.x1()-1,16);cx++)map.computeIfAbsent(key(cx,cz),k->new ArrayList<>()).add(p);
            }
            return map;
        });
        return chunks;
    }
    private static Map<Long,List<Placement>> buildOriginalIndex(MetropolisBlueprint blueprint) {
            Map<Long,List<Placement>> map=new HashMap<>();Set<String> restored=new HashSet<>();
            for(var placed:preColonnadePlacements(blueprint)) {
                Placement p=placed;
                if(p.id().contains("/roof-load-post/")||p.id().contains("/partition-service-gap/")||p.id().contains("/stair-load-post/")||p.id().endsWith("/stair-stringer")||p.id().contains("/foundation-pile/")||p.id().contains("/monitor-stanchion/"))continue;
                if(p.id().contains("/panel/")) {
                    String id=p.id().substring(0,p.id().indexOf("/panel/"));
                    if(!restored.add(id))continue;
                    p=java.util.stream.Stream.concat(blueprint.roofPanelSources().stream(),blueprint.stairClearanceSources().stream()).filter(v->v.id().equals(id)).findFirst().orElseThrow();
                }
                Box c=p.box();for(int cz=Math.floorDiv(c.z0(),16);cz<=Math.floorDiv(c.z1()-1,16);cz++)for(int cx=Math.floorDiv(c.x0(),16);cx<=Math.floorDiv(c.x1()-1,16);cx++)map.computeIfAbsent(key(cx,cz),k->new ArrayList<>()).add(p);
            }
            return map;
    }
    private static Map<Long,List<Placement>> originalIndex(MetropolisBlueprint b){if(originalOwner!=b){var built=buildOriginalIndex(b);originalCurrent=built;originalOwner=b;originalLast=null;}return originalCurrent;}
    private static List<Placement> originalChunk(MetropolisBlueprint b,int x,int z){var chunks=originalIndex(b);long k=key(Math.floorDiv(x,16),Math.floorDiv(z,16));if(originalLast!=null&&originalLastKey==k)return originalLast;var result=chunks.getOrDefault(k,List.of());originalLastKey=k;originalLast=result;return result;}
    private static void clearQueryIndexes(){actualOwner=null;actualChunks.clear();actualLast=null;originalOwner=null;originalCurrent=null;originalLast=null;originals.clear();}
    private static Placement beforePiers(MetropolisBlueprint b,int x,int y,int z) {
        var ps=originalChunk(b,x,z);
        for(int i=ps.size()-1;i>=0;i--) {var p=ps.get(i);if(!added(p)&&!p.id().contains("/load-pier/")&&!p.id().contains("/crown-bearing/")&&p.box().contains(x,y,z))return p;}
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
        for(var room:b.rooms()) {
            Point s=room.standing();index(masks,new Box(s.x(),s.y(),s.z(),s.x()+1,s.y()+2,s.z()+1));
            // Above-sea unauthored cells use the generator's real AIR background;
            // below-sea missing placements are WATER and must never pass this check.
            require(b.materialAt(s.x(),s.y(),s.z()).orElse(s.y()>=SEA?Material.AIR:Material.SEA_WATER)==Material.AIR
                &&b.materialAt(s.x(),s.y()+1,s.z()).orElse(s.y()+1>=SEA?Material.AIR:Material.SEA_WATER)==Material.AIR,"all public standing bodies remain AIR "+room.pieceId());
        }
        checkShedBearings(b,masks,seed);
        checkMonitorStanchions(b,masks,seed,false);
        checkMonitorStanchions(b,masks,seed,true);
        checkFoundations(b,masks,seed);
        checkStairSupports(b,masks,seed);
        checkRoofPosts(b,masks,seed);
        checkCrowns(b,masks,seed);
        Set<String> primary=new HashSet<>(),secondary=new HashSet<>();
        long local=0,localSecondary=0,localCandidates=0,localRefused=0;
        for(var p:b.placements())if(p.id().contains("/load-pier/")) {
            local++;piers++;var c=p.box();var parcel=parcels.get(p.id().substring(0,p.id().indexOf("/load-pier/")));var bounds=parcel.bounds();
            require(c.x1()-c.x0()==1&&c.z1()-c.z0()==1&&c.y0()==-48&&c.y1()==bounds.y1(),"whole grounded axis/no hanging fragments "+p.id());
            require(c.x0()>=bounds.x0()&&c.x1()<=bounds.x1()&&c.z0()>=bounds.z0()&&c.z1()<=bounds.z1(),"clipped inside parcel "+p.id());
            String[] ids=p.id().substring(p.id().indexOf("/load-pier/")+11).split("/");
            String axis=parcel.id()+"/"+c.x0()+"/"+c.z0();
            if(ids[0].equals("secondary")) {
                int dx=(c.x0()-bounds.x0())%8,dz=(c.z0()-bounds.z0())%8;
                require(ids.length==3&&Integer.parseInt(ids[1])==c.x0()&&Integer.parseInt(ids[2])==c.z0(),"explicit secondary axis identity "+p.id());
                require((dx==4&&dz==0)||(dx==0&&dz==4),"secondary edge midpoint only, never bay center "+p.id());
                require(secondary.add(axis),"unique secondary axis "+p.id());secondaryAxes++;localSecondary++;
            } else {
                int cx=Integer.parseInt(ids[0]),cz=Integer.parseInt(ids[1]);
                var original=beforePiers(b,cx,bounds.y0()+1,cz);
                require(original!=null&&original.material()==Material.FRAME&&original.id().contains("/column/")&&axisAllowed(b,masks,bounds,cx,cz),"eligible original center gates entire pier "+p.id());
                require(Math.abs(c.x0()-cx)<=1&&Math.abs(c.z0()-cz)<=1,"3x3 maximum section "+p.id());
                require(primary.add(axis),"unique primary axis "+p.id());
            }
            require(axisAllowed(b,masks,bounds,c.x0(),c.z0()),"entire axis rejects any mask/fixture conflict "+p.id());
            for(int y=-48;y<bounds.y1();y++) {pierCells++;require(b.materialAt(c.x0(),y,c.z0()).orElse(null)==Material.FRAME,"continuous final steel including slab caps "+p.id());}
            require(beforeMaterial(b,c.x0(),-49,c.z0())==null||structural(beforeMaterial(b,c.x0(),-49,c.z0())),"ground contact at background stone y-49 "+p.id());
        }
        for(var parcel:b.layout().parcels()) {var c=parcel.bounds();Set<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();for(int x=c.x0();x<c.x1();x+=8)xs.add(x);xs.add(c.x1()-1);for(int z=c.z0();z<c.z1();z+=8)zs.add(z);zs.add(c.z1()-1);
            for(int x:xs)for(int z:zs){var old=beforePiers(b,x,c.y0()+1,z);if(old!=null&&old.material()==Material.FRAME&&old.id().contains("/column/")&&axisAllowed(b,masks,c,x,z)){eligibleCenters++;for(int f=0;f<=parcel.floors();f++)require(b.materialAt(x,c.y0()+f*parcel.floorHeight(),z).orElse(null)==Material.FRAME,"eligible old axis caps are steel "+parcel.id());}}
        }
        Set<String> expectedPrimary=new HashSet<>(),expectedSecondary=new HashSet<>();
        for(var parcel:b.layout().parcels()) {
            Box c=parcel.bounds();Set<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();
            for(int x=c.x0();x<c.x1();x+=8)xs.add(x);xs.add(c.x1()-1);
            for(int z=c.z0();z<c.z1();z+=8)zs.add(z);zs.add(c.z1()-1);
            for(int cx:xs)for(int cz:zs) {
                var old=beforePiers(b,cx,c.y0()+1,cz);
                if(old==null||old.material()!=Material.FRAME||!old.id().contains("/column/")||!axisAllowed(b,masks,c,cx,cz))continue;
                for(int z=Math.max(c.z0(),cz-1);z<Math.min(c.z1(),cz+2);z++)
                    for(int x=Math.max(c.x0(),cx-1);x<Math.min(c.x1(),cx+2);x++)
                        if(axisAllowed(b,masks,c,x,z))expectedPrimary.add(parcel.id()+"/"+x+"/"+z);
            }
            // Enumerate every cell independently, not the writer's four-block loop.
            for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++) {
                int dx=Math.floorMod(x-c.x0(),8),dz=Math.floorMod(z-c.z0(),8);
                if(!((dx==4&&dz==0)||(dx==0&&dz==4)))continue;
                secondaryCandidates++;localCandidates++;String axis=parcel.id()+"/"+x+"/"+z;
                if(axisAllowed(b,masks,c,x,z)&&!expectedPrimary.contains(axis))expectedSecondary.add(axis);
                else {secondaryRefused++;localRefused++;require(!secondary.contains(axis),"refused/primary midpoint not emitted as secondary "+axis);}
            }
        }
        require(primary.equals(expectedPrimary),"complete original primary roster retained seed="+seed);
        require(Collections.disjoint(primary,secondary),"no duplicate primary/secondary axes");
        require(secondary.equals(expectedSecondary),"complete eligible secondary roster, no refused axes seed="+seed);
        require(local>0&&localSecondary>0&&localRefused>0,"continuous primary and selective secondary load paths actually emitted");
        if(seed==7182) {
            String parcel=b.layout().parcels().stream().filter(p->p.bounds().contains(264,64,318)).findFirst().orElseThrow().id();
            require(secondary.contains(parcel+"/264/318"),"ordinary eligible midpoint backs failing floor vicinity");
            for(int y=-48;y<b.layout().parcels().stream().filter(p->p.id().equals(parcel)).findFirst().orElseThrow().bounds().y1();y++)
                require(b.materialAt(264,y,318).orElse(null)==Material.FRAME,"264318 entire grounded axis");
        }
        System.out.println("seed="+seed+" continuous_pier_axes="+local+" secondary_axes="+localSecondary+" midpoint_candidates="+localCandidates+" midpoint_refused_or_primary="+localRefused);
    }
    private static boolean roofPostAt(MetropolisBlueprint b,int x,int y,int z) {
        return actualAt(actualRoles(b,x,z).roof(),x,y,z);
    }
    private static void checkRoofPosts(MetropolisBlueprint b,Map<Long,List<Box>> masks,long seed) {
        Map<String,Box> expected=new TreeMap<>(),actual=new TreeMap<>();int refused=0;
        // Independent complete perimeter/interior candidate enumeration against
        // reconstructed original panels, not the writer's subtracted masks.
        for(var parcel:b.layout().parcels())for(var shell:b.placements()) {
            Box body=parcel.bounds(),c=shell.box();String id=shell.id();
            if(shell.material()!=Material.FRAME||c.y0()!=body.y1()||!id.startsWith(parcel.id()+"/roof/")||!(id.endsWith("/monitor")||id.endsWith("/cap")))continue;
            String owner=id.substring(0,id.lastIndexOf('/')+1);
            for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++) {
                boolean gx=Math.floorMod(x-body.x0(),4)==0,gz=Math.floorMod(z-body.z0(),4)==0,ex=x==c.x0()||x==c.x1()-1,ez=z==c.z0()||z==c.z1()-1;
                if(!((gx&&gz)||(ex&&gz)||(ez&&gx)||(ex&&ez)))continue;
                boolean ok=axisAllowed(b,masks,body,x,z);
                for(int y=body.y1();y<c.y1();y++) {
                    // Existing crown axes were already FRAME before this repair;
                    // they stay separate and need no duplicate post.
                    var ps=originalChunk(b,x,z);Placement prior=null;
                    for(int i=ps.size()-1;i>=0;i--)if(!added(ps.get(i))&&ps.get(i).box().contains(x,y,z)){prior=ps.get(i);break;}
                    if(prior==null||!prior.id().startsWith(owner)||!(prior.material()==Material.FRAME||prior.material()==Material.AIR||prior.material()==Material.INDUSTRIAL_GLAZING))ok=false;
                    for(var piece:b.pieces())for(var air:piece.clearance())if(air.contains(x,y,z))ok=false;
                    for(var room:b.rooms())if(room.standing().x()==x&&room.standing().z()==z&&y>=room.standing().y()&&y<room.standing().y()+2)ok=false;
                }
                if(ok)expected.put(parcel.id()+"/roof-load-post/"+x+"/"+z,new Box(x,-48,z,x+1,c.y1(),z+1));else refused++;
            }
        }
        for(var p:b.placements())if(p.id().contains("/roof-load-post/")) {
            require(actual.put(p.id(),p.box())==null,"unique roof post");Box c=p.box();
            require(c.y0()==-48&&c.x1()-c.x0()==1&&c.z1()-c.z0()==1&&p.material()==Material.FRAME,"whole ground roof post");
            for(int y=-48;y<c.y1();y++) {
                require(!protectedAt(masks,c.x0(),y,c.z0()),"no mandatory clearance/access/AIR mask waived by roof post");
                require(b.materialAt(c.x0(),y,c.z0()).orElse(null)==Material.FRAME,"continuous final roof post including all slab/cap cells");
            }
        }
        require(actual.equals(expected)&&!actual.isEmpty()&&refused>0,"complete independently eligible/refused roof post roster seed="+seed);
        long glass=0,glassRemoved=0,air=0,airRemoved=0;
        for(var source:b.roofPanelSources()) {
            Box c=source.box();require(source.id().contains("/roof/")&&(source.material()==Material.AIR||source.material()==Material.INDUSTRIAL_GLAZING),"only owned roof AIR/glass panels split");
            for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++)for(int y=c.y0();y<c.y1();y++) {
                Material old=beforeMaterial(b,x,y,z),now=b.materialAt(x,y,z).orElse(null);boolean post=roofPostAt(b,x,y,z)||colonnadeAt(b,x,y,z);
                if(old==Material.AIR){air++;if(now!=old)airRemoved++;}if(old==Material.INDUSTRIAL_GLAZING){glass++;if(now!=old)glassRemoved++;}
                require(now==old||(post&&now==Material.FRAME),"exact panel delta only accepted ground-post cells");
                for(var panel:b.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements())if(panel.id().startsWith(source.id()+"/panel/")&&panel.box().contains(x,y,z))require(!post&&panel.material()==source.material(),"proper panel subtraction, no old AIR/glass overlapping post");
            }
        }
        require(glassRemoved*100<=glass*25&&airRemoved*100<=air*5,"at least75percent glass/95percent void retained seed="+seed);
        if(seed==7182){require(actual.values().stream().anyMatch(c->c.x0()==360&&c.z0()==317&&c.y1()==85),"actual crushed window becomes whole grounded mullion");require(actual.values().stream().anyMatch(c->c.x0()==356&&c.z0()==317&&c.y1()==85),"neighboring cap has real ground bearing");}
        System.out.println("seed="+seed+" roof_load_posts="+actual.size()+" refused="+refused+" edited_panel_glass_removed="+glassRemoved+"/"+glass+" edited_panel_AIR_removed="+airRemoved+"/"+air);
    }
    private static void checkCrowns(MetropolisBlueprint b,Map<Long,List<Box>> masks,long seed) {
        Map<String,Box> expected=new TreeMap<>(),actual=new TreeMap<>();int rejected=0;
        for(var parcel:b.layout().parcels()) {
            Box bounds=parcel.bounds();
            for(var shell:b.placements()) {
                String id=shell.id();Box c=shell.box();
                if(shell.material()!=Material.FRAME||c.y0()!=bounds.y1()||!id.startsWith(parcel.id()+"/roof/")
                    ||!(id.endsWith("/clock-core")||id.endsWith("/monitor")||id.endsWith("/cap")||id.contains("/flue/")))continue;
                // Independently enumerate the actual perimeter, then select only
                // its corners/midpoints; filled bases above hollow AIR cannot pass.
                for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++) {
                    boolean edge=x==c.x0()||x==c.x1()-1||z==c.z0()||z==c.z1()-1;
                    boolean anchor=(x==c.x0()||x==c.x1()-1||x==(c.x0()+c.x1()-1)/2)
                        &&(z==c.z0()||z==c.z1()-1||z==(c.z0()+c.z1()-1)/2);
                    if(!edge||!anchor)continue;
                    if(beforeMaterial(b,x,bounds.y1(),z)!=Material.FRAME||beforeMaterial(b,x,bounds.y1()+1,z)!=Material.FRAME){rejected++;continue;}
                    int top=bounds.y1()+2;while(top<c.y1()&&beforeMaterial(b,x,top,z)==Material.FRAME)top++;
                    Box full=new Box(bounds.x0(),bounds.y0(),bounds.z0(),bounds.x1(),top,bounds.z1());
                    if(!axisAllowed(b,masks,full,x,z)){rejected++;continue;}
                    expected.put(parcel.id()+"/crown-bearing/"+x+"/"+z,new Box(x,-48,z,x+1,top,z+1));
                }
            }
        }
        long count=0;
        for(var p:b.placements())if(p.id().contains("/crown-bearing/")) {
            Box c=p.box();require(actual.put(p.id(),c)==null,"unique crown axis "+p.id());
            require(p.material()==Material.FRAME&&c.y0()==-48&&c.x1()-c.x0()==1&&c.z1()-c.z0()==1,"single grounded crown bearing "+p.id());
            for(int y=-48;y<c.y1();y++) {
                count++;require(!protectedAt(masks,c.x0(),y,c.z0()),"full-height crown masks including roof AIR "+p.id());
                require(b.materialAt(c.x0(),y,c.z0()).orElse(null)==Material.FRAME,"actual final continuous crown pillar "+p.id());
                var prior=beforePiers(b,c.x0(),y,c.z0());
                require(prior==null||(!fixture(prior)&&(structural(prior.material())||(prior.material()==Material.AIR&&prior.id().contains("/interior/")))),"no crown glazing/water/fixture/void replacement "+p.id());
            }
        }
        // Cover every authored roof style, not only the positive shell roster:
        // panoramic glass, intentional crown AIR, louvres and all other roofs
        // retain their exact winning material outside the accepted axes.
        for(var p:b.placements())if(p.id().contains("/roof/")) {
            Box c=p.box();for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++)for(int y=c.y0();y<c.y1();y++) {
                String parcel=p.id().substring(0,p.id().indexOf("/roof/"));
                Box axis=expected.get(parcel+"/crown-bearing/"+x+"/"+z);
                if((axis==null||!axis.contains(x,y,z))&&!roofPostAt(b,x,y,z)&&!colonnadeAt(b,x,y,z)&&!shedAt(b,x,y,z))require(b.materialAt(x,y,z).orElse(null)==beforeMaterial(b,x,y,z),"all other roof voxels unchanged "+p.id());
            }
        }
        require(actual.equals(expected),"exact eligible crown-wall roster seed="+seed);
        require(!actual.isEmpty()&&rejected>0,"selective crown framing exercised seed="+seed);
        if(seed==7182) {
            require(actual.values().stream().anyMatch(c->c.x0()==272&&c.z0()==321&&c.y1()>88),"first clock hand has actual grounded front-wall terminal");
            require(b.materialAt(272,88,319).orElse(null)==Material.SIGNAGE_CYAN,"clock hand retained");
            require(b.materialAt(272,88,320).orElse(null)==Material.PALE_INFILL&&b.materialAt(272,88,321).orElse(null)==Material.FRAME,"clock hand-face-grounded steel native-material path (not native acceptance)");
        }
        System.out.println("seed="+seed+" crown_axes="+actual.size()+" crown_cells="+count+" crown_rejected="+rejected);
    }
    private static boolean monitorGuard(boolean interior,MetropolisLayout.Parcel parcel,int x,int z,int top,List<Placement> column,List<MetropolisBlueprint.Piece> pieces,List<Box> masks){return interior?MetropolisBlueprint.monitorColonnadeAxisClear(parcel,x,z,top,column,pieces,masks):MetropolisBlueprint.monitorAxisClear(parcel,x,z,top,column,pieces,masks);}
    private static void checkMonitorStanchions(MetropolisBlueprint b,Map<Long,List<Box>> originalMasks,long seed,boolean interior) {
        List<Placement> pre=new ArrayList<>();Set<String> restored=new HashSet<>();Map<String,Placement> sourceById=new HashMap<>();for(var s:b.stanchionPanelSources())sourceById.put(s.id(),s);
        for(var p:preColonnadePlacements(b)){if(interior){pre.add(p);continue;}if(p.id().contains("/monitor-stanchion/"))continue;int split=p.id().indexOf("/stanchion-panel/");if(split>=0){String id=p.id().substring(0,split);if(restored.add(id))pre.add(sourceById.get(id));}else pre.add(p);}
        String role=interior?"/monitor-colonnade/":"/monitor-stanchion/";
        Set<String> expected=new HashSet<>();long candidates=0,refused=0,changed=0,roofVoid=0;
        for(var parcel:b.layout().parcels()) {
            Box c=parcel.bounds();Set<Box> own=new HashSet<>();for(var p:b.stairClearanceSources())if(p.id().startsWith(parcel.id()+"/stair-clearance/"))own.add(p.box());for(var p:pre)if(p.id().startsWith(parcel.id()+"/stair-clearance/")||(interior&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void")))own.add(p.box());for(var p:b.placements())if(p.id().startsWith(parcel.id()+"/stair-clearance/")||(interior&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void")))own.add(p.box());
            Map<Long,List<Box>> guards=new HashMap<>();originalMasks.forEach((k,v)->guards.put(k,v.stream().filter(q->!own.contains(q)).toList()));
            Map<Long,List<Box>> masks=new HashMap<>();guards.forEach((k,v)->masks.put(k,new ArrayList<>(v)));for(var p:pre){if(p.material()==Material.AIR&&!p.id().startsWith(parcel.id()+"/interior/")&&!p.id().startsWith(parcel.id()+"/stair-clearance/")&&!(interior&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void")))index(masks,p.box());if(p.id().startsWith(parcel.id()+"/")&&((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))){var q=p.box();index(masks,new Box(q.x0(),q.y1(),q.z0(),q.x1(),q.y1()+2,q.z1()));}}
            for(var shell:pre)if(shell.id().startsWith(parcel.id()+"/roof/")&&shell.id().endsWith("/monitor")&&shell.material()==Material.FRAME&&shell.box().y0()==c.y1())for(int x=shell.box().x0()+(interior?4:0);x<=shell.box().x1()-1-(interior?1:0);x+=interior?4:shell.box().x1()-1-shell.box().x0())for(int z:new int[]{(c.z0()+c.z1()-1)/2-3,(c.z0()+c.z1()-1)/2+3}) {
                candidates++;checkAxisVicinity(b,x,z);boolean allowed=true;long delta=0;int axisX=x;List<Placement> column=pre.stream().filter(p->p.box().x0()<=axisX+1&&p.box().x1()>axisX-1&&p.box().z0()<=z+1&&p.box().z1()>z-1).toList();
                for(int y=-48;y<shell.box().y1();y++){if(protectedAt(masks,x,y,z))allowed=false;var p=foundationBefore(column,x,y,z);boolean ownVoid=interior&&p!=null&&p.material()==Material.AIR&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void");if(p==null&&y>=c.y0())allowed=false;if(p!=null&&(fixture(p)||(!structural(p.material())&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/")||ownVoid)))))allowed=false;if(y>=c.y1()&&(p==null||!(p.material()==Material.FRAME||ownVoid)))allowed=false;if(p==null||p.material()!=Material.FRAME){delta++;for(var piece:b.pieces())if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))allowed=false;}}
                if(interior)require(monitorReference27(parcel,x,z,shell.box().y1(),column,b.pieces(),masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))==MetropolisBlueprint.monitorColonnadeAxisClear(parcel,x,z,shell.box().y1(),column,b.pieces(),masks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of())),"cached neighbor OR equals pinned old27 predicate on EVERY real candidate, including refusals");
                if(!allowed){refused++;continue;}String id=parcel.id()+role+x+"/"+z;expected.add(id);changed+=delta;var post=b.placements().stream().filter(p->p.id().equals(id)).findFirst().orElseThrow();require(post.box().equals(new Box(x,-48,z,x+1,shell.box().y1(),z+1)),"whole ground-to-actual-monitor-top bearing");for(int y=-48;y<shell.box().y1();y++){require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"final complete bearing, never hanging fragments");var prior=foundationBefore(column,x,y,z);if(y>=c.y1()){if(interior&&prior.material()==Material.AIR)roofVoid++;else require(prior.material()==Material.FRAME,"original roof solids unchanged");}if(interior&&(prior==null||prior.material()!=Material.FRAME))for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){var q=foundationBefore(column,x+dx,y+dy,z+dz);require(q==null||(q.material()!=Material.GLASS&&q.material()!=Material.INDUSTRIAL_GLAZING),"ALL original glazing+26-neighbor states unchanged; no strength collar");}}
            }
        }
        require(b.placements().stream().filter(p->p.id().contains(role)).map(Placement::id).collect(java.util.stream.Collectors.toSet()).equals(expected),"independent complete monitor bearing roster");require(candidates==(interior?(seed==-1?52:56):(seed==-1?36:40))&&refused==(interior?(seed==-1?9:10):0),"honest real-corpus candidates/refusals");if(seed==7182){require(changed==(interior?5132:5168),"known seed monitor grounding delta");if(interior){require(roofVoid==184,"exact owned roof VOID delta");require(b.placements().stream().noneMatch(p->p.id().endsWith("/monitor-colonnade/354/327"))&&b.materialAt(354,72,327).orElse(null)==Material.AIR&&b.materialAt(354,80,321).orElse(null)==Material.FRAME,"actual354327 landing body AIR/whole-axis refusal and newly grounded354321 roof VOID steel");}}
        var parcel=b.layout().parcels().get(0);Box c=parcel.bounds();int x=c.x0(),z=c.z0(),top=c.y1()+2,y=c.y0()+2;Box full=new Box(x,-48,z,x+1,top,z+1),cell=new Box(x,y,z,x+1,y+1,z+1);List<Placement> solid=List.of(new Placement("control/steel",full,Material.FRAME));require(MetropolisBlueprint.monitorAxisClear(parcel,x,z,top,solid,List.of(),List.of()),"production monitor eligibility positive");
        for(String category:List.of("body","standing","access","port"))require(!MetropolisBlueprint.monitorAxisClear(parcel,x,z,top,solid,List.of(),List.of(cell)),"actual monitor guard synthetic "+category);
        for(var p:List.of(new Placement("other/interior",cell,Material.AIR),new Placement("control/furnish/BE",cell,Material.FRAME),new Placement("fixture",cell,Material.CRAFTING_TABLE),new Placement("roof/weak",new Box(x,c.y1(),z,x+1,top,z+1),Material.GLASS))){List<Placement> altered=new ArrayList<>(solid);altered.add(p);require(!MetropolisBlueprint.monitorAxisClear(parcel,x,z,top,altered,List.of(),List.of()),"actual monitor guard rejects AIR/fixture/nonFRAMEroof "+p.id());}
        var wall=new Placement("hull",cell,Material.WALL);List<Placement> altered=new ArrayList<>(solid);altered.add(wall);require(!MetropolisBlueprint.monitorAxisClear(parcel,x,z,top,altered,List.of(new MetropolisBlueprint.Piece("other/hull","control",cell,List.of(),List.of(),List.of())),List.of()),"actual monitor guard other-piece changed hull negative");
        if(interior)for(var source:b.colonnadePanelSources()) {
            require(source.material()==Material.AIR,"only original owned AIR is re-authored");var children=b.placements().stream().filter(p->p.id().startsWith(source.id()+"/colonnade-panel/")).toList();Box box=source.box();
            for(int zz=box.z0();zz<box.z1();zz++)for(int yy=box.y0();yy<box.y1();yy++)for(int xx=box.x0();xx<box.x1();xx++){int n=0;for(var child:children)if(child.box().contains(xx,yy,zz))n++;boolean post=colonnadeAt(b,xx,yy,zz);require(n==(post?0:1),"exact prior owned AIR set difference only accepted colonnade axes");if(post)require(b.materialAt(xx,yy,zz).orElse(null)==Material.FRAME,"actual declared roof/stair VOID delta is steel");}
            if(source.id().contains("/stair-clearance/")){String owner=source.id().substring(0,source.id().indexOf("/stair-clearance/"));var piece=b.pieces().stream().filter(p->p.id().equals(owner)).findFirst().orElseThrow();for(var child:children)require(piece.clearance().contains(child.box()),"matching precise owned Piece.clearance re-author");}
        }
        if(interior){require(monitorGuard(true,parcel,x,z,top,solid,List.of(),List.of()),"actual colonnade predicate positive");require(!monitorGuard(true,parcel,x,z,top,solid,List.of(),List.of(cell)),"actual colonnade body negative");for(var p:List.of(new Placement("other/interior",cell,Material.AIR),new Placement("control/furnish/BE",cell,Material.FRAME),new Placement("fixture",cell,Material.CRAFTING_TABLE),new Placement("roof/solid",new Box(x,c.y1(),z,x+1,top,z+1),Material.WALL),new Placement("neighbor-glass",new Box(x+1,y,z,x+2,y+1,z+1),Material.GLASS))){List<Placement> test=new ArrayList<>(solid);test.add(new Placement("changed/own-interior",cell,Material.WALL));test.add(p);require(!monitorGuard(true,parcel,x,z,top,test,List.of(),List.of()),"actual colonnade predicate synthetic AIR/fixture/roof/glazing-neighbor negative "+p.id());}}
        System.out.println("seed="+seed+" role="+role+" monitor_candidates="+candidates+" eligible="+expected.size()+" refused="+refused+" actual_new_FRAME="+changed+" roof_VOID="+roofVoid+" synthetic_controls=true native_acceptance=false");
    }
    // Frozen pre-cache predicate: independent reference, not sharing layer code.
    static boolean monitorReference27(MetropolisLayout.Parcel parcel,int x,int z,int top,List<Placement> vicinity,List<MetropolisBlueprint.Piece> pieces,List<Box> masks) {
        Box c=parcel.bounds();if(top<=c.y1()||x<c.x0()||x>=c.x1()||z<c.z0()||z>=c.z1())return false;
        for(int y=-48;y<top;y++){
            for(Box guard:masks)if(guard.contains(x,y,z))return false;
            Placement p=foundationBefore(vicinity,x,y,z);boolean ownVoid=p!=null&&p.material()==Material.AIR&&p.id().startsWith(parcel.id()+"/roof/")&&p.id().contains("/monitor-void");
            if(y>=c.y1()&&(p==null||!(p.material()==Material.FRAME||ownVoid)))return false;if(p==null&&y>=c.y0())return false;
            if(p!=null&&(fixture(p)||(!structural(p.material())&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/")||ownVoid)))))return false;
            if(p==null||p.material()!=Material.FRAME){for(var piece:pieces)if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))return false;for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){var q=foundationBefore(vicinity,x+dx,y+dy,z+dz);if(q!=null&&(q.material()==Material.GLASS||q.material()==Material.INDUSTRIAL_GLAZING))return false;}}
        }return true;
    }
    private static void checkGlassCacheMutations(){
        var parcel=new MetropolisLayout(7182).plan(0,0,new MetropolisPlanner(7182).center(0,0)).parcels().get(0);Box c=parcel.bounds();int x=c.x0(),z=c.z0(),top=c.y1()+3;var solid=new Placement("control/frame",new Box(x,-48,z,x+1,top,z+1),Material.FRAME);
        for(int changedY:new int[]{-48,c.y0()+2,top-1})for(int dy:new int[]{-1,0,1})for(Material m:new Material[]{Material.GLASS,Material.INDUSTRIAL_GLAZING,Material.PALE_INFILL,Material.AIR,Material.FRAME})for(int overwrite=0;overwrite<3;overwrite++){
            List<Placement> ps=new ArrayList<>(List.of(solid));String own=parcel.id()+(changedY>=c.y1()?"/roof/monitor/monitor-void":"/interior/0");ps.add(new Placement(own,new Box(x,changedY,z,x+1,changedY+1,z+1),Material.AIR));Box neighbor=new Box(x+1,changedY+dy,z,x+2,changedY+dy+1,z+1);ps.add(new Placement("neighbor",neighbor,m));if(overwrite>0)ps.add(new Placement("latest",neighbor,overwrite==1?Material.AIR:Material.FRAME));
            boolean old=monitorReference27(parcel,x,z,top,ps,List.of(),List.of()),now=MetropolisBlueprint.monitorColonnadeAxisClear(parcel,x,z,top,ps,List.of(),List.of());require(old==now,"layer cache bottom/top halos, latest winning AIR/FRAME/glass order");require(now==(overwrite>0||(m!=Material.GLASS&&m!=Material.INDUSTRIAL_GLAZING)),"cache actual expected neighbor result");
        }
        var neighbor=new Placement("neighbor",new Box(x+1,-49,z,x+2,-48,z+1),Material.GLASS);require(MetropolisBlueprint.monitorColonnadeAxisClear(parcel,x,z,top,List.of(solid,neighbor),List.of(),List.of()),"unchanged FRAME cells skip neighbors exactly as before");
    }
    private static void checkShedBearings(MetropolisBlueprint b,Map<Long,List<Box>> originalMasks,long seed){
        List<Placement> pre=preShedPlacements(b);Set<String> expected=new HashSet<>();long candidates=0,refused=0,changed=0,caps=0;
        for(var parcel:b.layout().parcels()){
            Box c=parcel.bounds();Set<Box> own=new HashSet<>();for(var p:b.stairClearanceSources())if(p.id().startsWith(parcel.id()+"/stair-clearance/"))own.add(p.box());for(var p:pre)if(p.id().startsWith(parcel.id()+"/stair-clearance/"))own.add(p.box());for(var p:b.placements())if(p.id().startsWith(parcel.id()+"/stair-clearance/"))own.add(p.box());Map<Long,List<Box>> masks=new HashMap<>();originalMasks.forEach((k,v)->masks.put(k,new ArrayList<>(v.stream().filter(q->!own.contains(q)).toList())));
            for(var p:pre){if(p.material()==Material.AIR&&!p.id().startsWith(parcel.id()+"/interior/")&&!p.id().startsWith(parcel.id()+"/stair-clearance/"))index(masks,p.box());if(p.id().startsWith(parcel.id()+"/")&&((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))){Box q=p.box();index(masks,new Box(q.x0(),q.y1(),q.z0(),q.x1(),q.y1()+2,q.z1()));}}
            for(var ridge:pre)if(ridge.id().startsWith(parcel.id()+"/roof/loading_shed/ridge/")&&ridge.material()==Material.FRAME&&ridge.box().y0()==c.y1()+1)for(int x:new int[]{ridge.box().x0(),ridge.box().x1()-1})for(int z:new int[]{(c.z0()+c.z1()-1)/2-3,(c.z0()+c.z1()-1)/2+3}){
                candidates++;checkAxisVicinity(b,x,z);var column=pre.stream().filter(p->p.box().x0()<=x+1&&p.box().x1()>x-1&&p.box().z0()<=z+1&&p.box().z1()>z-1).toList();boolean allowed=true;long delta=0;
                for(int y=-48;y<ridge.box().y1();y++){if(protectedAt(masks,x,y,z))allowed=false;var p=foundationBefore(column,x,y,z);boolean cap=p!=null&&p.material()==Material.INDUSTRIAL_CLADDING&&y==c.y1()&&p.id().equals(parcel.id()+"/roof/loading_shed/shed");if(y==c.y1()&&!cap)allowed=false;if(y>c.y1()&&(p==null||p.material()!=Material.FRAME))allowed=false;if(p==null&&y>=c.y0())allowed=false;if(p!=null&&(fixture(p)||(!structural(p.material())&&!cap&&!(p.material()==Material.AIR&&(p.id().startsWith(parcel.id()+"/interior/")||p.id().startsWith(parcel.id()+"/stair-clearance/"))))))allowed=false;if(p==null||p.material()!=Material.FRAME){delta++;for(var piece:b.pieces())if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))allowed=false;for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){var q=foundationBefore(column,x+dx,y+dy,z+dz);if(q!=null&&(q.material()==Material.GLASS||q.material()==Material.INDUSTRIAL_GLAZING||q.material()==Material.PALE_INFILL))allowed=false;}}}
                if(!allowed){refused++;continue;}String id=parcel.id()+"/shed-bearing/"+x+"/"+z;expected.add(id);changed+=delta;caps++;var post=b.placements().stream().filter(p->p.id().equals(id)).findFirst().orElseThrow();require(post.box().equals(new Box(x,-48,z,x+1,ridge.box().y1(),z+1))&&post.material()==Material.FRAME,"whole finite grounded ridge bearing and top, never fragments");for(int y=-48;y<ridge.box().y1();y++)require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"actual complete ridge-bearing column");require(b.materialAt(x,-49,z).orElse(null)==Optional.ofNullable(foundationBefore(column,x,-49,z)).map(Placement::material).orElse(null),"natural ground footing unchanged");
            }
        }
        require(b.placements().stream().filter(p->p.id().contains("/shed-bearing/")).map(Placement::id).collect(java.util.stream.Collectors.toSet()).equals(expected),"independent exact eligible/refused shed bearing roster");int ordinal=GenerationSeeds.SHOWCASE.indexOf(seed);long[] deltas={5455,5382,5382,5382,4765,4546,4473,4546};require(candidates==(ordinal<4?72:60)&&refused==(ordinal<4?6:5)&&caps==expected.size()&&changed==deltas[ordinal],"ALL8 complete candidates/real refusals/new FRAME/one sheet cap per axis");
        for(var source:b.shedPanelSources()){require(source.material()==Material.AIR||source.material()==Material.INDUSTRIAL_CLADDING,"only owned stair AIR and actual SHEET cap re-author");var children=b.placements().stream().filter(p->p.id().startsWith(source.id()+"/shed-panel/")).toList();Box c=source.box();for(int z=c.z0();z<c.z1();z++)for(int y=c.y0();y<c.y1();y++)for(int x=c.x0();x<c.x1();x++){int count=0;for(var child:children)if(child.box().contains(x,y,z)){count++;require(child.material()==source.material(),"all residual SHEET/AIR material retained");}require(count==(shedAt(b,x,y,z)?0:1),"exact original SHEET/AIR panel set difference only declared bearing cells");}if(source.material()==Material.AIR){String owner=source.id().substring(0,source.id().indexOf("/stair-clearance/"));var piece=b.pieces().stream().filter(p->p.id().equals(owner)).findFirst().orElseThrow();for(var child:children)require(piece.clearance().contains(child.box()),"matching exact owned stair Piece.clearance");}}
        if(seed==7182){require(b.placements().stream().noneMatch(p->p.id().endsWith("/shed-bearing/720/327"))&&b.materialAt(720,8,327).orElse(null)==Material.AIR&&b.materialAt(720,15,327).orElse(null)==Material.AIR,"actual landing WHOLE-axis refusal, no magic city prefix");require(b.materialAt(721,22,321).orElse(null)==Material.FRAME&&b.materialAt(721,-48,327).orElse(null)==Material.FRAME,"actual newly replaced cap and grounded positive bearing");for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++)require(b.materialAt(721+dx,22+dy,324+dz).orElse(null)==Optional.ofNullable(foundationBefore(preShedChunk(b,721+dx,324+dz),721+dx,22+dy,324+dz)).map(Placement::material).orElse(null),"actual failed weak root plus26 states unchanged");}
        var parcel=b.layout().parcels().get(0);Box c=parcel.bounds();int x=c.x0(),z=c.z0(),top=c.y1()+3,y=c.y0()+2;Box cell=new Box(x,y,z,x+1,y+1,z+1);List<Placement> positive=List.of(new Placement("steel",new Box(x,-48,z,x+1,top,z+1),Material.FRAME),new Placement(parcel.id()+"/roof/loading_shed/shed",new Box(x,c.y1(),z,x+1,c.y1()+1,z+1),Material.INDUSTRIAL_CLADDING));require(MetropolisBlueprint.shedAxisClear(parcel,x,z,top,positive,List.of(),List.of()),"actual shed predicate positive exact single own cap");require(!MetropolisBlueprint.shedAxisClear(parcel,x,z,top,positive,List.of(),List.of(cell)),"actual shed body/entrance/access mask negative");
        for(var p:List.of(new Placement("other/interior",cell,Material.AIR),new Placement("control/furnish/BE",cell,Material.FRAME),new Placement("fixture",cell,Material.CRAFTING_TABLE),new Placement("other/cap",new Box(x,c.y1(),z,x+1,c.y1()+1,z+1),Material.INDUSTRIAL_CLADDING),new Placement("wrong-roof",new Box(x,c.y1()+1,z,x+1,top,z+1),Material.WALL),new Placement("neighborGlass",new Box(x+1,y,z,x+2,y+1,z+1),Material.GLASS),new Placement("neighborPale",new Box(x+1,y,z,x+2,y+1,z+1),Material.PALE_INFILL))){List<Placement> test=new ArrayList<>(positive);test.add(new Placement(parcel.id()+"/interior/changed",cell,Material.AIR));test.add(p);require(!MetropolisBlueprint.shedAxisClear(parcel,x,z,top,test,List.of(),List.of()),"actual shed predicate synthetic otherAIR/BE/fixture/cap/nonFRAMEroof/glass/PALE negative "+p.id());}
        require(!MetropolisBlueprint.shedAxisClear(parcel,x,z,top,positive,List.of(new MetropolisBlueprint.Piece("other/hull","control",new Box(x,c.y1(),z,x+1,c.y1()+1,z+1),List.of(),List.of(),List.of())),List.of()),"actual shed predicate protects other-piece hull");
        System.out.println("seed="+seed+" shed_candidates="+candidates+" eligible="+expected.size()+" real_refused="+refused+" actual_new_FRAME="+changed+" owned_sheet_caps="+caps+" native_acceptance=false");
    }
    private static List<Placement> globalVicinity(List<Placement> all,int x,int z){return all.stream().filter(p->p.box().x0()<=x+1&&p.box().x1()>x-1&&p.box().z0()<=z+1&&p.box().z1()>z-1).toList();}
    private static List<Placement> constructorChunk(List<Placement> all,int cx,int cz){return all.stream().filter(p->Math.floorDiv(p.box().x0(),16)<=cx&&Math.floorDiv(p.box().x1()-1,16)>=cx&&Math.floorDiv(p.box().z0(),16)<=cz&&Math.floorDiv(p.box().z1()-1,16)>=cz).toList();}
    private static void checkAxisVicinity(MetropolisBlueprint b,int x,int z){
        var expected=globalVicinity(b.placements(),x,z);require(expected.equals(MetropolisBlueprint.axisVicinity(b,x,z)),"actual helper equals old GLOBAL ordered List including duplicates for EVERY real side/interior/shed candidate");
        int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);require(b.chunk(cx,cz).placements().equals(constructorChunk(b.placements(),cx,cz)),"actual immutable constructor chunk index exact membership/order/subsequence");
    }
    static void checkIndexMutations(){
        List<Placement> base=new ArrayList<>();for(int z=-32;z<=32;z+=16)for(int x=-32;x<=32;x+=16){Box box=new Box(x,-48,z,x+18,25,z+18);base.add(new Placement("control/roof/loading_shed/ridge/"+x+"/"+z,box,Material.FRAME));base.add(new Placement("latest/interior/"+x+"/"+z,box,Material.AIR));base.add(new Placement("glass/"+x+"/"+z,new Box(x,22,z,x+1,24,z+1),Material.GLASS));}
        base.add(new Placement("control/roof/loading_shed/ridge/wrong-material",new Box(-1,23,-1,2,25,2),Material.INDUSTRIAL_CLADDING));base.add(new Placement("control/roof/loading_shed/ridge/wrong-y",new Box(-1,24,-1,2,26,2),Material.FRAME));base.add(new Placement("wrong-owner/roof/loading_shed/ridge/0",new Box(-1,23,-1,2,25,2),Material.FRAME));base.add(new Placement("control/roof/not_loading_shed/ridge/0",new Box(-1,23,-1,2,25,2),Material.FRAME));base.add(new Placement("min",new Box(Integer.MIN_VALUE,-48,Integer.MIN_VALUE,Integer.MIN_VALUE+16,26,Integer.MIN_VALUE+16),Material.FRAME));base.add(new Placement("max",new Box(Integer.MAX_VALUE-16,-48,Integer.MAX_VALUE-16,Integer.MAX_VALUE,26,Integer.MAX_VALUE),Material.GLASS));base.add(base.get(0)); // Multiplicity matters, never sets or sorted merges.
        int[] coordinates={-33,-32,-31,-18,-17,-16,-15,-2,-1,0,1,2,14,15,16,17,30,31,32,33,-29999999,29999999,Integer.MIN_VALUE,Integer.MIN_VALUE+1,Integer.MAX_VALUE-1,Integer.MAX_VALUE};
        for(int mutation=0;mutation<6;mutation++){
            List<Placement> all=new ArrayList<>(base);Collections.rotate(all,mutation*13);if((mutation&1)!=0)Collections.reverse(all);
            var filtered=MetropolisBlueprint.loadingShedRidges(all);for(String owner:new String[]{"control","wrong-owner","missing"})for(int roofY:new int[]{0,22,23})require(all.stream().filter(p->p.id().startsWith(owner+"/roof/loading_shed/ridge/")&&p.material()==Material.FRAME&&p.box().y0()==roofY+1).toList().equals(filtered.stream().filter(p->p.id().startsWith(owner+"/roof/loading_shed/ridge/")&&p.material()==Material.FRAME&&p.box().y0()==roofY+1).toList()),"ridge prefilter owner/material/roofY/substring/order/multiplicity mutations");
            for(int x:coordinates)for(int z:coordinates) {
                int minX=(x-1)>>4,maxX=(x+1)>>4,minZ=(z-1)>>4,maxZ=(z+1)>>4;
                Set<Long> calls=new HashSet<>();
                var actual=MetropolisBlueprint.axisVicinity(all,(cx,cz)->{
                    require(cx>=minX&&cx<=maxX&&cz>=minZ&&cz<=maxZ&&calls.add(key(cx,cz)),"one access per signed intersecting chunk");
                    return java.util.stream.IntStream.range(0,all.size()).filter(i-> {
                        Box b=all.get(i).box();
                        return b.x0()>>4<=cx&&(b.x1()-1)>>4>=cx&&b.z0()>>4<=cz&&(b.z1()-1)>>4>=cz;
                    }).toArray();
                },x,z);
                var old=globalVicinity(all,x,z);
                require(actual.equals(old),"exact ordered old-global vicinity with overlaps/AIR/FRAME/GLASS/latest overwrites, signed/boundary/int overflow mutations");
                require(calls.size()==(minX<=maxX&&minZ<=maxZ?(maxX-minX+1)*(maxZ-minZ+1):0),"crossing inspects at most four chunks; overflow retains original arithmetic");
                for(int y:new int[]{-49,-48,0,22,23,24,25})require(Objects.equals(foundationBefore(actual,x,y,z),foundationBefore(old,x,y,z)),"winning state/order retained including latest AIR and FRAME");
            }
        }
    }
    // Test-only copy of the EXACT production freeze expression; no private-field access/API.
    private static Map<Long,List<Placement>> freezePrivateIndex(Map<Long,List<Placement>> frozen){Map<Long,List<Placement>> index=Collections.unmodifiableMap(new HashMap<>(Map.copyOf(frozen)));return index;}
    private static Placement underpinWinner(Map<Long,List<Placement>> old,int x,int y,int z){var list=old.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of());for(int i=list.size()-1;i>=0;i--)if(list.get(i).box().contains(x,y,z))return list.get(i);return null;}
    private static Material underpinMaterial(Map<Long,List<Placement>> old,int x,int y,int z){var p=underpinWinner(old,x,y,z);return p==null?null:p.material();}
    private static boolean underpinWeak(Material m){return m==Material.GLASS||m==Material.INDUSTRIAL_GLAZING||m==Material.PALE_INFILL;}
    private static boolean underpinClear(MetropolisBlueprint b,Map<Long,List<Placement>> old,Map<Long,List<Box>> masks,String owner,Box c){
        var nearby=b.pieces().stream().filter(p->p.bounds().x0()<c.x1()&&p.bounds().x1()>c.x0()&&p.bounds().z0()<c.z1()&&p.bounds().z1()>c.z0()).toList();
        for(int y=c.y0();y<c.y1();y++)for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++){
            if(protectedAt(masks,x,y,z))return false;Material m=underpinMaterial(old,x,y,z);if(m==Material.FRAME)continue;if(m!=null)return false;
            for(var p:nearby)if(!p.id().equals(owner)&&p.bounds().contains(x,y,z))return false;
            for(int zz=z-1;zz<=z+1;zz++)for(int yy=y-1;yy<=y+1;yy++)for(int xx=x-1;xx<=x+1;xx++)if(underpinWeak(underpinMaterial(old,xx,yy,zz)))return false;
        }return true;
    }
    private static void checkUnderpinGuards(){
        Box full=new Box(0,-48,0,1,0,1);List<Placement> ps=new ArrayList<>();Map<Long,List<Box>> masks=new HashMap<>();
        java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->ps;
        require(MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"whole empty grounded axis eligible");
        for(Material m:List.of(Material.AIR,Material.WALL,Material.INDUSTRIAL_WALL,Material.SEA_WATER,Material.LIGHT,Material.CRAFTING_TABLE,Material.GLASS,Material.PALE_INFILL)){
            ps.add(new Placement("lower/fixture-or-route",new Box(0,-17,0,1,-16,1),m));require(!MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"no authored material/fixture/route/body replacement "+m);ps.clear();
        }
        var lower=new MetropolisBlueprint.Piece("other-lower", "occupied-room",new Box(0,-20,0,1,-18,1),List.of(),List.of(),List.of());
        require(!MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(lower),masks,chunks),"other lower hull bounds protect even unauthored hollow cells");
        ps.add(new Placement("old/steel",full,Material.FRAME));require(MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(lower),masks,chunks),"identical old steel inside another bounds has no delta");
        for(String role:List.of("clearance","nonwinning-air","fixture-access","port-five-wide","standing","flight-three-wide","landing-five-wide","approach")){
            index(masks,new Box(0,-10,0,1,-8,1));require(!MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"mandatory "+role+" never waived even by old FRAME");masks.clear();
        }ps.clear();
        for(Material m:List.of(Material.GLASS,Material.INDUSTRIAL_GLAZING,Material.PALE_INFILL))for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
            ps.add(new Placement("weak/original",new Box(dx,-20+dy,dz,dx+1,-19+dy,dz+1),m));require(!MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"actual weak 27-neighborhood guarded "+m);ps.add(new Placement("later/overwrite",ps.get(0).box(),Material.FRAME));require(MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"latest winning material, not obsolete weak placement");ps.clear();
        }
        ps.add(new Placement("late/AIR",new Box(0,-48,0,1,-47,1),Material.AIR));require(!MetropolisBlueprint.atriumUnderpinClear("hall",full,List.of(),masks,chunks),"single conflict at ground refuses complete axis");require(MetropolisBlueprint.atriumUnderpinClear("hall",new Box(0,-47,0,1,0,1),List.of(),masks,chunks),"short fragment would evade ground conflict: actual roster must retain full -48 axis");ps.clear();
        Box line=new Box(-17,-1,-16,18,0,-15);ps.add(new Placement("late/air-at-far-end",new Box(17,-1,-16,18,0,-15),Material.AIR));require(!MetropolisBlueprint.atriumUnderpinClear("hall",line,List.of(),masks,chunks),"whole signed cross-chunk beam refuses far-end AIR, no clipping");ps.clear();
        require(!underpinPlacement(new Placement("x/public-atrium/atrium-underpin-impostor/pile",full,Material.FRAME)),"exact new namespace does not swallow suffix lookalikes");require(!underpinPlacement(new Placement("x/parcel/atrium-underpin/pile",full,Material.FRAME)),"unrelated program namespace retained");
    }
    private static void checkAtriumUnderpin(MetropolisBlueprint b,long seed){
        List<Placement> source=preUnderpinPlacements(b);Map<Long,List<Placement>> old=new HashMap<>();for(var p:source){Box c=p.box();for(int z=Math.floorDiv(c.z0(),16);z<=Math.floorDiv(c.z1()-1,16);z++)for(int x=Math.floorDiv(c.x0(),16);x<=Math.floorDiv(c.x1()-1,16);x++)old.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(p);}
        Map<Long,List<Box>> masks=new HashMap<>();for(var pc:b.pieces()){for(Box c:pc.clearance())index(masks,c);for(var port:pc.ports()){var p=port.floor();int r=port.width()/2;boolean westEast=port.facing()==MetropolisLayout.Facing.WEST||port.facing()==MetropolisLayout.Facing.EAST;index(masks,westEast?new Box(p.x(),p.y()+1,p.z()-r,p.x()+1,p.y()+1+port.headroom(),p.z()+r+1):new Box(p.x()-r,p.y()+1,p.z(),p.x()+r+1,p.y()+1+port.headroom(),p.z()+1));}}
        for(var p:source){boolean usable=fixture(p)||switch(p.material()){case CRAFTING_TABLE,BOOKSHELF,SMITHING_TABLE,STONECUTTER,BED_HEAD_NORTH,BED_FOOT_NORTH->true;default->false;};Box c=p.box();if(p.material()==Material.AIR||usable)index(masks,c);if(usable)for(int z=c.z0()-1;z<=c.z1();z++)for(int x=c.x0()-1;x<=c.x1();x++){boolean beside=(x>=c.x0()&&x<c.x1()&&(z==c.z0()-1||z==c.z1()))||(z>=c.z0()&&z<c.z1()&&(x==c.x0()-1||x==c.x1()));if(beside&&underpinMaterial(old,x,c.y0(),z)==Material.AIR&&underpinMaterial(old,x,c.y0()+1,z)==Material.AIR&&structural(underpinMaterial(old,x,c.y0()-1,z)))index(masks,new Box(x,c.y0(),z,x+1,c.y0()+2,z+1));}if((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))index(masks,new Box(c.x0(),c.y1(),c.z0(),c.x1(),c.y1()+2,c.z1()));}
        for(var p:b.layout().parcels()){Box c=p.bounds();int z=(c.z0()+c.z1()-1)/2;index(masks,new Box(c.x0(),c.y0()+1,z-2,c.x1(),c.y1()-1,z+3));}for(var room:b.rooms()){var p=room.standing();index(masks,new Box(p.x(),p.y(),p.z(),p.x()+1,p.y()+2,p.z()+1));}
        List<Placement> expected=new ArrayList<>();Set<Point> changed=new HashSet<>();int halls=0,candidates=0,eligible=0,refused=0,beamCount=0,noDirect=0,maxGap=0,maxPath=0;
        java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->old.getOrDefault(key(x,z),List.of());
        for(var hall:b.pieces())if(hall.purpose().equals("district-atrium")){
            halls++;var shells=source.stream().filter(p->p.id().equals(hall.id()+"/shell")&&p.material()==Material.WALL).toList();require(shells.size()==1,"one actual own shell, not parcel/archetype/suffix approximation");Box c=shells.get(0).box();SortedSet<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();for(int x=c.x0();x<c.x1();x+=4)xs.add(x);xs.add(c.x1()-1);for(int z=c.z0();z<c.z1();z+=4)zs.add(z);zs.add(c.z1()-1);Set<Long> axes=new HashSet<>();List<Box> beams=new ArrayList<>();
            for(int z:zs)for(int x:xs){candidates++;Box q=new Box(x,-48,z,x+1,c.y0(),z+1);boolean ok=underpinClear(b,old,masks,hall.id(),q);require(ok==MetropolisBlueprint.atriumUnderpinClear(hall.id(),q,b.pieces(),masks,chunks),"actual production whole-axis guard equals independent original-stage guard");if(!ok){refused++;require((x==c.x0()+16||x==c.x0()+20)&&c.y0()>0,"real refusal only two lower occupied primary lanes");require(underpinMaterial(old,x,0,z)==Material.WALL,"real refused lower route floor remains original WALL");continue;}eligible++;axes.add(key(x,z));boolean identical=true;for(int y=-48;y<c.y0();y++)if(underpinMaterial(old,x,y,z)!=Material.FRAME){identical=false;break;}if(!identical)expected.add(new Placement(hall.id()+"/atrium-underpin/pile/"+x+"/"+z,q,Material.FRAME));}
            for(int x:xs){Box q=new Box(x,c.y0()-1,c.z0(),x+1,c.y0(),c.z1());boolean ok=underpinClear(b,old,masks,hall.id(),q);require(ok==MetropolisBlueprint.atriumUnderpinClear(hall.id(),q,b.pieces(),masks,chunks),"whole X-line guard independent");require(ok,"actual finite whole X-girder eligible");beams.add(q);expected.add(new Placement(hall.id()+"/atrium-underpin/girder-x/"+x,q,Material.FRAME));}
            for(int z:zs){Box q=new Box(c.x0(),c.y0()-1,z,c.x1(),c.y0(),z+1);boolean ok=underpinClear(b,old,masks,hall.id(),q);require(ok==MetropolisBlueprint.atriumUnderpinClear(hall.id(),q,b.pieces(),masks,chunks),"whole Z-line guard independent");require(ok,"actual finite whole Z-girder eligible");beams.add(q);expected.add(new Placement(hall.id()+"/atrium-underpin/girder-z/"+z,q,Material.FRAME));}beamCount+=beams.size();
            int w=c.x1()-c.x0(),d=c.z1()-c.z0();Set<Long> plane=new HashSet<>(),anchors=new HashSet<>();Map<Long,Integer> distances=new HashMap<>();ArrayDeque<Long> queue=new ArrayDeque<>();for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++){boolean frame=underpinMaterial(old,x,c.y0()-1,z)==Material.FRAME||axes.contains(key(x,z));for(Box q:beams)frame|=q.contains(x,c.y0()-1,z);if(!frame)continue;long k=key(x,z);plane.add(k);boolean full=axes.contains(k);if(!full){full=true;for(int y=-48;y<c.y0();y++)if(underpinMaterial(old,x,y,z)!=Material.FRAME){full=false;break;}}if(full){anchors.add(k);distances.put(k,0);queue.add(k);}}
            while(!queue.isEmpty()){long k=queue.remove();int x=(int)(k>>32),z=(int)k;for(int[] v:new int[][]{{-1,0},{0,-1},{1,0},{0,1}}){long n=key(x+v[0],z+v[1]);if(plane.contains(n)&&!distances.containsKey(n)){distances.put(n,distances.get(k)+1);queue.add(n);}}}
            for(Box q:beams){List<Integer> direct=new ArrayList<>();boolean alongZ=q.x1()-q.x0()==1;int lo=alongZ?q.z0():q.x0(),hi=alongZ?q.z1():q.x1();for(int a=lo;a<hi;a++){int x=alongZ?q.x0():a,z=alongZ?a:q.z0();Integer distance=distances.get(key(x,z));require(distance!=null,"EVERY whole new girder cell connects to an actual full ground axis");maxPath=Math.max(maxPath,distance);if(anchors.contains(key(x,z)))direct.add(a);}if(direct.isEmpty())noDirect++;else{require(direct.get(0)==lo&&direct.get(direct.size()-1)==hi-1,"directly grounded lines retain zero end cantilevers");for(int i=1;i<direct.size();i++)maxGap=Math.max(maxGap,direct.get(i)-direct.get(i-1));}}
        }
        var actual=b.placements().stream().filter(MetropolisSupportContracts::underpinPlacement).toList();require(actual.equals(expected),"COMPLETE new placement ids/material/whole boxes/ordered roster independently derived before new stage");for(var p:actual){Box c=p.box();for(int y=c.y0();y<c.y1();y++)for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++){Material prior=underpinMaterial(old,x,y,z);require(prior==null||prior==Material.FRAME,"no old authored nonFRAME cell changed");require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"actual final whole axis/girder steel");if(prior==null)changed.add(new Point(x,y,z));}}
        require(halls==6&&candidates==900&&eligible==780&&refused==120&&beamCount==150,"all six actual halls and genuine whole-axis refusals retained");require(actual.size()==834&&changed.size()==76506,"684 new nonidentical piles +150 girders; exact unique actual delta");require(noDirect==8&&maxGap==12&&maxPath==6,"real 12m crossing bay /8 indirect lines /6m graph path recorded, NOT native capacity proof");
        if(seed==7182){require(changed.contains(new Point(300,-48,360))&&changed.contains(new Point(299,63,360)),"actual rooted pile and underside seat at genuine failing bay");require(b.materialAt(299,64,360).orElse(null)==Material.WALL&&!changed.contains(new Point(299,64,360)),"old failing WALL floor remains unchanged");for(int z=382;z<=386;z++){require(underpinWinner(old,295,64,z).id().contains("/civic/ring-cross-0/segment-0/shell"),"external entrypad belongs to route, not own shell");require(b.materialAt(295,64,z).orElse(null)==Material.WALL&&b.materialAt(295,65,z).orElse(null)==Material.AIR,"five-wide route entrance floor/body preserved");require(!changed.contains(new Point(295,63,z)),"one-meter external route pad not silently underpinned/footprint expanded");}}
        checkUnderpinGuards();System.out.println("atrium-underpin seed="+seed+" halls="+halls+" candidates="+candidates+" eligible="+eligible+" refused="+refused+" newPlacements="+actual.size()+" changed="+changed.size()+" beams="+beamCount+" maxDirectGap="+maxGap+" maxPlanePath="+maxPath+" noDirectLines="+noDirect+" native_capacity_proven=false");
    }
    private static Map<Long,List<Placement>> galleryIndex(List<Placement> source){Map<Long,List<Placement>> out=new HashMap<>();for(var p:source){Box c=p.box();for(int z=Math.floorDiv(c.z0(),16);z<=Math.floorDiv(c.z1()-1,16);z++)for(int x=Math.floorDiv(c.x0(),16);x<=Math.floorDiv(c.x1()-1,16);x++)out.computeIfAbsent(key(x,z),k->new ArrayList<>()).add(p);}return out;}
    private static boolean galleryOldFloor(Placement p,String owner){return p!=null&&p.material()==Material.FRAME&&(p.id().equals(owner+"/gallery-landing")||p.id().startsWith(owner+"/gallery/")||p.id().startsWith(owner+"/gallery-link/"));}
    private static Map<Long,List<Box>> galleryBodyMasks(MetropolisBlueprint b,List<Placement> source,Map<Long,List<Placement>> old,String owner){
        Map<Long,List<Box>> masks=new HashMap<>();for(var pc:b.pieces()){for(Box c:pc.clearance())index(masks,c);for(var port:pc.ports()){Point p=port.floor();int r=port.width()/2;boolean side=port.facing()==MetropolisLayout.Facing.EAST||port.facing()==MetropolisLayout.Facing.WEST;index(masks,side?new Box(p.x(),p.y()+1,p.z()-r,p.x()+1,p.y()+port.headroom()+1,p.z()+r+1):new Box(p.x()-r,p.y()+1,p.z(),p.x()+r+1,p.y()+port.headroom()+1,p.z()+1));}}
        for(var parcel:b.layout().parcels()){Box c=parcel.bounds();int z=(c.z0()+c.z1()-1)/2;index(masks,new Box(c.x0(),c.y0()+1,z-2,c.x1(),c.y1()-1,z+3));}for(var room:b.rooms()){Point p=room.standing();index(masks,new Box(p.x(),p.y(),p.z(),p.x()+1,p.y()+2,p.z()+1));}
        for(var p:source){Box c=p.box();boolean usable=fixture(p)||switch(p.material()){case CRAFTING_TABLE,BOOKSHELF,SMITHING_TABLE,STONECUTTER,BED_HEAD_NORTH,BED_FOOT_NORTH->true;default->false;};if((p.material()==Material.AIR&&!p.id().equals(owner+"/air"))||usable||p.material()==Material.LIGHT||p.material().name().startsWith("SIGN_"))index(masks,c);if(usable)for(int z=c.z0()-1;z<=c.z1();z++)for(int x=c.x0()-1;x<=c.x1();x++){boolean adjacent=(x>=c.x0()&&x<c.x1()&&(z==c.z0()-1||z==c.z1()))||(z>=c.z0()&&z<c.z1()&&(x==c.x0()-1||x==c.x1()));if(adjacent&&underpinMaterial(old,x,c.y0(),z)==Material.AIR&&underpinMaterial(old,x,c.y0()+1,z)==Material.AIR&&structural(underpinMaterial(old,x,c.y0()-1,z)))index(masks,new Box(x,c.y0(),z,x+1,c.y0()+2,z+1));}
            if((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))index(masks,new Box(c.x0(),c.y1(),c.z0(),c.x1(),c.y1()+2,c.z1()));
            if(p.id().contains("/gallery-step/")||p.id().endsWith("/gallery-landing"))index(masks,new Box(c.x0(),c.y0(),c.z0(),c.x1(),c.y1()+2,c.z1()));
            if(p.id().endsWith("/gallery-landing")){int middle=(c.z0()+c.z1()-1)/2;index(masks,new Box(c.x0()-2,c.y1(),Math.min(c.z0(),middle-2),c.x0(),c.y1()+2,Math.max(c.z1(),middle+3)));}
            if(p.id().endsWith("/gallery-step/0"))index(masks,new Box(c.x0()-2,c.y0(),c.z0()-1,c.x0(),c.y0()+2,c.z1()+1));
        }return masks;
    }
    private static boolean galleryGround(Map<Long,List<Placement>> old,String owner,Box c,int x,int z){var floor=underpinWinner(old,x,c.y0(),z);if(floor==null||floor.material()!=Material.WALL||!floor.id().equals(owner+"/shell"))return false;for(int y=-48;y<c.y0();y++)if(underpinMaterial(old,x,y,z)!=Material.FRAME)return false;return true;}
    private static boolean galleryAdmit(MetropolisBlueprint b,Map<Long,List<Placement>> old,Map<Long,List<Box>> masks,String owner,Box c,int x,int z){
        if(!galleryGround(old,owner,c,x,z))return false;
        for(int y=c.y0()+1;y<c.y0()+8;y++){if(protectedAt(masks,x,y,z))return false;var prior=underpinWinner(old,x,y,z);if(prior!=null&&prior.material()==Material.FRAME)continue;if(prior==null||prior.material()!=Material.AIR||!prior.id().equals(owner+"/air"))return false;for(var pc:b.pieces())if(!pc.id().equals(owner)&&pc.bounds().contains(x,y,z))return false;for(int zz=z-1;zz<=z+1;zz++)for(int yy=y-1;yy<=y+1;yy++)for(int xx=x-1;xx<=x+1;xx++)if(underpinWeak(underpinMaterial(old,xx,yy,zz)))return false;}return true;
    }
    private static int[] gallerySpanMetrics(Box c,Set<Long> plane,Set<Long> anchors){int gap=0,end=0,indirect=0;for(int axis=0;axis<2;axis++){int fixed0=axis==0?c.z0():c.x0(),fixed1=axis==0?c.z1():c.x1(),lo=axis==0?c.x0():c.z0(),hi=axis==0?c.x1():c.z1();for(int fixed=fixed0;fixed<fixed1;fixed++){int n=lo;while(n<hi){while(n<hi&&!plane.contains(axis==0?key(n,fixed):key(fixed,n)))n++;if(n==hi)break;int start=n,first=-1,last=-1;while(n<hi&&plane.contains(axis==0?key(n,fixed):key(fixed,n))){if(anchors.contains(axis==0?key(n,fixed):key(fixed,n))){if(first<0)first=n;if(last>=0)gap=Math.max(gap,n-last);last=n;}n++;}if(first<0)indirect++;else end=Math.max(end,Math.max(first-start,n-1-last));}}}return new int[]{gap,end,indirect};}
    private static void checkGalleryGuards(){
        String owner="control/public-atrium";Box shell=new Box(0,0,0,9,17,9),column=new Box(0,1,0,1,8,1);List<Placement> ps=new ArrayList<>(List.of(new Placement(owner+"/shell",shell,Material.WALL),new Placement("old/full-ground",new Box(0,-48,0,1,0,1),Material.FRAME),new Placement(owner+"/air",new Box(0,1,0,1,16,1),Material.AIR),new Placement(owner+"/gallery/0",new Box(0,8,0,1,9,1),Material.FRAME)));Map<Long,List<Box>> masks=new HashMap<>();java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->ps;
        require(MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"actual production gallery guard permits full mixed-ground positive");
        for(var mutation:List.of(new Placement("other/air",new Box(0,7,0,1,8,1),Material.AIR),new Placement(owner+"/air-impostor",new Box(0,4,0,1,5,1),Material.AIR),new Placement("fixture",new Box(0,4,0,1,5,1),Material.LIGHT),new Placement("stair",new Box(0,4,0,1,5,1),Material.STEP_EAST),new Placement("crafting",new Box(0,4,0,1,5,1),Material.CRAFTING_TABLE),new Placement("missing-ground",new Box(0,-48,0,1,-47,1),Material.SEA_WATER),new Placement(owner+"/shell",new Box(0,0,0,1,1,1),Material.FRAME),new Placement("other/shell",new Box(0,0,0,1,1,1),Material.WALL),new Placement("fixture/light-floor",new Box(0,0,0,1,1,1),Material.LIGHT),new Placement(owner+"/post",new Box(0,8,0,1,9,1),Material.FRAME))){ps.add(mutation);require(!MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"whole-axis foreignAIR/late-cell/STEP/fixture/hollow-foot/LIGHT/floor/falsegallery negative "+mutation.id());ps.remove(ps.size()-1);}
        var foreign=new MetropolisBlueprint.Piece("other/room","room",new Box(0,3,0,1,5,1),List.of(),List.of(),List.of());require(!MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(foreign),masks,chunks),"foreign hollow Piece.bounds protected");
        for(String role:List.of("nonwinning-other-AIR","own-true-body","port-five-wide","standing","fixture-access","gallery-half-step","landing-ten-wide","approach-five-wide","generic-flight")){index(masks,new Box(0,6,0,1,7,1));require(!MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"hard body mask "+role);ps.add(new Placement("old/frame",column,Material.FRAME));require(!MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"unchanged Frame cannot waive "+role);ps.remove(ps.size()-1);masks.clear();}
        for(Material m:List.of(Material.GLASS,Material.INDUSTRIAL_GLAZING,Material.PALE_INFILL))for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){Box cell=new Box(dx,4+dy,dz,dx+1,5+dy,dz+1);ps.add(new Placement("weak/original",cell,m));require(!MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"actual weak27 collar refusal");ps.add(new Placement("later/frame",cell,Material.FRAME));require(MetropolisBlueprint.galleryColumnClear(owner,shell,column,List.of(),masks,chunks),"latest actual winner not stale weak source");ps.remove(ps.size()-1);ps.remove(ps.size()-1);}
        require(!MetropolisBlueprint.galleryColumnClear(owner,shell,new Box(0,1,0,1,7,1),List.of(),masks,chunks),"no shortened top fragment");require(!MetropolisBlueprint.galleryColumnClear(owner,shell,new Box(0,2,0,1,8,1),List.of(),masks,chunks),"no shortened bottom fragment");
        require(!galleryColumn(new Placement("x/public-atrium/gallery-colonnade-impostor/column/0/0",column,Material.FRAME))&&!galleryColumn(new Placement("x/parcel/gallery-colonnade/column/0/0",column,Material.FRAME)),"exact namespace does not strip lookalikes");
    }
    private static void checkGalleryColonnade(MetropolisBlueprint b,long seed){
        List<Placement> source=preGalleryPlacements(b);Map<Long,List<Placement>> old=galleryIndex(source);List<Placement> expected=new ArrayList<>();Set<Point> changed=new HashSet<>();int candidates=0,eligible=0,refused=0,noFoot=0,bodyRefused=0,halls=0,panelCount=0,maxPath=0,maxGap=0,maxEnd=0,indirect=0;
        java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->old.getOrDefault(key(x,z),List.of());
        for(var hall:b.pieces())if(hall.purpose().equals("district-atrium")){halls++;Box c=source.stream().filter(p->p.id().equals(hall.id()+"/shell")&&p.material()==Material.WALL).findFirst().orElseThrow().box();Map<Long,List<Box>> masks=galleryBodyMasks(b,source,old,hall.id());SortedSet<Integer> xs=new TreeSet<>(),zs=new TreeSet<>();for(int x=c.x0();x<c.x1();x+=4)xs.add(x);xs.add(c.x1()-1);for(int z=c.z0();z<c.z1();z+=4)zs.add(z);zs.add(c.z1()-1);Set<Long> anchors=new HashSet<>(),plane=new HashSet<>();List<Box> cuts=new ArrayList<>();int localCandidates=0,localRefused=0;
            for(int z=c.z0();z<c.z1();z++)for(int x=c.x0();x<c.x1();x++)if(galleryOldFloor(underpinWinner(old,x,c.y0()+8,z),hall.id()))plane.add(key(x,z));
            for(int z:zs)for(int x:xs)if(galleryOldFloor(underpinWinner(old,x,c.y0()+8,z),hall.id())){candidates++;localCandidates++;Box q=new Box(x,c.y0()+1,z,x+1,c.y0()+8,z+1);boolean admitted=galleryAdmit(b,old,masks,hall.id(),c,x,z);require(admitted==MetropolisBlueprint.galleryColumnClear(hall.id(),c,q,b.pieces(),masks,chunks),"actual guard additional comparison, independent full original-stage expected roster");if(!admitted){refused++;localRefused++;if(!galleryGround(old,hall.id(),c,x,z))noFoot++;else bodyRefused++;continue;}eligible++;anchors.add(key(x,z));cuts.add(q);expected.add(new Placement(hall.id()+"/gallery-colonnade/column/"+x+"/"+z,q,Material.FRAME));for(int y=q.y0();y<q.y1();y++){var prior=underpinWinner(old,x,y,z);require(prior!=null&&prior.material()==Material.AIR&&prior.id().equals(hall.id()+"/air"),"every actual changed cell exact OWN winning general AIR");require(changed.add(new Point(x,y,z)),"unique new AIR cell, no overlapping columns");require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"actual emitted whole column no fragment");}}
            require(localCandidates==39&&localRefused==6&&anchors.size()==33&&plane.size()==636,"whole gallery family, real refusals and full actual floor retained");Map<Long,Integer> distances=new HashMap<>();ArrayDeque<Long> queue=new ArrayDeque<>();for(long k:anchors){distances.put(k,0);queue.add(k);}while(!queue.isEmpty()){long k=queue.remove();int x=(int)(k>>32),z=(int)k;for(int[] v:new int[][]{{-1,0},{0,-1},{1,0},{0,1}}){long n=key(x+v[0],z+v[1]);if(plane.contains(n)&&!distances.containsKey(n)){distances.put(n,distances.get(k)+1);queue.add(n);}}}for(long k:plane){require(distances.containsKey(k),"ALL636 original gallery cells reach actual mixed-ground anchors");maxPath=Math.max(maxPath,distances.get(k));int x=(int)(k>>32),z=(int)k;require(b.materialAt(x,c.y0()+8,z).orElse(null)==Material.FRAME,"gallery original floor remains FRAME");}int[] spans=gallerySpanMetrics(c,plane,anchors);maxGap=Math.max(maxGap,spans[0]);maxEnd=Math.max(maxEnd,spans[1]);indirect+=spans[2];
            Placement original=galleryExpectedSources(b).stream().filter(p->p.id().equals(hall.id()+"/air")).findFirst().orElseThrow();Box air=original.box();int w=air.x1()-air.x0(),d=air.z1()-air.z0();byte[] occupancy=new byte[w*d*(air.y1()-air.y0())];List<Placement> panels=b.placements().stream().filter(p->p.id().startsWith(original.id()+"/gallery-air-panel/")).toList();require(panels.size()==58,"exact58 proper rectangular residual panels");panelCount+=panels.size();int volume=0,removed=0;for(int i=0;i<panels.size();i++){var p=panels.get(i);Box q=p.box();require(p.id().equals(original.id()+"/gallery-air-panel/"+i)&&p.material()==Material.AIR,"unique deterministic original AIR source fields/panel order");require(q.x0()>=air.x0()&&q.x1()<=air.x1()&&q.y0()>=air.y0()&&q.y1()<=air.y1()&&q.z0()>=air.z0()&&q.z1()<=air.z1(),"panel entirely within original source");for(int y=q.y0();y<q.y1();y++)for(int z=q.z0();z<q.z1();z++)for(int x=q.x0();x<q.x1();x++){int j=(y-air.y0())*w*d+(z-air.z0())*w+x-air.x0();require(occupancy[j]==0,"disjoint AIR panels no duplicates");occupancy[j]=1;volume++;}}for(Box q:cuts)for(int y=q.y0();y<q.y1();y++){int j=(y-air.y0())*w*d+(q.z0()-air.z0())*w+q.x0()-air.x0();require(occupancy[j]==0,"exact cut does not overlap retained AIR");occupancy[j]=2;removed++;}int newRemoved=0;for(var light:source)if(lampRecord(light,hall.id(),c)&&lampAdmit(b,old,masks,hall.id(),c,light)){Box q=light.box();int y=c.y0()+15,j=(y-air.y0())*w*d+(q.z0()-air.z0())*w+q.x0()-air.x0();require(occupancy[j]==0,"new one-cell hanger cut does not overlap retained AIR or old grounded columns");occupancy[j]=3;newRemoved++;}for(byte n:occupancy)require(n!=0,"complete original AIR source reconstructed, nothing else dropped");require(volume==28640&&removed==231&&newRemoved==4&&volume+removed+newRemoved==28875,"exact proper AIR volume: old231 column cells plus4 separate upper hanger cells");
            if(seed==7182&&hall.id().contains("/civic/")){require(protectedAt(masks,305,72,402)&&underpinMaterial(old,305,72,402)==Material.AIR,"OWN general AIR30572402 is actual gallery-step/6 body, not waived");require(anchors.contains(key(300,360))&&distances.get(key(298,358))==4,"genuine failed root unchanged4 gallery steps from actual accepted mixed-ground column");}
        }
        require(b.placements().stream().filter(MetropolisSupportContracts::galleryColumn).toList().equals(expected),"COMPLETE actual new whole-column ids/order/material/boxes equal independent old-stage roster");require(halls==6&&candidates==234&&eligible==198&&refused==36&&noFoot==16&&bodyRefused==20&&changed.size()==1386&&panelCount==348,"ALL6 complete actual candidates/refusals/columns/delta/panels");require(maxPath==8&&maxGap==12&&maxEnd==3&&indirect==774,"real8m graph/12m bearing gap/3m landing end/129 indirect runs per hall, NOT native capacity");
        require(gallerySourcesMatch(b,b.galleryAirSources()),"actual original own AIR provenance exact independent shell oracle");for(int mutation=0;mutation<5;mutation++){List<Placement> bad=new ArrayList<>(b.galleryAirSources());var p=bad.get(0);if(mutation==0)bad.remove(0);if(mutation==1)Collections.swap(bad,0,1);if(mutation==2)bad.set(0,new Placement(p.id()+"-impostor",p.box(),Material.AIR));if(mutation==3)bad.set(0,new Placement(p.id(),p.box(),Material.FRAME));if(mutation==4){Box c=p.box();bad.set(0,new Placement(p.id(),new Box(c.x0()+1,c.y0(),c.z0(),c.x1(),c.y1(),c.z1()),Material.AIR));}require(!gallerySourcesMatch(b,bad),"corrupt provenance source missing/order/id/material/box rejected");}
        unsupported(()->b.galleryAirSources().clear());unsupported(()->b.galleryAirSources().set(0,b.galleryAirSources().get(0)));unsupported(()->b.galleryAirSources().add(b.galleryAirSources().get(0)));unsupported(()->b.galleryAirSources().replaceAll(p->p));require(gallerySourcesMatch(b,b.galleryAirSources()),"mutation attempts do not alias or leak immutable sixth source list");checkGalleryGuards();System.out.println("gallery-colonnade seed="+seed+" candidates="+candidates+" eligible="+eligible+" refused="+refused+" missingFoot="+noFoot+" protectedBody="+bodyRefused+" changedAIRtoFRAME="+changed.size()+" panels="+panelCount+" maxGalleryPath="+maxPath+" maxDirectGap="+maxGap+" maxEnd="+maxEnd+" indirectRuns="+indirect+" native_capacity_proven=false");
    }
    private static boolean upperHanger(Placement p){return p.id().contains("/public-atrium/lamp/")&&p.id().matches(".+/public-atrium/lamp/-?\\d+/-?\\d+/steel-hanger");}
    private static boolean lampRecord(Placement p,String owner,Box c){Box q=p.box();return p.material()==Material.LIGHT&&q.x1()==q.x0()+1&&q.z1()==q.z0()+1&&q.y0()==c.y0()+14&&q.y1()==c.y0()+15&&p.id().equals(owner+"/lamp/"+q.x0()+"/"+q.z0());}
    private static boolean lampAdmit(MetropolisBlueprint b,Map<Long,List<Placement>> old,Map<Long,List<Box>> masks,String owner,Box c,Placement light){
        if(!lampRecord(light,owner,c))return false;int x=light.box().x0(),z=light.box().z0(),y=c.y0()+15;if(!light.equals(underpinWinner(old,x,y-1,z)))return false;Placement roof=underpinWinner(old,x,y+1,z),air=underpinWinner(old,x,y,z);if(roof==null||roof.material()!=Material.WALL||!roof.id().equals(owner+"/shell")||!roof.box().equals(c))return false;Box hollow=new Box(c.x0()+1,c.y0()+1,c.z0()+1,c.x1()-1,c.y1()-1,c.z1()-1);if(air==null||air.material()!=Material.AIR||!air.id().equals(owner+"/air")||!air.box().equals(hollow)||!hollow.contains(x,y,z)||protectedAt(masks,x,y,z))return false;for(var pc:b.pieces())if(!pc.id().equals(owner)&&pc.bounds().contains(x,y,z))return false;for(int yy=y-1;yy<=y+1;yy++)for(int zz=z-1;zz<=z+1;zz++)for(int xx=x-1;xx<=x+1;xx++)if(underpinWeak(underpinMaterial(old,xx,yy,zz)))return false;return true;
    }
    // Independent reference box subtraction; no production subtraction, accepted cache or new metadata.
    private static List<Box> lampReferenceSubtract(Box b,Box cut){int x0=Math.max(b.x0(),cut.x0()),x1=Math.min(b.x1(),cut.x1()),y0=Math.max(b.y0(),cut.y0()),y1=Math.min(b.y1(),cut.y1()),z0=Math.max(b.z0(),cut.z0()),z1=Math.min(b.z1(),cut.z1());if(x0>=x1||y0>=y1||z0>=z1)return List.of(b);List<Box> out=new ArrayList<>();if(b.x0()<x0)out.add(new Box(b.x0(),b.y0(),b.z0(),x0,b.y1(),b.z1()));if(x1<b.x1())out.add(new Box(x1,b.y0(),b.z0(),b.x1(),b.y1(),b.z1()));if(b.y0()<y0)out.add(new Box(x0,b.y0(),b.z0(),x1,y0,b.z1()));if(y1<b.y1())out.add(new Box(x0,y1,b.z0(),x1,b.y1(),b.z1()));if(b.z0()<z0)out.add(new Box(x0,y0,b.z0(),x1,y1,z0));if(z1<b.z1())out.add(new Box(x0,y0,z1,x1,y1,b.z1()));return out;}
    private static void checkLampGuards(){
        String owner="control/public-atrium";Box c=new Box(0,0,0,9,17,9),gap=new Box(2,15,2,3,16,3),hollow=new Box(1,1,1,8,16,8);Placement light=new Placement(owner+"/lamp/2/2",new Box(2,14,2,3,15,3),Material.LIGHT);List<Placement> ps=new ArrayList<>(List.of(new Placement(owner+"/shell",c,Material.WALL),new Placement(owner+"/air",hollow,Material.AIR),light));Map<Long,List<Box>> masks=new HashMap<>();java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->ps;
        require(MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,List.of(),masks,chunks),"actual complete one-cell upward fixture contact geometry positive, not capacity");
        for(var wrong:List.of(new Placement(owner+"/floor-light/2/2",light.box(),Material.LIGHT),new Placement("parcel/lamp/2/2",light.box(),Material.LIGHT),new Placement(owner+"/lamp/2/2-impostor",light.box(),Material.LIGHT),new Placement(light.id(),light.box(),Material.FRAME),new Placement(light.id(),new Box(2,13,2,3,15,3),Material.LIGHT))){require(!MetropolisBlueprint.upperLampHangerClear(owner,c,wrong,gap,List.of(),masks,chunks),"exact upper LIGHT family/id/unit cube only");}
        for(var mutation:List.of(new Placement("other/air",gap,Material.AIR),new Placement(owner+"/air-impostor",gap,Material.AIR),new Placement(owner+"/air/gallery-air-panel/0",gap,Material.AIR),new Placement("fixture",gap,Material.CRAFTING_TABLE),new Placement("already/frame",gap,Material.FRAME),new Placement(owner+"/shell",new Box(2,16,2,3,17,3),Material.FRAME),new Placement(owner+"/shell",new Box(2,16,2,3,17,3),Material.LIGHT),new Placement(owner+"/shell",new Box(2,16,2,3,17,3),Material.AIR),new Placement("foreign/shell",c,Material.WALL),new Placement("overwritten/lamp",light.box(),Material.AIR))){ps.add(mutation);require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,List.of(),masks,chunks),"wrong stage panel/otherAIR/occupied/duplicateFrame/changedcap/latestlamp negative "+mutation.id());ps.remove(ps.size()-1);}
        for(String role:List.of("nonwinner-otherAIR","own-true-body","port-headroom","standing","fixture-access","halfstep-floor-and-body","whole-ten-wide-landing","five-wide-approach")){index(masks,gap);require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,List.of(),masks,chunks),"hard source/body mask "+role);masks.clear();}
        require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,List.of(new MetropolisBlueprint.Piece("other/hull","room",gap,List.of(),List.of(),List.of())),masks,chunks),"foreign bounds refusal");
        for(Material material:List.of(Material.GLASS,Material.INDUSTRIAL_GLAZING,Material.PALE_INFILL))for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){Box q=new Box(2+dx,15+dy,2+dz,3+dx,16+dy,3+dz);ps.add(new Placement("weak",q,material));require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,List.of(),masks,chunks),"weak27 no collar");ps.remove(ps.size()-1);}
        require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,new Box(2,14,2,3,16,3),List.of(),masks,chunks),"cannot include LIGHT cube in hanger");require(!MetropolisBlueprint.upperLampHangerClear(owner,c,light,new Box(2,15,2,3,17,3),List.of(),masks,chunks),"cannot replace cap or extend gap");
        require(!upperHanger(new Placement(owner+"/lamp/2/2/steel-hanger-impostor",gap,Material.FRAME))&&!upperHanger(new Placement(owner+"/floor-light/2/2/steel-hanger",gap,Material.FRAME))&&!upperHanger(new Placement("parcel/lamp/2/2/steel-hanger",gap,Material.FRAME)),"new namespace preserves suffix/floor/parcel lookalikes");
    }
    private static void checkUpperLampHangers(MetropolisBlueprint b,long seed){
        List<Placement> source=preGalleryPlacements(b);Map<Long,List<Placement>> old=galleryIndex(source);List<Placement> expected=new ArrayList<>();Map<String,List<Placement>> oldPanels=new HashMap<>();int floorCount=0,upperCount=0,changed=0;
        java.util.function.BiFunction<Integer,Integer,List<Placement>> chunks=(x,z)->old.getOrDefault(key(x,z),List.of());
        for(var hall:b.pieces())if(hall.purpose().equals("district-atrium")){String owner=hall.id();Box c=source.stream().filter(p->p.id().equals(owner+"/shell")&&p.material()==Material.WALL).findFirst().orElseThrow().box();Map<Long,List<Box>> masks=galleryBodyMasks(b,source,old,owner);int localFloor=0,localUpper=0;List<Box> oldCuts=new ArrayList<>();for(int z=c.z0();z<c.z1();z+=4)for(int x=c.x0();x<c.x1();x+=4)if(galleryOldFloor(underpinWinner(old,x,c.y0()+8,z),owner)&&galleryAdmit(b,old,masks,owner,c,x,z))oldCuts.add(new Box(x,c.y0()+1,z,x+1,c.y0()+8,z+1));require(oldCuts.size()==33,"old independently admitted grounded columns kept separate from upper hangers");
            Placement original=galleryExpectedSources(b).stream().filter(p->p.id().equals(owner+"/air")).findFirst().orElseThrow();List<Box> residual=new ArrayList<>(List.of(original.box()));for(Box cut:oldCuts){List<Box> next=new ArrayList<>();for(Box q:residual)next.addAll(lampReferenceSubtract(q,cut));residual=next;}require(residual.size()==52,"exact independent CURRENT97f174 old52 panels before lamp authoring");List<Placement> records=new ArrayList<>();for(int i=0;i<residual.size();i++)records.add(new Placement(original.id()+"/gallery-air-panel/"+i,residual.get(i),Material.AIR));oldPanels.put(original.id(),records);
            for(var light:source)if(light.id().startsWith(owner+"/")&&light.material()==Material.LIGHT&&light.equals(underpinWinner(old,light.box().x0(),light.box().y0(),light.box().z0()))){Box q=light.box();require(q.x1()==q.x0()+1&&q.z1()==q.z0()+1&&q.y1()==q.y0()+1,"actual own LIGHT voxel inventory");require(b.materialAt(q.x0(),q.y0(),q.z0()).orElse(null)==Material.LIGHT,"old LIGHT fixture unchanged");if(light.id().startsWith(owner+"/floor-light/")){floorCount++;localFloor++;for(int y=-48;y<q.y0();y++)require(underpinMaterial(old,q.x0(),y,q.z0())==Material.FRAME,"floor LIGHT already fully grounded, NEVER a tall hanger candidate");continue;}require(lampRecord(light,owner,c),"only actual upper lamp family remains in inventory");upperCount++;localUpper++;Box gap=new Box(q.x0(),c.y0()+15,q.z0(),q.x1(),c.y0()+16,q.z1());boolean yes=lampAdmit(b,old,masks,owner,c,light);require(yes==MetropolisBlueprint.upperLampHangerClear(owner,c,light,gap,b.pieces(),masks,chunks),"production comparison additional, independent full source admission oracle");require(yes,"ALL24 real upper one-cell gaps eligible; no synthetic refusal claim");expected.add(new Placement(light.id()+"/steel-hanger",gap,Material.FRAME));require(b.materialAt(q.x0(),c.y0()+15,q.z0()).orElse(null)==Material.FRAME,"actual complete one-cube hanger");require(b.materialAt(q.x0(),c.y0()+16,q.z0()).orElse(null)==Material.WALL,"actual original masonry cap unchanged");int oldCoverage=0;for(var p:records)if(p.box().contains(q.x0(),c.y0()+15,q.z0()))oldCoverage++;require(oldCoverage==1,"CURRENT97f174 target legitimately owned by exactly one old residual panel, distinct from original provenance");changed++;}require(localFloor==24&&localUpper==4,"actual own28 LIGHT =24 floor plus4 upper, all halls");
        }
        require(floorCount==144&&upperCount==24&&changed==24,"actual whole upper-lamp family, floor fixtures not candidate");require(b.placements().stream().filter(MetropolisSupportContracts::upperHanger).toList().equals(expected),"COMPLETE24 actual hanger ids/material/boxes/order equal independent upper-LIGHT source roster");
        List<Placement> projected=new ArrayList<>();Set<String> done=new HashSet<>();for(var p:b.placements()){if(upperHanger(p))continue;int i=p.id().indexOf("/gallery-air-panel/");String id=i<0?"":p.id().substring(0,i);if(i>=0&&oldPanels.containsKey(id)&&p.id().substring(i+19).matches("\\d+")){if(done.add(id))projected.addAll(oldPanels.get(id));}else projected.add(p);}List<Placement> rebuilt=new ArrayList<>();for(var p:source)if(oldPanels.containsKey(p.id()))rebuilt.addAll(oldPanels.get(p.id()));else rebuilt.add(p);rebuilt.addAll(b.placements().stream().filter(MetropolisSupportContracts::galleryColumn).toList());require(done.size()==6&&projected.equals(rebuilt),"full ordered CURRENT97f174 projection restores old52 records and removes ONLY24 new hangers, keeps198 old columns");
        if(seed==7182){require(b.materialAt(300,78,362).orElse(null)==Material.LIGHT&&b.materialAt(300,79,362).orElse(null)==Material.FRAME&&b.materialAt(300,80,362).orElse(null)==Material.WALL,"actual failed upper fixture/cube/masonry pair, no native capacity claim");}
        checkLampGuards();System.out.println("upper-lamp-hangers seed="+seed+" floorLIGHT="+floorCount+" upperLIGHT="+upperCount+" newHangers="+changed+" oldGroundedColumns=198 oldColumnCells=1386 compositeAIRtoFRAME=1410 old52Projection=true native_capacity_proven=false");
    }
    private static void unsupported(Runnable mutation){boolean rejected=false;try{mutation.run();}catch(UnsupportedOperationException expected){rejected=true;}require(rejected,"immutable index/list/view rejects mutation");}
    private static void nullRejected(Runnable mutation){boolean rejected=false;try{mutation.run();}catch(NullPointerException expected){rejected=true;}require(rejected,"original Map.copyOf/List.copyOf null-input rejection retained");}
    private static void checkPrivateIndex(MetropolisBlueprint b){
        // Independent reconstruction from GLOBAL phase-sorted records, not actual chunks/post rosters.
        Map<Long,List<Placement>> expected=new HashMap<>();for(var p:b.placements()){Box c=p.box();for(int z=Math.floorDiv(c.z0(),16);z<=Math.floorDiv(c.z1()-1,16);z++)for(int x=Math.floorDiv(c.x0(),16);x<=Math.floorDiv(c.x1()-1,16);x++)expected.computeIfAbsent(key(x,z),ignored->new ArrayList<>()).add(p);}
        Map<Long,List<Placement>> frozen=new HashMap<>();expected.forEach((k,v)->frozen.put(k,List.copyOf(v)));var old=Map.copyOf(frozen);
        List<MetropolisBlueprint.ChunkColumn> columns=old.keySet().stream().map(k->new MetropolisBlueprint.ChunkColumn((int)(k>>32),(int)(long)k)).sorted(Comparator.comparingInt(MetropolisBlueprint.ChunkColumn::z).thenComparingInt(MetropolisBlueprint.ChunkColumn::x)).toList();
        require(old.keySet().equals(b.columns().stream().map(c->key(c.x(),c.z())).collect(java.util.stream.Collectors.toSet())),"ENTIRE old private-index keyset equals actual columns");require(columns.equals(b.columns())&&old.size()==b.indexedColumns(),"complete observable column ordering TOTAL z/x and exact size");
        for(var c:columns)require(old.get(key(c.x(),c.z())).equals(b.chunk(c.x(),c.z()).placements()),"EVERY actual chunk has COMPLETE old ordered Placement list including duplicates");
        // Equal keys/ordered values plus unchanged reverse winner/Box.contains imply ALL XYZ queries.
        for(int x:new int[]{Integer.MIN_VALUE,-1875000,-33,-32,-1,0,1,31,32,1874999,Integer.MAX_VALUE})for(int z:new int[]{-1875000,-1,0,1,1874999})require(old.getOrDefault(key(x,z),List.of()).equals(b.chunk(x,z).placements()),"actual empty/signed/outside/C2-edge private chunk lookup");
        var p=new Placement("control/frame",new Box(-17,-48,-1,17,25,17),Material.FRAME);var air=new Placement("control/latest-air",new Box(-1,0,-1,2,24,2),Material.AIR);var glass=new Placement("control/glass",new Box(0,22,0,1,24,1),Material.GLASS);List<Placement> mutable=new ArrayList<>(List.of(p,air,glass,p));List<Placement> immutable=List.copyOf(mutable);Map<Long,List<Placement>> input=new HashMap<>();for(int n=-40;n<=40;n++){input.put(key(n,n),immutable);input.put(key(n,n+1),List.of(air,p,glass));input.put(key(n+1,n),List.of(glass,air,p));}input.put(key(Integer.MIN_VALUE,Integer.MAX_VALUE),immutable);input.put(key(Integer.MAX_VALUE,Integer.MIN_VALUE),immutable);
        var original=Map.copyOf(input);var actual=freezePrivateIndex(input);require(original.keySet().equals(actual.keySet()),"collision/negative/swapped/extreme packed-key sets identical");for(var entry:original.entrySet()){require(entry.getValue().equals(actual.get(entry.getKey())),"Long hash-collision tree-bin lookup retains ordered values/overlap/duplicates");for(int x:new int[]{-18,-17,-1,0,16,17})for(int y:new int[]{Integer.MIN_VALUE,-49,-48,0,22,24,25,Integer.MAX_VALUE})for(int z:new int[]{-2,-1,0,16,17})require(Objects.equals(foundationBefore(entry.getValue(),x,y,z),foundationBefore(actual.get(entry.getKey()),x,y,z)),"old/new synthetic exact winning Placement across allY/signed/half-open/overwrites");}
        long k=key(0,0);unsupported(()->actual.put(k,immutable));unsupported(()->actual.remove(k));unsupported(actual::clear);unsupported(()->actual.putAll(Map.of(k,immutable)));unsupported(()->actual.replace(k,immutable));unsupported(()->actual.compute(k,(key,value)->immutable));unsupported(()->actual.entrySet().iterator().next().setValue(immutable));unsupported(()->actual.keySet().remove(k));unsupported(()->actual.values().remove(immutable));unsupported(()->actual.entrySet().clear());unsupported(()->actual.keySet().clear());unsupported(()->actual.values().clear());unsupported(()->{var it=actual.entrySet().iterator();it.next();it.remove();});unsupported(()->{var it=actual.keySet().iterator();it.next();it.remove();});unsupported(()->{var it=actual.values().iterator();it.next();it.remove();});unsupported(()->actual.get(k).add(p));unsupported(()->actual.get(k).set(0,air));unsupported(()->actual.get(k).clear());
        input.clear();input.put(key(1000,1000),List.of(air));mutable.clear();mutable.add(glass);require(original.equals(actual),"outer defensive copy and already-copied immutable values do not alias either mutable input");
        Map<Long,List<Placement>> nullKey=new HashMap<>();nullKey.put(null,immutable);nullRejected(()->Map.copyOf(nullKey));nullRejected(()->freezePrivateIndex(nullKey));Map<Long,List<Placement>> nullValue=new HashMap<>();nullValue.put(k,null);nullRejected(()->Map.copyOf(nullValue));nullRejected(()->freezePrivateIndex(nullValue));nullRejected(()->List.copyOf(Arrays.asList(p,null)));
        // get(null) generic semantics differ, but all private production lookup keys are packed primitives.
        System.out.println("private_index_proof complete_keys_ordered_lists=true total_columns_order=true immutable_defensive_collision_null_controls=true generic_null_query_not_in_valid_domain=true");
    }
    private static void requireOriginalIndex(Map<Long,List<Placement>> reference,Map<Long,List<Placement>> actual){require(reference.keySet().equals(actual.keySet()),"complete independent original index KEYS equality");for(var entry:reference.entrySet())require(entry.getValue().equals(actual.get(entry.getKey())),"complete independent original index ORDERED Placement list equality including duplicates");}
    private static void checkQueryIndexes(MetropolisBlueprint b,MetropolisBlueprint previous){
        var reference=referenceOriginalIndex(b);requireOriginalIndex(reference,originalIndex(b));
        // Equal keys + ordered Placement lists, with byte-identical beforePiers/Box.contains,
        // prove identical winners/booleans for ALL integer x/y/z, not sampled coordinates.
        for(var col:b.columns()){
            int x=col.x()*16,z=col.z()*16;var raw=b.chunk(col.x(),col.z()).placements();var cached=actualRoles(b,x,z);
            require(cached.roof().equals(raw.stream().filter(p->p.id().contains("/roof-load-post/")).toList()),"ALL actual chunk roof-role ordered list equality");require(cached.colonnade().equals(raw.stream().filter(p->p.id().contains("/monitor-colonnade/")).toList()),"ALL actual chunk colonnade-role ordered list equality");require(cached.shed().equals(raw.stream().filter(p->p.id().contains("/shed-bearing/")).toList()),"ALL actual chunk shed-role ordered list equality");
            for(int y:new int[]{-49,-48,320}){require(roofPostAt(b,x,y,z)==raw.stream().anyMatch(p->p.id().contains("/roof-load-post/")&&p.box().contains(x,y,z)),"actual canonical roof query Y boundary equality");require(colonnadeAt(b,x,y,z)==raw.stream().anyMatch(p->p.id().contains("/monitor-colonnade/")&&p.box().contains(x,y,z)),"actual canonical colonnade query Y boundary equality");require(shedAt(b,x,y,z)==raw.stream().anyMatch(p->p.id().contains("/shed-bearing/")&&p.box().contains(x,y,z)),"actual canonical shed query Y boundary equality");}
        }
        if(previous!=null){int x=previous.layout().center().x(),z=previous.layout().center().z();requireOriginalIndex(referenceOriginalIndex(previous),originalIndex(previous));var first=actualRoles(previous,x,z);actualRoles(b,x,z);require(first.equals(actualRoles(previous,x,z)),"actual role owner previous/current/previous, no alias/stale index");requireOriginalIndex(reference,originalIndex(b));}
        for(int x:new int[]{-33,-32,-1,0,15,16,Integer.MIN_VALUE,Integer.MAX_VALUE}){var raw=b.chunk(Math.floorDiv(x,16),Math.floorDiv(x,16)).placements();require(actualRoles(b,x,x).equals(filterActualRoles(raw)),"actual cache signed/outside chunk lookup including empty lists");}
        List<Placement> inputs=new ArrayList<>();String[] ids={"prefix/roof-load-post/x","prefix/monitor-colonnade/x","prefix/shed-bearing/x","not/roof-load-postish/x","not/monitor-colonnadeish/x","not/shed-bearingish/x"};for(String id:ids)for(Material m:new Material[]{Material.FRAME,Material.AIR,Material.GLASS})inputs.add(new Placement(id,new Box(-17,-48,-1,17,25,17),m));inputs.add(inputs.get(0));
        for(int order=0;order<2;order++){if(order>0)Collections.reverse(inputs);var roles=filterActualRoles(inputs);for(int role=0;role<3;role++){String namespace=new String[]{"/roof-load-post/","/monitor-colonnade/","/shed-bearing/"}[role];var actual=List.of(roles.roof(),roles.colonnade(),roles.shed()).get(role);require(actual.equals(inputs.stream().filter(p->p.id().contains(namespace)).toList()),"role namespaces/material independence/overlap/duplicate/order exact lists");for(int x:new int[]{-18,-17,-16,-1,0,15,16,17})for(int y:new int[]{Integer.MIN_VALUE,-49,-48,-47,24,25,26,Integer.MAX_VALUE})for(int z:new int[]{-2,-1,0,16,17})require(actualAt(actual,x,y,z)==inputs.stream().anyMatch(p->p.id().contains(namespace)&&p.box().contains(x,y,z)),"full3D role query half-open XYZ/signed/fullY/AIR-FRAME-GLASS/duplicates equality");}}
        originals.clear(); // Proof-only old cache never enters any canonical hot cell loop.
        System.out.println("query_index_proof all_original_keys_ordered_lists=true all_actual_role_chunks=true winner_and_contains_unchanged=true all_coordinates_by_invariant=true");
    }
    private static Placement foundationBefore(List<Placement> ps,int x,int y,int z) {for(int i=ps.size()-1;i>=0;i--)if(ps.get(i).box().contains(x,y,z))return ps.get(i);return null;}
    private static void checkFoundations(MetropolisBlueprint b,Map<Long,List<Box>> originalMasks,long seed) {
        Map<Long,List<Box>> guards=new HashMap<>();originalMasks.forEach((k,v)->guards.put(k,new ArrayList<>(v)));
        for(var p:b.placements())if(p.material()==Material.AIR)index(guards,p.box());
        Map<String,Placement> actual=new HashMap<>();for(var p:b.placements())if(p.id().contains("/foundation-pile/"))require(actual.put(p.id(),p)==null,"unique foundation pile IDs");
        Set<String> expected=new HashSet<>();long candidate=0,eligible=0,refused=0,identical=0,changed=0,maxHeight=0;
        for(var parcel:b.layout().parcels()) {
            Box c=parcel.bounds();for(int z=c.z0();z<c.z1();z+=4)for(int x=c.x0();x<c.x1();x+=4) {
                candidate++;boolean allowed=true;long delta=0;
                var ps=b.chunk(Math.floorDiv(x,16),Math.floorDiv(z,16)).placements().stream().filter(p->!p.id().contains("/foundation-pile/")&&!p.id().contains("/monitor-stanchion/")).toList();
                for(int y=-48;y<c.y0();y++) {
                    if(protectedAt(guards,x,y,z))allowed=false;
                    var prior=foundationBefore(ps,x,y,z);
                    if(prior!=null&&(fixture(prior)||!structural(prior.material())))allowed=false;
                    if(prior==null||prior.material()!=Material.FRAME){delta++;for(var piece:b.pieces())if(!piece.id().equals(parcel.id())&&piece.bounds().contains(x,y,z))allowed=false;}
                }
                if(!allowed){refused++;continue;}eligible++;if(delta==0){identical++;continue;}
                String id=parcel.id()+"/foundation-pile/"+x+"/"+z;expected.add(id);var p=actual.get(id);
                require(p!=null&&p.material()==Material.FRAME&&p.box().equals(new Box(x,-48,z,x+1,c.y0(),z+1)),"complete unfragmented ground-to-UNDER-base foundation roster");
                maxHeight=Math.max(maxHeight,c.y0()+48);changed+=delta;
                for(int y=-48;y<c.y0();y++)require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"actual whole foundation continuity including cap Ybase-1");
                require(b.materialAt(x,c.y0(),z).orElse(null)==Optional.ofNullable(foundationBefore(ps,x,c.y0(),z)).map(Placement::material).orElse(null),"base floor unchanged, never replaced with steel");
            }
        }
        require(actual.keySet().equals(expected),"exact eligible/nonidentical foundation roster, no extras");
        require(candidate==eligible+refused&&eligible==identical+actual.size(),"complete candidate/eligible/refused/identical accounting");
        if(seed==7182){require(actual.size()==1418&&changed==156758&&identical==1398,"independent known seed7182 foundation inventory");require(b.materialAt(288,64,322).orElse(null)==Material.WALL&&b.materialAt(288,65,322).orElse(null)==Material.AIR,"failed root floor/body unmodified");for(int y=-48;y<64;y++)require(b.materialAt(288,y,322).orElse(null)==Material.FRAME,"root actual full grounded steel bearing");}
        // Destructive negatives call the actual production guard. These are
        // synthetic challenges, NOT fabricated real-corpus refused candidates.
        var parcel=b.layout().parcels().get(0);Box c=parcel.bounds();int x=c.x0(),z=c.z0(),y=c.y0()-2;Box cell=new Box(x,y,z,x+1,y+1,z+1);
        require(MetropolisBlueprint.foundationAxisClear(parcel,x,z,List.of(),List.of(),List.of()),"unoccupied whole grounded pile positive control");
        for(String tag:List.of("/interior/lower-room","/port","/walk-body","/public-standing","/fixture-access"))require(!MetropolisBlueprint.foundationAxisClear(parcel,x,z,List.of(),List.of(),List.of(cell)),"actual predicate synthetic protected mask negative "+tag);
        for(var p:List.of(new Placement("lower/interior/0",cell,Material.AIR),new Placement("lower/furnish/BE",cell,Material.FRAME),new Placement("crafting-fixture",cell,Material.CRAFTING_TABLE),new Placement("lower/hull-window",cell,Material.GLASS),new Placement("lower/water",cell,Material.SEA_WATER)))require(!MetropolisBlueprint.foundationAxisClear(parcel,x,z,List.of(p),List.of(),List.of()),"actual predicate synthetic material/BE/AIR negative "+p.id());
        var other=new MetropolisBlueprint.Piece("other/lower-public-hull","control",cell,List.of(),List.of(),List.of());
        require(!MetropolisBlueprint.foundationAxisClear(parcel,x,z,List.of(new Placement("hull",cell,Material.WALL)),List.of(other),List.of()),"actual predicate other-piece hull changed cell negative");
        require(!MetropolisBlueprint.foundationAxisClear(parcel,x+1,z,List.of(),List.of(),List.of()),"actual predicate off-grid negative");
        System.out.println("seed="+seed+" foundation_candidates="+candidate+" eligible="+eligible+" refused="+refused+" identical_FRAME="+identical+" new_piles="+actual.size()+" actual_changed_cells="+changed+" max_height="+maxHeight+" max_self_weight="+(maxHeight*8000)+" synthetic_controls=true native_acceptance=false");
    }
    private static boolean intersects(Box a,Box c) {return a.x0()<c.x1()&&a.x1()>c.x0()&&a.y0()<c.y1()&&a.y1()>c.y0()&&a.z0()<c.z1()&&a.z1()>c.z0();}
    private static void checkStairSupports(MetropolisBlueprint b,Map<Long,List<Box>> originalMasks,long seed) {
        List<Placement> added=b.placements().stream().filter(p->p.id().contains("/stair-load-post/")||p.id().endsWith("/stair-stringer")).toList();
        List<Placement> monitorPosts=b.placements().stream().filter(p->p.id().contains("/monitor-stanchion/")||p.id().contains("/monitor-colonnade/")||p.id().contains("/shed-bearing/")).toList();
        require(!added.isEmpty()&&!b.stairClearanceSources().isEmpty(),"real stair bearing architecture exists");
        int posts=0,rails=0,refused=0;Set<String> unique=new HashSet<>(),expectedPosts=new HashSet<>();
        for(var parcel:b.layout().parcels())if(parcel.floors()>1) {
            Box c=parcel.bounds();int z=(c.z0()+c.z1()-1)/2+7,first=c.x0()+3,last=c.x0()+parcel.floorHeight()+2;
            Set<Box> own=new HashSet<>();for(var source:b.stairClearanceSources())if(source.id().startsWith(parcel.id()+"/stair-clearance/")){own.add(source.box());for(var panel:b.placements())if(panel.id().startsWith(source.id()+"/panel/"))own.add(panel.box());}
            List<Box> bodies=b.placements().stream().filter(p->p.id().startsWith(parcel.id()+"/")&&((p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer"))||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))).map(p->new Box(p.box().x0(),p.box().y1(),p.box().z0(),p.box().x1(),p.box().y1()+2,p.box().z1())).toList();
            for(int x=c.x0();x<c.x1();x++) {
                if(x<first||x>last||!(x==first||x==last||Math.floorMod(x-c.x0(),4)==0))continue;
                boolean allowed=true;
                for(int y=-48;y<c.y1();y++) {
                    for(Box mask:originalMasks.getOrDefault(key(Math.floorDiv(x,16),Math.floorDiv(z,16)),List.of()))if(!own.contains(mask)&&mask.contains(x,y,z))allowed=false;
                    for(Box body:bodies)if(body.contains(x,y,z))allowed=false;
                    var ps=originalChunk(b,x,z);Placement prior=null;for(int i=ps.size()-1;i>=0;i--)if(ps.get(i).box().contains(x,y,z)){prior=ps.get(i);break;}
                    if(prior==null){if(y>=c.y0())allowed=false;}
                    else if(fixture(prior)||(!structural(prior.material())&&!(prior.material()==Material.AIR&&(prior.id().contains("/interior/")||prior.id().startsWith(parcel.id()+"/stair-clearance/")))))allowed=false;
                }
                if(allowed)expectedPosts.add(parcel.id()+"/stair-load-post/"+x+"/"+z);else refused++;
            }
        }
        for(var support:added) {
            Box c=support.box();require(unique.add(support.id())&&support.material()==Material.FRAME&&c.x1()-c.x0()==1&&c.z1()-c.z0()==1,"unique one-wide structural stair support");
            if(support.id().contains("/stair-load-post/")){posts++;require(c.y0()==-48,"no floating stair post");}else{rails++;require(c.y1()-c.y0()==1,"single-height sloping rail cell");}
            for(int y=c.y0();y<c.y1();y++) {
                require(b.materialAt(c.x0(),y,c.z0()).orElse(null)==Material.FRAME,"actual continuous final stair support");
                for(var piece:b.pieces())for(var mask:piece.clearance())require(!mask.contains(c.x0(),y,c.z0()),"refined clearance never overlaps support");
                for(var room:b.rooms()){Point s=room.standing();require(s.x()!=c.x0()||s.z()!=c.z0()||y<s.y()||y>=s.y()+2,"all public standing retained");}
            }
        }
        for(var source:b.stairClearanceSources()) {
            Box c=source.box();var panels=b.placements().stream().filter(p->p.id().startsWith(source.id()+"/panel/")).toList();
            require(!panels.isEmpty(),"stair clearance not erased");
            String owner=source.id().substring(0,source.id().indexOf("/stair-clearance/"));
            var piece=b.pieces().stream().filter(p->p.id().equals(owner)).findFirst().orElseThrow();
            for(var panel:panels)require(piece.clearance().contains(panel.box()),"actual Piece.clearance matches every re-authored AIR panel");
            for(int z=c.z0();z<c.z1();z++)for(int y=c.y0();y<c.y1();y++)for(int x=c.x0();x<c.x1();x++) {
                int containing=0;for(var p:panels)if(p.box().contains(x,y,z))containing++;
                boolean support=false;for(var p:added)if(p.box().contains(x,y,z))support=true;
                for(var p:monitorPosts)if(p.box().contains(x,y,z))support=true;
                require(containing==(support?0:1),"exact owned AIR subtraction only support cells, no holes/overlap");
                if(!support)require(b.materialAt(x,y,z).orElse(null)==baseline(b,x,y,z),"all other stair shaft winning cells unchanged");
            }
        }
        for(var parcel:b.layout().parcels()) {
            int z=(parcel.bounds().z0()+parcel.bounds().z1()-1)/2+7;
            var postsHere=added.stream().filter(p->p.id().startsWith(parcel.id()+"/stair-load-post/")).toList();
            for(var p:postsHere)require(p.box().z0()==z&&p.box().y1()==parcel.bounds().y1(),"outer flight edge whole parcel-height bearing");
            for(var step:b.placements())if(step.id().startsWith(parcel.id()+"/stair/")&&step.material()==Material.STEP_EAST) {
                require(added.stream().anyMatch(p->p.id().equals(step.id()+"/stair-stringer")&&p.box().x0()==step.box().x0()&&p.box().y0()==step.box().y0()&&p.box().z0()==z),"complete same-height outer stringer roster");
                require(postsHere.stream().anyMatch(p->Math.abs(p.box().x0()-step.box().x0())<=4),"all flights served by finite ground post spacing");
            }
            for(var p:b.placements())if(p.id().startsWith(parcel.id()+"/")&&(p.id().contains("/stair/")&&!p.id().endsWith("/stair-stringer")||p.id().contains("/stair-landing/")||p.id().contains("/next-flight-approach/"))) {
                Box c=p.box(),body=new Box(c.x0(),c.y1(),c.z0(),c.x1(),c.y1()+2,c.z1());
                require(added.stream().noneMatch(s->intersects(s.box(),body)),"ALL flight/landing/approach two-high body union retained");
            }
        }
        require(added.stream().filter(p->p.id().contains("/stair-load-post/")).map(Placement::id).collect(java.util.stream.Collectors.toSet()).equals(expectedPosts),"complete independent eligible/refused stair post roster");
        require(refused>0,"hard-negative candidates refused rather than split");
        if(seed==7182){require(b.materialAt(258,68,331).orElse(null)==Material.FRAME,"critical flight has outer same-level steel rail");require(b.materialAt(258,67,329).orElse(null)==Material.AIR,"critical lower-flight void NOT filled");}
        System.out.println("seed="+seed+" stair_ground_posts="+posts+" stair_stringer_cells="+rails+" original_stair_panels="+b.stairClearanceSources().size());
    }
    private static void checkSuitePartitions(MetropolisBlueprint b,long seed) {
        int walls=0,doors=0,gaps=0,grounded=0,carved=0;
        for(var cut:b.placements())if(cut.id().contains("/partition-service-gap/")) {
            Box c=cut.box();String wallId=cut.id().substring(0,cut.id().indexOf("/partition-service-gap/"));
            var wall=b.placements().stream().filter(p->p.id().equals(wallId)).findFirst().orElseThrow();
            require(cut.material()==Material.AIR&&c.y0()==wall.box().y1()&&c.y1()==c.y0()+1&&c.z0()==wall.box().z0()&&c.z1()==c.z0()+1&&c.x0()>=wall.box().x0()&&c.x1()<=wall.box().x1(),"selective cut only newly exposed suite-wall service row");
            for(int x=c.x0();x<c.x1();x++) {
                carved++;Placement old=null;var ps=originalChunk(b,x,c.z0());
                for(int i=ps.size()-1;i>=0;i--)if(ps.get(i).box().contains(x,c.y0(),c.z0())){old=ps.get(i);break;}
                require(old!=null&&old.material()==Material.FRAME&&old.id().contains("/frontage/")&&old.id().contains("/rib/"),"only obsolete original frontage rib stubs removed");
                require(ps.indexOf(old)<ps.indexOf(wall),"original full-height suite-wall would have overwritten stub");
                require(b.materialAt(x,c.y0(),c.z0()).orElse(null)==Material.AIR,"selected obsolete rib now AIR");
            }
        }
        for(var parcel:b.layout().parcels())if(parcel.purpose()==MetropolisLayout.Purpose.HOUSING) {
            Box bounds=parcel.bounds();require(parcel.floorHeight()>=7,"housing supports 3-high doors plus lintel/service separation");
            int mid=(bounds.z0()+bounds.z1()-1)/2;
            for(int f=0;f<parcel.floors();f++)for(int side:new int[]{-1,1}) {
                int fy=bounds.y0()+f*parcel.floorHeight(),z=mid+side*3;
                String id=parcel.id()+"/program/"+f;
                var wall=b.placements().stream().filter(p->p.id().equals(id+"/suite-wall/"+side)).findFirst().orElseThrow();walls++;
                require(wall.material()==Material.PALE_INFILL&&wall.box().equals(new Box(bounds.x0()+1,fy+1,z,bounds.x1()-1,fy+parcel.floorHeight()-2,z+1)),"only housing partition height coordinated with coffer");
                for(int x:new int[]{bounds.x0()+4,bounds.x1()-7}) {
                    final String doorId=id+"/suite-door/"+side+"/"+x;
                    var door=b.placements().stream().filter(p->p.id().equals(doorId)).findFirst().orElseThrow();doors++;
                    require(door.material()==Material.AIR&&door.box().equals(new Box(x,fy+1,z,x+3,fy+4,z+1)),"exact original 3x3 doorway aperture retained");
                    for(int dx=0;dx<3;dx++) {
                        for(int y=fy+1;y<=fy+3;y++)require(b.materialAt(x+dx,y,z).orElse(null)==Material.AIR,"all doorway headroom retained");
                        require(b.materialAt(x+dx,fy+4,z).orElse(null)==Material.PALE_INFILL||b.materialAt(x+dx,fy+4,z).orElse(null)==Material.FRAME,"lintel remains above door");
                    }
                }
                for(int x=bounds.x0()+1;x<bounds.x1()-1;x++) {
                    int gap=fy+parcel.floorHeight()-2;Material m=b.materialAt(x,gap,z).orElse(null);gaps++;
                    require(m==Material.AIR||m==Material.FRAME,"nonbearing partition service gap remains AIR or real grounded column");
                    if(m==Material.FRAME) {grounded++;for(int y=-48;y<=gap;y++)require(b.materialAt(x,y,z).orElse(null)==Material.FRAME,"gap FRAME exception is actual continuous grounded post seed="+seed+" at="+x+","+gap+","+z+" firstbreak="+y);}
                }
            }
        }
        require(walls>0&&doors==walls*2&&gaps>0,"complete housing suite corpus checked");
        if(seed==7182){require(b.materialAt(484,133,321).orElse(null)==Material.AIR,"actual crushed suite lintel location becomes service AIR");require(b.materialAt(484,132,321).orElse(null)==Material.PALE_INFILL,"lintel below service gap retained");for(int y=129;y<=131;y++)require(b.materialAt(484,y,321).orElse(null)==Material.AIR,"actual suite door unchanged");require(b.materialAt(484,128,321).orElse(null)!=Material.AIR,"suite floor retained");}
        require(carved==4,"complete known exposed-rib regression corpus per seed");
        if(seed==0)require(b.materialAt(584,133,337).orElse(null)==Material.AIR,"revealed obsolete rib regression now service AIR");
        System.out.println("seed="+seed+" suite_walls="+walls+" exact_doors="+doors+" service_gap_cells="+gaps+" grounded_exceptions="+grounded+" obsolete_rib_cells_carved="+carved);
    }
    private static void check(long seed) {
        MetropolisBlueprint previous=originalOwner; // One transient owner-switch control, never retained in caches.
        clearQueryIndexes();
        preColonnade.clear(); // Bound reconstructed stage indexes to this seed.
        preShed.clear();
        checkGlassCacheMutations();
        checkIndexMutations();
        var planner=new MetropolisPlanner(seed);var b=planner.blueprint(0,0);
        checkQueryIndexes(b,previous);previous=null;
        checkAtriumUnderpin(b,seed);
        checkGalleryColonnade(b,seed);
        checkUpperLampHangers(b,seed);
        checkPrivateIndex(b);
        var ridges=MetropolisBlueprint.loadingShedRidges(b.placements());for(var parcel:b.layout().parcels())require(b.placements().stream().filter(p->p.id().startsWith(parcel.id()+"/roof/loading_shed/ridge/")&&p.material()==Material.FRAME&&p.box().y0()==parcel.bounds().y1()+1).toList().equals(ridges.stream().filter(p->p.id().startsWith(parcel.id()+"/roof/loading_shed/ridge/")&&p.material()==Material.FRAME&&p.box().y0()==parcel.bounds().y1()+1).toList()),"necessary global ridge prefilter retains exact per-parcel ordered candidates");
        checkSuitePartitions(b,seed);
        Map<Long,List<Box>> masks=new HashMap<>();
        for(var piece:b.pieces()) for(Box c:piece.clearance())index(masks,c);
        // Old piers/coffers/crowns are checked against their original pre-stair
        // reservation union, reconstructed from immutable authored sources.
        for(var p:b.stairClearanceSources())index(masks,p.box());
        for(var p:b.colonnadePanelSources())index(masks,p.box());
        for(var p:b.shedPanelSources())if(p.material()==Material.AIR)index(masks,p.box());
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
        System.out.println("MetropolisSupportContracts PASS checks="+checks+" cells="+cells+" joist_runs="+joists+" brackets="+brackets+" lamps="+lamps+" pier_axes="+piers+" pier_cells="+pierCells+" eligible_centers="+eligibleCenters+" fixture_access_cells="+accessCells+" secondary_axes="+secondaryAxes+" midpoint_candidates="+secondaryCandidates+" midpoint_refused_or_primary="+secondaryRefused+" native_physics_acceptance=false");
    }
}
