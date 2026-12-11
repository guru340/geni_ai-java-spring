package com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram;

import com.example.Meeting_Notes_Summariser.Aiagent.config.data.AIAgentConfigData;
import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;



@Slf4j
@Component
public class DiagramTools {

    private final ChatClient chatClient;
    private final FileStorageService fileStorageService;
    private final AIAgentConfigData.DiagramToolProperties diagramToolProperties;

    public DiagramTools(ChatClient chatClient, FileStorageService fileSFtorageService,AIAgentConfigData aiAgentConfigData) {
        this.chatClient = chatClient;
        this.fileStorageService = fileStorageService;
        this.diagramToolProperties= aiAgentConfigData.getDiagramTool();
    }
}
