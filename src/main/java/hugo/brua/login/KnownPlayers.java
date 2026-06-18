package hugo.brua.login;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Mémorise les joueurs qui se sont déjà connectés au moins une fois avec le bon mot de passe,
 * pour qu'ils n'aient plus à le retaper.
 *
 * La liste est sauvegardée dans le fichier  config/login-known-players.txt
 * (une ligne par joueur : "&lt;uuid&gt; &lt;pseudo&gt;"). Seul l'UUID est lu ; le pseudo est juste là
 * pour que le fichier reste lisible à l'œil.
 */
public final class KnownPlayers {

    private final Path file;
    private final Set<UUID> uuids;

    private KnownPlayers(Path file, Set<UUID> uuids) {
        this.file = file;
        this.uuids = uuids;
    }

    /** Charge la liste depuis le fichier (s'il existe). */
    public static KnownPlayers load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("login-known-players.txt");
        Set<UUID> uuids = new HashSet<>();

        if (Files.exists(file)) {
            try {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (String line : lines) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue; // ligne vide ou commentaire
                    }
                    // Format "<uuid> <pseudo>" : on ne garde que le 1er mot (l'UUID).
                    String first = trimmed.split("\\s+")[0];
                    try {
                        uuids.add(UUID.fromString(first));
                    } catch (IllegalArgumentException ignored) {
                        // ligne mal formée : on l'ignore sans planter
                    }
                }
            } catch (IOException e) {
                Login.LOGGER.error("[login] Lecture impossible de {}.", file, e);
            }
        }

        Login.LOGGER.info("[login] {} joueur(s) déjà connu(s) chargé(s).", uuids.size());
        return new KnownPlayers(file, uuids);
    }

    public boolean contains(UUID id) {
        return uuids.contains(id);
    }

    /** Ajoute un joueur à la liste (mémoire + fichier), s'il n'y est pas déjà. */
    public void add(UUID id, String name) {
        if (!uuids.add(id)) {
            return; // déjà connu : rien à écrire
        }
        try {
            Files.createDirectories(file.getParent());
            String line = id + " " + name + System.lineSeparator();
            Files.writeString(file, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Login.LOGGER.error("[login] Écriture impossible dans {}.", file, e);
        }
    }
}
