package com.example.Meeting_Notes_Summariser.Aiagent.config.data;


import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.agent")
public class AIAgentConfigData {

    private String uploadDir;
    public  DiagramToolProperties diagramTool;
    public PostureTool postureTool;
    public WebToolProperties webTool;
    public RagToolProperties ragTool;


    @Data
    public static class DiagramToolProperties{
        private double temperature;
    }

    @Data
    public static class PostureTool{
        private String url;
       private String env;
    }

    @Data
    public static class WebToolProperties{
        private Integer topK;
        private TavilySearch tavilySearch;
        private Owasp owasp;
    }

    @Data
    public static class RagToolProperties{
        private Double similarityThreshold;
        private Integer minTopK;
        private Integer maxTopK;
        private Integer defaultTopK;
    }

    @Data
    public static class TavilySearch {

        private String endpointBaseUrl;
        private String searchPath;
        private String apiKey;
        private String searchDepth;

    }

    @Data
    public static class Owasp {

        private String cheatSheetProtocol;
        private String cheatSheetUrl;
        private String asvsUrl;
    }
}

