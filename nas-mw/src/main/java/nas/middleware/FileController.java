// src/main/java/nas/middleware/FileController.java
package nas.middleware;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.*;
import java.time.Instant;

@RestController
@RequestMapping("/api")
public class FileController {

    private boolean isAdmin(HttpHeaders headers) {
        String tok = headers.getFirst("X-ADMIN-TOKEN");
        return tok != null && tok.equals(Env.ADMIN_TOKEN);
    }

    @PostMapping("/upload")
    public ResponseEntity<String> upload(@RequestHeader HttpHeaders hdr,
                                         @RequestParam("file") MultipartFile file,
                                         @RequestParam(value="subdir", required=false) String subdir) throws IOException {
        if (!isAdmin(hdr)) return ResponseEntity.status(401).body("unauthorized");

        String cleanName = StringUtils.cleanPath(file.getOriginalFilename());
        if (cleanName.isBlank() || cleanName.contains(".."))
            return ResponseEntity.badRequest().body("bad filename");

        Path targetDir = (subdir==null || subdir.isBlank())
                ? Env.BASE_DIR.resolve("inbox")
                : Env.BASE_DIR.resolve(subdir).normalize();

        Files.createDirectories(targetDir);
        if (!targetDir.startsWith(Env.BASE_DIR))
            return ResponseEntity.status(403).body("path outside base dir");

        Path target = targetDir.resolve(cleanName).normalize();
        try (InputStream is = file.getInputStream()) {
            Files.copy(is, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return ResponseEntity.ok("stored=" + target.toString());
    }

    @PostMapping("/link")
    public ResponseEntity<String> createLink(@RequestHeader HttpHeaders hdr,
                                             @RequestParam("path") String relPath,
                                             @RequestParam(value="ttl", defaultValue="300") long ttlSec) throws IOException {
        if (!isAdmin(hdr)) return ResponseEntity.status(401).body("unauthorized");

        Path target = Env.BASE_DIR.resolve(relPath).normalize();
        if (!target.startsWith(Env.BASE_DIR) || !Files.exists(target) || Files.isDirectory(target))
            return ResponseEntity.status(404).body("not found");

        long exp = Instant.now().getEpochSecond() + ttlSec;
        String payload = target.toString() + "|" + exp;
        String token = TokenUtil.b64u(payload) + "." + TokenUtil.sign(payload);
        return ResponseEntity.ok("/api/dl?token=" + token);
    }

    @GetMapping("/dl")
    public ResponseEntity<?> download(@RequestParam("token") String token) throws IOException {
        int dot = token.lastIndexOf('.');
        if (dot < 1) return ResponseEntity.badRequest().body("bad token");

        String payload = TokenUtil.ub64u(token.substring(0, dot));
        String sig = token.substring(dot+1);
        if (!TokenUtil.sign(payload).equals(sig))
            return ResponseEntity.status(403).body("bad signature");

        String[] parts = payload.split("\\|");
        if (parts.length != 2) return ResponseEntity.badRequest().body("bad payload");

        Path file = Paths.get(parts[0]);
        long exp = Long.parseLong(parts[1]);
        if (Instant.now().getEpochSecond() > exp)
            return ResponseEntity.status(410).body("expired");

        if (!file.startsWith(Env.BASE_DIR) || !Files.exists(file) || Files.isDirectory(file))
            return ResponseEntity.status(404).body("not found");

        InputStreamResource res = new InputStreamResource(Files.newInputStream(file));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getFileName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(Files.size(file))
                .body(res);
    }
}
