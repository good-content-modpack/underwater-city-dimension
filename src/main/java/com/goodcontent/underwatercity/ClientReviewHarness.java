package com.goodcontent.underwatercity;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Real framebuffer captures; never synthetic pointer input or a manual verdict. */
@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID,value=Dist.CLIENT)
public final class ClientReviewHarness {
    private static int scene,stableTicks;
    private static boolean requested,finished,networkChecked;
    private ClientReviewHarness() {}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!Boolean.getBoolean("abyssal.review")||!Boolean.getBoolean("abyssal.harness")||finished) return;
        var mc=Minecraft.getInstance();
        if(!networkChecked) {
            networkChecked=true;
            var preference=System.getProperty("java.net.preferIPv6Addresses");
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_NETWORK prefer_ipv6={}",preference);
            if(!"false".equals(preference)) throw new IllegalStateException("Native review network preference contract failed");
        }
        if(mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen
                &&mc.screen.getTitle().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental"))) {
            var buttons=mc.screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button)
                    .map(child->(net.minecraft.client.gui.components.Button)child)
                    .filter(button->button.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_PROCEED)).toList();
            if(buttons.size()!=1) throw new IllegalStateException("Ambiguous native experimental-world confirmation");
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_ACK experimental fixture warning via typed native Proceed action; no pointer input");
            buttons.get(0).onPress();
            return;
        }
        if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null) return;
        if(!requested) {
            requested=true; stableTicks=0;
            var server=mc.getSingleplayerServer(); var id=mc.player.getUUID(); int target=scene;
            server.execute(()->{
                var player=server.getPlayerList().getPlayer(id);
                if(player==null) throw new IllegalStateException("Native review player missing");
                ReviewChunkPreparation.place(player,target);
            });
            return;
        }
        var world=mc.getSingleplayerServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) throw new IllegalStateException("Native review dimension unavailable");
        var camera=ReviewScenes.camera(world.getSeed(),scene);
        if(!mc.level.dimension().equals(HarnessCommands.DIMENSION)||mc.screen!=null||!mc.level.hasChunkAt(mc.player.blockPosition())
                ||mc.player.distanceToSqr(camera.x(),camera.y(),camera.z())>.01
                ||Math.abs(mc.player.getYRot()-camera.yaw())>.1||Math.abs(mc.player.getXRot()-camera.pitch())>.1) { stableTicks=0; return; }
        if(++stableTicks<160) return;
        try {
            Path out=Path.of(System.getProperty("abyssal.review.output"));
            Files.createDirectories(out);
            Path png=out.resolve(ReviewScenes.name(scene)+".png");
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(png); }
            com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_CAPTURED scene={} file={} dimension={} position={}",scene,png,mc.level.dimension().location(),mc.player.position());
            scene++; requested=false;
            if(scene==ReviewScenes.COUNT) {
                finished=true;
                com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_COMPLETE captures={}; human visual/gameplay acceptance remains pending",scene);
                mc.getSingleplayerServer().execute(()->{
                    ReviewChunkPreparation.release(world);
                    mc.execute(mc::stop);
                });
            }
        } catch(Exception error) { finished=true; throw new IllegalStateException("Native framebuffer review failed",error); }
    }
}
