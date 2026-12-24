package com.goodcontent.underwatercity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import xbigellx.realisticphysics.RealisticPhysics;
import xbigellx.rbp.internal.physics.BlockPhysicsHandler;

/** Read-only bounded diagnostics. Never fetches/prepares chunks or suppresses logs. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID)
public final class ChunkLifecycleAudit {
    private static boolean installed;
    private static final AtomicInteger stacks=new AtomicInteger();
    public static void install() {
        if(installed||!Boolean.getBoolean("abyssal.traversal")) return;
        installed=true;
        var context=(LoggerContext)LogManager.getContext(false);
        var appender=new AbstractAppender("abyssal-chunk-audit",null,null,true,org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                String message=event.getMessage().getFormattedMessage();
                if(!message.startsWith("Forcing chunk load: ")||stacks.incrementAndGet()>16) return;
                StringBuilder text=new StringBuilder(message).append(" thread=").append(Thread.currentThread().getName()).append('\n');
                for(var frame:Thread.currentThread().getStackTrace()) text.append("  ").append(frame).append('\n');
                try {
                    Path output=Path.of(System.getProperty("abyssal.output"),"chunk-lifecycle-stacks.txt");
                    if(Files.isSymbolicLink(output)) throw new IllegalStateException("Unsafe chunk diagnostic output");
                    Files.writeString(output,text,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                } catch(java.io.IOException failure) { throw new IllegalStateException("Cannot record native chunk diagnostic",failure); }
            }
        };
        appender.start(); context.getConfiguration().getRootLogger().addAppender(appender,Level.WARN,null); context.updateLoggers();
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void load(ChunkEvent.Load event) { observe(event,"load"); }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void unload(ChunkEvent.Unload event) { observe(event,"unload"); }
    private static void observe(ChunkEvent event,String operation) {
        if(!Boolean.getBoolean("abyssal.traversal")||!(event.getLevel() instanceof ServerLevel world)
                ||!world.dimension().equals(HarnessCommands.DIMENSION)) return;
        var pos=event.getChunk().getPos();
        if(pos.x<410||pos.x>417||pos.z<478||pos.z>484) return;
        var handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,world);
        boolean cached=handler.isPresent()&&handler.get().getLevel().chunkExists(pos);
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_CHUNK_LIFECYCLE operation={} chunk={} tick={} thread={} event_type={} rp_cached={}",
                operation,pos,world.getGameTime(),Thread.currentThread().getName(),event.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk?"level":"proto",cached);
    }
}
