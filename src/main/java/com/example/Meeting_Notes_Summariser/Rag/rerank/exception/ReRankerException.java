package com.example.Meeting_Notes_Summariser.Rag.rerank.exception;

public class ReRankerException extends RuntimeException
{
    public ReRankerException(String message) {
        super(message);
    }

    public ReRankerException(String message, Throwable cause) {
        super(message, cause);
    }
}
