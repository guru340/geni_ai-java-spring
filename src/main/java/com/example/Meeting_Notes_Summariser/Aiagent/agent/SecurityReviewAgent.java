package com.example.Meeting_Notes_Summariser.Aiagent.agent;

import com.example.Meeting_Notes_Summariser.Aiagent.dto.AgentRunResult;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;

public interface SecurityReviewAgent {
    /**
     * Execute the Plan-then-Act + ReAct loop and return a Markdown report.
     * @param reviewState   The uploaded diagram reviewState
     * @return Markdown report (final)
     */
    AgentRunResult execute(ReviewState reviewState);

    /**
     * Answer a follow-up question using the same conversation (memory) keyed by reviewId.
     */
    String followUp(String reviewId, String question);
}
