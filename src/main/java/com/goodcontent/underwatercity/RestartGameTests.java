package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Two JVMs, one fresh task-owned save. The driver always writes before reading. */
@PrefixGameTestTemplate(false)
public final class RestartGameTests {
    private RestartGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=1200,batch="restart")
    public static void nativeSavedDestructionAndConstruction(GameTestHelper helper) {
        boolean write="write".equals(System.getProperty("abyssal.restartPhase"));
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) { helper.fail("Abyssal world missing"); return; }
        Path marker=Path.of("restart-marker.dat"); CompoundTag tag;
        try {
            if(write) {
                var c=new CityPlanner(world.getSeed()).center(4,5);
                tag=new CompoundTag(); tag.putInt("cx",Math.floorDiv(c.x(),16)); tag.putInt("cz",Math.floorDiv(c.z(),16));
                tag.putLong("seed",world.getSeed()); tag.putInt("version",CityPlanner.VERSION);
            } else {
                tag=NbtIo.readCompressed(marker.toFile());
                if(tag.getLong("seed")!=world.getSeed()||tag.getInt("version")!=CityPlanner.VERSION) throw new IllegalStateException("Restart save seed/version mismatch");
            }
        } catch(Exception error) { helper.fail(error.toString()); return; }
        var future=world.getChunkSource().getChunkFuture(tag.getInt("cx"),tag.getInt("cz"),ChunkStatus.FULL,true);
        boolean[] done={false};
        helper.onEachTick(()->{
            if(done[0]||!future.isDone()) return;
            done[0]=true;
            try {
                var chunk=future.join().left().orElseThrow();
                if(write) {
                    BlockPos first=null,second=null;
                    for(int y=-47;y<128&&second==null;y++) for(int z=0;z<16&&second==null;z++) for(int x=0;x<16&&second==null;x++) {
                        var p=new BlockPos(chunk.getPos().getMinBlockX()+x,y,chunk.getPos().getMinBlockZ()+z);
                        if(chunk.getBlockState(p).is(Blocks.IRON_BLOCK)) { if(first==null) first=p; else second=p; }
                    }
                    if(first==null||second==null) throw new IllegalStateException("Fresh saved fixture lacks frame controls");
                    var built=new BlockPos(chunk.getPos().getMinBlockX()+2,-63,chunk.getPos().getMinBlockZ()+2);
                    world.destroyBlock(first,false); world.setBlock(built,Blocks.MAGENTA_CONCRETE.defaultBlockState(),2);
                    put(tag,"destroyed",first); put(tag,"intact",second); put(tag,"built",built);
                    chunk.setUnsaved(true);
                    world.getChunkSource().save(true);
                    NbtIo.writeCompressed(tag,marker.toFile());
                } else {
                    if(!chunk.getBlockState(get(tag,"destroyed")).isAir()) throw new IllegalStateException("Saved destruction regenerated after JVM restart");
                    if(!chunk.getBlockState(get(tag,"built")).is(Blocks.MAGENTA_CONCRETE)) throw new IllegalStateException("Saved player construction lost after JVM restart");
                    if(!chunk.getBlockState(get(tag,"intact")).is(Blocks.IRON_BLOCK)) throw new IllegalStateException("Unedited native frame control lost");
                }
                helper.succeed();
            } catch(Exception error) { helper.fail(error.toString()); }
        });
    }
    private static void put(CompoundTag tag,String key,BlockPos p) { tag.putLong(key,p.asLong()); }
    private static BlockPos get(CompoundTag tag,String key) { return BlockPos.of(tag.getLong(key)); }
}
