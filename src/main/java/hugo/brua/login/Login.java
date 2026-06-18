package hugo.brua.login;

import hugo.brua.login.network.LoginPayloads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Login implements ModInitializer {
	public static final String MOD_ID = "login";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	// Instance partagée du gestionnaire, rendue accessible au mixin et au réseau.
	private static LoginManager manager;

	public static LoginManager getManager() {
		return manager;
	}

	@Override
	public void onInitialize() {
		// 1) Charge la config (crée config/login.properties au 1er lancement).
		LoginConfig config = LoginConfig.load();
		KnownPlayers known = KnownPlayers.load();
		manager = new LoginManager(config, known);
		LOGGER.info("[login] Mod démarré. Les joueurs devront taper /login (ou utiliser l'écran) pour jouer.");

		// 2) Enregistre les types de paquets réseau (indispensable côté client ET serveur).
		LoginPayloads.registerTypes();

		// 3) Réception serveur du mot de passe envoyé par l'UI du client.
		ServerPlayNetworking.registerGlobalReceiver(LoginPayloads.SubmitPassword.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			LoginManager.LoginOutcome outcome = manager.tryLogin(player, payload.password());
			switch (outcome.result()) {
				case SUCCESS, ALREADY_LOGGED_IN ->
						ServerPlayNetworking.send(player, new LoginPayloads.LoginResult(true, outcome.clientMessage()));
				case WRONG_PASSWORD ->
						ServerPlayNetworking.send(player, new LoginPayloads.LoginResult(false, outcome.clientMessage()));
				case KICKED -> {
					// Joueur expulsé (trop d'essais) : inutile de répondre, la déconnexion prend le relais.
				}
			}
		});

		// 4) Joueur qui rejoint -> on le verrouille, et si son client a le mod, on lui ouvre l'écran.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			boolean needsLogin = manager.onJoin(player);
			if (needsLogin && ServerPlayNetworking.canSend(player, LoginPayloads.OpenLoginScreen.TYPE)) {
				ServerPlayNetworking.send(player, new LoginPayloads.OpenLoginScreen());
			}
		});

		// 5) Joueur qui se déconnecte -> on nettoie son état.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			manager.onDisconnect(handler.player.getUUID());
		});

		// 6) Chaque tick serveur -> gel des joueurs non connectés + gestion du délai d'expulsion.
		ServerTickEvents.END_SERVER_TICK.register(manager::freezeLockedPlayers);

		// 7) Enregistrement de la commande /login (secours pour les clients sans le mod).
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			LoginCommand.register(dispatcher, manager);
		});
	}
}
