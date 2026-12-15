package com.example.Meeting_Notes_Summariser.Aiagent.agent.Impl;

import com.example.Meeting_Notes_Summariser.Aiagent.agent.SecurityReviewAgent;
import com.example.Meeting_Notes_Summariser.Aiagent.agent.records.Plan;
import com.example.Meeting_Notes_Summariser.Aiagent.agent.util.ToolResponseParser;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.DiagramTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.posture.PostureTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.rag.RagTools;
import com.example.Meeting_Notes_Summariser.Aiagent.tools.web.WebTools;
import org.springframework.ai.chat.messages.Message;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;

import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.List;

@Slf4j
public class SecurityReviewAgentVision implements SecurityReviewAgent {
    private final ToolResponseParser toolResponseParser;
    private final ChatClient chatClient;
    private final ToolCallingManager toolCallingManager;
    private final ToolCallback[] allTools;
    private final ToolCallback[] followUpTools;

   private static final int MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW=6;
   private static final int MAX_TOOL_CALL_STEPS_FOLLOW_UP=4; //keep follow-ups tight

    public SecurityReviewAgentVision(ToolResponseParser toolResponseParser, @Qualifier("googleAIChatClient") ChatClient chatClient,
                                     DiagramTools diagramTools,
                                     PostureTools postureTools,
                                     WebTools webTools,
                                     RagTools ragTools) {
        this.toolResponseParser = toolResponseParser;
        this.chatClient = chatClient;
        this.toolCallingManager = ToolCallingManager.builder().build();
        this.allTools = ToolCallbacks.from(diagramTools,ragTools,webTools,postureTools);
        this.followUpTools = ToolCallbacks.from(ragTools,webTools,postureTools);
    }

    @Override
    public String execute(String userGoal, ReviewState reviewState) {
        // 1.)Plan
        var plan=getPlan(reviewState.getFileName(),reviewState.getId());
        log.info("Received following plan from model: {}",  plan);
        var messages = getMessages(plan);
        //Use user-controlled tool execution
        var toolCallingChatOptions = getToolCallingChatOptions(allTools);
        var prompt = new Prompt(messages, toolCallingChatOptions);
        ChatResponse chatResponse = getChatResponse(reviewState.getId(), prompt);
        prompt = executeToolCalls(reviewState.getId(), chatResponse, prompt, toolCallingChatOptions, MAX_TOOL_CALL_STEPS_DIAGRAM_REVIEW);
        //Ask for the final report
        return getFinalReport(reviewState.getId(),prompt);
    }

    private String getFinalReport(String id, Prompt prompt) {
        return null;
    }

    private Prompt executeToolCalls(String id, ChatResponse chatResponse, Prompt prompt, ToolCallingChatOptions toolCallingChatOptions, int maxToolCallStepsDiagramReview) {
    }

    private ChatResponse getChatResponse(String id, Prompt prompt) {
    }

    private ToolCallingChatOptions getToolCallingChatOptions(ToolCallback[] allTools) {
        return null;
    }

    private List<Message> getMessages(Plan plan) {
        return null;
    }

    private Plan getPlan(String fileName, String id) {
        return null;
    }

    @Override
    public String followUp(String reviewId, String question) {
        return "";
    }
}
