package com.bervan.common.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OpenAIServiceTest {
    private final OpenAIService service = new OpenAIService("Test instructions");

    @Test
    void onlyExplicitWebSearchesRaiseTheToolBudget() {
        var standard = service.requestBody("query", new OpenAIService.WebSearch("first", Map.of()));
        var extended = service.requestBody("query", new OpenAIService.WebSearch("second", Map.of(), 5));
        assertEquals(1, standard.get("max_tool_calls"));
        assertEquals(5, extended.get("max_tool_calls"));
        assertEquals(standard.get("tools"), extended.get("tools"));
        assertEquals("required", extended.get("tool_choice"));
        assertThrows(IllegalArgumentException.class, () -> new OpenAIService.WebSearch("none", Map.of(), 0));
    }

    @Test
    void ordinaryRequestsHaveNoSearchToolsOrBudget() {
        var body = service.requestBody("query", null);
        assertFalse(body.containsKey("tools"));
        assertFalse(body.containsKey("max_tool_calls"));
        assertFalse(body.containsKey("tool_choice"));
    }
}
