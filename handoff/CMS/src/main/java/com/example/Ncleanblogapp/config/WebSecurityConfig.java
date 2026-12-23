package com.example.Ncleanblogapp.config;


import com.example.Ncleanblogapp.services.AccountService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.example.Ncleanblogapp.exceptions.CustomCsrfAccessDeniedHandler;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfig {
    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        HttpSessionCsrfTokenRepository repository = new HttpSessionCsrfTokenRepository();
        repository.setHeaderName("X-XSRF-TOKEN");
        return repository;
    }

    /** PostgreSQL nie zapisze znaku zerowego, więc taki formularz odpada od razu, zamiast kończyć się błędem 500. */
    @Bean
    org.springframework.security.web.firewall.StrictHttpFirewall firewall() {
        var firewall = new org.springframework.security.web.firewall.StrictHttpFirewall();
        firewall.setAllowedParameterValues(value -> value == null || value.indexOf('\0') < 0);
        return firewall;
    }

    @Bean
    public static PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static final String[] PUBLIC_READ = {
        "/", "/login", "/sitemap.xml", "/robots.txt", "/favicon.ico", "/polityka-prywatnosci", "/cennik",
        "/blog", "/blog/**", "/account/*", "/wroclaw/**", "/api/nclean-posts",
        "/api/posts", "/api/posts/*", "/css/**", "/js/**", "/image/**", "/images/**",
        "/favicon/**", "/font/**", "/uploads/**", "/webjars/**"
    };

    // Tylko te adresy prowadzą gościa do logowania. Każdy inny nieznany adres to zwykłe 404.
    private static final Pattern PANEL = Pattern.compile(
        "^/(?:manage|narko-clients|narko-newsletter|narko-mailing|export-to-excel|export-to-excel-polo|profile|panel-blog|user|posts)(?:/.*)?$");

    private static boolean isPanel(HttpServletRequest request) {
        return PANEL.matcher(request.getRequestURI().substring(request.getContextPath().length())).matches();
    }

    /**
     * Formularz otwarty rano i wysłany wieczorem ma dojść, choć sesja dawno wygasła. Zamiast klucza z sesji
     * wystarcza to, co przeglądarka sama dopisuje o pochodzeniu wysyłki. Obca strona nie może tego podrobić.
     */
    static boolean ownContactForm(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())
                || !(request.getContextPath() + CustomCsrfAccessDeniedHandler.CONTACT).equals(request.getRequestURI())) return false;
        String site = request.getHeader("Sec-Fetch-Site"), origin = request.getHeader("Origin");
        if (site != null) return site.equals("same-origin");
        try {
            return origin != null && request.getServerName().equalsIgnoreCase(java.net.URI.create(origin).getHost());
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private static final String[] MAIL_API = {
        "/mail/api/nclean-send-email", "/mail/api/polo-send-email",
        "/mail/api/polo-user-data-delete", "/mail/api/polo-user-data-delete-confirmation",
        "/mail/api/polo-user-data-change-request", "/mail/api/polo-user-data-change-auth"
    };

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AccountService accounts,
            @Value("${nclean.crm.owner-id:0}") long ownerId,
            @Value("${nclean.crm.site-enabled:false}") boolean siteEnabled,
            @Value("${nclean.crm.port:8081}") int port) throws Exception {
        if (ownerId > 0) {
            http.addFilterBefore(new CrmOwnerFilter(accounts, ownerId, siteEnabled, CrmOwnerFilter.localCrm(port)),
                    AuthorizationFilter.class);
        }

        http.addFilterBefore(new ContactLimitFilter(), org.springframework.security.web.csrf.CsrfFilter.class);
        http.cors(Customizer.withDefaults());
        // HSTS ustawia serwer pośredniczący dla całej domeny. Drugi nagłówek zmieniłby jego zakres.
        http.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()).httpStrictTransportSecurity(hsts -> hsts.disable()));
        http.authorizeHttpRequests(auth -> auth
            .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
            .requestMatchers("/error").permitAll()
            .requestMatchers(HttpMethod.GET, PUBLIC_READ).permitAll()
            .requestMatchers(HttpMethod.HEAD, PUBLIC_READ).permitAll()
            .requestMatchers(HttpMethod.POST, MAIL_API).permitAll()
            .requestMatchers(HttpMethod.POST, CustomCsrfAccessDeniedHandler.CONTACT).permitAll()
            .requestMatchers("/manage/nclean", "/manage/nclean/**").hasAnyRole("ADMIN","CRM_SITE")
            .requestMatchers("/manage/**", "/narko-clients/**", "/narko-newsletter", "/narko-newsletter/**",
                "/narko-mailing", "/narko-mailing/**", "/export-to-excel", "/export-to-excel-polo",
                "/profile/manage").hasRole("ADMIN")
            .requestMatchers("/panel-blog", "/user/posts/*", "/posts/**").hasAnyRole("ADMIN","USER","CRM_BLOG")
            .requestMatchers("/profile", "/user/*", "/user/edit/*").hasAnyRole("ADMIN","USER")
            .anyRequest().denyAll());

        http.formLogin(customizer -> {
            customizer.loginPage("/login")
            .loginProcessingUrl("/login")
            .usernameParameter("email")
            .passwordParameter("password")
            .defaultSuccessUrl("/panel-blog").failureUrl("/login?error=true").permitAll();
            
        });

        http.logout(customizer -> {
            customizer.logoutUrl("/logout")
            .invalidateHttpSession(true)
            .logoutSuccessUrl("/login?logout").permitAll();
        });

        http.sessionManagement((sessions) -> {
            sessions.sessionConcurrency((concurrency) -> {
                concurrency.maximumSessions(1).expiredUrl("/login?logout");
            }).sessionCreationPolicy(SessionCreationPolicy.ALWAYS);
            
        });

        http.headers(Customizer.withDefaults());
        // Po zalogowaniu wracamy tam, gdzie ktoś szedł, ale tylko na ekrany panelu, a nie do brakującego obrazka.
        var wanted = new HttpSessionRequestCache();
        wanted.setRequestMatcher(request -> "GET".equals(request.getMethod()) && isPanel(request));
        wanted.setMatchingRequestParameterName(null);
        http.requestCache(cache -> cache.requestCache(wanted));
        http.exceptionHandling(exception -> exception
            .accessDeniedHandler(new CustomCsrfAccessDeniedHandler())
            .authenticationEntryPoint((request, response, error) -> {
                if (isPanel(request))
                    new LoginUrlAuthenticationEntryPoint("/login").commence(request, response, error);
                else response.sendError(HttpServletResponse.SC_NOT_FOUND);
            }));
        http.csrf(customizer -> {
            customizer.csrfTokenRepository(csrfTokenRepository());
            customizer.ignoringRequestMatchers(MAIL_API);
            customizer.ignoringRequestMatchers(WebSecurityConfig::ownContactForm);
        });

        return http.build();   

    }
        @Bean
        CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedHeaders(List.of("*")); 
        configuration.setAllowedOrigins(Arrays.asList("https://nclean.pl/","https://polonarko.com/"));
        // configuration.setAllowedOrigins(Arrays.asList("http://nclean.localhost/","http://polonarko.localhost/","http://blog.nclean.localhost/","http:/localhost:9000/","http://localhost:5173/"));
        configuration.setAllowedMethods(Arrays.asList("POST","GET","OPTIONS","PUT","DELETE"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}