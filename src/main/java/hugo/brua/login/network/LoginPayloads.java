package hugo.brua.login.network;

import hugo.brua.login.Login;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Définit les 3 "paquets" (payloads) échangés entre le client et le serveur, et leur enregistrement.
 *
 *   - OpenLoginScreen (serveur -> client) : "ouvre l'écran de connexion" (aucune donnée).
 *   - SubmitPassword  (client -> serveur) : "voici le mot de passe saisi".
 *   - LoginResult     (serveur -> client) : "voici le résultat (réussi + message)".
 *
 * Cette classe est dans le sourceset COMMON : les types sont donc connus des DEUX côtés (client et serveur),
 * ce qui est indispensable pour encoder/décoder les paquets. Chaque payload est un "record" (classe de données)
 * avec son identifiant unique (TYPE) et la façon de le sérialiser sur le réseau (CODEC).
 */
public final class LoginPayloads {

    private LoginPayloads() {}

    /** Serveur -> Client : demande d'ouvrir l'écran de connexion. Aucune donnée à transporter. */
    public record OpenLoginScreen() implements CustomPacketPayload {
        public static final Type<OpenLoginScreen> TYPE =
                new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("login", "open_login_screen"));
        // unit(...) = un codec pour un paquet sans donnée : on renvoie toujours la même instance.
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenLoginScreen> CODEC =
                StreamCodec.unit(new OpenLoginScreen());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> Serveur : le mot de passe saisi dans l'UI. */
    public record SubmitPassword(String password) implements CustomPacketPayload {
        public static final Type<SubmitPassword> TYPE =
                new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("login", "submit_password"));
        // composite(...) = on décrit chaque champ : ici un seul, une chaîne (le mot de passe).
        public static final StreamCodec<RegistryFriendlyByteBuf, SubmitPassword> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, SubmitPassword::password,
                        SubmitPassword::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur -> Client : résultat de la tentative (réussi ou non) + un message à afficher. */
    public record LoginResult(boolean success, String message) implements CustomPacketPayload {
        public static final Type<LoginResult> TYPE =
                new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("login", "login_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LoginResult> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.BOOL, LoginResult::success,
                        ByteBufCodecs.STRING_UTF8, LoginResult::message,
                        LoginResult::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Enregistre les TYPES de paquets. À appeler une fois au démarrage, côté commun
     * (donc exécuté à la fois sur le client et sur le serveur).
     */
    public static void registerTypes() {
        PayloadTypeRegistry.playS2C().register(OpenLoginScreen.TYPE, OpenLoginScreen.CODEC);
        PayloadTypeRegistry.playC2S().register(SubmitPassword.TYPE, SubmitPassword.CODEC);
        PayloadTypeRegistry.playS2C().register(LoginResult.TYPE, LoginResult.CODEC);
        Login.LOGGER.info("[login] Types de paquets réseau enregistrés.");
    }
}
