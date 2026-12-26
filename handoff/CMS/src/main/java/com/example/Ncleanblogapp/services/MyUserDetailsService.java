package com.example.Ncleanblogapp.services;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

import com.example.Ncleanblogapp.models.Account;

import lombok.RequiredArgsConstructor;

/** Logowanie do panelu strony adresem e-mail. */
@Component("userDetailsService")
@RequiredArgsConstructor
public class MyUserDetailsService implements UserDetailsService {
    private final AccountService accounts;
    private final LoginAttemptService attempts;
    private final NcleanEmailService mail;

    @Override
    public UserDetails loadUserByUsername(String email) {
        if (attempts.isBlocked()) {
            mail.sendWarningMessage(attempts.getClientIP(), LoginAttemptService.MAX_ATTEMPT);
            throw new RuntimeException("Blocked");
        }
        Account account = accounts.findByEmail(email).orElseThrow(() -> new UsernameNotFoundException("Account not found"));
        return new User(account.getEmail(), account.getPassword(), account.isEnabled(), true, true, true,
            account.getAuthorities().stream().map(authority -> new SimpleGrantedAuthority(authority.getName())).toList());
    }
}
