package com.bettercontent.abyssal;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import com.mojang.serialization.Codec;

@Mod(AbyssalCityMod.ID)
public final class AbyssalCityMod {
    public static final String ID="better_abyssal_city";
    public static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,ID);
    public static final RegistryObject<Codec<? extends ChunkGenerator>> CITY=GENERATORS.register("city",()->AbyssalChunkGenerator.CODEC);
    public static final RegistryObject<Codec<? extends ChunkGenerator>> METROPOLIS=GENERATORS.register("metropolis",()->MetropolisChunkGenerator.CODEC);
    public AbyssalCityMod(FMLJavaModLoadingContext context) {
        GENERATORS.register(context.getModEventBus());
        context.getModEventBus().addListener((net.minecraftforge.event.RegisterGameTestsEvent event)-> {
            HarnessTestReporter.install();
            if(net.minecraftforge.fml.ModList.get().isLoaded("rbp")) {
                if(!"none".equals(System.getProperty("abyssal.metropolisScenario","none"))) HarnessTestReporter.register(event,MetropolisGameTests.class);
                else if(Boolean.getBoolean("abyssal.emptyFixture")) HarnessTestReporter.register(event,BootstrapGameTests.class);
                else if("none".equals(System.getProperty("abyssal.restartPhase","none"))) {
                    HarnessTestReporter.register(event,StructuralGameTests.class);
                    HarnessTestReporter.register(event,GenerationGameTests.class);
                    HarnessTestReporter.register(event,TransportGameTests.class);
                    HarnessTestReporter.register(event,CityAssemblyGameTests.class);
                } else HarnessTestReporter.register(event,RestartGameTests.class);
            }
        });
    }
}
