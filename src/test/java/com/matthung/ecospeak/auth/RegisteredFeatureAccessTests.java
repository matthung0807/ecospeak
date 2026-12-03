package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.matthung.ecospeak.audio.AudioService;
import com.matthung.ecospeak.audio.SpeechProvider;
import com.matthung.ecospeak.dto.DialogueLine;
import com.matthung.ecospeak.dto.DialogueResponse;
import com.matthung.ecospeak.history.HistoryService;
import com.matthung.ecospeak.quota.QuotaService;
import com.matthung.ecospeak.service.DialogueService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"ecospeak.auth.enabled=true", "GOOGLE_CLIENT_ID=test-client",
        "GOOGLE_CLIENT_SECRET=test-secret", "ecospeak.audio.directory=target/registered-access-audio"})
class RegisteredFeatureAccessTests {
    @Autowired
    WebApplicationContext context;
    @Autowired
    AccountService accounts;
    @Autowired
    AppUserRepository users;
    @Autowired
    HistoryService history;
    @Autowired
    QuotaService quota;
    @Autowired
    AudioService audio;
    @Autowired
    JdbcTemplate jdbc;
    @MockitoBean
    DialogueService provider;
    @MockitoBean
    SpeechProvider speech;
    @MockitoSpyBean
    CurrentAccount currentAccount;
    MockMvc mvc;
    String a;
    String b;

    @BeforeEach
    void setup() throws Exception {
        jdbc.update("DELETE FROM dialogue_generation_request");
        jdbc.update("DELETE FROM dialogue_history");
        users.deleteAll();
        a = accounts.register("subject-a", "a@example.test", "A", null).getId();
        b = accounts.register("subject-b", "b@example.test", "B", null).getId();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(provider.generate(anyString())).thenReturn(dialogue());
        when(speech.synthesize(anyString(), anyString(), any(), anyInt())).thenReturn(new byte[] {1, 2});
    }

    private DialogueResponse dialogue() {
        var response = new DialogueResponse();
        response.setTopic("Coffee");
        response.setTargetPhrase("Could I get");
        var line = new DialogueLine();
        line.setSpeaker("A");
        line.setText("Could I get coffee?");
        response.setDialogue(List.of(line));
        return response;
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String subject) {
        return request.with(oidcLogin().idToken(token -> token.subject(subject)));
    }

    private MockHttpServletRequestBuilder generate(String subject, String key) {
        return as(post("/api/dialogs/generate"), subject).with(csrf())
                .contentType("application/json").header("Idempotency-Key", key)
                .content("{\"scenario\":\"Coffee\"}");
    }

    @Test
    void anonymousAndUnregisteredPrincipalsCannotUseAnyLearningEndpoint() throws Exception {
        String id = UUID.randomUUID().toString();
        for (var request : List.of(get("/api/dialogs/quota"), get("/api/dialogs/history"),
                get("/api/dialogs/history/" + id), post("/api/dialogs/generate")
                        .contentType("application/json").content("{}"),
                post("/api/dialogs/history/" + id + "/audio"),
                get("/api/dialogs/history/" + id + "/audio/status"),
                get("/api/dialogs/history/" + id + "/audio"))) {
            mvc.perform(request).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("authentication_required"))
                    .andExpect(header().string("Cache-Control", "no-store"));
        }
        mvc.perform(as(get("/api/dialogs/quota"), "unregistered"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isOk());
        mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk());
        verifyNoInteractions(provider, speech);
        assertEquals(2, users.count());
    }

    @Test
    void authenticatedMutationsRequireCsrf() throws Exception {
        mvc.perform(as(post("/api/dialogs/generate"), "subject-a")
                        .contentType("application/json").content("{\"scenario\":\"Coffee\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(as(post("/api/dialogs/history/" + UUID.randomUUID() + "/audio"), "subject-a"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(provider, speech);
        mvc.perform(generate("subject-a", "valid")).andExpect(status().isOk());
    }

    @Test
    void independentQuotasKeysAndHistoryWithRealFilters() throws Exception {
        String original = mvc.perform(generate("subject-a", "shared"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id = JsonMapper.builder().build().readTree(original).get("historyId").asText();
        mvc.perform(generate("subject-a", "second")).andExpect(status().isOk());
        mvc.perform(generate("subject-a", "third")).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.quota.daily.used").value(2));
        mvc.perform(generate("subject-a", "shared")).andExpect(status().isOk())
                .andExpect(jsonPath("$.historyId").value(id));
        mvc.perform(generate("subject-b", "shared")).andExpect(status().isOk())
                .andExpect(jsonPath("$.historyId").value(org.hamcrest.Matchers.not(id)));
        mvc.perform(as(get("/api/dialogs/quota").param("userId", a).header("X-User-ID", a), "subject-b"))
                .andExpect(header().string("X-EcoSpeak-Account", b))
                .andExpect(jsonPath("$.daily.used").value(1));
        mvc.perform(as(get("/api/dialogs/history"), "subject-b"))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(as(get("/api/dialogs/history/" + id), "subject-b"))
                .andExpect(status().isNotFound());
        for (var request : List.of(post("/api/dialogs/history/" + id + "/audio").with(csrf()),
                get("/api/dialogs/history/" + id + "/audio/status"),
                get("/api/dialogs/history/" + id + "/audio"))) {
            mvc.perform(as(request, "subject-b")).andExpect(status().isNotFound());
        }
        verifyNoInteractions(speech);
        assertEquals(2, quota.snapshot(a).daily().used());
        assertEquals(1, quota.snapshot(b).daily().used());
    }

    @Test
    void ownershipIsCheckedBeforePendingAndReadyAudioAndAfterLogout() throws Exception {
        UUID id = history.save(a, "Coffee", dialogue(), Instant.now());
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(speech.synthesize(anyString(), anyString(), any(), anyInt())).thenAnswer(call -> {
            entered.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return new byte[] {1, 2};
        });
        try {
            mvc.perform(as(post("/api/dialogs/history/" + id + "/audio"), "subject-a").with(csrf()))
                    .andExpect(status().isAccepted());
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            mvc.perform(as(get("/api/dialogs/history/" + id + "/audio/status"), "subject-b"))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/dialogs/history/" + id + "/audio/status"))
                    .andExpect(status().isUnauthorized());
        } finally {
            release.countDown();
        }
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!"ready".equals(audio.status(a, id).status()) && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        assertEquals("ready", audio.status(a, id).status());
        quota.admit(a, null, "first");
        quota.admit(a, null, "second");
        mvc.perform(as(get("/api/dialogs/history/" + id + "/audio"), "subject-a"))
                .andExpect(status().isOk());
        mvc.perform(as(get("/api/dialogs/history/" + id + "/audio"), "subject-b"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/dialogs/history/" + id + "/audio"))
                .andExpect(status().isUnauthorized());
        assertEquals(2, quota.snapshot(a).daily().reserved());
    }

    @Test
    void identityStorageFailureFailsClosed() throws Exception {
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"))
                .when(currentAccount).resolve(any());
        mvc.perform(as(get("/api/dialogs/history"), "subject-a"))
                .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(provider, speech);
    }

    @Test
    void retentionIsPerOwnerAndLegacyRowsStayHidden() throws Exception {
        UUID own = history.save(b, "Coffee", dialogue(), Instant.now());
        for (int i = 0; i < 12; i++) {
            history.save(a, "Coffee", dialogue(), Instant.now());
        }
        assertEquals(10, history.list(a).size());
        assertEquals(List.of(own), history.list(b).stream().map(item -> item.id()).toList());
        jdbc.update("UPDATE dialogue_history SET owner_user_id=NULL WHERE id=?", own.toString());
        mvc.perform(as(get("/api/dialogs/history"), "subject-b"))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(as(get("/api/dialogs/history/" + own), "subject-b"))
                .andExpect(status().isNotFound());
        clearInvocations(speech);
        mvc.perform(as(post("/api/dialogs/history/" + own + "/audio"), "subject-b").with(csrf()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(speech);
    }
    @Test
    void logoutInvalidatesTheSessionAndCannotResetAccountUsage() throws Exception {
        var session = new org.springframework.mock.web.MockHttpSession();
        var identity = new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")),
                new org.springframework.security.oauth2.core.oidc.OidcIdToken("test", Instant.now(),
                        Instant.now().plusSeconds(3600), java.util.Map.of("sub", "subject-a")));
        var authentication = new org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken(
                identity, identity.getAuthorities(), "google");
        session.setAttribute("SPRING_SECURITY_CONTEXT",
                new org.springframework.security.core.context.SecurityContextImpl(authentication));
        mvc.perform(post("/api/dialogs/generate").session(session).with(csrf())
                        .contentType("application/json").content("{\"scenario\":\"Coffee\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/dialogs/history")).andExpect(status().isUnauthorized());
        mvc.perform(as(get("/api/dialogs/quota"), "subject-a"))
                .andExpect(jsonPath("$.daily.used").value(1));
        mvc.perform(as(get("/api/dialogs/quota"), "subject-b"))
                .andExpect(jsonPath("$.daily.used").value(0));
    }

}
