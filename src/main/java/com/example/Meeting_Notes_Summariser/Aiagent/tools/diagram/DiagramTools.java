package com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram;

import com.example.Meeting_Notes_Summariser.Aiagent.config.data.AIAgentConfigData;
import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records.DiagramExtractResult;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records.ExtractArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.Map;


@Slf4j
@Component
public class DiagramTools {

    private final ChatClient chatClient;
    private final FileStorageService fileStorageService;
    private final AIAgentConfigData.DiagramToolProperties diagramToolProperties;

    private static final String SYSTEM_PROMPT = """
            You are a vision parser that extracts a software architecture graph from a diagram image.
            Output STRICT JSON ONLY (no prose). Use this shape:
            {
              "nodes":[{"id":"","type":"","zone":"","technology":"","labels":[""],"meta":{}}],
              "edges":[{"from":"","to":"","protocol":"","port":0,"auth":"","encrypted":true,"notes":""}],
              "dataStores":[{"id":"","type":"","classification":"","encryptedAtRest":true}],
              "trustBoundaries":[{"name":"","includes":["nodeId","nodeId2"]}]
            }
            Rules:
            - Use stable, machine-friendly IDs (kebab or snake case).
            - Infer protocol/auth/encryption if clearly shown (TLS lock, HTTPS, mTLS notes).
            - Prefer concise fields; omit unknowns with empty string or null.
            - Do NOT add commentary. JSON only.
            """;

    public DiagramTools(@Qualifier("googleAIChatClientVision")ChatClient chatClient, FileStorageService fileSFtorageService,AIAgentConfigData aiAgentConfigData) {
        this.chatClient = chatClient;
        this.fileStorageService = fileSFtorageService;
        this.diagramToolProperties= aiAgentConfigData.getDiagramTool();
    }

    @Tool(name = "diagram_extract", description = "Extract components/edges from an uploaded architecture diagram (image, Draw.io PNG export, or screenshot). Returns a normalized JSON graph.")
    Map<String,Object> extractDiagram(ExtractArgs extractArgs){
        try{
        log.info("Calling Diagram_extract tool with file : {} and id: {}",extractArgs.fileName(),extractArgs.id());
        var path=fileStorageService.resolve(extractArgs.fileName());
        var resource=new FileSystemResource(extractArgs.fileName());
        var mime= Files.probeContentType(path);
        var userTexts=buildUserText(extractArgs.hints());
        var chatOptions=getChatOptions();
            DiagramExtractResult diagramExtractResult=doExtractDiagram(extractArgs.id(),userTexts,mime,resource,chatOptions);
       return toMap(diagramExtractResult);

        }catch (IOException e){
            log.info("Error in diagram extract tool",e);
            return Map.of("error","DIAGRAM_PARSE_FAILED","message",e.getMessage());
        }

    }
}
