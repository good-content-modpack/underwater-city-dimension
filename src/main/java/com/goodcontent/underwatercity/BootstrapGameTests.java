package com.goodcontent.underwatercity;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Empty saved fixture only: no Abyssal tickets, loading, structures or actors. */
@PrefixGameTestTemplate(false)
public final class BootstrapGameTests {
    private BootstrapGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=100)
    public static void noAbyssalChunksHaveBeenPrepared(GameTestHelper helper) {
        if(!Boolean.getBoolean("abyssal.harness")||!Boolean.getBoolean("abyssal.emptyFixture")) {
            helper.fail("Empty fixture requires explicit isolated harness properties"); return;
        }
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null||!world.getForcedChunks().isEmpty()||world.getChunkSource().getLoadedChunksCount()!=0) {
            helper.fail("Ordinary traversal cannot consume a preloaded Abyssal structural fixture"); return;
        }
        if(world.getSeed()!=Long.parseLong(System.getProperty("abyssal.expectedSeed"))) {
            helper.fail("Empty fixture seed mismatch"); return;
        }
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_TRAVERSAL_EMPTY_WORLD seed={} forced_chunks=0 loaded_chunks=0",world.getSeed());
        helper.succeed();
    }
}
