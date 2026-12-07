package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface StorageService {

    String store(MultipartFile file, String folder);

    String storeBytes(byte[] bytes, String filename, String contentType, String folder);

    void delete(String fileUrlOrKey);

    Resource loadAsResource(String key);
}
