package com.example.College_Management.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

/**
 * Handles POST /login with email and password credentials.
 */
public class UserIdAuthenticationFilter extends AbstractAuthenticationProcessingFilter {

    public UserIdAuthenticationFilter(org.springframework.security.authentication.AuthenticationManager authenticationManager) {
        this(authenticationManager, new HttpSessionSecurityContextRepository());
    }

    public UserIdAuthenticationFilter(org.springframework.security.authentication.AuthenticationManager authenticationManager,
                                      SecurityContextRepository securityContextRepository) {
        super(new AntPathRequestMatcher("/login", "POST"), authenticationManager);
        setSecurityContextRepository(securityContextRepository);
        setAuthenticationSuccessHandler(new SimpleUrlAuthenticationSuccessHandler("/dashboard"));
        setAuthenticationFailureHandler((request, response, exception) -> {
            if (exception instanceof DisabledException) {
                response.sendRedirect(request.getContextPath() + "/login?inactive");
            } else {
                response.sendRedirect(request.getContextPath() + "/login?error");
            }
        });
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response)
            throws AuthenticationException {
        String email = firstNonBlank(request.getParameter("email"), request.getParameter("username"));
        String password = request.getParameter("password");

        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new AuthenticationServiceException("Email and password are required");
        }

        return getAuthenticationManager().authenticate(
                UserIdAuthenticationToken.unauthenticated(email.trim(), password));
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) return primary;
        if (fallback != null && !fallback.isBlank()) return fallback;
        return null;
    }
}
