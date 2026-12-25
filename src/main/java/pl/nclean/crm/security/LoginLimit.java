package pl.nclean.crm.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ten wrong passwords from one address stop further attempts from it for a quarter of an hour. Even the right password
 * waits then, so guessing brings nothing. Devices that are already logged in are not affected.
 */
final class LoginLimit extends OncePerRequestFilter {
    static final int ATTEMPTS = 10;
    static final long PAUSE = Duration.ofMinutes(15).toMillis();
    private static final int MOST_ADDRESSES = 8192;

    private record Failures(int count, long last) { }
    private final Map<String, Failures> addresses = new HashMap<>();
    private final LongSupplier clock;

    LoginLimit(LongSupplier clock) {
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !(request.getContextPath() + "/login").equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (stopped(visitor(request))) response.sendRedirect(request.getContextPath() + "/login?wait");
        else chain.doFilter(request, response);
    }

    /**
     * A proxy in its own container is not trusted, so every visitor would share its address and a stranger could keep
     * the owner out. The proxy adds the real address at the end of the header, so for counting the last one is used.
     */
    static String visitor(HttpServletRequest request) {
        String peer = request.getRemoteAddr(), forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || !peer.matches("127\\..*|10\\..*|192\\.168\\..*|172\\.(?:1[6-9]|2\\d|3[01])\\..*|::1|(?:0:){7}1|f[cd].*")) return peer;
        String last = forwarded.substring(forwarded.lastIndexOf(',') + 1).strip();
        return last.matches("[0-9a-fA-F.:]{3,45}") ? last : peer;
    }

    synchronized boolean stopped(String address) {
        var failures = addresses.get(address);
        return failures != null && failures.count() >= ATTEMPTS && recent(failures);
    }

    synchronized void failed(String address) {
        if (addresses.size() >= MOST_ADDRESSES) addresses.values().removeIf(old -> !recent(old));
        if (addresses.size() >= MOST_ADDRESSES) addresses.clear();
        addresses.merge(address, new Failures(1, clock.getAsLong()),
            (before, now) -> recent(before) ? new Failures(before.count() + 1, now.last()) : now);
    }

    synchronized void succeeded(String address) {
        addresses.remove(address);
    }

    private boolean recent(Failures failures) {
        return clock.getAsLong() - failures.last() < PAUSE;
    }
}
