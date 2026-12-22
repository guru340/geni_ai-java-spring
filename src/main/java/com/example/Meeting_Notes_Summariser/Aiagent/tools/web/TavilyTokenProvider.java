package com.example.Meeting_Notes_Summariser.Aiagent.tools.web;

import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;


@Component
public class TavilyTokenProvider {

    private final String apiKey;

    public TavilyTokenProvider(
            @Value("${app.agent.web-tool.tavily-search.api-key}")
            String apiKey) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Tavily API key is missing"
            );
        }

        this.apiKey = apiKey.trim();
    }

    public String getAccessTokenValue() {
        return apiKey;
    }
}