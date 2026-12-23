package com.example.College_Management.config;

import com.example.College_Management.security.UserIdAuthenticationFilter;
import com.example.College_Management.security.UserIdAuthenticationProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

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
                        .requestMatchers("/", "/login", "/forgot-password", "/auth/forgot-password/**", "/error", "/favicon.ico", "/css/**", "/js/**", "/images/**").permitAll()
                        .requestMatchers("/auth/change-password", "/auth/security-profile").authenticated()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/notifications/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/notifications/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/notifications/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/notifications/teacher/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers("/api/notifications/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")

                        .requestMatchers("/api/attendance/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/attendance/unlock", "/api/attendance/lock").hasRole("ADMIN")
                        .requestMatchers("/api/attendance/student/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                        .requestMatchers("/api/attendance/**").hasAnyRole("TEACHER", "ADMIN")

                        .requestMatchers("/api/school-classes/**", "/api/courses/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")

                        // Talent Showcase, Digital Library & Student Leave Requests (fine-grained role/owner checks in Services)
                        .requestMatchers("/talent/**", "/library/**", "/leaves/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                        .requestMatchers("/marksheets/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/institution/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/institution/**").hasAnyRole("TEACHER", "ADMIN")

                        // Assignment file upload & downloads
                        .requestMatchers("/api/common/student/assignment/submit").hasRole("STUDENT")
                        .requestMatchers("/api/common/assignments/submission/*/file").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                        .requestMatchers("/api/common/student/**").hasAnyRole("STUDENT", "TEACHER", "ADMIN")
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
