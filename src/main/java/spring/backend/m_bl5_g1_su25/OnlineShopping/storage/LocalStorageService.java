package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private final StorageProperties storageProperties;
    private final FileValidator fileValidator;

    @Override
    public String store(MultipartFile file, String folder) {
        FileValidator.ValidatedFile validated = fileValidator.validateImage(file);
        String safeFolder = fileValidator.sanitizeFolder(folder);

        Path rootDir = getRootDir();
        Path targetDir = rootDir.resolve(safeFolder).normalize();
        if (!targetDir.startsWith(rootDir)) {
            throw new InvalidFileException("Đường dẫn lưu trữ không hợp lệ.");
        }

        try {
            Files.createDirectories(targetDir);
            Path targetFile = targetDir.resolve(validated.safeFilename()).normalize();
            if (!targetFile.startsWith(rootDir)) {
                throw new InvalidFileException("Đường dẫn tệp không hợp lệ.");
            }
            Files.write(targetFile, validated.bytes());
        } catch (IOException e) {
            throw new IllegalStateException("Không thể lưu tệp vào hệ thống lưu trữ cục bộ.", e);
        }

        String baseUrl = normalizeBaseUrl(storageProperties.getPublicBaseUrl());
        return baseUrl + "/" + safeFolder + "/" + validated.safeFilename();
    }

    @Override
    public String storeBytes(byte[] bytes, String filename, String contentType, String folder) {
        String safeFolder = fileValidator.sanitizeFolder(folder);
        String safeFilename = (filename == null || filename.isBlank() || filename.contains("..")
                || filename.contains("/") || filename.contains("\\"))
                ? java.util.UUID.randomUUID() + ".jpg"
                : filename.trim();

        Path rootDir = getRootDir();
        Path targetDir = rootDir.resolve(safeFolder).normalize();
        if (!targetDir.startsWith(rootDir)) {
            throw new InvalidFileException("Đường dẫn lưu trữ không hợp lệ.");
        }
        try {
            Files.createDirectories(targetDir);
            Path targetFile = targetDir.resolve(safeFilename).normalize();
            if (!targetFile.startsWith(rootDir)) {
                throw new InvalidFileException("Đường dẫn tệp không hợp lệ.");
            }
            Files.write(targetFile, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Không thể lưu tệp vào hệ thống lưu trữ cục bộ.", e);
        }
        String baseUrl = normalizeBaseUrl(storageProperties.getPublicBaseUrl());
        return baseUrl + "/" + safeFolder + "/" + safeFilename;
    }

    @Override
    public void delete(String fileUrlOrKey) {
        String key = extractRelativeKey(fileUrlOrKey);
        if (key == null || key.isBlank()) {
            return;
        }
        Path rootDir = getRootDir();
        Path targetFile = rootDir.resolve(key).normalize();
        if (!targetFile.startsWith(rootDir)) {
            throw new InvalidFileException("Đường dẫn xóa tệp không hợp lệ.");
        }
        try {
            Files.deleteIfExists(targetFile);
        } catch (IOException e) {
            throw new IllegalStateException("Không thể xóa tệp khỏi hệ thống lưu trữ cục bộ.", e);
        }
    }

    @Override
    public Resource loadAsResource(String key) {
        String cleanKey = extractRelativeKey(key);
        if (cleanKey == null || cleanKey.isBlank()) {
            throw new InvalidFileException("Khóa tệp không hợp lệ.");
        }
        Path rootDir = getRootDir();
        Path file = rootDir.resolve(cleanKey).normalize();
        if (!file.startsWith(rootDir)) {
            throw new InvalidFileException("Đường dẫn truy xuất tệp không hợp lệ.");
        }
        try {
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new InvalidFileException("Không tìm thấy tệp: " + cleanKey);
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new InvalidFileException("Không thể đọc tệp: " + cleanKey);
        }
    }

    private Path getRootDir() {
        return Paths.get(storageProperties.getLocalDir()).toAbsolutePath().normalize();
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "/uploads";
        }
        String trimmed = baseUrl.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private String extractRelativeKey(String fileUrlOrKey) {
        if (fileUrlOrKey == null || fileUrlOrKey.isBlank()) {
            return null;
        }
        String trimmed = fileUrlOrKey.trim().replace("\\", "/");
        String baseUrl = normalizeBaseUrl(storageProperties.getPublicBaseUrl());
        if (trimmed.startsWith(baseUrl + "/")) {
            trimmed = trimmed.substring(baseUrl.length() + 1);
        } else if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.contains("..")) {
            throw new InvalidFileException("Đường dẫn tệp chứa ký tự không hợp lệ.");
        }
        return trimmed;
    }
}
