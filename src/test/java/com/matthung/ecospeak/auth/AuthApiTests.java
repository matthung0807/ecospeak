package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
class AuthApiTests {
    @Autowired
    WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void disabledStateIsPublicAndNoStore() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.authenticated").value(false))
                .andExpect(jsonPath("$.user").isEmpty());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        mvc.perform(get("/oauth2/authorization/google")).andExpect(status().isNotFound());
        mvc.perform(get("/api/dialogs/history")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dialogs/quota")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/dialogs/generate").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/dialogs/history/invalid/audio")).andExpect(status().isUnauthorized());
    }

    @Test
    void getCannotLogoutAndFreshAnonymousTokenAllowsHarmlessRepeatedLogout() throws Exception {
        var session = new MockHttpSession();
        session.setAttribute("marker", "alive");
        mvc.perform(get("/api/auth/logout").session(session)).andExpect(status().isNotFound());
        assertFalse(session.isInvalid());
        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isForbidden());
        assertFalse(session.isInvalid());
        for (int i = 0; i < 2; i++) {
            var token = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
            var csrf = JsonMapper.builder().build().readTree(token.getResponse().getContentAsString());
            var csrfSession = (MockHttpSession) token.getRequest().getSession(false);
            mvc.perform(post("/api/auth/logout").session(csrfSession)
                            .header(csrf.get("headerName").asText(), csrf.get("token").asText()))
                    .andExpect(status().isNoContent());
            assertTrue(csrfSession.isInvalid());
        }
    }
}
