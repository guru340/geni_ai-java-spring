package com.example.Meeting_Notes_Summariser.Aiagent.agent.records;

import java.util.Map;

public record ParsedToolResponse(Map<String,Object> payload, boolean isError) {}