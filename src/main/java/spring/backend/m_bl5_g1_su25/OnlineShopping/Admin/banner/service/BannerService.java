package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.service.AuditLogService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.entity.Banner;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.repository.BannerRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache.CacheEvictor;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.ResourceNotFoundException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.storage.ImageThumbnailService;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BannerService {

    private final BannerRepository bannerRepository;
    private final ImageThumbnailService imageThumbnailService;
    private final CacheEvictor cacheEvictor;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<Banner> getActiveHomeBanners() {
        return bannerRepository.findActiveBanners("HOME_HERO", LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<Banner> getAllBanners() {
        return bannerRepository.findAllByOrderBySortOrderAscBannerIdDesc();
    }

    @Transactional(readOnly = true)
    public Banner getById(Integer bannerId) {
        return bannerRepository.findById(bannerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy banner"));
    }

    @Transactional
    public Banner saveBanner(Integer bannerId,
                             String title,
                             String subtitle,
                             String imageUrlInput,
                             MultipartFile imageFile,
                             String linkUrl,
                             String position,
                             Integer sortOrder,
                             Boolean active) {
        String cleanTitle = title != null ? title.trim() : "";
        if (cleanTitle.isEmpty()) {
            throw new BusinessException("Tiêu đề banner không được để trống");
        }
        Banner banner = bannerId != null ? getById(bannerId) : new Banner();

        String resolvedImage = banner.getImageUrl();
        if (imageFile != null && !imageFile.isEmpty()) {
            resolvedImage = imageThumbnailService.storeWithThumbnail(imageFile, "banners").url();
        } else if (imageUrlInput != null && !imageUrlInput.isBlank()) {
            resolvedImage = imageUrlInput.trim();
        }
        if (resolvedImage == null || resolvedImage.isBlank()) {
            throw new BusinessException("Vui lòng chọn ảnh hoặc nhập đường dẫn ảnh banner");
        }

        banner.setTitle(cleanTitle);
        banner.setSubtitle(subtitle != null && !subtitle.isBlank() ? subtitle.trim() : null);
        banner.setImageUrl(resolvedImage);
        banner.setLinkUrl(linkUrl != null && !linkUrl.isBlank() ? linkUrl.trim() : null);
        banner.setPosition(position != null && !position.isBlank() ? position.trim() : "HOME_HERO");
        banner.setSortOrder(sortOrder != null ? sortOrder : 0);
        banner.setActive(active != null ? active : true);

        Banner saved = bannerRepository.save(banner);
        cacheEvictor.homePageChanged();

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("title", saved.getTitle());
        detail.put("position", saved.getPosition());
        detail.put("active", saved.getActive());
        auditLogService.record("BANNER_SAVE", "BANNER", saved.getBannerId(), detail);
        return saved;
    }

    @Transactional
    public Banner toggleActive(Integer bannerId) {
        Banner banner = getById(bannerId);
        banner.setActive(!Boolean.TRUE.equals(banner.getActive()));
        Banner saved = bannerRepository.save(banner);
        cacheEvictor.homePageChanged();
        auditLogService.record("BANNER_TOGGLE", "BANNER", saved.getBannerId(),
                Map.of("title", saved.getTitle(), "active", saved.getActive()));
        return saved;
    }

    @Transactional
    public void deleteBanner(Integer bannerId) {
        Banner banner = getById(bannerId);
        bannerRepository.delete(banner);
        cacheEvictor.homePageChanged();
        auditLogService.record("BANNER_DELETE", "BANNER", bannerId, Map.of("title", banner.getTitle()));
    }
}
