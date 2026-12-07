package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImageThumbnailService {

    public static final int THUMB_WIDTH = 400;
    public static final int THUMB_HEIGHT = 400;

    private final StorageService storageService;

    public StoredImagePair storeWithThumbnail(MultipartFile file, String folder) {
        String originalUrl = storageService.store(file, folder);
        String thumbnailUrl = originalUrl;
        try {
            byte[] thumbBytes = generateThumbnailBytes(file.getBytes());
            if (thumbBytes != null && thumbBytes.length > 0) {
                thumbnailUrl = storageService.storeBytes(
                        thumbBytes,
                        UUID.randomUUID() + ".jpg",
                        "image/jpeg",
                        folder + "/thumbs");
            }
        } catch (Exception ex) {
            log.debug("Could not generate thumbnail for {}, falling back to original image: {}",
                    file.getOriginalFilename(), ex.getMessage());
        }
        return new StoredImagePair(originalUrl, thumbnailUrl);
    }

    public byte[] generateThumbnailBytes(byte[] sourceBytes) {
        if (sourceBytes == null || sourceBytes.length == 0) {
            return null;
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(sourceBytes);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Thumbnails.of(in)
                    .size(THUMB_WIDTH, THUMB_HEIGHT)
                    .keepAspectRatio(true)
                    .outputFormat("jpg")
                    .outputQuality(0.85)
                    .toOutputStream(out);
            return out.toByteArray();
        } catch (Exception ex) {
            return null;
        }
    }

    public record StoredImagePair(String url, String thumbnailUrl) {}
}
