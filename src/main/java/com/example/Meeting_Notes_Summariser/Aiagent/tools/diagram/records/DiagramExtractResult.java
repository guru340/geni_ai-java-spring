package com.example.Meeting_Notes_Summariser.Aiagent.tools.diagram.records;

import java.util.List;

public record DiagramExtractResult(
    List<Node> nodes,
    List<Edge> edges,
    List<DataStore> dataStores,
    List<TrustBoundary> trustBoundaries
) {}