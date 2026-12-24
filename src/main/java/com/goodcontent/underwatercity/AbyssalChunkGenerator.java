package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Writes its own chunk only. Runtime changes are never rebuilt on chunk load. */
public class AbyssalChunkGenerator extends ChunkGenerator {
    public static final Codec<AbyssalChunkGenerator> CODEC=RecordCodecBuilder.create(i->i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(AbyssalChunkGenerator::getBiomeSource),
            Codec.INT.fieldOf("generator_version").forGetter(g->CityPlanner.VERSION)
    ).apply(i,AbyssalChunkGenerator::new));
    private record Seeded(long seed,CityPlanner planner) {}
    private volatile Seeded seeded;
    public AbyssalChunkGenerator(BiomeSource source,int version) {
        super(source);
        if(version!=CityPlanner.VERSION) throw new IllegalArgumentException("Unsupported persisted city generator version "+version);
    }
    @Override protected Codec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public synchronized net.minecraft.world.level.chunk.ChunkGeneratorStructureState createState(
            HolderLookup<StructureSet> structures,RandomState random,long seed) {
        if(seeded!=null && seeded.seed!=seed) throw new IllegalStateException("Generator reused with a different seed");
        if(seeded==null) seeded=new Seeded(seed,createPlanner(seed));
        return super.createState(structures,random,seed);
    }
    protected CityPlanner createPlanner(long seed) { return new CityPlanner(seed); }
    protected int plannerVersion() { return CityPlanner.VERSION; }
    protected BlockState materialState(CityPlanner.Material material) { return CityPalette.state(material); }
    protected void finishChunk(ChunkAccess chunk,byte[] raster) {}
    public CityPlanner planner() {
        Seeded value=seeded;
        if(value==null) throw new IllegalStateException("Generator used before world-seed initialization");
        return value.planner;
    }
    public static BlockState background(int y) {
        if(y==CityPlanner.MIN_Y) return Blocks.BEDROCK.defaultBlockState();
        if(y<=CityPlanner.OCEAN_FLOOR) return Blocks.STONE.defaultBlockState();
        if(y<CityPlanner.SEA) return Blocks.WATER.defaultBlockState();
        return Blocks.AIR.defaultBlockState();
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor,Blender blender,
            RandomState random,StructureManager structures,ChunkAccess chunk) {
        int cx=chunk.getPos().x,cz=chunk.getPos().z;
        byte[] data=planner().chunk(cx,cz).rasterize(cx,cz);
        CityPlanner.Material[] palette=CityPlanner.Material.values();
        BlockState[] states=new BlockState[palette.length];
        for(int i=0;i<states.length;i++) states[i]=materialState(palette[i]);
        Heightmap surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        Heightmap floor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        for(int y=CityPlanner.MIN_Y;y<CityPlanner.MAX_Y;y++) for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
            byte material=data[CityPlanner.index(x,y,z)];
            BlockState state=material<0?background(y):states[material];
            pos.set(cx*16+x,y,cz*16+z);
            if(!state.isAir()) {
                chunk.setBlockState(pos,state,false);
                // Chunk-state writes do not provide real entity-rendered furnishing
                // instances for the initial chunk packet. Persist actual BEs, not
                // lazy DUMMY tags that require a later server lookup to render.
                if(state.hasBlockEntity()&&state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock entityBlock) {
                    var entity=entityBlock.newBlockEntity(pos.immutable(),state);
                    if(entity==null) throw new IllegalStateException("Generated entity block has no instance at "+pos);
                    chunk.setBlockEntity(entity);
                    chunk.pendingBlockEntities.remove(pos);
                }
            }
            surface.update(x,y,z,state); floor.update(x,y,z,state);
        }
        finishChunk(chunk,data);
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState random,BiomeManager biomes,
            StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step) {}
    @Override public void buildSurface(WorldGenRegion region,StructureManager structures,RandomState random,ChunkAccess chunk) {}
    @Override public void applyBiomeDecoration(net.minecraft.world.level.WorldGenLevel level,ChunkAccess chunk,StructureManager structures) {}
    @Override public void createStructures(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState state,StructureManager structures,
            ChunkAccess chunk,net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {}
    @Override public void createReferences(net.minecraft.world.level.WorldGenLevel level,StructureManager structures,ChunkAccess chunk) {}
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    // Runtime natural spawning is separate from generation-time population.
    // This dimension's only ecology is the later explicit local actor groups.
    @Override public net.minecraft.util.random.WeightedRandomList<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> getMobsAt(
            net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,StructureManager structures,
            net.minecraft.world.entity.MobCategory category,BlockPos position) {
        return net.minecraft.util.random.WeightedRandomList.create();
    }
    @Override public int getGenDepth() { return CityPlanner.MAX_Y-CityPlanner.MIN_Y; }
    @Override public int getSeaLevel() { return CityPlanner.SEA; }
    @Override public int getMinY() { return CityPlanner.MIN_Y; }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor height,RandomState random) {
        int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);
        byte[] data=planner().chunk(cx,cz).rasterize(cx,cz);
        BlockState[] out=new BlockState[getGenDepth()];
        for(int y=getMinY();y<CityPlanner.MAX_Y;y++) {
            byte m=data[CityPlanner.index(Math.floorMod(x,16),y,Math.floorMod(z,16))];
            out[y-getMinY()]=m<0?background(y):materialState(CityPlanner.Material.values()[m]);
        }
        return new NoiseColumn(getMinY(),out);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor height,RandomState random) {
        NoiseColumn column=getBaseColumn(x,z,height,random);
        for(int y=CityPlanner.MAX_Y-1;y>=getMinY();y--) if(type.isOpaque().test(column.getBlock(y))) return y+1;
        return getMinY();
    }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState random,BlockPos pos) {
        lines.add("Abyssal planner v"+plannerVersion()+"; region "+Math.floorDiv(pos.getX(),CityPlanner.REGION)+","+Math.floorDiv(pos.getZ(),CityPlanner.REGION));
    }
}
