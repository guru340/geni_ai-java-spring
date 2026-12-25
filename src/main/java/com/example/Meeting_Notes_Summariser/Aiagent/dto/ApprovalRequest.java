package com.example.Meeting_Notes_Summariser.Aiagent.dto;

import java.util.Map;

public record ApprovalRequest (
        boolean approved,
        Map<String,Object> edits,
        String note
){
}
