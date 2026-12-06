package spring.backend.m_bl5_g1_su25.OnlineShopping;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.StorageProperties;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final StorageProperties storageProperties;

    private static final String SEED_IMAGES_PATH = "/uploads";
    private static final String SEED_IMAGES_LOCATION = "classpath:/static/uploads/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String baseUrl = storageProperties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = SEED_IMAGES_PATH;
        }
        // An absolute base URL (S3/MinIO/CDN) is served by the object store, not by this app.
        boolean servedLocally = !baseUrl.contains("://");
        String normalizedBase = SEED_IMAGES_PATH;
        if (servedLocally) {
            normalizedBase = baseUrl.startsWith("/") ? baseUrl : "/" + baseUrl;
            if (normalizedBase.endsWith("/")) {
                normalizedBase = normalizedBase.substring(0, normalizedBase.length() - 1);
            }

            Path uploadRoot = Paths.get(storageProperties.getLocalDir()).toAbsolutePath().normalize();
            String locationUri = uploadRoot.toUri().toString();
            if (!locationUri.endsWith("/")) {
                locationUri += "/";
            }

            // Uploaded files first; fall back to the seed images bundled in the jar.
            registry.addResourceHandler(normalizedBase + "/**")
                    .addResourceLocations(locationUri, SEED_IMAGES_LOCATION);
        }
        // Seed products reference /uploads/<image>.jpg whatever the storage provider is.
        if (!servedLocally || !SEED_IMAGES_PATH.equals(normalizedBase)) {
            registry.addResourceHandler(SEED_IMAGES_PATH + "/**")
                    .addResourceLocations(SEED_IMAGES_LOCATION);
        }
    }
}
