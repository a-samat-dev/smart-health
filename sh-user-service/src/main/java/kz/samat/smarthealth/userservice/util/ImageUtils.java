package kz.samat.smarthealth.userservice.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.web.multipart.MultipartFile;

public final class ImageUtils {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP = "WEBP".getBytes(StandardCharsets.US_ASCII);

    private ImageUtils() {
    }

    /**
     * The content type of a JPEG, PNG or WebP image, read from the file's first bytes rather than from the
     * content type the browser sent. Empty for anything else.
     */
    public static Optional<String> imageType(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Optional.empty();
        }
        try (InputStream content = file.getInputStream()) {
            byte[] head = content.readNBytes(12);
            if (startsWith(head, JPEG, 0)) {
                return Optional.of("image/jpeg");
            }
            if (startsWith(head, PNG, 0)) {
                return Optional.of("image/png");
            }
            if (startsWith(head, RIFF, 0) && startsWith(head, WEBP, 8)) {
                return Optional.of("image/webp");
            }
            return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix, int offset) {
        return bytes.length >= offset + prefix.length
                && Arrays.equals(bytes, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}
