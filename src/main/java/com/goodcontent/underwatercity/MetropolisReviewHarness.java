package com.goodcontent.underwatercity;

import com.google.gson.*;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Real fresh-world framebuffers using ordinary player tracking, not scripted pointer input. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID,value=Dist.CLIENT)
public final class MetropolisReviewHarness {
    private static int scene,stable,age,armedScene=-1;private static boolean requested,finished,checked;
    private record Pose(int scene,double x,double y,double z,float yaw,float pitch,float eyeHeight) {}
    private static Pose rendered;
    private MetropolisReviewHarness() {}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!Boolean.getBoolean("abyssal.harness")||!Boolean.getBoolean("abyssal.metropolisReview")||finished)return;
        armedScene=-1;
        var mc=Minecraft.getInstance();
        if(++age>2400)throw new IllegalStateException("Metropolis scene ordinary-loading/capture deadline exceeded scene="+scene);
        if(!checked) {
            checked=true;
            if(!"false".equals(System.getProperty("java.net.preferIPv6Addresses")))throw new IllegalStateException("Explicit Boolean IPv6 preference false required");
            if(Boolean.getBoolean("abyssal.review")||Boolean.getBoolean("abyssal.traversal"))throw new IllegalStateException("v12 captures cannot share v11 camera/traversal harnesses");
        }
        if(mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen
                &&mc.screen.getTitle().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental"))) {
            var buttons=mc.screen.children().stream().filter(c->c instanceof net.minecraft.client.gui.components.Button)
                    .map(c->(net.minecraft.client.gui.components.Button)c).filter(b->b.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_PROCEED)).toList();
            if(buttons.size()!=1)throw new IllegalStateException("Ambiguous native experimental-world confirmation");
            buttons.get(0).onPress();return;
        }
        if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        if(mc.options.gamma().get()>.500001||mc.player.hasEffect(MobEffects.NIGHT_VISION))throw new IllegalStateException("Default lighting capture forbids gamma boost/night vision");
        mc.options.hideGui=true;
        if(!requested) {
            requested=true;stable=0;
            var server=mc.getSingleplayerServer();var player=mc.player.getUUID();int target=scene;
            server.execute(()->{var actual=server.getPlayerList().getPlayer(player);if(actual==null)throw new IllegalStateException("Capture player missing");MetropolisScenes.place(actual,target);});
            return;
        }
        long seed=Long.parseLong(System.getProperty("abyssal.expectedSeed"));var camera=MetropolisScenes.camera(seed,scene);
        if(!mc.level.dimension().equals(MetropolisGameTests.DIMENSION)||mc.screen!=null
                ||mc.player.distanceToSqr(camera.x(),camera.y(),camera.z())>.01
                ||Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()-camera.yaw()))>.1||Math.abs(mc.player.getXRot()-camera.pitch())>.1) {stable=0;return;}
        int cx=mc.player.blockPosition().getX()>>4,cz=mc.player.blockPosition().getZ()>>4;
        // ClientLevel.hasChunk is unconditionally true. Observe only actual packet-backed
        // cache entries; FULL,false cannot request/generate a chunk or return its placeholder.
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++) {
            var chunk=mc.level.getChunkSource().getChunk(cx+x,cz+z,net.minecraft.world.level.chunk.ChunkStatus.FULL,false);
            if(chunk==null||chunk instanceof net.minecraft.world.level.chunk.EmptyLevelChunk){stable=0;return;}
        }
        boolean localMesh=true;
        if(camera.kind().equals("player-height")) {
            if(Math.abs(mc.player.getEyeHeight()-1.62)>.01)throw new IllegalStateException("Capture eye height differs from standing player");
            AABB body=new AABB(camera.x()-.3,camera.y()+.001,camera.z()-.3,camera.x()+.3,camera.y()+1.799,camera.z()+.3);
            if(mc.level.getBlockCollisions(mc.player,body).iterator().hasNext())throw new IllegalStateException("Player-height camera intersects actual geometry: "+camera.id());
            for(int y=(int)Math.floor(body.minY);y<=(int)Math.floor(body.maxY);y++)for(int z=(int)Math.floor(body.minZ);z<=(int)Math.floor(body.maxZ);z++)for(int x=(int)Math.floor(body.minX);x<=(int)Math.floor(body.maxX);x++)
                if(!mc.level.getFluidState(new net.minecraft.core.BlockPos(x,y,z)).isEmpty())throw new IllegalStateException("Public player-height capture is flooded: "+camera.id());
            AABB support=new AABB(camera.x()-.29,camera.y()-.02,camera.z()-.29,camera.x()+.29,camera.y()+.001,camera.z()+.29);
            if(!mc.level.getBlockCollisions(mc.player,support).iterator().hasNext())throw new IllegalStateException("Player-height camera has no real floor: "+camera.id());
            // Floor/body failures above are immediate once real data exists, never retried
            // away while waiting for rendering. Only local sections must be compiled;
            // overview sky and offscreen/occluded sections are deliberately not required.
            for(int y=(int)Math.floor(support.minY);y<=(int)Math.floor(body.maxY);y++)
                for(int z=(int)Math.floor(body.minZ);z<=(int)Math.floor(body.maxZ);z++)
                    for(int x=(int)Math.floor(body.minX);x<=(int)Math.floor(body.maxX);x++)
                        if(!mc.levelRenderer.isChunkCompiled(new net.minecraft.core.BlockPos(x,y,z)))localMesh=false;
        }
        // Stable counts consecutive real-data/pose ticks, not globally idle render ticks.
        // Require local meshes and dispatcher idle before arming a subsequent rendered frame.
        if(++stable<160||!localMesh||!mc.levelRenderer.hasRenderedAllChunks())return;
        if(mc.options.getCameraType().isFirstPerson()&&mc.getCameraEntity()==mc.player) armedScene=scene;
    }

    @SubscribeEvent public static void worldRendered(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL||finished||armedScene!=scene)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||event.getCamera().getEntity()!=mc.player||!mc.options.getCameraType().isFirstPerson())return;
        var camera=event.getCamera();var eyes=camera.getPosition();float eyeHeight=mc.player.getEyeHeight();
        rendered=new Pose(scene,eyes.x,eyes.y-eyeHeight,eyes.z,camera.getYRot(),camera.getXRot(),eyeHeight);
    }

    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event) {
        if(event.phase==TickEvent.Phase.START){rendered=null;return;}
        var pose=rendered;
        if(finished||armedScene!=scene||pose==null||pose.scene()!=scene)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null||mc.screen!=null||
                !mc.level.dimension().equals(MetropolisGameTests.DIMENSION)||mc.getCameraEntity()!=mc.player||
                !mc.options.getCameraType().isFirstPerson()||!mc.levelRenderer.hasRenderedAllChunks()||
                mc.options.gamma().get()>.500001||mc.player.hasEffect(MobEffects.NIGHT_VISION))return;
        long seed=Long.parseLong(System.getProperty("abyssal.expectedSeed"));var camera=MetropolisScenes.camera(seed,scene);
        if(Math.abs(pose.x()-camera.x())>.001||Math.abs(pose.y()-camera.y())>.001||Math.abs(pose.z()-camera.z())>.001||
                Math.abs(net.minecraft.util.Mth.wrapDegrees(pose.yaw()-camera.yaw()))>.001||Math.abs(pose.pitch()-camera.pitch())>.001)return;
        int cx=mc.player.blockPosition().getX()>>4,cz=mc.player.blockPosition().getZ()>>4;
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++) {
            var chunk=mc.level.getChunkSource().getChunk(cx+x,cz+z,net.minecraft.world.level.chunk.ChunkStatus.FULL,false);
            if(chunk==null||chunk instanceof net.minecraft.world.level.chunk.EmptyLevelChunk)return;
        }
        if(camera.kind().equals("player-height")&&Math.abs(pose.eyeHeight()-1.62)>.01)return;
        try {
            Path out=Path.of(System.getProperty("abyssal.metropolisReview.output"));Files.createDirectories(out);
            String name=String.format(java.util.Locale.ROOT,"%02d-%s",scene,camera.id());Path png=out.resolve(name+".png"),receipt=out.resolve(name+".json");
            // Reserve exclusively before the native encoder writes; failed/partial files stay retained.
            Files.createFile(png);
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(png);}
            JsonObject meta=new JsonObject();meta.addProperty("schema",1);meta.addProperty("scene",scene);meta.addProperty("id",camera.id());meta.addProperty("kind",camera.kind());
            meta.addProperty("seed",seed);meta.addProperty("generator_version",12);meta.addProperty("dimension",mc.level.dimension().location().toString());
            meta.addProperty("palette_profile",System.getProperty("abyssal.paletteProfile","vanilla_core"));
            meta.addProperty("x",pose.x());meta.addProperty("y",pose.y());meta.addProperty("z",pose.z());meta.addProperty("yaw",pose.yaw());meta.addProperty("pitch",pose.pitch());
            meta.addProperty("dry_body_verified",camera.kind().equals("player-height"));
            meta.addProperty("client_loaded_radius",2);meta.addProperty("client_loaded_chunks",25);
            meta.addProperty("local_mesh_condition",camera.kind().equals("player-height")?"body-floor-compiled":"not-applicable-overview");
            meta.addProperty("render_dispatcher_idle",true);meta.addProperty("rendered_first_person_pose",true);
            meta.addProperty("eye_height",pose.eyeHeight());meta.addProperty("gamma",mc.options.gamma().get());meta.addProperty("night_vision",false);meta.addProperty("stable_client_ticks",stable);
            meta.addProperty("explicit_full_requests",0);meta.addProperty("fixture_tickets",0);meta.addProperty("loading","ordinary-player-tickets-after-camera-relocation");
            meta.addProperty("traversal_acceptance",false);meta.addProperty("human_acceptance",false);meta.addProperty("file",png.getFileName().toString());
            try(var writer=Files.newBufferedWriter(receipt,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){new GsonBuilder().setPrettyPrinting().create().toJson(meta,writer);}
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_CAPTURE scene={} id={} kind={} seed={} version=12 gamma={} night_vision=false stable_ticks={} file={}",scene,camera.id(),camera.kind(),seed,mc.options.gamma().get(),stable,png);
            scene++;armedScene=-1;rendered=null;requested=false;stable=0;age=0;
            if(scene==MetropolisScenes.COUNT) {
                finished=true;var server=mc.getSingleplayerServer();
                server.execute(()->{var world=server.getLevel(MetropolisGameTests.DIMENSION);if(world==null||!world.getForcedChunks().isEmpty())throw new IllegalStateException("Ordinary capture ended with fixture tickets");
                    com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_CAPTURE_COMPLETE seed={} version=12 captures={} forced_chunks=0 explicit_full_requests=0 traversal=false human_acceptance=false",seed,scene);mc.execute(mc::stop);});
            }
        }catch(Exception failure){finished=true;throw new IllegalStateException("Real v12 framebuffer capture failed; all outputs retained",failure);}
    }
}
