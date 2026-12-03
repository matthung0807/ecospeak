package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"spring.profiles.active=local-auth", "ecospeak.auth.enabled=true",
        "GOOGLE_CLIENT_ID=test-client", "GOOGLE_CLIENT_SECRET=test-secret", "openai.api-key=test"})
class OidcFlowTests {
    @Autowired
    WebApplicationContext context;

    @Autowired
    AppUserRepository users;

    @MockitoBean
    ClientRegistrationRepository registrations;

    @MockitoSpyBean
    AccountService accounts;

    private MockMvc mvc;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @BeforeEach
    void setup() {
        users.deleteAll();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void capacityRejectsNewSubjectButAllowsReturningUser() throws Exception {
        try (var provider = new Provider("valid")) {
            configure(provider);
            for (int i = 0; i < 10; i++) {
                accounts.register("capacity-" + i, "seed@example.test", null, null);
            }
            var rejected = initiate();
            provider.nonce = rejected.parameters().get("nonce");
            mvc.perform(get("/login/oauth2/code/google").session(rejected.session())
                            .param("state", rejected.parameters().get("state")).param("code", "valid"))
                    .andExpect(redirectedUrl("/index.html?authError=registration_full"));
            assertTrue(rejected.session().isInvalid());
            assertEquals(10, users.count());
            assertTrue(users.findByGoogleSubject(provider.subject).isEmpty());
            mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.authenticated").value(false));

            mvc.perform(get("/api/dialogs/history")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/dialogs/quota")).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/dialogs/generate").contentType("application/json").content("{}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/dialogs/history/invalid/audio"))
                    .andExpect(status().isUnauthorized());

            // Reuse the same provider identity as an already registered account.
            var existing = users.findByGoogleSubject("capacity-0").orElseThrow();
            existing.setGoogleSubject(provider.subject);
            users.saveAndFlush(existing);
            var returning = initiate();
            provider.nonce = returning.parameters().get("nonce");
            mvc.perform(get("/login/oauth2/code/google").session(returning.session())
                            .param("state", returning.parameters().get("state")).param("code", "valid"))
                    .andExpect(redirectedUrl("/index.html"));
            mvc.perform(get("/api/auth/me").session(returning.session()))
                    .andExpect(jsonPath("$.authenticated").value(true))
                    .andExpect(jsonPath("$.user.id").value(existing.getId()));
            assertEquals(10, users.count());
        }
    }

    @Test
    void validatedLoginRotatesSessionAndLocalLogoutRequiresCsrf() throws Exception {
        try (var provider = new Provider("valid")) {
            configure(provider);
            var start = initiate();
            String oldId = start.session().getId();
            provider.nonce = start.parameters().get("nonce");
            mvc.perform(get("/login/oauth2/code/google").session(start.session())
                            .param("state", start.parameters().get("state")).param("code", "valid"))
                    .andExpect(redirectedUrl("/index.html"));
            assertNotEquals(oldId, start.session().getId());
            var account = users.findByGoogleSubject(provider.subject).orElseThrow();
            for (int i = 0; i < 2; i++) {
                mvc.perform(get("/api/auth/me").session(start.session()))
                        .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                        .andExpect(jsonPath("$.authenticated").value(true))
                        .andExpect(jsonPath("$.user.id").value(account.getId()))
                        .andExpect(jsonPath("$.user.googleSubject").doesNotExist())
                        .andExpect(jsonPath("$.user.accessToken").doesNotExist());
            }
            mvc.perform(post("/api/auth/logout").session(start.session())).andExpect(status().isForbidden());
            mvc.perform(get("/api/auth/me").session(start.session()))
                    .andExpect(jsonPath("$.authenticated").value(true));
            var tokenResult = mvc.perform(get("/api/auth/csrf").session(start.session()))
                    .andExpect(header().string("Cache-Control", "no-store")).andReturn();
            var token = JSON.readTree(tokenResult.getResponse().getContentAsString());
            mvc.perform(post("/api/auth/logout").session(start.session())
                            .header(token.get("headerName").asText(), token.get("token").asText()))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
            assertTrue(start.session().isInvalid());
            mvc.perform(get("/api/auth/me").cookie(new jakarta.servlet.http.Cookie("JSESSIONID", oldId)))
                    .andExpect(jsonPath("$.authenticated").value(false));
            assertEquals(0, provider.unexpectedCalls);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"signature", "issuer", "audience", "expiry", "nonce", "state", "cancel", "exchange"})
    void invalidAuthenticationDoesNotWriteAccounts(String failure) throws Exception {
        try (var provider = new Provider(failure)) {
            configure(provider);
            long before = users.count();
            var start = initiate();
            provider.nonce = start.parameters().get("nonce");
            var callback = get("/login/oauth2/code/google").session(start.session())
                    .param("state", failure.equals("state") ? "forged" : start.parameters().get("state"));
            if (failure.equals("cancel")) {
                callback.param("error", "access_denied");
            } else {
                callback.param("code", "code");
            }
            mvc.perform(callback).andExpect(redirectedUrl("/index.html?authError=sign_in_failed"));
            assertEquals(before, users.count());
            assertTrue(start.session().isInvalid());
            mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.authenticated").value(false));
        }
    }

    @Test
    void databaseFailureCannotEstablishAuthenticatedSession() throws Exception {
        try (var provider = new Provider("database")) {
            configure(provider);
            var start = initiate();
            provider.nonce = start.parameters().get("nonce");
            long before = users.count();
            org.mockito.Mockito.doThrow(new org.springframework.dao.DataAccessResourceFailureException("test outage"))
                    .when(accounts).register(org.mockito.Mockito.eq(provider.subject),
                            org.mockito.Mockito.anyString(), org.mockito.Mockito.nullable(String.class),
                            org.mockito.Mockito.nullable(String.class));
            mvc.perform(get("/login/oauth2/code/google").session(start.session())
                            .param("state", start.parameters().get("state")).param("code", "code"))
                    .andExpect(redirectedUrl("/index.html?authError=sign_in_failed"));
            assertEquals(before, users.count());
            assertTrue(start.session().isInvalid());
            mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.authenticated").value(false));
        }
    }

    private void configure(Provider provider) {
        var registration = ClientRegistration.withRegistrationId("google")
                .clientId("test-client").clientSecret("test-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri(provider.base + "/authorize")
                .tokenUri(provider.base + "/token").jwkSetUri(provider.base + "/jwks")
                .issuerUri(provider.base).userInfoUri(provider.base + "/userinfo")
                .userNameAttributeName("sub").clientName("Test Google").build();
        when(registrations.findByRegistrationId("google")).thenReturn(registration);
    }

    private Start initiate() throws Exception {
        var result = mvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection()).andReturn();
        var parameters = query(URI.create(result.getResponse().getRedirectedUrl()).getRawQuery());
        assertEquals("http://localhost/login/oauth2/code/google", parameters.get("redirect_uri"));
        return new Start((MockHttpSession) result.getRequest().getSession(false), parameters);
    }

    private record Start(MockHttpSession session, Map<String, String> parameters) {
    }

    private static Map<String, String> query(String raw) {
        var result = new HashMap<String, String>();
        for (String pair : raw.split("&")) {
            String[] pieces = pair.split("=", 2);
            result.put(URLDecoder.decode(pieces[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(pieces[1], StandardCharsets.UTF_8));
        }
        return result;
    }

    private static class Provider implements AutoCloseable {
        private final HttpServer server;
        private final RSAKey key;
        private final String mode;
        private final String subject = UUID.randomUUID().toString();
        private final String base;
        private String nonce;
        private int unexpectedCalls;

        Provider(String mode) throws Exception {
            this.mode = mode;
            key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            base = "http://localhost:" + server.getAddress().getPort();
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                int status = 200;
                Object body;
                try {
                    if (path.equals("/jwks")) {
                        body = new JWKSet(key.toPublicJWK()).toJSONObject();
                    } else if (path.equals("/token")) {
                        if (mode.equals("exchange")) {
                            status = 400;
                            body = Map.of("error", "invalid_grant");
                        } else {
                            body = Map.of("access_token", "test-only-token", "token_type", "Bearer",
                                    "expires_in", 300, "scope", "openid email profile", "id_token", token());
                        }
                    } else if (path.equals("/userinfo")) {
                        body = mode.equals("missingEmail") ? Map.of("sub", subject)
                                : Map.of("sub", subject, "email", "test@example.test", "name", "Test User");
                    } else {
                        unexpectedCalls++;
                        status = 404;
                        body = Map.of("error", "unexpected");
                    }
                    byte[] bytes = JSON.writeValueAsBytes(body);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch (Exception error) {
                    exchange.sendResponseHeaders(500, -1);
                } finally {
                    exchange.close();
                }
            });
            server.start();
        }

        private String token() throws Exception {
            var now = Instant.now();
            var claims = new JWTClaimsSet.Builder().subject(subject)
                    .issuer(mode.equals("issuer") ? "https://wrong.example.test" : base)
                    .audience(mode.equals("audience") ? "wrong-client" : "test-client")
                    .issueTime(Date.from(now.minusSeconds(600)))
                    .expirationTime(Date.from(mode.equals("expiry") ? now.minusSeconds(300) : now.plusSeconds(300)))
                    .claim("nonce", mode.equals("nonce") ? "wrong-nonce" : nonce);
            if (!mode.equals("missingEmail")) {
                claims.claim("email", "test@example.test").claim("name", "Test User");
            }
            var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(JOSEObjectType.JWT).keyID(key.getKeyID()).build(), claims.build());
            var signingKey = mode.equals("signature") ? new RSAKeyGenerator(2048).generate() : key;
            jwt.sign(new RSASSASigner(signingKey));
            return jwt.serialize();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
