package eu.pb4.farmersdelightpatch.impl.config;

import com.mojang.brigadier.CommandDispatcher;
import eu.pb4.polymer.core.api.utils.PolymerUtils;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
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

/** Administrative commands for reloading the per-resource visual rules. */
public final class VisualConfigCommand {
    private VisualConfigCommand() {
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
                                "Visual config reload failed. The previous settings remain active; check the server log."));
                        return 0;
                    }

                    context.getSource().sendSuccess(() -> Component.literal(
                            "Visual rules (" + VisualResourceConfig.getRuleCount()
                                    + ") and translation entries (" + TranslationConfig.getRuleCount()
                                    + ") reloaded. Player states were refreshed; Polymer-pack language files require a pack rebuild/restart."), true);
                    return 1;
                }))
                .then(Commands.literal("status").executes(context -> {
                    context.getSource().sendSuccess(() -> Component.literal(
                            "Visual config: " + VisualResourceConfig.getConfigFile()
                                    + " | " + VisualResourceConfig.getRuleCount() + " visual rules"
                                    + " | " + TranslationConfig.getRuleCount() + " translation entries."), false);
                    return 1;
                })));
    }

    /**
     * Reloads atomically and resends player levels so block states and
     * per-viewer Polymer representations take effect immediately.
     */
    public static boolean reloadAndRefresh(MinecraftServer server) {
        if (!VisualResourceConfig.reload() || !TranslationConfig.reload()) {
            return false;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PolymerUtils.reloadLevel(player);
            TranslationConfig.sendClientOverrides(player);
        }
        return true;
    }
}
