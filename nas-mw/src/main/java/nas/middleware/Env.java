package nas.middleware;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Component
public final class Env {
    private static final int MIN_SECRET_BYTES = 32;

    private final Path storageDir;
    private final byte[] hmacSecret;
    private final byte[] adminToken;
    private final long maxLinkTtlSeconds;

    public Env(@Value("${BASE_DIR:C:/tmp/nas-data}") String baseDir,
               @Value("${SECRET_B64:}") String secretB64,
               @Value("${ADMIN_TOKEN:}") String adminToken,
               @Value("${MAX_LINK_TTL_SECONDS:3600}") long maxLinkTtlSeconds) throws IOException {
        this.hmacSecret = decodeSecret(secretB64);
        this.adminToken = requireAdminToken(adminToken);
        if (maxLinkTtlSeconds < 1 || maxLinkTtlSeconds > 86_400) {
            throw new IllegalStateException("MAX_LINK_TTL_SECONDS must be between 1 and 86400");
        }
        this.maxLinkTtlSeconds = maxLinkTtlSeconds;

        Path root = Path.of(baseDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
        Path realRoot = root.toRealPath();
        Path inbox = realRoot.resolve("inbox");
        Files.createDirectories(inbox);
        this.storageDir = inbox.toRealPath();
        if (!storageDir.startsWith(realRoot)) {
            throw new IllegalStateException("Storage directory escapes BASE_DIR");
        }
    }

    Path storageDir() {
        return storageDir;
    }

    byte[] hmacSecret() {
        return hmacSecret;
    }

    byte[] adminToken() {
        return adminToken;
    }

    long maxLinkTtlSeconds() {
        return maxLinkTtlSeconds;
    }

    private static byte[] decodeSecret(String value) {
        try {
            byte[] secret = Base64.getDecoder().decode(value);
            if (secret.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException("SECRET_B64 must decode to at least 32 bytes");
            }
            return secret;
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("SECRET_B64 must be valid Base64", error);
        }
    }

    private static byte[] requireAdminToken(String value) {
        byte[] token = value.getBytes(StandardCharsets.UTF_8);
        if (token.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("ADMIN_TOKEN must contain at least 32 UTF-8 bytes");
        }
        return token;
    }
}
