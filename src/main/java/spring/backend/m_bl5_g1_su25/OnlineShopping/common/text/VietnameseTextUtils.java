package spring.backend.m_bl5_g1_su25.OnlineShopping.common.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class VietnameseTextUtils {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private VietnameseTextUtils() {}

    public static String stripAccents(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String replacedD = input.replace('đ', 'd').replace('Đ', 'D');
        String decomposed = Normalizer.normalize(replacedD, Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        return MULTI_SPACE.matcher(stripped.toLowerCase(Locale.ROOT).trim()).replaceAll(" ");
    }

    public static String toSlug(String input) {
        String normalized = stripAccents(input);
        if (normalized.isEmpty()) {
            return "san-pham";
        }
        String slug = NON_ALNUM.matcher(normalized).replaceAll("-");
        slug = slug.replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "san-pham" : slug;
    }

    public static String buildSearchText(String... fields) {
        StringBuilder sb = new StringBuilder();
        if (fields != null) {
            for (String field : fields) {
                if (field != null && !field.isBlank()) {
                    if (!sb.isEmpty()) {
                        sb.append(' ');
                    }
                    String trimmed = MULTI_SPACE.matcher(field.toLowerCase(Locale.ROOT).trim()).replaceAll(" ");
                    sb.append(trimmed);
                    String unaccented = stripAccents(field);
                    if (!unaccented.isEmpty() && !unaccented.equals(trimmed)) {
                        sb.append(' ').append(unaccented);
                    }
                }
            }
        }
        return sb.toString();
    }
}
