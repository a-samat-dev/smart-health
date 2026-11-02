package kz.samat.smarthealth.medicalrecordservice.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

public final class FileUtils {

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int MAX_NAME_LENGTH = 255;
    private static final String DEFAULT_NAME = "document";

    private FileUtils() {
    }

    /**
     * The content type of a PDF, JPEG or PNG file, read from the file's first bytes rather than from the content
     * type the browser sent. Empty for anything else.
     */
    public static Optional<String> documentType(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Optional.empty();
        }
        try (InputStream content = file.getInputStream()) {
            byte[] head = content.readNBytes(PNG.length);
            if (startsWith(head, PDF)) {
                return Optional.of("application/pdf");
            }
            if (startsWith(head, JPEG)) {
                return Optional.of("image/jpeg");
            }
            if (startsWith(head, PNG)) {
                return Optional.of("image/png");
            }
            return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** The name the browser sent, without any folders, cut to what the database holds. */
    public static String fileName(MultipartFile file) {
        String sent = file.getOriginalFilename();
        String name = sent == null ? null : StringUtils.getFilename(StringUtils.cleanPath(sent));
        return StringUtils.hasText(name) ? name.substring(0, Math.min(name.length(), MAX_NAME_LENGTH)) : DEFAULT_NAME;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }
}
