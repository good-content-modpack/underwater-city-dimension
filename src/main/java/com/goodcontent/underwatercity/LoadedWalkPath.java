package com.goodcontent.underwatercity;

import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ephemeral native collision search; no tickets, chunk requests or entity movement. */
final class LoadedWalkPath {
    private LoadedWalkPath() {}
    record Node(int x,int halfY,int z) {
        Vec3 feet() { return new Vec3(x+.5,halfY*.5,z+.5); }
    }
    private record Open(Node node,double priority,int sequence) {}
    static List<Vec3> find(ClientLevel world,LocalPlayer player,Vec3 goal) {
        Node start=new Node((int)Math.floor(player.getX()),(int)Math.round(player.getY()*2),(int)Math.floor(player.getZ()));
        Node end=new Node((int)Math.floor(goal.x),(int)Math.round(goal.y*2),(int)Math.floor(goal.z));
        var queue=new PriorityQueue<Open>(Comparator.comparingDouble(Open::priority).thenComparingInt(Open::sequence));
        Map<Node,Integer> costs=new HashMap<>(); Map<Node,Node> previous=new HashMap<>();
        int sequence=0,visits=0; costs.put(start,0); queue.add(new Open(start,0,sequence++));
        Set<Node> closed=new HashSet<>();
        while(!queue.isEmpty()&&visits++<8192) {
            Node node=queue.remove().node;
            if(!closed.add(node)) continue;
            if(node.equals(end)) {
                List<Vec3> result=new ArrayList<>();
                for(Node n=end;!n.equals(start);n=previous.get(n)) result.add(n.feet());
                Collections.reverse(result); return List.copyOf(result);
            }
            for(int[] offset:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) for(int dy:new int[]{0,1,-1,2,-2}) {
                Node next=new Node(node.x+offset[0],node.halfY+dy,node.z+offset[1]);
                // A local bounded search; movement/ordinary loading brings
                // subsequent neighbourhoods into availability, never this code.
                if(Math.abs(next.x-start.x)>64||Math.abs(next.z-start.z)>64||Math.abs(next.halfY-start.halfY)>72||closed.contains(next)||!standable(world,player,next)) continue;
                int cost=costs.get(node)+10+Math.abs(dy)*2;
                if(cost>=costs.getOrDefault(next,Integer.MAX_VALUE)) continue;
                costs.put(next,cost); previous.put(next,node);
                double estimate=Math.abs(next.x-end.x)*10+Math.abs(next.z-end.z)*10+Math.abs(next.halfY-end.halfY)*2;
                queue.add(new Open(next,cost+estimate,sequence++));
            }
        }
        return List.of();
    }
    private static boolean standable(ClientLevel world,LocalPlayer player,Node node) {
        double y=node.halfY*.5;
        if(y<world.getMinBuildHeight()||y+1.8>=world.getMaxBuildHeight()) return false;
        BlockPos position=new BlockPos(node.x,(int)Math.floor(y),node.z);
        if(!world.hasChunkAt(position)||!world.hasChunkAt(position.below())||!world.hasChunkAt(position.above(2))) return false;
        AABB body=new AABB(node.x+.2,y+.001,node.z+.2,node.x+.8,y+1.799,node.z+.8);
        if(world.getBlockCollisions(player,body).iterator().hasNext()) return false;
        AABB support=new AABB(node.x+.2,y-.02,node.z+.2,node.x+.8,y+.001,node.z+.8);
        return world.getBlockCollisions(player,support).iterator().hasNext();
    }
}
