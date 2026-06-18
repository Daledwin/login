package hugo.brua.login.client;

import hugo.brua.login.network.LoginPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * L'écran de connexion (UI). Côté CLIENT uniquement (sourceset src/client).
 *
 * Affiche un champ "mot de passe" masqué + un bouton "Se connecter".
 * Au clic (ou touche Entrée), on envoie le mot de passe au serveur via un paquet ; le serveur valide,
 * déverrouille et renvoie le résultat (qui ferme l'écran si c'est bon).
 * On ne peut pas fermer l'écran avec Échap : il faut se connecter.
 */
public class LoginScreen extends Screen {

	// Codes touches GLFW : Entrée et Entrée du pavé numérique.
	private static final int KEY_ENTER = 257;
	private static final int KEY_KP_ENTER = 335;

	private EditBox passwordBox;
	private Button submitButton;
	// true entre l'envoi du mot de passe et la réponse du serveur : empêche les double-envois.
	private boolean pending = false;
	// Petit message d'état affiché sous le bouton (erreur, "vérification...", etc.).
	private Component feedback = Component.literal("");

	public LoginScreen() {
		super(Component.literal("Connexion requise"));
	}

	@Override
	protected void init() {
		int centerX = this.width / 2;
		int middleY = this.height / 2;

		// Champ de saisie du mot de passe.
		this.passwordBox = new EditBox(this.font, centerX - 100, middleY - 10, 200, 20,
				Component.literal("Mot de passe"));
		this.passwordBox.setMaxLength(64);
		this.passwordBox.setHint(Component.literal("Mot de passe..."));
		// Masque la saisie : on affiche des étoiles à la place des vrais caractères.
		this.passwordBox.addFormatter((text, index) ->
				FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
		this.addRenderableWidget(this.passwordBox);
		this.setInitialFocus(this.passwordBox);

		// Bouton de validation.
		this.submitButton = Button.builder(Component.literal("Se connecter"), btn -> submit())
				.bounds(centerX - 100, middleY + 20, 200, 20)
				.build();
		this.addRenderableWidget(this.submitButton);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Entrée (clavier ou pavé num.) = valider, comme un clic sur le bouton.
		if (event.key() == KEY_ENTER || event.key() == KEY_KP_ENTER) {
			submit();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Envoie le mot de passe saisi au serveur (une seule tentative à la fois). */
	private void submit() {
		if (pending) {
			return; // un envoi est déjà en attente de réponse
		}
		String password = this.passwordBox.getValue();
		if (password.isEmpty()) {
			this.feedback = Component.literal("Entre un mot de passe.").withStyle(ChatFormatting.RED);
			return;
		}
		// On verrouille le formulaire le temps d'avoir la réponse (évite les clics multiples qui
		// compteraient comme plusieurs essais et pourraient déclencher un kick).
		pending = true;
		this.submitButton.active = false;
		this.passwordBox.setEditable(false);
		ClientPlayNetworking.send(new LoginPayloads.SubmitPassword(password));
		this.feedback = Component.literal("Vérification...").withStyle(ChatFormatting.GRAY);
	}

	/** Appelé quand le serveur renvoie le résultat de la tentative. */
	public void onResult(boolean success, String message) {
		if (success) {
			this.onClose(); // ferme l'écran -> retour au jeu
			return;
		}
		// Échec : on réactive le formulaire pour réessayer, et on affiche le message du serveur.
		pending = false;
		this.submitButton.active = true;
		this.passwordBox.setEditable(true);
		this.passwordBox.setValue("");
		this.feedback = Component.literal(message).withStyle(ChatFormatting.RED);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		// Fond sombre pour bien lire le texte.
		guiGraphics.fill(0, 0, this.width, this.height, 0xC0101010);
		super.render(guiGraphics, mouseX, mouseY, partialTick);
		guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 40, 0xFFFFFF);
		guiGraphics.drawCenteredString(this.font, this.feedback, this.width / 2, this.height / 2 + 46, 0xFFFFFF);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		// On empêche la fermeture avec Échap : le joueur doit se connecter.
		return false;
	}
}
