package spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache;

/** Names of the Spring caches. TTLs are configured under app.cache.ttl.&lt;name&gt;. */
public final class CacheNames {

    /** All categories as {@code List<CategoryDto>}. */
    public static final String CATEGORIES = "categories";
    /** Product detail page data ({@code ProductDetailView}) keyed by product id. */
    public static final String PRODUCT_DETAIL = "productDetail";
    /** Home page blocks: latest product, hottest products, first pages of the product grid. */
    public static final String HOME_PAGE = "homePage";
    /** Account status snapshot used by UserStatusRefreshFilter, keyed by user id. */
    public static final String USER_STATUS = "userStatus";
    /** Short-lived admin dashboard summary & time-series metrics. */
    public static final String ADMIN_DASHBOARD = "adminDashboard";

    private CacheNames() {
    }
}
