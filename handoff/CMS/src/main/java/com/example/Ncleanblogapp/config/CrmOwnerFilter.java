package com.example.Ncleanblogapp.config;

import com.example.Ncleanblogapp.services.AccountService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Only configured NClean content routes can borrow the active CRM identity, for this request only.
final class CrmOwnerFilter extends OncePerRequestFilter {
    private final AccountService accounts;
    private final long ownerId;
    private final boolean siteEnabled;
    private final Predicate<String> verify;

    CrmOwnerFilter(AccountService accounts, long ownerId, boolean siteEnabled, Predicate<String> verify) {
        this.accounts = accounts;
        this.ownerId = ownerId;
        this.siteEnabled = siteEnabled;
        this.verify = verify;
    }

    static Predicate<String> localCrm(int port) {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var uri = URI.create("http://127.0.0.1:" + port + "/crm/internal/cms-session");
        return id -> {
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(2))
                    .header("Cookie", "NCLEAN_CRM_SESSION=" + id).GET().build();
            try {
                var response = client.send(request, HttpResponse.BodyHandlers.discarding());
                return response.statusCode() == 204 &&
                        response.headers().firstValue("X-Nclean-Session").orElse("").equals("owner");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return false;
            } catch (IOException ex) {
                return false;
            }
        };
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        var current = SecurityContextHolder.getContext().getAuthentication();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean site = siteEnabled && (path.equals("/manage/nclean") || path.startsWith("/manage/nclean/")
                || path.matches("/(manage/narco-clients|narko-clients/delete/[0-9]+|narko-newsletter|narko-mailing|export-to-excel(-polo)?)"));
        boolean blog = path.matches("/(panel-blog|user/posts/[^/]+|posts/(new|[0-9]+(/(edit|delete))?))");
        return ownerId <= 0 || !(blog || site)
                || (current != null && !(current instanceof org.springframework.security.authentication.AnonymousAuthenticationToken));
    }

    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        String id = null;
        if (req.getCookies() != null) {
            for (Cookie cookie : req.getCookies()) {
                if (!"NCLEAN_CRM_SESSION".equals(cookie.getName())) continue;
                if (id != null) { res.sendError(403); return; }
                id = cookie.getValue();
            }
        }
        if (id == null || !id.matches("[A-Za-z0-9._-]{16,128}") || !verify.test(id)) {
            chain.doFilter(req, res);
            return;
        }
        var owner = accounts.getById(ownerId).filter(a -> a.isEnabled() &&
                a.getAuthorities().stream().anyMatch(r -> "ROLE_ADMIN".equals(r.getName())));
        if (owner.isEmpty()) { res.sendError(403); return; }

        var previous = SecurityContextHolder.getContext();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                owner.get().getEmail(), null, siteEnabled
                    ? List.of(new SimpleGrantedAuthority("ROLE_CRM_BLOG"), new SimpleGrantedAuthority("ROLE_CRM_SITE"))
                    : List.of(new SimpleGrantedAuthority("ROLE_CRM_BLOG"))));
        SecurityContextHolder.setContext(context);
        req.setAttribute("crmOwner", true);
        try {
            chain.doFilter(req, res);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}
