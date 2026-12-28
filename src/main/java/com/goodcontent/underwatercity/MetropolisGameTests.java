package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.*;
import static com.goodcontent.underwatercity.planning.CityPlanner.*;
import com.mojang.datafixers.util.Either;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** v12 ONLY. Forced collision fixtures never masquerade as ordinary player loading. */
@PrefixGameTestTemplate(false)
public final class MetropolisGameTests {
    public static final ResourceKey<Level> DIMENSION=HarnessCommands.DIMENSION;
    public static final String TEST_ID="metropolisgametests.metropolisgenerationcontract";
    private MetropolisGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=24000,batch="metropolis-v12")
    public static void metropolisGenerationContract(GameTestHelper helper) {
        String scenario=System.getProperty("abyssal.metropolisScenario","structure");
        if("none".equals(scenario)) scenario="structure";
        ResourceKey<Level> removed=ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath(AbyssalCityMod.ID,"metropolis_preview"));
        if(helper.getLevel().getServer().getLevel(removed)!=null) { helper.fail("Removed preview dimension is still loaded"); return; }
        var world=helper.getLevel().getServer().getLevel(DIMENSION);
        if(world==null||!(world.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator)) { helper.fail("Real v12 metropolis dimension/generator missing"); return; }
        String seed=System.getProperty("abyssal.expectedSeed");
        if(seed==null||world.getSeed()!=Long.parseLong(seed)) { helper.fail("Actual v12 world seed differs from declared fixture seed"); return; }
        if(!world.getForcedChunks().isEmpty()) { helper.fail("Fresh v12 fixture already has forced chunks"); return; }
        try {
            var requested=AuthoredPaletteSpec.Profile.parse(System.getProperty("abyssal.paletteProfile","vanilla_core"));
            var actual=((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).paletteProfile();
            if(actual!=requested)throw new IllegalStateException("Persisted generator palette differs from requested runtime profile");
            AuthoredPaletteNativeContracts.verify(actual);
            verifyCanonicalIdentity(world);
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_PALETTE profile={} version=12 seed={} verified=true",System.getProperty("abyssal.paletteProfile","vanilla_core"),world.getSeed());
        }catch(RuntimeException failure){helper.fail(failure.toString());return;}
        switch(scenario) {
            case "collision" -> new CollisionFixture(helper,world).start();
            case "structure" -> MetropolisStructuralChecks.run(helper,world);
            case "bootstrap" -> {
                if(world.getChunkSource().getLoadedChunksCount()!=0) { helper.fail("Ordinary-loading bootstrap already generated/loaded v12 chunks"); return; }
                log("scenario=bootstrap version=12 seed="+world.getSeed()+" loaded_chunks=0 forced_chunks=0 explicit_full_requests=0"); helper.succeed();
            }
            case "restart-write", "restart-read" -> restart(helper,world,scenario);
            default -> helper.fail("Unknown metropolis scenario "+scenario);
        }
    }
    private static void verifyCanonicalIdentity(ServerLevel world) {
        var generator=(MetropolisChunkGenerator)world.getChunkSource().getGenerator();
        var ops=RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,world.registryAccess());
        var encoded=MetropolisChunkGenerator.CODEC.encodeStart(ops,generator).result()
            .orElseThrow(()->new IllegalStateException("Cannot serialize canonical generator")).getAsJsonObject();
        if(encoded.get("generator_version").getAsInt()!=12
                ||!encoded.get("palette_profile").getAsString().equals(generator.paletteProfile().id()))
            throw new IllegalStateException("Canonical generator did not persist v12 and resolved palette");
        var decoded=MetropolisChunkGenerator.CODEC.parse(ops,encoded).result()
            .orElseThrow(()->new IllegalStateException("Cannot decode persisted canonical generator"));
        if(decoded.paletteProfile()!=generator.paletteProfile()) throw new IllegalStateException("Palette changed on decode");
        var wrong=encoded.deepCopy();wrong.addProperty("generator_version",11);
        boolean rejected;
        try { rejected=MetropolisChunkGenerator.CODEC.parse(ops,wrong).result().isEmpty(); }
        catch(IllegalArgumentException expected) { rejected=true; }
        if(!rejected) throw new IllegalStateException("Legacy generator version was accepted by Metropolis");
        var command=world.getServer().getCommands().getDispatcher().getRoot().getChild("abyssal");
        if(Boolean.getBoolean("abyssal.harness")&&(command==null||command.getChild("enter")==null
                ||command.getChild("inspect")==null||command.getChild("preview")!=null))
            throw new IllegalStateException("Canonical harness command surface differs");
    }
    private static void log(String message) { com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS {} dimension={}",message,DIMENSION.location()); }
    private record WalkCase(String id,Box bounds,Point start,List<Point> targets,boolean spine,boolean dryOnly) {
        WalkCase(String id,Box bounds,Point start,List<Point> targets,boolean spine){this(id,bounds,start,targets,spine,false);}
    }
    private record Node(int hx,int hy,int hz) { Vec3 feet() { return new Vec3(hx*.5,hy*.5,hz*.5); } }
    private static Node node(Point p) { return new Node(p.x()*2+1,p.y()*2,p.z()*2+1); }
    private static final class ShapeWalk {
        final ServerLevel world; final WalkCase test; final ArrayDeque<Node> queue=new ArrayDeque<>();
        final Set<Node> seen=new HashSet<>(),remaining=new HashSet<>(); final Map<Node,Boolean> standCache=new HashMap<>();
        long queries; int visits;
        ShapeWalk(ServerLevel world,WalkCase test) {
            this.world=world;this.test=test;
            for(Point p:test.targets) remaining.add(node(p));
            Node start=node(test.start);
            if(!stand(start)) throw new IllegalStateException("Native collision start not standable: "+test.id+" "+start);
            queue.add(start);seen.add(start);
        }
        boolean loaded(AABB body) {
            // Include the collision iterator's boundary cells. Never request missing chunks.
            for(int z=Math.floorDiv((int)Math.floor(body.minZ)-1,16);z<=Math.floorDiv((int)Math.floor(body.maxZ)+1,16);z++)
                for(int x=Math.floorDiv((int)Math.floor(body.minX)-1,16);x<=Math.floorDiv((int)Math.floor(body.maxX)+1,16);x++)
                    if(world.getChunkSource().getChunkNow(x,z)==null) return false;
            return true;
        }
        boolean clear(AABB body) {
            queries++;
            return loaded(body)&&!world.getBlockCollisions(null,body).iterator().hasNext();
        }
        AABB body(Node n) { Vec3 v=n.feet();return new AABB(v.x-.3,v.y+.001,v.z-.3,v.x+.3,v.y+1.799,v.z+.3); }
        boolean dry(Node n) {
            AABB body=body(n);if(!loaded(body))return false;
            for(int y=(int)Math.floor(body.minY);y<=(int)Math.floor(body.maxY);y++)
                for(int z=(int)Math.floor(body.minZ);z<=(int)Math.floor(body.maxZ);z++)
                    for(int x=(int)Math.floor(body.minX);x<=(int)Math.floor(body.maxX);x++)
                        if(!world.getFluidState(new BlockPos(x,y,z)).isEmpty())return false;
            return true;
        }
        boolean stand(Node n) {
            return standCache.computeIfAbsent(n,key->{
                Vec3 v=key.feet();Box b=test.bounds;
                if(v.x<b.x0()||v.x>=b.x1()||v.z<b.z0()||v.z>=b.z1()||v.y<=b.y0()||v.y>=b.y1()) return false;
                if(!clear(body(key))||!dry(key)) return false;
                AABB support=new AABB(v.x-.29,v.y-.02,v.z-.29,v.x+.29,v.y+.001,v.z+.29);
                queries++;
                return loaded(support)&&world.getBlockCollisions(null,support).iterator().hasNext();
            });
        }
        boolean edge(Node from,Node to) {
            Vec3 a=from.feet(),b=to.feet(); double dy=b.y-a.y;
            // At most one vanilla half-step; no teleport/jump through a ceiling.
            if(dy>0) return clear(body(from).expandTowards(0,dy,0))&&clear(body(from).move(0,dy,0).expandTowards(b.x-a.x,0,b.z-a.z));
            return clear(body(from).expandTowards(b.x-a.x,0,b.z-a.z))&&clear(body(to).expandTowards(0,-dy,0));
        }
        boolean advance() {
            long began=System.nanoTime();int work=0;
            while(!queue.isEmpty()&&work++<64&&(work==1||System.nanoTime()-began<10_000_000L)) {
                Node n=queue.remove(); visits++;remaining.remove(n);
                if(remaining.isEmpty()) return true;
                if(visits>500000) throw new IllegalStateException("Native collision search exceeded bounded nodes: "+test.id);
                for(int[] delta:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) for(int dy:new int[]{0,1,-1}) {
                    Node next=new Node(n.hx+delta[0],n.hy+dy,n.hz+delta[1]);
                    if(!seen.contains(next)&&stand(next)&&edge(n,next)) {seen.add(next);queue.add(next);}
                }
            }
            if(queue.isEmpty()) throw new IllegalStateException("Native collision unreachable targets: "+test.id+" remaining="+remaining);
            return false;
        }
    }
    private static final class CollisionFixture {
        final GameTestHelper helper;final ServerLevel world;final List<WalkCase> cases=new ArrayList<>();
        final MetropolisFluidChecks fluid;
        final Set<ChunkPos> owned=new LinkedHashSet<>();
        final Map<ChunkPos,CompletableFuture<Either<ChunkAccess,ChunkHolder.ChunkLoadingFailure>>> pending=new LinkedHashMap<>();
        List<ChunkPos> requests=List.of();ShapeWalk walk;int index,requested,rooms,buildings,spines,publicPieces,authoredRooms,dryCursor,routeTargets;long delayUntil=-1,visits,queries;boolean done;
        CollisionFixture(GameTestHelper helper,ServerLevel world) {
            this.helper=helper;this.world=world;this.fluid=new MetropolisFluidChecks(world);
            var planner=(MetropolisPlanner)((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).planner();
            var b=planner.blueprint(0,0);authoredRooms=b.rooms().size();
            for(var parcel:b.layout().parcels()) {
                var targets=b.rooms().stream().filter(r->r.pieceId().equals(parcel.id())).map(MetropolisBlueprint.PublicRoom::standing).toList();
                if(targets.size()<parcel.floors()*3) throw new IllegalStateException("Missing authored occupied-room targets "+parcel.id());
                var piece=b.pieces().stream().filter(p->p.id().equals(parcel.id())).findFirst().orElseThrow();
                cases.add(new WalkCase(parcel.id(),enclose(piece.bounds(),parcel.entrance(),targets),parcel.entrance(),targets,false));
            }
            for(var shaft:b.layout().verticalShafts()) {
                var piece=b.pieces().stream().filter(p->p.purpose().equals("vertical-circulation")&&p.id().endsWith("/spine/"+shaft.x())).findFirst().orElseThrow();
                List<Point> targets=new ArrayList<>();for(int band:new int[]{0,64,128}) targets.add(new Point(shaft.x(),band+1,shaft.z()));
                targets.addAll(b.rooms().stream().filter(r->r.pieceId().equals(piece.id())).map(MetropolisBlueprint.PublicRoom::standing).toList());
                if(targets.size()!=4) throw new IllegalStateException("Spine needs actual outside surface destination "+piece.id());
                Box p=piece.bounds();Box bounds=new Box(p.x0(),p.y0(),shaft.z()-3,p.x1(),p.y1(),p.z1());
                cases.add(new WalkCase(piece.id(),bounds,new Point(shaft.x(),-31,shaft.z()),List.copyOf(targets),true));
            }
            Set<String> covered=new HashSet<>();for(var test:cases)covered.add(test.id);
            for(var entry:b.rooms().stream().collect(java.util.stream.Collectors.groupingBy(MetropolisBlueprint.PublicRoom::pieceId)).entrySet()) {
                if(covered.contains(entry.getKey()))continue;
                var piece=b.pieces().stream().filter(p->p.id().equals(entry.getKey())).findFirst().orElseThrow();
                if(piece.ports().isEmpty())throw new IllegalStateException("Public piece lacks outside-connected entrance port: "+piece.id());
                var floor=piece.ports().get(0).floor();Point start=new Point(floor.x(),floor.y()+1,floor.z());
                var targets=entry.getValue().stream().map(MetropolisBlueprint.PublicRoom::standing).toList();
                cases.add(new WalkCase(piece.id(),enclose(piece.bounds(),start,targets),start,targets,false));
            }
            if(cases.stream().mapToInt(c->c.targets.size()).sum()<b.rooms().size()+9)throw new IllegalStateException("Native walk cases omit authored public rooms");
            Set<Point> routePoints=new LinkedHashSet<>();
            for(var route:b.layout().routes())if(!route.kind().equals("stairs")) {
                int dx=Integer.compare(route.to().x(),route.from().x()),dz=Integer.compare(route.to().z(),route.from().z());
                int length=Math.abs(route.to().x()-route.from().x())+Math.abs(route.to().z()-route.from().z());
                for(int step=0;step<=length;step++)routePoints.add(new Point(route.from().x()+step*dx,route.from().y()+1,route.from().z()+step*dz));
            }
            var dryTargets=List.copyOf(routePoints);if(dryTargets.isEmpty())throw new IllegalStateException("Missing mandatory circulation");
            cases.add(new WalkCase(b.layout().id()+"/dry-routes",b.layout().bounds(),dryTargets.get(0),dryTargets,false,true));
        }
        static Box enclose(Box base,Point start,List<Point> targets) {
            int x0=Math.min(base.x0(),start.x()-1),z0=Math.min(base.z0(),start.z()-1),x1=Math.max(base.x1(),start.x()+2),z1=Math.max(base.z1(),start.z()+2);
            int y0=Math.min(base.y0(),start.y()-1),y1=Math.max(base.y1(),start.y()+3);
            for(Point p:targets){x0=Math.min(x0,p.x()-1);z0=Math.min(z0,p.z()-1);x1=Math.max(x1,p.x()+2);z1=Math.max(z1,p.z()+2);y0=Math.min(y0,p.y()-1);y1=Math.max(y1,p.y()+3);}
            return new Box(x0,y0,z0,x1,y1,z1);
        }
        void release() {
            try {fluid.close();} finally {for(var p:owned) world.setChunkForced(p.x,p.z,false);owned.clear();}
        }
        void fail(RuntimeException failure) {
            done=true;
            try {release();} catch(RuntimeException cleanup) {if(failure!=cleanup) failure.addSuppressed(cleanup);}
            helper.fail(failure.toString());
        }
        void start() {
            helper.onEachTick(()->{if(done)return;try {tick();}catch(RuntimeException failure){fail(failure);}});
            helper.runAtTickTime(23999,()->{if(!done)fail(new IllegalStateException("Bounded v12 collision fixture timed out at case "+index));});
        }
        void tick() {
            fluid.tick(helper.getTick());
            if(index==cases.size()) {
                if(buildings!=48||spines!=3||rooms!=authoredRooms+9||routeTargets==0||queries==0) throw new IllegalStateException("Incomplete v12 actual collision coverage");
                fluid.requireVerified();
                done=true;release();log("scenario=collision version=12 seed="+world.getSeed()+" fluid_control=true generated_source_interfaces="+MetropolisChunkGenerator.postprocessedSources(world)+" buildings="+buildings+" spines="+spines+" public_pieces="+publicPieces+" authored_rooms="+authoredRooms+" room_targets="+rooms+" visits="+visits+" shape_queries="+queries+" route_targets="+routeTargets+" minimum_settle_ticks=100 max_step=0.5 forced_fixture=true ordinary_loading=false owned_tickets=0");helper.succeed();return;
            }
            WalkCase test=cases.get(index);
            if(requests.isEmpty()) {
                Set<ChunkPos> need=new LinkedHashSet<>();Box b=test.bounds;
                if(test.dryOnly) {
                    for(Point p:test.targets)for(int z=(p.z()>>4)-1;z<=(p.z()>>4)+1;z++)for(int x=(p.x()>>4)-1;x<=(p.x()>>4)+1;x++)need.add(new ChunkPos(x,z));
                } else for(int z=Math.floorDiv(b.z0(),16)-1;z<=Math.floorDiv(b.z1()-1,16)+1;z++)for(int x=Math.floorDiv(b.x0(),16)-1;x<=Math.floorDiv(b.x1()-1,16)+1;x++)need.add(new ChunkPos(x,z));
                requests=List.copyOf(need);requested=0;
                log("stage=collision-case index="+index+" id="+test.id+" requested_chunks="+requests.size()+" max_in_flight=2");
            }
            var iterator=pending.entrySet().iterator();
            while(iterator.hasNext()) {var entry=iterator.next();if(entry.getValue().isDone()) {entry.getValue().join().left().orElseThrow();var cp=entry.getKey();if(!world.getForcedChunks().contains(cp.toLong())) {world.setChunkForced(cp.x,cp.z,true);owned.add(cp);}iterator.remove();}}
            while(pending.size()<2&&requested<requests.size()) {var cp=requests.get(requested++);pending.put(cp,world.getChunkSource().getChunkFuture(cp.x,cp.z,ChunkStatus.FULL,true));}
            if(requested<requests.size()||!pending.isEmpty())return;
            if(delayUntil<0) {
                if(index==0) {var loaded=requests.get(0);fluid.start(helper.getTick(),loaded.x,loaded.z);}
                delayUntil=helper.getTick()+100;
            }
            if(helper.getTick()<delayUntil)return;
            if(walk==null)walk=new ShapeWalk(world,test);
            boolean complete;
            if(test.dryOnly) {
                long began=System.nanoTime();int count=0;
                while(dryCursor<test.targets.size()&&count++<128&&(count==1||System.nanoTime()-began<10_000_000L)) {
                    Point p=test.targets.get(dryCursor++);if(!walk.stand(node(p)))throw new IllegalStateException("Wet/blocked/unsupported mandatory route after >=100ticks: "+p);
                }
                complete=dryCursor==test.targets.size();
            } else complete=walk.advance();
            if(complete) {
                if(!test.dryOnly)for(Point p:test.targets)if(!walk.dry(node(p)))throw new IllegalStateException("Uncontrolled public-room/route leak after settling: "+p);
                visits+=walk.visits;queries+=walk.queries;
                if(test.dryOnly)routeTargets+=test.targets.size();else {rooms+=test.targets.size();if(test.spine)spines++;else if(test.id.contains("/parcel-"))buildings++;else publicPieces++;}
                log("stage=collision-case-complete index="+index+" id="+test.id+" targets="+test.targets.size()+" visits="+walk.visits+" shape_queries="+walk.queries);
                release();walk=null;requests=List.of();delayUntil=-1;dryCursor=0;index++;
            }
        }
    }
    private static void restart(GameTestHelper helper,ServerLevel world,String scenario) {
        boolean write=scenario.equals("restart-write");Path path=Path.of("metropolis-restart.dat");CompoundTag tag;
        try {
            if(write) {
                if(Files.exists(path))throw new IllegalStateException("Refusing historical v12 restart marker");
                var planner=(MetropolisPlanner)((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).planner();
                var parcel=planner.blueprint(0,0).layout().parcels().get(0);var b=parcel.bounds();
                BlockPos edited=new BlockPos(b.x0()+2,b.y0(),b.z0()+2);
                tag=new CompoundTag();tag.putInt("version",12);tag.putLong("seed",world.getSeed());tag.putLong("edited",edited.asLong());
                tag.putString("dimension",world.dimension().location().toString());
                tag.putString("generator","underwater_city:metropolis");
                tag.putString("palette_profile",((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).paletteProfile().id());
                var authored=planner.blueprint(0,0).signs().get(0).position();
                tag.putLong("sign_pos",new BlockPos(authored.x(),authored.y(),authored.z()).asLong());
            } else {
                tag=NbtIo.readCompressed(path.toFile());
                if(tag.getInt("version")!=12||tag.getLong("seed")!=world.getSeed()
                        ||!tag.getString("dimension").equals(world.dimension().location().toString())
                        ||!tag.getString("generator").equals("underwater_city:metropolis")
                        ||!tag.getString("palette_profile").equals(((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).paletteProfile().id()))
                    throw new IllegalStateException("Metropolis restart dimension/generator/palette/seed/version mismatch");
            }
        } catch(Exception failure) {helper.fail(failure.toString());return;}
        BlockPos edited=BlockPos.of(tag.getLong("edited"));
        var future=world.getChunkSource().getChunkFuture(edited.getX()>>4,edited.getZ()>>4,ChunkStatus.FULL,true);boolean[] done={false};
        BlockPos signPos=BlockPos.of(tag.getLong("sign_pos"));
        var signFuture=world.getChunkSource().getChunkFuture(signPos.getX()>>4,signPos.getZ()>>4,ChunkStatus.FULL,true);
        helper.onEachTick(()->{if(done[0]||!future.isDone()||!signFuture.isDone())return;done[0]=true;try {
            var chunk=future.join().left().orElseThrow();
            var signChunk=signFuture.join().left().orElseThrow();
            if(!(signChunk.getBlockEntity(signPos) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign))
                throw new IllegalStateException("Restart wayfinding sign missing");
            if(write) {
                var original=chunk.getBlockState(edited);if(original.isAir()||original.is(Blocks.WATER))throw new IllegalStateException("v12 edit control is not original architecture");
                tag.putString("original",original.toString());
                BlockPos built=new BlockPos(edited.getX(),MIN_Y+1,edited.getZ());tag.putLong("built",built.asLong());
                BlockPos control=(edited.getX() & 15)==15 ? edited.west() : edited.east();
                tag.putLong("control",control.asLong());tag.putString("control_state",chunk.getBlockState(control).toString());
                if(chunk.getBlockState(control).isAir()||chunk.getBlockState(control).is(Blocks.WATER))throw new IllegalStateException("v12 intact architecture control missing");
                world.setBlock(edited,Blocks.AIR.defaultBlockState(),2);world.setBlock(built,Blocks.MAGENTA_CONCRETE.defaultBlockState(),2);
                if(!world.getBlockState(edited).isAir()||!world.getBlockState(built).is(Blocks.MAGENTA_CONCRETE))throw new IllegalStateException("v12 edit was not actually applied");
                sign.setText(sign.getText(true).setMessage(0,net.minecraft.network.chat.Component.literal("Restart persistence")),true);
                sign.setChanged();tag.put("sign_nbt",sign.saveWithFullMetadata());
                signChunk.setUnsaved(true);chunk.setUnsaved(true);world.getChunkSource().save(true);
                try(var output=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)) {NbtIo.writeCompressed(tag,output);}
            } else {
                if(!sign.saveWithFullMetadata().equals(tag.getCompound("sign_nbt")))
                    throw new IllegalStateException("Persisted sign text/NBT changed after restart");
                BlockPos built=BlockPos.of(tag.getLong("built")),control=BlockPos.of(tag.getLong("control"));
                if(!chunk.getPos().equals(new ChunkPos(built)) || !chunk.getPos().equals(new ChunkPos(control))
                        ||!chunk.getBlockState(edited).isAir()||!chunk.getBlockState(built).is(Blocks.MAGENTA_CONCRETE)
                        ||!chunk.getBlockState(control).toString().equals(tag.getString("control_state")))throw new IllegalStateException("v12 persisted edits/control reconstructed/lost after restart-from-copy");
            }
            log("scenario="+scenario+" version=12 seed="+world.getSeed()+" edited="+edited.asLong()+" built="+tag.getLong("built")+" persisted_edits=2 control_intact=true sign_persisted=true identity_persisted=true forced_fixture=true ordinary_loading=false");helper.succeed();
        }catch(Exception failure){helper.fail(failure.toString());}});
    }
}
