package com.bervan.logging.api;

import com.bervan.logging.LogMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/** Authenticated browser diagnostics use the existing backend log queue. */
@RestController
@RequestMapping("/api/client-logs")
public class ClientLogController {
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    @Value("${spring.application.name:my-tools}")
    private String applicationName = "my-tools";
    private final Map<String, Integer> counts = new HashMap<>();
    private long windowStart = System.currentTimeMillis();

    public ClientLogController(RabbitTemplate rabbit, ObjectMapper mapper) {
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    @PostMapping
    public ResponseEntity<Void> receive(@Valid @RequestBody ClientLogBatch batch, Principal principal)
            throws JsonProcessingException {
        if (principal == null) return ResponseEntity.status(401).build();
        if (!allow(principal.getName(), batch.getEntries().size())) return ResponseEntity.status(429).build();
        for (ClientLogEntry entry : batch.getEntries()) {
            LocalDateTime now = LocalDateTime.now();
            String route = clean(entry.getRoute()).split("[?#]", 2)[0];
            String message = clean(entry.getMessage());
            Map<String, Object> fields = new HashMap<>();
            fields.put("date", now.format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss:SSS")));
            fields.put("level", entry.getLevel());
            fields.put("msg", message);
            fields.put("moduleName", "frontend");
            fields.put("class", clean(entry.getSource()));
            fields.put("route", route);
            fields.put("userAgent", clean(entry.getUserAgent()));
            fields.put("deviceId", clean(entry.getDeviceId()));
            fields.put("occurredAt", clean(entry.getOccurredAt()));
            String json = mapper.writeValueAsString(fields);
            rabbit.convertAndSend("LOGS_DIRECT_EXCHANGE", "LOGS_ROUTING_KEY",
                    new LogMessage(applicationName, entry.getLevel(), message, now, "browser", clean(entry.getSource()),
                            "report", "frontend", clean(entry.getDeviceId()), route, null, json));
        }
        return ResponseEntity.accepted().build();
    }

    private synchronized boolean allow(String user, int size) {
        long now = System.currentTimeMillis();
        if (now - windowStart >= 60_000) {
            counts.clear();
            windowStart = now;
        }
        if (counts.size() >= 1024 && !counts.containsKey(user)) return false;
        int total = counts.getOrDefault(user, 0) + size;
        if (total > 60) return false;
        counts.put(user, total);
        return true;
    }

    private String clean(String value) {
        if (value == null) return "";
        return value.replaceAll("(?i)Bearer\\s+[^\\s\"]+", "Bearer [redacted]")
                .replaceAll("(?i)(token|authorization|password|secret)([=:\\s]+)[^\\s&,\"]+", "$1$2[redacted]");
    }
}
