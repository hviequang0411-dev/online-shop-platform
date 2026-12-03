package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalStorageService storageService;

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private static final byte[] VALID_JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties();
        props.setProvider("local");
        props.setLocalDir(tempDir.toString());
        props.setPublicBaseUrl("/uploads");
        props.setMaxFileSizeBytes(1024);

        FileValidator validator = new FileValidator(props);
        storageService = new LocalStorageService(props, validator);
    }

    @Test
    void storeLoadAndDelete_validPngAndJpeg_succeedsWithUuidFilename() {
        MockMultipartFile pngFile = new MockMultipartFile("image", "photo.png", "image/png", VALID_PNG);
        String url = storageService.store(pngFile, "products");

        assertTrue(url.startsWith("/uploads/products/"));
        assertTrue(url.endsWith(".png"));

        Resource resource = storageService.loadAsResource(url);
        assertTrue(resource.exists());

        storageService.delete(url);
        assertThrows(InvalidFileException.class, () -> storageService.loadAsResource(url));

        MockMultipartFile jpgFile = new MockMultipartFile("image", "cover.jpg", "image/jpeg", VALID_JPEG);
        String jpgUrl = storageService.store(jpgFile, "products");
        assertTrue(jpgUrl.startsWith("/uploads/products/"));
        assertTrue(jpgUrl.endsWith(".jpg"));
        String filename = jpgUrl.substring("/uploads/products/".length());
        assertTrue(Files.exists(tempDir.resolve("products").resolve(filename)));
    }

    @Test
    void store_rejectsDisallowedExtensionAndSpoofedMagicBytes() {
        MockMultipartFile jspFile = new MockMultipartFile(
                "image", "shell.jsp", "text/plain", "<% out.println(1); %>".getBytes()
        );
        assertThrows(InvalidFileException.class, () -> storageService.store(jspFile, "products"));

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "image", "fake.png", "image/png", "<script>alert(1)</script>".getBytes()
        );
        assertThrows(InvalidFileException.class, () -> storageService.store(spoofedPng, "products"));
    }

    @Test
    void store_rejectsPathTraversalAndOversizedFiles() {
        MockMultipartFile traversalFile = new MockMultipartFile(
                "image", "../../evil.png", "image/png", VALID_PNG
        );
        assertThrows(InvalidFileException.class, () -> storageService.store(traversalFile, "products"));

        MockMultipartFile validFile = new MockMultipartFile(
                "image", "ok.png", "image/png", VALID_PNG
        );
        assertThrows(InvalidFileException.class, () -> storageService.store(validFile, "../outside"));

        byte[] oversized = new byte[2048];
        System.arraycopy(VALID_PNG, 0, oversized, 0, VALID_PNG.length);
        MockMultipartFile bigFile = new MockMultipartFile("image", "big.png", "image/png", oversized);
        assertThrows(InvalidFileException.class, () -> storageService.store(bigFile, "products"));
    }
}
