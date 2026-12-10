package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

public class RedisIdempotencyStore implements IdempotencyStore {

    // Overwrite only if the key is still IN_PROGRESS and owned by ARGV[1].
    private static final DefaultRedisScript<Long> COMPLETE = new DefaultRedisScript<>("""
            local prefix = 'IN_PROGRESS|' .. ARGV[1] .. '|'
            local cur = redis.call('GET', KEYS[1])
            if cur and string.sub(cur, 1, string.len(prefix)) == prefix then
              redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3])
              return 1
            end
            return 0
            """, Long.class);

    // Delete only if the key is still IN_PROGRESS and owned by ARGV[1].
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            local prefix = 'IN_PROGRESS|' .. ARGV[1] .. '|'
            local cur = redis.call('GET', KEYS[1])
            if cur and string.sub(cur, 1, string.len(prefix)) == prefix then
              redis.call('DEL', KEYS[1])
              return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String keyPrefix;

    public RedisIdempotencyStore(StringRedisTemplate redis, String keyPrefix) {
        this.redis = redis;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public ClaimResult tryClaim(String key, String fingerprint, Duration lease) {
        String redisKey = keyPrefix + key;
        String owner = UUID.randomUUID().toString();
        String value = IdempotencyRecord.inProgress(owner, fingerprint).encode();

        // The key can expire between a failed claim and the read, so try a few times.
        for (int i = 0; i < 3; i++) {
            Boolean claimed = redis.opsForValue().setIfAbsent(redisKey, value, lease); // SET NX PX
            if (Boolean.TRUE.equals(claimed)) {
                return new ClaimResult(true, owner, null);
            }
            String raw = redis.opsForValue().get(redisKey);
            if (raw != null) {
                return new ClaimResult(false, null, IdempotencyRecord.decode(raw));
            }
        }
        throw new IllegalStateException("Could not claim or read idempotency key " + redisKey);
    }

    @Override
    public boolean complete(String key, String owner, String fingerprint,
                            StoredResponse response, Duration ttl) {
        String value = IdempotencyRecord.completed(owner, fingerprint, response).encode();
        long seconds = Math.max(1, ttl.getSeconds());
        Long result = redis.execute(COMPLETE, List.of(keyPrefix + key), owner, value, String.valueOf(seconds));
        return Long.valueOf(1).equals(result);
    }

    @Override
    public boolean release(String key, String owner) {
        Long result = redis.execute(RELEASE, List.of(keyPrefix + key), owner);
        return Long.valueOf(1).equals(result);
    }

    @Override
    public Optional<IdempotencyRecord> find(String key) {
        String raw = redis.opsForValue().get(keyPrefix + key);
        return raw == null ? Optional.empty() : Optional.of(IdempotencyRecord.decode(raw));
    }
}