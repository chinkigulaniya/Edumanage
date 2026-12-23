package com.example.College_Management.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;

/**
 * Authentication token carrying an email + password prior to authentication,
 * and the authenticated institutional user ID (e.g. ADM001, TEAC001, STU001) after login.
 */
public class UserIdAuthenticationToken extends AbstractAuthenticationToken {

    private final String principalValue;
    private String password;

    private UserIdAuthenticationToken(String principalValue,
                                      String password,
                                      Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.principalValue = principalValue;
        this.password = password;
        setAuthenticated(authorities != null);
    }

    public static UserIdAuthenticationToken unauthenticated(String email, String password) {
        return new UserIdAuthenticationToken(email, password, null);
    }

    public static UserIdAuthenticationToken unauthenticated(String email) {
        return new UserIdAuthenticationToken(email, null, null);
    }

    public static UserIdAuthenticationToken authenticated(String userId,
                                                          Collection<? extends GrantedAuthority> authorities) {
        return new UserIdAuthenticationToken(userId, null, authorities);
    }

    public String getEmail() {
        return principalValue;
    }

    public String getUserId() {
        return principalValue;
    }

    public String getPassword() {
        return password;
    }

    @Override
    public Object getCredentials() {
        return password;
    }

    @Override
    public Object getPrincipal() {
        return principalValue;
    }

    @Override
    public void eraseCredentials() {
        super.eraseCredentials();
        this.password = null;
    }
}
