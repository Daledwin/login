package hugo.brua.login;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cerveau du mod : sait qui est connecté, verrouille les joueurs non connectés,
 * les déverrouille, et les expulse (kick) en cas de trop d'essais ou de délai dépassé.
 *
 * Tout est en mémoire : à chaque redémarrage du serveur plus personne n'est
 * "connecté", donc chaque joueur doit retaper le mot de passe.
 */
public final class LoginManager {

    private final LoginConfig config;
    private final KnownPlayers known;

    // NOTE : toutes ces structures ne sont lues/écrites que depuis le THREAD SERVEUR principal
    // (events de connexion, tick serveur, exécution de commande, mixin). Il n'y a pas de
    // multi-threading ici, donc de simples HashMap/HashSet suffisent (pas besoin de ConcurrentHashMap).

    // Joueurs ayant tapé le bon mot de passe pendant cette session (par UUID).
    private final Set<UUID> authenticated = new HashSet<>();

    // Mode de jeu d'origine de chaque joueur verrouillé, pour le restaurer après /login.
    private final Map<UUID, GameType> savedGameMode = new HashMap<>();

    // Position où "geler" chaque joueur verrouillé (là où il est arrivé).
    private final Map<UUID, Vec3> lockPosition = new HashMap<>();

    // Nombre de mauvais essais de mot de passe par joueur.
    private final Map<UUID, Integer> attempts = new HashMap<>();

    // Ticks restants avant expulsion (anti-squat). Absent = pas de limite de temps.
    private final Map<UUID, Integer> remainingTicks = new HashMap<>();

    public LoginManager(LoginConfig config, KnownPlayers known) {
        this.config = config;
        this.known = known;
    }

    /** Type de résultat d'une tentative de connexion. */
    public enum AttemptResult { SUCCESS, ALREADY_LOGGED_IN, WRONG_PASSWORD, KICKED }

    /** Résultat enrichi : le type + le message à montrer au joueur (réutilisé par l'écran UI). */
    public record LoginOutcome(AttemptResult result, String clientMessage) {}

    /**
     * À l'arrivée d'un joueur : connexion automatique s'il est déjà connu (a déjà tapé le mot de passe
     * par le passé), sinon verrouillage normal. Renvoie true si le joueur doit encore se connecter.
     */
    public boolean onJoin(ServerPlayer player) {
        if (config.isRememberPlayers() && known.contains(player.getUUID())) {
            authenticated.add(player.getUUID());

            String name = player.getName().getString();
            // Message personnel pour le joueur (sans mention "connexion automatique").
            player.sendSystemMessage(Component.literal(
                    "Re-bienvenue " + name + " ! Bon jeu sur le serveur.").withStyle(ChatFormatting.GREEN));
            // Annonce à tout le serveur, comme pour une connexion normale.
            broadcastJoin(player);
            return false;
        }
        lock(player);
        return true;
    }

    /** Un joueur non connu vient de se connecter : on le verrouille. */
    public void lock(ServerPlayer player) {
        UUID id = player.getUUID();

        // On sauvegarde son mode de jeu et sa position actuels, et on remet son compteur d'essais à zéro.
        // Cas particulier : s'il est DÉJÀ en spectateur (reconnexion en spectateur, ou serveur en mode
        // spectateur par défaut), on ne sauvegarde pas SPECTATOR — sinon il resterait coincé en spectateur
        // après /login. On retombe dans ce cas sur le mode de jeu par défaut du serveur.
        GameType originalMode = player.gameMode();
        if (originalMode == GameType.SPECTATOR) {
            originalMode = player.level().getServer().getDefaultGameType();
        }
        savedGameMode.put(id, originalMode);
        lockPosition.put(id, player.position());
        attempts.put(id, 0);

        // On démarre le compte à rebours d'expulsion si un délai est configuré (20 ticks = 1 seconde).
        if (config.getTimeoutSeconds() > 0) {
            remainingTicks.put(id, config.getTimeoutSeconds() * 20);
        }

        // On le passe en spectateur (il ne peut plus rien casser ni toucher).
        player.setGameMode(GameType.SPECTATOR);

        player.sendSystemMessage(Component.literal(
                "[login] Tape /login <motdepasse> pour pouvoir jouer.").withStyle(ChatFormatting.YELLOW));
    }

    /** Appelé à chaque tick serveur : gèle les joueurs verrouillés et gère le délai d'expulsion. */
    public void freezeLockedPlayers(MinecraftServer server) {
        // On itère sur une COPIE : expulser un joueur modifie la liste des joueurs connectés.
        for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (isAuthenticated(player)) {
                continue;
            }
            UUID id = player.getUUID();

            // Gel sur place.
            Vec3 pos = lockPosition.get(id);
            if (pos != null && player.distanceToSqr(pos.x, pos.y, pos.z) > 0.01) {
                player.teleportTo(pos.x, pos.y, pos.z);
            }

            // Compte à rebours d'expulsion (anti-squat).
            Integer ticks = remainingTicks.get(id);
            if (ticks != null) {
                int left = ticks - 1;
                if (left <= 0) {
                    kick(player, "Temps écoulé : tu ne t'es pas connecté à temps.");
                } else {
                    remainingTicks.put(id, left);
                }
            }
        }
    }

    /** Tente de connecter le joueur avec le mot de passe fourni. */
    public LoginOutcome tryLogin(ServerPlayer player, String entered) {
        if (isAuthenticated(player)) {
            String message = "Tu es déjà connecté.";
            player.sendSystemMessage(Component.literal("[login] " + message).withStyle(ChatFormatting.GREEN));
            return new LoginOutcome(AttemptResult.ALREADY_LOGGED_IN, message);
        }

        if (entered.equals(config.getPassword())) {
            unlock(player);

            String name = player.getName().getString();

            // Message de bienvenue personnel (visible uniquement par ce joueur).
            player.sendSystemMessage(Component.literal(
                    "Bienvenue " + name + " ! Bon jeu sur le serveur.").withStyle(ChatFormatting.GREEN));

            // Annonce diffusée à tout le serveur (tous les joueurs connectés, lui compris).
            broadcastJoin(player);
            return new LoginOutcome(AttemptResult.SUCCESS, "Bienvenue " + name + " !");
        }

        // Mauvais mot de passe : on compte l'essai.
        UUID id = player.getUUID();
        int used = attempts.getOrDefault(id, 0) + 1;
        attempts.put(id, used);

        int max = config.getMaxAttempts();
        if (max > 0 && used >= max) {
            kick(player, "Trop de tentatives de mot de passe.");
            return new LoginOutcome(AttemptResult.KICKED, "Trop de tentatives.");
        }

        // Même message pour le chat (commande) ET pour l'écran (UI), avec le décompte si activé.
        String message = (max > 0)
                ? "Mot de passe incorrect. Il te reste " + (max - used) + " essai(s)."
                : "Mot de passe incorrect. Réessaie.";
        player.sendSystemMessage(Component.literal("[login] " + message).withStyle(ChatFormatting.RED));
        return new LoginOutcome(AttemptResult.WRONG_PASSWORD, message);
    }

    /** Déverrouille : on marque le joueur connecté et on restaure son mode de jeu. */
    private void unlock(ServerPlayer player) {
        UUID id = player.getUUID();
        authenticated.add(id);

        GameType original = savedGameMode.getOrDefault(id, GameType.SURVIVAL);
        player.setGameMode(original);

        clearState(id);

        // Mémorise ce joueur pour qu'il n'ait plus à retaper le mot de passe aux prochaines connexions.
        if (config.isRememberPlayers()) {
            known.add(id, player.getName().getString());
        }
    }

    /** Annonce à tout le serveur qu'un joueur a rejoint (message doré, visible par tous). */
    private void broadcastJoin(ServerPlayer player) {
        player.level().getServer().getPlayerList().broadcastSystemMessage(
                Component.literal(player.getName().getString() + " a rejoint le serveur !")
                        .withStyle(ChatFormatting.GOLD), false);
    }

    /** Expulse le joueur avec un message, et nettoie son état. */
    private void kick(ServerPlayer player, String reason) {
        clearState(player.getUUID());
        player.connection.disconnect(Component.literal("[login] " + reason));
    }

    /** Le joueur s'est déconnecté : on nettoie tout ce qui le concerne. */
    public void onDisconnect(UUID id) {
        authenticated.remove(id);
        clearState(id);
    }

    /** Oublie l'état de verrouillage d'un joueur (sans toucher à son statut "connecté"). */
    private void clearState(UUID id) {
        savedGameMode.remove(id);
        lockPosition.remove(id);
        attempts.remove(id);
        remainingTicks.remove(id);
    }

    public boolean isAuthenticated(ServerPlayer player) {
        return authenticated.contains(player.getUUID());
    }
}
