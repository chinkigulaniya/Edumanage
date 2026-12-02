package com.example.College_Management.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;

/** Authentication token whose principal is a User ID, verified alongside User Name without password. */
public class UserIdAuthenticationToken extends AbstractAuthenticationToken {
    private final String userId;
    private final String userName;

    private UserIdAuthenticationToken(String userId, String userName, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.userId = userId;
        this.userName = userName;
        setAuthenticated(authorities != null);
    }

    public static UserIdAuthenticationToken unauthenticated(String userId, String userName) {
        return new UserIdAuthenticationToken(userId, userName, null);
    }

    public static UserIdAuthenticationToken unauthenticated(String userId) {
        return new UserIdAuthenticationToken(userId, null, null);
    }

    public static UserIdAuthenticationToken authenticated(String userId,
                                                          Collection<? extends GrantedAuthority> authorities) {
        return new UserIdAuthenticationToken(userId, null, authorities);
    }

    public String getUserId() { return userId; }
    public String getUserName() { return userName; }

    @Override public Object getCredentials() { return null; }
    @Override public Object getPrincipal() { return userId; }
}
