# idempotency-spring-boot-starter

[![CI](https://github.com/ketanbage282/idempotency-spring-boot-starter/actions/workflows/ci.yml/badge.svg)](https://github.com/ketanbage282/idempotency-spring-boot-starter/actions/workflows/ci.yml)
[![](https://jitpack.io/v/ketanbage282/idempotency-spring-boot-starter.svg)](https://jitpack.io/#ketanbage282/idempotency-spring-boot-starter)

Idempotency-Key support for Spring Boot APIs, backed by Redis.

> **Status: v0.1.0.** First release. The core flow, failure handling and metrics are implemented and covered by end-to-end tests.
## Why

Clients retry requests: networks time out, users double-click, queues redeliver. Without protection, a retried `POST /payments` can charge a customer twice. This starter follows the Stripe-style `Idempotency-Key` pattern: the first request with a key runs, and later retries with the same key get the stored response instead of running the handler again.

## Install (JitPack)

Add the JitPack repository and the dependency to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
<groupId>com.github.ketanbage282</groupId>
<artifactId>idempotency-spring-boot-starter</artifactId>
<version>v0.1.0</version>
</dependency>
```

Your app needs Spring MVC and a running Redis. Point Spring at it:

```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379
```

## Usage

Annotate a `POST`, `PUT`, `PATCH` or `DELETE` endpoint:

## Demo

A runnable example lives in [`demo/`](demo). It starts a payments API with `@Idempotent` and a PowerShell script that shows each case: first call, replay, changed body (`422`), missing key (`400`) and a duplicate during the first call (`409`).

```powershell
docker compose up -d
.\mvnw.cmd -f demo/pom.xml spring-boot:run
```

In a second terminal:

```powershell
cd demo
.\demo.ps1
```
```java
@PostMapping("/payments")
@Idempotent
public ResponseEntity<Payment> pay(@RequestBody PaymentRequest request) {
    // runs once per Idempotency-Key
}
```

The client sends a unique key with each logical operation:

```
POST /payments
Idempotency-Key: 7c9e6679-7425-40de-944b-e07fc1f90ae7
Content-Type: application/json

{"amount": 500, "currency": "INR"}
```

The key is scoped to the HTTP method and path, so the same key on two endpoints never collides.
Optional per-endpoint TTL: `@Idempotent(ttlSeconds = 3600)`.

## Configuration

```yaml
idempotency:
  enabled: true
  header-name: Idempotency-Key
  ttl: 24h
  lease: 60s
  key-prefix: "idem:"
  on-store-failure: FAIL_CLOSED
```

| Property | Default | Meaning |
|---|---|---|
| `idempotency.enabled` | `true` | Turn the starter on or off |
| `idempotency.header-name` | `Idempotency-Key` | Request header that carries the key |
| `idempotency.ttl` | `24h` | How long a completed response is kept |
| `idempotency.lease` | `60s` | How long a request may stay in progress before its key expires |
| `idempotency.key-prefix` | `idem:` | Prefix for Redis keys |
| `idempotency.on-store-failure` | `FAIL_CLOSED` | When Redis is unavailable: `FAIL_CLOSED` rejects the request with `503`, `FAIL_OPEN` runs it without idempotency protection |

## Behaviour

| Case | Result |
|---|---|
| New key | Run the handler, store the response (2xx and 4xx) |
| Same key, same request, completed | Replay the stored status and body with `Idempotent-Replayed: true` |
| Same key, first request still running | `409 Conflict` |
| Same key, different method, path or body | `422 Unprocessable Entity` |
| Missing or blank key | `400 Bad Request` |
| Key longer than 255 characters | `400 Bad Request` |
| Handler throws or returns 5xx | Key is released, so a retry runs the handler again |
| Redis unavailable | `503` with `Retry-After: 5` (`FAIL_CLOSED`), or the request runs unprotected (`FAIL_OPEN`) |

### Error responses

Errors are JSON, for example `{"error":"request_in_progress","message":"..."}`:

| Status | `error` code |
|---|---|
| 400 | `missing_idempotency_key`, `invalid_idempotency_key` |
| 409 | `request_in_progress` |
| 422 | `idempotency_key_reused` |
| 503 | `idempotency_store_unavailable` |

## How it works

1. A servlet filter buffers the request body and captures the response body, only for non-safe requests that carry the idempotency header.
2. An MVC interceptor checks whether the target controller method has `@Idempotent`.
3. It hashes the method, path and body into a fingerprint, then claims the key atomically in Redis (`SET NX` with a lease).
4. If the claim succeeds, the handler runs. The response is stored under the key with the full TTL, and the key is released if the handler fails.
5. If the claim fails, the stored record decides the answer: replay, `409` or `422`.

Completing and releasing a key use Lua scripts that check an owner token, so a slow request can never overwrite the result of the retry that took over.

## Metrics

If Micrometer is on the classpath and a `MeterRegistry` bean exists, the starter publishes two counters:

| Counter | Tag | Values |
|---|---|---|
| `idempotency.requests` | `outcome` | `claimed`, `replayed`, `in_progress` (409), `mismatch` (422), `missing_key`, `invalid_key`, `store_unavailable` |
| `idempotency.completions` | `result` | `completed`, `released`, `lease_expired`, `store_error` |

Without Micrometer the starter runs normally and records nothing.

## Limitations

- Needs a servlet (Spring MVC) application and Redis. Reactive (WebFlux) is not supported.
- Stored response bodies are treated as UTF-8 text. Binary responses are not supported.
- If a handler runs longer than `idempotency.lease`, the key expires and a retry can run the handler a second time. Set the lease above your slowest request.
- If the process crashes after the handler runs but before the response is stored, a retry runs the handler again once the lease expires (at-least-once in that narrow case).
- Redis replication is asynchronous, so a failover can lose a very recent claim.
- With `FAIL_OPEN`, requests that arrive while Redis is down run without protection.

## Roadmap

- [x] Project skeleton, CI, JitPack
- [x] Atomic key claim in Redis
- [x] Request fingerprinting
- [x] `@Idempotent` (filter and interceptor)
- [x] Failure handling (Redis down, lease expiry)
- [x] Micrometer metrics
- [x] Demo app
- [x] v0.1.0 release

## Requirements

Java 17+, Spring Boot 4.x, Redis 6+.

## Local development

```powershell
docker compose up -d
.\mvnw.cmd clean verify
```

Tests use Testcontainers, so Docker must be running.

## License

MIT