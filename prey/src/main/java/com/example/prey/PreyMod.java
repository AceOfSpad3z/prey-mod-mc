Java
package com.example.prey;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;

public class PreyMod implements ModInitializer {
    private Chase chase; // one chase at a time

    @Override
    public void onInitialize() {
        ModItems.init();

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            dispatcher.register(Commands.literal("prey").executes(ctx -> {
                stop();
                chase = new Chase(ctx.getSource().getPlayerOrException());
                return 1;
            }));
            dispatcher.register(Commands.literal("preystop").executes(ctx -> {
                stop();
                return 1;
            }));
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var p : server.getPlayerList().getPlayers()) {
                ModItems.tickPlayer(p, server.getTickCount());
            }
            if (chase != null && !chase.tick()) stop();
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> stop());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stop());
    }

    private void stop() {
        if (chase != null) chase.end();
        chase = null;
    }
