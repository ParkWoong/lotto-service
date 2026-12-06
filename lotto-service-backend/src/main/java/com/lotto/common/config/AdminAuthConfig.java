package com.lotto.common.config;

import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.ApiProperties;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration(proxyBeanMethods = false)
public class AdminAuthConfig {

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> adminTokenFilter(
            final ApiProperties api,
            @Qualifier("handlerExceptionResolver") final HandlerExceptionResolver resolver) {
        final String token = api.adminToken();
        final byte[] expected = token == null || token.isBlank() ? null : digest(token);
        final OncePerRequestFilter filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(
                    final HttpServletRequest request, final HttpServletResponse response, final FilterChain chain)
                    throws ServletException, IOException {
                final String provided = request.getHeader(api.adminTokenHeader());
                if (expected == null || provided == null || !MessageDigest.isEqual(expected, digest(provided))) {
                    resolver.resolveException(request, response, null, new LottoException(ErrorCode.UNAUTHORIZED));
                    return;
                }
                chain.doFilter(request, response);
            }
        };
        final FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns(api.adminPathPattern());
        return registration;
    }

    private byte[] digest(final String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (final NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
