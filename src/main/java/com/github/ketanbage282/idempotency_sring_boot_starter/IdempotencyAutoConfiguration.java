package com.github.ketanbage282.idempotency_spring_boot_starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@AutoConfiguration
@EnableConfigurationProperties(IdempotencyProperties.class)
@ConditionalOnProperty(prefix = "idempotency", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class IdempotencyAutoConfiguration {
}