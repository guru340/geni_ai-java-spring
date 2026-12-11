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

    @Data
    public static class DiagramToolProperties{
        private double temperature;
    }

    @Data
    public static class PostureTool{
        private String url;
       private String env;
    }
}

