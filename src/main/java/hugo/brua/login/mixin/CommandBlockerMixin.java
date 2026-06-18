package hugo.brua.login.mixin;

import com.mojang.brigadier.ParseResults;
import hugo.brua.login.Login;
import hugo.brua.login.LoginManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin = code injecté dans une classe de Minecraft.
 *
 * Ici on s'injecte tout au DÉBUT (@At("HEAD")) de Commands.performCommand(...),
 * la méthode par laquelle passent TOUTES les commandes exécutées par un joueur.
 * Si le joueur n'est pas connecté et que ce n'est pas /login, on annule la commande.
 */
@Mixin(Commands.class)
public class CommandBlockerMixin {

	@Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
	private void login$blockCommandsUntilLoggedIn(ParseResults<CommandSourceStack> parseResults, String command, CallbackInfo ci) {
		LoginManager manager = Login.getManager();
		if (manager == null) {
			return; // Mod pas encore initialisé : on ne bloque rien.
		}

		// La "source" d'une commande peut être un joueur, la console, un bloc de commande...
		ServerPlayer player = parseResults.getContext().getSource().getPlayer();
		if (player == null) {
			return; // Pas un joueur (console / bloc de commande) : on laisse passer.
		}

		if (manager.isAuthenticated(player)) {
			return; // Déjà connecté : toutes les commandes sont permises.
		}

		// "command" est la commande sans le "/" (ex : "gamemode creative" ou "login bloom-ai").
		String trimmed = command.trim();
		if (trimmed.equals("login") || trimmed.startsWith("login ")) {
			return; // On autorise uniquement la commande /login.
		}

		// Joueur non connecté qui tente une autre commande -> on bloque.
		player.sendSystemMessage(Component.literal(
				"[login] Connecte-toi d'abord : /login <motdepasse>").withStyle(ChatFormatting.RED));
		ci.cancel();
	}
}
