package com.example.Meeting_Notes_Summariser.Aiagent.service;

import com.example.Meeting_Notes_Summariser.Aiagent.dto.ReviewDto;
import org.springframework.web.multipart.MultipartFile;

public interface SecurityReviewService {
    String enqueueAndExecute(MultipartFile diagram);

    ReviewDto getSecurityReview(String id);

    String followUpWithVision(String id,String question);
}

