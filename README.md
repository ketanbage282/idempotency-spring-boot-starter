# idempotency-spring-boot-starter

[![CI](https://github.com/ketanbage282/idempotency-spring-boot-starter/actions/workflows/ci.yml/badge.svg)](https://github.com/ketanbage282/idempotency-spring-boot-starter/actions/workflows/ci.yml)
[![](https://jitpack.io/v/ketanbage282/idempotency-spring-boot-starter.svg)](https://jitpack.io/#ketanbage282/idempotency-spring-boot-starter)
Idempotency-Key support for Spring Boot APIs, backed by Redis.

> **Status: work in progress.** The API below is the planned design. Not everything is implemented yet.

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

You also need Spring Web and Spring Data Redis in your app, and a running Redis.

## Usage

Annotate the endpoint:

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

## Configuration

```yaml
idempotency:
  enabled: true
  header-name: Idempotency-Key
  ttl: 24h
  key-prefix: "idem:"
```

| Property | Default | Meaning |
|---|---|---|
| `idempotency.enabled` | `true` | Turn the starter on or off |
| `idempotency.header-name` | `Idempotency-Key` | Request header that carries the key |
| `idempotency.ttl` | `24h` | How long a key and its stored response are kept |
| `idempotency.key-prefix` | `idem:` | Prefix for Redis keys |

## Behaviour

| Case | Result |
|---|---|
| New key | Run the handler and store the response |
| Same key, same body, already completed | Replay the stored response |
| Same key, first request still running | `409 Conflict` |
| Same key, different body | `422 Unprocessable Entity` |
| Missing key | `400 Bad Request` (configurable) |

## How it works

1. The aspect reads the `Idempotency-Key` header.
2. It claims the key atomically in Redis (`SET NX` with a TTL).
3. It marks the key `IN_PROGRESS`, runs the handler, then stores the response and marks it `COMPLETED`.
4. It hashes the request body so a reused key with different content is rejected.

## Roadmap

- [x] Project skeleton, CI, JitPack
- [ ] Atomic key claim in Redis
- [ ] Request fingerprinting
- [ ] `@Idempotent` aspect
- [ ] Failure handling (crash mid-request, timeouts)
- [ ] Micrometer metrics
- [ ] v0.1.0 release

## Requirements

Java 17+, Spring Boot 4.x, Redis 6+.

## Local development

```powershell
docker compose up -d
.\mvnw.cmd clean verify
```

## License

MIT