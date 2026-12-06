package spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.security.ratelimit;

/** Token buckets for AuthRateLimitFilter, keyed by client IP and endpoint. */
public interface RateLimitBucketStore {

    /**
     * Consumes one token from the bucket identified by {@code key}, creating it with
     * {@code capacityPerMinute} tokens (refilled greedily over one minute) on first use.
     *
     * @return false when the bucket is empty and the request must be rejected
     */
    boolean tryConsume(String key, int capacityPerMinute);

    /** Drops every bucket (tests and operational resets). */
    void reset();
}
