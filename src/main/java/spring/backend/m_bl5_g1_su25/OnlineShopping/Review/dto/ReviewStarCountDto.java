package spring.backend.m_bl5_g1_su25.OnlineShopping.Review.dto;

import java.util.Map;

public record ReviewStarCountDto(
        double averageRating,
        long totalVisibleCount,
        long withImagesCount,
        Map<Integer, Long> starCounts) {

    public long countForStar(int star) {
        return starCounts.getOrDefault(star, 0L);
    }

    public int percentForStar(int star) {
        if (totalVisibleCount <= 0) {
            return 0;
        }
        return (int) Math.round((countForStar(star) * 100.0) / totalVisibleCount);
    }
}
