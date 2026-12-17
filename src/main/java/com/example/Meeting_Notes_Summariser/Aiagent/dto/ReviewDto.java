package com.example.Meeting_Notes_Summariser.Aiagent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ReviewDto {
    private String id;
    private ReviewStatus status;
    private String reportMarkdown; // null until DONE
    private String errorMessage;   // set when ERROR
    private Instant createdAt;
    private Instant updatedAt;

}
