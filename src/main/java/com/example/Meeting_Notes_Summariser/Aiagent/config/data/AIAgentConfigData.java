package com.example.Meeting_Notes_Summariser.Aiagent.config.data;


import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.agent")
public class AIAgentConfigData {

    private String uploadDir;
    private DiagramToolProperties diagramTool;

    private static class DiagramToolProperties{
        private double temperature;
    }
}

