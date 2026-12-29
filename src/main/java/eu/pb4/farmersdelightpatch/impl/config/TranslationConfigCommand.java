package eu.pb4.farmersdelightpatch.impl.config;

import com.mojang.brigadier.CommandDispatcher;
import eu.pb4.polymer.core.api.utils.PolymerUtils;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;

/** Administrative commands for the translation-key overrides only. */
public final class TranslationConfigCommand {
    private TranslationConfigCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) ->
                registerCommands(dispatcher, buildContext));
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                         CommandBuildContext buildContext) {
        dispatcher.register(Commands.literal("fdpatch")
                .requires(Commands.hasPermission(new PermissionCheck.Require(
                        new Permission.HasCommandLevel(PermissionLevel.byId(2)))))
                .then(Commands.literal("reload").executes(context -> {
                    if (!reloadAndRefresh(context.getSource().getServer())) {
                        context.getSource().sendFailure(Component.literal(
                                "Translation config reload failed. Previous translations remain active; check the server log."));
                        return 0;
                    }

                    context.getSource().sendSuccess(() -> Component.literal(
                            "Reloaded " + TranslationConfig.getRuleCount()
                                    + " translation entries and refreshed connected players. Resource-pack language assets "
                                    + "are updated the next time Polymer regenerates its pack."), true);
                    return 1;
                }))
                .then(Commands.literal("status").executes(context -> {
                    context.getSource().sendSuccess(() -> Component.literal(
                            "Translation config: " + TranslationConfig.getConfigFile()
                                    + " | " + TranslationConfig.getRuleCount() + " translation entries."), false);
                    return 1;
                })));
    }

    public static boolean reloadAndRefresh(MinecraftServer server) {
        if (!TranslationConfig.reload()) {
            return false;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PolymerUtils.reloadLevel(player);
            TranslationConfig.sendClientOverrides(player);
        }
        return true;
    }
}
