package com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records;

import java.util.List;

public record TrustBoundary(
        String name,
        List<String> includes // node IDs within the boundary
) {}