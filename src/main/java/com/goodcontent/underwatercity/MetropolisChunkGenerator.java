package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import com.goodcontent.underwatercity.planning.MetropolisPlanner;
import com.goodcontent.underwatercity.planning.FluidInterfaces;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Persisted v12 identity and explicit resolved palette; never silently changes a saved profile. */
public final class MetropolisChunkGenerator extends AbyssalChunkGenerator {
    public static final Codec<MetropolisChunkGenerator> CODEC=RecordCodecBuilder.create(i->i.group(
        BiomeSource.CODEC.fieldOf("biome_source").forGetter(MetropolisChunkGenerator::getBiomeSource),
        Codec.INT.fieldOf("generator_version").forGetter(g->MetropolisPlanner.GENERATOR_VERSION),
        Codec.STRING.xmap(AuthoredPaletteSpec.Profile::parse,AuthoredPaletteSpec.Profile::id)
            .optionalFieldOf("palette_profile").forGetter(g->Optional.of(g.paletteProfile))
    ).apply(i,MetropolisChunkGenerator::new));
    private final AuthoredPaletteSpec.Profile paletteProfile;
    private final AtomicLong postprocessSources = new AtomicLong();
    public static long postprocessedSources(ServerLevel level) {
        return level.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator generator
                ? generator.postprocessSources.get() : 0;
    }
    public MetropolisChunkGenerator(BiomeSource source,int version) { this(source,version,Optional.empty()); }
    public MetropolisChunkGenerator(BiomeSource source,int version,Optional<AuthoredPaletteSpec.Profile> profile) {
        super(source,CityPlanner.VERSION);
        if(version!=MetropolisPlanner.GENERATOR_VERSION)
            throw new IllegalArgumentException("Unsupported persisted metropolis generator version "+version+"; expected "+MetropolisPlanner.GENERATOR_VERSION+". Create a fresh world; old saves are unsupported and no migration or regeneration is performed.");
        // Only new datapack input may omit the profile. Every encoded save stores the resolved literal.
        // Production defaults to authored assets; vanilla is a deliberately selected harness/standalone profile.
        paletteProfile=profile.orElseGet(()->AuthoredPaletteSpec.Profile.parse(System.getProperty("abyssal.paletteProfile","authored_modded")));
    }
    public AuthoredPaletteSpec.Profile paletteProfile() { return paletteProfile; }
    @Override protected CityPlanner createPlanner(long seed) {
        CityPalette.preflight(paletteProfile); // fail before any target dimension chunk is placed
        return new MetropolisPlanner(seed);
    }
    @Override protected int plannerVersion() { return MetropolisPlanner.GENERATOR_VERSION; }
    @Override protected Codec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override protected BlockState materialState(CityPlanner.Material material) { return CityPalette.state(material,paletteProfile); }
    @Override protected void finishChunk(ChunkAccess chunk,byte[] raster) {
        int cx=chunk.getPos().x,cz=chunk.getPos().z;
        var sources=FluidInterfaces.sourcesFromBorders(cx,cz,raster,(x,z,border)->planner().chunk(x,z).rasterizeBorder(x,z,border));
        for(int at=sources.nextSetBit(0);at>=0;at=sources.nextSetBit(at+1)) {
            BlockPos pos=new BlockPos(cx*16+at%16,CityPlanner.MIN_Y+at/256,cz*16+(at/16)%16);
            if(!chunk.getBlockState(pos).getFluidState().isSource())throw new IllegalStateException("Selected vanilla source interface is not a source: "+pos);
            chunk.markPosForPostprocessing(pos);
        }
        for(var authored:((MetropolisPlanner)planner()).signs(chunk.getPos().x,chunk.getPos().z)) {
            var p=authored.position();BlockPos pos=new BlockPos(p.x(),p.y(),p.z());
            if(!(chunk.getBlockEntity(pos) instanceof SignBlockEntity sign))
                throw new IllegalStateException("Authored wayfinding sign missing real block entity: "+authored.id()+" at "+pos);
            SignText text=new SignText().setColor(DyeColor.BLACK).setHasGlowingText(false);
            for(int i=0;i<4;i++) text=text.setMessage(i,Component.literal(authored.lines().get(i)));
            // A ProtoChunk block entity has no Level yet. Interactive setText/setWaxed
            // dereference Level.sendBlockUpdated; generation must use vanilla persisted NBT.
            var tag=sign.saveWithFullMetadata();
            var encoded=SignText.DIRECT_CODEC.encodeStart(NbtOps.INSTANCE,text).result()
                .orElseThrow(()->new IllegalStateException("Cannot encode authored wayfinding: "+authored.id()));
            tag.put("front_text",encoded);tag.put("back_text",encoded.copy());tag.putBoolean("is_waxed",true);
            sign.load(tag);
        }
        postprocessSources.addAndGet(sources.cardinality());
    }
}
