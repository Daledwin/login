package hugo.brua.login;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Déclare la commande /login <motdepasse>.
 */
public final class LoginCommand {

    private LoginCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, LoginManager manager) {
        dispatcher.register(
            Commands.literal("login")
                // "/login" tout seul -> on rappelle comment l'utiliser.
                .executes(ctx -> {
                    ctx.getSource().sendFailure(
                            Component.literal("Utilisation : /login <motdepasse>").withStyle(ChatFormatting.RED));
                    return 0;
                })
                // "/login <motdepasse>"
                .then(Commands.argument("motdepasse", StringArgumentType.greedyString())
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        String entered = StringArgumentType.getString(ctx, "motdepasse");
                        manager.tryLogin(player, entered);
                        return 1;
                    })
                )
        );
    }
}
