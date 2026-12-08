package com.bervan.logging.api;

import com.bervan.logging.LogMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ClientLogControllerTest {
    private RabbitTemplate rabbit;
    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setup() {
        rabbit = mock(RabbitTemplate.class);
        mvc = MockMvcBuilders.standaloneSetup(new ClientLogController(rabbit, mapper)).build();
    }

    private ClientLogEntry entry() {
        return new ClientLogEntry("ERROR", "Failed token=secret-value Authorization: Bearer secret-jwt", "audio.play", "/music?token=hidden",
                "TV browser", "tv-123", "2026-11-22T10:00:00Z");
    }

    @Test
    void publishesSanitizedBrowserErrorsToExistingQueue() throws Exception {
        mvc.perform(post("/api/client-logs").principal(() -> "user").contentType("application/json")
                .content(mapper.writeValueAsBytes(new ClientLogBatch(Collections.singletonList(entry())))))
                .andExpect(status().isAccepted());
        ArgumentCaptor<LogMessage> message = ArgumentCaptor.forClass(LogMessage.class);
        verify(rabbit).convertAndSend(eq("LOGS_DIRECT_EXCHANGE"), eq("LOGS_ROUTING_KEY"), message.capture());
        assertEquals("frontend", message.getValue().getModuleName());
        assertEquals("/music", message.getValue().getRoute());
        assertFalse(message.getValue().getJson().contains("secret-value"));
        assertFalse(message.getValue().getJson().contains("secret-jwt"));
        assertEquals("tv-123", message.getValue().getProcessName());
    }

    @Test
    void publishesBrowserDebugEntriesToExistingQueue() throws Exception {
        ClientLogEntry debugEntry = new ClientLogEntry("DEBUG", "Page opened: /files", "navigation.page-opened",
                "/files", "Browser", "browser-123", "2026-12-08T10:00:00Z");

        mvc.perform(post("/api/client-logs").principal(() -> "user").contentType("application/json")
                        .content(mapper.writeValueAsBytes(new ClientLogBatch(Collections.singletonList(debugEntry)))))
                .andExpect(status().isAccepted());

        ArgumentCaptor<LogMessage> message = ArgumentCaptor.forClass(LogMessage.class);
        verify(rabbit).convertAndSend(eq("LOGS_DIRECT_EXCHANGE"), eq("LOGS_ROUTING_KEY"), message.capture());
        assertEquals("DEBUG", message.getValue().getLogLevel());
        assertEquals("frontend", message.getValue().getModuleName());
        assertEquals("/files", message.getValue().getRoute());
    }

    @Test
    void rejectsUnauthenticatedSubmission() throws Exception {
        mvc.perform(post("/api/client-logs").contentType("application/json")
                .content(mapper.writeValueAsBytes(new ClientLogBatch(Collections.singletonList(entry())))))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(rabbit);
    }

    @Test
    void capsBatchSizeAndRate() throws Exception {
        mvc.perform(post("/api/client-logs").principal(() -> "user").contentType("application/json")
                .content(mapper.writeValueAsBytes(new ClientLogBatch(Collections.nCopies(11, entry())))))
                .andExpect(status().isBadRequest());
        byte[] batch = mapper.writeValueAsBytes(new ClientLogBatch(Collections.nCopies(10, entry())));
        for (int i = 0; i < 6; i++) {
            mvc.perform(post("/api/client-logs").principal(() -> "user").contentType("application/json").content(batch))
                    .andExpect(status().isAccepted());
        }
        mvc.perform(post("/api/client-logs").principal(() -> "user").contentType("application/json").content(batch))
                .andExpect(status().isTooManyRequests());
    }
}
