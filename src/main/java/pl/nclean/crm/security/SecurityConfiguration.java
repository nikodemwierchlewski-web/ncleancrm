package pl.nclean.crm.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.firewall.FirewalledRequest;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.StrictHttpFirewall;

@Configuration
public class SecurityConfiguration {
    private static final String BOOKING = "/rezerwacja", PHONE_CLICK = BOOKING + "/telefon";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, OwnerDevices devices, @Value("${crm.online.public:false}") boolean publicForm)
            throws Exception {
        var limit = new LoginLimit(System::currentTimeMillis);
        // After a login the visitor goes where they were heading, exactly as defaultSuccessUrl("/today", false) did.
        var welcome = new SavedRequestAwareAuthenticationSuccessHandler();
        welcome.setDefaultTargetUrl("/today");
        var refusal = new SimpleUrlAuthenticationFailureHandler("/login?error");
        return http.authorizeHttpRequests(auth -> auth.requestMatchers(BOOKING, BOOKING + "/kalendarz")
                        .access((principal, context) ->
                                new org.springframework.security.authorization.AuthorizationDecision(publicForm
                                        || principal.get().getAuthorities().stream()
                                                .anyMatch(a -> a.getAuthority().equals("ROLE_OWNER"))))
                        // Anonymous counter without personal data, works also before the public calendar opens.
                        .requestMatchers(HttpMethod.POST, PHONE_CLICK)
                        .permitAll()
                        .requestMatchers(
                                "/login",
                                "/css/**",
                                "/js/**",
                                "/font/**",
                                "/pixel/**",
                                "/icons.svg",
                                "/error",
                                "/manifest.webmanifest",
                                "/sw.js",
                                "/offline.html",
                                "/pwa/icon-192.png",
                                "/pwa/icon-512.png",
                                "/pwa/logo.webp")
                        .permitAll()
                        .anyRequest()
                        .hasRole("OWNER"))
                .headers(headers -> headers
                        // The CRM shares nclean.pl with the public site, so it must not decide for other subdomains.
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(false))
                        .contentSecurityPolicy(
                                csp -> csp.policyDirectives(
                                        "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'"))
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
                                        .ReferrerPolicy.SAME_ORIGIN)))
                .formLogin(login -> login.loginPage("/login")
                        .permitAll()
                        .successHandler((request, response, owner) -> {
                            limit.succeeded(LoginLimit.visitor(request));
                            welcome.onAuthenticationSuccess(request, response, owner);
                        })
                        .failureHandler((request, response, wrong) -> {
                            limit.failed(LoginLimit.visitor(request));
                            refusal.onAuthenticationFailure(request, response, wrong);
                        }))
                .addFilterBefore(limit, UsernamePasswordAuthenticationFilter.class)
                .logout(logout -> logout.logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("NCLEAN_CRM_SESSION"))
                .rememberMe(remember -> remember.key(OwnerDevices.KEY).rememberMeServices(devices))
                .addFilterBefore(devices.endedSessions(), SecurityContextHolderFilter.class)
                .csrf(csrf -> csrf.ignoringRequestMatchers(PHONE_CLICK)
                        .ignoringRequestMatchers(SecurityConfiguration::ownBookingForm))
                // Refused for its CSRF key, so nothing has changed yet: session.js may renew the key and send the form
                // once more.
                .exceptionHandling(errors -> errors.accessDeniedHandler((request, response, refused) -> {
                    if (refused instanceof CsrfException) response.setHeader("X-Nclean-Csrf", "renew");
                    new AccessDeniedHandlerImpl().handle(request, response, refused);
                }))
                .build();
    }

    /**
     * A client may finish the booking form long after the session ended. The browser itself says which page sent
     * the form and another website cannot forge that, so the request is accepted without the key from the session.
     */
    static boolean ownBookingForm(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())
                || !(request.getContextPath() + BOOKING).equals(request.getRequestURI())) return false;
        String site = request.getHeader("Sec-Fetch-Site"), origin = request.getHeader("Origin");
        if (site != null) return site.equals("same-origin");
        try {
            return origin != null
                    && request.getServerName()
                            .equalsIgnoreCase(java.net.URI.create(origin).getHost());
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    /** PostgreSQL cannot store a zero character, so such a form is refused at once instead of failing with error 500. */
    @Bean
    StrictHttpFirewall firewall() {
        var firewall = new StrictHttpFirewall() {
            /** A value read only while the screen is being drawn would still end with error 500, so the address is checked first. */
            @Override
            public FirewalledRequest getFirewalledRequest(HttpServletRequest request) {
                String query = request.getQueryString();
                if (request.getDispatcherType() == DispatcherType.REQUEST && query != null && query.contains("%00")) {
                    throw new RequestRejectedException("The address contains a zero character.");
                }
                return super.getFirewalledRequest(request);
            }
        };
        firewall.setAllowedParameterValues(value -> value == null || value.indexOf('\0') < 0);
        return firewall;
    }

    @Bean
    OwnerDevices ownerDevices(
            UserDetailsService users,
            ObjectProvider<JdbcTemplate> db,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        var devices = new OwnerDevices(users, db.getIfAvailable());
        // A proxy in its own container is not trusted, so the CRM may take an https visit for http. Like the session
        // cookie, this one must not depend on that. Elsewhere it follows the request: the owner's computer has no
        // https.
        if (secure) devices.setUseSecureCookie(true);
        return devices;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    UserDetailsService users(
            @Value("${crm.admin.username}") String username, @Value("${crm.admin.password-hash}") String hash) {
        if (username.isBlank() || !hash.matches("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}")) {
            throw new IllegalArgumentException("Set a CRM owner username and a valid BCrypt password hash");
        }
        return new InMemoryUserDetailsManager(
                User.withUsername(username).password(hash).roles("OWNER").build());
    }
}
