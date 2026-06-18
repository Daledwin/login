package hugo.brua.login.client;

import hugo.brua.login.network.LoginPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public class LoginClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Le serveur demande d'ouvrir l'écran de connexion -> on l'ouvre (sur le thread du jeu).
		ClientPlayNetworking.registerGlobalReceiver(LoginPayloads.OpenLoginScreen.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> client.setScreen(new LoginScreen()));
		});

		// Le serveur renvoie le résultat d'une tentative -> on met à jour l'écran (ferme si OK).
		ClientPlayNetworking.registerGlobalReceiver(LoginPayloads.LoginResult.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			client.execute(() -> {
				if (client.screen instanceof LoginScreen screen) {
					screen.onResult(payload.success(), payload.message());
				}
			});
		});
	}
}
