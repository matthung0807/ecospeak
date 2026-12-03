package com.matthung.ecospeak;

import com.matthung.ecospeak.auth.AccountService;
import com.matthung.ecospeak.audio.SpeechProvider;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/** Only explicitly imported by the test launcher; never packaged in the application. */
@TestConfiguration(proxyBeanMethods = false)
public class BrowserAuthFixtures {
    @Bean
    ServletRegistrationBean<HttpServlet> browserIdentityFixture(AccountService accounts) {
        var servlet = new HttpServlet() {
            @Override
            protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
                if (!"/login".equals(request.getPathInfo())) {
                    response.sendError(404);
                    return;
                }
                accounts.register("browser-test-subject", "browser@example.test", "Browser Test User", null);
                var now = Instant.now();
                var token = new OidcIdToken("test-fixture-only", now, now.plusSeconds(300),
                        Map.of("sub", "browser-test-subject", "email", "browser@example.test",
                                "name", "Browser Test User"));
                var principal = new DefaultOidcUser(java.util.List.of(), token);
                var authentication = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google");
                var security = SecurityContextHolder.createEmptyContext();
                security.setAuthentication(authentication);
                request.getSession(true);
                request.changeSessionId();
                request.getSession().setAttribute(
                        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, security);
                response.setStatus(204);
            }
        };
        return new ServletRegistrationBean<>(servlet, "/__test/*");
    }

    @Bean
    SpeechProvider openAiSpeechProvider() {
        return (text, voice, timeout, maxBytes) -> {
            // Short deterministic PCM tone exercises actual WAV assembly/playback.
            byte[] pcm = new byte[12000];
            for (int sample = 0; sample < pcm.length / 2; sample++) {
                short value = (short) (Math.sin(sample * 2 * Math.PI * 440 / 24000) * 1500);
                pcm[sample * 2] = (byte) value;
                pcm[sample * 2 + 1] = (byte) (value >> 8);
            }
            return pcm;
        };
    }
}
