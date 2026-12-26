package pl.nclean.crm.security;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;

/**
 * "Nie wylogowuj mnie na tym urządzeniu": a signed cookie, valid for 30 days on the device where the owner ticked it.
 * The signature needs both the password hash from the configuration and the secret from the database.
 */
public class OwnerDevices extends TokenBasedRememberMeServices {
    static final String KEY = "nclean-crm-device";
    static final String COOKIE = "NCLEAN_CRM_DEVICE";
    private final JdbcTemplate db;
    private volatile String secret;
    private volatile long loggedOutAt;

    OwnerDevices(UserDetailsService users, JdbcTemplate db) {
        super(KEY, users);
        this.db = db;
        // Screen tests run without a database; remembered logins then end with the application.
        secret = db == null
                ? UUID.randomUUID().toString()
                : db.queryForObject("SELECT secret::text FROM owner_device_secret", String.class);
        setCookieName(COOKIE);
        setTokenValiditySeconds((int) Duration.ofDays(30).toSeconds());
        setCookieCustomizer(cookie -> cookie.setAttribute("SameSite", "Strict"));
    }

    @Override
    protected String makeTokenSignature(
            long expires, String username, String password, RememberMeTokenAlgorithm algorithm) {
        return super.makeTokenSignature(expires, username, password + secret, algorithm);
    }

    /** For a lost phone: every remembered device and every open session, this one included, needs the password again. */
    public void logOutEverywhere() {
        secret = db == null
                ? UUID.randomUUID().toString()
                : db.queryForObject(
                        "UPDATE owner_device_secret SET secret=gen_random_uuid() RETURNING secret::text", String.class);
        loggedOutAt = System.currentTimeMillis();
    }

    Filter endedSessions() {
        return (request, response, chain) -> {
            var session = ((HttpServletRequest) request).getSession(false);
            if (session != null && session.getCreationTime() <= loggedOutAt) session.invalidate();
            chain.doFilter(request, response);
        };
    }
}
