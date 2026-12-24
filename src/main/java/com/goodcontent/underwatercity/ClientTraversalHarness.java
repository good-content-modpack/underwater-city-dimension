package com.goodcontent.underwatercity;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Real LocalPlayer input/travel/collision and packets, not spectator poses. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID,value=Dist.CLIENT)
public final class ClientTraversalHarness {
    private static List<TraversalRoute.Goal> route;
    private static List<Vec3> path=List.of();
    private static int goal,pathIndex,ticks,goalTicks,stallTicks,planCooldown,captureWait,forwardTicks,jumps,warmupTicks;
    private static long warmupStart;
    private static boolean entered,entryRequested,finished,ackRequested,acknowledged,cartRequested,networkChecked;
    private static Vec3 previous;
    private static double distance,boardX;
    private ClientTraversalHarness() {}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!Boolean.getBoolean("abyssal.traversal")||!Boolean.getBoolean("abyssal.harness")||finished) return;
        var mc=Minecraft.getInstance();
        if(!networkChecked) {
            networkChecked=true;
            ChunkLifecycleAudit.install();
            String preference=System.getProperty("java.net.preferIPv6Addresses");
            if(!"false".equals(preference)) throw new IllegalStateException("Native traversal IPv6 property is not Boolean false");
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_NETWORK prefer_ipv6=false");
            float music=mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC);
            if(music!=0.0f||mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER)!=1.0f
                    ||!"null".equals(System.getenv("ALSOFT_DRIVERS")))
                throw new IllegalStateException("Headless diagnostic requires music disabled, full master volume and null backend");
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_AUDIO music_volume=0.0 master_volume=1.0 backend=null device_acceptance=false");
        }
        if(mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen
                &&mc.screen.getTitle().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental"))) {
            var buttons=mc.screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button)
                    .map(child->(net.minecraft.client.gui.components.Button)child)
                    .filter(button->button.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_PROCEED)).toList();
            if(buttons.size()!=1) throw new IllegalStateException("Ambiguous experimental fixture Proceed action");
            buttons.get(0).onPress(); return;
        }
        // Death screens otherwise hide the failure behind the GUI wait guard.
        if(entered&&mc.player!=null&&!mc.player.isAlive()) fail("Native traversal player died; no invulnerability or mob-spawn gamerule waiver");
        if(entered&&previous!=null&&mc.screen!=null) fail("Unexpected native traversal screen: "+mc.screen.getTitle().getString());
        if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null||mc.screen!=null) return;
        var server=mc.getSingleplayerServer(); var id=mc.player.getUUID();
        if(!entryRequested) {
            // Let ordinary Overworld startup/resource/audio work settle before
            // the one cold Abyssal entry. This does not load destination chunks.
            if(warmupStart==0) warmupStart=System.nanoTime();
            warmupTicks++;
            long elapsed=System.nanoTime()-warmupStart;
            if(warmupTicks<1200||elapsed<60_000_000_000L) return;
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_WARMUP ticks={} seconds={} destination_preloaded=false",warmupTicks,elapsed/1_000_000_000L);
            entryRequested=true;
            server.execute(()->{
                var world=server.getLevel(HarnessCommands.DIMENSION); var player=server.getPlayerList().getPlayer(id);
                if(world==null||player==null||!world.getForcedChunks().isEmpty()||world.getChunkSource().getLoadedChunksCount()!=0)
                    throw new IllegalStateException("Ordinary traversal requires absent Abyssal chunk preparation");
                var entry=TraversalRoute.entry(world.getSeed());
                player.setGameMode(GameType.SURVIVAL);
                // The same entry overload as vanilla /teleport, including its
                // short-lived POST_TELEPORT ticket. No custom tickets/preloading.
                // Exactly one dimension entry, no mid-route relocations.
                if(!player.teleportTo(world,entry.x,entry.y,entry.z,Set.of(),-90,0))
                    throw new IllegalStateException("Vanilla dimension entry refused");
                mc.execute(()->{
                    route=TraversalRoute.create(world.getSeed()); entered=true;
                    for(int i=0;i<route.size();i++) {
                        var expected=route.get(i);
                        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_EXPECT index={} id={} kind={} capture={}",i,expected.id(),expected.kind(),expected.capture());
                    }
                    com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_ENTRY seed={} goals={} fixture_tickets=0 initial_teleports=1 mode=SURVIVAL entry_method=vanilla_post_teleport",world.getSeed(),route.size());
                });
            }); return;
        }
        if(!entered||!mc.level.dimension().equals(HarnessCommands.DIMENSION)||!mc.level.hasChunkAt(mc.player.blockPosition())) return;
        ticks++; goalTicks++;
        // Full ordinary walking through 24 buildings plus two circulation towers
        // is not a 35-minute fixture. This is a liveness bound, not a performance verdict.
        if(ticks>72000) fail("Native movement tick deadline exceeded");
        int waypointBudget=route.get(goal).kind()==TraversalRoute.Kind.RIDE?4000:1200;
        if(goalTicks>waypointBudget) fail("Native waypoint progress deadline exceeded: "+route.get(goal).id()+" position="+mc.player.position()+" path="+path.size());
        if(ticks%100==0) com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_PROGRESS index={} id={} ticks={} position={} path_index={} path_size={} stall={}",goal,route.get(goal).id(),goalTicks,mc.player.position(),pathIndex,path.size(),stallTicks);
        if(mc.player.getAbilities().flying||mc.player.isSpectator()||mc.player.noPhysics) fail("Native movement cannot use flight/noclip/spectator");
        if(!mc.player.isAlive()) fail("Native traversal player died");
        if(previous!=null) {
            double moved=mc.player.position().distanceTo(previous);
            if(moved>8) fail("Unexpected relocation during native movement");
            distance+=moved;
            if(moved<.01) stallTicks++; else stallTicks=0;
        }
        previous=mc.player.position();
        if(acknowledged) {
            keys(mc,false,false,false);
            var current=route.get(goal);
            if(current.id().endsWith("-left")) { mc.player.setYRot(155); mc.player.setXRot(12); }
            else if(current.id().endsWith("-right")) { mc.player.setYRot(-20); mc.player.setXRot(12); }
            else if(current.id().contains("-stair-landing-")) { mc.player.setYRot(90); mc.player.setXRot(55); }
            if(++captureWait<10) return;
            if(current.capture()) capture(mc,current.id());
            goal++; goalTicks=0; ackRequested=false; acknowledged=false; captureWait=0; path=List.of(); pathIndex=0; stallTicks=0; planCooldown=0;
            if(goal==route.size()) {
                if(distance<2000||forwardTicks<2000) fail("Native journey coverage unexpectedly small");
                finished=true;
                com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_COMPLETE goals={} distance={} forward_ticks={} jumps={} fixture_tickets=0 initial_teleports=1 mode=SURVIVAL",goal,distance,forwardTicks,jumps);
                server.execute(()->mc.execute(mc::stop));
            }
            return;
        }
        if(ackRequested) { keys(mc,false,false,false); return; }
        var current=route.get(goal);
        switch(current.kind()) {
            case WALK -> {
                if(near(mc.player.position(),current.feet(),.45)&&mc.player.onGround()) acknowledge(mc,current);
                else walk(mc,current.feet());
            }
            case BOARD -> board(mc,current);
            case RIDE -> {
                if(!(mc.player.getVehicle() instanceof Minecart)) fail("Native rail journey lost its minecart passenger");
                mc.player.setYRot(-90); mc.player.setXRot(0);
                keys(mc,true,false,false);
                if(mc.player.getX()>=current.feet().x) {
                    if(mc.player.getX()-boardX<900) fail("Native passenger did not traverse ocean separation");
                    acknowledge(mc,current);
                }
            }
            case DISMOUNT -> {
                keys(mc,false,false,mc.player.isPassenger());
                if(!mc.player.isPassenger()&&mc.player.onGround()) acknowledge(mc,current);
            }
        }
        if(stallTicks>400) fail("Native movement stalled at "+current.id()+" player="+mc.player.position()+" target="+current.feet()+" path="+path.size());
    }
    private static boolean near(Vec3 position,Vec3 target,double radius) {
        double dx=position.x-target.x,dz=position.z-target.z;
        return dx*dx+dz*dz<radius*radius&&Math.abs(position.y-target.y)<.6;
    }
    private static void walk(Minecraft mc,Vec3 target) {
        if(planCooldown>0) planCooldown--;
        if((path.isEmpty()||pathIndex>=path.size()||stallTicks>40)&&planCooldown==0) {
            path=LoadedWalkPath.find(mc.level,mc.player,target); pathIndex=0; planCooldown=20;
        }
        if(path.isEmpty()||pathIndex>=path.size()) { keys(mc,false,false,false); return; }
        while(pathIndex<path.size()-1&&near(mc.player.position(),path.get(pathIndex),.3)) pathIndex++;
        Vec3 next=path.get(pathIndex); double dx=next.x-mc.player.getX(),dz=next.z-mc.player.getZ();
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-dx,dz))); mc.player.setXRot(0);
        // Native stair auto-stepping gets the first chance; jump only a real
        // obstructed upward move, never modify motion/position/abilities.
        boolean jump=stallTicks>8&&next.y>mc.player.getY()+.6&&mc.player.onGround();
        if(jump) jumps++;
        keys(mc,true,jump,false);
    }
    private static void board(Minecraft mc,TraversalRoute.Goal current) {
        if(mc.player.getVehicle() instanceof Minecart) {
            boardX=mc.player.getX(); acknowledge(mc,current); return;
        }
        if(mc.player.position().distanceToSqr(current.feet())>9) { walk(mc,current.feet().add(-1,0,0)); return; }
        keys(mc,false,false,false);
        if(!cartRequested) {
            cartRequested=true; var server=mc.getSingleplayerServer(); var id=mc.player.getUUID();
            server.execute(()->{
                var player=server.getPlayerList().getPlayer(id);
                var rail=BlockPos.containing(current.feet());
                if(player==null||!player.serverLevel().hasChunkAt(rail)) throw new IllegalStateException("Native cart placement requires ordinary loaded player reach");
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.MINECART));
                var hit=new BlockHitResult(Vec3.atCenterOf(rail),Direction.UP,rail,false);
                var result=player.getMainHandItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
                if(!result.consumesAction()) throw new IllegalStateException("Native minecart item placement failed");
            }); return;
        }
        var carts=mc.level.getEntitiesOfClass(Minecart.class,mc.player.getBoundingBox().inflate(4));
        if(carts.size()>1) fail("Ambiguous native boarding cart");
        if(carts.size()==1&&mc.player.distanceToSqr(carts.get(0))<9) {
            mc.player.setYRot(-90);
            mc.gameMode.interact(mc.player,carts.get(0),InteractionHand.MAIN_HAND);
        }
    }
    private static void acknowledge(Minecraft mc,TraversalRoute.Goal current) {
        keys(mc,false,false,false); ackRequested=true;
        var server=mc.getSingleplayerServer(); var id=mc.player.getUUID(); int expected=goal;
        server.execute(()->{
            var player=server.getPlayerList().getPlayer(id); var world=server.getLevel(HarnessCommands.DIMENSION);
            if(player==null||player.serverLevel()!=world||player.gameMode.getGameModeForPlayer()!=GameType.SURVIVAL||player.getAbilities().flying||player.noPhysics)
                throw new IllegalStateException("Native server movement authority mismatch");
            if(!world.getForcedChunks().isEmpty()) throw new IllegalStateException("Traversal introduced forbidden fixture force tickets");
            if(current.kind()==TraversalRoute.Kind.WALK&&!near(player.position(),current.feet(),.8)) throw new IllegalStateException("Client/server waypoint position differs");
            if((current.kind()==TraversalRoute.Kind.BOARD||current.kind()==TraversalRoute.Kind.RIDE)&&!(player.getVehicle() instanceof Minecart))
                throw new IllegalStateException("Native server minecart passenger missing");
            if(current.kind()==TraversalRoute.Kind.DISMOUNT&&player.isPassenger()) throw new IllegalStateException("Native disembarking not observed server-side");
            if(!world.noCollision(player,player.getBoundingBox())) throw new IllegalStateException("Native arrival intersects architecture");
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_GOAL index={} id={} kind={} position={} mode=SURVIVAL fixture_tickets=0",expected,current.id(),current.kind(),player.position());
            mc.execute(()->acknowledged=true);
        });
    }
    private static void keys(Minecraft mc,boolean forward,boolean jump,boolean sneak) {
        mc.options.keyUp.setDown(forward); mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false); mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(jump); mc.options.keyShift.setDown(sneak);
        if(forward) forwardTicks++;
    }
    private static void capture(Minecraft mc,String name) {
        try {
            Path output=Path.of(System.getProperty("abyssal.traversal.output")); Files.createDirectories(output);
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(output.resolve(name+".png")); }
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_CAPTURE id={} position={}",name,mc.player.position());
        } catch(Exception error) { throw new IllegalStateException("Native traversal capture failed",error); }
    }
    private static void fail(String message) { finished=true; throw new IllegalStateException(message); }
}
