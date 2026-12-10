package com.example.Meeting_Notes_Summariser.Aiagent.exception;

public class SecurityReviewAgentException extends RuntimeException{

    public SecurityReviewAgentException(String message) {
        super(message);
    }

    public SecurityReviewAgentException(String message, Throwable cause) {
        super(message, cause);
    }
}
