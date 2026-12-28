package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.*;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Ordinary native input journey. One entry teleport; NEVER writes subsequent positions/motion. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID,value=Dist.CLIENT)
public final class MetropolisJourneyHarness {
    private static final Gson JSON=new GsonBuilder().create();
    private static final Map<String,BufferedWriter> streams=new LinkedHashMap<>();
    private static volatile ServerLevel world;
    private static volatile UUID playerId;
    private static volatile List<MetropolisJourneyPlan.Goal> route=List.of();
    private static volatile boolean entered,finished;
    private static volatile int ackIndex=-1;
    private static int serverGoal; // Owned only by the integrated server thread.
    private static String mode,source,palette;
    private static Path out;
    private static long seed,startedNs,serverStartedNs,lastFrameNs,frameCount,serverCount,chunkCount,loads,unloads;
    private static int warmup,index,ticks,goalTicks,stall,forwardTicks,airborne,pathIndex,replan,boardAge,boards;
    private static boolean entryRequested,ackRequested,placementRequested,clientReady,previousPassenger;
    private static List<Vec3> path=List.of();
    private static Vec3 previousClient,previousServer;
    private static double distance;
    private static float health;
    private static UUID legCart;
    private static int initialWalkStat,initialRailStat;
    private MetropolisJourneyHarness() {}
    private static boolean enabled() {return Boolean.getBoolean("abyssal.harness")&&!System.getProperty("abyssal.metropolisJourney","").isEmpty();}
    private static JsonObject object() {return new JsonObject();}
    private static synchronized void append(String channel,JsonObject row) throws IOException {
        if(finished)return;
        streams.get(channel).write(JSON.toJson(row));streams.get(channel).newLine();
        if(channel.equals("server"))serverCount++;
        if(channel.equals("frames"))frameCount++;
        if(channel.equals("chunks"))chunkCount++;
        if((serverCount+frameCount+chunkCount)%100==0)for(var writer:streams.values())writer.flush();
    }
    private static void document(String name,JsonObject data) throws IOException {
        try(var writer=Files.newBufferedWriter(out.resolve(name+".json"),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){JSON.toJson(data,writer);}
    }
    private static JsonObject envelope() {
        var row=object();row.addProperty("schema",1);row.addProperty("mode",mode);row.addProperty("seed",seed);
        row.addProperty("generator_version",12);row.addProperty("palette_profile",palette);row.addProperty("source_sha256",source);
        row.addProperty("dimension","underwater_city:abyssal");return row;
    }
    private static void closeStreams() throws IOException {
        IOException failure=null;
        for(var writer:streams.values())try {writer.close();}catch(IOException error) {
            if(failure==null)failure=error;else if(failure!=error)failure.addSuppressed(error);
        }
        streams.clear();
        if(failure!=null)throw failure;
    }
    private static synchronized void fail(String message) {
        if(finished)return;finished=true;
        int observedIndex=ackIndex+1;
        com.mojang.logging.LogUtils.getLogger().error("ABYSSAL_METROPOLIS_JOURNEY_FAIL mode={} index={} reason={}",mode,observedIndex,message);
        try {closeStreams();}catch(IOException cleanup){com.mojang.logging.LogUtils.getLogger().error("Journey stream cleanup failed",cleanup);}
        try {if(out!=null){var row=envelope();row.addProperty("status","failed");row.addProperty("index",observedIndex);row.addProperty("reason",message);document("failure",row);}}catch(Exception ignored){com.mojang.logging.LogUtils.getLogger().error("Journey failure receipt write failed",ignored);}
        var mc=Minecraft.getInstance();mc.execute(()->{keys(mc,false,false);mc.stop();});
    }
    private static void keys(Minecraft mc,boolean forward,boolean shift) {
        mc.options.keyUp.setDown(forward);mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false);mc.options.keyShift.setDown(shift);mc.options.keySprint.setDown(false);
        if(forward)forwardTicks++;
    }
    private static Vec3 target(MetropolisJourneyPlan.Goal goal) {return new Vec3(goal.x(),goal.y(),goal.z());}
    private static boolean near(Vec3 p,Vec3 q,double radius) {return Math.abs(p.y-q.y)<.6&&Math.pow(p.x-q.x,2)+Math.pow(p.z-q.z,2)<radius*radius;}
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!enabled()||finished)return;
        try {clientTick();}catch(Exception error){fail(error.toString());}
    }
    private static void clientTick() throws Exception {
        var mc=Minecraft.getInstance();
        if(startedNs==0) {
            startedNs=System.nanoTime();mode=System.getProperty("abyssal.metropolisJourney");
            if(!Set.of("walk","rail").contains(mode)||!"false".equals(System.getProperty("java.net.preferIPv6Addresses")))throw new IllegalStateException("Invalid isolated journey mode/network scope");
            if(Boolean.getBoolean("abyssal.metropolisReview")||Boolean.getBoolean("abyssal.review")||Boolean.getBoolean("abyssal.traversal"))throw new IllegalStateException("Journey cannot share any relocation/capture harness");
        }
        if(System.nanoTime()-startedNs>(mode.equals("walk")?1800L:900L)*1_000_000_000L)throw new IllegalStateException("Bounded journey wall deadline");
        if(mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen&&mc.screen.getTitle().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental"))) {
            var buttons=mc.screen.children().stream().filter(c->c instanceof net.minecraft.client.gui.components.Button).map(c->(net.minecraft.client.gui.components.Button)c).filter(b->b.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_PROCEED)).toList();
            if(buttons.size()!=1)throw new IllegalStateException("Ambiguous native experimental confirmation");buttons.get(0).onPress();return;
        }
        if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        if(entered&&mc.screen!=null) {
            if(!clientReady&&mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen)return;
            throw new IllegalStateException("Unexpected ordinary journey screen");
        }
        if(mc.screen!=null)return;
        if(mc.options.gamma().get()>.500001||mc.player.hasEffect(MobEffects.NIGHT_VISION))throw new IllegalStateException("Journey forbids lighting/vision boost");
        if(!entryRequested) {
            if(++warmup<60)return;entryRequested=true;playerId=mc.player.getUUID();
            mc.getSingleplayerServer().execute(()->{try {enter();}catch(Exception error){fail(error.toString());}});return;
        }
        if(!entered||!mc.level.dimension().equals(MetropolisGameTests.DIMENSION))return;
        if(index>=route.size()){keys(mc,false,false);return;}
        if(!clientReady){if(!near(mc.player.position(),target(route.get(0)),1)||!LoadedWalkPath.received(mc.level,mc.player.blockPosition()))return;clientReady=true;}
        if(!mc.player.isAlive()||mc.player.getAbilities().flying||mc.player.getAbilities().mayfly||mc.player.isSpectator()||mc.player.noPhysics)throw new IllegalStateException("Real survival/default abilities violated");
        // Nominal ~1,012-block rail legs need >=2,530 ticks at vanilla's 0.4 blocks/tick cap.
        String action=route.get(index).kind();
        int waypointDeadline=action.equals("EAST")||action.equals("WEST")?4000:2400;
        if(++ticks>(mode.equals("walk")?36000:18000)||++goalTicks>waypointDeadline)throw new IllegalStateException("Bounded ordinary waypoint deadline at "+index);
        if(previousClient!=null) {double delta=previousClient.distanceTo(mc.player.position());if(delta>4)throw new IllegalStateException("Unexpected client relocation");if(delta<.005)stall++;else stall=0;}
        previousClient=mc.player.position();
        if(stall>600)throw new IllegalStateException("Ordinary input stalled at "+route.get(index).id()+" (no forced-motion fallback)");
        if(ticks%100==0)com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_JOURNEY_STAGE mode={} index={} id={} ticks={} x={} y={} z={}",mode,index,route.get(index).id(),goalTicks,mc.player.getX(),mc.player.getY(),mc.player.getZ());
        if(ackIndex==index) {
            keys(mc,false,false);index++;ackRequested=false;goalTicks=0;stall=0;path=List.of();pathIndex=0;replan=0;placementRequested=false;boardAge=0;
            if(index==route.size())mc.getSingleplayerServer().execute(MetropolisJourneyHarness::complete);
            return;
        }
        if(index>=route.size())return;
        if(ackRequested){keys(mc,false,false);return;}
        var goal=route.get(index);
        switch(goal.kind()) {
            case "WALK" -> {if(near(mc.player.position(),target(goal),.4)&&mc.player.onGround())acknowledge(goal);else walk(target(goal));}
            case "BOARD" -> board(goal);
            case "EAST","WEST" -> {
                if(!(mc.player.getVehicle() instanceof Minecart))throw new IllegalStateException("Rail passenger lost");
                mc.player.setYRot(goal.kind().equals("EAST")?-90:90);mc.player.setXRot(0);keys(mc,true,false);
                if(goal.kind().equals("EAST")?mc.player.getX()>=goal.x():mc.player.getX()<=goal.x())acknowledge(goal);
            }
            case "DISMOUNT" -> {keys(mc,false,mc.player.isPassenger());if(!mc.player.isPassenger()&&mc.player.onGround())acknowledge(goal);}
            default -> throw new IllegalStateException("Unknown journey action");
        }
    }
    private static void enter() throws Exception {
        var mc=Minecraft.getInstance();var server=mc.getSingleplayerServer();world=server.getLevel(MetropolisGameTests.DIMENSION);
        var player=server.getPlayerList().getPlayer(playerId);seed=Long.parseLong(System.getProperty("abyssal.expectedSeed"));palette=System.getProperty("abyssal.paletteProfile","vanilla_core");
        if(world==null||player==null||world.getSeed()!=seed||!world.getForcedChunks().isEmpty()||world.getChunkSource().getLoadedChunksCount()!=0)throw new IllegalStateException("Journey needs zero-preloaded fresh v12 world");
        if(!(world.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator generator)||!generator.paletteProfile().id().equals(palette))throw new IllegalStateException("Actual saved generator/palette mismatch");
        var copy=JsonParser.parseString(Files.readString(Path.of("metropolis-copy.json"))).getAsJsonObject();source=copy.get("source_sha256").getAsString();
        if(!source.matches("[a-f0-9]{64}")||copy.get("seed").getAsLong()!=seed||!copy.get("palette_profile").getAsString().equals(palette)||!copy.get("kind").getAsString().equals("client"))throw new IllegalStateException("Journey source provenance mismatch");
        Path candidate=Path.of(System.getProperty("abyssal.metropolisJourney.output")).toAbsolutePath().normalize();
        if(!candidate.equals(Path.of("").toAbsolutePath().normalize().getParent().getParent().resolve("metropolis-journey")))
            throw new IllegalStateException("Journey output outside canonical owned runtime");
        for(Path path=candidate;path!=null;path=path.getParent()) if(Files.isSymbolicLink(path))
            throw new IllegalStateException("Journey output traverses a symlink: "+path);
        Files.createDirectories(candidate);
        out=candidate;
        for(String channel:List.of("server","frames","chunks","goals"))streams.put(channel,Files.newBufferedWriter(out.resolve(channel+".jsonl"),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE));
        var planner=(MetropolisPlanner)generator.planner();route=mode.equals("walk")?MetropolisJourneyPlan.walk(planner.blueprint(0,0)):MetropolisJourneyPlan.rail(planner.blueprint(0,0),planner.blueprint(1,0));
        var plan=envelope();plan.add("goals",JSON.toJsonTree(route));plan.addProperty("initial_loaded_chunks",0);plan.addProperty("initial_teleports",1);plan.addProperty("copy_receipt_sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(Path.of("metropolis-copy.json")))));document("plan",plan);
        player.setGameMode(GameType.SURVIVAL);world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
        if(mode.equals("rail"))player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.MINECART,2));
        var entry=route.get(0);long cold=System.nanoTime();
        if(!player.teleportTo(world,entry.x(),entry.y(),entry.z(),Set.of(),-90,0))throw new IllegalStateException("Single vanilla cold dimension entry refused");
        health=player.getHealth();initialWalkStat=player.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM));initialRailStat=player.getStats().getValue(Stats.CUSTOM.get(Stats.MINECART_ONE_CM));var entryReceipt=envelope();entryReceipt.addProperty("cold_entry_ns",System.nanoTime()-cold);entryReceipt.addProperty("health",health);entryReceipt.addProperty("walk_stat_cm",player.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)));entryReceipt.addProperty("minecart_stat_cm",player.getStats().getValue(Stats.CUSTOM.get(Stats.MINECART_ONE_CM)));entryReceipt.addProperty("initial_teleports",1);entryReceipt.addProperty("explicit_full_requests",0);entryReceipt.addProperty("forced_chunks",0);document("entry",entryReceipt);entered=true;
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_JOURNEY_ENTRY mode={} seed={} version=12 palette_profile={} goals={} initial_loaded_chunks=0 initial_teleports=1 explicit_full_requests=0 forced_chunks=0 game_mode=SURVIVAL",mode,seed,palette,route.size());
    }
    private static void walk(Vec3 goal) {
        var mc=Minecraft.getInstance();if(replan>0)replan--;
        if((path.isEmpty()||pathIndex>=path.size()||stall>30)&&replan==0){path=LoadedWalkPath.find(mc.level,mc.player,goal);pathIndex=0;replan=20;}
        if(path.isEmpty()||pathIndex>=path.size()){keys(mc,false,false);return;}
        while(pathIndex<path.size()-1&&near(mc.player.position(),path.get(pathIndex),.3))pathIndex++;
        var next=path.get(pathIndex);mc.player.setYRot((float)Math.toDegrees(Math.atan2(-(next.x-mc.player.getX()),next.z-mc.player.getZ())));mc.player.setXRot(0);keys(mc,true,false);
    }
    private static void board(MetropolisJourneyPlan.Goal goal) {
        var mc=Minecraft.getInstance();keys(mc,false,false);
        if(mc.player.getVehicle() instanceof Minecart){acknowledge(goal);return;}
        if(++boardAge>200)throw new IllegalStateException("Native minecart placement/mount did not succeed");
        var rail=BlockPos.containing(goal.x(),goal.y(),goal.z());
        if(!LoadedWalkPath.received(mc.level,rail))return;
        if(!mc.level.getBlockState(rail).is(BlockTags.RAILS)||!mc.level.getFluidState(rail).isEmpty())throw new IllegalStateException("Boarding needs ordinary loaded dry real rail");
        if(mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(rail))>4.5)throw new IllegalStateException("Minecart item outside native interaction reach");
        if(!placementRequested) {
            placementRequested=true;var hit=new BlockHitResult(Vec3.atCenterOf(rail),Direction.UP,rail,false);
            if(!mc.player.getMainHandItem().is(Items.MINECART)||!mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit).consumesAction())throw new IllegalStateException("Native minecart item use refused");return;
        }
        var carts=mc.level.getEntitiesOfClass(Minecart.class,new AABB(rail).inflate(1.5));
        if(carts.size()>1)throw new IllegalStateException("Ambiguous native boarding cart");
        if(carts.size()==1) {
            var cart=carts.get(0);if(mc.player.distanceToSqr(cart)>9)throw new IllegalStateException("Minecart outside native mounting reach");
            mc.player.setYRot(goal.id().equals("board-east")?-90:90);mc.gameMode.interact(mc.player,cart,InteractionHand.MAIN_HAND);
        }
    }
    private static void acknowledge(MetropolisJourneyPlan.Goal goal) {
        var mc=Minecraft.getInstance();keys(mc,false,false);ackRequested=true;int expected=index;
        mc.getSingleplayerServer().execute(()->{try {
            if(finished)return;
            if(expected!=serverGoal||!route.get(expected).equals(goal))throw new IllegalStateException("Out of order native goal acknowledgement");
            var player=world.getServer().getPlayerList().getPlayer(playerId);if(player==null)throw new IllegalStateException("Actual server player absent");
            boolean passenger=player.getVehicle() instanceof Minecart;
            boolean ready=switch(goal.kind()) {
                case "WALK" -> near(player.position(),target(goal),.8)&&player.onGround()&&!player.isPassenger()&&supported(player);
                case "BOARD" -> passenger&&nearStation(player.position(),goal,4.5);
                case "EAST" -> passenger&&player.getX()>=goal.x()-1&&Math.abs(player.getZ()-goal.z())<=2;
                case "WEST" -> passenger&&player.getX()<=goal.x()+1&&Math.abs(player.getZ()-goal.z())<=2;
                case "DISMOUNT" -> !player.isPassenger()&&player.onGround()&&supported(player)&&nearStation(player.position(),goal,6);
                default -> false;
            };
            // Local prediction may precede the ordinary player packet by a tick. Wait,
            // never relocate/reconcile the player ourselves; the same waypoint deadline applies.
            if(!ready){mc.execute(()->ackRequested=false);return;}
            if(goal.kind().equals("BOARD")) {boards++;if(legCart!=null&&legCart.equals(player.getVehicle().getUUID()))throw new IllegalStateException("Return needs fresh ordinary cart");legCart=player.getVehicle().getUUID();}
            if(Set.of("EAST","WEST").contains(goal.kind())&&!player.getVehicle().getUUID().equals(legCart))throw new IllegalStateException("Rail leg vehicle changed");
            var row=position(player);row.addProperty("index",expected);row.addProperty("id",goal.id());row.addProperty("kind",goal.kind());row.addProperty("milestone",goal.milestone());append("goals",row);
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_JOURNEY_GOAL mode={} index={} id={} kind={} x={} y={} z={}",mode,expected,goal.id(),goal.kind(),player.getX(),player.getY(),player.getZ());
            serverGoal++;ackIndex=expected;
        }catch(Exception error){fail(error.toString());}});
    }
    private static boolean nearStation(Vec3 pos,MetropolisJourneyPlan.Goal goal,double radius) {
        double dx=pos.x-goal.x(),dz=pos.z-goal.z();
        return dx*dx+dz*dz<=radius*radius&&Math.abs(pos.y-goal.y())<=2;
    }
    private static boolean supported(net.minecraft.server.level.ServerPlayer player) {
        var b=player.getBoundingBox();return world.getBlockCollisions(player,new AABB(b.minX+.01,b.minY-.03,b.minZ+.01,b.maxX-.01,b.minY+.001,b.maxZ-.01)).iterator().hasNext();
    }
    private static JsonObject position(net.minecraft.server.level.ServerPlayer player) {
        var row=object();row.addProperty("tick",world.getGameTime());row.addProperty("x",player.getX());row.addProperty("y",player.getY());row.addProperty("z",player.getZ());
        row.addProperty("body_height",player.getBoundingBox().getYsize());row.addProperty("body_width",player.getBoundingBox().getXsize());
        row.addProperty("floor_supported",!player.isPassenger()&&supported(player));row.addProperty("health",player.getHealth());row.addProperty("on_ground",player.onGround());row.addProperty("fall_distance",player.fallDistance);
        row.addProperty("game_mode",player.gameMode.getGameModeForPlayer().getName());row.addProperty("flying",player.getAbilities().flying);row.addProperty("mayfly",player.getAbilities().mayfly);row.addProperty("noclip",player.noPhysics);
        row.addProperty("forced_chunks",world.getForcedChunks().size());row.addProperty("passenger",player.getVehicle() instanceof Minecart);
        if(player.getVehicle() instanceof Minecart cart){row.addProperty("cart",cart.getUUID().toString());row.addProperty("cart_x",cart.getX());row.addProperty("cart_y",cart.getY());row.addProperty("cart_z",cart.getZ());}
        return row;
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent event) {
        if(!enabled()||finished||world==null)return;
        if(event.phase==TickEvent.Phase.START){serverStartedNs=System.nanoTime();return;}
        if(!entered||serverStartedNs==0)return;
        try {
            var player=world.getServer().getPlayerList().getPlayer(playerId);
            if(player==null||player.serverLevel()!=world||player.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL||player.getAbilities().flying||player.getAbilities().mayfly||player.noPhysics||!player.isAlive()||player.getHealth()<health-.001||!world.getForcedChunks().isEmpty())throw new IllegalStateException("Continuous real server survival/health/ticket invariant failed");
            var box=player.getBoundingBox();if(world.getBlockCollisions(player,box.deflate(.001)).iterator().hasNext())throw new IllegalStateException("Native player body intersects architecture");
            for(int y=(int)Math.floor(box.minY+.001);y<=(int)Math.floor(box.maxY-.001);y++)for(int z=(int)Math.floor(box.minZ+.001);z<=(int)Math.floor(box.maxZ-.001);z++)for(int x=(int)Math.floor(box.minX+.001);x<=(int)Math.floor(box.maxX-.001);x++)if(!world.getFluidState(new BlockPos(x,y,z)).isEmpty())throw new IllegalStateException("Ordinary native body became wet");
            if(!player.isPassenger()) {if(player.onGround()){if(!supported(player))throw new IllegalStateException("Actual native floor support absent");airborne=0;}else airborne++;if(airborne>12||player.fallDistance>1)throw new IllegalStateException("Unexpected ordinary walking fall");}
            if(mode.equals("walk")&&(player.isPassenger()||Math.abs(box.getYsize()-1.8)>.01||Math.abs(box.getXsize()-.6)>.01))throw new IllegalStateException("Default standing body changed");
            if(previousServer!=null){double moved=previousServer.distanceTo(player.position());if(moved>(previousPassenger!=player.isPassenger()?4.5:2))throw new IllegalStateException("Unexpected server position discontinuity");distance+=moved;}previousServer=player.position();previousPassenger=player.isPassenger();
            var row=position(player);row.addProperty("seq",serverCount);row.addProperty("dry_body",true);row.addProperty("body_clear",true);row.addProperty("index",Math.min(serverGoal,route.size()-1));row.addProperty("forge_tick_ns",System.nanoTime()-serverStartedNs);row.addProperty("loaded_chunks",world.getChunkSource().getLoadedChunksCount());
            if(player.getVehicle() instanceof Minecart cart) {
                var rail=world.getBlockState(cart.blockPosition());if(!rail.is(BlockTags.RAILS)||!world.getFluidState(cart.blockPosition()).isEmpty())throw new IllegalStateException("Actual minecart left dry native rails");
                boolean powered=rail.getBlock() instanceof PoweredRailBlock&&rail.getValue(PoweredRailBlock.POWERED);
                row.addProperty("rail",true);row.addProperty("powered_rail",powered);
            }
            append("server",row);
        }catch(Exception error){fail(error.toString());}
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!entered||finished)return;
        long now=System.nanoTime(),interval=lastFrameNs==0?0:now-lastFrameNs;lastFrameNs=now;
        if(interval>0)try {var row=object();row.addProperty("seq",frameCount);row.addProperty("interval_ns",interval);append("frames",row);}catch(Exception error){fail(error.toString());}
    }
    private static void chunk(ChunkEvent event,String action) {
        if(finished||world==null||event.getLevel()!=world)return;
        try {synchronized(MetropolisJourneyHarness.class){if(finished||!streams.containsKey("chunks"))return;if(action.equals("LOAD"))loads++;else unloads++;var p=event.getChunk().getPos();var row=object();row.addProperty("action",action);row.addProperty("x",p.x);row.addProperty("z",p.z);row.addProperty("tick",world.getGameTime());append("chunks",row);}}catch(Exception error){fail(error.toString());}
    }
    @SubscribeEvent public static void loaded(ChunkEvent.Load event){chunk(event,"LOAD");}
    @SubscribeEvent public static void unloaded(ChunkEvent.Unload event){chunk(event,"UNLOAD");}
    private static synchronized void complete() {
        if(finished)return;
        try {
            if(serverGoal!=route.size()||forwardTicks<100||serverCount<100||frameCount<100||loads<=0||unloads<=0||distance<(mode.equals("walk")?2000:1800)||mode.equals("rail")&&boards!=2)
                throw new IllegalStateException("Incomplete ordinary journey observations");
            var actualPlayer=world.getServer().getPlayerList().getPlayer(playerId);
            if(actualPlayer==null)throw new IllegalStateException("Final actual stats player absent");
            int walk=actualPlayer.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM));
            int rail=actualPlayer.getStats().getValue(Stats.CUSTOM.get(Stats.MINECART_ONE_CM));
            if((mode.equals("walk")?walk-initialWalkStat:rail-initialRailStat)<180000)
                throw new IllegalStateException("Real vanilla movement stats did not record journey distance");
            var row=envelope();row.addProperty("status","complete");
            row.addProperty("walk_stat_cm",walk);row.addProperty("minecart_stat_cm",rail);
            row.addProperty("goals",route.size());row.addProperty("server_samples",serverCount);row.addProperty("frame_samples",frameCount);row.addProperty("chunk_events",chunkCount);row.addProperty("loads",loads);row.addProperty("unloads",unloads);row.addProperty("distance",distance);row.addProperty("forward_ticks",forwardTicks);row.addProperty("client_ticks",ticks);row.addProperty("initial_teleports",1);row.addProperty("explicit_full_requests",0);row.addProperty("forced_chunks",0);row.addProperty("boards",boards);row.addProperty("ordinary_loading",true);row.addProperty("human_acceptance",false);
            closeStreams();
            document("completion",row);
            finished=true;
        }catch(Exception error){fail(error.toString());return;}
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_JOURNEY_COMPLETE mode={} seed={} version=12 palette_profile={} goals={} initial_teleports=1 forced_chunks=0 explicit_full_requests=0 ordinary_loading=true human_acceptance=false",mode,seed,palette,route.size());
        Minecraft.getInstance().execute(()->{keys(Minecraft.getInstance(),false,false);Minecraft.getInstance().stop();});
    }
}
