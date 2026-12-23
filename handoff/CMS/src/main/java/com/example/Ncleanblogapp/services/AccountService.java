package com.example.Ncleanblogapp.services;


import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.repositories.AccountRepository;



@Service
public class AccountService {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AccountRepository accountRepository;


    public Account save(Account account) {
        // if(accountRepository.findAll().size() == 0){
             account.setPassword(passwordEncoder.encode(account.getPassword()));
         return accountRepository.save(account);
        // } else {
            // return null;
        // }
       
    }

    public Account updateProfile(Account account) {
        return accountRepository.save(account);
    }

    public Optional<Account> findByEmail(String email) {
        return accountRepository.findOneByEmail(email);
    }

    public Optional<Account> getById(Long id) {
        return accountRepository.findById(id);
    }
    public Optional<Account> findByFirstName(String firstName) {
        return accountRepository.findFirstByFirstNameOrderById(firstName);
    }

}

