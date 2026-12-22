package pl.nclean.crm.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {
    private static final String PHONE_CLICK="/rezerwacja/telefon";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, @Value("${crm.online.public:false}") boolean publicForm) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/rezerwacja","/rezerwacja/kalendarz").access((principal, context) ->
                    new org.springframework.security.authorization.AuthorizationDecision(publicForm ||
                        principal.get().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_OWNER"))))
                // Anonymous counter without personal data, works also before the public calendar opens.
                .requestMatchers(HttpMethod.POST,PHONE_CLICK).permitAll()
                .requestMatchers("/login","/css/**","/js/**","/font/**","/pixel/**","/icons.svg","/error","/manifest.webmanifest","/sw.js","/offline.html","/pwa/icon-192.png","/pwa/icon-512.png").permitAll()
                .anyRequest().hasRole("OWNER"))
            .headers(headers -> headers
                // The CRM shares nclean.pl with the public site, so it must not decide for other subdomains.
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(false))
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'"))
                .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN)))
            .formLogin(login -> login.loginPage("/login").defaultSuccessUrl("/today", false).permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/login?logout").invalidateHttpSession(true).deleteCookies("NCLEAN_CRM_SESSION"))
            .csrf(csrf -> csrf.ignoringRequestMatchers(PHONE_CLICK))
            .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean
    UserDetailsService users(@Value("${crm.admin.username}") String username,
                             @Value("${crm.admin.password-hash}") String hash) {
        if (username.isBlank() || !hash.matches("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}")) {
            throw new IllegalArgumentException("Set a CRM owner username and a valid BCrypt password hash");
        }
        return new InMemoryUserDetailsManager(User.withUsername(username)
            .password(hash).roles("OWNER").build());
    }
}
