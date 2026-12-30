package com.example.Meeting_Notes_Summariser.Aiagent.agent.Impl;

import com.example.Meeting_Notes_Summariser.Aiagent.agent.SecurityReviewAgent;
import com.example.Meeting_Notes_Summariser.Aiagent.agent.records.Plan;
import com.example.Meeting_Notes_Summariser.Aiagent.dataacess.helper.ReviewStateRepositoryHelper;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.*;
import com.example.Meeting_Notes_Summariser.Aiagent.service.PromptSerializer;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.DiagramTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.exception.ToolExecutionException;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.posture.PostureTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.rag.RagTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.web.WebTools;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@ConditionalOnProperty(prefix = "app",name="agent.use-chain-workflow",havingValue = "true")
public class SecurityReviewAgentChainworkflow implements SecurityReviewAgent {

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;
    private final ToolCallingManager toolCallingManager;
    private final ToolCallback[] diagramTools;
    private final ToolCallback[] postureTools;
    private final ToolCallback[] ragTools;
    private final ToolCallback[] webTools;
    private final ToolCallback[] followUpTools;
    private final PromptSerializer promptSerializer;
    private final ReviewStateRepositoryHelper reviewStateRepositoryHelper;
    private static  final int MAX_RETRIES=5;

    public static final String DIAGRAM_EXTRACT="diagram_extract";

    private static final int MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW=5;
    private static final int MAX_TOOL_CALL_STEPS_FOLLOW_UP=1;

    public SecurityReviewAgentChainworkflow(@Qualifier("googleAIAgentChatClient") ChatClient chatClient, ObjectMapper objectMapper, ToolCallingManager toolCallingManager, DiagramTools diagramTools, PostureTools postureTools, RagTools ragTools, WebTools webTools, ToolCallback[] followUpTools, PromptSerializer promptSerializer, ReviewStateRepositoryHelper reviewStateRepositoryHelper) {
        this.chatClient = chatClient;
        this.objectMapper = objectMapper;
        this.reviewStateRepositoryHelper = reviewStateRepositoryHelper;
        this.toolCallingManager = ToolCallingManager.builder().build();
        this.diagramTools = ToolCallbacks.from(diagramTools);
        this.postureTools = ToolCallbacks.from(postureTools);
        this.ragTools = ToolCallbacks.from(ragTools);
        this.webTools = ToolCallbacks.from(webTools);
        this.promptSerializer = promptSerializer;




        this.followUpTools = ToolCallbacks.from(postureTools,ragTools,webTools);
    }

    @Override
    public AgentRunResult execute(ReviewState reviewState) {
        //        Initialize checkpoint if null
        if(reviewState.getCheckpoint()==null){
            reviewState.setCheckpoint(ReviewCheckPoint.INIT);
        }

//        Load or create prompt snapshot
        Prompt prompt=reviewState.hasPromptSnapshot() ? promptSerializer.deserialize(reviewState.getPromptSnapshot())
                :new Prompt("");

        while (true) {
            switch (reviewState.getCheckpoint()) {
                case INIT -> {
                    var plan = getPlan(reviewState.getFileName(), reviewState.getId());
                    log.info("Received following plan from model: {}", plan);
                    reviewState.setPlan(plan);
                    prompt = new Prompt(getMessages(plan));
                    reviewState.setCheckpoint(ReviewCheckPoint.AFTER_PLAN);
                    setPromptSnapshot(reviewState,prompt);
                    // Continue loop to next checkpoint
                }

                case AFTER_PLAN -> {
                    // Execute diagram group (may make multiple tool calls until the model is satisfied)
                    prompt = runToolGroup(reviewState.getId(), prompt, getToolChatOptions(diagramTools), MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
                    reviewState.setCheckpoint(ReviewCheckPoint.BEFORE_DIAGRAM_APPROVAL);
                    setPromptSnapshot(reviewState, prompt);
                    // Gate: pause for human approval
                    return pauseForHuman(reviewState, "Confirm extracted services/edges from diagram", buildDiagramPayload(prompt));
                }

                case BEFORE_DIAGRAM_APPROVAL -> {
                    // Human approved or auto-continue. Move to next stage
                    reviewState.setCheckpoint(ReviewCheckPoint.AFTER_DIAGRAM);
                    setPromptSnapshot(reviewState, prompt);
                    // Continue with posture execution
                }

                case AFTER_DIAGRAM -> {
                    // Execute posture group
                    prompt = runToolGroup(reviewState.getId(), prompt, getToolChatOptions(postureTools), MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
                    reviewState.setCheckpoint(ReviewCheckPoint.AFTER_POSTURE);
                    setPromptSnapshot(reviewState, prompt);
                    // Continue with RAG execution
                }

                case AFTER_POSTURE -> {
                    // Execute rag group
                    prompt = runToolGroup(reviewState.getId(), prompt, getToolChatOptions(ragTools), MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
                    reviewState.setCheckpoint(ReviewCheckPoint.AFTER_RAG);
                    setPromptSnapshot(reviewState, prompt);
                    // Continue with WEB execution
                }

                case AFTER_RAG -> {
                    // Execute web group
                    prompt = runToolGroup(reviewState.getId(), prompt, getToolChatOptions(webTools), MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
                    reviewState.setCheckpoint(ReviewCheckPoint.AFTER_WEB);
                    setPromptSnapshot(reviewState, prompt);
                    // Continue with final approval gate
                }

                case AFTER_WEB -> {

//                    Gate: pause for final report approval before making Done
                    reviewState.setCheckpoint(ReviewCheckPoint.BEFORE_FINAL_APPROVAL);
                    setPromptSnapshot(reviewState,prompt);
//                    Generate preview report for approval
                    String reportPreview=getFinalReport(reviewState.getId(),prompt);
                    reviewState.updateReportMarkdown(reportPreview);
                    return pauseForHuman(reviewState,"Approval final security review report",Map.of("reviewPreview",reportPreview));

                }

                case BEFORE_FINAL_APPROVAL -> {
                    // Human approved final report. Mark as DONE
                    String report = reviewState.getReportMarkdown() != null ? reviewState.getReportMarkdown()
                            : getFinalReport(reviewState.getId(), prompt);
                    reviewState.updateReportMarkdown(report);
                    reviewState.setCheckpoint(ReviewCheckPoint.DONE);
                    reviewState.updateStatus(ReviewStatus.DONE);
                    return AgentRunResult.done(report);
                }

                default -> {
                    log.warn("Unknown checkpoint: {}", reviewState.getCheckpoint());
                    return AgentRunResult.continueRunning();
                }
            }

        }
//       var plan=getPlan(reviewState.getFileName(),reviewState.getId());
//       log.info("Received following plan from model :{}",plan);
//
//       var message=getMessages(plan);
//        Prompt prompt=new Prompt(message);
//
//        prompt=runToolGroup(reviewState.getId(),prompt,getToolChatOptions(diagramTools),MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
//
//        prompt=runToolGroup(reviewState.getId(),prompt,getToolChatOptions(postureTools),MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
//
//        prompt=runToolGroup(reviewState.getId(),prompt,getToolChatOptions(ragTools),MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
//
//        prompt=runToolGroup(reviewState.getId(),prompt,getToolChatOptions(webTools),MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
//
//        return new AgentRunResult(getFinalReport(reviewState.getId(),prompt),false,true);
    }

    private Map<String, Object> buildDiagramPayload(Prompt prompt) {
        var payload= new  LinkedHashMap<String ,Object>();

        for(Message message:prompt.getInstructions()){
            if (message instanceof  ToolResponseMessage toolResponseMessage){
                for(var response:toolResponseMessage.getResponses()){
                    if (DIAGRAM_EXTRACT.equals(response.name())){
                        try {
                            var data=objectMapper.readValue(response.responseData(),
                                    new TypeReference<Map<String,Object>>() {});
                            payload.putAll(data);
                        } catch (JsonProcessingException e) {
                            log.warn("Failed to parse diagram extraction payload: {}",e.getMessage());
                        }
                    }
                }
            }
        }

        if(payload.isEmpty()){
            payload.put("status","diagram extraction pending!");
        }

        return payload;
    }

    /**
     * Pause execution for human approval and return paused result with pending approval info.
     */
    private AgentRunResult pauseForHuman(ReviewState reviewState, String message, Map<String, Object> payload) {
        reviewState.updateStatus(ReviewStatus.PENDING_APPROVAL_DIAGRAM_EXTRACT);
        if (reviewState.getCheckpoint()==ReviewCheckPoint.BEFORE_FINAL_APPROVAL){
            reviewState.updateStatus(ReviewStatus.PENDING_APPROVAL_FINAL_REPORT);
        }

        PendingApproval pendingApproval=PendingApproval.builder()
                .type(reviewState.getCheckpoint()==ReviewCheckPoint.BEFORE_DIAGRAM_APPROVAL
                ? ApprovalType.DIAGRAM_CONFIRMATION : ApprovalType.FINAL_REPORT_APPROVAL)
                .message(message)
                .payload(payload).build();

        reviewState.setPendingApproval(pendingApproval);
        log.info("Pausing execution at checkpoint ={} for human approval ",reviewState.getCheckpoint());
        return AgentRunResult.paused(null);
    }

    private Prompt runToolGroup(
            String conversationId,
            Prompt startingPrompt,
            ToolCallingChatOptions toolCallingChatOptions,
            int maxSteps) {

        Prompt prompt = new Prompt(
                startingPrompt.getInstructions(),
                toolCallingChatOptions
        );

        Set<String> allowedTools = toolCallingChatOptions
                .getToolCallbacks()
                .stream()
                .map(tool -> tool.getToolDefinition().name())
                .collect(Collectors.toSet());

        int steps = 0;

        ToolExecutionResult toolExecutionResult = null;

        while (steps < maxSteps) {

            ChatResponse chatResponse =
                    getChatResponse(conversationId, prompt);

            if (chatResponse == null || !chatResponse.hasToolCalls()) {
                break;
            }

            var requestedTools = chatResponse
                    .getResult()
                    .getOutput()
                    .getToolCalls();

            boolean invalidTool = requestedTools.stream()
                    .anyMatch(tool -> !allowedTools.contains(tool.name()));

            if (invalidTool) {

                log.warn(
                        "Model requested tools outside current group: {}. Allowed: {}",
                        requestedTools.stream()
                                .map(tool -> tool.name())
                                .toList(),
                        allowedTools
                );

                break;
            }

            steps++;

            log.info("[chain] Executing tool call for group step: {}", steps);

            toolExecutionResult = toolCallingManager
                    .executeToolCalls(prompt, chatResponse);

            assertNoToolError(toolExecutionResult);

            prompt = new Prompt(
                    toolExecutionResult.conversationHistory(),
                    toolCallingChatOptions
            );

            // Diagram extraction should execute only once.
            if (allowedTools.contains(DIAGRAM_EXTRACT)) {
                break;
            }
        }

        if (toolExecutionResult == null) {
            throw new IllegalStateException(
                    "No tool executed for group: " + allowedTools
            );
        }

        logToolExecutionResults(toolExecutionResult);

        return new Prompt(prompt.getInstructions());
    }


    private String getFinalReport(String id, Prompt prompt) {
        List<Message> messages;
        messages = new ArrayList<>(prompt.getInstructions());
        messages.add(new SystemMessage("""
                  Produce the final Security Review Report (Markdown):
                  - Summary
                  - Detailed analysis per service, per service-service, per service-messagebroker and per service-database connection
                  - Top 5 risks (with impact/likelihood)
                  - Evidence: diagram element + RAG citation + Web link + posture snippet
                  - Mitigations (actionable)
                  - Diagram changes to apply (bullets)
                """));

        return getChatContent(id, new Prompt(messages));
    }


    private String getChatContent(String id, Prompt prompt) {
        return chatClient.prompt(singleSystem(prompt))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, id))
                .call()
                .content();
    }


    private ChatResponse getChatResponse(String id, Prompt prompt) {
        return chatClient.prompt(singleSystem(prompt))
                .advisors(AdvisorParams.toolCallingAdvisorAutoRegister(false))
                .advisors(a->a.param(ChatMemory.CONVERSATION_ID,id))
                .call()
                .chatResponse();
    }

    public void assertNoToolError(ToolExecutionResult exec) {
        for (Message message : exec.conversationHistory()) {
            if (message instanceof ToolResponseMessage toolResponseMessage) {
                List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();
                for (ToolResponseMessage.ToolResponse toolResponse : toolResponses) {
                    try {
                        var map = objectMapper.readValue(toolResponse.responseData(), new TypeReference<Map<String, Object>>() {
                        });
                        Object err = map.get("error");
                        if (err != null && !String.valueOf(err).isBlank()) {
                            String code = String.valueOf(err);
                            String detail = String.valueOf(map.getOrDefault("message", ""));
                            ToolExecutionException toolExecutionException =
                                    new ToolExecutionException(toolResponseMessage.getMessageType().name(), code, detail);
                            log.warn("Tool Execution Failed! Continue without this tool call!", toolExecutionException);
                        }
                    } catch (ToolExecutionException exception) {
                        throw exception;
                    } catch (Exception jsonEx) {
                        // If it's not valid JSON but contains "error", still fail fast
                        throw new ToolExecutionException(toolResponseMessage.getMessageType().name(), "TOOL_ERROR", toolResponse.responseData());
                    }
                }
            }
        }
    }

    private void logToolExecutionResults(ToolExecutionResult toolExecutionResult) {
        log.info("Tool execution results: {}",
                toolExecutionResult.conversationHistory().stream()
                        .filter(executionResult -> MessageType.TOOL.equals(executionResult.getMessageType()))
                        .map(ToolResponseMessage.class::cast)
                        .flatMap(toolResponseMessage ->
                                toolResponseMessage.getResponses().stream()
                                        .map(resp -> "tool=" + resp.name() + " data=" + resp.responseData()))
                        .collect(Collectors.joining(" | ")));
    }




    private ToolCallingChatOptions getToolChatOptions(ToolCallback[] tools) {
        return ToolCallingChatOptions.builder()
                .toolCallbacks(tools)

                .build();
    }

    private Plan getPlan(String fileName, String id) {
        StringBuilder  goal = new StringBuilder("""
                Task: Review security risks for the uploaded architecture diagram (fileName=%s, id=%s).
                Follow this MANDATORY ORDER when planning (no tool calls in this message):
                1) Extract the diagram structure (diagram_extract).
                2) Decide which services need posture (internet-facing OR PII OR critical Kafka topics), then fetch posture for those targets (security_posture).
                3) Retrieve internal policy snippets relevant to the *posture findings* and diagram (rag_query).
                4) Fetch OWASP/NIST/CWE guidance for the same topics (web_search).
                5) Synthesize the final report (synthesize).
                Return ONLY valid JSON matching {"steps":[...]} with toolHint and targets. Do NOT place rag_query or web_search before security_posture.
                """.formatted(fileName, id));

        String system = """
                You are planning a security architecture review. Produce a 3–5 step JSON plan.
                DO NOT call tools in this message; PLANNING ONLY.

                Hard constraints (MANDATORY ORDER):
                1) Extract the diagram structure. toolHint=diagram_extract (input: fileName).
                   Use kebab-case ids for services (e.g., "order-service", "payment-service").
                   Never use underscores in your response for the service names.
                2) Determine which services need posture (internet-facing OR handle PII OR participate in critical Kafka topics).
                   Then fetch posture for those services. toolHint=security_posture for each target.
                   Do NOT perform policy retrieval or web search before posture is fetched.
                3) Retrieve internal policy snippets relevant to the posture findings and diagram (topics like TLS, OAuth2, secrets, Kafka ACLs, data retention). toolHint=rag_query (rag).
                4) Fetch external guidance (OWASP/NIST/CWE) for the same topics. toolHint=web_search.
                5) Synthesize the final report.

                Output STRICT JSON ONLY:
                {"steps":[
                  {"step":1,"goal":"...","toolHint":"diagram_extract","targets":["file:<fileName>"]},
                  {"step":2,"goal":"...","toolHint":"security_posture","targets":["order-service","payment-service","customer-service","restaurant-service","shipment-service"]},
                  {"step":3,"goal":"...","toolHint":"rag_query","targets":["TLS","OAuth2","Secrets","Kafka Security"]},
                  {"step":4,"goal":"...","toolHint":"web_search","targets":["TLS","OAuth2","Secrets","Kafka Security"]},
                  {"step":5,"goal":"...","toolHint":"","targets":[]}
                ]}

                CRITICAL: Ensure all JSON is properly closed. Each object must end with }. Each array must end with ].

                Rules:
                - Node types can be one of service|client|database|message_broker|topic|redis
                - Edge can be from service to service using HTTPS or event-driven with either publisher to kafka-topic or kafka-topic to subscriber
                - If Kafka (icon or text) is present, create a node: {"id":"kafka","type":"message_broker","labels":["Kafka"]}.
                - Prefer pub/sub edges over direct HTTP when events are shown.
                - If unsure but evidence suggests eventing, emit pub/sub edges with source="inferred" (never invent HTTP calls).
                - Never place rag_query or web_search before security_posture.
                - Do not omit rag_query or web_search, use both in any case.
                - Keep steps minimal and executable; prefer 4–5 steps.
                - Call at most one tool per assistant turn. If multiple tools are needed, call them sequentially in separate turns in this order: diagram_extract → security_posture → rag_query → web_search.
                - Targets is an array of ids or topic hints; "file:<fileName>" for the diagram step.
                - No prose; JSON only.
                """;
        // Retry logic for malinformed LLM Responses
        for(int attempt=1;attempt <=MAX_RETRIES;attempt++){
            try {
                log.debug("Attempt {}/{} to get plan for id={}",attempt,MAX_RETRIES,id);
                Plan plan=chatClient.prompt()
                        .system(system)
                        .user(goal.toString())
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, id))
                        .call()
                        .entity(Plan.class);

                log.info("Sucessfully received plan for id={} on attempt={}",id,attempt);
                return plan;
            } catch (Exception e) {
                log.warn("Failed to parse plan on attempt{}:{}",attempt,e.getMessage());
                if (attempt==MAX_RETRIES){
                    log.error("All {} attempts to get plan failed for id={}",MAX_RETRIES,id);
                    throw new RuntimeException("Failed to generate vaild plan after "+MAX_RETRIES+"attempts",e);
                }

//                Add retry instructions for next attempt
                goal.append("\n\nIMPORTANT: Previous response was malformed JSON."+
                        "Ensure ALL brackets set braces are properly closed");
            }
        }

        throw new RuntimeException("Unexcepted error in getPlan retry logic");
    }

    private List<Message> getMessages(Plan plan) {
        var messages = new ArrayList<Message>();
        messages.add(new SystemMessage("""
                You are executing a security review with a strict step budget = %s.
                Think briefly, call a tool if needed, observe, and continue.
                Call each tool exactly once in order diagram_extract → security_posture → collect_evidence.
                Do NOT skip any tool calls.
                After calling a tool, wait for the observation before proceeding.
                If it succeeds, DO NOT call it again; proceed to the next phase.
                Only cite evidence from diagram_extract, security_posture, collect_evidence outputs.
                """.formatted(MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW)));

        // Seed context with the plan so the model knows the roadmap
        messages.add(new UserMessage("Execution plan:\n" + plan));
        return messages;
    }
    @Override
    public String followUp(String reviewId, String question) {
        var messages = getMessagesForFollowUp(question);
        //Use user-controlled tool execution
        var toolCallingChatOptions = getToolChatOptions(followUpTools);
        var prompt = new Prompt(messages, toolCallingChatOptions);
        var chatResponse = getChatResponse(reviewId, prompt);
        prompt = executeToolCalls(reviewId, chatResponse, prompt, toolCallingChatOptions, MAX_TOOL_CALL_STEPS_FOLLOW_UP);
        //Final answer
        log.info("Returning follow up result with final prompt: {}", prompt.getInstructions());
        return getChatContent(reviewId, new Prompt(prompt.getInstructions(), toolCallingChatOptions));

    }

    private List<Message> getMessagesForFollowUp(String question) {
        var messages = new ArrayList<Message>();
        messages.add(new SystemMessage("""
                You are answering a follow-up about the SAME architecture review as before.
                Use conversation memory for prior diagram extraction, posture results, and retrievals.
                If new evidence is required, you may call rag_query, web_search (allowlisted), or security_posture.
                Keep answers concise and grounded; include citations/links when applicable.
                """));
        messages.add(new UserMessage(question));
        return messages;
    }

    private Prompt executeToolCalls(String id, ChatResponse chatResponse, Prompt prompt, ToolCallingChatOptions toolCallingChatOptions, int maxSteps) {
        int steps = 0;
        ToolExecutionResult toolExecutionResult = null;
        while (chatResponse.hasToolCalls() && steps++ < maxSteps) {
            log.info("Executing tool call with step: {}", steps);
            //Execute any requested tool calls and append observations to the conversation
            toolExecutionResult = toolCallingManager.executeToolCalls(prompt, chatResponse);
            assertNoToolError(toolExecutionResult);
            prompt = new Prompt(toolExecutionResult.conversationHistory(), toolCallingChatOptions); //add tool results as observation
            chatResponse = getChatResponse(id, prompt); // model "thinks" based on observation
        }
        if (toolExecutionResult != null) {
            logToolExecutionResults(toolExecutionResult);
        }
        return prompt;
    }

    private Prompt singleSystem(Prompt prompt) {
        String system = prompt.getInstructions().stream()
                .filter(m -> m.getMessageType() == MessageType.SYSTEM)
                .map(Message::getText)
                .collect(Collectors.joining("\n\n"));

        List<Message> messages = new ArrayList<>();
        if (!system.isEmpty()) {
            messages.add(new SystemMessage(system));
        }
        prompt.getInstructions().stream()
                .filter(m -> m.getMessageType() != MessageType.SYSTEM)
                .forEach(messages::add);

        log.info("Sending message types: {}",
                messages.stream().map(Message::getMessageType).toList());
        return new Prompt(messages, prompt.getOptions());
    }

    private void setPromptSnapshot(ReviewState reviewState, Prompt prompt) {
        reviewState.setPromptSnapshot(promptSerializer.serialize(prompt, reviewState.getId(),
                reviewState.getCheckpoint().name()));

        reviewStateRepositoryHelper.saveReviewState(reviewState);

    }
}


//Removed Prompt
/*You MUST NOT produce a final or interim textual answer until you have:
                1) called diagram_extract once;
                2) called security_posture for each target service that are defined in step with targets; Do not call security posture more than once for the same service
                3) called rag_query for selected topics;
                4.) called web_search for selected topics;
                Then produce the report. If any tool is unavailable, say which one and stop.

                You must not return more than one tool calling request for each step! But keep your tool call requests in a list and return
                If you have a list of information that requires multiple tool calls, pass all the information back to allow calling
                the tools in a loop once and get all tool calling results back at once.
                For rag_query and web_query never send a multi-topic query in a single text, return a list of strings so that
                each of the elements in list will trigger a tool call in a loop on application layer.*/
