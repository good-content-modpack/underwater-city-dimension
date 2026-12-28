package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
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
    private HarnessCommands() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        if(!Boolean.getBoolean("abyssal.harness")) return;
        event.getDispatcher().register(Commands.literal("abyssal").requires(s->s.hasPermission(2))
            .then(Commands.literal("enter").then(Commands.argument("city",IntegerArgumentType.integer(0,1)).executes(ctx->{
                ServerLevel level=ctx.getSource().getServer().getLevel(DIMENSION);
                if(level==null) {
                    ctx.getSource().sendFailure(Component.literal("Abyssal Metropolis dimension is missing; use a fresh v12 fixture."));
                    return 0;
                }
                int city=IntegerArgumentType.getInteger(ctx,"city");
                if(!(level.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator generator)) {
                    ctx.getSource().sendFailure(Component.literal("This world does not use the Abyssal Metropolis v12 generator."));
                    return 0;
                }
                CityPlanner.Point center=generator.planner().center(city,0);
                if(!ctx.getSource().getPlayerOrException().teleportTo(level,center.x()+0.5,1,center.z()+0.5,java.util.Set.of(),0,0)) {
                    ctx.getSource().sendFailure(Component.literal("Travel to Abyssal Metropolis was refused."));
                    return 0;
                }
                ctx.getSource().sendSuccess(()->Component.literal("Entered Abyssal Metropolis city "+city+" (generator v12)."),false);
                return 1;
            })))
            .then(Commands.literal("inspect").executes(ctx->{
                ServerLevel level=ctx.getSource().getLevel();
                var pos=ctx.getSource().getPosition();
                if(!(level.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator generator)) {
                    ctx.getSource().sendFailure(Component.literal("This world does not use the Abyssal Metropolis generator."));
                    return 0;
                }
                CityPlanner planner=generator.planner();
                var city=planner.city(Math.floorDiv((int)Math.floor(pos.x),1024),Math.floorDiv((int)Math.floor(pos.z),1024));
                ctx.getSource().sendSuccess(()->Component.literal(city.id()+" "+city.identity()+"; buildings="+city.buildings().size()+"; generator v"+planner.version()),false);
                return 1;
            })));
    }
}
