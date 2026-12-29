package com.example.Meeting_Notes_Summariser.Aiagent.Mapper;

import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewDto;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewState;
import org.springframework.stereotype.Component;

@Component
public class ReviewStateMapper {

    public ReviewDto toDto(ReviewState reviewState) {
        return ReviewDto.builder()
                    .id(reviewState.getId())
                .status(reviewState.getStatus())
                .reportMarkdown(reviewState.getReportMarkdown())
                .errorMessage(reviewState.getErrorMessage())
                .createdAt(reviewState.getCreatedAt())
                .updatedAt(reviewState.getUpdatedAt())
                .approvalHistory(reviewState.getApprovalHistory())
                .checkpoint(reviewState.getCheckpoint())
                .pendingApproval(reviewState.getPendingApproval())
                .promptHistory(reviewState.getPromptHistory())
                .build();
    }


}
