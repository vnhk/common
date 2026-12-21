package com.bervan.common.service;

public interface AIService {
    String askAI(String input, String apiKey);
    String askAIWithImage(String prompt, String base64Image, String mimeType, String apiKey);
}
