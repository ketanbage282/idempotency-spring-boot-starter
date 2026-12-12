package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import io.micrometer.core.instrument.MeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

import com.github.ketanbage282.idempotency_spring_boot_starter.testapp.TestApplication;
import com.github.ketanbage282.idempotency_spring_boot_starter.testapp.TestController;

@SpringBootTest(classes = TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdempotencyEndToEndTest {

    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    ApplicationContext context;
    @Autowired
    MeterRegistry meterRegistry;

    private final HttpClient client = HttpClient.newHttpClient();

    // ---------- helpers ----------

    private HttpRequest.Builder request(String path, String key, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return builder;
    }

    private HttpResponse<String> post(String path, String key, String body) throws Exception {
        return client.send(request(path, key, body).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMillis;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError("Condition not met within " + timeoutMillis + " ms");
            }
            Thread.sleep(20);
        }
    }

    // ---------- tests ----------
    @Test
    void metricsCountClaimedReplayedAndMismatch() throws Exception {
        double claimed = meterRegistry.counter("idempotency.requests", "outcome", "claimed").count();
        double replayed = meterRegistry.counter("idempotency.requests", "outcome", "replayed").count();
        double mismatch = meterRegistry.counter("idempotency.requests", "outcome", "mismatch").count();
        double completed = meterRegistry.counter("idempotency.completions", "result", "completed").count();

        String key = newKey();
        post("/payments", key, "{\"amount\":1}");
        post("/payments", key, "{\"amount\":1}");
        post("/payments", key, "{\"amount\":2}");

        assertThat(meterRegistry.counter("idempotency.requests", "outcome", "claimed").count()).isEqualTo(claimed + 1);
        assertThat(meterRegistry.counter("idempotency.requests", "outcome", "replayed").count()).isEqualTo(replayed + 1);
        assertThat(meterRegistry.counter("idempotency.requests", "outcome", "mismatch").count()).isEqualTo(mismatch + 1);
        assertThat(meterRegistry.counter("idempotency.completions", "result", "completed").count()).isEqualTo(completed + 1);
    }
    @Test
    void starterBeansAreRegistered() {
        assertThat(context.getBeansOfType(IdempotencyStore.class)).hasSize(1);
        assertThat(context.getBeansOfType(IdempotencyFilter.class)).hasSize(1);
        assertThat(context.getBeansOfType(IdempotencyInterceptor.class)).hasSize(1);
    }

    @Test
    void firstCallRunsHandlerAndRetryReplaysResponse() throws Exception {
        String key = newKey();
        int before = TestController.PAYMENTS.get();

        HttpResponse<String> first = post("/payments", key, "{\"amount\":500}");
        HttpResponse<String> retry = post("/payments", key, "{\"amount\":500}");

        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(first.headers().firstValue("Idempotent-Replayed")).isEmpty();
        assertThat(retry.statusCode()).isEqualTo(201);
        assertThat(retry.body()).isEqualTo(first.body());
        assertThat(retry.headers().firstValue("Idempotent-Replayed")).contains("true");
        assertThat(TestController.PAYMENTS.get()).isEqualTo(before + 1);
    }

    @Test
    void changedBodyWithSameKeyReturns422() throws Exception {
        String key = newKey();
        int before = TestController.PAYMENTS.get();

        post("/payments", key, "{\"amount\":500}");
        HttpResponse<String> changed = post("/payments", key, "{\"amount\":900}");

        assertThat(changed.statusCode()).isEqualTo(422);
        assertThat(changed.body()).contains("idempotency_key_reused");
        assertThat(TestController.PAYMENTS.get()).isEqualTo(before + 1);
    }

    @Test
    void missingKeyReturns400() throws Exception {
        int before = TestController.PAYMENTS.get();

        HttpResponse<String> response = post("/payments", null, "{\"amount\":500}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("missing_idempotency_key");
        assertThat(TestController.PAYMENTS.get()).isEqualTo(before);
    }

    @Test
    void duplicateWhileFirstIsStillRunningReturns409() throws Exception {
        String key = newKey();
        int before = TestController.SLOW.get();

        CompletableFuture<HttpResponse<String>> firstCall =
                client.sendAsync(request("/slow", key, "{}").build(), HttpResponse.BodyHandlers.ofString());
        waitUntil(() -> TestController.SLOW.get() == before + 1, 5000);

        HttpResponse<String> duplicate = post("/slow", key, "{}");

        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(duplicate.body()).contains("request_in_progress");
        assertThat(firstCall.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        assertThat(TestController.SLOW.get()).isEqualTo(before + 1);
    }

    @Test
    void failingHandlerReleasesTheKeySoRetryRunsAgain() throws Exception {
        String key = newKey();
        int before = TestController.FAILING.get();

        HttpResponse<String> first = post("/fail", key, "{}");
        HttpResponse<String> retry = post("/fail", key, "{}");

        assertThat(first.statusCode()).isEqualTo(500);
        assertThat(retry.statusCode()).isEqualTo(500); // a 409 here would mean the key was not released
        assertThat(TestController.FAILING.get()).isEqualTo(before + 2);
    }

    @Test
    void endpointWithoutAnnotationIsNotAffected() throws Exception {
        String key = newKey();
        int before = TestController.PLAIN.get();

        HttpResponse<String> first = post("/plain", key, "{}");
        HttpResponse<String> second = post("/plain", key, "{}");

        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(second.statusCode()).isEqualTo(200);
        assertThat(TestController.PLAIN.get()).isEqualTo(before + 2);
    }

    @Test
    void parallelDuplicatesRunTheHandlerOnce() throws Exception {
        String key = newKey();
        int before = TestController.SLOW.get();
        int threads = 5;

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return post("/slow", key, "{}").statusCode();
            }));
        }
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(15, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(statuses).allMatch(status -> status == 200 || status == 409);
        assertThat(statuses).contains(200);
        assertThat(TestController.SLOW.get()).isEqualTo(before + 1);
    }
}