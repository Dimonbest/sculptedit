package dev.sculptedit.fabric;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.sk89q.worldedit.fabric.FabricAdapter;
import dev.sculptedit.we.Commands;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Единственный класс, зависящий от Fabric и Minecraft. */
public final class SculptEditMod implements ModInitializer {
    private final Commands commands = new Commands();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> Commands.registerParsers());

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(net.minecraft.commands.Commands.literal("se")
                        .executes(context -> run(context.getSource(), "help"))
                        .then(net.minecraft.commands.Commands.argument("args", StringArgumentType.greedyString())
                                .suggests((context, builder) -> {
                                    Commands.SUBCOMMANDS.stream()
                                            .filter(s -> s.startsWith(builder.getRemaining()))
                                            .forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(context -> run(context.getSource(),
                                        StringArgumentType.getString(context, "args"))))));
    }

    private int run(CommandSourceStack source, String input) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Команда /se доступна только игроку"));
            return 0;
        }
        commands.run(FabricAdapter.adaptPlayer(player), input);
        return 1;
    }
}
