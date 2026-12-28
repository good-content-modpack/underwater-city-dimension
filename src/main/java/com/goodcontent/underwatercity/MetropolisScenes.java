package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.*;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Seed-bound review poses. Ordinary player tickets load cameras; no FULL requests or fixture tickets. */
public final class MetropolisScenes {
    public static final int COUNT=32;
    public record Camera(String id,String kind,double x,double y,double z,float yaw,float pitch) {}
    private record SeedCameras(long seed,List<Camera> cameras) {}
    private static SeedCameras cached;
    private MetropolisScenes() {}
    private static Camera frontage(MetropolisLayout.Parcel parcel,String name) {
        var door=parcel.entrance();boolean west=parcel.facing()==MetropolisLayout.Facing.WEST;
        // Parcel.entrance is already standing-height; derive feet from the actual floor contract.
        return new Camera(name,"player-height",door.x()+.5+(west?-3:3),parcel.bounds().y0()+1,door.z()+.5,west?-90:90,4);
    }
    public static synchronized List<Camera> cameras(long seed) {
        if(cached!=null&&cached.seed==seed)return cached.cameras;
        var planner=new MetropolisPlanner(seed);var b=planner.blueprint(0,0);var c=b.layout().center();
        List<Camera> out=new ArrayList<>();
        for(var district:b.layout().districts()) {
            var parcel=district.parcels().get(0);
            String kind=district.kind().name().toLowerCase(Locale.ROOT);
            // Exterior Works parcel zero is also the landmark; use its neighbor for the district frontage.
            var frontageParcel=district.kind()==MetropolisLayout.DistrictKind.EXTERIOR_WORKS?district.parcels().get(1):parcel;
            out.add(frontage(frontageParcel,kind+"-frontage"));
            var room=b.rooms().stream().filter(r->r.pieceId().equals(parcel.id())&&r.purpose().equals("circulation")).findFirst().orElseThrow();var p=room.standing();
            out.add(new Camera(kind+"-interior","player-height",p.x()+.5,p.y(),p.z()+.5,-90,8));
        }
        for(var district:b.layout().districts()) {
            var room=b.rooms().stream().filter(r->r.pieceId().equals(district.id()+"/public-atrium")&&r.purpose().equals("district assembly and discovery")).findFirst().orElseThrow();var p=room.standing();
            float yaw=(float)Math.toDegrees(Math.atan2(-(district.center().x()-p.x()),district.center().z()-p.z()));
            out.add(new Camera(district.kind().name().toLowerCase(Locale.ROOT)+"-atrium","player-height",p.x()+.5,p.y(),p.z()+.5,yaw,8));
        }
        String[] landmarkDistricts={"CIVIC","UTILITIES","EXTERIOR_WORKS"};int[] landmarkParcels={6,3,0};
        for(int i=0;i<landmarkDistricts.length;i++) {
            String name=landmarkDistricts[i];int number=landmarkParcels[i];
            var district=b.layout().districts().stream().filter(d->d.kind().name().equals(name)).findFirst().orElseThrow();
            var parcel=district.parcels().stream().filter(p->p.id().equals(district.id()+"/parcel-"+number)).findFirst().orElseThrow();
            out.add(frontage(parcel,"landmark-"+name.toLowerCase(Locale.ROOT)+"-frontage"));
        }
        for(int band:new int[]{0,64,128}) out.add(new Camera("primary-band-"+band,"player-height",c.x()+96.5,band+1,c.z()+.5,90,4));
        out.add(new Camera("buried-transit","player-height",c.x()+96.5,-31,c.z()+1.5,90,6));
        for(int i=0;i<3;i++) {
            var shaft=b.layout().verticalShafts().get(i);
            var room=b.rooms().stream().filter(r->r.id().contains("/spine/"+shaft.x()+"/")&&r.purpose().equals("surface-overlook")).findFirst().orElseThrow();var p=room.standing();
            out.add(new Camera("surface-spine-"+i,"player-height",p.x()+.5,p.y(),p.z()+.5,90,15));
        }
        // A reproducible sweep at the central surface landmark. No fog/gamma/night-vision override.
        for(int i=0;i<4;i++) out.add(new Camera("overview-sweep-"+i,"overview",c.x()+40.5,239,c.z()+22.5,i*90,32));
        if(out.size()!=COUNT)throw new IllegalStateException("Metropolis camera contract changed");
        cached=new SeedCameras(seed,List.copyOf(out));return cached.cameras;
    }
    public static Camera camera(long seed,int scene) {
        if(scene<0||scene>=COUNT)throw new IllegalArgumentException("Unknown metropolis scene "+scene);
        return cameras(seed).get(scene);
    }
    public static void place(ServerPlayer player,int scene) {
        if(!Boolean.getBoolean("abyssal.harness")||!Boolean.getBoolean("abyssal.metropolisReview"))throw new IllegalStateException("Metropolis camera requires explicit owned harness properties");
        var world=player.server.getLevel(MetropolisGameTests.DIMENSION);
        if(world==null||!(world.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator))throw new IllegalStateException("Real v12 capture dimension missing");
        var actual=((MetropolisChunkGenerator)world.getChunkSource().getGenerator()).paletteProfile();
        if(actual!=AuthoredPaletteSpec.Profile.parse(System.getProperty("abyssal.paletteProfile","vanilla_core")))throw new IllegalStateException("Capture persisted generator palette mismatch");
        if(!world.getForcedChunks().isEmpty())throw new IllegalStateException("Ordinary player-loading capture cannot use forced fixture tickets");
        if(scene==0&&world.getChunkSource().getLoadedChunksCount()!=0)throw new IllegalStateException("Ordinary loading requires an empty pre-generation v12 dimension");
        long expected=Long.parseLong(System.getProperty("abyssal.expectedSeed"));if(world.getSeed()!=expected)throw new IllegalStateException("Capture world seed mismatch");
        var camera=camera(world.getSeed(),scene);player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(world,camera.x,camera.y,camera.z,camera.yaw,camera.pitch);
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_CAMERA scene={} id={} kind={} seed={} version=12 x={} y={} z={} yaw={} pitch={} explicit_full_requests=0 forced_chunks=0 loading=ordinary-player-tickets traversal=false",scene,camera.id,camera.kind,world.getSeed(),camera.x,camera.y,camera.z,camera.yaw,camera.pitch);
    }
}
