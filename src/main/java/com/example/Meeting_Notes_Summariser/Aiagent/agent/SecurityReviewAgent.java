package com.example.Meeting_Notes_Summariser.Aiagent.agent;

import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;
import org.springframework.ai.chat.messages.Message;

import java.util.List;

public interface SecurityReviewAgent {
    /**
     * Execute the Plan-then-Act + ReAct loop and return a Markdown report.
     * @param reviewState   The uploaded diagram reviewState
     * @return Markdown report (final)
     */
    String execute(String userGoal  , ReviewState reviewState);

    /**
     * Answer a follow-up question using the same conversation (memory) keyed by reviewId.
     */
    List<Message> followUp(String reviewId, String question);
}
