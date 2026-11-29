package com.example.autotrader;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/**
 * Entry point. Configuration is done entirely through /autotrader chat
 * commands (stand where you want, run the "set..." command) rather than
 * a config screen, to keep this template small - add a Screen later if
 * you want a GUI like WhyEnchant's.
 */
public class AutoTraderClient implements ClientModInitializer {
    public static final String MOD_ID = "autotrader";

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Bot.INSTANCE.tick());
        Hud.register();

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(literal("autotrader")
                    .then(literal("setvillager").executes(ctx -> {
                        saveHere(p -> ModConfig.get().villagerPos = p);
                        return 1;
                    }))
                    .then(literal("setchest").executes(ctx -> {
                        saveHere(p -> ModConfig.get().depositChest = p);
                        return 1;
                    }))
                    .then(literal("setemeraldchest").executes(ctx -> {
                        saveHere(p -> ModConfig.get().emeraldChest = p);
                        return 1;
                    }))
                    .then(literal("face").then(argument("dir", word())
                            .suggests((ctx, b) -> {
                                for (String s : new String[]{"north", "south", "east", "west"}) b.suggest(s);
                                return b.buildFuture();
                            })
                            .executes(ctx -> {
                                ModConfig.get().villagerFace = StringArgumentType.getString(ctx, "dir");
                                ModConfig.get().save();
                                msg("facing set to " + ModConfig.get().villagerFace);
                                return 1;
                            })))
                    .then(literal("slot").then(argument("n", IntegerArgumentType.integer(0, 10))
                            .executes(ctx -> {
                                ModConfig.get().tradeSlot = IntegerArgumentType.getInteger(ctx, "n");
                                ModConfig.get().save();
                                msg("trade slot set to " + ModConfig.get().tradeSlot);
                                return 1;
                            })))
                    .then(literal("start").executes(ctx -> {
                        Bot.INSTANCE.start();
                        msg("started: " + Bot.INSTANCE.status);
                        return 1;
                    }))
                    .then(literal("stop").executes(ctx -> {
                        Bot.INSTANCE.stop("user requested");
                        msg("stopped");
                        return 1;
                    }))
                    .then(literal("status").executes(ctx -> {
                        msg(Bot.INSTANCE.status + " | bought=" + ModConfig.get().bought
                                + " emeraldsSpent=" + ModConfig.get().emeraldsSpent
                                + " restocks=" + ModConfig.get().restocks);
                        return 1;
                    })));
        });
    }

    private interface PosSetter { void set(ModConfig.SavedPos p); }

    private static void saveHere(PosSetter setter) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        var bp = mc.player.blockPosition();
        var dim = mc.level.dimension().location().toString();
        setter.set(new ModConfig.SavedPos(bp.getX(), bp.getY(), bp.getZ(), dim));
        ModConfig.get().save();
        msg("saved position " + bp + " in " + dim);
    }

    private static void msg(String text) {
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[AutoTrader] " + text), false);
    }
}
