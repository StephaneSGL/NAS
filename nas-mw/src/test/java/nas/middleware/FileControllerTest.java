package nas.middleware;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Comparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "BASE_DIR=target/test-storage",
        "ADMIN_TOKEN=0123456789abcdef0123456789abcdef",
        "SECRET_B64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "MAX_LINK_TTL_SECONDS=600"
})
@AutoConfigureMockMvc
class FileControllerTest {
    private static final String ADMIN_TOKEN = "0123456789abcdef0123456789abcdef";

    @Autowired MockMvc mockMvc;
    @Autowired Env env;
    @Autowired ApiExceptionHandler exceptionHandler;

    @BeforeEach
    void clearStorage() throws Exception {
        try (var files = Files.list(env.storageDir())) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (Exception error) {
                    throw new RuntimeException(error);
                }
            });
        }
    }

    @Test
    void uploadRequiresAdminAndUsesServerGeneratedName() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "../../escape.txt", "text/plain", "secret".getBytes());
        mockMvc.perform(MockMvcRequestBuilders.multipart("/api/upload").file(file))
                .andExpect(status().isUnauthorized());

        MvcResult result = upload(file);
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(id).matches("[0-9a-f-]{36}");
        assertThat(Files.readString(env.storageDir().resolve(id + ".bin"))).isEqualTo("secret");
        try (var files = Files.list(env.storageDir())) {
            assertThat(files.map(path -> path.getFileName().toString()).toList())
                    .containsExactly(id + ".bin");
        }
    }

    @Test
    void signedDownloadSupportsEtagsRangesAndExpiry() throws Exception {
        String id = JsonPath.read(upload(new MockMultipartFile("file", "data.bin", "application/octet-stream",
                "0123456789".getBytes())).getResponse().getContentAsString(), "$.id");
        String url = createLink(id, 60);

        MvcResult full = mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().bytes("0123456789".getBytes()))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andReturn();
        String etag = full.getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(etag).isNotBlank();
        mockMvc.perform(get(url).header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());
        mockMvc.perform(get(url).header(HttpHeaders.RANGE, "bytes=2-5"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 2-5/10"))
                .andExpect(content().bytes("2345".getBytes()));

        String expired = TokenUtil.issue(id + "|0", env.hmacSecret());
        mockMvc.perform(get("/api/dl").param("token", expired))
                .andExpect(status().isGone());
    }

    @Test
    void malformedTamperedAndUnboundedLinksFailClosed() throws Exception {
        String id = JsonPath.read(upload(new MockMultipartFile("file", "data.bin", null, new byte[]{1}))
                .getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/link")
                        .header("X-ADMIN-TOKEN", ADMIN_TOKEN)
                        .param("id", id)
                        .param("ttl", "601"))
                .andExpect(status().isBadRequest());

        String url = createLink(id, 60);
        String token = url.substring(url.indexOf('=') + 1);
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("A") ? "B" : "A");
        mockMvc.perform(get("/api/dl").param("token", tampered))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dl").param("token", "not-a-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void storageAndUploadFailuresReturnStableSafeErrors() {
        var storage = exceptionHandler.handleStorageFailure(new IOException("C:/private/storage detail"));
        assertThat(storage.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(storage.getBody()).isEqualTo(new ApiExceptionHandler.ApiError("storage_unavailable"));
        assertThat(storage.toString()).doesNotContain("private/storage");

        var oversized = exceptionHandler.handleUploadTooLarge(new MaxUploadSizeExceededException(1024));
        assertThat(oversized.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(oversized.getBody()).isEqualTo(new ApiExceptionHandler.ApiError("upload_too_large"));
    }

    private MvcResult upload(MockMultipartFile file) throws Exception {
        var request = MockMvcRequestBuilders.multipart("/api/upload")
                .file(file)
                .header("X-ADMIN-TOKEN", ADMIN_TOKEN);
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andReturn();
    }

    private String createLink(String id, long ttl) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/link")
                        .header("X-ADMIN-TOKEN", ADMIN_TOKEN)
                        .param("id", id)
                        .param("ttl", Long.toString(ttl)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.url");
    }
}
