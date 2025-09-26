// src/main/java/nas/middleware/Env.java
package nas.middleware;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

public final class Env {
    // Dossier racine où on lit/écrit les fichiers (change via variable d'env BASE_DIR)
    public static final Path BASE_DIR = Paths.get(
        System.getenv().getOrDefault("BASE_DIR", "C:/tmp/nas-data") // sous Linux: "/tmp/nas-data"
    ).toAbsolutePath().normalize();

    // Secret HMAC pour signer les liens (BASE64) — change-le absolument!
    public static final byte[] HMAC_SECRET = Base64.getDecoder().decode(
        System.getenv().getOrDefault("SECRET_B64", "dGhpc19pc19hX3Zlcnlfc2ltcGxlX3NlY3JldA==")
    );

    // Jeton admin simple pour autoriser /upload et /link (X-ADMIN-TOKEN)
    public static final String ADMIN_TOKEN =
        System.getenv().getOrDefault("ADMIN_TOKEN", "change-me-now");

    private Env() {}
}
