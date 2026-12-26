package com.example.Ncleanblogapp.services;

import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** Po dziesięciu złych hasłach z jednego adresu logowanie jest z niego zablokowane na dobę od ostatniej próby. */
@Service
@RequiredArgsConstructor
public class LoginAttemptService {
    public static final int MAX_ATTEMPT = 10;

    private final Cache<String, Integer> failed = CacheBuilder.newBuilder().expireAfterWrite(1, TimeUnit.DAYS).build();
    private final HttpServletRequest request;

    public void loginFailed(String ip) {
        failed.asMap().merge(ip, 1, Integer::sum);
    }

    public boolean isBlocked() {
        Integer count = failed.getIfPresent(getClientIP());
        return count != null && count >= MAX_ATTEMPT;
    }

    public String getClientIP() {
        // Tomcat ustala adres z nagłówków zaufanego serwera pośredniczącego (server.forward-headers-strategy).
        return request.getRemoteAddr();
    }
}
