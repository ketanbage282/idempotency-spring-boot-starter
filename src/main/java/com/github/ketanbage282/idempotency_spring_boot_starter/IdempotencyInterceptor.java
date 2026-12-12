package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class IdempotencyInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyInterceptor.class);
    private static final String CLAIM_ATTRIBUTE = IdempotencyInterceptor.class.getName() + ".claim";
    private static final int MAX_KEY_LENGTH = 255;

    private record Claim(String key, String owner, String fingerprint, Duration ttl) {
    }

    private final IdempotencyStore store;
    private final IdempotencyProperties props;
    private final IdempotencyMetrics metrics;

    public IdempotencyInterceptor(IdempotencyStore store, IdempotencyProperties props) {
        this(store, props, IdempotencyMetrics.NOOP);
    }

    public IdempotencyInterceptor(IdempotencyStore store, IdempotencyProperties props,
                                  IdempotencyMetrics metrics) {
        this.store = store;
        this.props = props;
        this.metrics = metrics;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        Idempotent annotation = method.getMethodAnnotation(Idempotent.class);
        if (annotation == null) {
            return true;
        }

        String idemKey = request.getHeader(props.getHeaderName());
        if (idemKey == null || idemKey.isBlank()) {
            metrics.request("missing_key");
            IdempotencyErrorWriter.error(response, 400, "missing_idempotency_key",
                    "This endpoint requires the " + props.getHeaderName() + " header");
            return false;
        }
        if (idemKey.length() > MAX_KEY_LENGTH) {
            metrics.request("invalid_key");
            IdempotencyErrorWriter.error(response, 400, "invalid_idempotency_key",
                    "The idempotency key is too long");
            return false;
        }

        CachedBodyRequest cached = WebUtils.getNativeRequest(request, CachedBodyRequest.class);
        if (cached == null) {
            throw new IllegalStateException("IdempotencyFilter is not registered");
        }

        String httpMethod = request.getMethod();
        String path = request.getRequestURI();
        String fingerprint = RequestFingerprint.of(httpMethod, path, cached.getCachedBody());
        String storeKey = RequestFingerprint.of(httpMethod, path, idemKey.getBytes(StandardCharsets.UTF_8));
        Duration ttl = annotation.ttlSeconds() > 0
                ? Duration.ofSeconds(annotation.ttlSeconds())
                : props.getTtl();

        ClaimResult claim;
        try {
            claim = store.tryClaim(storeKey, fingerprint, props.getLease());
        } catch (RuntimeException e) {
            metrics.request("store_unavailable");
            if (props.getOnStoreFailure() == StoreFailureMode.FAIL_OPEN) {
                log.warn("Idempotency store unavailable, running the request without protection", e);
                return true; // no claim recorded, so afterCompletion does nothing
            }
            log.error("Idempotency store unavailable, rejecting the request", e);
            response.setHeader("Retry-After", "5");
            IdempotencyErrorWriter.error(response, 503, "idempotency_store_unavailable",
                    "The idempotency store is unavailable, please retry later");
            return false;
        }

        if (claim.acquired()) {
            metrics.request("claimed");
            request.setAttribute(CLAIM_ATTRIBUTE, new Claim(storeKey, claim.owner(), fingerprint, ttl));
            return true;
        }

        IdempotencyRecord existing = claim.existing();
        if (!existing.fingerprint().equals(fingerprint)) {
            metrics.request("mismatch");
            IdempotencyErrorWriter.error(response, 422, "idempotency_key_reused",
                    "This key was already used with a different request");
            return false;
        }
        if (existing.status() == IdempotencyStatus.IN_PROGRESS) {
            metrics.request("in_progress");
            IdempotencyErrorWriter.error(response, 409, "request_in_progress",
                    "A request with this key is still being processed");
            return false;
        }
        metrics.request("replayed");
        IdempotencyErrorWriter.replay(response, existing.response());
        return false;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        Claim claim = (Claim) request.getAttribute(CLAIM_ATTRIBUTE);
        if (claim == null) {
            return;
        }
        request.removeAttribute(CLAIM_ATTRIBUTE);
        try {
            ContentCachingResponseWrapper wrapper =
                    WebUtils.getNativeResponse(response, ContentCachingResponseWrapper.class);
            if (ex != null || wrapper == null || response.getStatus() >= 500) {
                store.release(claim.key(), claim.owner()); // let the client retry
                metrics.completion("released");
                return;
            }
            StoredResponse stored = new StoredResponse(response.getStatus(), response.getContentType(),
                    new String(wrapper.getContentAsByteArray(), StandardCharsets.UTF_8));
            if (store.complete(claim.key(), claim.owner(), claim.fingerprint(), stored, claim.ttl())) {
                metrics.completion("completed");
            } else {
                metrics.completion("lease_expired");
                log.warn("Idempotency lease expired before the request finished (key {}). "
                                + "A retry may have run the handler again. Consider a longer idempotency.lease.",
                        claim.key());
            }
        } catch (RuntimeException e) {
            metrics.completion("store_error");
            log.warn("Could not finalize idempotency key {}", claim.key(), e);
        }
    }
}