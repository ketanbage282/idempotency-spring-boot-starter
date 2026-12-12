package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "idempotency")
public class IdempotencyProperties {

    private boolean enabled = true;
    private String headerName = "Idempotency-Key";
    private Duration ttl = Duration.ofHours(24);
    private String keyPrefix = "idem:";

    private Duration lease = Duration.ofSeconds(60);
    private StoreFailureMode onStoreFailure = StoreFailureMode.FAIL_CLOSED;

    public StoreFailureMode getOnStoreFailure() { return onStoreFailure; }
    public void setOnStoreFailure(StoreFailureMode onStoreFailure) { this.onStoreFailure = onStoreFailure; }
    public Duration getLease() { return lease; }
    public void setLease(Duration lease) { this.lease = lease; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getHeaderName() { return headerName; }
    public void setHeaderName(String headerName) { this.headerName = headerName; }

    public Duration getTtl() { return ttl; }
    public void setTtl(Duration ttl) { this.ttl = ttl; }

    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
}