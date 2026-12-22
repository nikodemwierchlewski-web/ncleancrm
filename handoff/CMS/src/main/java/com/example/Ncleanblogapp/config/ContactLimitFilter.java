package com.example.Ncleanblogapp.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.web.filter.OncePerRequestFilter;

final class ContactLimitFilter extends OncePerRequestFilter {
    private final Map<String,Integer> counts = new HashMap<>();
    private long window = System.nanoTime();

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        return !"POST".equals(request.getMethod()) || !(path.equals("/send-email")
            || path.startsWith("/mail/api/nclean-send-email") || path.startsWith("/mail/api/polo-send-email"));
    }

    private synchronized boolean allow(String peer) {
        long now = System.nanoTime();
        if (now - window >= TimeUnit.MINUTES.toNanos(1)) {
            window = now;
            counts.clear();
        }
        int used = counts.getOrDefault(peer, 0);
        if (used >= 5 || (used == 0 && counts.size() >= 8192)) return false;
        counts.put(peer, used+1);
        return true;
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        if (allow(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write("Za dużo prób. Spróbuj ponownie za minutę lub zadzwoń do NClean.");
    }
}
