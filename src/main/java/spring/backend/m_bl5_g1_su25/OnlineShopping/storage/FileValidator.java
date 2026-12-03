package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class FileValidator {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Map<String, Set<String>> EXTENSION_TO_CONTENT_TYPES = Map.of(
            "jpg", Set.of("image/jpeg"),
            "jpeg", Set.of("image/jpeg"),
            "png", Set.of("image/png"),
            "gif", Set.of("image/gif"),
            "webp", Set.of("image/webp")
    );

    private final StorageProperties storageProperties;

    public ValidatedFile validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Tệp tải lên không được để trống.");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new InvalidFileException("Kích thước tệp vượt quá giới hạn cho phép.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()
                || originalName.contains("..")
                || originalName.contains("/")
                || originalName.contains("\\")) {
            throw new InvalidFileException("Tên tệp không hợp lệ.");
        }

        int dotIndex = originalName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == originalName.length() - 1) {
            throw new InvalidFileException("Tệp phải có phần mở rộng ảnh hợp lệ (.jpg, .png, .gif, .webp).");
        }
        String ext = originalName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new InvalidFileException("Định dạng tệp không được hỗ trợ: ." + ext);
        }

        String contentType = file.getContentType();
        if (contentType == null) {
            throw new InvalidFileException("Thiếu thông tin MIME type của tệp.");
        }
        String normalizedContentType = contentType.toLowerCase(Locale.ROOT);
        Set<String> expectedTypes = EXTENSION_TO_CONTENT_TYPES.get(ext);
        if (expectedTypes == null || !expectedTypes.contains(normalizedContentType)) {
            throw new InvalidFileException("Content-Type không hợp lệ hoặc không khớp phần mở rộng: " + contentType);
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new InvalidFileException("Không thể đọc nội dung tệp tải lên.");
        }

        if (!matchesMagicBytes(ext, content)) {
            throw new InvalidFileException("Nội dung tệp không phải là định dạng ảnh hợp lệ (magic bytes không khớp).");
        }

        String safeFilename = UUID.randomUUID() + "." + ext;
        return new ValidatedFile(safeFilename, normalizedContentType, content);
    }

    public String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "general";
        }
        String trimmed = folder.trim();
        if (trimmed.contains("..") || trimmed.startsWith("/") || trimmed.startsWith("\\")
                || !trimmed.matches("[a-zA-Z0-9/_-]+")) {
            throw new InvalidFileException("Thư mục lưu trữ không hợp lệ.");
        }
        return trimmed.replace("\\", "/");
    }

    private boolean matchesMagicBytes(String ext, byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return false;
        }
        return switch (ext) {
            case "jpg", "jpeg" -> (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "png" -> (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0D
                    && bytes[5] == 0x0A
                    && bytes[6] == 0x1A
                    && bytes[7] == 0x0A;
            case "gif" -> bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8'
                    && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a';
            case "webp" -> bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    public record ValidatedFile(String safeFilename, String contentType, byte[] bytes) {
    }
}
