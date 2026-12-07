package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImageThumbnailServiceTest {

    @TempDir
    Path tempDir;

    private LocalStorageService storageService;
    private ImageThumbnailService thumbnailService;

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties();
        props.setProvider("local");
        props.setLocalDir(tempDir.toString());
        props.setPublicBaseUrl("/uploads");
        props.setMaxFileSizeBytes(5_000_000);
        storageService = new LocalStorageService(props, new FileValidator(props));
        thumbnailService = new ImageThumbnailService(storageService);
    }

    @Test
    void storeWithThumbnailResizesLargeImageToFitWithinThumbnailBounds() throws Exception {
        BufferedImage source = new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = source.createGraphics();
        g.setColor(new Color(13, 148, 136));
        g.fillRect(0, 0, 1200, 900);
        g.dispose();

        ByteArrayOutputStream pngBytes = new ByteArrayOutputStream();
        ImageIO.write(source, "png", pngBytes);

        MockMultipartFile file = new MockMultipartFile(
                "image", "product.png", "image/png", pngBytes.toByteArray());
        ImageThumbnailService.StoredImagePair pair = thumbnailService.storeWithThumbnail(file, "products");

        assertTrue(pair.url().startsWith("/uploads/products/"));
        assertTrue(pair.thumbnailUrl().startsWith("/uploads/products/thumbs/"));
        assertNotEquals(pair.url(), pair.thumbnailUrl());

        byte[] loadedThumb = storageService.loadAsResource(pair.thumbnailUrl()).getContentAsByteArray();
        BufferedImage thumbImg = ImageIO.read(new ByteArrayInputStream(loadedThumb));
        assertNotNull(thumbImg);
        assertTrue(thumbImg.getWidth() <= ImageThumbnailService.THUMB_WIDTH);
        assertTrue(thumbImg.getHeight() <= ImageThumbnailService.THUMB_HEIGHT);
    }
}
