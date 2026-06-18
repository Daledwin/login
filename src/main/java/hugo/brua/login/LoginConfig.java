package hugo.brua.login;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Charge (et crée au besoin) le fichier de configuration du mod :
 *   <dossier du serveur>/config/login.properties
 *
 * Clés :
 *   password          = mot de passe partagé (défaut : bloom-ai)
 *   max-attempts      = nb de mauvais essais avant kick (0 = illimité, défaut : 3)
 *   timeout-seconds   = délai avant kick si pas connecté (0 = aucun, défaut : 60)
 *   remember-players  = retenir les joueurs déjà connectés (true/false, défaut : true)
 */
public final class LoginConfig {

    private static final String DEFAULT_PASSWORD = "bloom-ai";
    private static final int DEFAULT_MAX_ATTEMPTS = 3;       // 0 = illimité
    private static final int DEFAULT_TIMEOUT_SECONDS = 60;   // 0 = pas de limite de temps
    private static final boolean DEFAULT_REMEMBER_PLAYERS = true;

    private final String password;
    private final int maxAttempts;
    private final int timeoutSeconds;
    private final boolean rememberPlayers;

    private LoginConfig(String password, int maxAttempts, int timeoutSeconds, boolean rememberPlayers) {
        this.password = password;
        this.maxAttempts = maxAttempts;
        this.timeoutSeconds = timeoutSeconds;
        this.rememberPlayers = rememberPlayers;
    }

    public String getPassword() {
        return password;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public boolean isRememberPlayers() {
        return rememberPlayers;
    }

    /**
     * Lit config/login.properties. Si le fichier n'existe pas, il est créé avec
     * les valeurs par défaut. Renvoie toujours une config valide.
     */
    public static LoginConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("login.properties");
        Properties properties = new Properties();

        if (Files.exists(path)) {
            // Le fichier existe : on le lit.
            try (InputStream in = Files.newInputStream(path)) {
                properties.load(in);
            } catch (IOException e) {
                Login.LOGGER.error("[login] Lecture impossible de {}, valeurs par défaut utilisées.", path, e);
            }
        } else {
            // Le fichier n'existe pas : on le crée avec les valeurs par défaut.
            properties.setProperty("password", DEFAULT_PASSWORD);
            properties.setProperty("max-attempts", Integer.toString(DEFAULT_MAX_ATTEMPTS));
            properties.setProperty("timeout-seconds", Integer.toString(DEFAULT_TIMEOUT_SECONDS));
            properties.setProperty("remember-players", Boolean.toString(DEFAULT_REMEMBER_PLAYERS));
            try {
                Files.createDirectories(path.getParent());
                try (OutputStream out = Files.newOutputStream(path)) {
                    properties.store(out,
                            "Config du mod login. "
                          + "password = mot de passe partage ; "
                          + "max-attempts = essais avant kick (0 = illimite) ; "
                          + "timeout-seconds = delai avant kick si pas connecte (0 = aucun) ; "
                          + "remember-players = retenir les joueurs deja connectes (true/false). "
                          + "Redemarre le serveur apres modification.");
                }
                Login.LOGGER.info("[login] Fichier de config créé : {}", path);
            } catch (IOException e) {
                Login.LOGGER.error("[login] Création impossible de {}.", path, e);
            }
        }

        String password = properties.getProperty("password", DEFAULT_PASSWORD);
        int maxAttempts = parseInt(properties.getProperty("max-attempts"), DEFAULT_MAX_ATTEMPTS);
        int timeoutSeconds = parseInt(properties.getProperty("timeout-seconds"), DEFAULT_TIMEOUT_SECONDS);
        boolean rememberPlayers = parseBool(properties.getProperty("remember-players"), DEFAULT_REMEMBER_PLAYERS);
        return new LoginConfig(password, maxAttempts, timeoutSeconds, rememberPlayers);
    }

    /** Lit un entier depuis la config ; en cas de valeur absente ou invalide, renvoie la valeur par défaut. */
    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Math.max(0, Integer.parseInt(value.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Lit un booléen (true/false) depuis la config ; valeur absente ou invalide -> valeur par défaut. */
    private static boolean parseBool(String value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        String v = value.trim().toLowerCase();
        if (v.equals("true")) {
            return true;
        }
        if (v.equals("false")) {
            return false;
        }
        return fallback;
    }
}
