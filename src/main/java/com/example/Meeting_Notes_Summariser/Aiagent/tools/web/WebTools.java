package com.example.Meeting_Notes_Summariser.Aiagent.tools.web;

import com.example.Meeting_Notes_Summariser.Aiagent.config.data.AIAgentConfigData;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.web.records.WebArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

@Slf4j
@Component
public class WebTools {

    private final WebClient webClient;
    private final TavilyTokenProvider tavilyTokenProvider;
    private final AIAgentConfigData.WebToolProperties webToolProperties;

    public WebTools(WebClient.Builder builder, TavilyTokenProvider tavilyTokenProvider, AIAgentConfigData aiconfigdata) {
        this.webClient = builder.baseUrl(aiconfigdata.getWebTool().getTavilySearch().getEndpointBaseUrl()).build();
        this.tavilyTokenProvider = tavilyTokenProvider;
        this.webToolProperties = aiconfigdata.getWebTool();
    }

    @Tool(name = "web_search", description = "Fetch OWSAP/NIST/CWE guidance (allowlisted domains only). Returns title/url/snippet")
    public Map<String ,Object> search(WebArgs webArgs){

    }
}
