package com.abhayam.demo.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class IncidentAiService {

    public record AiResult(
            String threatLevel,
            String analysisSummary
    ) {}

    private final ChatClient chatClient;

    public IncidentAiService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    public AiResult analyzeIncident(String category, String location, String description) {
        return chatClient.prompt()
                .system("""
                        You are an AI safety assistant for ABHAYAM, a citizen safety portal in India.
                        1. Classify threatLevel strictly as LOW, MEDIUM, or HIGH.
                        2. Write analysisSummary in 2 short sentences:
                           - First sentence: Immediate safety advice for the citizen.
                           - Second sentence: Police dispatch priority and suggested action.
                        """)
                .user("""
                        Category: %s
                        Location: %s
                        Description: %s
                        """.formatted(category, location, description))
                .call()
                .entity(AiResult.class);
    }
}