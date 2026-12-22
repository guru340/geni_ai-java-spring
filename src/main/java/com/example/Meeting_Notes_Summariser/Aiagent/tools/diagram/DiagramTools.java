package com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram;

import com.example.Meeting_Notes_Summariser.Aiagent.config.data.AIAgentConfigData;
import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records.DiagramExtractResult;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records.ExtractArgs;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records.Node;
import com.google.genai.types.ResponseFormat;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.util.*;


@Slf4j
@Component
public class DiagramTools {

    private final ChatClient chatClient;
    private final FileStorageService fileStorageService;
    private final AIAgentConfigData.DiagramToolProperties diagramToolProperties;

    @Value("${spring.ai.google.genai.chat.model-vision}")
    private String googleVisionModel;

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
        var resource=new FileSystemResource(path);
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

    private ChatOptions getChatOptions() {
        log.info("Using Google Vision Model: {}", googleVisionModel);
        return GoogleGenAiChatOptions.builder()
                .temperature(diagramToolProperties.getTemperature())
                .model(googleVisionModel)
                .responseMimeType("application/json")
                .build();

    }
    private DiagramExtractResult doExtractDiagram(String id, String userText, String mime, FileSystemResource resource, ChatOptions chatOptions) {
        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(u -> {
                    u.text(userText);
                    u.media(MimeType.valueOf(mime), resource);
                })
                .options(chatOptions.mutate())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, id))
                .call()
                .entity(DiagramExtractResult.class);
    }

    private Map<String, Object> toMap(DiagramExtractResult diagramExtractResult) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("nodes", normalizeServiceIds(diagramExtractResult.nodes()));
        map.put("edges", diagramExtractResult.edges());
        map.put("dataStores", diagramExtractResult.dataStores());
        map.put("trustBoundaries", diagramExtractResult.trustBoundaries());
        return map;
    }

    private String buildUserText(List<String> hints) {
        String base = "Extract nodes, edges, data stores, message brokers(kafka), event-driven communications and trust boundaries.";
        if (hints == null || hints.isEmpty()) {
            return base;
        }
        return base + " Hints: " + String.join(",", hints);
    }


    private List<Node> normalizeServiceIds(List<Node> nodes) {
        List<Node> normalizedNodes = new ArrayList<>();
        // track canonical service ids we've added so we can skip duplicates like "Order Service-1", "Order Service-2" or "order_service_1"
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        if (nodes == null) return normalizedNodes;
        for (var node : nodes) {
            if (node == null) continue;
            // compute a canonical id for the node; if it looks like a service id (endsWith -service)
            // then treat duplicates as the same entity regardless of original separators or numbering
            String canonical = toKebabService(node.id());
            if (canonical != null && canonical.endsWith("-service")) {
                if (seen.contains(canonical)) {
                    // skip duplicate numbered/underscored service
                    continue;
                }
                seen.add(canonical);
                normalizedNodes.add(node.withId(canonical));
            } else {
                // non-service or non-canonicalizable nodes are preserved as-is
                normalizedNodes.add(node);
            }
        }
        return normalizedNodes;
    }

    private String toKebabService(String id) {
        if (id == null) return null;
        String serviceId = id.trim();
        // replace whitespace with dash first
        serviceId = serviceId.replaceAll("\\s+", "-");
        // snake_case -> kebab-case
        serviceId = serviceId.replace('_', '-');
        // drop double dashes
        serviceId = serviceId.replaceAll("-{2,}", "-");
        // strip trailing numeric suffix like -1, -2 which are diagram instance markers
        serviceId = serviceId.replaceAll("-\\d+$", "");
        // strip common suffixes
        serviceId = serviceId.replaceAll("(?i)-(svc|service)$", "");
        // lowercase
        serviceId = serviceId.toLowerCase(Locale.ROOT);
        // append "-service" if it looks like a service id (not db/client)
        if (!serviceId.endsWith("-service") && !serviceId.endsWith("-api") && !serviceId.endsWith("-db") && !serviceId.endsWith("-client")) {
            serviceId = serviceId + "-service";
        }
        return serviceId;
    }
}
