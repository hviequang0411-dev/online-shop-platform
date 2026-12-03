package spring.backend.m_bl5_g1_su25.OnlineShopping.common.cache;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.cache")
public class CacheTtlProperties {

    /** Time-to-live per cache name. */
    private Map<String, Duration> ttl = new LinkedHashMap<>();
}
