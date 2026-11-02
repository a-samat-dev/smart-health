package kz.samat.smarthealth.userservice.service;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.util.UUID;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.MinioException;
import kz.samat.smarthealth.userservice.config.MinioProperties;
import kz.samat.smarthealth.userservice.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Keeps profile pictures in a private MinIO bucket, one per user. Clients never get MinIO links: they
 * download pictures through this service.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfilePictureStorageService {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    private volatile boolean bucketExists;

    /** Stores the user's picture; a new one replaces the old one. */
    public void store(UUID userId, MultipartFile file, String contentType) {
        try (InputStream content = file.getInputStream()) {
            createBucketIfMissing();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName(userId))
                    .stream(content, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    public byte[] read(UUID userId) {
        try (InputStream content = minioClient.getObject(GetObjectArgs.builder()
                .bucket(properties.bucket())
                .object(objectName(userId))
                .build())) {
            return content.readAllBytes();
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    public void delete(UUID userId) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName(userId))
                    .build());
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    private static String objectName(UUID userId) {
        return userId + "/profile-picture";
    }

    private void createBucketIfMissing() throws MinioException, IOException, GeneralSecurityException {
        if (bucketExists) {
            return;
        }
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(properties.bucket()).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(properties.bucket()).build());
        }
        bucketExists = true;
    }

    private ServiceUnavailableException unavailable(Exception e) {
        log.warn("MinIO request failed: {}", e.toString());
        return new ServiceUnavailableException("File storage");
    }
}
