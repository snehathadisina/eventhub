package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.ratelimit.RateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

@Service
public class ImageStorageService {

    static final int UPLOADS_PER_HOUR = 30;
    static final long MAX_BYTES = 5L * 1024 * 1024;

    private final Path root;
    private final RateLimiter rateLimiter;

    public ImageStorageService(@Value("${app.upload-dir:uploads}") String dir, RateLimiter rateLimiter) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        this.rateLimiter = rateLimiter;
    }

    /** Saves the image and returns the public path, for example /uploads/3f2a....png */
    public String store(MultipartFile file, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please choose a picture");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The picture must be 5 MB or smaller");
        }
        if (!rateLimiter.tryAcquire("upload:hour:" + userId, UPLOADS_PER_HOUR, Duration.ofHours(1))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "You have uploaded too many pictures this hour. Please try again later");
        }

        try {
            byte[] head;
            try (InputStream in = file.getInputStream()) {
                head = in.readNBytes(12);
            }
            // The type comes from the file's own first bytes, never from its name or declared type
            String extension = detectExtension(head);
            if (extension == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Only JPG, PNG, WebP or GIF pictures are allowed");
            }

            Files.createDirectories(root);
            String name = UUID.randomUUID() + "." + extension; // our name, not the user's
            Path target = root.resolve(name).normalize();
            if (!target.startsWith(root)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file");
            }
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target);
            }
            return "/uploads/" + name;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the picture");
        }
    }

    private static String detectExtension(byte[] h) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
            return "png";
        }
        if (h.length >= 6 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8') {
            return "gif";
        }
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return "webp";
        }
        return null;
    }
}