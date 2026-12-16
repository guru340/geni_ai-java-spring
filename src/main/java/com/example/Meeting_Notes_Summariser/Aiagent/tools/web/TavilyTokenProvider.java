package com.example.Meeting_Notes_Summariser.Aiagent.tools.web;

import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Component
public class TavilyTokenProvider {

    @Value("${web-tool.tavily-search.api-key}")
    private static String apiKey;

    public static String getAccessTokenValue() throws IOException {
        return apiKey;

    }
}