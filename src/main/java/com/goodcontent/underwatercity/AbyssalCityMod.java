package com.goodcontent.underwatercity;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import com.mojang.serialization.Codec;

@Mod(AbyssalCityMod.ID)
public final class AbyssalCityMod {
    public static final String ID="underwater_city";
    public static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,ID);
    public static final RegistryObject<Codec<? extends ChunkGenerator>> METROPOLIS=GENERATORS.register("metropolis",()->MetropolisChunkGenerator.CODEC);
    public AbyssalCityMod(FMLJavaModLoadingContext context) {
        GENERATORS.register(context.getModEventBus());
        context.getModEventBus().addListener((net.minecraftforge.event.RegisterGameTestsEvent event)-> {
            HarnessTestReporter.install();
            if(net.minecraftforge.fml.ModList.get().isLoaded("rbp")) {
                // Only canonical Metropolis scenarios exercise the shipped world.
                // Legacy/shared fixture classes remain source regression helpers, not acceptance evidence.
                HarnessTestReporter.register(event,MetropolisGameTests.class);
            }
        });
    }
}
