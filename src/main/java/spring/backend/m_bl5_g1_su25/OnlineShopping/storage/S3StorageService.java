package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
public class S3StorageService implements StorageService {

    private final StorageProperties storageProperties;
    private final FileValidator fileValidator;
    private S3Client s3Client;

    @PostConstruct
    void initClient() {
        StorageProperties.S3Properties s3 = storageProperties.getS3();
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(s3.getRegion()))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s3.isPathStyleAccess())
                        .build());

        if (s3.getAccessKey() != null && !s3.getAccessKey().isBlank()
                && s3.getSecretKey() != null && !s3.getSecretKey().isBlank()) {
            builder.credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())
            ));
        }

        if (s3.getEndpoint() != null && !s3.getEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(s3.getEndpoint().trim()));
        }

        this.s3Client = builder.build();
    }

    @PreDestroy
    void closeClient() {
        if (s3Client != null) {
            s3Client.close();
        }
    }

    @Override
    public String store(MultipartFile file, String folder) {
        FileValidator.ValidatedFile validated = fileValidator.validateImage(file);
        String safeFolder = fileValidator.sanitizeFolder(folder);
        String key = safeFolder + "/" + validated.safeFilename();

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(storageProperties.getS3().getBucket())
                .key(key)
                .contentType(validated.contentType())
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(validated.bytes()));

        String baseUrl = storageProperties.getPublicBaseUrl();
        if (baseUrl != null && !baseUrl.isBlank() && !baseUrl.startsWith("/")) {
            String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            return trimmed + "/" + key;
        }
        String endpoint = storageProperties.getS3().getEndpoint();
        if (endpoint != null && !endpoint.isBlank()) {
            String trimmedEndpoint = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
            return trimmedEndpoint + "/" + storageProperties.getS3().getBucket() + "/" + key;
        }
        return key;
    }

    @Override
    public String storeBytes(byte[] bytes, String filename, String contentType, String folder) {
        String safeFolder = fileValidator.sanitizeFolder(folder);
        String safeFilename = (filename == null || filename.isBlank() || filename.contains("..")
                || filename.contains("/") || filename.contains("\\"))
                ? java.util.UUID.randomUUID() + ".jpg"
                : filename.trim();
        String key = safeFolder + "/" + safeFilename;

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(storageProperties.getS3().getBucket())
                .key(key)
                .contentType(contentType != null ? contentType : "image/jpeg")
                .build();
        s3Client.putObject(request, RequestBody.fromBytes(bytes));

        String baseUrl = storageProperties.getPublicBaseUrl();
        if (baseUrl != null && !baseUrl.isBlank() && !baseUrl.startsWith("/")) {
            String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            return trimmed + "/" + key;
        }
        String endpoint = storageProperties.getS3().getEndpoint();
        if (endpoint != null && !endpoint.isBlank()) {
            String trimmedEndpoint = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
            return trimmedEndpoint + "/" + storageProperties.getS3().getBucket() + "/" + key;
        }
        return key;
    }

    @Override
    public void delete(String fileUrlOrKey) {
        String key = extractKey(fileUrlOrKey);
        if (key == null || key.isBlank()) {
            return;
        }
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(storageProperties.getS3().getBucket())
                .key(key)
                .build();
        s3Client.deleteObject(request);
    }

    @Override
    public Resource loadAsResource(String key) {
        String cleanKey = extractKey(key);
        if (cleanKey == null || cleanKey.isBlank()) {
            throw new InvalidFileException("Khóa tệp S3 không hợp lệ.");
        }
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(storageProperties.getS3().getBucket())
                .key(cleanKey)
                .build();
        return new InputStreamResource(s3Client.getObject(request));
    }

    private String extractKey(String fileUrlOrKey) {
        if (fileUrlOrKey == null || fileUrlOrKey.isBlank()) {
            return null;
        }
        String trimmed = fileUrlOrKey.trim();
        String baseUrl = storageProperties.getPublicBaseUrl();
        if (baseUrl != null && !baseUrl.isBlank()) {
            String normalizedBase = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
            if (trimmed.startsWith(normalizedBase)) {
                return trimmed.substring(normalizedBase.length());
            }
        }
        String bucket = storageProperties.getS3().getBucket();
        if (bucket != null && !bucket.isBlank()) {
            String bucketMarker = "/" + bucket + "/";
            int idx = trimmed.indexOf(bucketMarker);
            if (idx >= 0) {
                return trimmed.substring(idx + bucketMarker.length());
            }
        }
        return trimmed.startsWith("/") ? trimmed.substring(1) : trimmed;
    }
}
