package com.goodcontent.underwatercity;

import java.util.HashSet;

/** Camera planning only, does not initialize a server, player or client. */
public final class MetropolisScenesUnit {
    private record Pose(double x,double y,double z,float yaw,float pitch) {}
    public static void main(String[] args) {
        var cameras=MetropolisScenes.cameras(7182);
        var poses=new HashSet<Pose>();
        for(var camera:cameras) if(!poses.add(new Pose(camera.x(),camera.y(),camera.z(),camera.yaw(),camera.pitch())))
            throw new AssertionError("Duplicate planned pose: "+camera.id());
        if(poses.size()!=MetropolisScenes.COUNT) throw new AssertionError("Missing camera pose");
        System.out.println("All 32 seed-bound camera poses are distinct, excluding ID and kind");
    }
}
