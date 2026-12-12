package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class RedisIdempotencyStoreTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static LettuceConnectionFactory factory;
    static RedisIdempotencyStore store;

    @BeforeAll
    static void setUp() {
        factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        store = new RedisIdempotencyStore(template, "test:");
    }

    @AfterAll
    static void tearDown() {
        factory.destroy();
    }
    @Test
    void expiredLeaseLetsRetryClaimAndBlocksLateCompletion() throws Exception {
        ClaimResult first = store.tryClaim("lease", "hash-6", Duration.ofMillis(300));
        Thread.sleep(500);

        ClaimResult second = store.tryClaim("lease", "hash-6", Duration.ofSeconds(30));
        assertThat(second.acquired()).isTrue();

        StoredResponse late = new StoredResponse(200, "text/plain", "late");
        assertThat(store.complete("lease", first.owner(), "hash-6", late, Duration.ofHours(1))).isFalse();
        assertThat(store.complete("lease", second.owner(), "hash-6", late, Duration.ofHours(1))).isTrue();
    }
    @Test
    void onlyOneParallelClaimWins() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ClaimResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return store.tryClaim("parallel", "hash-1", Duration.ofSeconds(30));
            }));
        }
        start.countDown();
        long winners = 0;
        for (Future<ClaimResult> f : futures) {
            if (f.get().acquired()) winners++;
        }
        pool.shutdown();
        assertThat(winners).isEqualTo(1);
    }

    @Test
    void completedKeyReplaysStoredResponse() {
        ClaimResult claim = store.tryClaim("replay", "hash-2", Duration.ofSeconds(30));
        assertThat(claim.acquired()).isTrue();

        StoredResponse response = new StoredResponse(201, "application/json", "{\"id\":42}");
        assertThat(store.complete("replay", claim.owner(), "hash-2", response, Duration.ofHours(1))).isTrue();

        ClaimResult retry = store.tryClaim("replay", "hash-2", Duration.ofSeconds(30));
        assertThat(retry.acquired()).isFalse();
        assertThat(retry.existing().status()).isEqualTo(IdempotencyStatus.COMPLETED);
        assertThat(retry.existing().response()).isEqualTo(response);
    }

    @Test
    void inProgressKeyIsVisibleToRetries() {
        store.tryClaim("busy", "hash-3", Duration.ofSeconds(30));
        ClaimResult retry = store.tryClaim("busy", "hash-3", Duration.ofSeconds(30));
        assertThat(retry.acquired()).isFalse();
        assertThat(retry.existing().status()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
    }

    @Test
    void completeFailsForWrongOwner() {
        store.tryClaim("owner-check", "hash-4", Duration.ofSeconds(30));
        StoredResponse response = new StoredResponse(200, "text/plain", "x");
        assertThat(store.complete("owner-check", "someone-else", "hash-4", response, Duration.ofHours(1))).isFalse();
    }

    @Test
    void releaseAllowsReclaim() {
        ClaimResult claim = store.tryClaim("release", "hash-5", Duration.ofSeconds(30));
        assertThat(store.release("release", claim.owner())).isTrue();
        assertThat(store.tryClaim("release", "hash-5", Duration.ofSeconds(30)).acquired()).isTrue();
    }
}