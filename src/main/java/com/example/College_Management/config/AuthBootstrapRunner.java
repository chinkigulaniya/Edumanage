package com.example.College_Management.config;

import com.example.College_Management.service.AuthAccountService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Seeds default Administrator credentials and initializes BCrypt initial-ID passwords
 * for any existing Teacher or Student accounts on startup.
 */
@Configuration
public class AuthBootstrapRunner {

    @Bean
    public ApplicationRunner seedDefaultPasswords(AuthAccountService authAccountService) {
        return args -> authAccountService.seedDefaultsAndBackfillPasswords();
    }
}
