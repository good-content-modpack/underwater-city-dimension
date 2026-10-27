package com.bettercontent.abyssal;

import com.bettercontent.abyssal.planning.CityPlanner;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AbyssalCityMod.ID)
public final class HarnessCommands {
    public static final ResourceKey<Level> DIMENSION=ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath(AbyssalCityMod.ID,"abyssal"));
    public static final ResourceKey<Level> METROPOLIS_PREVIEW=ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath(AbyssalCityMod.ID,"metropolis_preview"));
    private HarnessCommands() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        if(!Boolean.getBoolean("abyssal.harness")) return;
        event.getDispatcher().register(Commands.literal("abyssal").requires(s->s.hasPermission(2))
            .then(Commands.literal("enter").then(Commands.argument("city",IntegerArgumentType.integer(0,1)).executes(ctx->{
                ServerLevel level=ctx.getSource().getServer().getLevel(DIMENSION);
                if(level==null) throw new IllegalStateException("Prototype dimension is missing");
                int city=IntegerArgumentType.getInteger(ctx,"city");
                CityPlanner.Point center=new CityPlanner(level.getSeed()).center(city,0);
                ctx.getSource().getPlayerOrException().teleportTo(level,center.x()+0.5,1,center.z()+0.5,java.util.Set.of(),0,0);
                ctx.getSource().sendSuccess(()->Component.literal("Entered generated city "+city+". Gate 1 uses ordinary water; mystery fluid is not implemented yet."),false);
                return 1;
            })))
            .then(Commands.literal("preview").then(Commands.argument("city",IntegerArgumentType.integer(0,1)).executes(ctx->{
                ServerLevel level=ctx.getSource().getServer().getLevel(METROPOLIS_PREVIEW);
                if(level==null) throw new IllegalStateException("Metropolis preview dimension is missing; use a fresh disposable review world");
                int city=IntegerArgumentType.getInteger(ctx,"city");
                CityPlanner.Point center=new CityPlanner(level.getSeed()).center(city,0);
                ctx.getSource().getPlayerOrException().teleportTo(level,center.x()+0.5,1,center.z()+0.5,java.util.Set.of(),0,0);
                ctx.getSource().sendSuccess(()->Component.literal("EXPERIMENTAL metropolis v12 city "+city+"; vanilla-core skeleton only. Native structural, collision and visual acceptance pending."),false);
                return 1;
            })))
            .then(Commands.literal("inspect").executes(ctx->{
                ServerLevel level=ctx.getSource().getLevel();
                var pos=ctx.getSource().getPosition();
                CityPlanner planner=level.getChunkSource().getGenerator() instanceof AbyssalChunkGenerator generator
                    ? generator.planner() : new CityPlanner(level.getSeed());
                var city=planner.city(Math.floorDiv((int)Math.floor(pos.x),1024),Math.floorDiv((int)Math.floor(pos.z),1024));
                ctx.getSource().sendSuccess(()->Component.literal(city.id()+" "+city.identity()+"; 3 elevation bands; buildings="+city.buildings().size()+"; generator v"+planner.version()),false);
                return 1;
            })));
    }
}
