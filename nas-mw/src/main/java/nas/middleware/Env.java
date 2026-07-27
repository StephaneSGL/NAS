package nas.middleware;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

public final class Env {
    // Root directory for stored files. Override with BASE_DIR.
    public static final Path BASE_DIR = Paths.get(
        System.getenv().getOrDefault("BASE_DIR", "C:/tmp/nas-data")
    ).toAbsolutePath().normalize();

    // HMAC signing secret. There is intentionally no insecure fallback.
    public static final byte[] HMAC_SECRET = Base64.getDecoder().decode(required("SECRET_B64"));

    // Token protecting /upload and /link (X-ADMIN-TOKEN).
    public static final String ADMIN_TOKEN = required("ADMIN_TOKEN");

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

    private Env() {}
}
