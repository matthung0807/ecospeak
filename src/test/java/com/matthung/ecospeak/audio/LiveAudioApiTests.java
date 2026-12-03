package com.matthung.ecospeak.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.matthung.ecospeak.auth.AccountService;
import com.matthung.ecospeak.dto.DialogueResponse;
import com.matthung.ecospeak.service.DialogueService;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/** Explicit paid API smoke test. Inspects bytes only; never plays or evaluates audio. */
@EnabledIfEnvironmentVariable(named = "ECOSPEAK_LIVE_AUDIO", matches = "true")
@SpringBootTest(properties = {"ecospeak.audio.directory=target/live-audio-check",
        "ecospeak.auth.enabled=true", "GOOGLE_CLIENT_ID=test", "GOOGLE_CLIENT_SECRET=test"})
@DirtiesContext
class LiveAudioApiTests {
    @Autowired
    WebApplicationContext context;
    @Autowired
    AccountService accounts;
    @Autowired
    JsonMapper mapper;
    @MockitoBean
    DialogueService dialogue;

    @Test
    void prepareInspectAndRetrieveRealProviderAudioWithoutPlayback() throws Exception {
        assertNotNull(System.getenv("OPENAI_API_KEY"), "OPENAI_API_KEY is required");
        accounts.register("live-audio-subject", "audio@example.test", "Audio", null);
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var identity = oidcLogin().idToken(token -> token.subject("live-audio-subject"));
        var response = new DialogueResponse();
        response.setTopic("Audio API verification");
        response.setTargetPhrase("Sounds good");
        response.setDialogue(List.of(SpeechTests.line("A", "Shall we get a coffee?"),
                SpeechTests.line("B", "Sounds good. Let's go.")));
        when(dialogue.generate(anyString())).thenReturn(response);
        var generated = mvc.perform(post("/api/dialogs/generate").with(identity).with(csrf())
                        .contentType("application/json").content("{\"scenario\":\"Audio API check\"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        String id = mapper.readTree(generated.getContentAsString()).path("historyId").asText();
        String base = "/api/dialogs/history/" + id + "/audio";
        mvc.perform(post(base).with(identity).with(csrf())).andExpect(status().isAccepted());
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(130);
        boolean ready = false;
        while (System.nanoTime() < end) {
            var state = mvc.perform(get(base + "/status").with(identity))
                    .andExpect(status().isOk()).andReturn().getResponse();
            String value = mapper.readTree(state.getContentAsString()).path("status").asText();
            org.junit.jupiter.api.Assertions.assertNotEquals("failed", value);
            if ("ready".equals(value)) {
                ready = true;
                break;
            }
            Thread.sleep(500);
        }
        assertTrue(ready, "Live audio did not become ready");
        byte[] bytes = mvc.perform(get(base).with(identity)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(bytes.length > 44);
        var header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("RIFF", new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals(bytes.length - 8, header.getInt(4));
        assertEquals(bytes.length - 44, header.getInt(40));
        assertEquals(24000, header.getInt(24));
    }
}
