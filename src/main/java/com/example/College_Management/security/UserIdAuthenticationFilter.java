package com.example.College_Management.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;

/** Handles POST /login with two required form parameters: userId and userName (no password). */
public class UserIdAuthenticationFilter extends AbstractAuthenticationProcessingFilter {
    public UserIdAuthenticationFilter(org.springframework.security.authentication.AuthenticationManager authenticationManager) {
        this(authenticationManager, new HttpSessionSecurityContextRepository());
    }

    public UserIdAuthenticationFilter(org.springframework.security.authentication.AuthenticationManager authenticationManager,
                                      SecurityContextRepository securityContextRepository) {
        super(new AntPathRequestMatcher("/login", "POST"), authenticationManager);
        setSecurityContextRepository(securityContextRepository);
        setAuthenticationSuccessHandler(new SimpleUrlAuthenticationSuccessHandler("/dashboard"));
        setAuthenticationFailureHandler(new SimpleUrlAuthenticationFailureHandler("/login?error"));
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response)
            throws AuthenticationException {
        String userId = request.getParameter("userId");
        String userName = request.getParameter("userName");
        if (userId == null || userId.isBlank() || userName == null || userName.isBlank()) {
            throw new AuthenticationServiceException("User ID and User Name are required");
        }
        return getAuthenticationManager().authenticate(
                UserIdAuthenticationToken.unauthenticated(userId.trim(), userName.trim()));
    }
}
