package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.io.IOException;
import java.util.Set;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Makes the request body readable twice and captures the response body, but only for
 * requests that carry an idempotency key. Everything else passes through untouched.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final IdempotencyProperties props;

    public IdempotencyFilter(IdempotencyProperties props) {
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        boolean relevant = !SAFE_METHODS.contains(request.getMethod())
                && request.getHeader(props.getHeaderName()) != null;
        if (!relevant) {
            chain.doFilter(request, response);
            return;
        }

        CachedBodyRequest wrappedRequest = new CachedBodyRequest(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            wrappedResponse.copyBodyToResponse(); // without this the client gets an empty body
        }
    }
}