package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    private String provider = "local";
    private String localDir = "data/uploads";
    private String publicBaseUrl = "/uploads";
    private long maxFileSizeBytes = 5L * 1024 * 1024;
    private S3Properties s3 = new S3Properties();

    @Data
    public static class S3Properties {
        private String endpoint;
        private String region = "ap-southeast-1";
        private String bucket;
        private String accessKey;
        private String secretKey;
        private boolean pathStyleAccess = true;
    }
}
