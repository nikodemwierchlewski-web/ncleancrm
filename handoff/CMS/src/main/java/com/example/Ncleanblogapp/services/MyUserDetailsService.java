package com.example.Ncleanblogapp.services;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.models.FishWebEmail;




@Component("userDetailsService")
public class MyUserDetailsService implements UserDetailsService {

    @Autowired
    private AccountService accountService;
    @Autowired
    private LoginAttemptService loginAttemptService;
    @Autowired
    private NcleanEmailService ncleanEmailService;


    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        
        if(loginAttemptService.isBlocked()){
            FishWebEmail fishWebEmail = new FishWebEmail();
            fishWebEmail.setAccessNumbers(loginAttemptService.MAX_ATTEMPT);
            fishWebEmail.setIp(loginAttemptService.getClientIP());
            ncleanEmailService.sendWarningMessage(fishWebEmail);
            throw new RuntimeException("Blocked");


        }
        
        boolean enabled = true;
        boolean accountNotExpired = true;
        boolean credentialsNonExpired = true;
        boolean accountNotBlocked = true;
        Optional<Account> optionalAccount = accountService.findByEmail(email);

        if (!optionalAccount.isPresent()) {
            throw new UsernameNotFoundException("Account not found");
        }

        Account account = optionalAccount.get();

        List<GrantedAuthority> grantedAuthorities = account
                .getAuthorities()
                .stream()
                .map(authority -> new SimpleGrantedAuthority(authority.getName()))
                .collect(Collectors.toList());
        

        return new org.springframework.security.core.userdetails.User(account.getEmail(), account.getPassword(),account.isEnabled(),accountNotExpired,credentialsNonExpired,accountNotBlocked,
                grantedAuthorities);
    }
}

