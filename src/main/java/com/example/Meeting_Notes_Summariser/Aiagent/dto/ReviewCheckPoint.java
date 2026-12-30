package com.example.Meeting_Notes_Summariser.Aiagent.dto;

public enum ReviewCheckPoint {
    INIT,
    AFTER_PLAN,
    BEFORE_DIAGRAM_APPROVAL,  // gate point
    AFTER_DIAGRAM,
    AFTER_POSTURE,
    AFTER_WEB,
    AFTER_ASYNC_EVIDENCES,
    AFTER_RAG,
    BEFORE_FINAL_APPROVAL, // gate point
    DONE
}
