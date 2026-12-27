package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.ratelimit.RateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageStorageServiceTest {

    @TempDir
    Path dir;

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0};

    private ImageStorageService service() {
        return new ImageStorageService(dir.toString(), new RateLimiter());
    }

    @Test
    void aPngIsSavedUnderARandomName() throws Exception {
        String url = service().store(new MockMultipartFile("file", "cover.png", "image/png", PNG), 1L);

        assertThat(url).matches("/uploads/[a-f0-9-]{36}\\.png");
        assertThat(Files.exists(dir.resolve(url.substring("/uploads/".length())))).isTrue();
    }

    @Test
    void theExtensionComesFromTheFileContent() {
        String url = service().store(new MockMultipartFile("file", "photo.png", "image/png", JPEG), 1L);

        assertThat(url).endsWith(".jpg");
    }

    @Test
    void theUsersFileNameIsNeverUsed() throws Exception {
        String url = service().store(new MockMultipartFile("file", "../../evil.php", "image/png", PNG), 1L);

        assertThat(url).doesNotContain("evil").endsWith(".png");
        try (var files = Files.list(dir)) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    @Test
    void aFileThatIsNotAnImageIsRejected() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);

        assertFailure(400, () -> service().store(new MockMultipartFile("file", "a.png", "image/png", svg), 1L));
        assertFailure(400, () -> service().store(new MockMultipartFile("file", "a.svg", "image/svg+xml", svg), 1L));
    }

    @Test
    void anEmptyFileIsRejected() {
        assertFailure(400, () -> service().store(new MockMultipartFile("file", "a.png", "image/png", new byte[0]), 1L));
    }

    @Test
    void aTooBigFileIsRejected() {
        byte[] big = new byte[(int) ImageStorageService.MAX_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);

        assertFailure(400, () -> service().store(new MockMultipartFile("file", "a.png", "image/png", big), 1L));
    }

    @Test
    void uploadsAreLimitedPerPerson() {
        ImageStorageService service = service();
        for (int i = 0; i < ImageStorageService.UPLOADS_PER_HOUR; i++) {
            service.store(new MockMultipartFile("file", "a.png", "image/png", PNG), 1L);
        }

        assertFailure(429, () -> service.store(new MockMultipartFile("file", "a.png", "image/png", PNG), 1L));
        service.store(new MockMultipartFile("file", "a.png", "image/png", PNG), 2L); // someone else is fine
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}