package com.matthung.ecospeak.auth;

import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {
    private final Environment environment;
    private final AppUserRepository users;

    public AuthController(Environment environment, AppUserRepository users) {
        this.environment = environment;
        this.users = users;
    }

    @GetMapping("/api/auth/me")
    public ResponseEntity<AccountState> me(Authentication authentication) {
        boolean enabled = environment.getProperty("ecospeak.auth.enabled", Boolean.class, false);
        UserProfile profile = null;
        if (enabled && authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof OidcUser identity) {
            profile = users.findByGoogleSubject(identity.getSubject()).map(user -> new UserProfile(
                    user.getId(), user.getEmail(), user.getDisplayName(), user.getProfilePictureUrl()))
                    .orElse(null);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new AccountState(enabled, profile != null, profile));
    }

    @GetMapping("/api/auth/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("headerName", token.getHeaderName(), "token", token.getToken()));
    }

    public record AccountState(boolean enabled, boolean authenticated, UserProfile user) {
    }

    public record UserProfile(String id, String email, String displayName, String pictureUrl) {
    }
}
