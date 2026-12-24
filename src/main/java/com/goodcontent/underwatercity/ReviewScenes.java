package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Isolated review cameras, not gameplay travel or acceptance verdicts. */
public final class ReviewScenes {
    public static final int COUNT=16;
    private ReviewScenes() {}
    public static String name(int scene) {
        if(scene<0||scene>=COUNT) throw new IllegalArgumentException("Invalid review scene");
        int city=6+scene/8,part=scene%8;
        return "city-"+city+"-"+(part<6?"band-"+(part/2*64)+(part%2==0?"-promenade":"-interior"):part==6?"station":"surface");
    }
    public record Camera(double x,double y,double z,float yaw,float pitch) {}
    public static Camera camera(long seed,int scene) {
        name(scene);
        var c=new CityPlanner(seed).center(6+scene/8,7);
        int part=scene%8; double x=c.x()+.5,z=c.z()+.5,y; float yaw=-90,pitch=8;
        if(part<6) { y=part/2*64+1; if(part%2==1) { x-=63; z-=61; yaw=0; } }
        else if(part==6) y=-30;
        else { x+=65; z-=24; y=240; yaw=56; pitch=20; }
        return new Camera(x,y,z,yaw,pitch);
    }
    public static void place(ServerPlayer player,int scene) {
        if(!Boolean.getBoolean("abyssal.harness")||!Boolean.getBoolean("abyssal.review")) throw new IllegalStateException("Review cameras require isolated harness properties");
        name(scene);
        var world=player.server.getLevel(HarnessCommands.DIMENSION);
        if(world==null) throw new IllegalStateException("Abyssal review world missing");
        var camera=camera(world.getSeed(),scene);
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(world,camera.x(),camera.y(),camera.z(),camera.yaw(),camera.pitch());
    }
}
