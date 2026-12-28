package com.goodcontent.underwatercity;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GlobalTestReporter;
import net.minecraft.gametest.framework.LogTestReporter;
import net.minecraft.gametest.framework.TestReporter;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.gametest.ForgeGameTestHooks;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Exact native execution witnesses; counts alone cannot prove authored identities. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID)
public final class HarnessTestReporter implements TestReporter {
    private static final Map<String,String> IDENTITIES=new HashMap<>();
    private final TestReporter delegate=new LogTestReporter();
    public static void register(RegisterGameTestsEvent event,Class<?> owner) {
        for(var method:owner.getDeclaredMethods()) {
            if(method.getAnnotation(GameTest.class)==null) continue;
            String shortName=method.getName().toLowerCase(Locale.ROOT);
            String canonical=owner.getSimpleName().toLowerCase(Locale.ROOT)+"."+shortName;
            String nativeName=ForgeGameTestHooks.prefixGameTestTemplate(method)?canonical:shortName;
            var previous=IDENTITIES.putIfAbsent(nativeName,canonical);
            if(previous!=null&&!previous.equals(canonical))
                throw new IllegalStateException("Ambiguous native test identity "+nativeName+": "+previous+" versus "+canonical);
        }
        event.register(owner);
    }
    private static String identity(GameTestInfo info) { return IDENTITIES.getOrDefault(info.getTestName(),"unregistered:"+info.getTestName()); }
    public static void install() {
        if(Boolean.getBoolean("abyssal.harness")) GlobalTestReporter.replaceWith(new HarnessTestReporter());
    }
    @SubscribeEvent public static void starting(ServerStartingEvent event) { install(); }
    @Override public void onTestSuccess(GameTestInfo info) {
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_NATIVE_TEST id={} result=PASS required={} native_id={}",identity(info),info.isRequired(),info.getTestName());
        delegate.onTestSuccess(info);
    }
    @Override public void onTestFailed(GameTestInfo info) {
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_NATIVE_TEST id={} result=FAIL required={} native_id={}",identity(info),info.isRequired(),info.getTestName());
        delegate.onTestFailed(info);
    }
    @Override public void finish() { delegate.finish(); }
}
