package nas.middleware;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public final class FileController {
    private static final String ADMIN_HEADER = "X-ADMIN-TOKEN";

    private final Env env;

    public FileController(Env env) {
        this.env = env;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@RequestHeader HttpHeaders headers,
                                    @RequestParam("file") MultipartFile file) throws IOException {
        if (!isAdmin(headers)) return ResponseEntity.status(401).body("unauthorized");

        String id = UUID.randomUUID().toString();
        Path partial = env.storageDir().resolve(id + ".part");
        Path target = env.storageDir().resolve(id + ".bin");
        try {
            long size;
            try (InputStream input = file.getInputStream()) {
                size = Files.copy(input, partial);
            }
            Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
            return ResponseEntity.ok(new UploadResult(id, size));
        } catch (IOException error) {
            try {
                Files.deleteIfExists(partial);
            } catch (IOException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    @PostMapping("/link")
    public ResponseEntity<?> createLink(@RequestHeader HttpHeaders headers,
                                        @RequestParam("id") String id,
                                        @RequestParam(value = "ttl", defaultValue = "300") long ttlSeconds) throws IOException {
        if (!isAdmin(headers)) return ResponseEntity.status(401).body("unauthorized");
        if (ttlSeconds < 1 || ttlSeconds > env.maxLinkTtlSeconds()) {
            return ResponseEntity.badRequest().body("ttl outside configured bounds");
        }
        if (storedFile(id).isEmpty()) return ResponseEntity.status(404).body("not found");

        long expiresAt = Instant.now().getEpochSecond() + ttlSeconds;
        String token = TokenUtil.issue(id + "|" + expiresAt, env.hmacSecret());
        return ResponseEntity.ok(new LinkResult("/api/dl?token=" + token, expiresAt));
    }

    @GetMapping("/dl")
    public ResponseEntity<?> download(@RequestParam("token") String token,
                                      @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) throws IOException {
        Optional<String> verified = TokenUtil.verify(token, env.hmacSecret());
        if (verified.isEmpty()) return ResponseEntity.status(403).body("bad token");

        String payload = verified.get();
        int separator = payload.lastIndexOf('|');
        if (separator < 1) return ResponseEntity.badRequest().body("bad payload");
        long expiresAt;
        try {
            expiresAt = Long.parseLong(payload.substring(separator + 1));
        } catch (NumberFormatException error) {
            return ResponseEntity.badRequest().body("bad payload");
        }
        if (Instant.now().getEpochSecond() >= expiresAt) {
            return ResponseEntity.status(410).body("expired");
        }

        String id = payload.substring(0, separator);
        Optional<Path> target = storedFile(id);
        if (target.isEmpty()) return ResponseEntity.status(404).body("not found");
        Path file = target.get();
        long size = Files.size(file);
        String etag = '"' + id + '-' + Long.toHexString(size) + '"';
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(304).eTag(etag).build();
        }

        Resource resource = new FileSystemResource(file);
        return ResponseEntity.ok()
                .eTag(etag)
                .lastModified(Files.getLastModifiedTime(file).toMillis())
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(id + ".bin").build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(size)
                .body(resource);
    }

    private boolean isAdmin(HttpHeaders headers) {
        String supplied = headers.getFirst(ADMIN_HEADER);
        return supplied != null && MessageDigest.isEqual(
                env.adminToken(), supplied.getBytes(StandardCharsets.UTF_8));
    }

    private Optional<Path> storedFile(String id) throws IOException {
        try {
            String canonical = UUID.fromString(id).toString();
            if (!canonical.equals(id.toLowerCase(Locale.ROOT))) return Optional.empty();
            Path candidate = env.storageDir().resolve(canonical + ".bin");
            if (!Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
            Path real = candidate.toRealPath();
            return real.getParent().equals(env.storageDir()) ? Optional.of(real) : Optional.empty();
        } catch (IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    record UploadResult(String id, long size) {}
    record LinkResult(String url, long expiresAt) {}
}
