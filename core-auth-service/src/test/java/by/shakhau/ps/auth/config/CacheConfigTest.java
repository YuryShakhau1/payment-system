package by.shakhau.ps.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CacheConfigTest {

    private final CacheConfig cacheConfig = new CacheConfig();

    @Test
    void cacheConfiguration_shouldUseSixtyMinutesTtl() {
        // when
        RedisCacheConfiguration configuration = cacheConfig.cacheConfiguration();

        // then
        assertThat(configuration.getTtlFunction().getTimeToLive("key", "value"))
                .isEqualTo(Duration.ofMinutes(60));
    }
}
