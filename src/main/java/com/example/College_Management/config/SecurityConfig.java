package com.example.College_Management.config;

import com.example.College_Management.security.UserIdAuthenticationFilter;
import com.example.College_Management.security.UserIdAuthenticationProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UserIdAuthenticationProvider userIdAuthenticationProvider) throws Exception {
        UserIdAuthenticationFilter userIdFilter =
                new UserIdAuthenticationFilter(new ProviderManager(userIdAuthenticationProvider));
        http
                .csrf(csrf -> {})

                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/login", "/favicon.ico", "/css/**", "/js/**", "/images/**").permitAll()
                            .requestMatchers("/admin/**").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/notifications/admin/**").hasRole("ADMIN")
                            .requestMatchers(HttpMethod.POST, "/api/notifications/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                            .requestMatchers(HttpMethod.GET, "/api/notifications/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                            .requestMatchers("/api/notifications/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")

                            // 🛑 Submit endpoint par SIRF STUDENT role allowed hai
                            .requestMatchers("/api/common/student/assignment/submit").hasRole("STUDENT")
                            // Student assignments readable by STUDENT, TEACHER, and ADMIN with service ownership checks
                            .requestMatchers("/api/common/student/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                            // 🔥 FIX 1: Is line ko exact aise likho.
                            // Ye allow karega ki Student bhi /teacher ke andar common API use kar sake
                            .requestMatchers("/teacher/api/common/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                            .requestMatchers("/api/common/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")

                            .requestMatchers("/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                            .requestMatchers("/student/**").hasAnyRole("STUDENT", "ADMIN")
                            .anyRequest().authenticated()
                    )
                .addFilterAt(userIdFilter, UsernamePasswordAuthenticationFilter.class)
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                );

        return http.build();
    }
}
