package com.github.ketanbage282.idempotency_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import jakarta.servlet.http.HttpServletRequest;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.github.ketanbage282.idempotency_spring_boot_starter.testapp.TestController;

class IdempotencyInterceptorFailureTest {

    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final IdempotencyProperties props = new IdempotencyProperties();
    private final IdempotencyInterceptor interceptor = new IdempotencyInterceptor(store, props);
    private HandlerMethod handler;

    @BeforeEach
    void setUp() throws Exception {
        Method method = TestController.class.getMethod("pay", String.class);
        handler = new HandlerMethod(new TestController(), method);
    }

    private CachedBodyRequest request() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payments");
        request.addHeader("Idempotency-Key", "k-1");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        return new CachedBodyRequest(request);
    }

    @Test
    void storeDownFailsClosedWith503ByDefault() throws Exception {
        when(store.tryClaim(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("down"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean proceed = interceptor.preHandle(request(), response, handler);

        assertThat(proceed).isFalse();
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
        assertThat(response.getContentAsString()).contains("idempotency_store_unavailable");
    }

    @Test
    void storeDownFailsOpenWhenConfigured() throws Exception {
        props.setOnStoreFailure(StoreFailureMode.FAIL_OPEN);
        when(store.tryClaim(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("down"));
        HttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean proceed = interceptor.preHandle(request, response, handler);
        interceptor.afterCompletion(request, new ContentCachingResponseWrapper(response), handler, null);

        assertThat(proceed).isTrue();
        verify(store, never()).complete(any(), any(), any(), any(), any());
    }

    @Test
    void failureWhileStoringTheResultDoesNotBreakTheResponse() throws Exception {
        when(store.tryClaim(anyString(), anyString(), any(Duration.class)))
                .thenReturn(new ClaimResult(true, "owner", null));
        when(store.complete(any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("down"));
        HttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, handler)).isTrue();

        assertThatCode(() -> interceptor.afterCompletion(
                request, new ContentCachingResponseWrapper(response), handler, null))
                .doesNotThrowAnyException();
    }
}