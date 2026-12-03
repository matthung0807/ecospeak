package com.matthung.ecospeak.auth;

import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/** Resolves a validated session to an existing durable account, never registering on reads. */
@Component
public class CurrentAccount {
    public static final String REQUEST_ATTRIBUTE = "ecospeak.currentAccountId";
    private final AppUserRepository users;
    private final Environment environment;

    public CurrentAccount(AppUserRepository users, Environment environment) {
        this.users = users;
        this.environment = environment;
    }

    public String resolve(Authentication authentication) {
        if (!environment.getProperty("ecospeak.auth.enabled", Boolean.class, false)
                || authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof OidcUser identity)) {
            return null;
        }
        return users.findByGoogleSubject(identity.getSubject()).map(AppUser::getId).orElse(null);
    }
}
