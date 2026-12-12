package com.github.ketanbage282.idempotency_spring_boot_starter;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import io.micrometer.core.instrument.MeterRegistry;

@AutoConfiguration(afterName = {
        "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
        "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
})
@EnableConfigurationProperties(IdempotencyProperties.class)
@ConditionalOnProperty(prefix = "idempotency", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class IdempotencyAutoConfiguration {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(IdempotencyStore.class)
    public IdempotencyStore idempotencyStore(StringRedisTemplate redis, IdempotencyProperties props) {
        return new RedisIdempotencyStore(redis, props.getKeyPrefix());
    }

    @Bean
    @ConditionalOnMissingBean(IdempotencyMetrics.class)
    public IdempotencyMetrics noopIdempotencyMetrics() {
        return IdempotencyMetrics.NOOP;
    }

    /** Only loaded when Micrometer is on the classpath. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
    static class MicrometerConfiguration {

        @Bean
        @ConditionalOnMissingBean(IdempotencyMetrics.class)
        public IdempotencyMetrics micrometerIdempotencyMetrics(ObjectProvider<MeterRegistry> registry) {
            MeterRegistry meterRegistry = registry.getIfAvailable();
            return meterRegistry == null
                    ? IdempotencyMetrics.NOOP
                    : new MicrometerIdempotencyMetrics(meterRegistry);
        }
    }
}