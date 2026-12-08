package kz.samat.smarthealth.medicalrecordservice.service;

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
import kz.samat.smarthealth.medicalrecordservice.config.MinioProperties;
import kz.samat.smarthealth.medicalrecordservice.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Keeps uploaded documents in a private MinIO bucket. Clients never get MinIO links: they download the files
 * through this service, which checks who is asking.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentStorageService {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    private volatile boolean bucketExists;

    /** Stores a file under the folder, such as a medical record's id, and returns its object name. */
    public String store(String folder, MultipartFile file, String contentType) {
        String objectName = folder + "/" + UUID.randomUUID();
        try (InputStream content = file.getInputStream()) {
            createBucketIfMissing();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .stream(content, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable("store", objectName, e);
        }
        log.debug("Stored {} ({} bytes, {})", objectName, file.getSize(), contentType);
        return objectName;
    }

    public byte[] read(String objectName) {
        try (InputStream content = minioClient.getObject(GetObjectArgs.builder()
                .bucket(properties.bucket())
                .object(objectName)
                .build())) {
            byte[] bytes = content.readAllBytes();
            log.debug("Read {} ({} bytes)", objectName, bytes.length);
            return bytes;
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable("read", objectName, e);
        }
    }

    public void delete(String objectName) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
        } catch (MinioException | IOException | GeneralSecurityException e) {
            throw unavailable("delete", objectName, e);
        }
        log.debug("Deleted {}", objectName);
    }

    private void createBucketIfMissing() throws MinioException, IOException, GeneralSecurityException {
        if (bucketExists) {
            return;
        }
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(properties.bucket()).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(properties.bucket()).build());
            log.info("Created storage bucket {}", properties.bucket());
        }
        bucketExists = true;
    }

    private ServiceUnavailableException unavailable(String action, String objectName, Exception e) {
        log.warn("MinIO could not {} {} in bucket {}: {}", action, objectName, properties.bucket(), e.toString());
        return new ServiceUnavailableException("File storage");
    }
}
