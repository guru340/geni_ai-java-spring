package com.example.Meeting_Notes_Summariser.Aiagent.service;

import com.example.Meeting_Notes_Summariser.Aiagent.dto.ApprovalRequest;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ApprovalType;
import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewDto;
import org.springframework.web.multipart.MultipartFile;

public interface SecurityReviewService {
    String enqueueAndExecute(MultipartFile diagram);

    ReviewDto getSecurityReview(String id);

    String followUpWithVision(String id,String question);

    /**
     * Handle human approval or rejection with optional edits
     */
    void approveWithEdits(String id, ApprovalRequest approvalRequest, ApprovalType approvalType);
}

