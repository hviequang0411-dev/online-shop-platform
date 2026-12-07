package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.banner.entity.Banner;

import java.time.LocalDateTime;
import java.util.List;

public interface BannerRepository extends JpaRepository<Banner, Integer> {

    @Query("""
        SELECT b FROM Banner b
        WHERE b.active = true
          AND b.position = :position
          AND (b.startsAt IS NULL OR b.startsAt <= :now)
          AND (b.endsAt IS NULL OR b.endsAt >= :now)
        ORDER BY b.sortOrder ASC, b.bannerId DESC
    """)
    List<Banner> findActiveBanners(@Param("position") String position, @Param("now") LocalDateTime now);

    List<Banner> findAllByOrderBySortOrderAscBannerIdDesc();
}
