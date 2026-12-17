package com.example.Meeting_Notes_Summariser.Aiagent.tools.exception;

import lombok.Getter;

@Getter
public class ToolExecutionException extends RuntimeException {
    private  final String toolName;
    private final String codeError;
    private final String detail;


    public ToolExecutionException(String toolName, String codeError, String detail) {
        super("%s failed: %s".formatted(toolName,codeError,detail));
        this.toolName = toolName;
        this.codeError = codeError;
        this.detail = detail;
    }
}
