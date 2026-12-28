package com.goodcontent.underwatercity;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ephemeral native collision search; no tickets, chunk requests or entity movement. */
final class LoadedWalkPath {
    private static final int[][] CARDINALS = {{1,0},{-1,0},{0,1},{0,-1}};
    private static final int[] HALF_STEPS = {0,1,-1,2,-2};
    private LoadedWalkPath() {}
    record Node(int x,int halfY,int z) {
        Vec3 feet() { return new Vec3(x+.5,halfY*.5,z+.5); }
    }
    private record Open(Node node,double priority,int sequence) {}
    static List<Vec3> find(ClientLevel world,LocalPlayer player,Vec3 goal) {
        Vec3 current=player.position();
        Node start=new Node((int)Math.floor(current.x),(int)Math.round(current.y*2),(int)Math.floor(current.z));
        Node end=new Node((int)Math.floor(goal.x),(int)Math.round(goal.y*2),(int)Math.floor(goal.z));
        var queue=new PriorityQueue<Open>(Comparator.comparingDouble(Open::priority).thenComparingInt(Open::sequence));
        Map<Node,Integer> costs=new HashMap<>(); Map<Node,Node> previous=new HashMap<>();
        Map<Vec3,Boolean> standability=new HashMap<>();
        Predicate<Vec3> canStand=feet->standability.computeIfAbsent(feet,point->standable(world,player,point));
        int sequence=0,visits=0; costs.put(start,0); queue.add(new Open(start,0,sequence++));
        Set<Node> closed=new HashSet<>();
        while(!queue.isEmpty()&&visits++<8192) {
            Node node=queue.remove().node;
            if(!closed.add(node)) continue;
            Vec3 from=node.equals(start)?current:node.feet();
            if(node.equals(end)) {
                if(!canStand.test(goal)||!edge(world,player,from,goal,canStand)) return List.of();
                List<Vec3> result=new ArrayList<>();
                for(Node n=end;!n.equals(start);n=previous.get(n)) result.add(n.feet());
                Collections.reverse(result);
                if(result.isEmpty()||!result.get(result.size()-1).equals(goal)) result.add(goal);
                return List.copyOf(result);
            }
            for(int[] offset:CARDINALS) for(int dy:HALF_STEPS) {
                Node next=new Node(node.x+offset[0],node.halfY+dy,node.z+offset[1]);
                // A local bounded search; movement/ordinary loading brings
                // subsequent neighbourhoods into availability, never this code.
                if(Math.abs(next.x-start.x)>64||Math.abs(next.z-start.z)>64||Math.abs(next.halfY-start.halfY)>72||closed.contains(next)) continue;
                int cost=costs.get(node)+10+Math.abs(dy)*2;
                if(cost>=costs.getOrDefault(next,Integer.MAX_VALUE)) continue;
                Vec3 feet=next.feet();
                if(!canStand.test(feet)||!edge(world,player,from,feet,canStand)) continue;
                costs.put(next,cost); previous.put(next,node);
                double estimate=Math.abs(next.x-end.x)*10+Math.abs(next.z-end.z)*10+Math.abs(next.halfY-end.halfY)*2;
                queue.add(new Open(next,cost+estimate,sequence++));
            }
        }
        return List.of();
    }
    static boolean received(ClientLevel world,BlockPos pos) {
        return received(world,pos.getX()>>4,pos.getZ()>>4);
    }
    private static boolean received(ClientLevel world,int cx,int cz) {
        var chunk=world.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,false);
        return chunk!=null&&!(chunk instanceof EmptyLevelChunk);
    }
    private static boolean loaded(ClientLevel world,AABB box) {
        // Block collision iterators may inspect a one-block halo for extended shapes.
        for(int cx=((int)Math.floor(box.minX)-1)>>4;cx<=((int)Math.floor(box.maxX)+1)>>4;cx++)
            for(int cz=((int)Math.floor(box.minZ)-1)>>4;cz<=((int)Math.floor(box.maxZ)+1)>>4;cz++)
                if(!received(world,cx,cz)) return false;
        return true;
    }
    private static AABB body(Vec3 feet) {
        return new AABB(feet.x-.3,feet.y+.001,feet.z-.3,feet.x+.3,feet.y+1.799,feet.z+.3);
    }
    private static boolean standable(ClientLevel world,LocalPlayer player,Vec3 feet) {
        if(feet.y<world.getMinBuildHeight()||feet.y+1.8>=world.getMaxBuildHeight()) return false;
        AABB body=body(feet);
        if(!loaded(world,body)||world.getBlockCollisions(player,body).iterator().hasNext()) return false;
        AABB support=new AABB(body.minX,feet.y-.02,body.minZ,body.maxX,feet.y+.001,body.maxZ);
        return world.getBlockCollisions(player,support).iterator().hasNext();
    }
    private static boolean edge(ClientLevel world,LocalPlayer player,Vec3 from,Vec3 to,Predicate<Vec3> canStand) {
        return WalkTransitions.traversable(from.y,to.y,middle->canStand.test(point(from,to,.5,middle)),
                (a,ay,b,by)->{
                    double top=Math.max(ay,by);
                    AABB move=body(point(from,to,a,top)).minmax(body(point(from,to,b,top)));
                    return loaded(world,move)&&!world.getBlockCollisions(player,move).iterator().hasNext();
                });
    }
    private static Vec3 point(Vec3 from,Vec3 to,double t,double y) {
        return new Vec3(from.x+(to.x-from.x)*t,y,from.z+(to.z-from.z)*t);
    }
}
