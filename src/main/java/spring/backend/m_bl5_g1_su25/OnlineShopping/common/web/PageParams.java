package spring.backend.m_bl5_g1_su25.OnlineShopping.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Turns user-supplied paging/sorting request parameters into safe values. An unknown sort property would
 * otherwise fail with a 500 (PropertyReferenceException) and, on cached queries, create a new cache entry
 * per distinct value; a huge page size would load a whole table.
 */
public final class PageParams {

    public static final int MAX_PAGE_SIZE = 50;

    private PageParams() {
    }

    public static int page(int page) {
        return Math.max(page, 0);
    }

    public static int size(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    /** The requested property if it is in {@code allowed}, otherwise {@code fallback}. */
    public static String sortField(String requested, Set<String> allowed, String fallback) {
        return requested != null && allowed.contains(requested) ? requested : fallback;
    }

    /**
     * Normalizes a "field,direction" sort parameter (e.g. "price,asc") to a value whose field is in
     * {@code allowed} and whose direction is asc or desc; anything else becomes {@code fallback}.
     */
    public static String sortSpec(String requested, Set<String> allowed, String fallback) {
        if (requested == null) {
            return fallback;
        }
        String[] parts = requested.split(",");
        if (parts.length != 2 || !allowed.contains(parts[0].trim())) {
            return fallback;
        }
        String direction = parts[1].trim().toLowerCase();
        if (!direction.equals("asc") && !direction.equals("desc")) {
            return fallback;
        }
        return parts[0].trim() + "," + direction;
    }

    public static Pageable of(int page, int size) {
        return PageRequest.of(page(page), size(size));
    }

    public static Pageable of(int page, int size, String sortField, boolean descending) {
        Sort sort = descending ? Sort.by(sortField).descending() : Sort.by(sortField).ascending();
        return PageRequest.of(page(page), size(size), sort);
    }
}
